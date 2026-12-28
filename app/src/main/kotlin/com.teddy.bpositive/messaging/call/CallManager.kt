package com.teddy.bpositive.messaging.call

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.teddy.bpositive.data.AudioCallHistoryRepository
import com.teddy.bpositive.data.AudioCallSignalingRepository
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.SupabaseSessionManager
import com.teddy.bpositive.messaging.domain.AudioCallStatus
import com.teddy.bpositive.messaging.media.AudioCallController
import java.time.Instant

data class CallPeer(val conversationId: String, val userId: String, val name: String, val avatarUrl: String?)

/**
 * Process-wide owner of the single active audio call. Screens only observe it,
 * so leaving a chat or rotating the phone no longer ends the call.
 * Use from the main thread only.
 */
object CallManager {
    var state by mutableStateOf(AudioCallController.UiState())
        private set
    var peer by mutableStateOf<CallPeer?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var context: Context? = null
    private var session: SupabaseSessionManager.Session? = null
    private var inbox: AudioCallSignalingRepository? = null
    private var controller: AudioCallController? = null

    private val terminal = setOf(
        AudioCallStatus.ENDED, AudioCallStatus.CANCELLED, AudioCallStatus.REJECTED,
        AudioCallStatus.MISSED, AudioCallStatus.FAILED
    )

    val isBusy: Boolean get() = controller != null && state.status !in terminal

    /** Call with the signed-in session, or null after sign-out. */
    fun bind(appContext: Context, next: SupabaseSessionManager.Session?) {
        context = appContext.applicationContext
        AudioCallHistoryRepository.attach(appContext)
        if (next?.userId == session?.userId && inbox != null) return
        release()
        // Do not retain a previous account's caller identity or call UI after sign-out.
        peer = null
        state = AudioCallController.UiState()
        inbox?.close()
        inbox = null
        session = next
        refresh()
    }

    /** (Re)opens the incoming-call channel, which also reloads calls that are ringing now. */
    fun refresh() {
        val active = session ?: return
        val userId = active.userId?.takeIf { it.isNotBlank() } ?: return
        inbox?.close()
        inbox = AudioCallSignalingRepository(active, object : AudioCallSignalingRepository.Listener {
            override fun onCallChanged(call: AudioCallSignalingRepository.Call) = onIncoming(call, userId)
            override fun onSignal(signal: AudioCallSignalingRepository.Signal) = Unit
            override fun onSubscriptionState(connected: Boolean, message: String?) = Unit
        }).also { it.subscribeIncomingCalls(userId) }
    }

    private fun onIncoming(call: AudioCallSignalingRepository.Call, userId: String) {
        val appContext = context ?: return
        if (call.calleeId != userId || call.status != "ringing" || isBusy || state.callId == call.id) return
        val expired = runCatching { Instant.parse(call.expiresAt).toEpochMilli() <= System.currentTimeMillis() }
            .getOrDefault(false)
        if (expired) return
        val known = MessagingHomeRepository.cachedConversations(appContext, userId)
            ?.firstOrNull { it.conversationId == call.conversationId }
        create(CallPeer(call.conversationId, call.callerId, known?.displayName ?: "Incoming call", known?.avatarUrl))
            ?.onCallChanged(call)
    }

    private fun create(next: CallPeer): AudioCallController? {
        val appContext = context ?: return null
        val active = session ?: return null
        release()
        lateinit var created: AudioCallController
        created = AudioCallController(appContext, active, next.conversationId, next.userId) { update ->
            if (controller === created) {
                state = update
                // A failed call stays on screen until the user closes it.
                if (update.status in terminal && !update.visible) main.post {
                    if (controller === created) release()
                }
            }
        }
        controller = created
        peer = next
        state = AudioCallController.UiState()
        return created
    }

    private fun release() {
        val old = controller
        controller = null
        old?.close()
    }

    fun startOutgoing(next: CallPeer) {
        if (isBusy) { controller?.showActiveCallInterface(); return }
        create(next)?.startOutgoingCall()
    }

    fun accept() { controller?.acceptIncomingCall() }
    fun reject() { controller?.rejectIncomingCall() }
    fun end() { controller?.endCall() }
    fun toggleMute() { controller?.toggleMute() }
    fun toggleSpeaker() { controller?.toggleSpeaker() }
    fun minimize() { controller?.minimizeCallInterface() }
    fun showInterface() { controller?.showActiveCallInterface() }
}
