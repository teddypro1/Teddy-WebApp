package com.teddy.bpositive.messaging.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.teddy.bpositive.MainActivity
import com.teddy.bpositive.R
import com.teddy.bpositive.data.AudioCallSignalingRepository
import com.teddy.bpositive.data.SupabaseConfig
import com.teddy.bpositive.data.SupabaseSessionManager
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Set when the user taps Answer outside the chat screen; consumed by the chat screen. */
object PendingCallAnswer {
    var callId by mutableStateOf<String?>(null)
}

/** Ringing notification: heads-up banner while the phone is in use, full screen when locked. */
object IncomingCallNotifier {
    const val EXTRA_CALLER_NAME = "incoming_caller_name"
    const val EXTRA_AVATAR_URL = "incoming_avatar_url"
    const val EXTRA_ANSWER = "incoming_answer"
    private const val CHANNEL_ID = "audio_calls_incoming_v3"
    private const val RING_MS = 45_000L
    private val ended = ConcurrentHashMap.newKeySet<String>()

    fun isEnded(callId: String): Boolean = ended.contains(callId)

    fun cancel(context: Context, callId: String) {
        ended.add(callId)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(callId.hashCode())
    }

    fun showMissed(context: Context, callId: String, callerName: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel("audio_calls_missed", "Missed calls", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, callId.hashCode() + 2, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            callId.hashCode() + 2,
            NotificationCompat.Builder(context, "audio_calls_missed")
                .setSmallIcon(R.drawable.ic_stat_teddy)
                .setContentTitle("Missed call")
                .setContentText("$callerName called you")
                .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        )
    }

    fun show(context: Context, callId: String, conversationId: String, callerName: String, avatarUrl: String) {
        if (isEnded(callId)) return
        val app = context.applicationContext
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), attributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 700, 400, 700)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        val code = callId.hashCode()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val fullScreen = PendingIntent.getActivity(
            app, code,
            Intent(app, IncomingCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(MainActivity.EXTRA_AUDIO_CALL_ID, callId)
                .putExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID, conversationId)
                .putExtra(EXTRA_CALLER_NAME, callerName)
                .putExtra(EXTRA_AVATAR_URL, avatarUrl),
            flags
        )
        val answer = PendingIntent.getActivity(app, code + 1, openApp(app, callId, conversationId, true), flags)
        val decline = PendingIntent.getBroadcast(app, code, declineIntent(app, callId), flags)

        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_teddy)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    Person.Builder().setName(callerName).setImportant(true).build(), decline, answer
                )
            )
            .setContentText("Incoming audio call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setTimeoutAfter(RING_MS)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .build()
        // Repeat the ringtone until the notification is cancelled or times out.
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        manager.notify(code, notification)
        watch(app, callId)
    }

    fun openApp(context: Context, callId: String, conversationId: String, answer: Boolean): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_NOTIFICATION_TYPE, "audio_call")
            .putExtra(MainActivity.EXTRA_AUDIO_CALL_ID, callId)
            .putExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID, conversationId)
            .putExtra(EXTRA_ANSWER, answer)

    fun declineIntent(context: Context, callId: String): Intent =
        Intent(context, IncomingCallDeclineReceiver::class.java)
            .putExtra(MainActivity.EXTRA_AUDIO_CALL_ID, callId)

    /** Stops ringing when the call is no longer "ringing" on the server (e.g. caller hung up). */
    private fun watch(context: Context, callId: String) {
        Thread {
            val client = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
            val deadline = System.currentTimeMillis() + RING_MS
            while (!isEnded(callId) && System.currentTimeMillis() < deadline) {
                runCatching {
                    val session = SupabaseSessionManager.load(context) ?: return@runCatching
                    val request = Request.Builder()
                        .url("${SupabaseConfig.BASE_URL}/rest/v1/audio_calls?select=status&id=eq.$callId")
                        .addHeader("apikey", SupabaseConfig.API_KEY)
                        .addHeader("Authorization", "Bearer ${session.accessToken}")
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (response.code == 401) SupabaseSessionManager.refreshAfterUnauthorized(session) { }
                        if (response.isSuccessful) {
                            val status = JSONArray(response.body?.string().orEmpty())
                                .optJSONObject(0)?.optString("status")
                            if (status != null && status != "ringing") cancel(context, callId)
                        }
                    }
                }.onFailure { Log.w("TeddyAudioCall", "Call status check failed", it) }
                Thread.sleep(2_000L)
            }
            if (!isEnded(callId)) cancel(context, callId)
        }.start()
    }
}

class IncomingCallDeclineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(MainActivity.EXTRA_AUDIO_CALL_ID).orEmpty()
        if (callId.isBlank()) return
        IncomingCallNotifier.cancel(context, callId)
        val session = SupabaseSessionManager.load(context.applicationContext) ?: return
        val pending = goAsync()
        val repository = AudioCallSignalingRepository(session, object : AudioCallSignalingRepository.Listener {
            override fun onCallChanged(call: AudioCallSignalingRepository.Call) = Unit
            override fun onSignal(signal: AudioCallSignalingRepository.Signal) = Unit
            override fun onSubscriptionState(connected: Boolean, message: String?) = Unit
        })
        repository.respond(callId, "reject") { result ->
            result.onFailure { Log.w("TeddyAudioCall", "Decline failed", it) }
            repository.close()
            pending.finish()
        }
    }
}
