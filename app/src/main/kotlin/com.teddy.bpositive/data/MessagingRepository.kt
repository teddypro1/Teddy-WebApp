package com.teddy.bpositive.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import com.teddy.bpositive.messaging.domain.MessageDeliveryEvent
import com.teddy.bpositive.messaging.domain.MessageDeliverySnapshot
import com.teddy.bpositive.messaging.domain.MessageDeliveryStateMachine
import com.teddy.bpositive.messaging.domain.MessageSyncAction
import com.teddy.bpositive.messaging.domain.MessageSyncCoordinator

/** Authenticated message history, durable local outbox and receipt updates. */
object MessagingRepository {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    // Keep SQLite and Keystore work off the Compose/UI thread; serialize writes.
    private val messagePersistenceExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessageCache").apply { isDaemon = true }
    }
    // Cold chat opens get a dedicated read lane; background warming cannot queue ahead of them.
    private val messageCacheReadExecutor = Executors.newFixedThreadPool(2) { task ->
        Thread(task, "TeddyMessageCacheRead").apply { isDaemon = true }
    }
    private val messagePreloadExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessagePreload").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }
    // Durable enqueue has its own lane so pending-outbox scans cannot delay a new send.
    private val messageEnqueueExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessageEnqueue").apply { isDaemon = true }
    }
    // Older pending-message reconciliation stays isolated from newly tapped sends.
    private val messageOutboxExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessageOutbox").apply { isDaemon = true }
    }
    // Conversation-preview bookkeeping is secondary to durable enqueue and network dispatch.
    private val messageDeferredExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TeddyMessageDeferred").apply { isDaemon = true }
    }
    // Bound foreground send concurrency and queue size; background sync never owns this executor.
    private val messageFastSendExecutor = ThreadPoolExecutor(
        2, 4, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(64),
        { task -> Thread(task, "TeddyFastMessageSend").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )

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
        val receiptSnapshots: Map<String, MessageDeliverySnapshot> = emptyMap(),
        val hasMoreMessages: Boolean = false,
        val olderCursor: Message? = null,
        val historyPageLoaded: Boolean = false
    )

    private val messageCache = mutableMapOf<String, List<Message>>()
    private val messageListeners = mutableMapOf<String, MutableSet<(List<Message>) -> Unit>>()
    // A receipt may beat the sender's message ACK/cache reconciliation. Keep a
    // bounded in-memory handoff so the later server ID can consume that receipt.
    private val pendingRealtimeReceipts = linkedMapOf<String, JSONObject>()
    private val messageLoadLock = Any()
    private val inFlightMessageLoads = mutableMapOf<String, MutableList<(Result) -> Unit>>()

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

    /**
     * Applies the complete row delivered by Supabase Realtime directly to the active
     * conversation cache. This avoids a history-page + receipts REST round trip for
     * every new message. Returns false when the cache is not initialized or the
     * event is incomplete, allowing the caller to use the normal authoritative refresh.
     */
    fun acceptRealtimeMessage(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        record: JSONObject,
        onPersisted: ((Boolean) -> Unit)? = null
    ): Boolean {
        val userId = session.userId?.takeIf { it.isNotBlank() } ?: return false
        val eventConversationId = record.optString("conversation_id")
        val messageId = record.optString("id")
        val senderId = record.optString("sender_id")
        val body = record.optString("body")
        val createdAt = record.optString("created_at")
        if (eventConversationId != conversationId ||
            messageId.isBlank() ||
            senderId.isBlank() ||
            body.isBlank() ||
            createdAt.isBlank() ||
            (!record.isNull("deleted_at") && record.has("deleted_at"))
        ) return false

        // Do not replace an uninitialized conversation with a one-message list.
        // The existing initial history load remains the source for that first snapshot.
        val current = inMemoryCachedMessages(userId, conversationId) ?: return false
        val clientMessageId = record.optString("client_message_id")
            .takeIf { it.isNotBlank() && it != "null" }
        val existing = current.firstOrNull { message ->
            message.id == messageId ||
                (!clientMessageId.isNullOrBlank() && message.clientMessageId == clientMessageId)
        }
        val acceptedState = existing?.let { message ->
            MessageDeliveryStateMachine.transition(
                current = MessageDeliverySnapshot(
                    status = message.deliveryStatus,
                    recipientCount = message.recipientCount,
                    deliveredCount = message.deliveredCount,
                    readCount = message.readCount
                ),
                event = MessageDeliveryEvent.ServerAccepted
            )
        }
        val baseMessage = if (existing == null) {
            Message(
                id = messageId,
                conversationId = conversationId,
                senderId = senderId,
                body = body,
                createdAt = createdAt,
                recipientCount = 1,
                clientMessageId = clientMessageId,
                deliveryStatus = MessageDeliveryStatus.SENT
            )
        } else {
            existing.copy(
                id = messageId,
                conversationId = conversationId,
                senderId = senderId,
                body = body,
                createdAt = createdAt,
                clientMessageId = clientMessageId ?: existing.clientMessageId,
                deliveryStatus = acceptedState?.status ?: MessageDeliveryStatus.SENT
            )
        }
        val earlyReceipt = synchronized(pendingRealtimeReceipts) {
            pendingRealtimeReceipts.remove(messageId)
        }
        val realtimeMessage = earlyReceipt?.let { applyRealtimeReceipt(baseMessage, it) } ?: baseMessage
        val persistenceStartedAt = android.os.SystemClock.elapsedRealtime()
        cacheMessages(
            context.applicationContext,
            userId,
            conversationId,
            mergeMessages(current + realtimeMessage),
            onPersisted = onPersisted?.let { callback ->
                { persisted ->
                    android.util.Log.i(
                        "TeddyMessagingTiming",
                        "realtime_message_persist_ms=${android.os.SystemClock.elapsedRealtime() - persistenceStartedAt} success=$persisted"
                    )
                    callback(persisted)
                }
            }
        )
        return true
    }

    /** Applies one recipient receipt to an outgoing message without regressing state. */
    private fun applyRealtimeReceipt(message: Message, record: JSONObject): Message {
        val delivered = record.hasReceiptTimestamp("delivered_at")
        val read = record.hasReceiptTimestamp("read_at")
        if (!delivered && !read) return message
        val next = MessageDeliveryStateMachine.transition(
            current = MessageDeliverySnapshot(
                status = message.deliveryStatus,
                recipientCount = message.recipientCount,
                deliveredCount = message.deliveredCount,
                readCount = message.readCount
            ),
            event = MessageDeliveryEvent.ReceiptsObserved(
                recipientCount = maxOf(1, message.recipientCount),
                deliveredCount = if (delivered || read) maxOf(1, message.deliveredCount) else message.deliveredCount,
                readCount = if (read) maxOf(1, message.readCount) else message.readCount
            )
        )
        return message.copy(
            recipientCount = next.recipientCount,
            deliveredCount = next.deliveredCount,
            readCount = next.readCount,
            deliveryStatus = next.status
        )
    }

    /**
     * Applies a message_receipts Realtime row directly. For direct conversations,
     * the single recipient row contains enough information to update the outgoing
     * tick immediately. A receipt that beats message-ID reconciliation is retained
     * briefly in memory and consumed by the later message INSERT/ACK.
     */
    fun acceptRealtimeReceipt(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        record: JSONObject
    ): Boolean {
        val userId = session.userId?.takeIf { it.isNotBlank() } ?: return false
        if (record.optString("conversation_id") != conversationId) return false
        val messageId = record.optString("message_id")
        val receiptUserId = record.optString("user_id")
        if (messageId.isBlank() || receiptUserId.isBlank()) return false

        val delivered = record.hasReceiptTimestamp("delivered_at")
        val read = record.hasReceiptTimestamp("read_at")
        // Initial receipt INSERTs contain no delivery fact; there is nothing to reconcile.
        if (!delivered && !read) return true
        // The current device's receipt belongs to an incoming message and does not
        // affect the sender-side status indicator on this device.
        if (receiptUserId == userId) return true

        val current = inMemoryCachedMessages(userId, conversationId)
        var matched = false
        val updated = current?.map { message ->
            if (message.id != messageId) return@map message
            matched = true
            if (message.senderId != userId) message else applyRealtimeReceipt(message, record)
        }
        if (!matched) {
            synchronized(pendingRealtimeReceipts) {
                pendingRealtimeReceipts[messageId] = JSONObject(record.toString())
                while (pendingRealtimeReceipts.size > 200) {
                    pendingRealtimeReceipts.remove(pendingRealtimeReceipts.keys.first())
                }
            }
            // We have retained the authoritative row; do not start a redundant REST read.
            return true
        }
        cacheMessages(
            context.applicationContext,
            userId,
            conversationId,
            updated.orEmpty()
        )
        return true
    }

    fun cachedMessages(
        context: Context,
        userId: String?,
        conversationId: String
    ): List<Message>? {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return null
        val cacheKey = "$userId|$conversationId"
        synchronized(this) { messageCache[cacheKey] }?.let { return it }

        val diskSnapshot = runCatching {
            MessagingLocalStore.loadMessages(context.applicationContext, userId, conversationId)
        }.getOrNull()
        val cached = synchronized(this) {
            // A Realtime/send update may have arrived while SQLite was being read.
            messageCache[cacheKey] ?: diskSnapshot?.also { messageCache[cacheKey] = it }
        }
        if (cached != null) {
            cached.lastOrNull()?.let { publishConversationPreview(context, userId, it) }
        }
        return cached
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
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val memoryHit = inMemoryCachedMessages(userId, conversationId) != null
        messageCacheReadExecutor.execute {
            val cached = cachedMessages(context.applicationContext, userId, conversationId)
            android.util.Log.i(
                "TeddyMessagingTiming",
                "chat_cache_read_ms=${android.os.SystemClock.elapsedRealtime() - startedAt} source=${if (memoryHit) "memory" else "encrypted_sqlite"} rows=${cached?.size ?: 0}"
            )
            mainHandler.post { onResult(cached) }
        }
    }

    /** Low-priority local-only cache warming; never performs network or receipt requests. */
    fun preloadCachedMessagesAsync(
        context: Context,
        userId: String,
        conversationId: String,
        onResult: (List<Message>?) -> Unit
    ) {
        messagePreloadExecutor.execute {
            if (ConversationMessagePreloader.hasActiveConversation()) {
                mainHandler.post { onResult(null) }
                return@execute
            }
            val cached = cachedMessages(context.applicationContext, userId, conversationId)
            mainHandler.post { onResult(cached) }
        }
    }

    private fun publishConversationPreview(
        context: Context,
        userId: String,
        message: Message,
        persist: Boolean = true
    ) {
        MessagingHomeRepository.applyMessagePreview(
            context = context,
            userId = userId,
            conversationId = message.conversationId,
            messageId = message.id,
            clientMessageId = message.clientMessageId,
            senderId = message.senderId,
            body = message.body,
            createdAt = message.createdAt,
            recipientCount = message.recipientCount,
            deliveredCount = message.deliveredCount,
            readCount = message.readCount,
            deliveryStatus = message.deliveryStatus,
            persist = persist
        )
    }

    @Synchronized
    fun cacheMessages(
        context: Context,
        userId: String?,
        conversationId: String,
        messages: List<Message>,
        persistConversationPreview: Boolean = true,
        onPersisted: ((Boolean) -> Unit)? = null
    ) {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return
        val reconciled = messages.map { message ->
            val earlyReceipt = synchronized(pendingRealtimeReceipts) {
                pendingRealtimeReceipts.remove(message.id)
            }
            if (earlyReceipt != null && message.senderId == userId) {
                applyRealtimeReceipt(message, earlyReceipt)
            } else {
                message
            }
        }
        val ordered = reconciled.distinctBy { it.clientMessageId ?: it.id }
            .sortedWith(compareBy<Message> { it.createdAt }.thenBy { it.id })
        val cacheKey = "$userId|$conversationId"
        ordered.lastOrNull()?.let {
            publishConversationPreview(context, userId, it, persist = persistConversationPreview)
        }
        val changed = messageCache[cacheKey] != ordered
        if (changed) messageCache[cacheKey] = ordered
        val observers = if (changed) messageListeners[cacheKey]?.toList().orEmpty() else emptyList()
        if (changed || onPersisted != null) {
            messagePersistenceExecutor.execute {
                val persisted = runCatching {
                    MessagingLocalStore.saveMessages(context.applicationContext, userId, conversationId, ordered)
                    true
                }.getOrElse {
                    android.util.Log.w("TeddyMessagingCache", "Could not persist message history; keeping the in-memory copy.", it)
                    false
                }
                onPersisted?.let { callback -> mainHandler.post { callback(persisted) } }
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
        pageLimit: Int = 100,
        onResult: (Result) -> Unit
    ) {
        val loadKey = "${session.userId.orEmpty()}|$conversationId"
        val shouldStart = synchronized(messageLoadLock) {
            val callbacks = inFlightMessageLoads[loadKey]
            if (callbacks != null) {
                callbacks.add(onResult)
                false
            } else {
                inFlightMessageLoads[loadKey] = mutableListOf(onResult)
                true
            }
        }
        if (!shouldStart) return

        loadMessagesInternal(context, session, conversationId, pageLimit) { result ->
            val callbacks = synchronized(messageLoadLock) {
                inFlightMessageLoads.remove(loadKey).orEmpty()
            }
            callbacks.forEach { callback -> runCatching { callback(result) } }
        }
    }

    private fun loadMessagesInternal(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        pageLimit: Int,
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
                    val cachedByKey = cached.associateBy { it.clientMessageId?.takeIf(String::isNotBlank) ?: it.id }
                    val reconciledServerMessages = result.messages.map { serverMessage ->
                        val key = serverMessage.clientMessageId?.takeIf(String::isNotBlank) ?: serverMessage.id
                        val previous = cachedByKey[key]
                        if (previous == null) {
                            serverMessage
                        } else {
                            val accepted = MessageDeliveryStateMachine.transition(
                                current = MessageDeliverySnapshot(
                                    status = previous.deliveryStatus,
                                    recipientCount = previous.recipientCount,
                                    deliveredCount = previous.deliveredCount,
                                    readCount = previous.readCount
                                ),
                                event = MessageDeliveryEvent.ServerAccepted
                            )
                            val receiptMerged = MessageDeliveryStateMachine.transition(
                                current = accepted,
                                event = MessageDeliveryEvent.ReceiptsObserved(
                                    recipientCount = maxOf(accepted.recipientCount, serverMessage.recipientCount),
                                    deliveredCount = maxOf(accepted.deliveredCount, serverMessage.deliveredCount),
                                    readCount = maxOf(accepted.readCount, serverMessage.readCount)
                                )
                            )
                            serverMessage.copy(
                                recipientCount = receiptMerged.recipientCount,
                                deliveredCount = receiptMerged.deliveredCount,
                                readCount = receiptMerged.readCount,
                                deliveryStatus = receiptMerged.status
                            )
                        }
                    }
                    // Server rows replace matching pending rows, while the state machine
                    // carries forward any earlier delivered/read receipt knowledge.
                    val merged = mergeMessages(cached + pending + reconciledServerMessages)
                    mainHandler.post {
                        cacheMessages(context, session.userId, conversationId, merged)
                        onResult(result.copy(messages = merged))
                        val serverIds = result.messages.mapNotNull { message ->
                            message.id.takeUnless { it.isBlank() || it.startsWith("local:") }
                        }.toSet()
                        if (serverIds.isNotEmpty()) {
                            refreshMessageReceipts(context, session, conversationId, serverIds)
                        }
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
            val messagesRequest = MessagingSupabaseTransport.messagePage(
                active, conversationId, limit = pageLimit.coerceIn(1, 100)
            )
            MessagingSupabaseTransport.execute(messagesRequest).use { messageResponse ->
                val messageBody = messageResponse.body?.string().orEmpty()
                if (!messageResponse.isSuccessful) {
                    val detail = try { JSONObject(messageBody).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank {
                        "Could not load messages. HTTP ${messageResponse.code}"
                    })
                } else try {
                    val messageArray = JSONArray(messageBody)
                    val rows = (0 until messageArray.length()).map { index ->
                        val item = messageArray.getJSONObject(index)
                        val senderId = item.getString("sender_id")
                        val isOutgoing = senderId == active.userId
                        Message(
                            id = item.getString("id"),
                            conversationId = item.getString("conversation_id"),
                            senderId = senderId,
                            body = item.optString("body"),
                            createdAt = item.optString("created_at"),
                            // A lightweight SENT baseline is enough to render the message.
                            // Authoritative receipt counts arrive in the independent sync below.
                            recipientCount = if (isOutgoing) 1 else 0,
                            clientMessageId = item.optString("client_message_id")
                                .takeIf { it.isNotBlank() && it != "null" },
                            deliveryStatus = MessageDeliveryStatus.SENT
                        )
                    }.filter { it.body.isNotBlank() }
                        .sortedWith(compareBy<Message> { it.createdAt }.thenBy { it.id })
                    Result(
                        success = true,
                        messages = rows,
                        message = if (rows.isEmpty()) "No messages yet. Send the first message." else "",
                        hasMoreMessages = messageArray.length() == pageLimit.coerceIn(1, 100),
                        olderCursor = rows.firstOrNull(),
                        historyPageLoaded = true
                    )
                } catch (error: Exception) {
                    Result(false, message = "Could not parse message history: ${error.message ?: "Unknown error"}")
                }
            }
        }
    }

    /** Loads one keyset-paginated page older than the supplied server-message cursor. */
    fun loadOlderMessages(
        context: Context, session: SupabaseSessionManager.Session, conversationId: String,
        before: Message, onResult: (Result) -> Unit
    ) {
        if (conversationId.isBlank() || before.id.isBlank() || before.createdAt.isBlank()) {
            onResult(Result(false, message = "The older-message cursor is invalid.")); return
        }
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            onResult(Result(false, message = "Connect to the internet to load older messages.", retryable = true)); return
        }
        val pageSize = 50
        requestWithRefresh(session, false, { result -> onResult(result) }) { active ->
            val request = MessagingSupabaseTransport.messagePage(active, conversationId, before.createdAt, before.id, pageSize)
            MessagingSupabaseTransport.execute(request).use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank { "Could not load older messages. HTTP ${response.code}" })
                } else try {
                    val messageArray = JSONArray(body)
                    if (messageArray.length() == 0) {
                        Result(success = true, message = "You are at the beginning of this conversation.", historyPageLoaded = true)
                    } else {
                        val ids = (0 until messageArray.length()).map { messageArray.getJSONObject(it).optString("id") }
                            .filter { it.isNotBlank() }.distinct()
                        val receiptRequest = MessagingSupabaseTransport.messagePageReceipts(active, conversationId, ids)
                        MessagingSupabaseTransport.execute(receiptRequest).use { receiptResponse ->
                            val receiptBody = receiptResponse.body?.string().orEmpty()
                            if (!receiptResponse.isSuccessful) {
                                val detail = try { JSONObject(receiptBody).optString("message") } catch (_: Exception) { "" }
                                Result(false, message = detail.ifBlank { "Could not load older message delivery status. HTTP ${receiptResponse.code}" })
                            } else {
                                val receiptArray = JSONArray(receiptBody)
                                val byMessage = mutableMapOf<String, MutableList<JSONObject>>()
                                for (index in 0 until receiptArray.length()) {
                                    val receipt = receiptArray.getJSONObject(index)
                                    val id = receipt.optString("message_id")
                                    if (id.isNotBlank()) byMessage.getOrPut(id) { mutableListOf() }.add(receipt)
                                }
                                val rows = (0 until messageArray.length()).map { index ->
                                    val item = messageArray.getJSONObject(index)
                                    val id = item.getString("id")
                                    val receipts = byMessage[id].orEmpty()
                                    val recipients = receipts.size
                                    val delivered = receipts.count { it.hasReceiptTimestamp("delivered_at") }
                                    val read = receipts.count { it.hasReceiptTimestamp("read_at") }
                                    Message(
                                        id = id, conversationId = item.getString("conversation_id"),
                                        senderId = item.getString("sender_id"), body = item.optString("body"),
                                        createdAt = item.optString("created_at"), recipientCount = recipients,
                                        deliveredCount = delivered, readCount = read,
                                        clientMessageId = item.optString("client_message_id").takeIf { it.isNotBlank() && it != "null" },
                                        deliveryStatus = deliveryStatus(recipients, delivered, read)
                                    )
                                }.filter { it.body.isNotBlank() }
                                    .sortedWith(compareBy<Message> { it.createdAt }.thenBy { it.id })
                                Result(success = true, messages = rows, message = "",
                                    hasMoreMessages = messageArray.length() == pageSize,
                                    olderCursor = rows.firstOrNull(), historyPageLoaded = true)
                            }
                        }
                    }
                } catch (error: Exception) {
                    Result(false, message = "Could not parse older message history: " + (error.message ?: "Unknown error"))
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
            val request = MessagingSupabaseTransport.messageById(active, conversationId, messageId)
            MessagingSupabaseTransport.execute(request).use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Result(false, message = "Could not open the notification message. HTTP ${response.code}")
                } else {
                    val rows = JSONArray(body)
                    if (rows.length() == 0) {
                        Result(false, message = "The notification message is no longer available.")
                    } else {
                        val item = rows.getJSONObject(0)
                        val receiptRequest = MessagingSupabaseTransport
                            .receiptsForMessage(active, conversationId, messageId)
                        MessagingSupabaseTransport.execute(receiptRequest).use { receiptResponse ->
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

    /**
     * Persists a canonical incoming message in the account-scoped encrypted store before
     * any delivery acknowledgement is allowed to leave this device.
     */
    fun persistIncomingMessage(
        context: Context,
        session: SupabaseSessionManager.Session,
        message: Message,
        onComplete: (Boolean) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank() || message.senderId == userId ||
            message.conversationId.isBlank() || message.id.isBlank() || message.id.startsWith("local:")
        ) {
            mainHandler.post { onComplete(false) }
            return
        }
        val startedAt = android.os.SystemClock.elapsedRealtime()
        messagePersistenceExecutor.execute {
            val disk = runCatching {
                MessagingLocalStore.loadMessages(context.applicationContext, userId, message.conversationId)
            }.getOrNull().orEmpty()
            val memory = inMemoryCachedMessages(userId, message.conversationId)
            val merged = mergeMessages((memory ?: disk) + message)
            val persisted = runCatching {
                MessagingLocalStore.saveMessages(context.applicationContext, userId, message.conversationId, merged)
                true
            }.getOrElse {
                android.util.Log.w("TeddyMessagingCache", "Could not durably persist incoming message.", it)
                false
            }
            if (!persisted) {
                mainHandler.post { onComplete(false) }
                return@execute
            }
            val cacheKey = "$userId|${message.conversationId}"
            val observers = synchronized(this) {
                messageCache[cacheKey] = merged
                messageListeners[cacheKey]?.toList().orEmpty()
            }
            merged.lastOrNull()?.let { publishConversationPreview(context.applicationContext, userId, it) }
            android.util.Log.i(
                "TeddyMessagingTiming",
                "incoming_message_persist_ms=${android.os.SystemClock.elapsedRealtime() - startedAt}"
            )
            mainHandler.post {
                observers.forEach { observer -> runCatching { observer(merged) } }
                onComplete(true)
            }
        }
    }

    /**
     * Makes an FCM acknowledgement eligible only after the full server message has been
     * fetched and written to encrypted local storage. A failed fetch/save leaves the
     * durable ACK queue item pending for the JobScheduler retry.
     */
    fun ensureIncomingMessagePersisted(
        context: Context,
        session: SupabaseSessionManager.Session,
        conversationId: String,
        messageId: String,
        onComplete: (Boolean) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank() || conversationId.isBlank() || messageId.isBlank()) {
            mainHandler.post { onComplete(false) }
            return
        }
        messagePersistenceExecutor.execute {
            val alreadyPersisted = runCatching {
                MessagingLocalStore.loadMessages(context.applicationContext, userId, conversationId)
                    .orEmpty()
                    .any { it.id == messageId && it.senderId != userId }
            }.getOrDefault(false)
            if (alreadyPersisted) {
                mainHandler.post { onComplete(true) }
                return@execute
            }
            loadMessageById(context.applicationContext, session, conversationId, messageId) { result ->
                val incoming = result.messages.firstOrNull {
                    it.id == messageId && it.conversationId == conversationId && it.senderId != userId
                }
                if (!result.success || incoming == null) {
                    android.util.Log.w("TeddyMessagingAck", "Canonical incoming message is not available for durable ACK: ${result.message}")
                    onComplete(false)
                } else {
                    persistIncomingMessage(context.applicationContext, session, incoming, onComplete)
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
        // Claim the stable message key before it becomes visible to the general queue scanner.
        val fastPathAcquired = MessageSyncCoordinator.tryAcquire(userId, clientMessageId)
        // Publish the preview in memory immediately; its encrypted disk write is deferred.
        publishConversationPreview(context, userId, localMessage, persist = false)
        onOptimistic(localMessage)
        messageEnqueueExecutor.execute {
            try {
                MessagingLocalStore.enqueueMessage(context.applicationContext, userId, localMessage)
                android.util.Log.i("TeddyMessagingTiming",
                    "outbox_enqueue_ms=${android.os.SystemClock.elapsedRealtime() - enqueueStartedAt}")
                val currentMessages = inMemoryCachedMessages(userId, conversationId).orEmpty()
                cacheMessages(
                    context.applicationContext, userId, conversationId,
                    currentMessages + localMessage, persistConversationPreview = false
                )
                // Persistent recovery remains active while the immediate attempt runs.
                MessagingOutboxJobScheduler.schedule(context.applicationContext)
            } catch (error: Exception) {
                if (fastPathAcquired) MessageSyncCoordinator.release(userId, clientMessageId)
                mainHandler.post {
                    onResult(Result(false,
                        message = "Could not save the message locally: ${error.message ?: "Storage error"}",
                        messageId = localMessage.id))
                }
                return@execute
            }
            mainHandler.post {
                onResult(Result(true, listOf(localMessage), "Message queued for delivery.",
                    messageId = localMessage.id, pending = true))
            }
            // Dispatch the dependency-critical network path before secondary preview bookkeeping.
            if (fastPathAcquired) sendNewMessageOnFastPath(context.applicationContext, session, localMessage)
            else syncPendingMessages(context.applicationContext, session, conversationId)
            messageDeferredExecutor.execute {
                val previewStartedAt = android.os.SystemClock.elapsedRealtime()
                runCatching {
                    MessagingLocalStore.updatePendingConversationPreview(
                        context.applicationContext, userId, localMessage, conversationSeed
                    )
                }.onFailure {
                    android.util.Log.w("TeddyMessagingPreview",
                        "Message is safely queued; deferred conversation preview update failed.", it)
                }
                android.util.Log.i("TeddyMessagingTiming",
                    "deferred_preview_update_ms=${android.os.SystemClock.elapsedRealtime() - previewStartedAt}")
            }
        }
    }

    /**
     * Sends a newly enqueued message without waiting behind the general outbox scan.
     * The persistent JobScheduler remains responsible for crash/offline recovery.
     */
    private fun sendNewMessageOnFastPath(
        context: Context,
        session: SupabaseSessionManager.Session,
        queued: Message
    ) {
        val userId = session.userId ?: return
        val clientId = queued.clientMessageId ?: queued.id.removePrefix("local:")
        sendQueuedMessage(session, queued, executor = messageFastSendExecutor) { result ->
            if (!result.success || result.messageId.isNullOrBlank()) {
                MessageSyncCoordinator.release(userId, clientId)
                android.util.Log.w("TeddyMessagingFastSend",
                    "Fast send deferred to durable outbox retry. retryable=${result.retryable}")
                MessagingOutboxJobScheduler.schedule(context)
                return@sendQueuedMessage
            }
            val serverId = result.messageId
            val current = inMemoryCachedMessages(userId, queued.conversationId).orEmpty()
            val latest = current.firstOrNull { it.clientMessageId == clientId } ?: queued
            val accepted = MessageDeliveryStateMachine.transition(
                current = MessageDeliverySnapshot(
                    status = latest.deliveryStatus,
                    recipientCount = latest.recipientCount,
                    deliveredCount = latest.deliveredCount,
                    readCount = latest.readCount
                ),
                event = MessageDeliveryEvent.ServerAccepted
            )
            val acknowledged = latest.copy(id = serverId, deliveryStatus = accepted.status)
            val earlyReceipt = synchronized(pendingRealtimeReceipts) { pendingRealtimeReceipts.remove(serverId) }
            val reconciled = earlyReceipt?.let { applyRealtimeReceipt(acknowledged, it) } ?: acknowledged
            cacheMessages(context, userId, queued.conversationId, mergeMessages(current + reconciled))
            messagePersistenceExecutor.execute {
                runCatching { MessagingLocalStore.markMessageSent(context, userId, clientId, serverId) }
                    .onFailure { android.util.Log.w("TeddyMessagingFastSend",
                        "Server accepted message; local status reconciliation will be retried.", it) }
                MessageSyncCoordinator.release(userId, clientId)
            }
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
                            val current = inMemoryCachedMessages(userId, queued.conversationId).orEmpty()
                            // Realtime can deliver a receipt before the send RPC callback.
                            // Reconcile against the newest cached row so the late ACK never
                            // downgrades DELIVERED/READ back to SENT.
                            val latest = current.firstOrNull { it.clientMessageId == clientId } ?: queued
                            val acceptedState = MessageDeliveryStateMachine.transition(
                                current = MessageDeliverySnapshot(
                                    status = latest.deliveryStatus,
                                    recipientCount = latest.recipientCount,
                                    deliveredCount = latest.deliveredCount,
                                    readCount = latest.readCount
                                ),
                                event = MessageDeliveryEvent.ServerAccepted
                            )
                            val acknowledged = latest.copy(
                                id = serverMessageId,
                                deliveryStatus = acceptedState.status
                            )
                            val earlyReceipt = synchronized(pendingRealtimeReceipts) {
                                pendingRealtimeReceipts.remove(serverMessageId)
                            }
                            val reconciled = earlyReceipt?.let {
                                applyRealtimeReceipt(acknowledged, it)
                            } ?: acknowledged
                            // cacheMessages publishes the acknowledged state to Compose
                            // immediately, then persists it on the serialized cache writer.
                            cacheMessages(
                                context.applicationContext,
                                userId,
                                queued.conversationId,
                                mergeMessages(current + reconciled)
                            )
                            messagePersistenceExecutor.execute {
                                MessagingLocalStore.markMessageSent(
                                    context.applicationContext,
                                    userId,
                                    clientId,
                                    serverMessageId
                                )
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
        executor: Executor? = null,
        onResult: (Result) -> Unit
    ) {
        val clientMessageId = queued.clientMessageId ?: queued.id.removePrefix("local:")
        val sendStartedAt = android.os.SystemClock.elapsedRealtime()
        val executorQueuedAt = if (executor != null) sendStartedAt else null
        requestWithRefresh(session, false, { result ->
            android.util.Log.i(
                "TeddyMessagingTiming",
                "send_attempt_total_ms=${android.os.SystemClock.elapsedRealtime() - sendStartedAt}, success=${result.success}"
            )
            onResult(result)
        }, executor = executor, queuedAt = executorQueuedAt, operation = { active ->
            val request = MessagingSupabaseTransport.sendMessage(
                active, queued.conversationId, clientMessageId, queued.body
            )
            MessagingSupabaseTransport.execute(request).use { response ->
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
                        // The recipient push is created server-side by a database trigger
                        // (public.messages -> chat_push_outbox -> dispatch-chat-push).
                        Result(true, message = "Message sent.", messageId = serverMessageId)
                    }
                }
            }
        })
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
            val request = MessagingSupabaseTransport.receiptsForMessages(
                active, conversationId, uniqueIds
            )

            MessagingSupabaseTransport.execute(request).use { response ->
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
            val request = MessagingSupabaseTransport.markConversationRead(
                active, conversationId, userId, Instant.now().toString()
            )
            MessagingSupabaseTransport.execute(request).use { response ->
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
            val request = MessagingSupabaseTransport.updateMessageReceipts(
                active, conversationId, userId, uniqueIds, markRead, Instant.now().toString()
            )
            MessagingSupabaseTransport.execute(request).use { response ->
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
        executor: Executor? = null,
        queuedAt: Long? = null,
        operation: (SupabaseSessionManager.Session) -> Result
    ) {
        val task = Runnable {
            queuedAt?.let {
                android.util.Log.i("TeddyMessagingTiming",
                    "send_executor_queue_wait_ms=${android.os.SystemClock.elapsedRealtime() - it}")
            }
            val result = try {
                operation(session)
            } catch (error: Exception) {
                Result(false, message = "Connection unavailable. Check your internet connection and try again.", retryable = true)
            }
            val expired = result.message.contains("JWT expired", true) ||
                result.message.contains("token is expired", true) ||
                result.message.contains("invalid JWT", true)
            if (!retried && !result.success && expired) {
                SupabaseSessionManager.refreshAfterUnauthorized(session) { refresh ->
                    val renewed = refresh.session
                    if (refresh.success && renewed != null) {
                        requestWithRefresh(renewed, true, onResult, executor, null, operation)
                    } else mainHandler.post {
                        onResult(Result(false, message = "Session refresh failed: ${refresh.message}"))
                    }
                }
            } else mainHandler.post { onResult(result) }
        }
        if (executor == null) {
            Thread(task, "TeddyMessagingRequest").apply { isDaemon = true }.start()
        } else {
            try {
                executor.execute(task)
            } catch (_: RejectedExecutionException) {
                mainHandler.post {
                    onResult(Result(false, message = "Message send queue is busy; it will retry.", retryable = true))
                }
            }
        }
    }
}
