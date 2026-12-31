package com.teddy.bpositive.data

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.teddy.bpositive.MainActivity
import com.teddy.bpositive.R
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tracks the visible chat and suppresses duplicate/foreground chat alerts.
 */
object MessagingNotificationState {
    @Volatile private var activeConversationId: String? = null
    @Volatile private var appInForeground: Boolean = false

    fun setActiveConversation(conversationId: String) { activeConversationId = conversationId }
    fun clearActiveConversation(conversationId: String) {
        if (activeConversationId == conversationId) activeConversationId = null
    }
    fun setAppInForeground(foreground: Boolean) { appInForeground = foreground }
    fun isAppInForeground(): Boolean = appInForeground

    @Synchronized
    fun shouldDisplayChatNotification(context: Context, conversationId: String, messageId: String): Boolean {
        if (messageId.isBlank()) return true
        val preferences = context.getSharedPreferences("teddy_chat_notification_state", Context.MODE_PRIVATE)
        // Stored as an ordered, comma-separated list so the oldest IDs are evicted first
        // (a Set loses insertion order once it is written to SharedPreferences).
        val shownIds = preferences.getString("shown_message_ids_v2", "").orEmpty()
            .split(',').filter { it.isNotBlank() }.toMutableList()
        if (shownIds.contains(messageId)) return false
        shownIds.add(messageId)
        while (shownIds.size > 300) shownIds.removeAt(0)
        preferences.edit().putString("shown_message_ids_v2", shownIds.joinToString(",")).apply()
        return !(appInForeground && activeConversationId == conversationId)
    }
}

/** Small per-conversation notification history used to render MessagingStyle notifications. */
internal object ChatNotificationStore {
    data class Item(val id: String, val senderName: String, val body: String, val timestamp: Long)

    private const val PREFS = "teddy_chat_notification_history"
    private const val MAX_MESSAGES = 8
    private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L

    fun notificationId(conversationId: String): Int =
        (conversationId.hashCode() and 0x7fffffff).coerceAtLeast(1)

    @Synchronized
    fun append(
        context: Context,
        conversationId: String,
        sender: String,
        body: String,
        messageId: String,
        timestampMs: Long = System.currentTimeMillis()
    ): List<Item> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "conversation_$conversationId"
        val now = System.currentTimeMillis()
        val array = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())
        val items = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let {
                Item(it.optString("id"), it.optString("sender"), it.optString("body"), it.optLong("time"))
            }
        }.filter { now - it.timestamp <= MAX_AGE_MS }.toMutableList()
        if (items.none { it.id == messageId }) {
            items.add(Item(messageId, sender, body, timestampMs))
        }
        val kept = items.sortedBy { it.timestamp }.takeLast(MAX_MESSAGES)
        val saved = JSONArray()
        kept.forEach { item ->
            saved.put(JSONObject().put("id", item.id).put("sender", item.senderName)
                .put("body", item.body).put("time", item.timestamp))
        }
        prefs.edit().putString(key, saved.toString()).apply()
        return kept
    }

    /**
     * Drops stored messages that were already read on another device. Returns true when
     * nothing is left, i.e. the notification itself can be dismissed. Messages newer than
     * [readUpToMs] stay, so a late read-sync can never hide a message the user has not seen.
     */
    @Synchronized
    fun clearUpTo(context: Context, conversationId: String, readUpToMs: Long?): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "conversation_$conversationId"
        if (readUpToMs == null) {
            prefs.edit().remove(key).apply()
            return true
        }
        val array = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())
        val remaining = JSONArray()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (item.optLong("time") > readUpToMs) remaining.put(item)
        }
        if (remaining.length() == 0) {
            prefs.edit().remove(key).apply()
            return true
        }
        prefs.edit().putString(key, remaining.toString()).apply()
        return false
    }

    @Synchronized
    fun clearAfterReply(context: Context, conversationId: String, repliedMessageId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "conversation_$conversationId"
        val array = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())
        val messages = (0 until array.length()).mapNotNull { index -> array.optJSONObject(index) }
        val repliedIndex = messages.indexOfFirst { it.optString("id") == repliedMessageId }
        if (repliedIndex < 0) return false
        // If a newer message arrived while the reply was being sent, keep the
        // notification intact. Otherwise clear the entire conversation alert.
        if (repliedIndex < messages.lastIndex) return false
        prefs.edit().remove(key).apply()
        return true
    }
}

/**
 * Receives FCM token rotations and data-only chat messages.
 */
class TeddyFirebaseMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onNewToken(token: String) {
        FcmTokenManager.saveToken(applicationContext, token)
        Log.i(TAG, "FCM registration token refreshed")

