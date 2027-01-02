package com.teddy.bpositive.data

import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Account-scoped personal diary storage. Never log payloads: they may contain
 * sensitive wellbeing, religious routine, finance and device-usage information.
 */
object MyLifeRepository {
    data class Entry(
        val date: String,
        val stage: String,
        val payload: JSONObject,
        val updatedAt: String?
    )

    data class Result<T>(val success: Boolean, val data: T? = null, val message: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
    private val main = Handler(Looper.getMainLooper())
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun loadMonth(session: SupabaseSessionManager.Session, month: String, callback: (Result<List<Entry>>) -> Unit) {
        if (!month.matches(Regex("2027-(0[1-9]|1[0-2])"))) {
            callback(Result(false, message = "Choose a month in 2027."))
            return
        }
        val start = "${month}-01"
        val end = "${nextMonth(month)}-01"
        loadRange(session, start, end, callback)
    }

    fun loadYear(session: SupabaseSessionManager.Session, callback: (Result<List<Entry>>) -> Unit) {
        loadRange(session, "2027-01-01", "2028-01-01", callback)
    }

    private fun loadRange(
        session: SupabaseSessionManager.Session,
        startDate: String,
        endDateExclusive: String,
        callback: (Result<List<Entry>>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            callback(Result(false, message = "Please sign in again."))
            return
        }
        val path = "/rest/v1/daily_life_entries?user_id=eq.$userId&entry_date=gte.$startDate&entry_date=lt.$endDateExclusive&select=entry_date,stage,payload,updated_at&order=entry_date.desc"
        requestAsync(session, "GET", path, null) { response ->
            if (response.first) {
                try {
                    val array = JSONArray(response.second)
                    val entries = (0 until array.length()).map { index ->
                        val item = array.getJSONObject(index)
                        Entry(
                            item.getString("entry_date"),
                            item.optString("stage", "draft"),
                            item.optJSONObject("payload") ?: JSONObject(),
                            item.optString("updated_at").takeIf { it.isNotBlank() }
                        )
                    }
                    callback(Result(true, entries, "Loaded"))
                } catch (_: Exception) {
                    callback(Result(false, message = "Could not read your saved history."))
                }
            } else callback(Result(false, message = response.second))
        }
    }

    fun save(
        session: SupabaseSessionManager.Session,
        date: String,
        stage: String,
        payload: JSONObject,
        callback: (Result<Entry>) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            callback(Result(false, message = "Please sign in again."))
            return
        }
        val body = JSONObject()
            .put("user_id", userId)
            .put("entry_date", date)
            .put("stage", stage)
            .put("payload", payload)
        requestAsync(
            session, "POST",
            "/rest/v1/daily_life_entries?on_conflict=user_id,entry_date",
            body,
            extraPrefer = "resolution=merge-duplicates,return=representation"
        ) { response ->
            if (response.first) {
                try {
                    val item = JSONArray(response.second).getJSONObject(0)
                    callback(Result(true, Entry(item.getString("entry_date"), item.getString("stage"),
                        item.optJSONObject("payload") ?: JSONObject(), item.optString("updated_at")), "Saved"))
                } catch (_: Exception) {
                    callback(Result(false, message = "Saved, but the server response could not be read. Refresh history to confirm."))
                }
            } else callback(Result(false, message = response.second))
        }
    }

    private fun requestAsync(
        session: SupabaseSessionManager.Session,
        method: String,
        path: String,
        payload: JSONObject?,
        extraPrefer: String? = null,
        allowSessionRefresh: Boolean = true,
        callback: (Pair<Boolean, String>) -> Unit
    ) {
        Thread {
            val requestBody = payload?.toString()?.toRequestBody(jsonType)
            val builder = Request.Builder()
                .url(SupabaseConfig.BASE_URL + path)
                .header("apikey", SupabaseConfig.API_KEY)
                .header("Authorization", "Bearer ${session.accessToken}")
                .header("Accept", "application/json")
            if (extraPrefer != null) builder.header("Prefer", extraPrefer)
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(requestBody ?: "{}".toRequestBody(jsonType))
                else -> builder.method(method, requestBody)
            }
            val result = try {
                client.newCall(builder.build()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) true to body
                    else false to when (response.code) {
                        401 -> "SESSION_EXPIRED"
                        403 -> "Access denied. Your personal record was not changed."
                        else -> "Could not sync your record (HTTP ${response.code}). Please try again."
                    }
                }
            } catch (_: Exception) {
                false to "Network error. Your changes are not confirmed as saved; please retry."
            }
            if (!result.first && result.second == "SESSION_EXPIRED" && allowSessionRefresh) {
                SupabaseSessionManager.refreshAfterUnauthorized(session) { refreshed ->
                    val latest = refreshed.session
                    if (refreshed.success && latest != null && latest.userId == session.userId) {
                        requestAsync(latest, method, path, payload, extraPrefer, false, callback)
                    } else {
                        callback(false to "Your session expired. Please sign in again.")
                    }
                }
            } else {
                val safeResult = if (result.second == "SESSION_EXPIRED") {
                    false to "Your session expired. Please sign in again."
                } else result
                main.post { callback(safeResult) }
            }
        }.start()
    }

    private fun nextMonth(month: String): String {
        val parts = month.split("-")
        val year = parts[0].toInt()
        val number = parts[1].toInt()
        return if (number == 12) "${year + 1}-01" else "$year-${(number + 1).toString().padStart(2, '0')}"
    }
}
