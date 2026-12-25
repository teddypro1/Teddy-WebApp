package com.teddy.bpositive.messaging.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioCallStateMachineTest {
    @Test
    fun outgoingCallMovesFromRingingToConnected() {
        val ringing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.OutgoingStarted
        )
        val connecting = AudioCallStateMachine.transition(ringing, AudioCallEvent.Accepted)
        val connected = AudioCallStateMachine.transition(connecting, AudioCallEvent.Connected)

        assertEquals(AudioCallStatus.RINGING, ringing.status)
        assertEquals(AudioCallDirection.OUTGOING, ringing.direction)
        assertEquals(AudioCallStatus.CONNECTING, connecting.status)
        assertEquals(AudioCallStatus.CONNECTED, connected.status)
    }

    @Test
    fun incomingCallCanBeRejected() {
        val ringing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.IncomingReceived
        )
        val rejected = AudioCallStateMachine.transition(ringing, AudioCallEvent.Rejected)

        assertEquals(AudioCallDirection.INCOMING, ringing.direction)
        assertEquals(AudioCallStatus.REJECTED, rejected.status)
        assertTrue(rejected.isTerminal)
    }

    @Test
    fun remoteCancellationTerminatesRingingCallOnEitherSide() {
        val outgoing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.OutgoingStarted
        )
        val incoming = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.IncomingReceived
        )

        assertEquals(
            AudioCallStatus.CANCELLED,
            AudioCallStateMachine.transition(outgoing, AudioCallEvent.Cancelled).status
        )
        assertEquals(
            AudioCallStatus.CANCELLED,
            AudioCallStateMachine.transition(incoming, AudioCallEvent.Cancelled).status
        )
    }

    @Test
    fun callerObservesRemoteRejection() {
        val outgoing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.OutgoingStarted
        )
        val rejected = AudioCallStateMachine.transition(outgoing, AudioCallEvent.Rejected)

        assertEquals(AudioCallStatus.REJECTED, rejected.status)
        assertTrue(rejected.isTerminal)
    }

    @Test
    fun connectedCallCanRecoverAfterNetworkInterruption() {
        val ringing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.OutgoingStarted
        )
        val connecting = AudioCallStateMachine.transition(ringing, AudioCallEvent.Accepted)
        val connected = AudioCallStateMachine.transition(connecting, AudioCallEvent.Connected)
        val reconnecting = AudioCallStateMachine.transition(connected, AudioCallEvent.NetworkLost)
        val retryingMedia = AudioCallStateMachine.transition(reconnecting, AudioCallEvent.NetworkRestored)

        assertEquals(AudioCallStatus.RECONNECTING, reconnecting.status)
        assertEquals(AudioCallStatus.CONNECTING, retryingMedia.status)
    }

    @Test
    fun reconnectingCallReturnsToConnectedWhenMediaReconnects() {
        val connected = AudioCallSnapshot(AudioCallStatus.CONNECTED, AudioCallDirection.OUTGOING)
        val reconnecting = AudioCallStateMachine.transition(connected, AudioCallEvent.NetworkLost)
        val restored = AudioCallStateMachine.transition(reconnecting, AudioCallEvent.Connected)

        assertEquals(AudioCallStatus.RECONNECTING, reconnecting.status)
        assertEquals(AudioCallStatus.CONNECTED, restored.status)
    }

    @Test
    fun timeoutAndFailureAreTerminal() {
        val ringing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.IncomingReceived
        )
        val missed = AudioCallStateMachine.transition(ringing, AudioCallEvent.TimedOut)
        val failed = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.OutgoingStarted
        ).let { AudioCallStateMachine.transition(it, AudioCallEvent.Failed) }

        assertEquals(AudioCallStatus.MISSED, missed.status)
        assertEquals(AudioCallStatus.FAILED, failed.status)
        assertTrue(missed.isTerminal)
        assertTrue(failed.isTerminal)
    }

    @Test
    fun lateEventsCannotReviveEndedCallButNewCallCanStart() {
        val ringing = AudioCallStateMachine.transition(
            AudioCallSnapshot(), AudioCallEvent.OutgoingStarted
        )
        val connecting = AudioCallStateMachine.transition(ringing, AudioCallEvent.Accepted)
        val connected = AudioCallStateMachine.transition(connecting, AudioCallEvent.Connected)
        val ended = AudioCallStateMachine.transition(connected, AudioCallEvent.Ended)
        val lateConnected = AudioCallStateMachine.transition(ended, AudioCallEvent.Connected)
        val nextCall = AudioCallStateMachine.transition(ended, AudioCallEvent.OutgoingStarted)

        assertEquals(AudioCallStatus.ENDED, lateConnected.status)
        assertEquals(AudioCallStatus.RINGING, nextCall.status)
        assertEquals(AudioCallDirection.OUTGOING, nextCall.direction)
    }
}
