package com.teddy.bpositive.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.teddy.bpositive.data.UserSearchApi

/** Tells the UI that this process was recreated, so restored screens should be dropped. */
object NavigationColdStart {
    private var launched = false
    @Volatile var pending = false

    fun onActivityCreated(hasSavedState: Boolean) {
        // Rotation keeps the same process, so it keeps the current screen.
        if (!launched && hasSavedState) pending = true
        launched = true
    }
}

/**
 * Small, account-scoped checkpoint for the last visible app route.
 *
 * This deliberately stores navigation identifiers and public peer metadata only.
 * It must never contain note/editor plaintext, Vault unlock state, or credentials.
 */
object AppNavigationStateStore {
    data class Snapshot(
        val selectedTab: String = "Home",
        val tabBackStack: List<String> = emptyList(),
        val showUserSearch: Boolean = false,
        val showChatScreen: Boolean = false,
        val activeConversationId: String? = null,
        val activeChatProfile: UserSearchApi.PublicProfile? = null,
        val activeMessageId: String? = null,
        val showNotesFeature: Boolean = false,
        val openedNoteId: Long? = null,
        val showTrash: Boolean = false,
        val showConflicts: Boolean = false
    )

    private const val PREFS_PREFIX = "teddy_navigation_state_"
    private val allowedTabs = setOf("Home", "Messages", "Inbox", "Profile", "Settings", "Admin", "Trash")

    fun load(context: Context, userId: String): Snapshot {
        if (userId.isBlank()) return Snapshot()
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_PREFIX + userId, Context.MODE_PRIVATE)
            .getString("checkpoint", null) ?: return Snapshot()
        return runCatching {
            val json = JSONObject(raw)
            val tab = json.optString("selectedTab", "Home").takeIf { it in allowedTabs } ?: "Home"
            val stack = json.optJSONArray("tabBackStack").toStringList()
                .filter { it in allowedTabs }.takeLast(12)
            val profileJson = json.optJSONObject("activeChatProfile")
            val profile = profileJson?.let {
                UserSearchApi.PublicProfile(
                    id = it.optString("id"),
                    fullName = it.optString("fullName"),
                    username = it.optString("username"),
                    bio = it.optString("bio"),
                    avatarUrl = it.optNullable("avatarUrl"),
                    coverUrl = it.optNullable("coverUrl"),
                    websiteUrl = it.optNullable("websiteUrl"),
                    instagramUrl = it.optNullable("instagramUrl"),
                    facebookUrl = it.optNullable("facebookUrl"),
                    githubUrl = it.optNullable("githubUrl")
                )
            }?.takeIf { it.id.isNotBlank() }
            val conversationId = json.optNullable("activeConversationId")
            val restoreChat = json.optBoolean("showChatScreen") &&
                !conversationId.isNullOrBlank() && profile != null
            Snapshot(
                selectedTab = tab,
                tabBackStack = stack,
                showUserSearch = json.optBoolean("showUserSearch"),
                showChatScreen = restoreChat,
                activeConversationId = conversationId,
                activeChatProfile = profile,
                activeMessageId = json.optNullable("activeMessageId"),
                showNotesFeature = json.optBoolean("showNotesFeature"),
                // Note-detail routes are not restored: a protected note may have been open.
                openedNoteId = null,
                showTrash = json.optBoolean("showTrash"),
                showConflicts = json.optBoolean("showConflicts")
            )
        }.getOrDefault(Snapshot())
    }

    fun save(
        context: Context,
        userId: String,
        selectedTab: String,
        tabBackStack: List<String>,
        showUserSearch: Boolean,
        showChatScreen: Boolean,
        activeConversationId: String?,
        activeChatProfile: UserSearchApi.PublicProfile?,
        activeMessageId: String?,
        showNotesFeature: Boolean,
        openedNoteId: Long?,
        showTrash: Boolean,
        showConflicts: Boolean
    ) {
        if (userId.isBlank()) return
        val profile = activeChatProfile?.let {
            JSONObject()
                .put("id", it.id)
                .put("fullName", it.fullName)
                .put("username", it.username)
                .put("bio", it.bio)
                .put("avatarUrl", it.avatarUrl)
                .put("coverUrl", it.coverUrl)
                .put("websiteUrl", it.websiteUrl)
                .put("instagramUrl", it.instagramUrl)
                .put("facebookUrl", it.facebookUrl)
                .put("githubUrl", it.githubUrl)
        }
        val stack = JSONArray().apply { tabBackStack.takeLast(12).forEach { put(it) } }
        val json = JSONObject()
            .put("selectedTab", selectedTab.takeIf { it in allowedTabs } ?: "Home")
            .put("tabBackStack", stack)
            .put("showUserSearch", showUserSearch)
            .put("showChatScreen", showChatScreen && !activeConversationId.isNullOrBlank() && profile != null)
            .put("activeConversationId", activeConversationId)
            .put("activeChatProfile", profile)
            .put("activeMessageId", activeMessageId)
            .put("showNotesFeature", showNotesFeature)
            .put("openedNoteId", openedNoteId ?: 0L)
            .put("showTrash", showTrash)
            .put("showConflicts", showConflicts)
        context.applicationContext
            .getSharedPreferences(PREFS_PREFIX + userId, Context.MODE_PRIVATE)
            .edit().putString("checkpoint", json.toString()).commit()
    }

    fun clear(context: Context, userId: String) {
        if (userId.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_PREFIX + userId, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { index -> optString(index) }
    }

    private fun JSONObject.optNullable(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }
}
