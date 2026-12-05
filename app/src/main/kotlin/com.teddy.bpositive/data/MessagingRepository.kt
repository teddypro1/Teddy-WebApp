package com.teddy.bpositive.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import com.teddy.bpositive.messaging.domain.MessageDeliveryEvent
import com.teddy.bpositive.messaging.domain.MessageDeliverySnapshot
import com.teddy.bpositive.messaging.domain.MessageDeliveryStateMachine
import com.teddy.bpositive.messaging.domain.MessageSyncAction
import com.teddy.bpositive.messaging.domain.MessageSyncCoordinator

/** Authenticated message history, durable local outbox and receipt updates. */
object MessagingRepository {
    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    // Keep SQLite and Keystore work off the Compose/UI thread; serialize writes.
    private val messagePersistenceExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessageCache").apply { isDaemon = true }
    }
    // Keep durable send/queue work independent from bulk history-cache writes.
    private val messageOutboxExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessageOutbox").apply { isDaemon = true }
    }

    data class Message(
        val id: String,
        val conversationId: String,
        val senderId: String,
        val body: String,
        val createdAt: String,
        val recipientCount: Int = 0,
        val deliveredCount: Int = 0,
        val readCount: Int = 0,
        val clientMessageId: String? = null,
        val deliveryStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT
    )

    data class Result(
        val success: Boolean,
        val messages: List<Message> = emptyList(),
        val message: String,
        val messageId: String? = null,
        val pending: Boolean = false,
        val affectedRows: Int = 0,
        val retryable: Boolean = false,
        val receiptSnapshots: Map<String, MessageDeliverySnapshot> = emptyMap()
    )

    private val messageCache = mutableMapOf<String, List<Message>>()
    private val messageListeners = mutableMapOf<String, MutableSet<(List<Message>) -> Unit>>()

    @Synchronized
    fun inMemoryCachedMessages(userId: String?, conversationId: String): List<Message>? {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return null
        return messageCache["$userId|$conversationId"]
    }

    @Synchronized
    fun observeMessages(
        userId: String?,
        conversationId: String,
        listener: (List<Message>) -> Unit
    ): () -> Unit {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return {}
        val cacheKey = "$userId|$conversationId"
        messageListeners.getOrPut(cacheKey) { linkedSetOf() }.add(listener)
        messageCache[cacheKey]?.let { cached -> mainHandler.post { listener(cached) } }
        return {
            synchronized(this) {
                messageListeners[cacheKey]?.let { listeners ->
                    listeners.remove(listener)
                    if (listeners.isEmpty()) messageListeners.remove(cacheKey)
                }
            }
        }
    }

    private fun mergeMessages(messages: List<Message>): List<Message> {
        val merged = linkedMapOf<String, Message>()
        messages.forEach { message ->
            val key = message.clientMessageId?.takeIf { it.isNotBlank() } ?: message.id
            merged[key] = message
        }
        return merged.values.sortedWith(compareBy<Message> { it.createdAt }.thenBy { it.id })
    }

    @Synchronized
    fun cachedMessages(
        context: Context,
        userId: String?,
        conversationId: String
    ): List<Message>? {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return null
        val cacheKey = "$userId|$conversationId"
        messageCache[cacheKey]?.let { return it }
        val stored = runCatching {
            MessagingLocalStore.loadMessages(context, userId, conversationId)
        }.getOrNull()
        if (stored != null) messageCache[cacheKey] = stored
        return stored
    }

    fun loadCachedMessagesAsync(
        context: Context,
        userId: String?,
        conversationId: String,
        onResult: (List<Message>?) -> Unit
    ) {
        if (userId.isNullOrBlank() || conversationId.isBlank()) {
            mainHandler.post { onResult(null) }
            return
        }
        messagePersistenceExecutor.execute {
            val cached = cachedMessages(context.applicationContext, userId, conversationId)
            mainHandler.post { onResult(cached) }
        }
    }

    @Synchronized
    fun cacheMessages(
        context: Context,
        userId: String?,
        conversationId: String,
        messages: List<Message>
    ) {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return
        val ordered = messages.distinctBy { it.clientMessageId ?: it.id }
            .sortedWith(compareBy<Message> { it.createdAt }.thenBy { it.id })
        val cacheKey = "$userId|$conversationId"
        if (messageCache[cacheKey] == ordered) return
        messageCache[cacheKey] = ordered
        val observers = messageListeners[cacheKey]?.toList().orEmpty()
        messagePersistenceExecutor.execute {
            runCatching {
                MessagingLocalStore.saveMessages(context.applicationContext, userId, conversationId, ordered)
            }.onFailure {
                android.util.Log.w("TeddyMessagingCache", "Could not persist message history; keeping the in-memory copy.", it)
            }
        }
        if (observers.isNotEmpty()) {
            mainHandler.post { observers.forEach { observer -> runCatching { observer(ordered) } } }
        }
    }

    fun loadMessages(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        onResult: (Result) -> Unit
    ) {
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            val memoryCached = inMemoryCachedMessages(session.userId, conversationId)
            if (memoryCached != null) {
                onResult(Result(true, memoryCached, ""))
            } else {
                messagePersistenceExecutor.execute {
                    val cached = cachedMessages(context.applicationContext, session.userId, conversationId)
                    mainHandler.post {
                        onResult(
                            Result(
                                success = true,
                                messages = cached.orEmpty(),
                                message = if (cached == null) "Offline. No saved messages are available on this device." else ""
                            )
                        )
                    }
                }
            }
            return
        }
        requestWithRefresh(session, false, { result ->
            if (result.success) {
                messagePersistenceExecutor.execute {
                    val cached = session.userId?.let { userId ->
                        runCatching {
                            MessagingLocalStore.loadMessages(context.applicationContext, userId, conversationId)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                    val pending = session.userId?.let { userId ->
                        runCatching {
                            MessagingLocalStore.pendingMessages(context.applicationContext, userId, conversationId)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                    val merged = mergeMessages(cached + result.messages + pending)
                    mainHandler.post {
                        cacheMessages(context, session.userId, conversationId, merged)
                        onResult(result.copy(messages = merged))
                    }
                }
            } else {
                val memoryCached = inMemoryCachedMessages(session.userId, conversationId)
                if (memoryCached != null) {
                    onResult(Result(true, memoryCached, ""))
                } else {
                    messagePersistenceExecutor.execute {
                        val cached = cachedMessages(context.applicationContext, session.userId, conversationId)
                        mainHandler.post {
                            if (cached != null) onResult(Result(true, cached, ""))
                            else onResult(result)
                        }
                    }
                }
            }
        }) { active ->
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            // Fetch the newest page first, then restore chronological display order locally.
            val messagesUrl =
                "${SupabaseConfig.BASE_URL}/rest/v1/messages?select=id,conversation_id,sender_id,client_message_id,body,created_at" +
                    "&conversation_id=eq.$encodedId&deleted_at=is.null&order=created_at.desc,id.desc&limit=100"
            val messagesRequest = Request.Builder().url(messagesUrl)
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .get().build()
            client.newCall(messagesRequest).execute().use { messageResponse ->
                val messageBody = messageResponse.body?.string().orEmpty()
                if (!messageResponse.isSuccessful) {
                    val detail = try { JSONObject(messageBody).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank {
                        "Could not load messages. HTTP ${messageResponse.code}"
                    })
                } else {
                    try {
                        val messageArray = JSONArray(messageBody)
                        if (messageArray.length() == 0) {
                            Result(true, emptyList(), "No messages yet. Send the first message.")
                        } else {
                            val messageIds = (0 until messageArray.length()).map { index ->
                                messageArray.getJSONObject(index).optString("id")
                            }.filter { it.isNotBlank() }.distinct()
                            val encodedMessageIds = URLEncoder.encode("(${messageIds.joinToString(",")})", "UTF-8")
                            val receiptsUrl =
                                "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=message_id,user_id,delivered_at,read_at" +
                                    "&conversation_id=eq.$encodedId&message_id=in.$encodedMessageIds"
                            val receiptsRequest = Request.Builder().url(receiptsUrl)
                                .addHeader("apikey", SupabaseConfig.API_KEY)
                                .addHeader("Authorization", "Bearer ${active.accessToken}")
                                .addHeader("Accept", "application/json")
                                .get().build()
                            client.newCall(receiptsRequest).execute().use { receiptResponse ->
                                val receiptBody = receiptResponse.body?.string().orEmpty()
                                if (!receiptResponse.isSuccessful) {
                                    val detail = try { JSONObject(receiptBody).optString("message") } catch (_: Exception) { "" }
                                    Result(false, message = detail.ifBlank {
                                        "Could not load message delivery status. HTTP ${receiptResponse.code}"
                                    })
                                } else {
                                    val receiptArray = JSONArray(receiptBody)
                                    val receiptsByMessage = mutableMapOf<String, MutableList<JSONObject>>()
                                    for (index in 0 until receiptArray.length()) {
                                        val receipt = receiptArray.getJSONObject(index)
                                        val messageId = receipt.optString("message_id")
                                        if (messageId.isNotBlank()) {
                                            receiptsByMessage.getOrPut(messageId) { mutableListOf() }.add(receipt)
                                        }
                                    }

                                    val rows = (0 until messageArray.length()).map { index ->
                                        val item = messageArray.getJSONObject(index)
                                        val messageId = item.getString("id")
                                        val receipts = receiptsByMessage[messageId].orEmpty()
                                        val recipientCount = receipts.size
                                        val deliveredCount = receipts.count { it.hasReceiptTimestamp("delivered_at") }
                                        val readCount = receipts.count { it.hasReceiptTimestamp("read_at") }
                                        Message(
                                            id = messageId,
                                            conversationId = item.getString("conversation_id"),
                                            senderId = item.getString("sender_id"),
                                            body = item.optString("body"),
                                            createdAt = item.optString("created_at"),
                                            recipientCount = recipientCount,
                                            deliveredCount = deliveredCount,
                                            readCount = readCount,
                                            clientMessageId = item.optString("client_message_id")
                                                .takeIf { it.isNotBlank() && it != "null" },
                                            deliveryStatus = deliveryStatus(
                                                recipientCount,
                                                deliveredCount,
                                                readCount
                                            )
                                        )
                                    }.filter { it.body.isNotBlank() }
                                        .sortedWith(compareBy<Message> { it.createdAt }.thenBy { it.id })
                                    Result(
                                        true,
                                        rows,
                                        if (rows.isEmpty()) "No messages yet. Send the first message." else ""
                                    )
                                }
                            }
                        }
                    } catch (error: Exception) {
                        Result(false, message = "Could not parse message history: ${error.message ?: "Unknown error"}")
                    }
                }
            }
        }
    }

    fun loadMessageById(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageId: String,
        onResult: (Result) -> Unit
    ) {
        if (messageId.isBlank()) {
            onResult(Result(false, message = "Notification message ID is missing."))
            return
        }
        requestWithRefresh(session, false, { result ->
            if (result.success) {
                messagePersistenceExecutor.execute {
                    val cached = inMemoryCachedMessages(session.userId, conversationId)
                        ?: runCatching {
                            session.userId?.let { MessagingLocalStore.loadMessages(context.applicationContext, it, conversationId) }
                        }.getOrNull().orEmpty()
                    val merged = mergeMessages(cached + result.messages)
                    mainHandler.post {
                        cacheMessages(context, session.userId, conversationId, merged)
                        onResult(result)
                    }
                }
            } else {
                onResult(result)
            }
        }) { active ->
            val conv = URLEncoder.encode(conversationId, "UTF-8")
            val id = URLEncoder.encode(messageId, "UTF-8")
            val url =
                "${SupabaseConfig.BASE_URL}/rest/v1/messages?select=id,conversation_id,sender_id,client_message_id,body,created_at" +
                    "&id=eq.$id&conversation_id=eq.$conv&deleted_at=is.null&limit=1"
            val request = Request.Builder().url(url)
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Result(false, message = "Could not open the notification message. HTTP ${response.code}")
                } else {
                    val rows = JSONArray(body)
                    if (rows.length() == 0) {
                        Result(false, message = "The notification message is no longer available.")
                    } else {
                        val item = rows.getJSONObject(0)
                        val receiptUrl =
                            "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=user_id,delivered_at,read_at" +
                                "&conversation_id=eq.$conv&message_id=eq.$id"
                        val receiptRequest = Request.Builder().url(receiptUrl)
                            .addHeader("apikey", SupabaseConfig.API_KEY)
                            .addHeader("Authorization", "Bearer ${active.accessToken}")
                            .addHeader("Accept", "application/json")
                            .get().build()
                        client.newCall(receiptRequest).execute().use { receiptResponse ->
                            if (!receiptResponse.isSuccessful) {
                                Result(false, message = "Could not load the notification message receipt.")
                            } else {
                                val receiptRows = JSONArray(receiptResponse.body?.string().orEmpty())
                                val delivered = (0 until receiptRows.length()).count {
                                    receiptRows.getJSONObject(it).hasReceiptTimestamp("delivered_at")
                                }
                                val read = (0 until receiptRows.length()).count {
                                    receiptRows.getJSONObject(it).hasReceiptTimestamp("read_at")
                                }
                                val message = Message(
                                    id = item.getString("id"),
                                    conversationId = item.getString("conversation_id"),
                                    senderId = item.getString("sender_id"),
                                    body = item.optString("body"),
                                    createdAt = item.optString("created_at"),
                                    recipientCount = receiptRows.length(),
                                    deliveredCount = delivered,
                                    readCount = read,
                                    clientMessageId = item.optString("client_message_id")
                                        .takeIf { it.isNotBlank() && it != "null" },
                                    deliveryStatus = deliveryStatus(receiptRows.length(), delivered, read)
                                )
                                Result(true, listOf(message), "Opened notification message.")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun deliveryStatus(
        recipientCount: Int,
        deliveredCount: Int,
        readCount: Int
    ): MessageDeliveryStatus = MessageDeliveryStateMachine.fromServerReceipts(
        recipientCount = recipientCount,
        deliveredCount = deliveredCount,
        readCount = readCount
    ).status

    private fun JSONObject.hasReceiptTimestamp(key: String): Boolean =
        !isNull(key) && optString(key).isNotBlank() && optString(key) != "null"

    /**
     * Saves the outgoing message locally before attempting the network request.
     * The same client_message_id is retained for every retry, matching the server's
     * idempotency constraint and preventing duplicate message rows.
     */
    fun sendMessage(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        body: String,
        conversationSeed: MessagingHomeRepository.ConversationSummary?,
        onOptimistic: (Message) -> Unit = {},
        onResult: (Result) -> Unit
    ) {
        val cleanBody = body.trim()
        if (cleanBody.isBlank() || cleanBody.length > 10000) {
            onResult(Result(false, message = "Message must contain 1–10,000 characters."))
            return
        }
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(Result(false, message = "Sign in before sending a message."))
            return
        }

        val clientMessageId = UUID.randomUUID().toString()
        val enqueueStartedAt = android.os.SystemClock.elapsedRealtime()
        val localMessage = Message(
            id = "local:$clientMessageId",
            conversationId = conversationId,
            senderId = userId,
            body = cleanBody,
            createdAt = Instant.now().toString(),
            recipientCount = 1,
            clientMessageId = clientMessageId,
            deliveryStatus = MessageDeliveryStatus.PENDING
        )
        // Publish immediately so Compose can render the pending bubble while
        // SQLite/Keystore-backed outbox persistence continues on the worker.
        onOptimistic(localMessage)
        messageOutboxExecutor.execute {
            try {
                MessagingLocalStore.enqueueMessage(
                    context.applicationContext,
                    userId,
                    localMessage,
                    conversationSeed
                )
                android.util.Log.i(
                    "TeddyMessagingTiming",
                    "outbox_enqueue_ms=${android.os.SystemClock.elapsedRealtime() - enqueueStartedAt}"
                )
                val currentMessages = inMemoryCachedMessages(userId, conversationId).orEmpty()
                cacheMessages(
                    context.applicationContext,
                    userId,
                    conversationId,
                    currentMessages + localMessage
                )
                MessagingOutboxJobScheduler.schedule(context.applicationContext)
            } catch (error: Exception) {
                mainHandler.post {
                    onResult(
                        Result(
                            false,
                            message = "Could not save the message locally: ${error.message ?: "Storage error"}",
                            messageId = localMessage.id
                        )
                    )
                }
                return@execute
            }

            mainHandler.post {
                onResult(
                    Result(
                        success = true,
                        messages = listOf(localMessage),
                        message = "Message saved. It will send when the connection returns.",
                        messageId = localMessage.id,
                        pending = true
                    )
                )
            }
            syncPendingMessages(context.applicationContext, session, conversationId)
        }
    }

    /**
     * Retries all durable pending messages for the signed-in account. The server
     * RPC is idempotent by (sender_id, client_message_id), so an uncertain response
     * can safely be retried without creating a second message.
     */
    fun syncPendingMessages(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String? = null,
        onComplete: () -> Unit = {}
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            mainHandler.post(onComplete)
            return
        }
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            mainHandler.post(onComplete)
            return
        }

        messageOutboxExecutor.execute {
            val pendingScanStartedAt = android.os.SystemClock.elapsedRealtime()
            val pending = runCatching {
                MessagingLocalStore.pendingMessages(context, userId, conversationId)
            }.getOrDefault(emptyList())
            android.util.Log.i(
                "TeddyMessagingTiming",
                "outbox_scan_ms=${android.os.SystemClock.elapsedRealtime() - pendingScanStartedAt}, pending_count=${pending.size}"
            )

            fun syncAt(index: Int) {
                if (index >= pending.size) {
                    mainHandler.post(onComplete)
                    return
                }
                val queued = pending[index]
                val clientId = queued.clientMessageId ?: queued.id.removePrefix("local:")
                val acquired = MessageSyncCoordinator.tryAcquire(userId, clientId)
                if (!acquired) {
                    syncAt(index + 1)
                    return
                }

                sendQueuedMessage(session, queued) { result ->
                    MessageSyncCoordinator.release(userId, clientId)
                    when (MessageSyncCoordinator.nextAction(
                        success = result.success,
                        serverMessageId = result.messageId,
                        retryable = result.retryable
                    )) {
                        MessageSyncAction.ACKNOWLEDGE -> {
                            val serverMessageId = requireNotNull(result.messageId)
                            messagePersistenceExecutor.execute {
                                MessagingLocalStore.markMessageSent(
                                    context.applicationContext,
                                    userId,
                                    clientId,
                                    serverMessageId
                                )
                                val current = inMemoryCachedMessages(userId, queued.conversationId).orEmpty()
                                val acknowledged = queued.copy(id = serverMessageId, deliveryStatus = MessageDeliveryStatus.SENT)
                                cacheMessages(context.applicationContext, userId, queued.conversationId,
                                    mergeMessages(current + acknowledged))
                                mainHandler.post { syncAt(index + 1) }
                            }
                            return@sendQueuedMessage
                        }
                        MessageSyncAction.PAUSE_AND_RETRY -> {
                            mainHandler.post(onComplete)
                            return@sendQueuedMessage
                        }
                        MessageSyncAction.CONTINUE -> syncAt(index + 1)
                    }
                }
            }

            syncAt(0)
        }
    }

    private fun sendQueuedMessage(
        session: SupabaseSessionManager.Session,
        queued: Message,
        onResult: (Result) -> Unit
    ) {
        val clientMessageId = queued.clientMessageId ?: queued.id.removePrefix("local:")
        val sendStartedAt = android.os.SystemClock.elapsedRealtime()
        requestWithRefresh(session, false, { result ->
            android.util.Log.i(
                "TeddyMessagingTiming",
                "send_attempt_total_ms=${android.os.SystemClock.elapsedRealtime() - sendStartedAt}, success=${result.success}"
            )
            onResult(result)
        }) { active ->
            val payload = JSONObject()
                .put("p_conversation_id", queued.conversationId)
                .put("p_client_message_id", clientMessageId)
                .put("p_body", queued.body)
                .toString().toRequestBody(jsonType)
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/send_message")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .post(payload).build()
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try { JSONObject(responseBody).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank {
                        "Message send failed. HTTP ${response.code}"
                    })
                } else {
                    val serverMessageId = responseBody.trim().trim('"')
                        .takeIf { it.isNotBlank() && it != "null" }
                    if (serverMessageId == null) {
                        Result(false, message = "Server did not return a message ID.")
                    } else {
                        ChatNotificationRepository.notifyMessage(active, serverMessageId)
                        Result(true, message = "Message sent.", messageId = serverMessageId)
                    }
                }
            }
        }
    }

    /**
     * Reconciles receipt aggregates for only the messages reported by Realtime.
     * This avoids reloading the conversation's full message page for every receipt
     * insert/update while keeping server receipt rows authoritative.
     */
    fun refreshMessageReceipts(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageIds: Set<String>,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val uniqueIds = messageIds.filter { it.isNotBlank() }.toSet()
        if (conversationId.isBlank() || uniqueIds.isEmpty()) {
            mainHandler.post { onComplete(true) }
            return
        }

        requestWithRefresh(session, false, { result ->
            val userId = session.userId
            if (!result.success || userId.isNullOrBlank()) {
                onComplete(false)
                return@requestWithRefresh
            }

            messagePersistenceExecutor.execute {
                val cached = inMemoryCachedMessages(userId, conversationId)
                    ?: runCatching {
                        MessagingLocalStore.loadMessages(
                            context.applicationContext,
                            userId,
                            conversationId
                        )
                    }.getOrNull().orEmpty()

                if (cached.isNotEmpty() && result.receiptSnapshots.isNotEmpty()) {
                    val updated = cached.map { message ->
                        val serverMessageId = message.id.takeUnless { it.startsWith("local:") }
                        val snapshot = serverMessageId?.let(result.receiptSnapshots::get)
                            ?: message.clientMessageId?.let(result.receiptSnapshots::get)
                        if (snapshot == null) {
                            message
                        } else {
                            val merged = MessageDeliveryStateMachine.transition(
                                current = MessageDeliverySnapshot(
                                    status = message.deliveryStatus,
                                    recipientCount = message.recipientCount,
                                    deliveredCount = message.deliveredCount,
                                    readCount = message.readCount
                                ),
                                event = MessageDeliveryEvent.ReceiptsObserved(
                                    recipientCount = snapshot.recipientCount,
                                    deliveredCount = snapshot.deliveredCount,
                                    readCount = snapshot.readCount
                                )
                            )
                            message.copy(
                                recipientCount = merged.recipientCount,
                                deliveredCount = merged.deliveredCount,
                                readCount = merged.readCount,
                                deliveryStatus = merged.status
                            )
                        }
                    }
                    cacheMessages(
                        context.applicationContext,
                        userId,
                        conversationId,
                        updated
                    )
                }
                mainHandler.post { onComplete(true) }
            }
        }) { active ->
            val encodedConversationId = URLEncoder.encode(conversationId, "UTF-8")
            val encodedMessageIds = URLEncoder.encode("(${uniqueIds.joinToString(",")})", "UTF-8")
            val url =
                "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=message_id,user_id,delivered_at,read_at" +
                    "&conversation_id=eq.$encodedConversationId&message_id=in.$encodedMessageIds"
            val request = Request.Builder().url(url)
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .get().build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank {
                        "Could not reconcile message receipts. HTTP ${response.code}"
                    })
                } else {
                    val rows = JSONArray(body)
                    val grouped = mutableMapOf<String, MutableList<JSONObject>>()
                    for (index in 0 until rows.length()) {
                        val row = rows.getJSONObject(index)
                        val messageId = row.optString("message_id")
                        if (messageId.isNotBlank()) {
                            grouped.getOrPut(messageId) { mutableListOf() }.add(row)
                        }
                    }
                    val snapshots = uniqueIds.associateWith { messageId ->
                        val receipts = grouped[messageId].orEmpty()
                        MessageDeliveryStateMachine.fromServerReceipts(
                            recipientCount = receipts.size,
                            deliveredCount = receipts.count { it.hasReceiptTimestamp("delivered_at") },
                            readCount = receipts.count { it.hasReceiptTimestamp("read_at") }
                        )
                    }
                    Result(
                        success = true,
                        message = "Message receipts reconciled.",
                        receiptSnapshots = snapshots
                    )
                }
            }
        }
    }

    fun markMessagesDelivered(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageIds: List<String>,
        onResult: (Result) -> Unit = {}
    ) {
        updateReceiptTimestamps(session, conversationId, messageIds, markRead = false, onResult)
    }

    fun markMessagesRead(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageIds: List<String>,
        onResult: (Result) -> Unit = {}
    ) {
        updateReceiptTimestamps(session, conversationId, messageIds, markRead = true, onResult)
    }

    /**
     * Marks all unread receipts for the authenticated recipient in this conversation,
     * including messages older than the chat screen's newest 100-message page.
     */
    fun markConversationMessagesRead(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        onResult: (Result) -> Unit = {}
    ) {
        if (conversationId.isBlank()) {
            mainHandler.post {
                onResult(Result(false, message = "Conversation is unavailable for read receipt update."))
            }
            return
        }
        requestWithRefresh(session, false, onResult) { active ->
            val userId = active.userId
            if (userId.isNullOrBlank()) {
                return@requestWithRefresh Result(false, message = "Authenticated user is unavailable for receipt update.")
            }
            val encodedConversationId = URLEncoder.encode(conversationId, "UTF-8")
            val encodedUserId = URLEncoder.encode(userId, "UTF-8")
            val url =
                "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?conversation_id=eq.$encodedConversationId" +
                    "&user_id=eq.$encodedUserId&read_at=is.null"
            val timestamp = Instant.now().toString()
            val payload = JSONObject().put("delivered_at", timestamp).put("read_at", timestamp)
            val request = Request.Builder().url(url)
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .addHeader("Prefer", "return=representation")
                .patch(payload.toString().toRequestBody(jsonType))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank {
                        "Could not update conversation read receipts. HTTP ${response.code}"
                    })
                } else {
                    val updatedRows = runCatching { JSONArray(body).length() }.getOrDefault(0)
                    Result(
                        true,
                        message = if (updatedRows > 0) "Marked $updatedRows message receipt(s) as read."
                            else "No unread message receipts required updating.",
                        affectedRows = updatedRows
                    )
                }
            }
        }
    }

    private fun updateReceiptTimestamps(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageIds: List<String>,
        markRead: Boolean,
        onResult: (Result) -> Unit
    ) {
        val uniqueIds = messageIds.distinct().filter { it.isNotBlank() }
        if (uniqueIds.isEmpty()) {
            mainHandler.post { onResult(Result(true, message = "No receipt updates required.")) }
            return
        }

        requestWithRefresh(session, false, onResult) { active ->
            val userId = active.userId
            if (userId.isNullOrBlank()) {
                return@requestWithRefresh Result(false, message = "Authenticated user is unavailable for receipt update.")
            }
            val encodedConversationId = URLEncoder.encode(conversationId, "UTF-8")
            val encodedUserId = URLEncoder.encode(userId, "UTF-8")
            val encodedIds = URLEncoder.encode("(${uniqueIds.joinToString(",")})", "UTF-8")
            val timestamp = Instant.now().toString()
            val filter = if (markRead) "read_at=is.null" else "delivered_at=is.null"
            val url =
                "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?conversation_id=eq.$encodedConversationId" +
                    "&user_id=eq.$encodedUserId&message_id=in.$encodedIds&$filter"
            val payload = JSONObject().put("delivered_at", timestamp)
            if (markRead) payload.put("read_at", timestamp)
            val request = Request.Builder().url(url)
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(payload.toString().toRequestBody(jsonType))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank {
                        "Could not update message receipt. HTTP ${response.code}"
                    })
                } else {
                    Result(true, message = if (markRead) "Messages marked as read." else "Messages marked as delivered.")
                }
            }
        }
    }

    private fun requestWithRefresh(
        session: SupabaseSessionManager.Session,
        retried: Boolean,
        onResult: (Result) -> Unit,
        operation: (SupabaseSessionManager.Session) -> Result
    ) {
        Thread {
            val result = try {
                operation(session)
            } catch (error: Exception) {
                Result(
                    success = false,
                    message = "Network error: ${error.message ?: "Unknown error"}",
                    retryable = true
                )
            }
            val expired = result.message.contains("JWT expired", true) ||
                result.message.contains("token is expired", true) ||
                result.message.contains("invalid JWT", true)
            if (!retried && !result.success && expired) {
                SupabaseSessionManager.refreshAfterUnauthorized(session) { refresh ->
                    val renewed = refresh.session
                    if (refresh.success && renewed != null) {
                        requestWithRefresh(renewed, true, onResult, operation)
                    } else mainHandler.post {
                        onResult(Result(false, message = "Session refresh failed: ${refresh.message}"))
                    }
                }
            } else mainHandler.post { onResult(result) }
        }.start()
    }
}
