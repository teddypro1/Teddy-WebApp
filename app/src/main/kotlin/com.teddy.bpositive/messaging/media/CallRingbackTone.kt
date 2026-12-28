package com.teddy.bpositive.messaging.media

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Plays the standard supervisory ringback tone for the outgoing caller.
 * The tone is deliberately independent of WebRTC media and is stopped as soon
 * as the remote party answers or the call reaches any terminal state.
 */
internal class CallRingbackTone {
    private val handler = Handler(Looper.getMainLooper())
    private var toneGenerator: ToneGenerator? = null
    @Volatile private var running = false

    private val ringCycle = object : Runnable {
        override fun run() {
            if (!running) return
            val generator = toneGenerator ?: return
            runCatching {
                // Standard ringback cadence: 2 seconds tone, 4 seconds silence.
                generator.startTone(ToneGenerator.TONE_SUP_RINGTONE, TONE_DURATION_MS)
            }.onFailure {
                Log.w(TAG, "Could not play outgoing ringback tone.", it)
                stop()
                return
            }
            handler.postDelayed(this, RING_CYCLE_MS)
        }
    }

    fun start() {
        if (running) return
        running = true
        val generator = runCatching {
            ToneGenerator(AudioManager.STREAM_VOICE_CALL, TONE_VOLUME)
        }.onFailure {
            Log.w(TAG, "Could not initialize outgoing ringback tone.", it)
            running = false
        }.getOrNull() ?: return
        toneGenerator = generator
        ringCycle.run()
    }

    fun stop() {
        running = false
        handler.removeCallbacks(ringCycle)
        toneGenerator?.let { generator ->
            runCatching { generator.stopTone() }
            runCatching { generator.release() }
        }
        toneGenerator = null
    }

    companion object {
        private const val TAG = "TeddyRingbackTone"
        private const val TONE_VOLUME = 75
        private const val TONE_DURATION_MS = 2_000
        private const val RING_CYCLE_MS = 6_000L
    }
}
