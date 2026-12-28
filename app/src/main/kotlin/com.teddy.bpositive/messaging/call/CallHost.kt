package com.teddy.bpositive.messaging.call

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.teddy.bpositive.data.SupabaseSessionManager
import com.teddy.bpositive.messaging.domain.AudioCallStatus
import com.teddy.bpositive.messaging.notification.PendingCallAnswer
import com.teddy.bpositive.ui.screens.messaging.chat.AudioCallOverlay

/** App-wide call UI: full overlay, a "return to call" pill, and answering from a notification. */
@Composable
fun CallHost(session: SupabaseSessionManager.Session?) {
    val context = LocalContext.current
    // A null session while the app is still loading is not a sign-out; check storage first.
    LaunchedEffect(session?.userId) {
        if (session != null || SupabaseSessionManager.load(context.applicationContext) == null) {
            CallManager.bind(context, session)
        }
    }

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) CallManager.accept()
        else Toast.makeText(context, "Microphone permission is required for audio calls.", Toast.LENGTH_LONG).show()
    }
    fun accept() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            CallManager.accept()
        } else microphone.launch(Manifest.permission.RECORD_AUDIO)
    }

    val state = CallManager.state
    val pending = PendingCallAnswer.callId
    LaunchedEffect(pending, state.callId, state.status) {
        if (pending != null && pending == state.callId && state.status == AudioCallStatus.RINGING) {
            PendingCallAnswer.callId = null
            accept()
        }
    }

    val peer = CallManager.peer ?: return
    AudioCallOverlay(
        displayName = peer.name,
        avatarUrl = peer.avatarUrl,
        state = state,
        onAccept = { accept() },
        onReject = { CallManager.reject() },
        onMinimize = { CallManager.minimize() },
        onToggleMute = { CallManager.toggleMute() },
        onToggleSpeaker = { CallManager.toggleSpeaker() },
        onEnd = { CallManager.end() }
    )
    if (!state.visible && state.callId != null && CallManager.isBusy) {
        Popup(alignment = Alignment.TopCenter) {
            Button(
                onClick = { CallManager.showInterface() },
                modifier = Modifier.statusBarsPadding().padding(top = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A36A), contentColor = Color.White)
            ) { Text("Return to call · ${peer.name}") }
        }
    }
}
