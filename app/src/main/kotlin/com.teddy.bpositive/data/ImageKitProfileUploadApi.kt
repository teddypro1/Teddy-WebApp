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
 * Uploads a profile image to ImageKit using short-lived authentication
 * parameters issued by the authenticated Supabase Edge Function.
 *
 * The ImageKit private key is never present in this Android client.
 */
object ImageKitProfileUploadApi {
    private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    private const val AUTH_FUNCTION = "/functions/v1/imagekit-profile-upload-auth"
    private const val IMAGEKIT_UPLOAD_URL = "https://upload.imagekit.io/api/v1/files/upload"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class UploadResult(
        val success: Boolean,
        val url: String? = null,
        val fileId: String? = null,
        val message: String
    )

    fun upload(
        context: Context,
        session: SupabaseSessionManager.Session,
        imageUri: Uri,
        onResult: (UploadResult) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(UploadResult(false, message = "User ID is missing from the session."))
            return
        }

        Thread {
            val result = try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(imageUri)?.lowercase()
                val extension = when (mimeType) {
                    "image/jpeg", "image/jpg" -> "jpg"
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> throw IllegalArgumentException("Choose a JPEG, PNG, or WebP image.")
                }
                val bytes = resolver.openInputStream(imageUri)?.use { readLimited(it) }
                    ?: throw IllegalStateException("Could not read the selected image.")
                if (bytes.isEmpty()) throw IllegalArgumentException("The selected image is empty.")

                val authRequest = Request.Builder()
                    .url(SupabaseConfig.BASE_URL + AUTH_FUNCTION)
                    .header("apikey", SupabaseConfig.API_KEY)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("Content-Type", "application/json")
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                val authPayload = client.newCall(authRequest).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException(
                            try { JSONObject(body).optString("error").ifBlank { "Upload authorization failed (HTTP ${response.code})." } }
                            catch (_: Exception) { "Upload authorization failed (HTTP ${response.code})." }
                        )
                    }
                    JSONObject(body)
                }

                val token = authPayload.optString("token")
                val signature = authPayload.optString("signature")
                val publicKey = authPayload.optString("publicKey")
                val expire = authPayload.optLong("expire")
                if (token.isBlank() || signature.isBlank() || publicKey.isBlank() || expire <= 0L) {
                    throw IllegalStateException("Upload authorization response was incomplete.")
                }

                val fileName = "avatar_${userId}_${System.currentTimeMillis()}.$extension"
                val fileBody = bytes.toRequestBody((mimeType ?: "application/octet-stream").toMediaType())
                val uploadBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", fileName, fileBody)
                    .addFormDataPart("fileName", fileName)
                    .addFormDataPart("publicKey", publicKey)
                    .addFormDataPart("token", token)
                    .addFormDataPart("signature", signature)
                    .addFormDataPart("expire", expire.toString())
                    .addFormDataPart("folder", "/profiles/$userId")
                    .addFormDataPart("useUniqueFileName", "true")
                    .addFormDataPart("overwriteFile", "false")
                    .addFormDataPart("isPrivateFile", "false")
                    .addFormDataPart("tags", "profile-avatar")
                    .build()

                val uploadRequest = Request.Builder()
                    .url(IMAGEKIT_UPLOAD_URL)
                    .post(uploadBody)
                    .build()

                client.newCall(uploadRequest).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = try { JSONObject(body).optString("message") } catch (_: Exception) { "" }
                        throw IllegalStateException(message.ifBlank { "ImageKit upload failed (HTTP ${response.code})." })
                    }
                    val json = JSONObject(body)
                    val url = json.optString("url")
                    if (!url.startsWith("https://ik.imagekit.io/")) {
                        throw IllegalStateException("ImageKit returned an invalid image URL.")
                    }
                    UploadResult(
                        success = true,
                        url = url,
                        fileId = json.optString("fileId").takeIf { it.isNotBlank() },
                        message = "Profile picture uploaded."
                    )
                }
            } catch (error: Exception) {
                UploadResult(false, message = error.message ?: "Unknown upload error.")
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
                throw IllegalArgumentException("Profile pictures must be 5 MB or smaller.")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
