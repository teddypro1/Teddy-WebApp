package com.teddy.bpositive.messaging.media

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log

/** Picks Bluetooth / wired / speaker / earpiece and controls the call wake locks. */
@Suppress("DEPRECATION")
internal class CallAudioRouter(context: Context, private val audioManager: AudioManager) {
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val proximity: PowerManager.WakeLock? =
        if (power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK))
            power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "teddy:call-proximity") else null
    private val cpu = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "teddy:call-cpu")
    private var speaker = false

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = apply()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = apply()
    }

    fun start() {
        cpu.acquire(4 * 60 * 60 * 1000L)
        audioManager.registerAudioDeviceCallback(devices, Handler(Looper.getMainLooper()))
        apply()
    }

    fun setSpeaker(enabled: Boolean) {
        speaker = enabled
        apply()
    }

    private fun apply() {
        var external = false
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val available = audioManager.availableCommunicationDevices
                val headset = available.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                } ?: available.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                val wanted = if (speaker) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val target = if (!speaker && headset != null) headset else available.firstOrNull { it.type == wanted }
                external = !speaker && headset != null
                if (target != null) audioManager.setCommunicationDevice(target)
            } else {
                val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val bluetooth = outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                val wired = outputs.any {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                }
                if (bluetooth && !speaker) {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                } else {
                    audioManager.isBluetoothScoOn = false
                    audioManager.stopBluetoothSco()
                }
                audioManager.isSpeakerphoneOn = speaker
                external = !speaker && (bluetooth || wired)
            }
        }.onFailure { Log.w("TeddyAudioRoute", "Could not change the audio route.", it) }

        val lock = proximity ?: return
        if (!speaker && !external) {
            if (!lock.isHeld) lock.acquire(4 * 60 * 60 * 1000L)
        } else if (lock.isHeld) lock.release()
    }

    fun stop() {
        runCatching { audioManager.unregisterAudioDeviceCallback(devices) }
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) audioManager.clearCommunicationDevice()
            else {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
        }
        proximity?.let { if (it.isHeld) it.release() }
        if (cpu.isHeld) cpu.release()
    }
}
