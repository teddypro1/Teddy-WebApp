package com.teddy.bpositive.data

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagingSupabaseTransportTest {
    private val session = SupabaseSessionManager.Session(
        accessToken = "session-access-token", refreshToken = "session-refresh-token",
        userId = "user-123", email = null
    )
    private fun body(request: okhttp3.Request): String {
        val buffer = Buffer(); request.body?.writeTo(buffer); return buffer.readUtf8()
    }

    @Test fun authenticatedRequestsUseSupabaseHeaders() {
        val request = MessagingSupabaseTransport.messagePage(session, "conversation-1")
        assertEquals(SupabaseConfig.API_KEY, request.header("apikey"))
        assertEquals("Bearer session-access-token", request.header("Authorization"))
        assertEquals("application/json", request.header("Accept"))
    }

    @Test fun conversationAndMessageEndpointsKeepExistingPathsAndFilters() {
        val conversations = MessagingSupabaseTransport.conversationSummaries(session)
        assertTrue(conversations.url.encodedPath.endsWith("/rpc/list_my_conversations_with_receipts"))
        assertEquals("POST", conversations.method); assertEquals("{}", body(conversations))
        val page = MessagingSupabaseTransport.messagePage(session, "conversation 1")
        assertTrue(page.url.encodedQuery.orEmpty().contains("conversation_id=eq.conversation+1"))
        assertTrue(page.url.encodedQuery.orEmpty().contains("order=created_at.desc,id.desc"))
        val byId = MessagingSupabaseTransport.messageById(session, "conversation-1", "message-2")
        assertTrue(byId.url.encodedQuery.orEmpty().contains("id=eq.message-2"))
        assertTrue(byId.url.encodedQuery.orEmpty().contains("deleted_at=is.null"))
    }

    @Test fun sendEndpointPreservesRpcNameAndPayloadContract() {
        val request = MessagingSupabaseTransport.sendMessage(session, "conversation-1", "client-1", "hello")
        assertTrue(request.url.encodedPath.endsWith("/rpc/send_message")); assertEquals("POST", request.method)
        val payload = body(request)
        assertTrue(payload.contains("\"p_conversation_id\":\"conversation-1\""))
        assertTrue(payload.contains("\"p_client_message_id\":\"client-1\""))
        assertTrue(payload.contains("\"p_body\":\"hello\""))
    }

    @Test fun receiptUpdatesPreserveFiltersAndPreferHeaders() {
        val allRead = MessagingSupabaseTransport.markConversationRead(session, "conversation-1", "user-123", "stamp")
        assertEquals("PATCH", allRead.method); assertEquals("return=representation", allRead.header("Prefer"))
        assertTrue(allRead.url.encodedQuery.orEmpty().contains("read_at=is.null"))
        assertTrue(body(allRead).contains("\"read_at\":\"stamp\""))
        val delivered = MessagingSupabaseTransport.updateMessageReceipts(session, "conversation-1", "user-123", listOf("message-1"), false, "stamp")
        assertEquals("return=minimal", delivered.header("Prefer"))
        assertTrue(delivered.url.encodedQuery.orEmpty().contains("delivered_at=is.null"))
        assertTrue(!body(delivered).contains("\"read_at\""))
        val read = MessagingSupabaseTransport.updateMessageReceipts(session, "conversation-1", "user-123", listOf("message-1"), true, "stamp")
        assertTrue(read.url.encodedQuery.orEmpty().contains("read_at=is.null"))
        assertTrue(body(read).contains("\"read_at\":\"stamp\""))
    }

    @Test fun presenceEndpointsKeepExistingRestAndRpcPaths() {
        val get = MessagingSupabaseTransport.presence(session, "other user")
        assertTrue(get.url.encodedPath.endsWith("/user_presence"))
        assertTrue(get.url.encodedQuery.orEmpty().contains("user_id=eq.other+user"))
        val set = MessagingSupabaseTransport.setPresence(session, true)
        assertTrue(set.url.encodedPath.endsWith("/rpc/set_my_presence"))
        assertEquals("application/json", set.header("Content-Type"))
        assertTrue(body(set).contains("\"p_is_online\":true"))
    }

    @Test fun targetedReceiptQueryKeepsConversationAndMessageScope() {
        val request = MessagingSupabaseTransport.receiptsForMessages(session, "conversation-1", listOf("message-1", "message-2"))
        assertTrue(request.url.encodedPath.endsWith("/message_receipts"))
        assertTrue(request.url.encodedQuery.orEmpty().contains("conversation_id=eq.conversation-1"))
        assertTrue(request.url.encodedQuery.orEmpty().contains("message_id=in.%28message-1%2Cmessage-2%29"))
    }
}
