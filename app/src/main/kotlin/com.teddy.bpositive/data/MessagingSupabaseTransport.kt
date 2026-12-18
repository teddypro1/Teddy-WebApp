package com.teddy.bpositive.data

import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import okhttp3.Request
import okhttp3.Response

/**
 * Shared authenticated HTTP boundary for messaging REST and RPC operations.
 *
 * Endpoint paths, payloads and response mapping intentionally remain with their
 * existing repositories in this migration slice. This adapter owns the common
 * Supabase credentials, request headers and OkHttp execution lifecycle.
 */
internal object MessagingSupabaseTransport {
    private val client = OkHttpClient()

    fun authenticatedRequest(
        session: SupabaseSessionManager.Session,
        url: String
    ): Request.Builder = Request.Builder()
        .url(url)
        .addHeader("apikey", SupabaseConfig.API_KEY)
        .addHeader("Authorization", "Bearer ${session.accessToken}")
        .addHeader("Accept", "application/json")

    fun execute(request: Request): Response =
        client.newCall(request).execute()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    private fun encodeInList(values: Collection<String>): String = encode("(${values.joinToString(",")})")

    fun conversationSummaries(session: SupabaseSessionManager.Session): Request =
        authenticatedRequest(session, "${SupabaseConfig.BASE_URL}/rest/v1/rpc/list_my_conversations_with_receipts")
            .post("{}".toRequestBody(jsonType)).build()

    fun messagePage(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        beforeCreatedAt: String? = null,
        beforeId: String? = null,
        limit: Int = 100
    ): Request {
        val cursorFilter = if (!beforeCreatedAt.isNullOrBlank() && !beforeId.isNullOrBlank()) {
            "&or=" + encode("(created_at.lt." + beforeCreatedAt + ",and(created_at.eq." + beforeCreatedAt + ",id.lt." + beforeId + "))")
        } else ""
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/messages?select=id,conversation_id,sender_id,client_message_id,body,created_at" +
            "&conversation_id=eq." + encode(conversationId) + "&deleted_at=is.null" + cursorFilter + "&order=created_at.desc,id.desc&limit=" + limit.coerceIn(1, 100)
        return authenticatedRequest(session, url).get().build()
    }

    fun messagePageReceipts(session: SupabaseSessionManager.Session, conversationId: String, messageIds: Collection<String>): Request {
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=message_id,user_id,delivered_at,read_at" +
            "&conversation_id=eq.${encode(conversationId)}&message_id=in.${encodeInList(messageIds)}"
        return authenticatedRequest(session, url).get().build()
    }

    fun messageById(session: SupabaseSessionManager.Session, conversationId: String, messageId: String): Request {
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/messages?select=id,conversation_id,sender_id,client_message_id,body,created_at" +
            "&id=eq.${encode(messageId)}&conversation_id=eq.${encode(conversationId)}&deleted_at=is.null&limit=1"
        return authenticatedRequest(session, url).get().build()
    }

    fun receiptsForMessage(session: SupabaseSessionManager.Session, conversationId: String, messageId: String): Request {
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=user_id,delivered_at,read_at" +
            "&conversation_id=eq.${encode(conversationId)}&message_id=eq.${encode(messageId)}"
        return authenticatedRequest(session, url).get().build()
    }

    fun sendMessage(session: SupabaseSessionManager.Session, conversationId: String, clientMessageId: String, body: String): Request {
        val payload = JSONObject().put("p_conversation_id", conversationId)
            .put("p_client_message_id", clientMessageId).put("p_body", body).toString().toRequestBody(jsonType)
        return authenticatedRequest(session, "${SupabaseConfig.BASE_URL}/rest/v1/rpc/send_message").post(payload).build()
    }

    fun receiptsForMessages(session: SupabaseSessionManager.Session, conversationId: String, messageIds: Collection<String>): Request {
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?select=message_id,user_id,delivered_at,read_at" +
            "&conversation_id=eq.${encode(conversationId)}&message_id=in.${encodeInList(messageIds)}"
        return authenticatedRequest(session, url).get().build()
    }

    fun markConversationRead(session: SupabaseSessionManager.Session, conversationId: String, userId: String, timestamp: String): Request {
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?conversation_id=eq.${encode(conversationId)}" +
            "&user_id=eq.${encode(userId)}&read_at=is.null"
        val payload = JSONObject().put("delivered_at", timestamp).put("read_at", timestamp).toString().toRequestBody(jsonType)
        return authenticatedRequest(session, url).addHeader("Prefer", "return=representation").patch(payload).build()
    }

    fun updateMessageReceipts(
        session: SupabaseSessionManager.Session, conversationId: String, userId: String,
        messageIds: Collection<String>, markRead: Boolean, timestamp: String
    ): Request {
        val filter = if (markRead) "read_at=is.null" else "delivered_at=is.null"
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/message_receipts?conversation_id=eq.${encode(conversationId)}" +
            "&user_id=eq.${encode(userId)}&message_id=in.${encodeInList(messageIds)}&$filter"
        val payload = JSONObject().put("delivered_at", timestamp).apply { if (markRead) put("read_at", timestamp) }
            .toString().toRequestBody(jsonType)
        return authenticatedRequest(session, url).addHeader("Prefer", "return=minimal").patch(payload).build()
    }

    fun presence(session: SupabaseSessionManager.Session, otherUserId: String): Request {
        val url = "${SupabaseConfig.BASE_URL}/rest/v1/user_presence?select=is_online,last_seen_at,updated_at&user_id=eq.${encode(otherUserId)}&limit=1"
        return authenticatedRequest(session, url).get().build()
    }

    fun setPresence(session: SupabaseSessionManager.Session, isOnline: Boolean): Request {
        val payload = JSONObject().put("p_is_online", isOnline).toString().toRequestBody(jsonType)
        return authenticatedRequest(session, "${SupabaseConfig.BASE_URL}/rest/v1/rpc/set_my_presence")
            .addHeader("Content-Type", "application/json").post(payload).build()
    }
}
