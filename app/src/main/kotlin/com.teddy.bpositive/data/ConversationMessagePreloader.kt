package com.teddy.bpositive.data

import android.content.Context
import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Warms the encrypted message cache for the most recently active conversations
 * while the Chat List is visible. It never blocks the UI and never owns message
 * persistence, receipts, or realtime state; MessagingRepository remains the
 * single authority for those concerns.
 */
object ConversationMessagePreloader {
    private const val TAG = "TeddyChatPreloader"
    private const val PRELOAD_CONVERSATION_COUNT = 12
    private const val PAGE_SIZE = 30
    private const val RETRY_WINDOW_MS = 60_000L

    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val lastAttemptAt = ConcurrentHashMap<String, Long>()
    private val executor = ThreadPoolExecutor(
        2,
        2,
        30L,
        TimeUnit.SECONDS,
        ArrayBlockingQueue(12),
        { task -> Thread(task, "TeddyChatPreload").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )

    fun preload(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversations: List<MessagingHomeRepository.ConversationSummary>
    ) {
        val userId = session.userId?.takeIf { it.isNotBlank() } ?: return
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) return

        conversations.asSequence()
            .filter { it.conversationId.isNotBlank() && !it.lastMessageAt.isNullOrBlank() }
            .take(PRELOAD_CONVERSATION_COUNT)
            .forEach { conversation ->
                val key = "$userId|\${conversation.conversationId}"
                val now = android.os.SystemClock.elapsedRealtime()
                val previousAttempt = lastAttemptAt[key] ?: 0L
                if (now - previousAttempt < RETRY_WINDOW_MS || !inFlight.add(key)) return@forEach
                lastAttemptAt[key] = now

                runCatching {
                    executor.execute {
                        try {
                            val cached = MessagingRepository.cachedMessages(
                                context.applicationContext,
                                userId,
                                conversation.conversationId
                            )
                            val latestCachedAt = cached?.lastOrNull()?.createdAt
                            val cacheAlreadyWarm = cached != null &&
                                cached.size >= PAGE_SIZE &&
                                latestCachedAt == conversation.lastMessageAt

                            if (cacheAlreadyWarm) return@execute

                            MessagingRepository.loadMessages(
                                context = context.applicationContext,
                                session = session,
                                conversationId = conversation.conversationId,
                                pageLimit = PAGE_SIZE
                            ) { result ->
                                if (!result.success) {
                                    Log.d(TAG, "Preload deferred for conversation \${conversation.conversationId}: \${result.message}")
                                }
                            }
                        } catch (error: Exception) {
                            Log.w(TAG, "Could not preload conversation \${conversation.conversationId}.", error)
                        } finally {
                            inFlight.remove(key)
                        }
                    }
                }.onFailure { error ->
                    inFlight.remove(key)
                    lastAttemptAt.remove(key)
                    Log.w(TAG, "Preload queue rejected conversation \${conversation.conversationId}.", error)
                }
            }

        // Keep this small bookkeeping map bounded during long-lived sessions.
        if (lastAttemptAt.size > 256) {
            val cutoff = android.os.SystemClock.elapsedRealtime() - RETRY_WINDOW_MS * 2
            lastAttemptAt.entries.removeIf { it.value < cutoff }
        }
    }
}
