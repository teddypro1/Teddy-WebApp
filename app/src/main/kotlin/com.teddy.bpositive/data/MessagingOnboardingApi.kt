package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Atomically claims the one-time Admin suggestion for an account with no chat history. */
object MessagingOnboardingApi {
    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class Result(
        val success: Boolean,
        val shouldShowSuggestion: Boolean = false,
        val message: String = ""
    )

    fun claimAdminContactSuggestion(
        session: SupabaseSessionManager.Session,
        onResult: (Result) -> Unit
    ) {
        if (session.userId.isNullOrBlank()) {
            onResult(Result(false, message = "Signed-in account is missing."))
            return
        }

        fun send(activeSession: SupabaseSessionManager.Session, retried: Boolean) {
            Thread {
                val result = try {
                    val request = Request.Builder()
                        .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/claim_new_user_admin_contact_suggestion")
                        .addHeader("apikey", SupabaseConfig.API_KEY)
                        .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                        .addHeader("Accept", "application/json")
                        .post("{}".toRequestBody(jsonType))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            val message = runCatching { JSONObject(body).optString("message") }
                                .getOrNull().orEmpty()
                            Result(false, message = message.ifBlank {
                                "Could not check the Admin suggestion. HTTP ${response.code}"
                            })
                        } else {
                            Result(
                                success = true,
                                shouldShowSuggestion = body.trim().equals("true", ignoreCase = true)
                            )
                        }
                    }
                } catch (error: Exception) {
                    Result(false, message = "Network error: ${error.message ?: "Unknown error"}")
                }

                val expired = result.message.contains("JWT expired", true) ||
                    result.message.contains("token is expired", true) ||
                    result.message.contains("invalid JWT", true)

                if (!retried && !result.success && expired) {
                    SupabaseSessionManager.refreshAfterUnauthorized(activeSession) { refresh ->
                        val renewed = refresh.session
                        if (refresh.success && renewed != null) send(renewed, true)
                        else mainHandler.post {
                            onResult(Result(false, message = "Session refresh failed: ${refresh.message}"))
                        }
                    }
                } else {
                    mainHandler.post { onResult(result) }
                }
            }.start()
        }

        send(session, false)
    }
}
