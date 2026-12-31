package com.teddy.bpositive.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Downloads recent conversation messages for offline reading. Queue state is main-thread confined. */
object ConversationMessagePreloader {
    private const val PAGE_SIZE = 30
    private const val RETRY_WINDOW_MS = 60_000L
    private const val GAP_MS = 150L

    private data class Job(
        val generation: Long,
        val context: Context,
        val session: SupabaseSessionManager.Session,
        val userId: String,
        val conversationId: String,
        val lastMessageAt: String
    )

    private val handler = Handler(Looper.getMainLooper())
    private val queue = LinkedHashMap<String, Job>()
    private val synced = mutableMapOf<String, String>()
    private val lastAttemptAt = mutableMapOf<String, Long>()
    private var activeUserId: String? = null
    private var generation = 0L
    private var isRunning = false

    @Volatile private var activeConversationKey: String? = null

    /** Invalidate queued work whenever the authenticated account changes or signs out. */
    fun setSession(userId: String?) {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "ConversationMessagePreloader.setSession must run on the main thread"
        }
        val normalized = userId?.takeIf { it.isNotBlank() }
        if (activeUserId == normalized) return
        activeUserId = normalized
        generation++
        queue.clear()
        synced.clear()
        lastAttemptAt.clear()
        isRunning = false
        if (normalized == null) activeConversationKey = null
    }

    fun setActiveConversation(userId: String?, conversationId: String?) {
        activeConversationKey = if (userId.isNullOrBlank() || conversationId.isNullOrBlank()) {
            null
        } else "$" + "{userId}|$" + "{conversationId}"
    }

    fun hasActiveConversation(): Boolean = activeConversationKey != null

    fun clearActiveConversation(userId: String?, conversationId: String?) {
        val key = if (userId.isNullOrBlank() || conversationId.isNullOrBlank()) null
            else "$" + "{userId}|$" + "{conversationId}"
        if (activeConversationKey == key) activeConversationKey = null
    }

    fun preload(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversations: List<MessagingHomeRepository.ConversationSummary>
    ) {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "ConversationMessagePreloader.preload must run on the main thread"
        }
        val userId = session.userId?.takeIf { it.isNotBlank() } ?: return
        setSession(userId)
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) return
        val now = SystemClock.elapsedRealtime()
        val currentGeneration = generation

        conversations.forEach { conversation ->
            val lastMessageAt = conversation.lastMessageAt
            if (conversation.conversationId.isBlank() || lastMessageAt.isNullOrBlank()) return@forEach
            val key = "$" + "{userId}|$" + "{conversation.conversationId}"
            if (synced[key] == lastMessageAt) return@forEach
            val previousAttempt = lastAttemptAt[key]
            if (previousAttempt != null && now - previousAttempt < RETRY_WINDOW_MS) return@forEach
            queue[key] = Job(
                currentGeneration, context.applicationContext, session, userId,
                conversation.conversationId, lastMessageAt
            )
        }
        if (!isRunning) runNext()
    }

    private fun runNext() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val key = queue.keys.firstOrNull()
        val job = key?.let { queue.remove(it) }
        if (key == null || job == null) {
            isRunning = false
            return
        }
        val jobKey = key
        if (job.generation != generation || job.userId != activeUserId) {
            runNext()
            return
        }
        if (!com.teddy.bpositive.utils.hasValidatedInternet(job.context)) {
            queue.clear()
            isRunning = false
            return
        }
        isRunning = true
        if (activeConversationKey == key) {
            scheduleNext(job.generation)
            return
        }

        MessagingRepository.loadCachedMessagesAsync(job.context, job.userId, job.conversationId) { cached ->
            if (job.generation != generation || job.userId != activeUserId) return@loadCachedMessagesAsync
            if (cached != null && cached.size >= PAGE_SIZE &&
                cached.lastOrNull()?.createdAt == job.lastMessageAt) {
                synced[jobKey] = job.lastMessageAt
                scheduleNext(job.generation)
            } else {
                lastAttemptAt[jobKey] = SystemClock.elapsedRealtime()
                MessagingRepository.loadMessages(
                    job.context, job.session, job.conversationId, PAGE_SIZE
                ) { result ->
                    if (job.generation != generation || job.userId != activeUserId) return@loadMessages
                    if (result.historyPageLoaded) synced[jobKey] = job.lastMessageAt
                    scheduleNext(job.generation)
                }
            }
        }
    }

    private fun scheduleNext(expectedGeneration: Long) {
        handler.postDelayed({
            if (expectedGeneration != generation) return@postDelayed
            runNext()
        }, GAP_MS)
    }
}
