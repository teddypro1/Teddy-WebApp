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
        val message: String = "",
        val admin: UserSearchApi.PublicProfile? = null,
        val myName: String? = null
    )

    private const val PREFS = "teddy_chat_welcome"

    private fun parse(body: String): Result {
        val json = JSONObject(body)
        fun text(key: String) = json.optString(key).takeIf { it.isNotBlank() && it != "null" }
        val adminId = text("admin_user_id")
            ?: return Result(false, message = "The verified Admin identity is unavailable.")
        return Result(
            success = true,
            adminUserId = adminId,
            shouldShowSuggestion = json.optBoolean("should_show_suggestion", false),
            admin = UserSearchApi.PublicProfile(
                id = adminId,
                fullName = text("admin_name") ?: "Teddy Admin",
                username = text("admin_username").orEmpty(),
                bio = "Official Teddy support account",
                avatarUrl = text("admin_avatar_url")
            ),
            myName = text("my_name")
        )
    }

    /** Last server answer, so the welcome screen appears instantly and works offline. */
    fun cached(context: android.content.Context, userId: String?): Result? = runCatching {
        parse(context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getString(userId.orEmpty(), null) ?: return null)
    }.getOrNull()

    fun claimAdminContactSuggestion(
        context: android.content.Context,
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
                            val parsed = parse(body)
                            if (parsed.success) {
                                context.applicationContext
                                    .getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
                                    .edit().putString(session.userId, body).apply()
                            }
                            parsed
                        }
                    }
                } catch (error: Exception) {
                    Result(false, message = "Connection unavailable. Check your internet connection and try again.")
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
