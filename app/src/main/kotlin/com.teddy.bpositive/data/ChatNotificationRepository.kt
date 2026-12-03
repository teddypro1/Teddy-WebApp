package com.teddy.bpositive.data

import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Best-effort authenticated handoff to the server-side data-only FCM sender. */
object ChatNotificationRepository {
    private val client = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun notifyMessage(session: SupabaseSessionManager.Session, messageId: String) {
        if (messageId.isBlank()) return
        Thread {
            try {
                val payload = JSONObject().put("message_id", messageId).toString().toRequestBody(jsonType)
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/functions/v1/send-chat-message-notification")
                    .addHeader("apikey", SupabaseConfig.API_KEY)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .post(payload).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w("TeddyChatFCM", "Chat push request failed with HTTP ${response.code}")
                    }
                }
            } catch (error: Exception) {
                Log.w("TeddyChatFCM", "Chat push request could not be completed", error)
            }
        }.start()
    }
}
