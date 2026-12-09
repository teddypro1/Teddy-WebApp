package com.teddy.bpositive.app.messaging

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.teddy.bpositive.ChatNotificationRoute
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.SupabaseSessionManager
import kotlinx.coroutines.delay

/**
 * Owns the app-level Messaging effects that do not belong to an individual screen:
 * unread badge refresh while another tab is active and notification deep-link routing.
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
    onOpenNotificationConversation: (
        MessagingHomeRepository.ConversationSummary,
        String
    ) -> Unit,
    onClearPendingNotification: (ChatNotificationRoute) -> Unit
) {
    // Keep the Chats badge current even while another app section is visible.
    // MessagingHomeScreen owns its own refresh loop while the Messages tab is open.
    LaunchedEffect(session, selectedTab) {
        val currentSession = session
        if (currentSession == null) {
            onUnreadCountChange(0)
            return@LaunchedEffect
        }
        if (selectedTab == "Messages") return@LaunchedEffect

        fun refreshUnreadChats() {
            MessagingHomeRepository.loadConversations(context, currentSession) { result ->
                if (currentUserId == currentSession.userId && result.success) {
                    onUnreadCountChange(
                        result.conversations.sumOf { it.unreadCount.coerceAtLeast(0) }
                    )
                }
            }
        }

        refreshUnreadChats()
        while (true) {
            delay(60_000L)
            refreshUnreadChats()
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
