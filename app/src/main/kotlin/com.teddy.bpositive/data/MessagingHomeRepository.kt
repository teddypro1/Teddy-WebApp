package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** Authenticated conversation summaries and shared-conversation presence. */
object MessagingHomeRepository {
    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class ConversationSummary(
        val conversationId: String,
        val otherUserId: String,
        val displayName: String,
        val username: String?,
        val avatarUrl: String?,
        val lastMessageBody: String?,
        val lastMessageSenderId: String?,
        val lastMessageAt: String?,
        val unreadCount: Int,
        val isOnline: Boolean,
        val lastSeenAt: String?
    )

    data class Result(
        val success: Boolean,
        val conversations: List<ConversationSummary> = emptyList(),
        val message: String = ""
    )

    data class Presence(
        val isOnline: Boolean,
        val lastSeenAt: String?
    )

    private val conversationCache = mutableMapOf<String, List<ConversationSummary>>()

    @Synchronized
    fun cachedConversations(userId: String?): List<ConversationSummary>? {
        if (userId.isNullOrBlank()) return null
        return conversationCache[userId]
    }

    @Synchronized
    fun cacheConversations(userId: String?, conversations: List<ConversationSummary>) {
        if (userId.isNullOrBlank()) return
        conversationCache[userId] = conversations.toList()
    }

    fun loadConversations(
        session: SupabaseSessionManager.Session,
        onResult: (Result) -> Unit
    ) {
        loadConversations(session, false, onResult)
    }

    private fun loadConversations(
        session: SupabaseSessionManager.Session,
        retried: Boolean,
        onResult: (Result) -> Unit
    ) {
        Thread {
            val result = try {
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/list_my_conversations")
                    .addHeader("apikey", SupabaseConfig.API_KEY)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Accept", "application/json")
                    .post("{}".toRequestBody(jsonType))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                        Result(false, message = detail.ifBlank { "Could not load conversations. HTTP ${response.code}" })
                    } else {
                        val array = JSONArray(body)
                        val rows = (0 until array.length()).map { index ->
                            val item = array.getJSONObject(index)
                            ConversationSummary(
                                conversationId = item.getString("conversation_id"),
                                otherUserId = item.getString("other_user_id"),
                                displayName = item.optString("display_name").ifBlank { "Teddy user" },
                                username = item.nullableString("username"),
                                avatarUrl = item.nullableString("avatar_url"),
                                lastMessageBody = item.nullableString("last_message_body"),
                                lastMessageSenderId = item.nullableString("last_message_sender_id"),
                                lastMessageAt = item.nullableString("last_message_at"),
                                unreadCount = item.optInt("unread_count", 0),
                                isOnline = item.optBoolean("is_online", false),
                                lastSeenAt = item.nullableString("last_seen_at")
                            )
                        }
                        Result(true, rows)
                    }
                }
            } catch (error: Exception) {
                Result(false, message = "Could not load conversations: ${error.message ?: "Network error"}")
            }

