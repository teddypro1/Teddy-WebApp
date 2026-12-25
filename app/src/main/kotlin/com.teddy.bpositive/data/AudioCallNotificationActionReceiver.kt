package com.teddy.bpositive.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.teddy.bpositive.MainActivity

/** Routes notification actions through the authenticated app shell. */
class AudioCallNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(MainActivity.EXTRA_AUDIO_CALL_ID).orEmpty()
        val conversationId = intent.getStringExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID).orEmpty()
        val recipientId = intent.getStringExtra("recipient_id").orEmpty()
        val action = intent.getStringExtra(MainActivity.EXTRA_AUDIO_CALL_ACTION).orEmpty()
        val session = SupabaseSessionManager.load(context.applicationContext)
        if (callId.isBlank() || conversationId.isBlank() ||
            action !in setOf(MainActivity.ACTION_ACCEPT_AUDIO_CALL, MainActivity.ACTION_DECLINE_AUDIO_CALL) ||
            session?.userId.isNullOrBlank() || recipientId != session?.userId
        ) return
        context.startActivity(Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_NOTIFICATION_TYPE, "audio_call")
            putExtra(MainActivity.EXTRA_AUDIO_CALL_ID, callId)
            putExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID, conversationId)
            putExtra(MainActivity.EXTRA_AUDIO_CALL_ACTION, action)
        })
    }
}
