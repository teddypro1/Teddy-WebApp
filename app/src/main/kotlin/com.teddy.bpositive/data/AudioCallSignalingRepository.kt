package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

/**
 * Authenticated signaling adapter for one-to-one audio calls.
 *
 * Media is never sent through Supabase. Only SDP/ICE control data and call
 * state are persisted. All mutations go through identity-aware database RPCs.
 */
class AudioCallSignalingRepository(
    session: SupabaseSessionManager.Session,
    private val listener: Listener
) : AutoCloseable {
    data class Call(
        val id: String,
        val conversationId: String,
        val callerId: String,
        val calleeId: String,
        val status: String,
        val expiresAt: String
    )

    data class Signal(
        val id: String,
        val callId: String,
        val senderId: String,
        val type: String,
        val payload: JSONObject
    )

    interface Listener {
        fun onCallChanged(call: Call)
        fun onSignal(signal: Signal)
        fun onSubscriptionState(connected: Boolean, message: String? = null)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var currentSession = session
    @Volatile private var socket: WebSocket? = null
    @Volatile private var stopped = false
    @Volatile private var refreshing = false
    private val refreshLock = Any()
    private val refreshCallbacks = mutableListOf<(Boolean) -> Unit>()
    private val seenSignalIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var activeCallId: String? = null
    @Volatile private var incomingUserId: String? = null
    @Volatile private var signalFetchInFlight = false
    private var reconnectDelayMs = 1_000L
    private var heartbeatRef = 0
    private var requestRef = 0

    fun createCall(conversationId: String, callback: (Result<String>) -> Unit) {
        require(conversationId.isNotBlank())
        val clientCallId = UUID.randomUUID().toString()
        rpc("create_audio_call", JSONObject()
            .put("p_conversation_id", conversationId)
            .put("p_client_call_id", clientCallId)) { result ->
            callback(result.mapCatching(::readScalarUuid))
        }
    }

    fun respond(callId: String, action: String, callback: (Result<String>) -> Unit = {}) {
        require(action in setOf("accept", "reject", "cancel", "timeout", "connected", "reconnecting", "end", "fail"))
        rpc("respond_audio_call", JSONObject()
            .put("p_call_id", callId)
            .put("p_action", action)) { result ->
            callback(result.mapCatching { value ->
                when (value) {
                    is JSONObject -> value.optString("respond_audio_call")
                    else -> value.toString().trim('"')
                }
            })
        }
    }

    fun publishSignal(
        callId: String,
        type: String,
        payload: JSONObject,
        callback: (Result<String>) -> Unit = {}
    ) {
        require(type in setOf("offer", "answer", "ice_candidate", "ice_complete"))
        require(payload.toString().toByteArray(Charsets.UTF_8).size <= 16 * 1024)
        rpc("publish_audio_call_signal", JSONObject()
            .put("p_call_id", callId)
            .put("p_client_signal_id", UUID.randomUUID().toString())
            .put("p_signal_type", type)
            .put("p_payload", payload)) { result ->
            callback(result.mapCatching(::readScalarUuid))
        }
    }

    /** Fetch a specific call after notification launch; Realtime only delivers future changes. */
    fun fetchCall(callId: String, callback: (Result<Call?>) -> Unit) {
        if (callId.isBlank()) { callback(Result.success(null)); return }
        val active = currentSession
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/audio_calls" +
            "?select=id,conversation_id,caller_id,callee_id,status,expires_at&id=eq.$callId&limit=1"
        val request = Request.Builder().url(url)
            .addHeader("apikey", SupabaseConfig.API_KEY)
            .addHeader("Authorization", "Bearer ${active.accessToken}")
            .get().build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) { callback(Result.failure(e)) }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (!it.isSuccessful) {
                        callback(Result.failure(IllegalStateException("Could not load incoming call (HTTP ${it.code}).")))
                        return
                    }
                    val rows = runCatching { JSONArray(it.body?.string().orEmpty()) }.getOrNull()
                    callback(Result.success(rows?.optJSONObject(0)?.let(::parseCall)))
                }
            }
        })
    }

    fun subscribe(callId: String) {
        require(callId.isNotBlank())
        activeCallId = callId
        incomingUserId = null
        seenSignalIds.clear()
        signalFetchInFlight = false
        stopped = false
        handler.removeCallbacks(signalReconcile)
        socket?.close(1000, "Replacing audio call subscription")
        connect()
        // Realtime is the fast path; periodically reconcile durable signals as a
        // fallback so a missed INSERT (especially the SDP answer) cannot stall ICE.
        handler.postDelayed(signalReconcile, SIGNAL_RECONCILE_INTERVAL_MS)
    }

    /** Listen for new incoming calls while the chat screen/app is active. */
    fun subscribeIncomingCalls(userId: String) {
        require(userId.isNotBlank())
        activeCallId = null
        incomingUserId = userId
        handler.removeCallbacks(signalReconcile)
        signalFetchInFlight = false
        stopped = false
        socket?.close(1000, "Replacing audio call subscription")
        connect()
    }

    fun unsubscribe() {
        stopped = true
        activeCallId = null
        incomingUserId = null
        handler.removeCallbacks(heartbeat)
        handler.removeCallbacks(signalReconcile)
        signalFetchInFlight = false
        socket?.close(1000, "Audio call finished")
        socket = null
        seenSignalIds.clear()
    }

    private fun rpc(name: String, payload: JSONObject, callback: (Result<Any>) -> Unit) {
        val active = currentSession
        val request = Request.Builder()
            .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/$name")
            .addHeader("apikey", SupabaseConfig.API_KEY)
            .addHeader("Authorization", "Bearer ${active.accessToken}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(mediaType))
            .build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                callback(Result.failure(e))
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    val body = it.body?.string().orEmpty()
                    if (it.code == 401) {
                        refreshSession(active) { refreshed ->
                            if (refreshed) rpc(name, payload, callback)
                            else callback(Result.failure(IllegalStateException("Session expired. Please sign in again.")))
                        }
                    } else if (!it.isSuccessful) {
                        val message = runCatching {
                            JSONObject(body).optString("message").ifBlank { body }
                        }.getOrDefault(body)
                        callback(Result.failure(IllegalStateException("Audio call request failed (HTTP ${it.code}): $message")))
                    } else {
                        val value: Any = runCatching { JSONObject(body) }.getOrElse {
                            runCatching { JSONArray(body) }.getOrElse { body }
                        }
                        callback(Result.success(value))
                    }
                }
            }
        })
    }

    private fun connect() {
        val callId = activeCallId
        val incomingUser = incomingUserId
        if (callId == null && incomingUser == null) return
        val active = currentSession
        if (stopped || active.userId.isNullOrBlank()) return
        val apiKey = URLEncoder.encode(SupabaseConfig.API_KEY, "UTF-8")
        val url = SupabaseConfig.BASE_URL.replaceFirst("https://", "wss://").trimEnd('/') +
            "/realtime/v1/websocket?apikey=$apiKey&vsn=1.0.0"
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                if (stopped || activeCallId != callId || incomingUserId != incomingUser) {
                    webSocket.close(1000, "No active call")
                    return
                }
                socket = webSocket
                reconnectDelayMs = 1_000L
                val changes = JSONArray()
                    .put(JSONObject().put("event", "*").put("schema", "public")
                        .put("table", "audio_calls").put(
                            "filter", if (callId != null) "id=eq.$callId" else "callee_id=eq.$incomingUser"
                        ))
                if (callId != null) {
                    changes.put(JSONObject().put("event", "INSERT").put("schema", "public")
                        .put("table", "audio_call_signals").put("filter", "call_id=eq.$callId"))
                }
                val config = JSONObject()
                    .put("broadcast", JSONObject().put("ack", false).put("self", false))
                    .put("presence", JSONObject().put("key", ""))
                    .put("postgres_changes", changes)
                    .put("private", false)
                val joinRef = "call-${++requestRef}"
                val join = JSONObject()
                    .put("topic", if (callId != null) "realtime:audio-call:$callId" else "realtime:audio-call-inbox:$incomingUser")
                    .put("event", "phx_join")
                    .put("payload", JSONObject().put("config", config).put("access_token", active.accessToken))
                    .put("ref", joinRef)
                webSocket.send(join.toString())
                handler.removeCallbacks(heartbeat)
                handler.postDelayed(heartbeat, 25_000L)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val root = JSONObject(text)
                    when (root.optString("event")) {
                        "postgres_changes" -> {
                            val data = root.optJSONObject("payload")?.optJSONObject("data") ?: return
                            val record = data.optJSONObject("record") ?: return
                            when (record.optString("table").ifBlank { data.optString("table") }) {
                                "audio_calls" -> parseCall(record)?.let { call ->
                                    handler.post {
                                        if (!stopped && activeCallId == callId && incomingUserId == incomingUser) {
                                            listener.onCallChanged(call)
                                        }
                                    }
                                }
                                "audio_call_signals" -> parseSignal(record)?.let { signal ->
                                    if (callId != null && signal.callId == callId &&
                                        signal.senderId != currentSession.userId && seenSignalIds.add(signal.id)
                                    ) {
                                        handler.post { if (!stopped && activeCallId == callId) listener.onSignal(signal) }
                                    }
                                }
                            }
                        }
                        "phx_reply" -> {
                            val payload = root.optJSONObject("payload")
                            if (payload?.optString("status") == "ok") {
                                reconnectDelayMs = 1_000L
                                handler.post {
                                    if (!stopped) {
                                        listener.onSubscriptionState(true)
                                        if (callId != null) fetchExistingSignals(callId)
                                        else incomingUser?.let(::fetchIncomingCalls)
                                    }
                                }
                            }
                        }
                        "phx_error", "phx_close" -> {
                            val detail = root.optJSONObject("payload")?.toString().orEmpty().lowercase()
                            if (detail.contains("jwt") || detail.contains("token") || detail.contains("expired")) {
                                refreshSession(active) { if (!stopped && it) reconnect() }
                            } else webSocket.close(1011, "Realtime subscription error")
                        }
                    }
                }.onFailure { Log.w(TAG, "Ignoring malformed audio-call Realtime event", it) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (socket === webSocket) socket = null
                handler.removeCallbacks(heartbeat)
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                if (socket === webSocket) socket = null
                handler.removeCallbacks(heartbeat)
                if (response?.code == 401) refreshSession(active) { if (!stopped && it) reconnect() }
                else {
                    handler.post { listener.onSubscriptionState(false, t.message) }
                    scheduleReconnect()
                }
            }
        })
    }

    private fun refreshSession(rejected: SupabaseSessionManager.Session, callback: (Boolean) -> Unit) {
        val shouldStart = synchronized(refreshLock) {
            refreshCallbacks.add(callback)
            if (refreshing) false else { refreshing = true; true }
        }
        if (!shouldStart) return
        SupabaseSessionManager.refreshAfterUnauthorized(rejected) { result ->
            val refreshed = result.success && result.session?.userId == currentSession.userId
            if (refreshed) currentSession = requireNotNull(result.session)
            val callbacks = synchronized(refreshLock) {
                refreshing = false
                refreshCallbacks.toList().also { refreshCallbacks.clear() }
            }
            callbacks.forEach { it(refreshed) }
        }
    }

    /** Reconcile active ringing calls after an incoming-call channel joins. */
    private fun fetchIncomingCalls(userId: String) {
        val active = currentSession
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/audio_calls?select=id,conversation_id,caller_id,callee_id,status,expires_at&callee_id=eq.$userId&status=eq.ringing&order=created_at.desc&limit=5"
        val request = Request.Builder().url(url)
            .addHeader("apikey", SupabaseConfig.API_KEY)
            .addHeader("Authorization", "Bearer ${active.accessToken}")
            .get().build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                Log.w(TAG, "Could not reconcile ringing incoming calls.", e)
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (!it.isSuccessful || stopped || incomingUserId != userId) return
                    val rows = runCatching { JSONArray(it.body?.string().orEmpty()) }.getOrNull() ?: return
                    for (index in 0 until rows.length()) {
                        val item = rows.optJSONObject(index)?.let(::parseCall) ?: continue
                        if (item.calleeId != userId || item.status != "ringing") continue
                        handler.post {
                            if (!stopped && incomingUserId == userId) listener.onCallChanged(item)
                        }
                    }
                }
            }
        })
    }

    /** Requests short-lived TURN credentials; callers may safely fall back to STUN. */
    fun fetchIceServers(callback: (Result<List<JSONObject>>) -> Unit) {
        val active = currentSession
        val request = Request.Builder()
            .url("${SupabaseConfig.BASE_URL}/functions/v1/get-audio-call-ice-servers")
            .addHeader("apikey", SupabaseConfig.API_KEY)
            .addHeader("Authorization", "Bearer ${active.accessToken}")
            .addHeader("Content-Type", "application/json")
            .post("{}".toRequestBody(mediaType))
            .build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                callback(Result.failure(e))
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    val body = it.body?.string().orEmpty()
                    if (it.code == 401) {
                        refreshSession(active) { refreshed ->
                            if (refreshed) fetchIceServers(callback)
                            else callback(Result.failure(IllegalStateException("Session expired.")))
                        }
                    } else if (!it.isSuccessful) {
                        callback(Result.failure(IllegalStateException("ICE credential service returned HTTP ${it.code}.")))
                    } else {
                        val array = runCatching { JSONObject(body).optJSONArray("ice_servers") }.getOrNull()
                            ?: JSONArray()
                        val servers = (0 until array.length()).mapNotNull { index -> array.optJSONObject(index) }
                        callback(Result.success(servers))
                    }
                }
            }
        })
    }
    /** Reconcile durable signals published before this socket finished joining. */
    private fun fetchExistingSignals(callId: String) {
        if (stopped || activeCallId != callId || signalFetchInFlight) return
        signalFetchInFlight = true
        val active = currentSession
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/audio_call_signals?select=id,call_id,sender_id,signal_type,payload&call_id=eq.$callId&order=created_at.asc"
        val request = Request.Builder().url(url)
            .addHeader("apikey", SupabaseConfig.API_KEY)
            .addHeader("Authorization", "Bearer ${active.accessToken}")
            .get().build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                signalFetchInFlight = false
                Log.w(TAG, "Could not reconcile existing audio-call signals.", e)
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    signalFetchInFlight = false
                    if (!it.isSuccessful || stopped || activeCallId != callId) return
                    val rows = runCatching { JSONArray(it.body?.string().orEmpty()) }.getOrNull() ?: return
                    for (index in 0 until rows.length()) {
                        val signal = rows.optJSONObject(index)?.let(::parseSignal) ?: continue
                        if (signal.senderId == currentSession.userId || !seenSignalIds.add(signal.id)) continue
                        handler.post { if (!stopped && activeCallId == callId) listener.onSignal(signal) }
                    }
                }
            }
        })
    }

    private fun reconnect() {
        socket?.close(1000, "Refreshing call subscription")
        socket = null
        handler.postDelayed({ if (!stopped) connect() }, 250L)
    }

    private fun scheduleReconnect() {
        if (stopped || (activeCallId == null && incomingUserId == null)) return
        val delay = reconnectDelayMs
        reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(15_000L)
        handler.postDelayed({ if (!stopped && socket == null) connect() }, delay)
    }

    private val signalReconcile = object : Runnable {
        override fun run() {
            val callId = activeCallId ?: return
            if (stopped) return
            fetchExistingSignals(callId)
            handler.postDelayed(this, SIGNAL_RECONCILE_INTERVAL_MS)
        }
    }

    private val heartbeat = object : Runnable {
        override fun run() {
            if (stopped) return
            socket?.send(JSONObject().put("topic", "phoenix").put("event", "heartbeat")
                .put("payload", JSONObject()).put("ref", "hb-${++heartbeatRef}").toString())
            handler.postDelayed(this, 25_000L)
        }
    }

    private fun parseCall(row: JSONObject): Call? = runCatching {
        Call(
            id = row.getString("id"),
            conversationId = row.getString("conversation_id"),
            callerId = row.getString("caller_id"),
            calleeId = row.getString("callee_id"),
            status = row.getString("status"),
            expiresAt = row.optString("expires_at")
        )
    }.getOrNull()

    private fun parseSignal(row: JSONObject): Signal? = runCatching {
        Signal(
            id = row.getString("id"),
            callId = row.getString("call_id"),
            senderId = row.getString("sender_id"),
            type = row.getString("signal_type"),
            payload = row.optJSONObject("payload") ?: JSONObject()
        )
    }.getOrNull()

    private fun readScalarUuid(value: Any): String {
        val raw = when (value) {
            is String -> value
            is JSONObject -> value.optString("create_audio_call").ifBlank { value.optString("publish_audio_call_signal") }
            is JSONArray -> value.optString(0)
            else -> value.toString()
        }.trim().trim('"')
        require(raw.matches(Regex("[0-9a-fA-F-]{36}"))) { "Supabase returned an invalid UUID." }
        return raw
    }

    override fun close() {
        unsubscribe()
        client.connectionPool.evictAll()
    }

    companion object {
        private const val TAG = "TeddyAudioCall"
        private const val SIGNAL_RECONCILE_INTERVAL_MS = 2_000L
    }
}
