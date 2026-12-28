package com.teddy.bpositive.messaging.notification

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.teddy.bpositive.MainActivity
import kotlinx.coroutines.delay

/** Full-screen ringing UI, shown over the lock screen. */
class IncomingCallActivity : ComponentActivity() {
    @Volatile private var isAnswering = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val callId = intent.getStringExtra(MainActivity.EXTRA_AUDIO_CALL_ID).orEmpty()
        val conversationId = intent.getStringExtra(MainActivity.EXTRA_AUDIO_CALL_CONVERSATION_ID).orEmpty()
        if (callId.isBlank() || conversationId.isBlank() || IncomingCallNotifier.isEnded(callId)) {
            finish()
            return
        }
        val name = intent.getStringExtra(IncomingCallNotifier.EXTRA_CALLER_NAME).orEmpty()
        val avatar = intent.getStringExtra(IncomingCallNotifier.EXTRA_AVATAR_URL).orEmpty()

        setContent {
            LaunchedEffect(callId) {
                while (!IncomingCallNotifier.isEnded(callId) || isAnswering) delay(500L)
                if (!isAnswering) finish()
            }
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFF10201D)).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(48.dp))
                Text("Incoming audio call", color = Color(0xFFA9C4BE), fontSize = 16.sp)
                Spacer(Modifier.height(48.dp))
                Box(
                    modifier = Modifier.size(144.dp).clip(CircleShape).background(Color(0xFF2F6F62)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(name.take(1).uppercase(), color = Color.White, fontSize = 56.sp)
                    if (avatar.isNotBlank()) {
                        AsyncImage(
                            model = avatar,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(name, color = Color.White, fontSize = 32.sp)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CallButton("Decline", Icons.Filled.CallEnd, Color(0xFFD33A30)) {
                        sendBroadcast(IncomingCallNotifier.declineIntent(this@IncomingCallActivity, callId))
                        finish()
                    }
                    CallButton("Answer", Icons.Filled.Call, Color(0xFF17804A)) {
                        answer(callId, conversationId)
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    private fun answer(callId: String, conversationId: String) {
        // Keep this activity alive until the asynchronous keyguard dismissal completes.
        isAnswering = true
        // Silence the ringtone first, then ask the user to unlock if needed.
        IncomingCallNotifier.cancel(this, callId)
        val open = {
            startActivity(IncomingCallNotifier.openApp(this, callId, conversationId, true))
            finish()
        }
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (Build.VERSION.SDK_INT >= 26 && keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { open() }
                override fun onDismissCancelled() { open() }
            })
        } else open()
    }

    @Composable
    private fun CallButton(label: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilledIconButton(
                onClick = onClick,
                modifier = Modifier.size(76.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = color, contentColor = Color.White)
            ) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(label, color = Color.White)
        }
    }
}
