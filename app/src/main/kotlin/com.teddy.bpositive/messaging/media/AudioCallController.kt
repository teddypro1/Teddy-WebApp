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
    private val displayName: String = "Audio call",
    private val avatarUrl: String? = null,
    listener: Listener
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
    @Volatile private var listener: Listener? = listener
    private val signaling = AudioCallSignalingRepository(session, this)
    @Volatile private var snapshot = AudioCallSnapshot()
    @Volatile private var uiState = UiState()
    @Volatile private var callId: String? = null
    @Volatile private var engine: WebRtcAudioEngine? = null
    @Volatile private var remoteDescriptionReady = false
    private val pendingCandidates = mutableListOf<IceCandidate>()
    private val pendingLocalCandidates = mutableListOf<IceCandidate>()
    private var pendingOffer: String? = null
    @Volatile private var acceptRequestInFlight = false
    @Volatile private var offerProcessing = false
    @Volatile private var offerApplied = false
    @Volatile private var prefetchedIceServers: List<JSONObject>? = null
    @Volatile private var iceServerFetchInFlight = false
    private val pendingMediaReadyCallbacks = mutableListOf<() -> Unit>()
    private var closed = false
    private var ringDeadlineElapsedMs: Long? = null
    private var connectedAtElapsedMs: Long? = null
    private val connectionTimeout = Runnable {
        if (!closed && snapshot.status == AudioCallStatus.CONNECTING) fail("Could not establish the audio connection. Please try again.")
    }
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
            // The call clock belongs to the call session, not the full-screen UI.
            // Keep it running while the call interface is minimized.
            if (closed) return
            if (snapshot.status != AudioCallStatus.CONNECTED &&
                snapshot.status != AudioCallStatus.RECONNECTING
            ) return
            val connectedAt = connectedAtElapsedMs ?: return
            publish(elapsedSeconds = ((SystemClock.elapsedRealtime() - connectedAt) / 1_000L)
                .coerceAtLeast(0L))
            main.postDelayed(this, 1_000L)
        }
    }

    fun startListening() {
        if (closed || session.userId.isNullOrBlank() || callId != null) return
        signaling.subscribeIncomingCalls(session.userId)
    }

    internal fun attachListener(value: Listener) {
        listener = value
        main.post { if (!closed) value.onStateChanged(uiState) }
    }

    internal fun detachListener() {
        listener = null
    }

    internal fun belongsTo(userId: String): Boolean = session.userId == userId

    internal fun matchesTarget(conversationId: String, otherUserId: String): Boolean =
        this.conversationId == conversationId && this.otherUserId == otherUserId

    internal fun hasActiveCall(): Boolean = callId != null && snapshot.status in setOf(
        AudioCallStatus.RINGING, AudioCallStatus.CONNECTING,
        AudioCallStatus.CONNECTED, AudioCallStatus.RECONNECTING
    )

    internal fun currentUiState(): UiState = uiState

    internal fun currentTarget(): AudioCallControllerRegistry.CallTarget =
        AudioCallControllerRegistry.CallTarget(conversationId, otherUserId, displayName, avatarUrl)

    fun loadIncomingCall(callId: String, callback: (Boolean) -> Unit = {}) {
        if (closed || callId.isBlank()) { callback(false); return }
        signaling.fetchCall(callId) { result ->
            val call = result.getOrNull()
            val valid = call != null && call.id == callId &&
                call.conversationId == conversationId &&
                call.calleeId == session.userId && call.callerId == otherUserId &&
                call.status == "ringing"
            main.post {
                if (closed || !valid) {
                    result.exceptionOrNull()?.let {
                        Log.w(TAG, "Could not restore incoming call from notification.", it)
                    }
                    callback(false)
                    return@post
                }
                onCallChanged(requireNotNull(call))
                callback(true)
            }
        }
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
        if (closed) return
        // Never create a second server call while this conversation already owns
        // a ringing, connecting, connected, or reconnecting call.
        if (snapshot.status in setOf(
                AudioCallStatus.RINGING,
                AudioCallStatus.CONNECTING,
                AudioCallStatus.CONNECTED,
                AudioCallStatus.RECONNECTING
            )
        ) {
            if (callId != null) showActiveCallInterface()
            return
        }
        ringDeadlineElapsedMs = SystemClock.elapsedRealtime() + 45_000L
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.OutgoingStarted),
            visible = true, message = "Calling…")
        scheduleRingTimeout(45_000L)
        signaling.createCall(conversationId) { result ->
            result.onSuccess { id ->
                if (closed || snapshot.status != AudioCallStatus.RINGING) {
                    signaling.respond(id, "cancel")
                    return@onSuccess
                }
                callId = id
                publish(visible = true)
                if (!startCallForegroundService()) {
                    fail("Could not start the foreground audio call service.")
                    return@onSuccess
                }
                signaling.subscribe(id)
                // The receiver reconciles durable signals after joining, so the offer
                // can be published immediately without an artificial ringing delay.
                createMediaEngine { if (!closed && callId == id) createAndPublishOffer() }
            }.onFailure { fail(it.message ?: "Could not start the call.") }
        }
    }

    fun acceptIncomingCall() {
        val id = callId ?: return
        if (snapshot.direction != AudioCallDirection.INCOMING || closed || acceptRequestInFlight) return
        acceptRequestInFlight = true
        if (!startCallForegroundService()) {
            acceptRequestInFlight = false
            fail("Could not start the foreground audio call service.")
            return
        }
        // Start preparing ICE + the peer connection while the accept RPC is in flight.
        // The user has explicitly accepted, so microphone initialization is now permitted.
        createMediaEngine {
            if (snapshot.status == AudioCallStatus.CONNECTING) {
                pendingOffer?.let(::applyOfferAndAnswer)
            }
        }
        signaling.respond(id, "accept") { result ->
            result.onSuccess {
                acceptRequestInFlight = false
                if (closed || snapshot.status != AudioCallStatus.RINGING) return@onSuccess
                main.removeCallbacks(ringTimeout)
                publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Accepted),
                    visible = true, message = "Connecting…")
                scheduleConnectionTimeout()
                if (engine != null) pendingOffer?.let(::applyOfferAndAnswer)
            }.onFailure {
                acceptRequestInFlight = false
                fail(it.message ?: "Could not accept the call.")
            }
        }
    }

    fun rejectIncomingCall() {
        val id = callId ?: return
        signaling.respond(id, "reject") { result ->
            result.onSuccess {
                finishRemote(AudioCallEvent.Rejected, "Call declined")
            }.onFailure { fail(it.message ?: "Could not decline the call.") }
        }
    }

    fun endCall() {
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
        main.removeCallbacks(connectionTimeout)
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Ended),
            visible = false, message = "Call ended")
        releaseMedia()
        callId = null
        session.userId?.let(signaling::subscribeIncomingCalls)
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
            scheduleRingTimeout(remainingMs)
            // Fetch relay credentials while ringing; microphone capture remains gated by Accept.
            prefetchIceServers()
            signaling.subscribe(call.id)
            return
        }
        if (call.id != callId) return
        when (call.status) {
            "rejected" -> finishRemote(AudioCallEvent.Rejected, "Call declined")
            "cancelled" -> finishRemote(AudioCallEvent.Cancelled, "Call cancelled")
            "missed" -> finishRemote(AudioCallEvent.TimedOut, "Missed call")
            "ended" -> finishRemote(AudioCallEvent.Ended, "Call ended")
            "failed" -> finishRemote(AudioCallEvent.Failed, "Call failed")
            "connecting" -> {
                if (snapshot.status == AudioCallStatus.RINGING) {
                    publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Accepted),
                        visible = true, message = "Connecting…")
                    scheduleConnectionTimeout()
                }
            }
            "connected" -> {
                if (snapshot.status == AudioCallStatus.CONNECTING ||
                    snapshot.status == AudioCallStatus.RECONNECTING) {
                    markConnected()
                }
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
                    snapshot.status == AudioCallStatus.CONNECTING) {
                    pendingOffer?.let(::applyOfferAndAnswer)
                }
            }
            "answer" -> {
                val sdp = signal.payload.optString("sdp")
                if (sdp.isNotBlank()) {
                    publish(
                        snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Accepted),
                        visible = true,
                        message = "Connecting…"
                    )
                    scheduleConnectionTimeout()
                    flushLocalCandidates()
                    engine?.applyAnswer(sdp) { result ->
                    result.onSuccess {
                        remoteDescriptionReady = true
                        flushCandidates()
                    }.onFailure { fail(it.message ?: "Could not apply the call answer.") }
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
                if (remoteDescriptionReady) addRemoteCandidateWithRetry(candidate)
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
                result.exceptionOrNull()?.let { Log.e(TAG, "Could not load TURN relay credentials.", it) }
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
            result.exceptionOrNull()?.let {
                Log.e(TAG, "Could not load TURN relay credentials.", it)
                fail("Could not load secure call relay. Check your internet connection and try again.")
                return@fetchIceServers
            }
            initializeMediaEngine(result.getOrNull().orEmpty(), onReady)
        }
    }

    private fun initializeMediaEngine(serverValues: List<JSONObject>, onReady: () -> Unit) {
        if (closed || engine != null) return
        val configuredServers = serverValues.mapNotNull(::parseIceServer)
        val hasTurnRelay = serverValues.any { value ->
            val raw = value.opt("urls")
            when (raw) {
                is org.json.JSONArray -> (0 until raw.length()).any { raw.optString(it).startsWith("turn:", true) || raw.optString(it).startsWith("turns:", true) }
                is String -> raw.startsWith("turn:", true) || raw.startsWith("turns:", true)
                else -> false
            }
        }
        if (configuredServers.isEmpty() || !hasTurnRelay) {
            fail("Secure TURN relay is unavailable. Please check the call relay configuration and try again.")
            return
        }
        val iceServers = configuredServers
        try {
            engine = WebRtcAudioEngine(appContext, iceServers, object : WebRtcAudioEngine.Listener {
                override fun onLocalIceCandidate(candidate: IceCandidate) {
                    if (snapshot.status == AudioCallStatus.RINGING) {
                        synchronized(pendingLocalCandidates) { pendingLocalCandidates.add(candidate) }
                    } else publishLocalCandidate(candidate)
                }

                override fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState) {
                    when (state) {
                        PeerConnection.PeerConnectionState.CONNECTED -> {
                            callId?.let { signaling.respond(it, "connected") }
                            markConnected()
                        }
                        PeerConnection.PeerConnectionState.DISCONNECTED -> {
                            callId?.let { signaling.respond(it, "reconnecting") }
                            publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.NetworkLost),
                                visible = true, message = "Reconnecting…")
                        }
                        PeerConnection.PeerConnectionState.FAILED ->
                            fail("Connection failed. Check your network and try again.")
                        PeerConnection.PeerConnectionState.CLOSED -> Unit
                        else -> Unit
                    }
                }
            })
            if (configuredServers.isEmpty()) {
                publish(message = "TURN is not configured; this call may not connect on restrictive networks.")
            }
            main.post { if (!closed) onReady() }
        } catch (error: Throwable) {
            fail(error.message ?: "Could not start the microphone.")
        }
    }

    private fun startCallForegroundService(): Boolean = runCatching {
        val id = callId ?: return false
        val serviceIntent = Intent(appContext, AudioCallForegroundService::class.java)
            .putExtra(AudioCallForegroundService.EXTRA_CALL_ID, id)
            .putExtra(AudioCallForegroundService.EXTRA_CONVERSATION_ID, conversationId)
            .putExtra(AudioCallForegroundService.EXTRA_DISPLAY_NAME, displayName)
            .putExtra(AudioCallForegroundService.EXTRA_AVATAR_URL, avatarUrl)
        appContext.startForegroundService(serviceIntent)
        true
    }.onFailure { Log.e(TAG, "Could not promote the active call to foreground.", it) }
        .getOrDefault(false)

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

    private fun createAndPublishOffer() {
        val id = callId ?: return
        val media = engine ?: return
        media.createOffer { result ->
            result.onSuccess { sdp ->
                signaling.publishSignal(id, "offer", JSONObject().put("sdp", sdp)) { published ->
                    published.onFailure { fail(it.message ?: "Could not send the call offer.") }
                }
            }.onFailure { fail(it.message ?: "Could not create the call offer.") }
        }
    }

    private fun applyOfferAndAnswer(sdp: String) {
        val id = callId ?: return
        val media = engine ?: return
        if (offerProcessing || offerApplied) return
        offerProcessing = true
        media.acceptOfferAndCreateAnswer(sdp) { result ->
            result.onSuccess { answer ->
                offerProcessing = false
                offerApplied = true
                remoteDescriptionReady = true
                // Candidates gathered while the incoming call was still ringing were
                // held locally; publish them as soon as the accepted SDP is installed.
                flushLocalCandidates()
                flushCandidates()
                signaling.publishSignal(id, "answer", JSONObject().put("sdp", answer)) { published ->
                    published.onFailure { fail(it.message ?: "Could not send the call answer.") }
                }
            }.onFailure {
                offerProcessing = false
                fail(it.message ?: "Could not process the incoming call.")
            }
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
        queued.forEach(::addRemoteCandidateWithRetry)
    }

    /** Retry briefly instead of silently dropping candidates rejected during ICE setup. */
    private fun addRemoteCandidateWithRetry(candidate: IceCandidate, attempt: Int = 0) {
        if (closed) return
        val accepted = runCatching { engine?.addRemoteIceCandidate(candidate) == true }
            .onFailure { Log.w(TAG, "Could not add remote ICE candidate.", it) }
            .getOrDefault(false)
        if (!accepted && attempt < 5) {
            main.postDelayed({ addRemoteCandidateWithRetry(candidate, attempt + 1) }, 250L)
        } else if (!accepted) {
            Log.w(TAG, "Remote ICE candidate rejected after ${attempt + 1} attempts (mid=${candidate.sdpMid}, line=${candidate.sdpMLineIndex}).")
        }
    }

    private fun markConnected() {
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

    private fun scheduleConnectionTimeout() {
        main.removeCallbacks(connectionTimeout)
        main.postDelayed(connectionTimeout, CONNECTION_TIMEOUT_MS)
    }

    private fun finishRemote(event: AudioCallEvent, message: String) {
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        main.removeCallbacks(connectionTimeout)
        publish(snapshot = AudioCallStateMachine.transition(snapshot, event), visible = false, message = message)
        releaseMedia()
        callId = null
        session.userId?.let(signaling::subscribeIncomingCalls)
        ringDeadlineElapsedMs = null
        connectedAtElapsedMs = null
    }

    private fun fail(message: String) {
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        main.removeCallbacks(connectionTimeout)
        callId?.let { signaling.respond(it, "fail") }
        publish(snapshot = AudioCallStateMachine.transition(snapshot, AudioCallEvent.Failed),
            visible = true, message = message)
        releaseMedia()
        callId = null
        session.userId?.let(signaling::subscribeIncomingCalls)
    }

    private fun releaseMedia() {
        runCatching { engine?.close() }
        engine = null
        appContext.stopService(Intent(appContext, AudioCallForegroundService::class.java))
        remoteDescriptionReady = false
        pendingOffer = null
        acceptRequestInFlight = false
        offerProcessing = false
        offerApplied = false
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
        main.post { if (!closed) listener?.onStateChanged(next) }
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
        main.removeCallbacks(callTicker)
        main.removeCallbacks(ringTimeout)
        main.removeCallbacks(connectionTimeout)
        runCatching { releaseMedia() }
        runCatching { signaling.close() }
    }

    companion object {
        private const val TAG = "TeddyAudioCall"
        private const val CONNECTION_TIMEOUT_MS = 35_000L
    }
}


/**
 * Process-scoped owner for the active call controller. Compose destinations and Activity
 * recreation may detach their UI observer, but must never close a live WebRTC session.
 * The foreground call service keeps the process important while this owner retains it.
 */
object AudioCallControllerRegistry {
    data class CallTarget(
        val conversationId: String,
        val otherUserId: String,
        val displayName: String,
        val avatarUrl: String?
    )

    @Volatile private var ownerUserId: String? = null
    @Volatile private var controller: AudioCallController? = null

    @Synchronized
    fun obtain(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        otherUserId: String,
        displayName: String,
        avatarUrl: String?,
        listener: AudioCallController.Listener
    ): AudioCallController {
        val current = controller
        if (current != null && current.belongsTo(session.userId.orEmpty()) &&
            (current.hasActiveCall() || current.matchesTarget(conversationId, otherUserId))
        ) {
            current.attachListener(listener)
            return current
        }
        current?.close()
        val next = AudioCallController(
            context = context,
            session = session,
            conversationId = conversationId,
            otherUserId = otherUserId,
            displayName = displayName,
            avatarUrl = avatarUrl,
            listener = listener
        )
        ownerUserId = session.userId
        controller = next
        return next
    }

    fun targetFor(userId: String): CallTarget? {
        val current = controller ?: return null
        return if (ownerUserId == userId && current.hasActiveCall()) current.currentTarget() else null
    }

    fun stateFor(userId: String): AudioCallController.UiState? {
        val current = controller ?: return null
        return if (ownerUserId == userId) current.currentUiState() else null
    }

    @Synchronized
    fun detach(value: AudioCallController) {
        if (controller === value) value.detachListener()
    }

    @Synchronized
    fun clearAll() {
        controller?.close()
        controller = null
        ownerUserId = null
    }
}
