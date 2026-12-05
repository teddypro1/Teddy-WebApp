package com.teddy.bpositive.data

import okhttp3.OkHttpClient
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
}
