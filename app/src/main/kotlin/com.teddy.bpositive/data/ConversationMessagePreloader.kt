package com.teddy.bpositive.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Downloads the newest messages of every started conversation, one at a time, so they
 * can be read offline. MessagingRepository.loadMessages saves them encrypted on disk.
 *
 * Call [preload] on the main thread.
 */
object ConversationMessagePreloader {
    private const val PAGE_SIZE = 30
    private const val RETRY_WINDOW_MS = 60_000L
    private const val GAP_MS = 150L

    private data class Job(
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
    private var isRunning = false

    @Volatile
    private var activeConversationKey: String? = null

    fun setActiveConversation(userId: String?, conversationId: String?) {
        activeConversationKey = if (userId.isNullOrBlank() || conversationId.isNullOrBlank()) {
            null
        } else "$userId|$conversationId"
    }

    fun hasActiveConversation(): Boolean = activeConversationKey != null

    fun clearActiveConversation(userId: String?, conversationId: String?) {
        val key = if (userId.isNullOrBlank() || conversationId.isNullOrBlank()) null
            else "$userId|$conversationId"
        if (activeConversationKey == key) activeConversationKey = null
    }

    fun preload(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversations: List<MessagingHomeRepository.ConversationSummary>
    ) {
        val userId = session.userId?.takeIf { it.isNotBlank() } ?: return
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) return
        val now = SystemClock.elapsedRealtime()

        conversations.forEach { conversation ->
            val lastMessageAt = conversation.lastMessageAt
            if (conversation.conversationId.isBlank() || lastMessageAt.isNullOrBlank()) return@forEach
            val key = "$userId|${conversation.conversationId}"
            if (synced[key] == lastMessageAt) return@forEach
            val previousAttempt = lastAttemptAt[key]
            if (previousAttempt != null && now - previousAttempt < RETRY_WINDOW_MS) return@forEach
            queue[key] = Job(
                context.applicationContext, session, userId, conversation.conversationId, lastMessageAt
            )
        }
        if (!isRunning) runNext()
    }

    private fun runNext() {
        val key = queue.keys.firstOrNull()
        val job = key?.let { queue.remove(it) }
        if (key == null || job == null || !com.teddy.bpositive.utils.hasValidatedInternet(job.context)) {
            queue.clear()
            isRunning = false
            return
        }
        isRunning = true
        // The open chat loads its own history.
        if (activeConversationKey == key) {
            scheduleNext()
            return
        }
        MessagingRepository.loadCachedMessagesAsync(job.context, job.userId, job.conversationId) { cached ->
            if (cached != null && cached.size >= PAGE_SIZE && cached.last().createdAt == job.lastMessageAt) {
                synced[key] = job.lastMessageAt
                scheduleNext()
            } else {
                lastAttemptAt[key] = SystemClock.elapsedRealtime()
                MessagingRepository.loadMessages(
                    job.context, job.session, job.conversationId, PAGE_SIZE
                ) { result ->
                    if (result.historyPageLoaded) synced[key] = job.lastMessageAt
                    scheduleNext()
                }
            }
        }
    }

    private fun scheduleNext() {
        handler.postDelayed({ runNext() }, GAP_MS)
    }
}