        val session = SupabaseSessionManager.load(applicationContext)
        if (session != null) {
            FcmTokenRepository.registerToken(applicationContext, session, token) { success, message ->
                if (success) Log.i(TAG, "Refreshed FCM token registered with Supabase")
                else Log.w(TAG, "Refreshed FCM token registration skipped or failed: $message")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        // Incoming audio-call push is data-only and must match the signed-in account.
        if (message.data["type"] == "audio_call") {
            val session = SupabaseSessionManager.load(applicationContext)
            val recipientId = message.data["recipient_id"].orEmpty()
            val callId = message.data["call_id"].orEmpty()
            val conversationId = message.data["conversation_id"].orEmpty()
            val callerId = message.data["caller_id"].orEmpty()
            if (session?.userId.isNullOrBlank() || recipientId != session?.userId ||
                callId.isBlank() || conversationId.isBlank() || callerId.isBlank() || callerId == recipientId) {
                Log.w(TAG, "Dropping malformed or misaddressed audio-call push.")
                return
            }
            com.teddy.bpositive.messaging.notification.IncomingCallNotifier.show(
                context = this,
                callId = callId,
                conversationId = conversationId,
                callerName = message.data["caller_name"]?.takeIf { it.isNotBlank() } ?: "Incoming audio call",
                avatarUrl = message.data["caller_avatar_url"].orEmpty()
            )
            return
        }

        // The caller hung up or nobody answered: stop ringing and report a missed call.
        if (message.data["type"] == "audio_call_end") {
            val userId = SupabaseSessionManager.load(applicationContext)?.userId
            val callId = message.data["call_id"].orEmpty()
            if (userId.isNullOrBlank() || message.data["recipient_id"] != userId || callId.isBlank()) return
            com.teddy.bpositive.messaging.notification.IncomingCallNotifier.cancel(this, callId)
            com.teddy.bpositive.messaging.notification.IncomingCallNotifier.showMissed(
                this, callId, message.data["caller_name"].orEmpty().ifBlank { "Someone" }
            )
            return
        }

        // Optional push announcing a release; the manifest stays the source of truth.
        if (message.data["type"] == "app_update") {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                com.teddy.bpositive.app.updates.UpdateManager.backgroundCheck(applicationContext)
            }
            return
        }

        // Silent sync push: the same account read this conversation on another device.
        if (message.data["type"] == "chat_read") {
            handleChatRead(
                conversationId = message.data["conversation_id"].orEmpty(),
                recipientId = message.data["recipient_id"].orEmpty(),
                readUpToMs = message.data["read_up_to_ms"]?.toLongOrNull()
            )
            return
        }

        val isChatMessage = message.data["type"] == "chat_message"
        val messageId = message.data["message_id"].orEmpty()
        val conversationId = message.data["conversation_id"].orEmpty()
        if (isChatMessage && (messageId.isBlank() || conversationId.isBlank())) {
            Log.w(TAG, "Dropping malformed chat push: message or conversation ID is missing.")
            return
        }

        val session = if (isChatMessage) SupabaseSessionManager.load(applicationContext) else null
        if (isChatMessage) {
            // Recipient identity is mandatory. Never treat a missing recipient as a match.
            val recipientId = message.data["recipient_id"].orEmpty()
            val signedInUserId = session?.userId
            if (recipientId.isBlank() || signedInUserId.isNullOrBlank() ||
                recipientId != signedInUserId
            ) {
                Log.w(TAG, "Dropping chat push: recipient does not match the signed-in account.")
                return
            }
        }
        val cachedSenderName = if (isChatMessage && session?.userId != null) {
            MessagingHomeRepository.cachedConversations(applicationContext, session.userId)
                ?.firstOrNull { it.conversationId == conversationId }
                ?.displayName
        } else null
        val title = if (isChatMessage) {
            message.data["sender_name"]?.takeIf { it.isNotBlank() }
                ?: message.data["title"]?.takeIf { it.isNotBlank() && it != "New message" }
                ?: cachedSenderName?.takeIf { it.isNotBlank() }
                ?: "New message"
        } else {
            message.notification?.title ?: message.data["title"] ?: "Teddy-WebApp"
        }
        val body = if (isChatMessage) {
            message.data["message_body"]?.takeIf { it.isNotBlank() }
                ?: session?.let { loadMessagePreview(it, conversationId, messageId) }
                ?: "Open Teddy-WebApp to view this message."
        } else {
            message.notification?.body ?: message.data["body"] ?: return
        }

        val shouldDisplay = !isChatMessage ||
            MessagingNotificationState.shouldDisplayChatNotification(
                applicationContext, conversationId, messageId
            )
        if (shouldDisplay) {
            showNotification(
                title = title,
                body = body,
                conversationId = if (isChatMessage) conversationId else null,
                messageId = if (isChatMessage) messageId else null,
                expectedUserId = session?.userId,
                timestampMs = message.data["created_at_ms"]?.toLongOrNull()
                    ?: System.currentTimeMillis(),
                imageUrl = message.data["image_url"]?.takeIf { it.isNotBlank() }
                    ?: message.notification?.imageUrl?.toString()
            )
        }

        // Persist the acknowledgement before scheduling background work. The JobScheduler
        // service retries it after process death or network loss, under the same account.
        if (isChatMessage && session != null) {
            MessagingDeliveryAckQueue.enqueueAndProcess(
                applicationContext,
                session,
                conversationId,
                messageId
            )
        }
    }


