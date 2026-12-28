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
    val conversationId: String
)

class MainActivity : ComponentActivity() {
    private var suppressInitialSyncSuccessToast = false
    private var requestFullScreenAfterNotificationPermission = false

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
        return AudioCallNotificationRoute(callId, conversationId)
    }
    fun clearPendingAudioCallNotification(route: AudioCallNotificationRoute) {
        if (pendingAudioCallNotification == route) pendingAudioCallNotification = null
    }

    /** Stops the ringing notification and remembers an Answer tap. */
    private fun handleCallIntent(intent: Intent?) {
        val route = parseAudioCallNotification(intent) ?: return
        com.teddy.bpositive.messaging.notification.IncomingCallNotifier.cancel(this, route.callId)
        if (intent?.getBooleanExtra(
                com.teddy.bpositive.messaging.notification.IncomingCallNotifier.EXTRA_ANSWER, false
            ) == true
        ) {
            com.teddy.bpositive.messaging.notification.PendingCallAnswer.callId = route.callId
        }
    }

    /** Android 14+ may need the user to allow full-screen call alerts; ask once. */
    private fun requestFullScreenCallPermission() {
        if (android.os.Build.VERSION.SDK_INT < 34) return
        val manager = getSystemService(android.app.NotificationManager::class.java)
        val preferences = getSharedPreferences("teddy_call_settings", MODE_PRIVATE)
        if (manager.canUseFullScreenIntent() || preferences.getBoolean("asked_full_screen", false)) return
        preferences.edit().putBoolean("asked_full_screen", true).apply()
        runCatching {
            startActivity(
                Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    android.net.Uri.parse("package:$packageName")
                )
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCallIntent(intent)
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
            } else if (requestFullScreenAfterNotificationPermission) {
                requestFullScreenAfterNotificationPermission = false
                requestFullScreenCallPermission()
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
        val openedFromAudioCall = parseAudioCallNotification(intent) != null
        if (savedInstanceState == null) {
            handleCallIntent(intent)
            // Do not open system settings while the user is answering an incoming call.
            if (!openedFromAudioCall && android.os.Build.VERSION.SDK_INT >= 34) {
                val manager = getSystemService(android.app.NotificationManager::class.java)
                if (!manager.canUseFullScreenIntent()) {
                    requestFullScreenAfterNotificationPermission =
                        android.os.Build.VERSION.SDK_INT < 33 ||
                            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (requestFullScreenAfterNotificationPermission) {
                        requestFullScreenAfterNotificationPermission = false
                        requestFullScreenCallPermission()
                    }
                }
            }
        }
        if (
            !openedFromAudioCall &&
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
    }
}
