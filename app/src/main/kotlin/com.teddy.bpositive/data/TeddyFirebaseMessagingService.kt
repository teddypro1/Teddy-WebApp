package com.teddy.bpositive.data

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.teddy.bpositive.MainActivity

/**
 * Tracks the visible chat and suppresses duplicate/foreground chat alerts.
 */
object MessagingNotificationState {
    @Volatile private var activeConversationId: String? = null
    @Volatile private var appInForeground: Boolean = false

    fun setActiveConversation(conversationId: String) { activeConversationId = conversationId }
    fun clearActiveConversation(conversationId: String) {
        if (activeConversationId == conversationId) activeConversationId = null
    }
    fun setAppInForeground(foreground: Boolean) { appInForeground = foreground }

    @Synchronized
    fun shouldDisplayChatNotification(context: Context, conversationId: String, messageId: String): Boolean {
        if (messageId.isBlank()) return true
        val preferences = context.getSharedPreferences("teddy_chat_notification_state", Context.MODE_PRIVATE)
        val shownIds = preferences.getStringSet("shown_message_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!shownIds.add(messageId)) return false
        if (shownIds.size > 300) shownIds.remove(shownIds.first())
        preferences.edit().putStringSet("shown_message_ids", HashSet(shownIds)).apply()
        return !(appInForeground && activeConversationId == conversationId)
    }
}

/**
 * Receives FCM token rotations and data-only chat messages.
 */
class TeddyFirebaseMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onNewToken(token: String) {
        FcmTokenManager.saveToken(applicationContext, token)
        Log.i(TAG, "FCM registration token refreshed")

        val session = SupabaseSessionManager.load(applicationContext)
        if (session != null) {
            FcmTokenRepository.registerToken(applicationContext, session, token) { success, message ->
                if (success) Log.i(TAG, "Refreshed FCM token registered with Supabase")
                else Log.w(TAG, "Refreshed FCM token registration skipped or failed: $message")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val messageId = message.data["message_id"].orEmpty()
        val conversationId = message.data["conversation_id"].orEmpty()
        val isChatMessage = message.data["type"] == "chat_message" &&
            messageId.isNotBlank() && conversationId.isNotBlank()
        val title = if (isChatMessage) "New message" else
            message.notification?.title ?: message.data["title"] ?: "Teddy-WebApp"
        val body = if (isChatMessage) "You received a new message." else
            message.notification?.body ?: message.data["body"] ?: return

        if (isChatMessage) {
            val session = SupabaseSessionManager.load(applicationContext)
            if (session != null) {
                MessagingRepository.markMessagesDelivered(
                    session,
                    conversationId,
                    listOf(messageId)
                ) { result ->
                    if (!result.success) {
                        Log.w(TAG, "Could not mark FCM message as delivered: ${result.message}")
                    }
                }
            } else {
                Log.w(TAG, "Chat notification received without an active Supabase session.")
            }
        }

        if (isChatMessage && !MessagingNotificationState.shouldDisplayChatNotification(
                applicationContext, conversationId, messageId
            )
        ) return

        showNotification(
            title = title,
            body = body,
            conversationId = if (isChatMessage) conversationId else null,
            messageId = if (isChatMessage) messageId else null
        )
    }

    private fun showNotification(
        title: String,
        body: String,
        conversationId: String?,
        messageId: String?
    ) {
        FcmTokenManager.createNotificationChannel(this)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!conversationId.isNullOrBlank() && !messageId.isNullOrBlank()) {
                action = ACTION_OPEN_CHAT_NOTIFICATION
                putExtra(MainActivity.EXTRA_NOTIFICATION_TYPE, "chat_message")
                putExtra(MainActivity.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(MainActivity.EXTRA_MESSAGE_ID, messageId)
                data = Uri.parse("teddy://chat/$conversationId/message/$messageId")
            }
        }

        // A unique request code and data URI prevent one notification's extras
        // from replacing another notification's navigation destination.
        val requestCode = messageId?.hashCode() ?: (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(requestCode, notification)
    }

    companion object {
        const val CHANNEL_ID = "teddy_webapp_general"
        private const val TAG = "TeddyFCM"
        private const val ACTION_OPEN_CHAT_NOTIFICATION = "com.teddy.bpositive.OPEN_CHAT_NOTIFICATION"
    }
}