    /** Download small public notification artwork with strict size and timeout limits. */
    private fun downloadNotificationImage(imageUrl: String): Bitmap? = runCatching {
        val uri = Uri.parse(imageUrl)
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) return@runCatching null
        val connection = java.net.URL(imageUrl).openConnection()
        connection.connectTimeout = 4_000
        connection.readTimeout = 4_000
        connection.getInputStream().use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > 1_048_576) return@runCatching null
                output.write(buffer, 0, read)
            }
            val bytes = output.toByteArray()
            if (bytes.isEmpty()) return@runCatching null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.onFailure { Log.w(TAG, "Could not load notification image.", it) }.getOrNull()

    private fun handleChatRead(conversationId: String, recipientId: String, readUpToMs: Long?) {
        if (conversationId.isBlank() || recipientId.isBlank()) return
        val signedInUserId = SupabaseSessionManager.load(applicationContext)?.userId
        if (signedInUserId.isNullOrBlank() || recipientId != signedInUserId) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (ChatNotificationStore.clearUpTo(applicationContext, conversationId, readUpToMs)) {
            manager.cancel(ChatNotificationStore.notificationId(conversationId))
        }
        updateChatGroupSummary(manager)
    }

    /** Keeps one summary notification while two or more conversations have unread alerts. */
    private fun updateChatGroupSummary(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val chats = manager.activeNotifications.count {
                it.notification.group == CHAT_GROUP_KEY &&
                    it.id != CHAT_SUMMARY_ID &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }
            if (chats < 2) {
                manager.cancel(CHAT_SUMMARY_ID)
                return@runCatching
            }
            val openApp = PendingIntent.getActivity(
                this,
                CHAT_SUMMARY_ID,
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val summary = NotificationCompat.Builder(this, CHAT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_teddy)
                .setContentTitle("New messages")
                .setContentText("$chats conversations")
                .setStyle(NotificationCompat.InboxStyle().setSummaryText("$chats conversations"))
                .setGroup(CHAT_GROUP_KEY)
                .setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(openApp)
                .build()
            manager.notify(CHAT_SUMMARY_ID, summary)
        }
    }

    /**
     * Older deployed Edge Functions do not yet include the message preview in FCM.
     * Fetch only the authorized message row (not its receipts) so the notification
     * can still show the actual text until the server payload is updated.
     */
    private fun loadMessagePreview(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageId: String
    ): String? = runCatching {
        MessagingSupabaseTransport.execute(
            MessagingSupabaseTransport.messageById(session, conversationId, messageId)
        ).use { response ->
            if (!response.isSuccessful) return@runCatching null
            val rows = JSONArray(response.body?.string().orEmpty())
            rows.optJSONObject(0)?.optString("body")
                ?.takeIf { it.isNotBlank() && it != "null" }
                ?.take(700)
        }
    }.onFailure {
        Log.w(TAG, "Could not load FCM message preview from Supabase.", it)
    }.getOrNull()

    private fun showNotification(
        title: String,
        body: String,
        conversationId: String?,
        messageId: String?,
        expectedUserId: String?,
        timestampMs: Long = System.currentTimeMillis(),
        imageUrl: String? = null
    ) {
        FcmTokenManager.createNotificationChannel(this)
        val isChatNotification = !conversationId.isNullOrBlank() && !messageId.isNullOrBlank()
        val notificationId = if (isChatNotification) {
            ChatNotificationStore.notificationId(conversationId!!)
        } else {
            messageId?.hashCode() ?: (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (isChatNotification) {
                action = ACTION_OPEN_CHAT_NOTIFICATION
                putExtra(MainActivity.EXTRA_NOTIFICATION_TYPE, "chat_message")
                putExtra(MainActivity.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(MainActivity.EXTRA_MESSAGE_ID, messageId)
                data = Uri.parse("teddy://chat/$conversationId/$messageId")
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(
            this,
            if (isChatNotification) CHAT_CHANNEL_ID else CHANNEL_ID
        )
            // Android requires a monochrome, transparent small icon. This vector
            // is the Epp droplet/flame brand mark, not the system chat glyph.
             .setSmallIcon(R.drawable.ic_stat_teddy)
            .setLargeIcon(loadAppIcon())
            .setBadgeIconType(NotificationCompat.BADGE_ICON_LARGE)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            // Chat: every new message must alert (sound/vibration), even though updates to the
            // same conversation reuse one notification ID. Other pushes alert once.
            .setOnlyAlertOnce(!isChatNotification)
            .setContentIntent(contentPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // Chat messages use the dedicated channel sound on Android 8.0+.
            // On older Android versions, attach the bundled sound directly and
            // retain vibration without also triggering the system default sound.
            .setDefaults(
                if (isChatNotification) NotificationCompat.DEFAULT_VIBRATE
                else NotificationCompat.DEFAULT_ALL
            )
            .setShowWhen(true)
            .setWhen(timestampMs)

        if (isChatNotification && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val chatSoundUri = Uri.parse(
                "android.resource://$packageName/${R.raw.water_drop}"
            )
            builder.setSound(chatSoundUri)
        }

        val imageBitmap = imageUrl?.let(::downloadNotificationImage)
        if (imageBitmap != null && !isChatNotification) {
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(imageBitmap)
                    .bigLargeIcon(null as Bitmap?)
            )
        }

        if (isChatNotification) {
            val history = ChatNotificationStore.append(
                this, conversationId!!, title, body, messageId!!, timestampMs
            )
            builder.setNumber(history.size)
                .setGroup(CHAT_GROUP_KEY)

            // Use Android's dedicated messaging template instead of generic
            // BigText/Inbox layouts. SystemUI uses this metadata to render the
            // inline RemoteInput composer consistently with messaging apps.
            val self = Person.Builder().setName("You").build()
            val messagingStyle = NotificationCompat.MessagingStyle(self)
                .setConversationTitle(title)
                .setGroupConversation(false)
            history.forEach { item ->
                val preview = item.body.replace('\n', ' ').trim()
                val bounded = if (preview.length > 220) preview.take(219) + "…" else preview
                val sender = Person.Builder().setName(item.senderName).build()
                messagingStyle.addMessage(bounded, item.timestamp, sender)
            }
            builder.setStyle(messagingStyle)
                .setContentTitle(title)
                .setContentText(body)

            // Android 11+ recognizes a true conversation notification when it
            // is linked to a published long-lived sharing shortcut.
            runCatching {
                val shortcut = ShortcutInfoCompat.Builder(this, "chat_$conversationId")
                    .setShortLabel(title.take(25))
                    .setLongLabel(title)
                    .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                    .setIntent(openAppIntent)
                    .setLongLived(true)
                    .setPerson(Person.Builder().setName(title).build())
                    .build()
                ShortcutManagerCompat.pushDynamicShortcut(this, shortcut)
                builder.setShortcutInfo(shortcut)
            }.onFailure {
                Log.w(TAG, "Could not publish conversation shortcut; using MessagingStyle fallback.", it)
            }

            if (!expectedUserId.isNullOrBlank()) {
                val replyIntent = Intent(this, MessagingNotificationReplyReceiver::class.java).apply {
                    action = MessagingNotificationReplyReceiver.ACTION_REPLY
                    putExtra(MessagingNotificationReplyReceiver.EXTRA_CONVERSATION_ID, conversationId)
                    putExtra(MessagingNotificationReplyReceiver.EXTRA_MESSAGE_ID, messageId)
                    putExtra(MessagingNotificationReplyReceiver.EXTRA_EXPECTED_USER_ID, expectedUserId)
                    putExtra(MessagingNotificationReplyReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                    data = Uri.parse("teddy://notification-reply/$conversationId/$messageId")
                }
                val replyPendingIntent = PendingIntent.getBroadcast(
                    this,
                    notificationId xor 0x5250,
                    replyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                val remoteInput = RemoteInput.Builder(
                    MessagingNotificationReplyReceiver.KEY_TEXT_REPLY
                ).setLabel("Message…").build()
                val replyAction = NotificationCompat.Action.Builder(
                    0,
                    "Reply",
                    replyPendingIntent
                )
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(false)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setAuthenticationRequired(true)
                    .build()
                builder.addAction(replyAction)
            }
        } else if (imageBitmap == null) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, builder.build())
        if (isChatNotification) updateChatGroupSummary(manager)
    }

    private fun loadAppIcon(): Bitmap? = runCatching {
        val drawable = packageManager.getApplicationIcon(packageName)
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 96
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 96
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bitmap
    }.getOrNull()

    companion object {
        const val CHANNEL_ID = "teddy_webapp_general"
        const val CHAT_CHANNEL_ID = "teddy_chat_messages_v3"
        private const val TAG = "TeddyFCM"
        private const val CHAT_GROUP_KEY = "com.teddy.bpositive.CHAT_MESSAGES"
        private const val CHAT_SUMMARY_ID = 0x7e00
        private const val ACTION_OPEN_CHAT_NOTIFICATION = "com.teddy.bpositive.OPEN_CHAT_NOTIFICATION"
    }
}
