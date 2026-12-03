package com.teddy.bpositive.data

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

/** Authenticated message history and send operations for one conversation. */
object MessagingRepository {
    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class Message(
        val id: String,
        val conversationId: String,
        val senderId: String,
        val body: String,
        val createdAt: String,
        val recipientCount: Int = 0,
        val deliveredCount: Int = 0,
        val readCount: Int = 0
    )

    data class Result(
        val success: Boolean,
        val messages: List<Message> = emptyList(),
        val message: String,
        val messageId: String? = null
    )

    private val messageCache = mutableMapOf<String, List<Message>>()

    @Synchronized
    fun cachedMessages(userId: String?, conversationId: String): List<Message>? {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return null
        return messageCache["$userId|$conversationId"]
    }

    @Synchronized
    fun cacheMessages(userId: String?, conversationId: String, messages: List<Message>) {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return
        messageCache["$userId|$conversationId"] = messages.toList()
    }

    fun loadMessages(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        onResult: (Result) -> Unit
    ) {
        requestWithRefresh(session, false, onResult) { active ->
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            val messagesUrl = "${SupabaseConfig.BASE_URL}/rest/v1/messages?select=id,conversation_id,sender_id,body,created_at&conversation_id=eq.$encodedId&deleted_at=is.null&order=created_at.asc&limit=100"
            val messagesRequest = Request.Builder().url(messagesUrl)
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .get().build()
            client.newCall(messagesRequest).execute().use { messageResponse ->
                val messageBody = messageResponse.body?.string().orEmpty()
                if (!messageResponse.isSuccessful) {
                    val detail = try { JSONObject(messageBody).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank { "Could not load messages. HTTP ${messageResponse.code}" })
                } else {
                    try {
                        val messageArray = JSONArray(messageBody)
                        if (messageArray.length() == 0) {
                            Result(true, emptyList(), "No messages yet. Send the first message.")
                        } else {
                            val receiptsUrl = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=message_id,user_id,delivered_at,read_at&conversation_id=eq.$encodedId"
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
                                        Message(
                                            id = messageId,
                                            conversationId = item.getString("conversation_id"),
                                            senderId = item.getString("sender_id"),
                                            body = item.optString("body"),
                                            createdAt = item.optString("created_at"),
                                            recipientCount = receipts.size,
                                            deliveredCount = receipts.count { it.hasReceiptTimestamp("delivered_at") },
                                            readCount = receipts.count { it.hasReceiptTimestamp("read_at") }
                                        )
                                    }.filter { it.body.isNotBlank() }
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

    private fun JSONObject.hasReceiptTimestamp(key: String): Boolean =
        !isNull(key) && optString(key).isNotBlank() && optString(key) != "null"

    fun sendMessage(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        body: String,
        onResult: (Result) -> Unit
    ) {
        val cleanBody = body.trim()
        if (cleanBody.isBlank() || cleanBody.length > 10000) {
            onResult(Result(false, message = "Message must contain 1–10,000 characters."))
            return
        }
        requestWithRefresh(session, false, onResult) { active ->
            val payload = JSONObject()
                .put("p_conversation_id", conversationId)
                .put("p_client_message_id", UUID.randomUUID().toString())
                .put("p_body", cleanBody)
                .toString().toRequestBody(jsonType)
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/send_message")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Accept", "application/json")
                .post(payload).build()
            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try { JSONObject(bodyText).optString("message") } catch (_: Exception) { "" }
                    Result(false, message = detail.ifBlank { "Message send failed. HTTP ${response.code}" })
                } else {
                    val messageId = bodyText.trim().trim('"')
                        .takeIf { it.isNotBlank() && it != "null" }
                    if (messageId != null) ChatNotificationRepository.notifyMessage(active, messageId)
                    Result(true, message = "Message sent.", messageId = messageId)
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
            val url = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?conversation_id=eq.$encodedConversationId&user_id=eq.$encodedUserId&message_id=in.$encodedIds&$filter"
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
                } else Result(true, message = if (markRead) "Messages marked as read." else "Messages marked as delivered.")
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
            val result = try { operation(session) }
            catch (error: Exception) {
                Result(false, message = "Network error: ${error.message ?: "Unknown error"}")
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
