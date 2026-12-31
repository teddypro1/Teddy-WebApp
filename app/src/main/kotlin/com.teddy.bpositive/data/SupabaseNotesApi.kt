package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * REST API for the authenticated user's notes.
 *
 * RLS remains the security boundary. Every request uses the user's access
 * token and scopes records to the authenticated user.
 */
object SupabaseNotesApi {

    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    data class CloudNote(
        val id: Long,
        val userId: String,
        val clientId: String?,
        val title: String,
        val content: String,
        val isPinned: Boolean,
        val createdAt: String?,
        val updatedAt: String?,
        val deletedAt: String?
    )

    data class ApiResult<T>(
        val success: Boolean,
        val data: T? = null,
        val message: String
    )

    data class ConflictCopy(
        val id: String,
        val originalClientId: String,
        val title: String,
        val content: String,
        val isPinned: Boolean,
        val baseCloudUpdatedAt: String?,
        val observedCloudUpdatedAt: String?,
        val createdAt: String?
    )

    fun fetchNotes(
        session: SupabaseSessionManager.Session,
        onResult: (ApiResult<List<CloudNote>>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }

        execute(
            method = "GET",
            path = "/rest/v1/notes?select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at&user_id=eq.$userId&order=updated_at.desc",
            session = session,
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            (0 until array.length()).map { index ->
                array.getJSONObject(index).toCloudNote()
            }
        }
    }

