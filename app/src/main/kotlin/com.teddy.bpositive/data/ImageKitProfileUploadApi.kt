package com.teddy.bpositive.data

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Profile media is uploaded through an authenticated Supabase Edge Function.
 * The function validates the actual image bytes and streams the asset to ImageKit
 * using the server-only private API key.
 */
object ImageKitProfileUploadApi {
    private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    private const val UPLOAD_FUNCTION = "/functions/v1/imagekit-profile-media-upload"
    private const val CLEANUP_FUNCTION = "/functions/v1/imagekit-profile-media-cleanup"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class UploadResult(
        val success: Boolean,
        val url: String? = null,
        val fileId: String? = null,
        val message: String
    )

    data class CleanupResult(
        val success: Boolean,
        val deletedCount: Int = 0,
        val message: String
    )

    fun upload(
        context: Context,
        session: SupabaseSessionManager.Session,
        imageUri: Uri,
        purpose: String,
        onResult: (UploadResult) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(UploadResult(false, message = "User ID is missing from the session."))
            return
        }
        if (purpose != "avatar" && purpose != "cover") {
            onResult(UploadResult(false, message = "Unsupported profile image type."))
            return
        }

        Thread {
            val result = try {
                val resolver = context.contentResolver
                val declaredMime = resolver.getType(imageUri)?.lowercase()
                val bytes = resolver.openInputStream(imageUri)?.use { readLimited(it) }
                    ?: throw IllegalStateException("Could not read the selected image.")
                if (bytes.isEmpty()) throw IllegalArgumentException("The selected image is empty.")
                val mimeType = detectImageMime(bytes)
                    ?: throw IllegalArgumentException("Only valid JPEG, PNG, or WebP images are accepted.")
                if (declaredMime != null && declaredMime !in setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "image/*")) {
                    throw IllegalArgumentException("Choose a JPEG, PNG, or WebP image.")
                }

                val extension = when (mimeType) {
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    else -> "webp"
                }
                val fileName = "${purpose}_${userId}_${System.currentTimeMillis()}.$extension"
                val fileBody = bytes.toRequestBody(mimeType.toMediaType())
                val uploadBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("purpose", purpose)
                    .addFormDataPart("file", fileName, fileBody)
                    .build()
                val request = Request.Builder()
                    .url(SupabaseConfig.BASE_URL + UPLOAD_FUNCTION)
                    .header("apikey", SupabaseConfig.API_KEY)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .post(uploadBody)
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = try { JSONObject(body).optString("error") } catch (_: Exception) { "" }
                        throw IllegalStateException(message.ifBlank { "Profile image upload failed (HTTP ${response.code})." })
                    }
                    val json = JSONObject(body)
                    val url = json.optString("url")
                    if (!url.startsWith("https://ik.imagekit.io/teddylab/")) {
                        throw IllegalStateException("Image service returned an unexpected URL.")
                    }
                    UploadResult(
                        success = true,
                        url = url,
                        fileId = json.optString("fileId").takeIf { it.isNotBlank() },
                        message = if (purpose == "cover") "Cover photo uploaded." else "Profile picture uploaded."
                    )
                }
            } catch (error: Exception) {
                UploadResult(false, message = error.message ?: "Unknown upload error.")
            } finally {
                if (imageUri.scheme == "file") {
                    try { imageUri.path?.let { java.io.File(it).delete() } } catch (_: Exception) { }
                }
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    fun cleanup(
        session: SupabaseSessionManager.Session,
        onResult: (CleanupResult) -> Unit
    ) {
        if (session.userId.isNullOrBlank()) {
            onResult(CleanupResult(false, message = "User ID is missing from the session."))
            return
        }
        Thread {
            val result = try {
                val request = Request.Builder()
                    .url(SupabaseConfig.BASE_URL + CLEANUP_FUNCTION)
                    .header("apikey", SupabaseConfig.API_KEY)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("Content-Type", "application/json")
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                    if (!response.isSuccessful) {
                        CleanupResult(false, message = json.optString("error").ifBlank {
                            "Image cleanup failed (HTTP ${response.code})."
                        })
                    } else {
                        CleanupResult(true, json.optInt("deletedCount"), "Old profile images cleaned.")
                    }
                }
            } catch (error: Exception) {
                CleanupResult(false, message = error.message ?: "Unknown cleanup error.")
            }
            mainHandler.post { onResult(result) }
        }.start()
    }

    private fun readLimited(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_IMAGE_BYTES) {
                throw IllegalArgumentException("Profile images must be 5 MB or smaller.")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun detectImageMime(bytes: ByteArray): String? {
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        if (bytes.size >= png.size && png.indices.all { bytes[it] == png[it] }) return "image/png"
        if (bytes.size >= 12 &&
            bytes.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()) &&
            bytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray())
        ) return "image/webp"
        return null
    }
}
