package com.teddy.bpositive

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.teddy.bpositive.app.TeddyNotesApp
import com.teddy.bpositive.data.FcmTokenManager

data class ChatNotificationRoute(
    val conversationId: String,
    val messageId: String
)

data class AudioCallNotificationRoute(
    val callId: String,
    val conversationId: String,
    val action: String? = null
)

class MainActivity : ComponentActivity() {
    private var suppressInitialSyncSuccessToast = false

    var pendingChatNotification by mutableStateOf<ChatNotificationRoute?>(null)
        private set
    var pendingAudioCallNotification by mutableStateOf<AudioCallNotificationRoute?>(null)
        private set

    private fun parseChatNotification(intent: Intent?): ChatNotificationRoute? {
        if (intent?.getStringExtra(EXTRA_NOTIFICATION_TYPE) != "chat_message") return null
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID).orEmpty()
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID).orEmpty()
        if (conversationId.isBlank() || messageId.isBlank()) return null
        return ChatNotificationRoute(conversationId, messageId)
    }

    fun clearPendingChatNotification(route: ChatNotificationRoute) {
        if (pendingChatNotification == route) pendingChatNotification = null
    }
    private fun parseAudioCallNotification(intent: Intent?): AudioCallNotificationRoute? {
        if (intent?.getStringExtra(EXTRA_NOTIFICATION_TYPE) != "audio_call") return null
        val callId = intent.getStringExtra(EXTRA_AUDIO_CALL_ID).orEmpty()
        val conversationId = intent.getStringExtra(EXTRA_AUDIO_CALL_CONVERSATION_ID).orEmpty()
        if (callId.isBlank() || conversationId.isBlank()) return null
        val action = intent.getStringExtra(EXTRA_AUDIO_CALL_ACTION)
            ?.takeIf { it == ACTION_ACCEPT_AUDIO_CALL || it == ACTION_DECLINE_AUDIO_CALL }
        return AudioCallNotificationRoute(callId, conversationId, action)
    }
    fun showIncomingAudioCall(callId: String, conversationId: String) {
        if (callId.isBlank() || conversationId.isBlank()) return
        val current = pendingAudioCallNotification
        if (current?.callId == callId) return
        pendingAudioCallNotification = AudioCallNotificationRoute(callId, conversationId)
    }

    fun clearPendingAudioCallNotification(
        route: AudioCallNotificationRoute,
        cancelNotification: Boolean = true
    ) {
        if (pendingAudioCallNotification == route) {
            if (cancelNotification) {
                (getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                    .cancel(route.callId.hashCode())
            }
            pendingAudioCallNotification = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingChatNotification = parseChatNotification(intent)
        pendingAudioCallNotification = parseAudioCallNotification(intent)
    }

    override fun onStart() {
        super.onStart()
        com.teddy.bpositive.data.MessagingNotificationState.setAppInForeground(true)
    }

    override fun onStop() {
        com.teddy.bpositive.data.MessagingNotificationState.setAppInForeground(false)
        // Never keep an unlocked Vault master key in memory while the app is backgrounded.
        com.teddy.bpositive.security.VaultSessionManager.lock()
        super.onStop()
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (!isGranted) {
                android.util.Log.i("TeddyFCM", "Notification permission was not granted")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge so the New Chat hero can draw behind the status bar.
        enableEdgeToEdge()
        // Keep Compose in control of system-bar and IME insets.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        pendingChatNotification = parseChatNotification(intent)
        pendingAudioCallNotification = parseAudioCallNotification(intent)
        FcmTokenManager.initialize(this)
        if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }

        val previousOrientation = savedInstanceState?.getInt(KEY_LAST_ORIENTATION)
            ?: android.content.res.Configuration.ORIENTATION_UNDEFINED
        suppressInitialSyncSuccessToast =
            previousOrientation != android.content.res.Configuration.ORIENTATION_UNDEFINED &&
            previousOrientation != resources.configuration.orientation

        setContent {
            TeddyNotesApp(
                suppressInitialSyncSuccessToast = suppressInitialSyncSuccessToast
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_LAST_ORIENTATION, resources.configuration.orientation)
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val KEY_LAST_ORIENTATION = "teddy_last_saved_orientation"
        const val EXTRA_NOTIFICATION_TYPE = "teddy_notification_type"
        const val EXTRA_CONVERSATION_ID = "teddy_conversation_id"
        const val EXTRA_MESSAGE_ID = "teddy_message_id"
        const val EXTRA_AUDIO_CALL_ID = "audio_call_id"
        const val EXTRA_AUDIO_CALL_CONVERSATION_ID = "audio_call_conversation_id"
        const val EXTRA_AUDIO_CALL_ACTION = "audio_call_action"
        const val ACTION_ACCEPT_AUDIO_CALL = "accept_audio_call"
        const val ACTION_DECLINE_AUDIO_CALL = "decline_audio_call"
    }
}
