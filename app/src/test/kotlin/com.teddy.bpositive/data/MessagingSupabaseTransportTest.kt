package com.teddy.bpositive.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MessagingSupabaseTransportTest {
    @Test
    fun authenticatedRequestUsesSupabaseHeadersAndSessionAccessToken() {
        val session = SupabaseSessionManager.Session(
            accessToken = "session-access-token",
            refreshToken = "session-refresh-token",
            userId = "user-123",
            email = null
        )

        val request = MessagingSupabaseTransport
            .authenticatedRequest(session, "https://example.test/rest/v1/messages")
            .get()
            .build()

        assertEquals("https://example.test/rest/v1/messages", request.url.toString())
        assertEquals(SupabaseConfig.API_KEY, request.header("apikey"))
        assertEquals("Bearer session-access-token", request.header("Authorization"))
        assertEquals("application/json", request.header("Accept"))
    }
}
