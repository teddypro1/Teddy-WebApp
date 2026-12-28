package com.teddy.bpositive.messaging.domain

/**
 * Platform-independent lifecycle for a one-to-one audio call.
 *
 * This reducer deliberately knows nothing about Android, WebRTC, Supabase or UI.
 * Signaling and media adapters translate external observations into these events.
 */
enum class AudioCallStatus {
    IDLE,
    RINGING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    REJECTED,
    CANCELLED,
    MISSED,
    ENDED,
    FAILED
}

enum class AudioCallDirection {
    OUTGOING,
    INCOMING
}

data class AudioCallSnapshot(
    val status: AudioCallStatus = AudioCallStatus.IDLE,
    val direction: AudioCallDirection? = null
) {
    val isTerminal: Boolean
        get() = status in TERMINAL_STATES

    companion object {
        private val TERMINAL_STATES = setOf(
            AudioCallStatus.REJECTED,
            AudioCallStatus.CANCELLED,
            AudioCallStatus.MISSED,
            AudioCallStatus.ENDED,
            AudioCallStatus.FAILED
        )
    }
}

sealed class AudioCallEvent {
    object OutgoingStarted : AudioCallEvent()
    object IncomingReceived : AudioCallEvent()
    object Accepted : AudioCallEvent()
    object Rejected : AudioCallEvent()
    object Cancelled : AudioCallEvent()
    object Connected : AudioCallEvent()
    object NetworkLost : AudioCallEvent()
    object NetworkRestored : AudioCallEvent()
    object Ended : AudioCallEvent()
    object TimedOut : AudioCallEvent()
    object Failed : AudioCallEvent()
}

/**
 * Pure, idempotent call-state reducer.
 *
 * Invalid or late events are ignored. A new call may start from IDLE or a terminal
 * state, but a delayed event from a previous call cannot revive a terminal call.
 */
object AudioCallStateMachine {
    fun transition(
        current: AudioCallSnapshot,
        event: AudioCallEvent
    ): AudioCallSnapshot {
        if (event == AudioCallEvent.OutgoingStarted) {
            return if (current.status == AudioCallStatus.IDLE || current.isTerminal) {
                AudioCallSnapshot(AudioCallStatus.RINGING, AudioCallDirection.OUTGOING)
            } else current
        }
        if (event == AudioCallEvent.IncomingReceived) {
            return if (current.status == AudioCallStatus.IDLE || current.isTerminal) {
                AudioCallSnapshot(AudioCallStatus.RINGING, AudioCallDirection.INCOMING)
            } else current
        }

        return when (current.status) {
            AudioCallStatus.IDLE -> current
            AudioCallStatus.RINGING -> when (event) {
                AudioCallEvent.Accepted -> current.copy(status = AudioCallStatus.CONNECTING)
                // These are server-observed remote outcomes: either local direction
                // must consume the terminal event for the same ringing call.
                AudioCallEvent.Rejected -> current.copy(status = AudioCallStatus.REJECTED)
                AudioCallEvent.Cancelled -> current.copy(status = AudioCallStatus.CANCELLED)
                AudioCallEvent.TimedOut -> current.copy(status = AudioCallStatus.MISSED)
                AudioCallEvent.Failed -> current.copy(status = AudioCallStatus.FAILED)
                // Local hang-up while still ringing must also finish the call.
                AudioCallEvent.Ended -> current.copy(status = AudioCallStatus.ENDED)
                else -> current
            }
            AudioCallStatus.CONNECTING -> when (event) {
                AudioCallEvent.Connected -> current.copy(status = AudioCallStatus.CONNECTED)
                AudioCallEvent.Ended -> current.copy(status = AudioCallStatus.ENDED)
                AudioCallEvent.Failed -> current.copy(status = AudioCallStatus.FAILED)
                else -> current
            }
            AudioCallStatus.CONNECTED -> when (event) {
                AudioCallEvent.NetworkLost -> current.copy(status = AudioCallStatus.RECONNECTING)
                AudioCallEvent.Ended -> current.copy(status = AudioCallStatus.ENDED)
                AudioCallEvent.Failed -> current.copy(status = AudioCallStatus.FAILED)
                else -> current
            }
            AudioCallStatus.RECONNECTING -> when (event) {
                AudioCallEvent.NetworkRestored -> current.copy(status = AudioCallStatus.CONNECTING)
                AudioCallEvent.Connected -> current.copy(status = AudioCallStatus.CONNECTED)
                AudioCallEvent.Ended -> current.copy(status = AudioCallStatus.ENDED)
                AudioCallEvent.Failed -> current.copy(status = AudioCallStatus.FAILED)
                else -> current
            }
            AudioCallStatus.REJECTED,
            AudioCallStatus.CANCELLED,
            AudioCallStatus.MISSED,
            AudioCallStatus.ENDED,
            AudioCallStatus.FAILED -> current
        }
    }
}
