package com.teddy.bpositive

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import com.teddy.bpositive.data.SupabaseAuth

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

    /** Temporary lifecycle diagnostics for investigating unexpected app restarts. */
    private fun logLifecycle(event: String, details: String = "") {
        android.util.Log.i(
            LIFECYCLE_LOG_TAG,
            "event=$event pid=${android.os.Process.myPid()} activity=${System.identityHashCode(this)} " +
                "taskId=$taskId isTaskRoot=$isTaskRoot finishing=$isFinishing " +
                "changingConfigurations=$isChangingConfigurations $details"
        )
    }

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
        // Start loading the call right away instead of waiting for the app UI to restore the session.
        com.teddy.bpositive.data.SupabaseSessionManager.load(applicationContext)?.let {
            com.teddy.bpositive.messaging.call.CallManager.bind(applicationContext, it)
        }
        com.teddy.bpositive.messaging.call.CallManager.showInterface()
        if (intent?.getBooleanExtra(
                com.teddy.bpositive.messaging.notification.IncomingCallNotifier.EXTRA_ANSWER, false
            ) == true
        ) {
            com.teddy.bpositive.messaging.notification.PendingCallAnswer.callId = route.callId
        }
    }

    // [cloud-build] Validate the email callback changes in the cloud Debug APK.
    /** Opens the app from a Supabase email-confirmation redirect and validates the returned token. */
    private fun handleAuthCallbackIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val isLegacyCallback = uri.scheme == AUTH_CALLBACK_SCHEME && uri.host == AUTH_CALLBACK_HOST
        val isHttpsCallback = uri.scheme == "https" &&
            uri.host == AUTH_CALLBACK_HOST_DOMAIN &&
            uri.path == AUTH_CALLBACK_PATH
        if (!isLegacyCallback && !isHttpsCallback) return

        // Supabase's implicit-flow tokens and error details are returned in the URL fragment.
        val fragmentParams = Uri.parse("https://callback.invalid/?\u0024{uri.encodedFragment.orEmpty()}")
        fun parameter(name: String): String? =
            fragmentParams.getQueryParameter(name) ?: uri.getQueryParameter(name)

        val errorDescription = parameter("error_description") ?: parameter("error")
        if (!errorDescription.isNullOrBlank()) {
            Toast.makeText(this, errorDescription, Toast.LENGTH_LONG).show()
            return
        }

        val accessToken = parameter("access_token")
        val refreshToken = parameter("refresh_token")
        val callbackType = parameter("type")
        if (callbackType != null && callbackType !in setOf("signup", "email")) {
            Toast.makeText(this, "This link is not an email confirmation link.", Toast.LENGTH_LONG).show()
            return
        }
        val tokenHash = parameter("token_hash")
        if (!tokenHash.isNullOrBlank()) {
            val verificationType = callbackType ?: "signup"
            if (verificationType !in setOf("signup", "email")) {
                Toast.makeText(this, "This link is not an email confirmation link.", Toast.LENGTH_LONG).show()
                return
            }
            SupabaseAuth.verifyEmailTokenHash(tokenHash, verificationType) { result ->
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
            }
            return
        }

        if (accessToken.isNullOrBlank() || refreshToken.isNullOrBlank()) {
            // Some confirmation redirects complete on Supabase before the app is opened,
            // leaving no session tokens in the final app link. Do not report this as a
            // verification failure; let the user continue with the normal sign-in flow.
            val parameterNames = buildSet {
                addAll(uri.queryParameterNames)
                addAll(Uri.parse("https://callback.invalid/?${uri.encodedFragment.orEmpty()}").queryParameterNames)
            }
            android.util.Log.i("TeddyAuthCallback", "Callback received without session tokens; parameterNames=$parameterNames")
            Toast.makeText(
                this,
                "Email link opened. Please sign in with your email and password.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Do not store or trust tokens supplied by an external URL. Ask Supabase Auth
        // to validate the access token and confirm the email before reporting success.
        SupabaseAuth.verifyEmailCallback(accessToken) { result ->
            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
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
        logLifecycle("onNewIntent", "action=${intent.action} flags=${intent.flags}")
        handleCallIntent(intent)
        handleAuthCallbackIntent(intent)
        setIntent(intent)
        pendingChatNotification = parseChatNotification(intent)
        pendingAudioCallNotification = parseAudioCallNotification(intent)
    }

    override fun onStart() {
        super.onStart()
        logLifecycle("onStart")
        com.teddy.bpositive.data.MessagingNotificationState.setAppInForeground(true)
        // The call channel may have gone stale in the background.
        com.teddy.bpositive.messaging.call.CallManager.refresh()
    }

    override fun onStop() {
        logLifecycle("onStop")
        com.teddy.bpositive.data.MessagingNotificationState.setAppInForeground(false)
        // Never keep an unlocked Vault master key in memory while the app is backgrounded.
        com.teddy.bpositive.security.VaultSessionManager.lock()
        super.onStop()
    }

    /** Ask once for exact-alarm access so the offline New Year greeting can fire at midnight. */
    private fun requestNewYearExactAlarmAccess() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val newYearAt = java.time.ZonedDateTime.of(
            2027, 1, 1, 0, 0, 0, 0, java.time.ZoneId.of("Asia/Dhaka")
        ).toInstant().toEpochMilli()
        if (System.currentTimeMillis() >= newYearAt) return
        val alarmManager = getSystemService(android.app.AlarmManager::class.java)
        if (alarmManager.canScheduleExactAlarms()) return
        val prefs = getSharedPreferences("teddy_new_year_notification", MODE_PRIVATE)
        if (prefs.getBoolean("exact_alarm_prompted", false)) return
        prefs.edit().putBoolean("exact_alarm_prompted", true).apply()
        android.app.AlertDialog.Builder(this)
            .setTitle("Schedule the New Year greeting")
            .setMessage("Allow Alarms & reminders so Teddy can show your New Year greeting at midnight, even without internet. If you skip this, Android may delay the notification.")
            .setPositiveButton("Allow") { _, _ ->
                runCatching {
                    startActivity(
                        Intent(
                            android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                }
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (!isGranted) {
                android.util.Log.i("TeddyFCM", "Notification permission was not granted")
            } else if (requestFullScreenAfterNotificationPermission) {
                requestFullScreenAfterNotificationPermission = false
                requestFullScreenCallPermission()
            }
            if (isGranted && !requestFullScreenAfterNotificationPermission) requestNewYearExactAlarmAccess()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logLifecycle("onCreate", "savedInstanceState=${savedInstanceState != null} action=${intent.action} flags=${intent.flags}")

        // Enable edge-to-edge so the New Chat hero can draw behind the status bar.
        enableEdgeToEdge()
        // Keep Compose in control of system-bar and IME insets.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        pendingChatNotification = parseChatNotification(intent)
        pendingAudioCallNotification = parseAudioCallNotification(intent)
        handleAuthCallbackIntent(intent)
        com.teddy.bpositive.data.NavigationColdStart.onActivityCreated(savedInstanceState != null)
        FcmTokenManager.initialize(this)
        com.teddy.bpositive.data.NewYearNotificationScheduler.schedule(this)
        val openedFromAudioCall = parseAudioCallNotification(intent) != null
        if (savedInstanceState == null) {
            handleCallIntent(intent)
            // Never open system settings over an incoming-call Answer/Decline flow.
            if (!openedFromAudioCall && android.os.Build.VERSION.SDK_INT >= 34) {
                val notificationsGranted =
                    android.os.Build.VERSION.SDK_INT < 33 ||
                        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                if (notificationsGranted) {
                    requestFullScreenCallPermission()
                } else {
                    requestFullScreenAfterNotificationPermission = true
                }
            }
        }
        if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestNewYearExactAlarmAccess()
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
        logLifecycle("onSaveInstanceState")
        outState.putInt(KEY_LAST_ORIENTATION, resources.configuration.orientation)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        logLifecycle("onResume")
        com.teddy.bpositive.app.updates.UpdateManager.onResume(this)
        requestNewYearExactAlarmAccess()
        // Re-register after returning from Android's exact-alarm access settings.
        com.teddy.bpositive.data.NewYearNotificationScheduler.schedule(this, force = true)
    }

    override fun onPause() {
        logLifecycle("onPause")
        super.onPause()
    }

    override fun onDestroy() {
        logLifecycle("onDestroy")
        super.onDestroy()
    }

    companion object {
        private const val LIFECYCLE_LOG_TAG = "TeddyLifecycle"
        private const val KEY_LAST_ORIENTATION = "teddy_last_saved_orientation"
        private const val AUTH_CALLBACK_SCHEME = "com.teddy.bpositive"
        private const val AUTH_CALLBACK_HOST = "auth-callback"
        private const val AUTH_CALLBACK_HOST_DOMAIN = "teddy-website.pages.dev"
        private const val AUTH_CALLBACK_PATH = "/auth-callback"
        const val EXTRA_NOTIFICATION_TYPE = "teddy_notification_type"
        const val EXTRA_CONVERSATION_ID = "teddy_conversation_id"
        const val EXTRA_MESSAGE_ID = "teddy_message_id"
        const val EXTRA_AUDIO_CALL_ID = "audio_call_id"
        const val EXTRA_AUDIO_CALL_CONVERSATION_ID = "audio_call_conversation_id"
    }
}
