package com.teddy.bpositive.messaging.domain

/** Case-insensitive matching against the fields available in a chat-list summary. */
object ConversationSearch {
    fun matches(
        query: String,
        displayName: String,
        username: String?,
        lastMessageBody: String?
    ): Boolean {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isEmpty()) return true

        return listOfNotNull(displayName, username, lastMessageBody)
            .any { field -> field.contains(normalizedQuery, ignoreCase = true) }
    }
}
