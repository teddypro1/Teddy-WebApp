package com.teddy.bpositive.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import com.teddy.bpositive.messaging.domain.MessageDeliveryEvent
import com.teddy.bpositive.messaging.domain.MessageDeliverySnapshot
import com.teddy.bpositive.messaging.domain.MessageDeliveryStateMachine
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Account-scoped encrypted cache and durable message outbox.
 *
 * Message bodies and profile/preview fields are encrypted with an Android Keystore
 * AES-GCM key. Only routing identifiers, timestamps and queue state remain queryable
 * in SQLite. The database lives in noBackupFilesDir because its Keystore key is
 * installation-local and must never be restored onto another device.
 */
object MessagingLocalStore {
    private const val TAG = "TeddyMessagingCache"
    private const val DATABASE_NAME = "teddy_messaging_cache.db"
    private const val DATABASE_VERSION = 1
    private const val KEY_ALIAS = "teddy_messaging_cache_aes_gcm_v1"

    @Volatile
    private var databaseHelper: CacheDatabase? = null

    private fun database(context: Context): SQLiteDatabase =
        helper(context).writableDatabase

    @Synchronized
    private fun helper(context: Context): CacheDatabase {
        return databaseHelper ?: CacheDatabase(
            context.applicationContext,
            File(context.applicationContext.noBackupFilesDir, DATABASE_NAME).absolutePath
        ).also { databaseHelper = it }
    }

