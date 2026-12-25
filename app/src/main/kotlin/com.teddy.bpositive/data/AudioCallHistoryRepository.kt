package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.teddy.bpositive.ui.screens.messaging.chat.AudioCallHistoryRecord
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/**
 * Read-only, participant-scoped call history. RLS remains the authorization boundary.
 * This is deliberately separate from the message repository and message schema.
 */
object AudioCallHistoryRepository {
    private val historyCache = java.util.concurrent.ConcurrentHashMap<String, List<AudioCallHistoryRecord>>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun cached(userId: String?, conversationId: String): List<AudioCallHistoryRecord>? {
        if (userId.isNullOrBlank() || conversationId.isBlank()) return null
        return historyCache["$userId|$conversationId"]
    }

    private fun publishCache(userId: String?, conversationId: String, records: List<AudioCallHistoryRecord>) {
        if (!userId.isNullOrBlank() && conversationId.isNotBlank()) {
            historyCache["$userId|$conversationId"] = records
        }
    }

    private fun deliver(callback: (List<AudioCallHistoryRecord>) -> Unit, records: List<AudioCallHistoryRecord>) {
        if (Looper.myLooper() == Looper.getMainLooper()) callback(records)
        else mainHandler.post { callback(records) }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun load(
        session: SupabaseSessionManager.Session,
        conversationId: String,
        callback: (List<AudioCallHistoryRecord>) -> Unit
    ) {
        if (session.userId.isNullOrBlank() || conversationId.isBlank()) {
            deliver(callback, emptyList())
            return
        }
        val url = "\${SupabaseConfig.BASE_URL}/rest/v1/audio_calls" +
            "?select=id,caller_id,callee_id,status,created_at,accepted_at,ended_at,expires_at" +
            "&conversation_id=eq.$conversationId&order=created_at.desc&limit=12"
        val request = Request.Builder().url(url)
            .addHeader("apikey", SupabaseConfig.API_KEY)
            .addHeader("Authorization", "Bearer \${session.accessToken}")
            .get().build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                Log.w("TeddyAudioCall", "Call history request failed.", e)
                deliver(callback, cached(session.userId, conversationId).orEmpty())
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (!it.isSuccessful) {
                        Log.w("TeddyAudioCall", "Call history returned HTTP \${it.code}.")
                        deliver(callback, cached(session.userId, conversationId).orEmpty())
                        return
                    }
                    val rows = runCatching { JSONArray(it.body?.string().orEmpty()) }.getOrNull()
                        ?: run {
                            deliver(callback, cached(session.userId, conversationId).orEmpty())
                            return
                        }
                    val records = (0 until rows.length()).mapNotNull { index ->
                        val row = rows.optJSONObject(index) ?: return@mapNotNull null
                        val status = row.optString("status")
                        if (status in setOf("ringing", "connecting", "connected", "reconnecting")) {
                            return@mapNotNull null
                        }
                        runCatching {
                            AudioCallHistoryRecord(
                                id = row.getString("id"),
                                callerId = row.getString("caller_id"),
                                calleeId = row.getString("callee_id"),
                                status = row.getString("status"),
                                createdAt = row.getString("created_at"),
                                acceptedAt = row.optString("accepted_at").takeIf(String::isNotBlank),
                                endedAt = row.optString("ended_at").takeIf(String::isNotBlank),
                                expiresAt = row.getString("expires_at")
                            )
                        }.getOrNull()
                    }
                    publishCache(session.userId, conversationId, records)
                    deliver(callback, records)
                }
            }
        })
    }
}
