package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Reads the verified Admin identity and current first-chat suggestion state atomically. */
object MessagingOnboardingApi {
    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class Result(
        val success: Boolean,
        val adminUserId: String? = null,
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
                        .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/claim_admin_contact_suggestion")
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
                            val payload = runCatching { JSONObject(body) }.getOrNull()
                            val adminId = payload?.optString("admin_user_id")
                                ?.takeIf { it.isNotBlank() && it != "null" }
                            if (adminId == null) {
                                Result(false, message = "The verified Admin identity is unavailable.")
                            } else {
                                Result(
                                    success = true,
                                    adminUserId = adminId,
                                    shouldShowSuggestion = payload?.optBoolean("should_show_suggestion", false) ?: false
                                )
                            }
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

    /** Persists an explicit dismiss/open action so the card stays available until acted on. */
    fun dismissAdminContactSuggestion(
        session: SupabaseSessionManager.Session,
        onResult: (Boolean) -> Unit = {}
    ) {
        if (session.userId.isNullOrBlank()) {
            onResult(false)
            return
        }

        Thread {
            val success = try {
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/rest/v1/rpc/dismiss_admin_contact_suggestion")
                    .addHeader("apikey", SupabaseConfig.API_KEY)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Accept", "application/json")
                    .post("{}".toRequestBody(jsonType))
                    .build()
                client.newCall(request).execute().use { response ->
                    response.isSuccessful && response.body?.string()?.trim()?.equals("true", true) == true
                }
            } catch (_: Exception) {
                false
            }
            mainHandler.post { onResult(success) }
        }.start()
    }
}
