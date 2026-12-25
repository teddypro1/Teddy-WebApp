package com.teddy.bpositive.data

import android.content.Context
import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Low-priority local-only warm-up for recent conversations.
 *
 * It never starts network history/call-history requests. Active chat cache reads use
 * a separate higher-priority executor in MessagingRepository.
 */
object ConversationMessagePreloader {
    private const val TAG = "TeddyChatPreloader"
    private const val PRELOAD_CONVERSATION_COUNT = 12
    private const val PAGE_SIZE = 30
    private const val RETRY_WINDOW_MS = 60_000L

    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val lastAttemptAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var activeConversationKey: String? = null

    private val executor = ThreadPoolExecutor(
        1, 1, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(12),
        { task ->
            Thread(task, "TeddyChatPreload").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        },
        ThreadPoolExecutor.AbortPolicy()
    )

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

        conversations.asSequence()
            .filter { it.conversationId.isNotBlank() && !it.lastMessageAt.isNullOrBlank() }
            .take(PRELOAD_CONVERSATION_COUNT)
            .forEach { conversation ->
                val key = "$userId|${conversation.conversationId}"
                if (activeConversationKey == key) return@forEach
                val now = android.os.SystemClock.elapsedRealtime()
                val previousAttempt = lastAttemptAt[key] ?: 0L
                if (now - previousAttempt < RETRY_WINDOW_MS || !inFlight.add(key)) return@forEach
                lastAttemptAt[key] = now

                runCatching {
                    executor.execute {
                        if (activeConversationKey == key) {
                            inFlight.remove(key)
                            return@execute
                        }
                        MessagingRepository.preloadCachedMessagesAsync(
                            context.applicationContext, userId, conversation.conversationId
                        ) { cached ->
                            val warm = cached != null && cached.size >= PAGE_SIZE &&
                                cached.lastOrNull()?.createdAt == conversation.lastMessageAt
                            if (!warm) {
                                Log.d(TAG, "Local cache warmed for conversation ${conversation.conversationId}: ${cached?.size ?: 0} rows")
                            }
                            inFlight.remove(key)
                        }
                    }
                }.onFailure { error ->
                    inFlight.remove(key)
                    lastAttemptAt.remove(key)
                    Log.w(TAG, "Preload queue rejected conversation ${conversation.conversationId}", error)
                }
            }

        if (lastAttemptAt.size > 256) {
            val cutoff = android.os.SystemClock.elapsedRealtime() - RETRY_WINDOW_MS * 2
            lastAttemptAt.entries.removeIf { it.value < cutoff }
        }
    }
}
