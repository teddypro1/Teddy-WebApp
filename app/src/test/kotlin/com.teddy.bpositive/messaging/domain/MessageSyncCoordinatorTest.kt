package com.teddy.bpositive.messaging.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSyncCoordinatorTest {
    @Test
    fun duplicateAcquisitionForSameAccountAndMessageIsRejected() {
        assertTrue(MessageSyncCoordinator.tryAcquire("account-a", "message-1"))
        assertFalse(MessageSyncCoordinator.tryAcquire("account-a", "message-1"))
        MessageSyncCoordinator.release("account-a", "message-1")
        assertTrue(MessageSyncCoordinator.tryAcquire("account-a", "message-1"))
        MessageSyncCoordinator.release("account-a", "message-1")
    }

    @Test
    fun sameClientMessageIdCanBeSyncedIndependentlyAcrossAccounts() {
        assertTrue(MessageSyncCoordinator.tryAcquire("account-a", "same-id"))
        assertTrue(MessageSyncCoordinator.tryAcquire("account-b", "same-id"))
        MessageSyncCoordinator.release("account-a", "same-id")
        MessageSyncCoordinator.release("account-b", "same-id")
    }

    @Test
    fun successfulResponseRequiresCanonicalServerIdToAcknowledge() {
        assertEquals(MessageSyncAction.ACKNOWLEDGE, MessageSyncCoordinator.nextAction(true, "server-id", false))
        assertEquals(MessageSyncAction.CONTINUE, MessageSyncCoordinator.nextAction(true, null, false))
    }

    @Test
    fun retryableFailurePausesQueueButPermanentFailureDoesNot() {
        assertEquals(MessageSyncAction.PAUSE_AND_RETRY, MessageSyncCoordinator.nextAction(false, null, true))
        assertEquals(MessageSyncAction.CONTINUE, MessageSyncCoordinator.nextAction(false, null, false))
    }
}