    private class CacheDatabase(context: Context, path: String) :
        SQLiteOpenHelper(context, path, null, DATABASE_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE messaging_conversations (
                    user_id TEXT NOT NULL,
                    conversation_id TEXT NOT NULL,
                    encrypted_payload TEXT NOT NULL,
                    updated_at INTEGER NOT NULL,
                    PRIMARY KEY (user_id, conversation_id)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE messaging_messages (
                    user_id TEXT NOT NULL,
                    conversation_id TEXT NOT NULL,
                    client_message_id TEXT NOT NULL,
                    server_message_id TEXT,
                    created_at TEXT NOT NULL,
                    sync_state TEXT NOT NULL,
                    encrypted_payload TEXT NOT NULL,
                    updated_at INTEGER NOT NULL,
                    PRIMARY KEY (user_id, client_message_id)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX messaging_messages_conversation_order " +
                    "ON messaging_messages(user_id, conversation_id, created_at)"
            )
            db.execSQL(
                "CREATE INDEX messaging_messages_outbox " +
                    "ON messaging_messages(user_id, sync_state, created_at)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Future upgrades must preserve the durable outbox and encrypted cache.
        }
    }

    @Synchronized
    fun saveConversations(
        context: Context,
        userId: String,
        conversations: List<MessagingHomeRepository.ConversationSummary>
    ) {
        if (userId.isBlank()) return
        val db = database(context)
        db.beginTransaction()
        try {
            db.delete("messaging_conversations", "user_id = ?", arrayOf(userId))
            conversations.forEach { saveConversationRow(db, userId, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun loadConversations(
        context: Context,
        userId: String
    ): List<MessagingHomeRepository.ConversationSummary>? {
        if (userId.isBlank()) return null
        val db = database(context)
        val rows = mutableListOf<MessagingHomeRepository.ConversationSummary>()
        db.rawQuery(
            "SELECT conversation_id, encrypted_payload FROM messaging_conversations WHERE user_id = ?",
            arrayOf(userId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val conversationId = cursor.getString(0)
                val encrypted = cursor.getString(1)
                runCatching {
                    decodeConversation(
                        userId,
                        conversationId,
                        decrypt(userId, "conversation", conversationId, encrypted)
                    )
                }.onSuccess { rows.add(it) }.onFailure {
                    Log.w(TAG, "Could not decrypt one cached conversation; leaving its row untouched.", it)
                }
            }
        }
        return rows.sortedByDescending { it.lastMessageAt.orEmpty() }
            .takeIf { rows.isNotEmpty() }
    }

    @Synchronized
    fun saveMessages(
        context: Context,
        userId: String,
        conversationId: String,
        messages: List<MessagingRepository.Message>
    ) {
        if (userId.isBlank() || conversationId.isBlank() || messages.isEmpty()) return
        val db = database(context)
        db.beginTransaction()
        try {
            messages.forEach { saveMessageRow(db, userId, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadMessages(
        context: Context,
        userId: String,
        conversationId: String
    ): List<MessagingRepository.Message>? {
        if (userId.isBlank() || conversationId.isBlank()) return null
        val db = database(context)
        val rows = mutableListOf<MessagingRepository.Message>()
        db.rawQuery(
            """
            SELECT client_message_id, encrypted_payload
            FROM messaging_messages
            WHERE user_id = ? AND conversation_id = ?
              AND (
                client_message_id IN (
                    SELECT client_message_id
                    FROM messaging_messages
                    WHERE user_id = ? AND conversation_id = ?
                    ORDER BY created_at DESC, client_message_id DESC
                    LIMIT 30
                )
                OR sync_state = 'PENDING'
              )
            ORDER BY created_at ASC, client_message_id ASC
            """.trimIndent(),
            arrayOf(userId, conversationId, userId, conversationId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val clientMessageId = cursor.getString(0)
                val encrypted = cursor.getString(1)
                runCatching {
                    decodeMessage(
                        decrypt(userId, conversationId, clientMessageId, encrypted)
                    )
                }.onSuccess { rows.add(it) }.onFailure {
                    Log.w(TAG, "Could not decrypt one cached message; leaving its row untouched.", it)
                }
            }
        }
        return rows.takeIf { it.isNotEmpty() }
    }

    @Synchronized
    fun enqueueMessage(
        context: Context,
        userId: String,
        message: MessagingRepository.Message
    ) {
        require(message.deliveryStatus == MessageDeliveryStatus.PENDING)
        // The durable message row is the only local-storage dependency of the fast send path.
        saveMessageRow(database(context), userId, message)
    }

    @Synchronized
    fun updatePendingConversationPreview(
        context: Context,
        userId: String,
        message: MessagingRepository.Message,
        conversationSeed: MessagingHomeRepository.ConversationSummary?
    ) {
        if (userId.isBlank() || message.conversationId.isBlank()) return
        updateConversationPreview(
            context = context,
            userId = userId,
            conversationId = message.conversationId,
            clientMessageId = message.clientMessageId ?: message.id.removePrefix("local:"),
            body = message.body,
            senderId = message.senderId,
            createdAt = message.createdAt,
            status = message.deliveryStatus,
            serverMessageId = null,
            seed = conversationSeed
        )
    }

    @Synchronized
    fun pendingMessages(
        context: Context,
        userId: String,
        conversationId: String? = null
    ): List<MessagingRepository.Message> {
        if (userId.isBlank()) return emptyList()
        val db = database(context)
        val sql = if (conversationId.isNullOrBlank()) {
            """
            SELECT conversation_id, client_message_id, encrypted_payload
            FROM messaging_messages
            WHERE user_id = ? AND sync_state = 'PENDING'
            ORDER BY created_at ASC
            """.trimIndent()
        } else {
            """
            SELECT conversation_id, client_message_id, encrypted_payload
            FROM messaging_messages
            WHERE user_id = ? AND conversation_id = ? AND sync_state = 'PENDING'
            ORDER BY created_at ASC
            """.trimIndent()
        }
        val args = if (conversationId.isNullOrBlank()) arrayOf(userId)
            else arrayOf(userId, conversationId)
        val rows = mutableListOf<MessagingRepository.Message>()
        db.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                val conversation = cursor.getString(0)
                val clientId = cursor.getString(1)
                val encrypted = cursor.getString(2)
                runCatching {
                    decodeMessage(decrypt(userId, conversation, clientId, encrypted))
                }.onSuccess { rows.add(it) }.onFailure {
                    Log.w(TAG, "Could not decrypt one queued message; leaving it queued.", it)
                }
            }
        }
        return rows
    }

    @Synchronized
    fun markMessageSent(
        context: Context,
        userId: String,
        clientMessageId: String,
        serverMessageId: String
    ) {
        if (userId.isBlank() || clientMessageId.isBlank() || serverMessageId.isBlank()) return
        val db = database(context)
        var updated: MessagingRepository.Message? = null
        db.rawQuery(
            """
            SELECT conversation_id, encrypted_payload
            FROM messaging_messages
            WHERE user_id = ? AND client_message_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(userId, clientMessageId)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val conversationId = cursor.getString(0)
                val encrypted = cursor.getString(1)
                runCatching {
                    decodeMessage(decrypt(userId, conversationId, clientMessageId, encrypted))
                }.onSuccess { message ->
                    val acceptedState = MessageDeliveryStateMachine.transition(
                        MessageDeliverySnapshot(status = message.deliveryStatus),
                        MessageDeliveryEvent.ServerAccepted
                    )
                    updated = message.copy(
                        id = serverMessageId,
                        deliveryStatus = acceptedState.status
                    )
                }.onFailure {
                    Log.w(TAG, "Could not decrypt queued message after server acknowledgement.", it)
                }
            }
        }
        updated?.let { message ->
            saveMessageRow(db, userId, message)
            runCatching {
                updateConversationStatus(
                    context,
                    userId,
                    message.conversationId,
                    clientMessageId,
                    message.deliveryStatus,
                    serverMessageId
                )
            }.onFailure {
                Log.w(TAG, "Message was acknowledged, but the local conversation preview could not be updated.", it)
            }
        }
    }

    private fun updateConversationPreview(
        context: Context,
        userId: String,
        conversationId: String,
        clientMessageId: String,
        body: String,
        senderId: String,
        createdAt: String,
        status: MessageDeliveryStatus,
        serverMessageId: String?,
        seed: MessagingHomeRepository.ConversationSummary?
    ) {
        val cached = loadConversations(context, userId).orEmpty()
        val existing = cached.firstOrNull { it.conversationId == conversationId } ?: seed
        if (existing == null) return
        val sameMessage = existing.lastMessageClientMessageId == clientMessageId
        val existingTimestampIsNewer = !sameMessage && existing.lastMessageAt?.let { lastAt ->
            runCatching {
                java.time.Instant.parse(lastAt).isAfter(java.time.Instant.parse(createdAt))
            }.getOrDefault(false)
        } == true
        if (existingTimestampIsNewer) return
        // A fast server ACK may beat this deferred task. Never let preview bookkeeping
        // regress the already accepted/delivered/read state or replace a newer preview.
        val effectiveStatus = existing.lastMessageStatus
            ?.takeIf { sameMessage && it != MessageDeliveryStatus.PENDING } ?: status
        val updated = existing.copy(
            lastMessageBody = body,
            lastMessageSenderId = senderId,
            lastMessageAt = createdAt,
            lastMessageId = serverMessageId ?: if (sameMessage) existing.lastMessageId else null,
            lastMessageClientMessageId = clientMessageId,
            lastMessageStatus = effectiveStatus,
            lastMessageRecipientCount = if (sameMessage) maxOf(1, existing.lastMessageRecipientCount) else 1,
            lastMessageDeliveredCount = if (sameMessage) existing.lastMessageDeliveredCount else 0,
            lastMessageReadCount = if (sameMessage) existing.lastMessageReadCount else 0
        )
        saveConversationRow(database(context), userId, updated)
    }

    private fun updateConversationStatus(
        context: Context,
        userId: String,
        conversationId: String,
        clientMessageId: String,
        status: MessageDeliveryStatus,
        serverMessageId: String
    ) {
        val existing = loadConversations(context, userId)
            ?.firstOrNull { it.conversationId == conversationId } ?: return
        if (existing.lastMessageClientMessageId != clientMessageId) return
        saveConversationRow(
            database(context),
            userId,
            existing.copy(
                lastMessageId = serverMessageId,
                lastMessageStatus = status
            )
        )
    }

    private fun saveConversationRow(
        db: SQLiteDatabase,
        userId: String,
        conversation: MessagingHomeRepository.ConversationSummary
    ) {
        val payload = encodeConversation(conversation)
        val values = ContentValues().apply {
            put("user_id", userId)
            put("conversation_id", conversation.conversationId)
            put("encrypted_payload", encrypt(userId, "conversation", conversation.conversationId, payload))
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            "messaging_conversations",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun saveMessageRow(
        db: SQLiteDatabase,
        userId: String,
        message: MessagingRepository.Message
    ) {
        val clientId = message.clientMessageId?.takeIf { it.isNotBlank() }
            ?: message.id.removePrefix("local:")
        val payload = encodeMessage(message.copy(clientMessageId = clientId))
        val values = ContentValues().apply {
            put("user_id", userId)
            put("conversation_id", message.conversationId)
            put("client_message_id", clientId)
            put("server_message_id", message.id.takeUnless { it.startsWith("local:") })
            put("created_at", message.createdAt)
            put("sync_state", message.deliveryStatus.name)
            put("encrypted_payload", encrypt(userId, message.conversationId, clientId, payload))
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            "messaging_messages",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun encodeConversation(value: MessagingHomeRepository.ConversationSummary): String =
        JSONObject()
            .put("conversation_id", value.conversationId)
            .put("other_user_id", value.otherUserId)
            .put("display_name", value.displayName)
            .put("username", value.username ?: JSONObject.NULL)
            .put("avatar_url", value.avatarUrl ?: JSONObject.NULL)
            .put("last_message_body", value.lastMessageBody ?: JSONObject.NULL)
            .put("last_message_sender_id", value.lastMessageSenderId ?: JSONObject.NULL)
            .put("last_message_at", value.lastMessageAt ?: JSONObject.NULL)
            .put("unread_count", value.unreadCount)
            .put("is_online", value.isOnline)
            .put("last_seen_at", value.lastSeenAt ?: JSONObject.NULL)
            .put("last_message_id", value.lastMessageId ?: JSONObject.NULL)
            .put("last_message_client_message_id", value.lastMessageClientMessageId ?: JSONObject.NULL)
            .put("last_message_recipient_count", value.lastMessageRecipientCount)
            .put("last_message_delivered_count", value.lastMessageDeliveredCount)
            .put("last_message_read_count", value.lastMessageReadCount)
            .put("last_message_status", value.lastMessageStatus?.name ?: JSONObject.NULL)
            .toString()

    private fun decodeConversation(
        userId: String,
        conversationId: String,
        payload: String
    ): MessagingHomeRepository.ConversationSummary {
        val item = JSONObject(payload)
        return MessagingHomeRepository.ConversationSummary(
            conversationId = item.getString("conversation_id"),
            otherUserId = item.getString("other_user_id"),
            displayName = item.optString("display_name").ifBlank { "Teddy user" },
            username = item.nullableString("username"),
            avatarUrl = item.nullableString("avatar_url"),
            lastMessageBody = item.nullableString("last_message_body"),
            lastMessageSenderId = item.nullableString("last_message_sender_id"),
            lastMessageAt = item.nullableString("last_message_at"),
            unreadCount = item.optInt("unread_count", 0),
            isOnline = item.optBoolean("is_online", false),
            lastSeenAt = item.nullableString("last_seen_at"),
            lastMessageId = item.nullableString("last_message_id"),
            lastMessageClientMessageId = item.nullableString("last_message_client_message_id"),
            lastMessageRecipientCount = item.optInt("last_message_recipient_count", 0),
            lastMessageDeliveredCount = item.optInt("last_message_delivered_count", 0),
            lastMessageReadCount = item.optInt("last_message_read_count", 0),
            lastMessageStatus = item.nullableString("last_message_status")
                ?.let { runCatching { MessageDeliveryStatus.valueOf(it) }.getOrNull() }
        )
    }

    private fun encodeMessage(value: MessagingRepository.Message): String =
        JSONObject()
            .put("id", value.id)
            .put("conversation_id", value.conversationId)
            .put("sender_id", value.senderId)
            .put("body", value.body)
            .put("created_at", value.createdAt)
            .put("recipient_count", value.recipientCount)
            .put("delivered_count", value.deliveredCount)
            .put("read_count", value.readCount)
            .put("client_message_id", value.clientMessageId ?: JSONObject.NULL)
            .put("delivery_status", value.deliveryStatus.name)
            .toString()

    private fun decodeMessage(payload: String): MessagingRepository.Message {
        val item = JSONObject(payload)
        return MessagingRepository.Message(
            id = item.getString("id"),
            conversationId = item.getString("conversation_id"),
            senderId = item.getString("sender_id"),
            body = item.getString("body"),
            createdAt = item.getString("created_at"),
            recipientCount = item.optInt("recipient_count", 0),
            deliveredCount = item.optInt("delivered_count", 0),
            readCount = item.optInt("read_count", 0),
            clientMessageId = item.nullableString("client_message_id"),
            deliveryStatus = runCatching {
                MessageDeliveryStatus.valueOf(item.getString("delivery_status"))
            }.getOrDefault(MessageDeliveryStatus.SENT)
        )
    }

    private fun JSONObject.nullableString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    /**
     * Keystore encryption is slow, and every save rewrites the whole list. Remember the
     * ciphertext of unchanged records so a send or tick update only encrypts what changed;
     * otherwise a new message waits behind dozens of re-encryptions.
     */
    private val cipherCache = object : LinkedHashMap<String, Pair<String, String>>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, String>>?): Boolean =
            size > 1_000
    }

    @Synchronized
    private fun encrypt(
        userId: String,
        scope: String,
        recordId: String,
        plaintext: String
    ): String {
        val cacheKey = "$userId|$scope|$recordId"
        cipherCache[cacheKey]?.let { (cachedPlain, cachedEncrypted) ->
            if (cachedPlain == plaintext) return cachedEncrypted
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD("$userId|$scope|$recordId".toByteArray(StandardCharsets.UTF_8))
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val iv = cipher.iv
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
            .also { cipherCache[cacheKey] = plaintext to it }
    }

    @Synchronized
    private fun decrypt(
        userId: String,
        scope: String,
        recordId: String,
        encoded: String
    ): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.isNotEmpty()) { "Encrypted cache payload is empty." }
        val ivLength = combined[0].toInt() and 0xFF
        require(ivLength in 12..16 && combined.size > 1 + ivLength) {
            "Encrypted cache payload has an invalid nonce."
        }
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        cipher.updateAAD("$userId|$scope|$recordId".toByteArray(StandardCharsets.UTF_8))
        return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            .also { cipherCache["$userId|$scope|$recordId"] = it to encoded }
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
