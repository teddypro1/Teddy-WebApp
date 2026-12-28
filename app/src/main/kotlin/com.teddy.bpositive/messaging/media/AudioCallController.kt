package com.teddy.bpositive.messaging.media

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.time.Instant
import com.teddy.bpositive.data.AudioCallSignalingRepository
import com.teddy.bpositive.data.SupabaseSessionManager
import com.teddy.bpositive.messaging.domain.AudioCallDirection
import com.teddy.bpositive.messaging.domain.AudioCallEvent
import com.teddy.bpositive.messaging.domain.AudioCallSnapshot
import com.teddy.bpositive.messaging.domain.AudioCallStateMachine
import com.teddy.bpositive.messaging.domain.AudioCallStatus
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.PeerConnection
import org.json.JSONObject

/**
 * Owns one direct-chat audio call from the visible chat screen.
 * Signaling is authenticated by the current Supabase session; audio stays peer-to-peer.
 */
class AudioCallController(
    context: Context,
    private val session: SupabaseSessionManager.Session,
    private val conversationId: String,
    private val otherUserId: String,
    private val listener: Listener
) : AutoCloseable, AudioCallSignalingRepository.Listener {

    data class UiState(
        val visible: Boolean = false,
        val direction: AudioCallDirection? = null,
        val status: AudioCallStatus = AudioCallStatus.IDLE,
        val muted: Boolean = false,
        val speaker: Boolean = false,
        val message: String = "",
        val elapsedSeconds: Long = 0L,
        val callId: String? = null
    )

    fun interface Listener {
        fun onStateChanged(state: UiState)
    }

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val signaling = AudioCallSignalingRepository(session, this)
    private val ringbackTone = CallRingbackTone()
    private val incomingRingtone = IncomingCallRingtone(appContext)
    @Volatile private var snapshot = AudioCallSnapshot()
    @Volatile private var uiState = UiState()
    @Volatile private var callId: String? = null
    @Volatile private var engine: WebRtcAudioEngine? = null
    @Volatile private var remoteDescriptionReady = false
    private val pendingCandidates = mutableListOf<IceCandidate>()
    private val pendingLocalCandidates = mutableListOf<IceCandidate>()
    private var pendingOffer: String? = null
    @Volatile private var prefetchedIceServers: List<JSONObject>? = null
    @Volatile private var iceServerFetchInFlight = false
    private val pendingMediaReadyCallbacks = mutableListOf<() -> Unit>()
    private var closed = false
    private var ringDeadlineElapsedMs: Long? = null
    private var connectedAtElapsedMs: Long? = null
    private val ringTimeout = Runnable {
        if (closed || snapshot.status != AudioCallStatus.RINGING) return@Runnable
        val id = callId
        if (snapshot.direction == AudioCallDirection.INCOMING && id != null) {
            signaling.respond(id, "timeout")
        }
        finishRemote(
            AudioCallEvent.TimedOut,
            if (snapshot.direction == AudioCallDirection.OUTGOING) "No answer" else "Missed call"
        )
    }

    private val callTicker = object : Runnable {
        override fun run() {
            if (closed || !uiState.visible) return
            if (snapshot.status != AudioCallStatus.CONNECTED &&
                snapshot.status != AudioCallStatus.RECONNECTING
            ) return
            val connectedAt = connectedAtElapsedMs ?: return
            publish(elapsedSeconds = ((SystemClock.elapsedRealtime() - connectedAt) / 1_000L)
                .coerceAtLeast(0L))
            main.postDelayed(this, 1_000L)
        }
    }

    private var appliedOffer: String? = null
    private var reconnectDeadlineMs = 0L
    private var reconnecting = false

    private val reconnect = object : Runnable {
        override fun run() {
            if (closed || !reconnecting) return
            if (SystemClock.elapsedRealtime() > reconnectDeadlineMs) {
                reconnecting = false
                this@AudioCallController.fail("Connection lost. Check your network and try again.")
                return
            }
            // Only the caller renegotiates, so both sides never send offers at once.
            if (snapshot.direction == AudioCallDirection.OUTGOING && remoteDescriptionReady) {
                createAndPublishOffer(iceRestart = true)
            }
            main.postDelayed(this, 8_000L)
        }
    }

    private fun startReconnect() {
        if (closed || reconnecting || snapshot.status !in setOf(AudioCallStatus.CONNECTING,
                AudioCallStatus.CONNECTED, AudioCallStatus.RECONNECTING)
        ) return
        reconnecting = true
        reconnectDeadlineMs = SystemClock.elapsedRealtime() + 30_000L
        if (snapshot.status == AudioCallStatus.CONNECTED) {
            callId?.let { signaling.respond(it, "reconnecting") }
            publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.NetworkLost),
                visible = uiState.visible, message = "Reconnecting…")
        }
        main.postDelayed(reconnect, 2_000L)
    }

    private fun stopReconnect() {
        reconnecting = false
        main.removeCallbacks(reconnect)
    }

    /** Keeps the server aware of this device and catches status changes missed by the socket. */
    private val heartbeat = object : Runnable {
        override fun run() {
            val id = callId ?: return
            if (closed || snapshot.isTerminal) return
            signaling.heartbeat(id) { status ->
                main.post { if (!closed && id == callId) applyServerStatus(status) }
            }
            main.postDelayed(this, 10_000L)
        }
    }

    private fun startHeartbeat() {
        main.removeCallbacks(heartbeat)
        main.postDelayed(heartbeat, 3_000L)
    }

    fun minimizeCallInterface() {
        if (closed || callId == null) return
        if (snapshot.status in setOf(
                AudioCallStatus.RINGING,
                AudioCallStatus.CONNECTING,
                AudioCallStatus.CONNECTED,
                AudioCallStatus.RECONNECTING
            )
        ) {
            publish(visible = false)
        }
    }

    fun showActiveCallInterface() {
        if (closed || callId == null) return
        if (snapshot.status in setOf(
                AudioCallStatus.RINGING,
                AudioCallStatus.CONNECTING,
                AudioCallStatus.CONNECTED,
                AudioCallStatus.RECONNECTING
            )
        ) {
            publish(visible = true)
        }
    }

    fun startOutgoingCall() {
        if (closed || uiState.visible) return
        ringDeadlineElapsedMs = SystemClock.elapsedRealtime() + 45_000L
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.OutgoingStarted),
            visible = true, message = "Calling…")
        ringbackTone.start()
        scheduleRingTimeout(45_000L)
        signaling.createCall(conversationId) { result ->
            result.onSuccess { id ->
                if (closed || snapshot.status != AudioCallStatus.RINGING) {
                    signaling.respond(id, "cancel")
                    return@onSuccess
                }
                callId = id
                publish(visible = true)
                signaling.subscribe(id)
                startHeartbeat()
                // The receiver reconciles durable signals after joining, so the offer
                // can be published immediately without an artificial ringing delay.
                createMediaEngine { if (!closed && callId == id) createAndPublishOffer() }
            }.onFailure { fail(it.message ?: "Could not start the call.") }
        }
    }

    fun acceptIncomingCall() {
        val id = callId ?: return
        if (snapshot.direction != AudioCallDirection.INCOMING || closed) return
        incomingRingtone.stop()
        // Start preparing ICE + the peer connection while the accept RPC is in flight.
        // The user has explicitly accepted, so microphone initialization is now permitted.
        createMediaEngine {
            if (snapshot.status == AudioCallStatus.CONNECTING) {
                pendingOffer?.let(::applyOfferAndAnswer)
            }
        }
        signaling.respond(id, "accept") { result ->
            result.onSuccess {
                if (closed || snapshot.status != AudioCallStatus.RINGING) return@onSuccess
                main.removeCallbacks(ringTimeout)
                publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Accepted),
                    visible = true, message = "Connecting…")
                if (engine != null) pendingOffer?.let(::applyOfferAndAnswer)
            }.onFailure { fail(it.message ?: "Could not accept the call.") }
        }
    }

    fun rejectIncomingCall() {
        incomingRingtone.stop()
        val id = callId ?: return
        signaling.respond(id, "reject") { result ->
            result.onSuccess {
                finishRemote(AudioCallEvent.Rejected, "Call declined")
            }.onFailure { fail(it.message ?: "Could not decline the call.") }
        }
    }

    fun endCall() {
        ringbackTone.stop()
        incomingRingtone.stop()
        val id = callId
        if (id != null) {
            val action = when {
                snapshot.status == AudioCallStatus.RINGING &&
                    snapshot.direction == AudioCallDirection.OUTGOING -> "cancel"
                snapshot.status == AudioCallStatus.RINGING &&
                    snapshot.direction == AudioCallDirection.INCOMING -> "reject"
                else -> "end"
            }
            signaling.respond(id, action) { }
        }
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Ended),
            visible = false, message = "Call ended")
        releaseMedia()
        callId = null
        ringDeadlineElapsedMs = null
        connectedAtElapsedMs = null
    }

    fun toggleMute() {
        val next = !uiState.muted
        runCatching { engine?.setMuted(next) }.onFailure { Log.w(TAG, "Mute toggle failed", it) }
        publish(muted = next)
    }

    fun toggleSpeaker() {
        val next = !uiState.speaker
        runCatching { engine?.setSpeakerphoneEnabled(next) }
            .onFailure { Log.w(TAG, "Speaker toggle failed", it) }
        publish(speaker = next)
    }

    override fun onCallChanged(call: AudioCallSignalingRepository.Call) {
        if (call.conversationId != conversationId) return
        val userId = session.userId ?: return
        if (call.callerId != userId && call.calleeId != userId) return
        if (call.callerId != otherUserId && call.calleeId != otherUserId) return
        if (call.calleeId == userId && call.callerId == otherUserId &&
            call.status == "ringing" && callId == null) {
            callId = call.id
            val remainingMs = runCatching {
                Instant.parse(call.expiresAt).toEpochMilli() - System.currentTimeMillis()
            }.getOrDefault(45_000L).coerceIn(0L, 45_000L)
            ringDeadlineElapsedMs = SystemClock.elapsedRealtime() + remainingMs
            snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.IncomingReceived)
            publish(snapshot = snapshot, visible = true, message = "Incoming audio call")
            // In the foreground the app rings itself; in the background the notification does.
            if (com.teddy.bpositive.data.MessagingNotificationState.isAppInForeground()) {
                com.teddy.bpositive.messaging.notification.IncomingCallNotifier.cancel(appContext, call.id)
                incomingRingtone.start()
            }
            scheduleRingTimeout(remainingMs)
            // Fetch relay credentials while ringing; microphone capture remains gated by Accept.
            prefetchIceServers()
            signaling.subscribe(call.id)
            startHeartbeat()
            return
        }
        if (call.id != callId) return
        applyServerStatus(call.status)
    }

    private fun applyServerStatus(status: String) {
        if (snapshot.isTerminal) return
        when (status) {
            "rejected" -> finishRemote(AudioCallEvent.Rejected, "Call declined")
            "cancelled" -> finishRemote(AudioCallEvent.Cancelled, "Call cancelled")
            "missed" -> finishRemote(AudioCallEvent.TimedOut, "Missed call")
            "ended" -> finishRemote(AudioCallEvent.Ended, "Call ended")
            "failed" -> finishRemote(AudioCallEvent.Failed, "Call failed")
            "connecting" -> {
                if (snapshot.direction == AudioCallDirection.OUTGOING &&
                    snapshot.status == AudioCallStatus.RINGING) {
                    main.removeCallbacks(ringTimeout)
                    ringbackTone.stop()
                    publish(
                        snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Accepted),
                        visible = true,
                        message = "Connecting…"
                    )
                }
            }
            "connected" -> {
                // While reconnecting, only our own media state may declare recovery.
                if (snapshot.status == AudioCallStatus.CONNECTING && !reconnecting) markConnected()
            }
            else -> Unit
        }
    }

    override fun onSignal(signal: AudioCallSignalingRepository.Signal) {
        if (signal.callId != callId || signal.senderId == session.userId) return
        when (signal.type) {
            "offer" -> {
                pendingOffer = signal.payload.optString("sdp").takeIf { it.isNotBlank() }
                if (snapshot.direction == AudioCallDirection.INCOMING &&
                    snapshot.status in setOf(AudioCallStatus.CONNECTING,
                        AudioCallStatus.CONNECTED, AudioCallStatus.RECONNECTING)) {
                    pendingOffer?.let(::applyOfferAndAnswer)
                }
            }
            "answer" -> {
                val sdp = signal.payload.optString("sdp")
                if (sdp.isNotBlank()) {
                    main.removeCallbacks(ringTimeout)
                    ringbackTone.stop()
                    if (snapshot.status == AudioCallStatus.RINGING) {
                        publish(
                            snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Accepted),
                            visible = true,
                            message = "Connecting…"
                        )
                    }
                    flushLocalCandidates()
                    engine?.applyAnswer(sdp) { result ->
                    result.onSuccess {
                        remoteDescriptionReady = true
                        flushCandidates()
                    }.onFailure {
                        // A stale answer during a network restart is not fatal.
                        if (reconnecting) Log.w(TAG, "Ignoring a stale restart answer.", it)
                        else fail(it.message ?: "Could not apply the call answer.")
                    }
                    }
                }
            }
            "ice_candidate" -> {
                val candidate = runCatching {
                    IceCandidate(
                        signal.payload.optString("sdp_mid").takeIf { it.isNotBlank() },
                        signal.payload.optInt("sdp_m_line_index"),
                        signal.payload.getString("candidate")
                    )
                }.getOrNull() ?: return
                if (remoteDescriptionReady) engine?.addRemoteIceCandidate(candidate)
                else synchronized(pendingCandidates) { pendingCandidates.add(candidate) }
            }
            else -> Unit
        }
    }

    override fun onSubscriptionState(connected: Boolean, message: String?) {
        if (!connected && uiState.visible && message != null) {
            publish(message = "Reconnecting call signaling…")
        }
    }

    private fun prefetchIceServers() {
        if (closed || prefetchedIceServers != null || iceServerFetchInFlight) return
        iceServerFetchInFlight = true
        signaling.fetchIceServers { result ->
            iceServerFetchInFlight = false
            if (!closed) {
                prefetchedIceServers = result.getOrNull()
                val callbacks = synchronized(pendingMediaReadyCallbacks) {
                    pendingMediaReadyCallbacks.toList().also { pendingMediaReadyCallbacks.clear() }
                }
                callbacks.forEach { callback ->
                    if (!closed) initializeMediaEngine(prefetchedIceServers.orEmpty(), callback)
                }
            }
        }
    }

    private fun createMediaEngine(onReady: () -> Unit = {}) {
        if (engine != null) { onReady(); return }
        prefetchedIceServers?.let { initializeMediaEngine(it, onReady); return }
        if (iceServerFetchInFlight) {
            synchronized(pendingMediaReadyCallbacks) { pendingMediaReadyCallbacks.add(onReady) }
            return
        }
        signaling.fetchIceServers { result ->
            if (closed || engine != null) return@fetchIceServers
            initializeMediaEngine(result.getOrNull().orEmpty(), onReady)
        }
    }

    private fun initializeMediaEngine(serverValues: List<JSONObject>, onReady: () -> Unit) {
        if (closed || engine != null) return
        val configuredServers = serverValues.mapNotNull(::parseIceServer)
        val iceServers = configuredServers.ifEmpty {
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        }
        try {
            engine = WebRtcAudioEngine(appContext, iceServers, object : WebRtcAudioEngine.Listener {
                override fun onLocalIceCandidate(candidate: IceCandidate) {
                    if (snapshot.status == AudioCallStatus.RINGING) {
                        synchronized(pendingLocalCandidates) { pendingLocalCandidates.add(candidate) }
                    } else publishLocalCandidate(candidate)
                }

                override fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState) {
                    when (state) {
                        PeerConnection.PeerConnectionState.CONNECTED -> main.post {
                            if (closed || snapshot.isTerminal) return@post
                            stopReconnect()
                            callId?.let { signaling.respond(it, "connected") }
                            markConnected()
                        }
                        PeerConnection.PeerConnectionState.DISCONNECTED,
                        PeerConnection.PeerConnectionState.FAILED -> main.post { startReconnect() }
                        PeerConnection.PeerConnectionState.CLOSED -> Unit
                        else -> Unit
                    }
                }
            })
            val serviceIntent = Intent(appContext, AudioCallForegroundService::class.java)
                .putExtra(AudioCallForegroundService.EXTRA_CALL_ID, callId)
                .putExtra(AudioCallForegroundService.EXTRA_CONVERSATION_ID, conversationId)
            appContext.startForegroundService(serviceIntent)
            if (configuredServers.isEmpty()) {
                publish(message = "TURN is not configured; this call may not connect on restrictive networks.")
            }
            main.post { if (!closed) onReady() }
        } catch (error: Throwable) {
            fail(error.message ?: "Could not start the microphone.")
        }
    }

    private fun parseIceServer(value: JSONObject): PeerConnection.IceServer? = runCatching {
        val rawUrls = value.opt("urls")
        val urls = when (rawUrls) {
            is org.json.JSONArray -> (0 until rawUrls.length()).mapNotNull { rawUrls.optString(it).takeIf(String::isNotBlank) }
            is String -> listOf(rawUrls)
            else -> emptyList()
        }.filter { it.startsWith("stun:", true) || it.startsWith("turn:", true) || it.startsWith("turns:", true) }
        if (urls.isEmpty()) return null
        val builder = PeerConnection.IceServer.builder(urls)
        value.optString("username").takeIf { it.isNotBlank() }?.let(builder::setUsername)
        value.optString("credential").takeIf { it.isNotBlank() }?.let(builder::setPassword)
        builder.createIceServer()
    }.getOrNull()

    private fun createAndPublishOffer(iceRestart: Boolean = false) {
        val id = callId ?: return
        val media = engine ?: return
        media.createOffer(iceRestart) { result ->
            result.onSuccess { sdp ->
                signaling.publishSignal(id, "offer", JSONObject().put("sdp", sdp)) { published ->
                    // Offline while reconnecting is expected; the next attempt retries.
                    published.onFailure { if (!reconnecting) fail(it.message ?: "Could not send the call offer.") }
                }
            }.onFailure { if (!reconnecting) fail(it.message ?: "Could not create the call offer.") }
        }
    }

    private fun applyOfferAndAnswer(sdp: String) {
        val id = callId ?: return
        val media = engine ?: return
        if (sdp == appliedOffer) return
        appliedOffer = sdp
        media.acceptOfferAndCreateAnswer(sdp) { result ->
            result.onSuccess { answer ->
                remoteDescriptionReady = true
                flushCandidates()
                signaling.publishSignal(id, "answer", JSONObject().put("sdp", answer)) { published ->
                    published.onFailure { if (!reconnecting) fail(it.message ?: "Could not send the call answer.") }
                }
            }.onFailure { fail(it.message ?: "Could not process the incoming call.") }
        }
    }

    private fun flushLocalCandidates() {
        val queued = synchronized(pendingLocalCandidates) {
            pendingLocalCandidates.toList().also { pendingLocalCandidates.clear() }
        }
        queued.forEach(::publishLocalCandidate)
    }

    private fun publishLocalCandidate(candidate: IceCandidate) {
        val id = callId ?: return
        signaling.publishSignal(id, "ice_candidate", JSONObject()
            .put("candidate", candidate.sdp)
            .put("sdp_mid", candidate.sdpMid)
            .put("sdp_m_line_index", candidate.sdpMLineIndex)) { result ->
            result.onFailure { Log.w(TAG, "Could not publish an ICE candidate.", it) }
        }
    }
    private fun flushCandidates() {
        val queued = synchronized(pendingCandidates) {
            pendingCandidates.toList().also { pendingCandidates.clear() }
        }
        queued.forEach { candidate -> runCatching { engine?.addRemoteIceCandidate(candidate) } }
    }

    private fun markConnected() {
        ringbackTone.stop()
        if (connectedAtElapsedMs == null) connectedAtElapsedMs = SystemClock.elapsedRealtime()
        main.removeCallbacks(ringTimeout)
        main.removeCallbacks(callTicker)
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Connected),
            visible = true, message = "Connected",
            elapsedSeconds = ((SystemClock.elapsedRealtime() - (connectedAtElapsedMs ?: SystemClock.elapsedRealtime())) / 1_000L).coerceAtLeast(0L))
        startCallTicker()
    }

    private fun startCallTicker() {
        main.removeCallbacks(callTicker)
        main.postDelayed(callTicker, 1_000L)
    }

    private fun scheduleRingTimeout(delayMs: Long) {
        main.removeCallbacks(ringTimeout)
        main.postDelayed(ringTimeout, delayMs.coerceAtLeast(0L))
    }

    private fun finishRemote(event: AudioCallEvent, message: String) {
        ringbackTone.stop()
        incomingRingtone.stop()
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        publish(snapshot = AudioCallStateMachine.transition(snapshot, event), visible = false, message = message)
        releaseMedia()
        callId = null
        ringDeadlineElapsedMs = null
        connectedAtElapsedMs = null
    }

    private fun fail(message: String) {
        ringbackTone.stop()
        incomingRingtone.stop()
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        callId?.let {
            signaling.logFailure(it, message)
            signaling.respond(it, "fail")
        }
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Failed),
            visible = true, message = message)
        releaseMedia()
    }

    private fun releaseMedia() {
        stopReconnect()
        main.removeCallbacks(heartbeat)
        appliedOffer = null
        runCatching { engine?.close() }
        engine = null
        appContext.stopService(Intent(appContext, AudioCallForegroundService::class.java))
        remoteDescriptionReady = false
        pendingOffer = null
        synchronized(pendingCandidates) { pendingCandidates.clear() }
        synchronized(pendingLocalCandidates) { pendingLocalCandidates.clear() }
        synchronized(pendingMediaReadyCallbacks) { pendingMediaReadyCallbacks.clear() }
        prefetchedIceServers = null
        iceServerFetchInFlight = false
    }

    private fun publish(
        snapshot: AudioCallSnapshot = this.snapshot,
        visible: Boolean = uiState.visible,
        muted: Boolean = uiState.muted,
        speaker: Boolean = uiState.speaker,
        message: String = uiState.message,
        elapsedSeconds: Long = uiState.elapsedSeconds
    ) {
        this.snapshot = snapshot
        val next = UiState(visible, snapshot.direction, snapshot.status, muted, speaker, message,
            elapsedSeconds, callId)
        uiState = next
        main.post { if (!closed) listener.onStateChanged(next) }
    }

    override fun close() {
        if (closed) return
        val id = callId
        if (id != null) {
            val action = when {
                snapshot.status == AudioCallStatus.RINGING && snapshot.direction == AudioCallDirection.OUTGOING -> "cancel"
                snapshot.status == AudioCallStatus.RINGING && snapshot.direction == AudioCallDirection.INCOMING -> "reject"
                snapshot.status in setOf(AudioCallStatus.CONNECTING, AudioCallStatus.CONNECTED, AudioCallStatus.RECONNECTING) -> "end"
                else -> null
            }
            if (action != null) signaling.respond(id, action)
        }
        closed = true
        ringbackTone.stop()
        incomingRingtone.stop()
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        runCatching { releaseMedia() }
        runCatching { signaling.close() }
    }

    companion object { private const val TAG = "TeddyAudioCall" }
}
