package com.teddy.bpositive.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import com.teddy.bpositive.messaging.domain.MessageDeliveryEvent
import com.teddy.bpositive.messaging.domain.MessageDeliverySnapshot
import com.teddy.bpositive.messaging.domain.MessageDeliveryStateMachine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Authenticated conversation summaries and shared-conversation presence. */
object MessagingHomeRepository {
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
        val lastSeenAt: String?,
        val lastMessageId: String? = null,
        val lastMessageClientMessageId: String? = null,
        val lastMessageRecipientCount: Int = 0,
        val lastMessageDeliveredCount: Int = 0,
        val lastMessageReadCount: Int = 0,
        val lastMessageStatus: MessageDeliveryStatus? = null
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

    // One observable in-memory source of truth per signed-in account. SQLite remains
    // the encrypted durable snapshot used only for cold-start/offline hydration.
    private val conversationStates = mutableMapOf<String, MutableStateFlow<List<ConversationSummary>?>>()
    private val emptyConversationState: StateFlow<List<ConversationSummary>?> =
        MutableStateFlow<List<ConversationSummary>?>(null).asStateFlow()
    // Every network snapshot is tagged when its request starts. Only the newest
    // request for an account may publish, so a slow response cannot roll state back.
    private val conversationLoadGeneration = mutableMapOf<String, Long>()
    private val conversationCacheExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyConversationCache").apply { isDaemon = true }
    }

    @Synchronized
    private fun conversationStateLocked(userId: String): MutableStateFlow<List<ConversationSummary>?> =
        conversationStates.getOrPut(userId) { MutableStateFlow<List<ConversationSummary>?>(null) }

    /** Read-only, user-scoped conversation state for lifecycle-aware UI collection. */
    fun conversationSummariesFlow(userId: String?): StateFlow<List<ConversationSummary>?> {
        if (userId.isNullOrBlank()) return emptyConversationState
        return synchronized(this) { conversationStateLocked(userId).asStateFlow() }
    }

    @Synchronized
    fun inMemoryCachedConversations(userId: String?): List<ConversationSummary>? {
        if (userId.isNullOrBlank()) return null
        return conversationStates[userId]?.value
    }

    fun loadCachedConversationsAsync(context: Context, userId: String?, onResult: (List<ConversationSummary>?) -> Unit) {
        if (userId.isNullOrBlank()) {
            mainHandler.post { onResult(null) }
            return
        }
        // A disk read is only a cold-start fallback. It must never replace a newer
        // in-memory snapshot that arrived while the disk read was running.
        val memorySnapshot = inMemoryCachedConversations(userId)
        if (memorySnapshot != null) {
            mainHandler.post { onResult(memorySnapshot) }
            return
        }
        conversationCacheExecutor.execute {
            val persisted = runCatching {
                MessagingLocalStore.loadConversations(context.applicationContext, userId)
            }.getOrNull()
            val cached = synchronized(this) {
                val state = conversationStateLocked(userId)
                state.value ?: persisted?.also { state.value = it }
            }
            mainHandler.post { onResult(cached) }
        }
    }

    fun cachedConversations(context: Context, userId: String?): List<ConversationSummary>? {
        if (userId.isNullOrBlank()) return null
        inMemoryCachedConversations(userId)?.let { return it }
        val persisted = runCatching {
            MessagingLocalStore.loadConversations(context.applicationContext, userId)
        }.getOrNull()
        return synchronized(this) {
            val state = conversationStateLocked(userId)
            state.value ?: persisted?.also { state.value = it }
        }
    }

    @Synchronized
    fun cacheConversations(
        context: Context,
        userId: String?,
        conversations: List<ConversationSummary>
    ) {
        if (userId.isNullOrBlank()) return
        conversationLoadGeneration[userId] = (conversationLoadGeneration[userId] ?: 0L) + 1L
        val snapshot = conversations.toList()
        conversationStateLocked(userId).update { snapshot }
        runCatching {
            MessagingLocalStore.saveConversations(context, userId, snapshot)
        }.onFailure {
            Log.w("TeddyMessagingCache", "Could not persist conversation summaries; keeping the in-memory list.", it)
        }
    }

    /**
     * Publishes a known newest message directly into the shared Chat List summary.
     * Realtime, message-history hydration and the optimistic outbox all use this
     * same path, so leaving a chat never depends on a later summary REST response.
     */
    @Synchronized
    fun applyMessagePreview(
        context: Context,
        userId: String?,
        conversationId: String,
        messageId: String,
        clientMessageId: String?,
        senderId: String,
        body: String,
        createdAt: String,
        recipientCount: Int = 0,
        deliveredCount: Int = 0,
        readCount: Int = 0,
        deliveryStatus: MessageDeliveryStatus? = null,
        persist: Boolean = true
    ) {
        if (userId.isNullOrBlank() || conversationId.isBlank() ||
            messageId.isBlank() || senderId.isBlank() || body.isBlank() || createdAt.isBlank()
        ) return

        val state = conversationStates[userId] ?: return
        val rows = state.value ?: return
        val index = rows.indexOfFirst { it.conversationId == conversationId }
        if (index < 0) return

        val previous = rows[index]
        val sameMessage = previous.lastMessageId == messageId ||
            (!clientMessageId.isNullOrBlank() &&
                previous.lastMessageClientMessageId == clientMessageId)
        val previousTime = parseConversationTimestamp(previous.lastMessageAt)
        val incomingTime = parseConversationTimestamp(createdAt)
        if (!sameMessage && previousTime != null &&
            (incomingTime == null || incomingTime.isBefore(previousTime))
        ) return

        val outgoing = senderId == userId
        val mergedRecipientCount = if (sameMessage) {
            maxOf(previous.lastMessageRecipientCount, recipientCount)
        } else if (outgoing) maxOf(1, recipientCount) else recipientCount
        val mergedDeliveredCount = if (sameMessage) {
            maxOf(previous.lastMessageDeliveredCount, deliveredCount)
        } else deliveredCount
        val mergedReadCount = if (sameMessage) {
            maxOf(previous.lastMessageReadCount, readCount)
        } else readCount
        val mergedStatus = if (!outgoing) null else if (!sameMessage) {
            deliveryStatus ?: MessageDeliveryStatus.SENT
        } else {
            val current = MessageDeliverySnapshot(
                status = previous.lastMessageStatus ?: MessageDeliveryStatus.SENT,
                recipientCount = maxOf(previous.lastMessageRecipientCount, mergedRecipientCount),
                deliveredCount = maxOf(previous.lastMessageDeliveredCount, mergedDeliveredCount),
                readCount = maxOf(previous.lastMessageReadCount, mergedReadCount)
            )
            when (deliveryStatus) {
                MessageDeliveryStatus.PENDING -> current.status
                MessageDeliveryStatus.DELIVERED,
                MessageDeliveryStatus.READ -> MessageDeliveryStateMachine.transition(
                    current,
                    MessageDeliveryEvent.ReceiptsObserved(
                        recipientCount = maxOf(1, mergedRecipientCount),
                        deliveredCount = mergedDeliveredCount,
                        readCount = mergedReadCount
                    )
                ).status
                MessageDeliveryStatus.SENT, null -> MessageDeliveryStateMachine.transition(
                    current,
                    MessageDeliveryEvent.ServerAccepted
                ).status
            }
        }
        val updated = previous.copy(
            lastMessageBody = body,
            lastMessageSenderId = senderId,
            lastMessageAt = createdAt,
            lastMessageId = messageId,
            lastMessageClientMessageId = clientMessageId
                ?: if (sameMessage) previous.lastMessageClientMessageId else null,
            lastMessageRecipientCount = mergedRecipientCount,
            lastMessageDeliveredCount = mergedDeliveredCount,
            lastMessageReadCount = mergedReadCount,
            lastMessageStatus = mergedStatus
        )
        val next = rows.toMutableList().also { it[index] = updated }
            .sortedWith { left, right ->
                val leftTime = parseConversationTimestamp(left.lastMessageAt)
                val rightTime = parseConversationTimestamp(right.lastMessageAt)
                when {
                    leftTime != null && rightTime != null -> rightTime.compareTo(leftTime)
                    leftTime != null -> -1
                    rightTime != null -> 1
                    else -> 0
                }
            }

        // A local/Realtime message is newer knowledge than any summary request
        // already in flight; invalidate that request before publishing this row.
        conversationLoadGeneration[userId] = (conversationLoadGeneration[userId] ?: 0L) + 1L
        state.value = next
        if (persist) {
            conversationCacheExecutor.execute {
                runCatching {
                    MessagingLocalStore.saveConversations(context.applicationContext, userId, next)
                }.onFailure {
                    Log.w("TeddyMessagingCache", "Could not persist message preview; keeping the in-memory list.", it)
                }
            }
        }
    }

    /** Publishes the newest terminal call into the existing chat-list preview cache. */
    @Synchronized
    fun applyAudioCallPreview(context: Context, userId: String?, conversationId: String,
        callerId: String, calleeId: String, status: String, createdAt: String) {
        if (userId.isNullOrBlank() || conversationId.isBlank() || callerId.isBlank() ||
            calleeId.isBlank() || createdAt.isBlank()) return
        val state = conversationStates[userId] ?: return
        val rows = state.value ?: return
        val index = rows.indexOfFirst { it.conversationId == conversationId }
        if (index < 0) return
        val previous = rows[index]
        val previousTime = parseConversationTimestamp(previous.lastMessageAt)
        val callTime = parseConversationTimestamp(createdAt)
        if (previousTime != null && callTime != null && previousTime.isAfter(callTime)) return
        val missedForRecipient = status == "missed" && userId == calleeId
        val updated = previous.copy(
            lastMessageBody = if (missedForRecipient) "__TEDDY_MISSED_VOICE_CALL__" else "__TEDDY_VOICE_CALL__",
            lastMessageSenderId = callerId, lastMessageAt = createdAt, lastMessageId = null,
            lastMessageClientMessageId = null, lastMessageRecipientCount = 0,
            lastMessageDeliveredCount = 0, lastMessageReadCount = 0, lastMessageStatus = null
        )
        val next = rows.toMutableList().also { it[index] = updated }.sortedWith { left, right ->
            val lt = parseConversationTimestamp(left.lastMessageAt)
            val rt = parseConversationTimestamp(right.lastMessageAt)
            when {
                lt != null && rt != null -> rt.compareTo(lt)
                lt != null -> -1
                rt != null -> 1
                else -> 0
            }
        }
        conversationLoadGeneration[userId] = (conversationLoadGeneration[userId] ?: 0L) + 1L
        state.value = next
        conversationCacheExecutor.execute {
            runCatching { MessagingLocalStore.saveConversations(context.applicationContext, userId, next) }
                .onFailure { Log.w("TeddyMessagingCache", "Could not persist audio-call preview.", it) }
        }
    }

    fun applyRealtimeMessagePreview(context: Context, userId: String?, record: JSONObject) {
        applyMessagePreview(
            context = context,
            userId = userId,
            conversationId = record.optString("conversation_id"),
            messageId = record.optString("id"),
            clientMessageId = record.optString("client_message_id")
                .takeIf { it.isNotBlank() && it != "null" },
            senderId = record.optString("sender_id"),
            body = record.optString("body"),
            createdAt = record.optString("created_at")
        )
    }

    @Synchronized
    private fun beginConversationLoad(userId: String?): Long {
        if (userId.isNullOrBlank()) return 0L
        val next = (conversationLoadGeneration[userId] ?: 0L) + 1L
        conversationLoadGeneration[userId] = next
        return next
    }

    @Synchronized
    private fun isCurrentConversationLoad(userId: String?, requestGeneration: Long): Boolean {
        if (userId.isNullOrBlank()) return false
        return conversationLoadGeneration[userId] == requestGeneration
    }

    @Synchronized
    private fun publishConversationSnapshot(
        context: Context,
        userId: String?,
        requestGeneration: Long,
        incoming: List<ConversationSummary>
    ): List<ConversationSummary>? {
        if (userId.isNullOrBlank()) return null
        if (conversationLoadGeneration[userId] != requestGeneration) {
            // A newer request or local cache write has already superseded this response.
            return conversationStateLocked(userId).value
        }

        val state = conversationStateLocked(userId)
        state.update { current -> mergeNewerCachedPreviews(current.orEmpty(), incoming) }
        val merged = state.value.orEmpty()
        runCatching {
            MessagingLocalStore.saveConversations(context, userId, merged)
        }.onFailure {
            Log.w("TeddyMessagingCache", "Could not persist conversation summaries; keeping the in-memory list.", it)
        }
        return merged
    }

    private fun mergeNewerCachedPreviews(
        cached: List<ConversationSummary>,
        incoming: List<ConversationSummary>
    ): List<ConversationSummary> {
        if (cached.isEmpty()) return incoming.toList()
        val cachedById = cached.associateBy { it.conversationId }
        return incoming.map { fresh ->
            val previous = cachedById[fresh.conversationId] ?: return@map fresh
            val previousTime = parseConversationTimestamp(previous.lastMessageAt)
            val freshTime = parseConversationTimestamp(fresh.lastMessageAt)
            if (previousTime != null && (freshTime == null || previousTime.isAfter(freshTime))) {
                // Preserve only the newer message-preview identity/content/status. Unread
                // count and presence remain server-authoritative and may legitimately fall
                // when the user opens the conversation or a recipient goes offline.
                fresh.copy(
                    lastMessageBody = previous.lastMessageBody,
                    lastMessageSenderId = previous.lastMessageSenderId,
                    lastMessageAt = previous.lastMessageAt,
                    lastMessageId = previous.lastMessageId,
                    lastMessageClientMessageId = previous.lastMessageClientMessageId,
                    lastMessageRecipientCount = previous.lastMessageRecipientCount,
                    lastMessageDeliveredCount = previous.lastMessageDeliveredCount,
                    lastMessageReadCount = previous.lastMessageReadCount,
                    lastMessageStatus = previous.lastMessageStatus
                )
            } else fresh
        }.sortedWith { left, right ->
            val leftTime = parseConversationTimestamp(left.lastMessageAt)
            val rightTime = parseConversationTimestamp(right.lastMessageAt)
            when {
                leftTime != null && rightTime != null -> rightTime.compareTo(leftTime)
                leftTime != null -> -1
                rightTime != null -> 1
                else -> 0
            }
        }
    }

    private fun parseConversationTimestamp(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching { Instant.parse(value) }.getOrNull()
            ?: runCatching { java.time.OffsetDateTime.parse(value).toInstant() }.getOrNull()
    }

    fun loadConversations(
        context: Context,
        session: SupabaseSessionManager.Session,
        onResult: (Result) -> Unit
    ) {
        val generation = beginConversationLoad(session.userId)
        loadConversations(context, session, false, generation, onResult)
    }

    private fun loadConversations(
        context: Context,
        session: SupabaseSessionManager.Session,
        retried: Boolean,
        requestGeneration: Long,
        onResult: (Result) -> Unit
    ) {
        Thread {
            val result = try {
                val request = MessagingSupabaseTransport.conversationSummaries(session)
                MessagingSupabaseTransport.execute(request).use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                        Result(false, message = detail.ifBlank {
                            "Could not load conversations. HTTP ${response.code}"
                        })
                    } else {
                        val array = JSONArray(body)
                        val rows = (0 until array.length()).map { index ->
                            val item = array.getJSONObject(index)
                            val senderId = item.nullableString("last_message_sender_id")
                            val lastMessageId = item.nullableString("last_message_id")
                            val recipientCount = item.optInt("last_message_recipient_count", 0)
                            val deliveredCount = item.optInt("last_message_delivered_count", 0)
                            val readCount = item.optInt("last_message_read_count", 0)
                            val outgoingStatus = if (
                                senderId == session.userId && lastMessageId != null
                            ) MessageDeliveryStateMachine.fromServerReceipts(
                                recipientCount = recipientCount,
                                deliveredCount = deliveredCount,
                                readCount = readCount
                            ).status else null

                            ConversationSummary(
                                conversationId = item.getString("conversation_id"),
                                otherUserId = item.getString("other_user_id"),
                                displayName = item.optString("display_name").ifBlank { "Teddy user" },
                                username = item.nullableString("username"),
                                avatarUrl = item.nullableString("avatar_url"),
                                lastMessageBody = item.nullableString("last_message_body"),
                                lastMessageSenderId = senderId,
                                lastMessageAt = item.nullableString("last_message_at"),
                                unreadCount = item.optInt("unread_count", 0),
                                isOnline = item.optBoolean("is_online", false),
                                lastSeenAt = item.nullableString("last_seen_at"),
                                lastMessageId = lastMessageId,
                                lastMessageClientMessageId = item.nullableString("last_message_client_message_id"),
                                lastMessageRecipientCount = recipientCount,
                                lastMessageDeliveredCount = deliveredCount,
                                lastMessageReadCount = readCount,
                                lastMessageStatus = outgoingStatus
                            )
                        }
                        val mergedRows = session.userId?.let {
                            mergePendingPreviews(context, it, rows)
                        } ?: rows
                        Result(true, mergedRows)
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
                    if (refresh.success && renewed != null) {
                        loadConversations(context, renewed, true, requestGeneration, onResult)
                    } else mainHandler.post {
                        if (isCurrentConversationLoad(session.userId, requestGeneration)) {
                            onResult(Result(false, message = "Session refresh failed: ${refresh.message}"))
                        }
                    }
                }
            } else if (result.success) {
                val published = publishConversationSnapshot(
                    context,
                    session.userId,
                    requestGeneration,
                    result.conversations
                )
                // If this request was superseded before any cache existed, do not publish
                // its stale result to a screen-local state holder.
                if (published != null) {
                    mainHandler.post { onResult(Result(true, published)) }
                }
            } else {
                mainHandler.post {
                    if (isCurrentConversationLoad(session.userId, requestGeneration)) {
                        onResult(result)
                    }
                }
            }
        }.start()
    }

    private fun mergePendingPreviews(
        context: Context,
        userId: String,
        conversations: List<ConversationSummary>
    ): List<ConversationSummary> {
        val latestPendingByConversation = runCatching {
            MessagingLocalStore.pendingMessages(context, userId)
        }.getOrDefault(emptyList()).groupBy { it.conversationId }
            .mapValues { (_, messages) -> messages.maxByOrNull { it.createdAt } }

        return conversations.map { conversation ->
            val pending = latestPendingByConversation[conversation.conversationId] ?: return@map conversation
            if (conversation.lastMessageAt != null && pending.createdAt < conversation.lastMessageAt) {
                return@map conversation
            }
            conversation.copy(
                lastMessageBody = pending.body,
                lastMessageSenderId = pending.senderId,
                lastMessageAt = pending.createdAt,
                lastMessageClientMessageId = pending.clientMessageId,
                lastMessageStatus = MessageDeliveryStatus.PENDING,
                lastMessageRecipientCount = maxOf(1, pending.recipientCount),
                lastMessageDeliveredCount = 0,
                lastMessageReadCount = 0
            )
        }
    }

    fun loadPresence(
        session: SupabaseSessionManager.Session,
        otherUserId: String,
        onResult: (Presence?) -> Unit
    ) {
        Thread {
            val result = try {
                val request = MessagingSupabaseTransport.presence(session, otherUserId)
                MessagingSupabaseTransport.execute(request).use { response ->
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
            } catch (_: Exception) {
                null
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    private val presenceExecutor = Executors.newSingleThreadExecutor()
    private val presenceRequestVersion = AtomicLong(0L)

    /** Serialize presence writes and discard stale retries from older lifecycle events. */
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
            val request = MessagingSupabaseTransport.setPresence(session, isOnline)
            MessagingSupabaseTransport.execute(request).use { it.code }
        } catch (error: Exception) {
            Log.w("TeddyPresence", "Presence request failed", error)
            0
        }
    }

    private fun JSONObject.nullableString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }
}

/** Keeps the signed-in app presence fresh and retries the durable message outbox. */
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
