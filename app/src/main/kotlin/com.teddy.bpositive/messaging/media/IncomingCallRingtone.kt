package com.teddy.bpositive.messaging.media

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.util.Log

/** Plays the receiver device's configured system ringtone while an incoming call is ringing. */
internal class IncomingCallRingtone(context: Context) {
    private val appContext = context.applicationContext
    @Volatile private var ringtone: Ringtone? = null

    @Synchronized
    fun start() {
        if (ringtone?.isPlaying == true) return
        stop()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        val player = runCatching {
            RingtoneManager.getRingtone(appContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
            }
        }.onFailure { Log.w(TAG, "Could not prepare incoming-call ringtone.", it) }.getOrNull()
            ?: return
        ringtone = player
        runCatching { player.play() }
            .onFailure {
                Log.w(TAG, "Could not play incoming-call ringtone.", it)
                ringtone = null
            }
    }

    @Synchronized
    fun stop() {
        val current = ringtone
        ringtone = null
        runCatching { if (current?.isPlaying == true) current.stop() }
            .onFailure { Log.w(TAG, "Could not stop incoming-call ringtone.", it) }
    }

    companion object { private const val TAG = "TeddyIncomingTone" }
}
