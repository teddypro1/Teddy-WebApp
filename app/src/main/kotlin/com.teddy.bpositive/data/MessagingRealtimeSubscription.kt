package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Conversation-scoped Postgres Changes listener.
 * Uses an authenticated private channel; conversation membership is enforced by Realtime RLS.
 */
class MessagingRealtimeSubscription(
    private val session: SupabaseSessionManager.Session,
    private val conversationId: String,
    private val onMessagesChanged: () -> Unit,
    private val onMessageReceived: (JSONObject) -> Boolean = { false },
    private val onReceiptReceived: (JSONObject) -> Boolean = { false },
    private val otherUserId: String? = null,
    private val onPresenceChanged: () -> Unit = {},
    private val onTypingChanged: (String, Boolean) -> Unit = { _, _ -> },
    private val onReceiptsChanged: (Set<String>) -> Unit = {}
) {
    @Volatile private var currentSession = session
    @Volatile private var stopped = false
    @Volatile private var socket: WebSocket? = null
    @Volatile private var refreshing = false
    private val handler = Handler(Looper.getMainLooper())
    private val debouncedMessageRefresh = Runnable {
        if (!stopped) onMessagesChanged()
    }
    private val pendingReceiptMessageIds = linkedSetOf<String>()
    private val debouncedReceiptRefresh = Runnable {
        val messageIds = synchronized(pendingReceiptMessageIds) {
            pendingReceiptMessageIds.toSet().also { pendingReceiptMessageIds.clear() }
        }
        if (!stopped && messageIds.isNotEmpty()) onReceiptsChanged(messageIds)
    }
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    private fun scheduleMessageRefresh() {
        handler.removeCallbacks(debouncedMessageRefresh)
        handler.postDelayed(debouncedMessageRefresh, 75L)
    }

    private fun scheduleReceiptRefresh(messageId: String) {
        if (messageId.isBlank() || stopped) return
        synchronized(pendingReceiptMessageIds) {
            pendingReceiptMessageIds.add(messageId)
        }
        handler.removeCallbacks(debouncedReceiptRefresh)
        handler.postDelayed(debouncedReceiptRefresh, 75L)
    }
    private var reconnectDelayMs = 2_000L
    private var heartbeatRef = 0
    @Volatile private var channelJoined = false
    @Volatile private var pendingTyping: Boolean? = null

    private val heartbeat = object : Runnable {
        override fun run() {
            if (stopped) return
            socket?.send(
                JSONObject().put("topic", "phoenix").put("event", "heartbeat")
                    .put("payload", JSONObject()).put("ref", "msg-hb-${++heartbeatRef}").toString()
            )
            handler.postDelayed(this, 25_000L)
        }
    }

    fun start() {
        stopped = false
        connect()
    }

    fun sendTyping(isTyping: Boolean) {
        if (!channelJoined) {
            pendingTyping = isTyping
            return
        }
        sendTypingFrame(isTyping)
    }

    private fun sendTypingFrame(isTyping: Boolean) {
        val userId = currentSession.userId ?: return
        val sent = socket?.send(
            JSONObject()
                .put("topic", "realtime:messaging:conversation:$conversationId")
                .put("event", "broadcast")
                .put("payload", JSONObject()
                    .put("type", "broadcast")
                    .put("event", "typing")
                    .put("payload", JSONObject()
                        .put("user_id", userId)
                        .put("is_typing", isTyping)))
                .put("ref", "typing-${System.nanoTime()}")
                .put("join_ref", "1")
                .toString()
        ) == true
        if (!sent) Log.w("TeddyMessagingRealtime", "Typing broadcast could not be queued")
    }

    fun stop() {
        stopped = true
        channelJoined = false
        pendingTyping = null
        handler.removeCallbacks(heartbeat)
        handler.removeCallbacks(debouncedMessageRefresh)
        handler.removeCallbacks(debouncedReceiptRefresh)
        synchronized(pendingReceiptMessageIds) { pendingReceiptMessageIds.clear() }
        socket?.close(1000, "Conversation screen closed")
        socket = null
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }

    private fun connect() {
        val active = currentSession
        if (stopped || active.userId.isNullOrBlank() || conversationId.isBlank()) return
        val apiKey = URLEncoder.encode(SupabaseConfig.API_KEY, "UTF-8")
        val url = SupabaseConfig.BASE_URL.replaceFirst("https://", "wss://").trimEnd('/') +
            "/realtime/v1/websocket?apikey=$apiKey&vsn=1.0.0"
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (stopped) { webSocket.close(1000, "Stopped"); return }
                socket = webSocket
                channelJoined = false
                reconnectDelayMs = 2_000L
                val postgresChanges = JSONArray()
                    .put(
                        JSONObject().put("event", "INSERT").put("schema", "public")
                            .put("table", "messages")
                            .put("filter", "conversation_id=eq.$conversationId")
                    )
                    .put(
                        JSONObject().put("event", "INSERT").put("schema", "public")
                            .put("table", "message_receipts")
                            .put("filter", "conversation_id=eq.$conversationId")
                    )
                    .put(
                        JSONObject().put("event", "UPDATE").put("schema", "public")
                            .put("table", "message_receipts")
                            .put("filter", "conversation_id=eq.$conversationId")
                    )
                if (!otherUserId.isNullOrBlank()) {
                    postgresChanges.put(
                        JSONObject().put("event", "INSERT").put("schema", "public")
                            .put("table", "user_presence")
                            .put("filter", "user_id=eq.$otherUserId")
                    )
                    postgresChanges.put(
                        JSONObject().put("event", "UPDATE").put("schema", "public")
                            .put("table", "user_presence")
                            .put("filter", "user_id=eq.$otherUserId")
                    )
                }
                val config = JSONObject()
                    .put("broadcast", JSONObject().put("ack", false).put("self", false))
                    .put("presence", JSONObject().put("key", ""))
                    .put("postgres_changes", postgresChanges)
                    .put("private", true)
                val join = JSONObject().put("topic", "realtime:messaging:conversation:$conversationId")
                    .put("event", "phx_join")
                    .put("payload", JSONObject().put("config", config).put("access_token", active.accessToken))
                    .put("ref", "1")
                    .put("join_ref", "1")
                webSocket.send(join.toString())
                handler.removeCallbacks(heartbeat)
                handler.postDelayed(heartbeat, 25_000L)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val message = JSONObject(text)
                    when (message.optString("event")) {
                        "postgres_changes" -> {
                            val data = message.optJSONObject("payload")?.optJSONObject("data")
                            val table = data?.optString("table").orEmpty()
                            when (table) {
                                "messages" -> {
                                    val record = data?.optJSONObject("record")
                                        ?: data?.optJSONObject("new")
                                    val accepted = record?.let { row ->
                                        runCatching { onMessageReceived(row) }.getOrDefault(false)
                                    } == true
                                    if (accepted) {
                                        // The message row is already authoritative. Delivery/read
                                        // progress arrives as its own message_receipts Realtime row;
                                        // do not add another REST round trip here.
                                        Log.d("TeddyMessagingTiming", "realtime_message_applied")
                                    } else {
                                        // Keep the established authoritative fetch as a safe
                                        // fallback until the conversation cache is initialized.
                                        scheduleMessageRefresh()
                                    }
                                }
                                "user_presence" -> handler.post {
                                    if (!stopped) onPresenceChanged()
                                }
                                "message_receipts" -> {
                                    val record = data?.optJSONObject("record")
                                        ?: data?.optJSONObject("new")
                                    val accepted = record?.let { row ->
                                        runCatching { onReceiptReceived(row) }.getOrDefault(false)
                                    } == true
                                    if (accepted) {
                                        Log.d("TeddyMessagingTiming", "realtime_receipt_applied")
                                    } else {
                                        val messageId = record?.optString("message_id").orEmpty()
                                        if (messageId.isNotBlank()) {
                                            Log.d("TeddyMessagingTiming", "realtime_receipt_fallback")
                                            scheduleReceiptRefresh(messageId)
                                        } else {
                                            scheduleMessageRefresh()
                                        }
                                    }
                                }
                                else -> {
                                    Log.d("TeddyMessagingTiming", "realtime_change_received table=$table")
                                    scheduleMessageRefresh()
                                }
                            }
                        }
                        "broadcast" -> {
                            val payload = message.optJSONObject("payload")
                            // Realtime server frames carry event + payload; the client-side
                            // "type" marker is not guaranteed to be echoed back.
                            if (payload?.optString("event") == "typing") {
                                val typing = payload.optJSONObject("payload")
                                val senderId = typing?.optString("user_id").orEmpty()
                                if (senderId.isNotBlank() && senderId != currentSession.userId) {
                                    val isTyping = typing?.optBoolean("is_typing", false) == true
                                    handler.post { if (!stopped) onTypingChanged(senderId, isTyping) }
                                }
                            }
                        }
                        "phx_reply" -> {
                            val payload = message.optJSONObject("payload")
                            if (payload?.optString("status") == "ok") {
                                reconnectDelayMs = 2_000L
                                if (message.optString("ref") == "1") {
                                    channelJoined = true
                                    Log.i("TeddyMessagingRealtime", "Private conversation channel joined")
                                    pendingTyping?.let { queued ->
                                        pendingTyping = null
                                        sendTypingFrame(queued)
                                    }
                                    scheduleMessageRefresh()
                                }
                            } else if (payload?.optString("status") == "error") {
                                Log.w("TeddyMessagingRealtime", "Private channel join rejected: ${payload}")
                                webSocket.close(1011, "Realtime join rejected")
                            }
                        }
                        "phx_error", "phx_close" -> {
                            val detail = message.optJSONObject("payload")?.toString().orEmpty().lowercase()
                            if (detail.contains("jwt") || detail.contains("token") ||
                                detail.contains("unauthorized") || detail.contains("expired")
                            ) refreshAndReconnect(active)
                            else webSocket.close(1011, "Realtime channel unavailable")
                        }
                    }
                } catch (_: Exception) { }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handler.removeCallbacks(heartbeat)
                channelJoined = false
                if (socket === webSocket) socket = null
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("TeddyMessagingRealtime", "Realtime WebSocket failed: HTTP ${response?.code ?: 0}", t)
                handler.removeCallbacks(heartbeat)
                channelJoined = false
                if (socket === webSocket) socket = null
                if (response?.code == 401) refreshAndReconnect(active) else scheduleReconnect()
            }
        })
    }

    private fun refreshAndReconnect(rejected: SupabaseSessionManager.Session) {
        if (stopped || refreshing) return
        refreshing = true
        SupabaseSessionManager.refreshAfterUnauthorized(rejected) { result ->
            refreshing = false
            val renewed = result.session
            if (result.success && renewed != null) {
                currentSession = renewed
                handler.removeCallbacks(heartbeat)
                socket?.close(1000, "Refreshing session")
                socket = null
                handler.postDelayed({ if (!stopped) connect() }, 300L)
            } else scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (stopped || refreshing) return
        val delay = reconnectDelayMs
        reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(30_000L)
        handler.postDelayed({ if (!stopped && socket == null) connect() }, delay)
    }
}
