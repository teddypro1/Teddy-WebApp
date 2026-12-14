package com.teddy.bpositive.data

import android.content.BroadcastReceiver
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.app.RemoteInput

/**
 * Handles the private inline-reply action attached to a chat notification.
 *
 * The action is authenticated against the account that received the notification,
 * and the reply is persisted through the existing encrypted outbox before this
 * receiver finishes. It never opens the conversation screen.
 */
class MessagingNotificationReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID).orEmpty()
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID).orEmpty()
        val expectedUserId = intent.getStringExtra(EXTRA_EXPECTED_USER_ID).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, messageId.hashCode())
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(KEY_TEXT_REPLY)
            ?.toString()
            ?.trim()
            .orEmpty()

        fun finish() {
            runCatching { pendingResult.finish() }
        }

        if (replyText.isBlank() || replyText.length > 10000 ||
            conversationId.isBlank() || messageId.isBlank() || expectedUserId.isBlank()
        ) {
            finish()
            return
        }

        // API 31+ also gates the action at the system notification layer. This
        // receiver-side guard enforces unlock-before-send on older supported APIs.
        val keyguard = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isDeviceLocked == true) {
            Toast.makeText(appContext, "Unlock your phone before replying.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val session = SupabaseSessionManager.load(appContext)
        if (session?.userId.isNullOrBlank() || session?.userId != expectedUserId) {
            Toast.makeText(appContext, "Sign in to the same account to reply.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        if (!ReplySubmissionGuard.claim(appContext, messageId)) {
            finish()
            return
        }

        try {
            MessagingRepository.sendMessage(
                context = appContext,
                session = requireNotNull(session),
                conversationId = conversationId,
                body = replyText,
                conversationSeed = null
            ) { result ->
                if (result.success) {
                    val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val mayDismiss = ChatNotificationStore.clearAfterReply(
                        appContext, conversationId, messageId
                    )
                    if (mayDismiss) manager.cancel(notificationId)
                    Toast.makeText(appContext, "Reply sent.", Toast.LENGTH_SHORT).show()
                } else {
                    ReplySubmissionGuard.release(appContext, messageId)
                    Log.w(TAG, "Inline reply could not be saved: ${result.message}")
                    Toast.makeText(appContext, result.message, Toast.LENGTH_LONG).show()
                }
                finish()
            }
        } catch (error: Exception) {
            ReplySubmissionGuard.release(appContext, messageId)
            Log.e(TAG, "Inline reply failed before enqueue.", error)
            Toast.makeText(appContext, "Could not save the reply.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        const val ACTION_REPLY = "com.teddy.bpositive.action.NOTIFICATION_REPLY"
        const val KEY_TEXT_REPLY = "com.teddy.bpositive.extra.TEXT_REPLY"
        const val EXTRA_CONVERSATION_ID = "conversation_id"
        const val EXTRA_MESSAGE_ID = "message_id"
        const val EXTRA_EXPECTED_USER_ID = "expected_user_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        private const val TAG = "TeddyNotificationReply"
    }
}

/** Prevents a fast double tap from enqueuing the same notification reply twice. */
private object ReplySubmissionGuard {
    private const val PREFS = "teddy_notification_replies"
    private const val KEY_SUBMITTED = "submitted_message_ids"

    @Synchronized
    fun claim(context: Context, messageId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val submitted = prefs.getStringSet(KEY_SUBMITTED, emptySet())
            ?.toMutableSet() ?: mutableSetOf()
        if (messageId in submitted) return false
        submitted.add(messageId)
        while (submitted.size > 300) submitted.remove(submitted.first())
        return prefs.edit().putStringSet(KEY_SUBMITTED, submitted).commit()
    }

    @Synchronized
    fun release(context: Context, messageId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val submitted = prefs.getStringSet(KEY_SUBMITTED, emptySet())
            ?.toMutableSet() ?: mutableSetOf()
        if (submitted.remove(messageId)) {
            prefs.edit().putStringSet(KEY_SUBMITTED, submitted).apply()
        }
    }
}
