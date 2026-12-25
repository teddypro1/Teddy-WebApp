package com.teddy.bpositive.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import com.teddy.bpositive.MainActivity
import com.teddy.bpositive.R
import com.teddy.bpositive.messaging.media.AudioCallForegroundService
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * One stable notification per call. Incoming and ongoing states intentionally share
 * the same notification ID so Answer upgrades the existing alert instead of replacing it.
 */
object AudioCallNotificationManager {
    private const val TAG = "TeddyAudioCallNotification"
    private const val CHANNEL_ID = "audio_calls"
    private val avatarCache = ConcurrentHashMap<String, Bitmap>()
    private val avatarLoadsInFlight = ConcurrentHashMap.newKeySet<String>()
    private val avatarExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "TeddyCallAvatar").apply { isDaemon = true }
    }

    fun notificationId(callId: String): Int = (callId.hashCode() and 0x7fffffff).coerceAtLeast(1)

    private val incomingCallIds = ConcurrentHashMap.newKeySet<String>()

    fun showIncoming(context: Context, callId: String, conversationId: String,
                     callerName: String, callerAvatarUrl: String?) {
        if (callId.isBlank() || conversationId.isBlank()) return
        val app = context.applicationContext
        ensureChannel(app)
        incomingCallIds.add(callId)
        val avatar = avatarCache[callId]
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId(callId), buildIncomingNotification(
            app, callId, conversationId, callerName, avatar
        ))

        // Never perform image network I/O inside FirebaseMessagingService.onMessageReceived.
        if (avatar == null && !callerAvatarUrl.isNullOrBlank() && avatarLoadsInFlight.add(callId)) {
            avatarExecutor.execute {
                try {
                    val loaded = loadAvatar(callerAvatarUrl)
                    if (loaded != null && incomingCallIds.contains(callId)) {
                        avatarCache[callId] = loaded
                        manager.notify(notificationId(callId), buildIncomingNotification(
                            app, callId, conversationId, callerName, loaded
                        ))
                    }
                } finally {
                    avatarLoadsInFlight.remove(callId)
                }
            }
        }
    }

    private fun buildIncomingNotification(
        context: Context,
        callId: String,
        conversationId: String,
        callerName: String,
        avatar: Bitmap?
    ): Notification {
        val person = person(callerName, avatar)
        val openIntent = activityPendingIntent(context, callId, conversationId, null, 0x4f50)
        val answerIntent = activityPendingIntent(context, callId, conversationId,
            MainActivity.ACTION_ACCEPT_AUDIO_CALL, 0x4143)
        val declineIntent = activityPendingIntent(context, callId, conversationId,
            MainActivity.ACTION_DECLINE_AUDIO_CALL, 0x4443)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_teddy)
            .setContentTitle(callerName)
            .setContentText("Incoming audio call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setTimeoutAfter(45_000L)
            .setContentIntent(openIntent)
            .setLargeIcon(avatar)
            .addPerson(person)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, declineIntent, answerIntent))
        } else {
            builder.addAction(0, "Decline", declineIntent).addAction(0, "Answer", answerIntent)
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val canUseFullScreen = Build.VERSION.SDK_INT < 34 ||
            runCatching { manager.canUseFullScreenIntent() }.getOrDefault(false)
        if (canUseFullScreen) builder.setFullScreenIntent(openIntent, true)
        return builder.build()
    }

    fun onCallStateChanged(context: Context, callId: String?, conversationId: String,
                           displayName: String, avatarUrl: String?, status: String, elapsedSeconds: Long) {
        if (callId.isNullOrBlank()) return
        when (status) {
            "RINGING" -> incomingCallIds.add(callId)
            "CONNECTING", "CONNECTED", "RECONNECTING" -> {
                incomingCallIds.remove(callId)
                val bitmap = avatarCache[callId]
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                ensureChannel(context)
                manager.notify(notificationId(callId), buildOngoingNotification(
                    context, callId, conversationId, displayName, avatarUrl, status, elapsedSeconds, bitmap
                ))
                if (bitmap == null && !avatarUrl.isNullOrBlank() && avatarLoadsInFlight.add(callId)) {
                    avatarExecutor.execute {
                        try {
                            val loaded = loadAvatar(avatarUrl)
                            if (loaded != null) {
                                avatarCache[callId] = loaded
                                manager.notify(notificationId(callId), buildOngoingNotification(
                                    context, callId, conversationId, displayName, avatarUrl, status, elapsedSeconds, loaded
                                ))
                            }
                        } finally {
                            avatarLoadsInFlight.remove(callId)
                        }
                    }
                }
            }
            else -> cancel(context, callId)
        }
    }

    fun buildOngoingNotification(context: Context, callId: String, conversationId: String,
                                 displayName: String, avatarUrl: String?, status: String,
                                 elapsedSeconds: Long): Notification {
        val avatar = avatarCache[callId]
        return buildOngoingNotification(context, callId, conversationId, displayName,
            avatarUrl, status, elapsedSeconds, avatar)
    }

    private fun buildOngoingNotification(context: Context, callId: String, conversationId: String,
                                         displayName: String, avatarUrl: String?, status: String,
                                         elapsedSeconds: Long, avatar: Bitmap?): Notification {
        ensureChannel(context)
        val person = person(displayName, avatar)
        val openIntent = activityPendingIntent(context, callId, conversationId, null, 0x4f50)
        val hangupIntent = PendingIntent.getBroadcast(
            context, notificationId(callId) xor 0x4847,
            Intent(context, AudioCallNotificationActionReceiver::class.java)
                .setAction(AudioCallNotificationActionReceiver.ACTION_HANG_UP)
                .putExtra(AudioCallNotificationActionReceiver.EXTRA_CALL_ID, callId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = when (status) {
            "CONNECTING" -> "Connecting…"
            "RECONNECTING" -> "Reconnecting…"
            else -> "Audio call"
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_teddy)
            .setContentTitle(displayName)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentIntent(openIntent)
            .setLargeIcon(avatar)
            .addPerson(person)
        if (status == "CONNECTED" || status == "RECONNECTING") {
            val now = System.currentTimeMillis()
            builder.setWhen(now - elapsedSeconds.coerceAtLeast(0L) * 1_000L)
                .setShowWhen(true)
                .setUsesChronometer(true)
        } else {
            builder.setShowWhen(false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hangupIntent))
        } else {
            builder.addAction(0, "Hang up", hangupIntent)
        }
        return builder.build()
    }

    fun cancel(context: Context, callId: String) {
        if (callId.isBlank()) return
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(notificationId(callId))
        avatarCache.remove(callId)
        incomingCallIds.remove(callId)
        avatarLoadsInFlight.remove(callId)
    }

    private fun activityPendingIntent(context: Context, callId: String, conversationId: String,
                                      action: String?, requestSalt: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_NOTIFICATION_TYPE, "audio_call")
            putExtra(MainActivity.EXTRA_AUDIO_CALL_ID, callId)
            putExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID, conversationId)
            if (action != null) putExtra(MainActivity.EXTRA_AUDIO_CALL_ACTION, action)
            data = Uri.parse("teddy://audio-call/$callId/$requestSalt")
        }
        return PendingIntent.getActivity(context, notificationId(callId) xor requestSalt, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun person(name: String, bitmap: Bitmap?): Person {
        val builder = Person.Builder().setName(name.ifBlank { "Audio call" }).setImportant(true)
        if (bitmap != null) builder.setIcon(IconCompat.createWithBitmap(bitmap))
        return builder.build()
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL_ID, "Audio calls", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming and ongoing one-to-one audio calls"
                enableVibration(true)
            })
        }
    }

    /** Profile images are fetched only from HTTPS and capped before decoding. */
    private fun loadAvatar(rawUrl: String?): Bitmap? {
        val value = rawUrl?.trim().orEmpty()
        if (!value.startsWith("https://", ignoreCase = true)) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(value).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_500
                readTimeout = 3_500
                instanceFollowRedirects = true
                setRequestProperty("Accept", "image/*")
            }
            if (connection.responseCode !in 200..299 ||
                connection.contentLengthLong > 1_500_000L) return null
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 1_500_000) return null
                    output.write(buffer, 0, count)
                }
            }
            BitmapFactory.decodeByteArray(output.toByteArray(), 0, output.size())
        } catch (error: Exception) {
            Log.w(TAG, "Could not load caller avatar for call notification.", error)
            null
        } finally {
            connection?.disconnect()
        }
    }
}

/** Hang-up action can execute without requiring the activity to be visible. */
class AudioCallNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_HANG_UP) return
        val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
        val session = SupabaseSessionManager.load(context) ?: return
        if (callId.isBlank()) return
        val pendingResult = goAsync()
        val repository = AudioCallSignalingRepository(session, object : AudioCallSignalingRepository.Listener {
            override fun onCallChanged(call: AudioCallSignalingRepository.Call) = Unit
            override fun onSignal(signal: AudioCallSignalingRepository.Signal) = Unit
            override fun onSubscriptionState(connected: Boolean, message: String?) = Unit
        })
        repository.respond(callId, "end") { result ->
            result.onSuccess {
                AudioCallNotificationManager.cancel(context, callId)
                context.stopService(Intent(context, AudioCallForegroundService::class.java))
            }.onFailure { Log.w("TeddyAudioCall", "Notification hang-up failed.", it) }
            repository.close()
            pendingResult.finish()
        }
    }

    companion object {
        const val ACTION_HANG_UP = "com.teddy.bpositive.action.HANG_UP_AUDIO_CALL"
        const val EXTRA_CALL_ID = "audio_call_id"
    }
}
