package com.teddy.bpositive.app.messaging

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.teddy.bpositive.ChatNotificationRoute
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.MessagingHomeRealtimeSubscription
import com.teddy.bpositive.data.SupabaseSessionManager
import kotlinx.coroutines.delay

/**
 * Owns app-level Messaging effects: one authenticated Realtime subscription,
 * conversation-summary reconciliation, unread badge updates and notification routing.
 *
 * Navigation state remains owned by [TeddyNotesApp] and is updated through callbacks.
 */
@Composable
fun MessagingNavigationEffects(
    context: Context,
    session: SupabaseSessionManager.Session?,
    currentUserId: String?,
    selectedTab: String,
    pendingChatNotification: ChatNotificationRoute?,
    onUnreadCountChange: (Int) -> Unit,
    onConversationListRefresh: () -> Unit,
    onOpenNotificationConversation: (
        MessagingHomeRepository.ConversationSummary,
        String
    ) -> Unit,
    onClearPendingNotification: (ChatNotificationRoute) -> Unit
) {
    val latestUserId = androidx.compose.runtime.rememberUpdatedState(currentUserId)

    // Invalidate queued preloads immediately when the authenticated account changes.
    DisposableEffect(session?.userId) {
        com.teddy.bpositive.data.ConversationMessagePreloader.setSession(session?.userId)
        onDispose { }
    }
    val latestUnreadCountChange = androidx.compose.runtime.rememberUpdatedState(onUnreadCountChange)
    val latestConversationListRefresh = androidx.compose.runtime.rememberUpdatedState(onConversationListRefresh)

    fun refreshConversationSummaries(currentSession: SupabaseSessionManager.Session) {
        MessagingHomeRepository.loadConversations(context, currentSession) { result ->
            if (latestUserId.value != currentSession.userId || !result.success) return@loadConversations
            latestUnreadCountChange.value(
                result.conversations.sumOf { it.unreadCount.coerceAtLeast(0) }
            )
            // loadConversations updates the shared in-memory + encrypted disk cache first.
            // The screen observes this token and renders that cache without another REST call.
            latestConversationListRefresh.value()
        }
    }

    // One user-scoped socket for the entire authenticated app, not one socket per screen.
    // It stays alive while the user moves between Chat List, Chat Screen and other tabs.
    DisposableEffect(session?.userId, session?.accessToken) {
        val currentSession = session
        if (currentSession == null) {
            latestUnreadCountChange.value(0)
            onDispose { }
        } else {
            val subscription = MessagingHomeRealtimeSubscription(context, currentSession) {
                refreshConversationSummaries(currentSession)
            }
            subscription.start()
            onDispose { subscription.stop() }
        }
    }

    // Reconcile missed Realtime events while the authenticated app remains active.
    // Realtime is the primary update path; this is only a safety net.
    LaunchedEffect(session?.userId) {
        val currentSession = session ?: return@LaunchedEffect
        while (true) {
            delay(45_000L)
            refreshConversationSummaries(currentSession)
        }
    }

    // Keep recent messages of every conversation saved for offline reading, whichever
    // tab is open. The preloader skips chats that are already up to date.
    val latestSession = androidx.compose.runtime.rememberUpdatedState(session)
    LaunchedEffect(session?.userId) {
        val startSession = session ?: return@LaunchedEffect
        refreshConversationSummaries(startSession)
        val summaries = MessagingHomeRepository.conversationSummariesFlow(startSession.userId)
        while (true) {
            delay(10_000L)
            val currentSession = latestSession.value ?: continue
            summaries.value?.let {
                com.teddy.bpositive.data.ConversationMessagePreloader.preload(context, currentSession, it)
            }
        }
    }

    // Resolve notification deep links from the local conversation cache first,
    // then fall back to the existing conversation loader.
    LaunchedEffect(pendingChatNotification?.messageId, session?.userId) {
        val route = pendingChatNotification ?: return@LaunchedEffect
        val currentSession = session ?: return@LaunchedEffect
        val cached = MessagingHomeRepository.cachedConversations(
            context,
            currentSession.userId
        )
        val cachedConversation = cached?.firstOrNull {
            it.conversationId == route.conversationId
        }

        if (cachedConversation != null) {
            onOpenNotificationConversation(cachedConversation, route.messageId)
            onClearPendingNotification(route)
        } else {
            MessagingHomeRepository.loadConversations(context, currentSession) { result ->
                if (currentUserId != currentSession.userId) return@loadConversations
                val conversation = result.conversations.firstOrNull {
                    it.conversationId == route.conversationId
                }
                if (conversation != null) {
                    onOpenNotificationConversation(conversation, route.messageId)
                } else {
                    Toast.makeText(
                        context,
                        "Could not open this chat. Connect to the internet and try again.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                onClearPendingNotification(route)
            }
        }
    }
}
