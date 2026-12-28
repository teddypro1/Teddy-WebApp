package com.teddy.bpositive.messaging.media

import android.app.Notification
import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.teddy.bpositive.R
import com.teddy.bpositive.MainActivity

/** "Hang up" on the ongoing-call notification. */
class CallHangUpReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: Intent) {
        com.teddy.bpositive.messaging.call.CallManager.end()
    }
}

/**
 * Keeps microphone use attached to a user-visible ongoing call.
 * Start only while the app is eligible to launch a microphone foreground service
 * and after RECORD_AUDIO has been granted.
 */
class AudioCallForegroundService : Service() {
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Audio calls", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Ongoing one-to-one audio calls"
                setSound(null, null)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val callId = intent?.getStringExtra(EXTRA_CALL_ID).orEmpty()
        if (callId.isBlank() || checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val conversationId = intent?.getStringExtra(EXTRA_CONVERSATION_ID).orEmpty()
        val openApp = PendingIntent.getActivity(
            this,
            callId.hashCode(),
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_NOTIFICATION_TYPE, "audio_call")
                putExtra(MainActivity.EXTRA_AUDIO_CALL_ID, callId)
                putExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID, conversationId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_teddy)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    androidx.core.app.Person.Builder()
                        .setName(com.teddy.bpositive.messaging.call.CallManager.peer?.name ?: "Audio call")
                        .setImportant(true).build(),
                    PendingIntent.getBroadcast(
                        this, 0, Intent(this, CallHangUpReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            )
            .setContentText("Your microphone is active")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_CALL_ID = "audio_call_id"
        const val EXTRA_CONVERSATION_ID = "audio_call_conversation_id"
        private const val CHANNEL_ID = "audio_call_ongoing"
        private const val NOTIFICATION_ID = 42017
    }
}
