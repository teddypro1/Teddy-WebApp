package com.teddy.bpositive.messaging.media

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.teddy.bpositive.data.AudioCallNotificationManager

/**
 * Keeps microphone use attached to a user-visible ongoing call.
 * Started only after the user accepts or starts a call and RECORD_AUDIO is granted.
 */
class AudioCallForegroundService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val callId = intent?.getStringExtra(EXTRA_CALL_ID).orEmpty()
        if (callId.isBlank() || checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val conversationId = intent?.getStringExtra(EXTRA_CONVERSATION_ID).orEmpty()
        val notification = AudioCallNotificationManager.buildOngoingNotification(
            context = this,
            callId = callId,
            conversationId = conversationId,
            displayName = intent?.getStringExtra(EXTRA_DISPLAY_NAME) ?: "Audio call",
            avatarUrl = intent?.getStringExtra(EXTRA_AVATAR_URL),
            status = "CONNECTING",
            elapsedSeconds = 0L
        )
        val notificationId = AudioCallNotificationManager.notificationId(callId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                notificationId,
                notification,
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            )
        } else {
            startForeground(notificationId, notification)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_CALL_ID = "audio_call_id"
        const val EXTRA_CONVERSATION_ID = "audio_call_conversation_id"
        const val EXTRA_DISPLAY_NAME = "audio_call_display_name"
        const val EXTRA_AVATAR_URL = "audio_call_avatar_url"
    }
}