            val expired = !result.success && (
                result.message.contains("JWT expired", true) ||
                result.message.contains("token is expired", true) ||
                result.message.contains("invalid JWT", true)
            )
            if (!retried && expired) {
                SupabaseSessionManager.refreshAfterUnauthorized(session) { refresh ->
                    val renewed = refresh.session
                    if (refresh.success && renewed != null) loadConversations(renewed, true, onResult)
                    else mainHandler.post {
                        onResult(Result(false, message = "Session refresh failed: ${refresh.message}"))
                    }
                }
            } else mainHandler.post { onResult(result) }
        }.start()
    }

    fun loadPresence(
        session: SupabaseSessionManager.Session,
        otherUserId: String,
        onResult: (Presence?) -> Unit
    ) {
        Thread {
            val result = try {
                val id = URLEncoder.encode(otherUserId, "UTF-8")
                val url = "${SupabaseConfig.BASE_URL}/rest/v1/user_presence?select=is_online,last_seen_at,updated_at&user_id=eq.$id&limit=1"
                val request = Request.Builder().url(url)
                    .addHeader("apikey", SupabaseConfig.API_KEY)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null
                    else {
                        val rows = JSONArray(response.body?.string().orEmpty())
                        if (rows.length() == 0) Presence(false, null)
                        else {
                            val item = rows.getJSONObject(0)
                            val updatedAt = item.nullableString("updated_at")
                                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
                            val storedOnline = item.optBoolean("is_online", false)
                            val fresh = updatedAt?.isAfter(Instant.now().minusSeconds(90)) == true
                            val lastSeen = item.nullableString("last_seen_at")
                                ?: if (storedOnline && !fresh) item.nullableString("updated_at") else null
                            Presence(storedOnline && fresh, lastSeen)
                        }
                    }
                }
            } catch (_: Exception) { null }
            mainHandler.post { onResult(result) }
        }.start()
    }

    private val presenceExecutor = Executors.newSingleThreadExecutor()
    private val presenceRequestVersion = AtomicLong(0L)

    /**
     * Serialize presence writes and discard stale retries. Lifecycle callbacks can
     * issue ON_PAUSE/ON_RESUME updates close together; parallel requests could
     * otherwise let an older offline write overwrite a newer online heartbeat.
     */
    fun setPresence(session: SupabaseSessionManager.Session, isOnline: Boolean) {
        val requestVersion = presenceRequestVersion.incrementAndGet()
        presenceExecutor.execute {
            if (presenceRequestVersion.get() != requestVersion) return@execute
            val responseCode = setPresenceRequest(session, isOnline)
            if (responseCode == 401) {
                SupabaseSessionManager.refreshAfterUnauthorized(session) { refresh ->
                    val renewed = refresh.session
                    if (refresh.success && renewed != null &&
                        presenceRequestVersion.get() == requestVersion
                    ) {
                        presenceExecutor.execute {
                            if (presenceRequestVersion.get() == requestVersion) {
                                val retryCode = setPresenceRequest(renewed, isOnline)
                                if (retryCode !in 200..299) {
                                    Log.w("TeddyPresence", "Presence retry failed: HTTP $retryCode")
                                }
                            }
                        }
                    }
                }
            } else if (responseCode !in 200..299) {
                Log.w("TeddyPresence", "Presence update failed: HTTP $responseCode")
            }
        }
    }

    private fun setPresenceRequest(
        session: SupabaseSessionManager.Session,
        isOnline: Boolean
    ): Int {
        return try {
            val payload = JSONObject().put("p_is_online", isOnline).toString().toRequestBody(jsonType)
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/set_my_presence")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .post(payload).build()
            client.newCall(request).execute().use { it.code }
        } catch (error: Exception) {
            Log.w("TeddyPresence", "Presence request failed", error)
            0
        }
    }

    private fun JSONObject.nullableString(key: String): String? {
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }
}

/** Keeps the signed-in app presence fresh while its Activity is foregrounded. */
object UserPresenceManager {
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var activeSession: SupabaseSessionManager.Session? = null

    private val heartbeat = object : Runnable {
        override fun run() {
            val session = activeSession ?: return
            MessagingHomeRepository.setPresence(session, true)
            handler.postDelayed(this, 45_000L)
        }
    }

    @Synchronized
    fun start(session: SupabaseSessionManager.Session) {
        if (activeSession?.userId == session.userId && activeSession?.accessToken == session.accessToken) {
            return
        }
        activeSession?.let { MessagingHomeRepository.setPresence(it, false) }
        handler.removeCallbacks(heartbeat)
        activeSession = session
        MessagingHomeRepository.setPresence(session, true)
        handler.postDelayed(heartbeat, 45_000L)
    }

    @Synchronized
    fun stop(session: SupabaseSessionManager.Session) {
        if (activeSession?.userId != session.userId || activeSession?.accessToken != session.accessToken) return
        handler.removeCallbacks(heartbeat)
        activeSession = null
        MessagingHomeRepository.setPresence(session, false)
    }
}
