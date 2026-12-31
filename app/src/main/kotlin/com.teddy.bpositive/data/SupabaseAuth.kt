package com.teddy.bpositive.data

import android.net.Uri
import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Supabase Authentication API for email/password and Google ID-token sign-in.
 *
 * This class only performs network requests. It does not store credentials
 * or change the app UI; session persistence will be added separately.
 */
object SupabaseAuth {

    const val EMAIL_VERIFICATION_REDIRECT_URL = "https://teddy-website.pages.dev/auth-callback"

    private val client = OkHttpClient()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class AuthResult(
        val success: Boolean,
        val message: String,
        val accessToken: String? = null,
        val refreshToken: String? = null,
        val userId: String? = null,
        val email: String? = null
    )

    fun signUp(
        email: String,
        password: String,
        onResult: (AuthResult) -> Unit
    ) {
        val payload = JSONObject()
            .put("email", email.trim())
            .put("password", password)

        executeAuthRequest(
            path = "/auth/v1/signup?redirect_to=${Uri.encode(EMAIL_VERIFICATION_REDIRECT_URL)}",
            payload = payload,
            onResult = onResult
        )
    }

    /**
     * Validates the access token returned after Supabase redirects from an email
     * confirmation link. The token is checked against Auth before success is shown.
     */
    fun verifyEmailCallback(
        accessToken: String,
        onResult: (AuthResult) -> Unit
    ) {
        Thread {
            val request = Request.Builder()
                .url("\u0024{SupabaseConfig.BASE_URL}/auth/v1/user")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer \u0024accessToken")
                .get()
                .build()

            val result = try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val user = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                    if (response.isSuccessful) {
                        val confirmedAt = user.optString("email_confirmed_at")
                            .ifBlank { user.optString("confirmed_at") }
                        if (confirmedAt.isNotBlank() && confirmedAt != "null") {
                            AuthResult(
                                success = true,
                                message = "Email verified successfully. Please sign in.",
                                userId = user.optStringOrNull("id"),
                                email = user.optStringOrNull("email")
                            )
                        } else {
                            AuthResult(false, "The email address is not confirmed yet.")
                        }
                    } else {
                        AuthResult(false, extractErrorMessage(body, response.code))
                    }
                }
            } catch (e: Exception) {
                val detail = e.message ?: "Network error"
                AuthResult(false, "Could not verify the email confirmation: $detail")
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    /**
     * Verifies a Supabase email confirmation token hash using the Auth verify endpoint.
     * This supports confirmation links that deliver token_hash instead of session tokens.
     */
    fun verifyEmailTokenHash(
        tokenHash: String,
        type: String,
        onResult: (AuthResult) -> Unit
    ) {
        val payload = JSONObject()
            .put("token_hash", tokenHash)
            .put("type", type)

        Thread {
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/auth/v1/verify")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            val result = try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                    if (response.isSuccessful) {
                        val user = json.optJSONObject("user")
                        AuthResult(
                            success = true,
                            message = "Email verified successfully. Please sign in.",
                            accessToken = json.optStringOrNull("access_token"),
                            refreshToken = json.optStringOrNull("refresh_token"),
                            userId = user?.optStringOrNull("id"),
                            email = user?.optStringOrNull("email")
                        )
                    } else {
                        AuthResult(false, extractErrorMessage(body, response.code))
                    }
                }
            } catch (e: Exception) {
                AuthResult(false, "Could not verify the email confirmation: ${e.message ?: "Network error"}")
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    /**
     * Exchanges a Google-issued ID token for a Supabase Auth session.
     * The nonce is generated per sign-in and bound to the Credential Manager request.
     */
    fun signInWithGoogleIdToken(
        idToken: String,
        nonce: String,
        onResult: (AuthResult) -> Unit
    ) {
        val payload = JSONObject()
            .put("provider", "google")
            .put("id_token", idToken)
            .put("nonce", nonce)

        executeAuthRequest(
            path = "/auth/v1/token?grant_type=id_token",
            payload = payload,
            onResult = onResult
        )
    }

    fun signIn(
        email: String,
        password: String,
        onResult: (AuthResult) -> Unit
    ) {
        val payload = JSONObject()
            .put("email", email.trim())
            .put("password", password)

        executeAuthRequest(
            path = "/auth/v1/token?grant_type=password",
            payload = payload,
            onResult = onResult
        )
    }

    fun refreshSession(
        refreshToken: String,
        onResult: (AuthResult) -> Unit
    ) {
        val payload = JSONObject()
            .put("refresh_token", refreshToken)

        executeAuthRequest(
            path = "/auth/v1/token?grant_type=refresh_token",
            payload = payload,
            onResult = onResult
        )
    }

    fun signOut(
        accessToken: String,
        onResult: (AuthResult) -> Unit
    ) {
        Thread {
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}/auth/v1/logout")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Authorization", "Bearer $accessToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            val result = try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        AuthResult(success = true, message = "Signed out successfully.")
                    } else {
                        AuthResult(
                            success = false,
                            message = extractErrorMessage(body, response.code)
                        )
                    }
                }
            } catch (e: Exception) {
                AuthResult(success = false, message = "Connection unavailable. Check your internet connection and try again.")
            }

            mainHandler.post { onResult(result) }
        }.start()
    }

    private fun executeAuthRequest(
        path: String,
        payload: JSONObject,
        onResult: (AuthResult) -> Unit
    ) {
        Thread {
            val request = Request.Builder()
                .url("${SupabaseConfig.BASE_URL}$path")
                .addHeader("apikey", SupabaseConfig.API_KEY)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            val result = try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val json = try {
                        JSONObject(body)
                    } catch (_: Exception) {
                        JSONObject()
                    }

                    if (response.isSuccessful) {
                        val user = json.optJSONObject("user")
                        val session = json.optJSONObject("session")
                        AuthResult(
                            success = true,
                            message = if (json.has("access_token") || session?.has("access_token") == true) {
                                "Authentication successful."
                            } else {
                                "Request accepted. Check your email if confirmation is required."
                            },
                            accessToken = json.optStringOrNull("access_token")
                                ?: session?.optStringOrNull("access_token"),
                            refreshToken = json.optStringOrNull("refresh_token")
                                ?: session?.optStringOrNull("refresh_token"),
                            userId = user?.optStringOrNull("id"),
                            email = user?.optStringOrNull("email")
                        )
                    } else {
                        AuthResult(
                            success = false,
                            message = extractErrorMessage(body, response.code)
                        )
                    }
                }
            } catch (e: Exception) {
                AuthResult(success = false, message = "Connection unavailable. Check your internet connection and try again.")
            }

            mainHandler.post { onResult(result) }
        }.start()
    }

    private fun extractErrorMessage(body: String, statusCode: Int): String {
        val json = try {
            JSONObject(body)
        } catch (_: Exception) {
            JSONObject()
        }

        return json.optString("msg").takeIf { it.isNotBlank() }
            ?: json.optString("message").takeIf { it.isNotBlank() }
            ?: json.optString("error_description").takeIf { it.isNotBlank() }
            ?: "Authentication failed. HTTP $statusCode"
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }
}