    /**
     * Inserts a note or updates the existing row identified by
     * (user_id, client_id). Supplying deletedAt creates/updates a tombstone.
     *
     * This operation is idempotent, so retrying a pending sync will not
     * create duplicate cloud notes.
     */
    fun upsertNote(
        session: SupabaseSessionManager.Session,
        clientId: String,
        title: String,
        content: String,
        isPinned: Boolean,
        deletedAt: String? = null,
        onResult: (ApiResult<CloudNote?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }
        if (clientId.isBlank()) {
            onResult(ApiResult(false, message = "Client ID cannot be empty."))
            return
        }

        val payload = JSONObject()
            .put("user_id", userId)
            .put("client_id", clientId)
            .put("title", title.trim())
            .put("content", content)
            .put("is_pinned", isPinned)
            .put("deleted_at", deletedAt ?: JSONObject.NULL)

        execute(
            method = "POST",
            path = "/rest/v1/notes?on_conflict=user_id,client_id&select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at",
            session = session,
            body = payload.toString(),
            prefer = "resolution=merge-duplicates,return=representation",
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).toCloudNote()
        }
    }

    /** Fetches the current server version for one stable client note ID. */
    fun fetchNoteByClientId(
        session: SupabaseSessionManager.Session,
        clientId: String,
        onResult: (ApiResult<CloudNote?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank() || clientId.isBlank()) {
            onResult(ApiResult(false, message = "User ID or client ID is missing."))
            return
        }

        execute(
            method = "GET",
            path = "/rest/v1/notes?select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at&user_id=eq.$userId&client_id=eq.$clientId&limit=1",
            session = session,
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).toCloudNote()
        }
    }

    /**
     * Updates a note only when its server updated_at still matches the version
     * previously observed by this device. A successful empty response means
     * the version no longer matches and the caller must fetch the latest row.
     */
    fun updateNoteIfUnchanged(
        session: SupabaseSessionManager.Session,
        noteId: Long,
        expectedUpdatedAt: String,
        title: String,
        content: String,
        isPinned: Boolean,
        onResult: (ApiResult<CloudNote?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank() || expectedUpdatedAt.isBlank()) {
            onResult(ApiResult(false, message = "User ID or base cloud version is missing."))
            return
        }

        val encodedVersion = java.net.URLEncoder.encode(expectedUpdatedAt, "UTF-8")
        val payload = JSONObject()
            .put("title", title.trim())
            .put("content", content)
            .put("is_pinned", isPinned)
            .put("deleted_at", JSONObject.NULL)

        execute(
            method = "PATCH",
            path = "/rest/v1/notes?id=eq.$noteId&user_id=eq.$userId&updated_at=eq.$encodedVersion&select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at",
            session = session,
            body = payload.toString(),
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).toCloudNote()
        }
    }

    /** Stores the losing local version as a separate, recoverable cloud conflict. */
    fun createConflictCopy(
        session: SupabaseSessionManager.Session,
        originalClientId: String,
        title: String,
        content: String,
        isPinned: Boolean,
        baseCloudUpdatedAt: String?,
        observedCloudUpdatedAt: String?,
        onResult: (ApiResult<String?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank() || originalClientId.isBlank()) {
            onResult(ApiResult(false, message = "User ID or original note ID is missing."))
            return
        }

        val payload = JSONObject()
            .put("user_id", userId)
            .put("original_client_id", originalClientId)
            .put("title", title)
            .put("content", content)
            .put("is_pinned", isPinned)
            .put("base_cloud_updated_at", baseCloudUpdatedAt ?: JSONObject.NULL)
            .put("observed_cloud_updated_at", observedCloudUpdatedAt ?: JSONObject.NULL)

        execute(
            method = "POST",
            path = "/rest/v1/note_conflicts?select=id",
            session = session,
            body = payload.toString(),
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
        }
    }

    /** Fetches unresolved conflict copies belonging to the signed-in user. */
    fun fetchConflictCopies(
        session: SupabaseSessionManager.Session,
        onResult: (ApiResult<List<ConflictCopy>>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }

        execute(
            method = "GET",
            path = "/rest/v1/note_conflicts?select=id,original_client_id,title,content,is_pinned,base_cloud_updated_at,observed_cloud_updated_at,created_at&user_id=eq.$userId&resolved_at=is.null&order=created_at.desc",
            session = session,
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                ConflictCopy(
                    id = item.getString("id"),
                    originalClientId = item.getString("original_client_id"),
                    title = item.getString("title"),
                    content = item.getString("content"),
                    isPinned = item.optBoolean("is_pinned", false),
                    baseCloudUpdatedAt = item.optNullableString("base_cloud_updated_at"),
                    observedCloudUpdatedAt = item.optNullableString("observed_cloud_updated_at"),
                    createdAt = item.optNullableString("created_at")
                )
            }
        }
    }

    /** Marks a conflict copy as resolved without deleting its audit record. */
    fun resolveConflictCopy(
        session: SupabaseSessionManager.Session,
        conflictId: String,
        onResult: (ApiResult<Boolean>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank() || conflictId.isBlank()) {
            onResult(ApiResult(false, message = "User ID or conflict ID is missing."))
            return
        }

        val payload = JSONObject().put("resolved_at", java.time.Instant.now().toString())
        execute(
            method = "PATCH",
            path = "/rest/v1/note_conflicts?id=eq.${java.net.URLEncoder.encode(conflictId, "UTF-8")}&user_id=eq.$userId&select=id",
            session = session,
            body = payload.toString(),
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            JSONArray(body).length() > 0
        }
    }

    fun createNote(
        session: SupabaseSessionManager.Session,
        clientId: String,
        title: String,
        content: String,
        isPinned: Boolean = false,
        onResult: (ApiResult<CloudNote?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }
        if (clientId.isBlank()) {
            onResult(ApiResult(false, message = "Client ID cannot be empty."))
            return
        }

        val payload = JSONObject()
            .put("user_id", userId)
            .put("client_id", clientId)
            .put("title", title.trim())
            .put("content", content.trim())
            .put("is_pinned", isPinned)

        execute(
            method = "POST",
            path = "/rest/v1/notes?select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at",
            session = session,
            body = payload.toString(),
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).toCloudNote()
        }
    }

    fun updateNote(
        session: SupabaseSessionManager.Session,
        noteId: Long,
        title: String,
        content: String,
        isPinned: Boolean,
        onResult: (ApiResult<CloudNote?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }

        val payload = JSONObject()
            .put("title", title.trim())
            .put("content", content.trim())
            .put("is_pinned", isPinned)
            .put("deleted_at", JSONObject.NULL)

        execute(
            method = "PATCH",
            path = "/rest/v1/notes?id=eq.$noteId&user_id=eq.$userId&select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at",
            session = session,
            body = payload.toString(),
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).toCloudNote()
        }
    }

    /**
     * Soft-deletes a note. The tombstone is retained for cross-device sync.
     */
    fun deleteNote(
        session: SupabaseSessionManager.Session,
        noteId: Long,
        onResult: (ApiResult<CloudNote?>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }

        val payload = JSONObject().put("deleted_at", "now()")
        // PostgREST expects a timestamp value, so send an ISO-8601 UTC timestamp.
        val deletedAt = java.time.Instant.now().toString()
        payload.put("deleted_at", deletedAt)

        execute(
            method = "PATCH",
            path = "/rest/v1/notes?id=eq.$noteId&user_id=eq.$userId&select=id,user_id,client_id,title,content,is_pinned,created_at,updated_at,deleted_at",
            session = session,
            body = payload.toString(),
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            val array = JSONArray(body)
            if (array.length() == 0) null else array.getJSONObject(0).toCloudNote()
        }
    }

    /**
     * Permanently removes a note row. Supabase RLS must allow DELETE for its owner.
     */
    fun permanentlyDeleteNote(
        session: SupabaseSessionManager.Session,
        noteId: Long,
        onResult: (ApiResult<Boolean>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onResult(ApiResult(false, message = "User ID is missing from the session."))
            return
        }

        execute(
            method = "DELETE",
            path = "/rest/v1/notes?id=eq.$noteId&user_id=eq.$userId&select=id",
            session = session,
            prefer = "return=representation",
            onResult = onResult
        ) { body ->
            JSONArray(body).length() > 0
        }
    }

    private fun <T> execute(
        method: String,
        path: String,
        session: SupabaseSessionManager.Session,
        body: String? = null,
        prefer: String? = null,
        onResult: (ApiResult<T>) -> Unit,
        parse: (String) -> T
    ) {
        fun send(activeSession: SupabaseSessionManager.Session, retried: Boolean) {
            Thread {
                val requestBody = body?.toRequestBody(jsonMediaType)
                val builder = Request.Builder()
                    .url("${SupabaseConfig.BASE_URL}$path")
                    .addHeader("apikey", SupabaseConfig.API_KEY)
                    .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                    .addHeader("Accept", "application/json")

                if (prefer != null) builder.addHeader("Prefer", prefer)

                when (method) {
                    "GET" -> builder.get()
                    "POST" -> builder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
                    "PATCH" -> builder.patch(requestBody ?: "{}".toRequestBody(jsonMediaType))
                    "DELETE" -> builder.delete()
                    else -> throw IllegalArgumentException("Unsupported HTTP method: $method")
                }

                val result = try {
                    client.newCall(builder.build()).execute().use { response ->
                        val responseText = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            try {
                                ApiResult(true, parse(responseText), "HTTP ${response.code}")
                            } catch (e: Exception) {
                                ApiResult<T>(false, message = "Could not parse server response: ${e.message ?: "Unknown error"}")
                            }
                        } else {
                            ApiResult<T>(false, message = extractError(responseText, response.code))
                        }
                    }
                } catch (e: Exception) {
                    ApiResult<T>(false, message = "Connection unavailable. Check your internet connection and try again.")
                }

                val tokenExpired = result.message.contains("JWT expired", true) ||
                    result.message.contains("token is expired", true) ||
                    result.message.contains("invalid JWT", true)

                if (!retried && !result.success && tokenExpired) {
                    SupabaseSessionManager.refreshAfterUnauthorized(activeSession) { refreshResult ->
                        val refreshed = refreshResult.session
                        if (refreshResult.success && refreshed != null) {
                            send(refreshed, true)
                        } else {
                            onResult(ApiResult(false, message = "Session refresh failed: ${refreshResult.message}"))
                        }
                    }
                } else {
                    mainHandler.post { onResult(result) }
                }
            }.start()
        }

        send(session, false)
    }

    private fun extractError(body: String, statusCode: Int): String {
        val json = try {
            JSONObject(body)
        } catch (_: Exception) {
            JSONObject()
        }
        return json.optString("message").takeIf { it.isNotBlank() }
            ?: json.optString("details").takeIf { it.isNotBlank() }
            ?: json.optString("hint").takeIf { it.isNotBlank() }
            ?: "Supabase request failed. HTTP $statusCode"
    }

    private fun JSONObject.optNullableString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    private fun JSONObject.toCloudNote() = CloudNote(
        id = getLong("id"),
        userId = getString("user_id"),
        clientId = optNullableString("client_id"),
        title = getString("title"),
        content = getString("content"),
        isPinned = optBoolean("is_pinned", false),
        createdAt = optNullableString("created_at"),
        updatedAt = optNullableString("updated_at"),
        deletedAt = optNullableString("deleted_at")
    )
}
