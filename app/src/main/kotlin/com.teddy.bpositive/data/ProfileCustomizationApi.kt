package com.teddy.bpositive.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

object ProfileCustomizationApi {
    private val client = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class Customization(
        val coverUrl: String = "",
        val websiteUrl: String = "",
        val instagramUrl: String = "",
        val facebookUrl: String = "",
        val githubUrl: String = "",
        val isDiscoverable: Boolean = true,
        val showBio: Boolean = true,
        val showSocialLinks: Boolean = true,
        val themeAccent: String = "emerald"
    )

    data class Result(
        val success: Boolean,
        val data: Customization = Customization(),
        val message: String
    )

    fun fetch(context: Context, session: SupabaseSessionManager.Session, onResult: (Result) -> Unit) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(Result(false, message = "User ID is missing from the session."))
            return
        }
        SupabaseSessionManager.load(context.applicationContext)
        Thread {
            val result = try {
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/rest/v1/profile_customizations?select=cover_url,website_url,instagram_url,facebook_url,github_url,is_discoverable,show_bio,show_social_links,theme_accent&user_id=eq.$userId&limit=1")
                    .header("apikey", SupabaseConfig.API_KEY)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("Accept", "application/json")
                    .get().build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                        Result(false, message = message.ifBlank { "Could not load profile customization (HTTP ${response.code})." })
                    } else {
                        val array = JSONArray(body)
                        Result(true, if (array.length() == 0) Customization() else array.getJSONObject(0).toCustomization(),
                            "Profile customization loaded.")
                    }
                }
            } catch (error: Exception) {
                Result(false, message = "Connection unavailable. Check your internet connection and try again.")
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    fun save(
        context: Context,
        session: SupabaseSessionManager.Session,
        customization: Customization,
        onResult: (Result) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(Result(false, message = "User ID is missing from the session."))
            return
        }
        val clean = customization.copy(
            coverUrl = customization.coverUrl.trim(),
            websiteUrl = normalizeUrl(customization.websiteUrl),
            instagramUrl = normalizeUrl(customization.instagramUrl),
            facebookUrl = normalizeUrl(customization.facebookUrl),
            githubUrl = normalizeUrl(customization.githubUrl),
            themeAccent = customization.themeAccent.lowercase().takeIf {
                it in setOf("emerald", "ocean", "violet", "rose")
            } ?: "emerald"
        )
        val payload = JSONObject()
            .put("user_id", userId)
            .put("cover_url", clean.coverUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("website_url", clean.websiteUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("instagram_url", clean.instagramUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("facebook_url", clean.facebookUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("github_url", clean.githubUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("is_discoverable", clean.isDiscoverable)
            .put("show_bio", clean.showBio)
            .put("show_social_links", clean.showSocialLinks)
            .put("theme_accent", clean.themeAccent)
            .put("updated_at", Instant.now().toString())

        SupabaseSessionManager.load(context.applicationContext)
        Thread {
            val result = try {
                val request = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}/rest/v1/profile_customizations?on_conflict=user_id&select=cover_url,website_url,instagram_url,facebook_url,github_url,is_discoverable,show_bio,show_social_links,theme_accent")
                    .header("apikey", SupabaseConfig.API_KEY)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("Accept", "application/json")
                    .header("Prefer", "resolution=merge-duplicates,return=representation")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                        Result(false, clean, message.ifBlank { "Could not save profile customization (HTTP ${response.code})." })
                    } else {
                        val array = JSONArray(body)
                        Result(true, if (array.length() == 0) clean else array.getJSONObject(0).toCustomization(),
                            "Profile customization saved.")
                    }
                }
            } catch (error: Exception) {
                Result(false, clean, "Connection unavailable. Check your internet connection and try again.")
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    private fun JSONObject.toCustomization() = Customization(
        coverUrl = nullableString("cover_url"),
        websiteUrl = nullableString("website_url"),
        instagramUrl = nullableString("instagram_url"),
        facebookUrl = nullableString("facebook_url"),
        githubUrl = nullableString("github_url"),
        isDiscoverable = optBoolean("is_discoverable", true),
        showBio = optBoolean("show_bio", true),
        showSocialLinks = optBoolean("show_social_links", true),
        themeAccent = optString("theme_accent").ifBlank { "emerald" }
    )

    private fun JSONObject.nullableString(key: String): String =
        optString(key).takeUnless { it.isBlank() || it == "null" }.orEmpty()

    private fun normalizeUrl(value: String): String {
        val clean = value.trim()
        if (clean.isBlank()) return ""
        return clean.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }.orEmpty()
    }
}
