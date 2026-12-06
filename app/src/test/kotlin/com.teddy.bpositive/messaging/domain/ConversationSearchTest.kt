package com.teddy.bpositive.messaging.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationSearchTest {
    @Test
    fun blankQueryKeepsEveryConversationVisible() {
        assertTrue(ConversationSearch.matches("", "Teddy", "teddy_user", "Hello"))
        assertTrue(ConversationSearch.matches("   ", "Alex", null, null))
    }

    @Test
    fun displayNameSearchIsCaseInsensitive() {
        assertTrue(ConversationSearch.matches("TED", "Teddy Bear", null, null))
    }

    @Test
    fun usernameSearchFindsConversation() {
        assertTrue(ConversationSearch.matches("bluefox", "Alex", "bluefox", null))
    }

    @Test
    fun latestMessagePreviewSearchFindsConversation() {
        assertTrue(ConversationSearch.matches("meeting", "Alex", "alex", "Team meeting at 5"))
    }

    @Test
    fun unrelatedQueryDoesNotMatch() {
        assertFalse(ConversationSearch.matches("missing", "Alex", "alex", "Hello there"))
    }

    @Test
    fun clearingQueryRestoresPreviouslyFilteredConversation() {
        assertFalse(ConversationSearch.matches("missing", "Alex", "alex", "Hello there"))
        assertTrue(ConversationSearch.matches("", "Alex", "alex", "Hello there"))
    }
}
