package com.teddy.bpositive.messaging.domain

/**
 * Process-local coordination policy for durable message synchronization.
 *
 * The account + client message identity is the idempotency boundary. Server-side
 * idempotency remains authoritative; this coordinator only prevents overlapping
 * local workers from submitting the same queued item concurrently.
 */
data class MessageSyncKey(
    val accountId: String,
    val clientMessageId: String
)

enum class MessageSyncAction {
    /** The server accepted the message and returned its canonical row ID. */
    ACKNOWLEDGE,

    /** A transient transport failure interrupted this pass; leave it queued for retry. */
    PAUSE_AND_RETRY,

    /** This item did not complete, but it must not block later queued messages. */
    CONTINUE
}

object MessageSyncCoordinator {
    private val inFlight = mutableSetOf<MessageSyncKey>()

    @Synchronized
    fun tryAcquire(accountId: String?, clientMessageId: String?): Boolean {
        if (accountId.isNullOrBlank() || clientMessageId.isNullOrBlank()) return false
        return inFlight.add(MessageSyncKey(accountId, clientMessageId))
    }

    @Synchronized
    fun release(accountId: String?, clientMessageId: String?) {
        if (accountId.isNullOrBlank() || clientMessageId.isNullOrBlank()) return
        inFlight.remove(MessageSyncKey(accountId, clientMessageId))
    }

    fun nextAction(
        success: Boolean,
        serverMessageId: String?,
        retryable: Boolean
    ): MessageSyncAction = when {
        success && !serverMessageId.isNullOrBlank() -> MessageSyncAction.ACKNOWLEDGE
        retryable -> MessageSyncAction.PAUSE_AND_RETRY
        else -> MessageSyncAction.CONTINUE
    }
}
