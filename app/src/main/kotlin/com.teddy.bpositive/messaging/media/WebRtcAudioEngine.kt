package com.teddy.bpositive.messaging.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import livekit.org.webrtc.AudioSource
import livekit.org.webrtc.AudioTrack
import livekit.org.webrtc.CandidatePairChangeEvent
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpReceiver
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.SdpObserver
import livekit.org.webrtc.SessionDescription
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean
import android.util.Log

/**
 * Audio-only WebRTC media engine. Call signaling and ICE credential retrieval are
 * intentionally owned by separate adapters. No static TURN credentials are embedded.
 */
class WebRtcAudioEngine(
    context: Context,
    iceServers: List<PeerConnection.IceServer>,
    private val listener: Listener
) : AutoCloseable {

    interface Listener {
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState)
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val originalAudioMode = audioManager.mode
    private val originalSpeakerphoneState = audioManager.isSpeakerphoneOn
    private val closed = AtomicBoolean(false)

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            Log.i(TAG, "ICE connection state: $state")
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED ->
                    listener.onConnectionStateChanged(PeerConnection.PeerConnectionState.CONNECTED)
                PeerConnection.IceConnectionState.DISCONNECTED ->
                    listener.onConnectionStateChanged(PeerConnection.PeerConnectionState.DISCONNECTED)
                PeerConnection.IceConnectionState.FAILED ->
                    listener.onConnectionStateChanged(PeerConnection.PeerConnectionState.FAILED)
                PeerConnection.IceConnectionState.CLOSED ->
                    listener.onConnectionStateChanged(PeerConnection.PeerConnectionState.CLOSED)
                else -> Unit
            }
        }
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
            Log.i(TAG, "ICE gathering state: $state")
        }
        override fun onIceCandidate(candidate: IceCandidate) {
            Log.d(TAG, "Local ICE candidate gathered: ${candidate.sdp.substringAfter(" typ ", "unknown").substringBefore(' ')}")
            listener.onLocalIceCandidate(candidate)
        }
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: livekit.org.webrtc.MediaStream) = Unit
        override fun onRemoveStream(stream: livekit.org.webrtc.MediaStream) = Unit
        override fun onDataChannel(channel: livekit.org.webrtc.DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver, streams: Array<out livekit.org.webrtc.MediaStream>) {
            activateRemoteAudioTrack(receiver.track())
        }
        override fun onTrack(transceiver: RtpTransceiver) {
            activateRemoteAudioTrack(transceiver.receiver.track())
        }
        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) =
            listener.onConnectionStateChanged(state)
        override fun onStandardizedIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onSelectedCandidatePairChanged(event: CandidatePairChangeEvent) = Unit
        override fun onRemoveTrack(receiver: RtpReceiver) = Unit
    }

    /**
     * Unified Plan delivers remote media through RtpTransceiver.onTrack.
     * Explicitly enable the received audio track and log its arrival so a
     * negotiated-but-silent call cannot pass unnoticed.
     */
    private fun activateRemoteAudioTrack(track: livekit.org.webrtc.MediaStreamTrack?) {
        val audioTrack = track as? AudioTrack
        if (audioTrack == null) {
            Log.w(TAG, "Remote WebRTC track arrived but was not an audio track: ${track?.kind()}")
            return
        }
        audioTrack.setEnabled(true)
        Log.i(TAG, "Remote audio track enabled: id=${audioTrack.id()}, state=${audioTrack.state()}")
    }

    private val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setOnAudioFocusChangeListener { }
        .build()

    private val audioDeviceModule: JavaAudioDeviceModule
    private val factory: PeerConnectionFactory
    private val peerConnection: PeerConnection
    private val audioSource: AudioSource
    private val localAudioTrack: AudioTrack

    init {
        check(appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) {
            "Microphone permission must be granted before starting an audio call."
        }
        require(iceServers.isNotEmpty()) { "At least one STUN/TURN ICE server is required." }

        synchronized(INIT_LOCK) {
            if (!factoryInitialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .createInitializationOptions()
                )
                factoryInitialized = true
            }
        }

        audioManager.requestAudioFocus(audioFocusRequest)
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioDeviceModule = JavaAudioDeviceModule.builder(appContext).createAudioDeviceModule()
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .createPeerConnectionFactory()

        val configuration = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }
        peerConnection = requireNotNull(factory.createPeerConnection(configuration, observer)) {
            "Unable to create WebRTC peer connection."
        }
        audioSource = factory.createAudioSource(MediaConstraints())
        localAudioTrack = factory.createAudioTrack("teddy-audio-track", audioSource)
        localAudioTrack.setEnabled(true)
        peerConnection.addTrack(localAudioTrack, listOf("teddy-audio-stream"))
    }

    fun createOffer(callback: (Result<String>) -> Unit) {
        checkOpen()
        peerConnection.createOffer(descriptionObserver(callback), MediaConstraints())
    }

    fun acceptOfferAndCreateAnswer(offerSdp: String, callback: (Result<String>) -> Unit) {
        checkOpen()
        peerConnection.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) = Unit
            override fun onSetSuccess() {
                peerConnection.createAnswer(descriptionObserver(callback), MediaConstraints())
            }
            override fun onCreateFailure(error: String?) {
                callback(Result.failure(IllegalStateException(error ?: "Unable to read remote offer.")))
            }
            override fun onSetFailure(error: String?) {
                callback(Result.failure(IllegalStateException(error ?: "Unable to apply remote offer.")))
            }
        }, SessionDescription(SessionDescription.Type.OFFER, offerSdp))
    }

    fun applyAnswer(answerSdp: String, callback: (Result<Unit>) -> Unit) {
        checkOpen()
        peerConnection.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) = Unit
            override fun onSetSuccess() = callback(Result.success(Unit))
            override fun onCreateFailure(error: String?) {
                callback(Result.failure(IllegalStateException(error ?: "Unable to read remote answer.")))
            }
            override fun onSetFailure(error: String?) {
                callback(Result.failure(IllegalStateException(error ?: "Unable to apply remote answer.")))
            }
        }, SessionDescription(SessionDescription.Type.ANSWER, answerSdp))
    }

    fun addRemoteIceCandidate(candidate: IceCandidate): Boolean {
        checkOpen()
        return peerConnection.addIceCandidate(candidate)
    }

    fun setMuted(muted: Boolean) {
        checkOpen()
        localAudioTrack.setEnabled(!muted)
    }

    fun setSpeakerphoneEnabled(enabled: Boolean) {
        checkOpen()
        audioManager.isSpeakerphoneOn = enabled
    }

    private fun descriptionObserver(callback: (Result<String>) -> Unit) = object : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription?) {
            if (description == null) {
                callback(Result.failure(IllegalStateException("WebRTC returned an empty session description.")))
                return
            }
            peerConnection.setLocalDescription(object : SdpObserver {
                override fun onCreateSuccess(value: SessionDescription?) = Unit
                override fun onSetSuccess() = callback(Result.success(description.description))
                override fun onCreateFailure(error: String?) {
                    callback(Result.failure(IllegalStateException(error ?: "Unable to prepare local description.")))
                }
                override fun onSetFailure(error: String?) {
                    callback(Result.failure(IllegalStateException(error ?: "Unable to apply local description.")))
                }
            }, description)
        }
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            callback(Result.failure(IllegalStateException(error ?: "Unable to create session description.")))
        }
        override fun onSetFailure(error: String?) {
            callback(Result.failure(IllegalStateException(error ?: "Unable to set session description.")))
        }
    }

    private fun checkOpen() = check(!closed.get()) { "Audio call media engine is already closed." }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { peerConnection.close() }
        runCatching { peerConnection.dispose() }
        runCatching { localAudioTrack.dispose() }
        runCatching { audioSource.dispose() }
        runCatching { factory.dispose() }
        runCatching { audioDeviceModule.release() }
        audioManager.mode = originalAudioMode
        audioManager.isSpeakerphoneOn = originalSpeakerphoneState
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
    }

    companion object {
        private const val TAG = "TeddyWebRtc"
        private val INIT_LOCK = Any()
        @Volatile private var factoryInitialized = false
    }
}
