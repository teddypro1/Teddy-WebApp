package com.teddy.bpositive.messaging.domain

/**
 * Domain-level delivery state shared by the messaging data and presentation adapters.
 *
 * Keep this type free of Android, Compose, OkHttp and Supabase dependencies.
 */
enum class MessageDeliveryStatus {
    PENDING,
    SENT,
    DELIVERED,
    READ
}

/** Server-observed receipt counters for one message. */
data class MessageDeliverySnapshot(
    val status: MessageDeliveryStatus = MessageDeliveryStatus.PENDING,
    val recipientCount: Int = 0,
    val deliveredCount: Int = 0,
    val readCount: Int = 0
)

/** Facts that are allowed to advance a message's delivery state. */
sealed class MessageDeliveryEvent {
    object Enqueued : MessageDeliveryEvent()
    object ServerAccepted : MessageDeliveryEvent()

    data class ReceiptsObserved(
        val recipientCount: Int,
        val deliveredCount: Int,
        val readCount: Int
    ) : MessageDeliveryEvent()
}

/**
 * Pure reducer for message delivery state.
 *
 * Status is monotonic: delayed or out-of-order observations can never move a message
 * from READ/DELIVERED back to SENT/PENDING. Receipt counters are sanitized and a read
 * receipt also implies delivery. This reducer does not perform I/O or schedule work.
 */
object MessageDeliveryStateMachine {
    fun transition(
        current: MessageDeliverySnapshot,
        event: MessageDeliveryEvent
    ): MessageDeliverySnapshot {
        return when (event) {
            MessageDeliveryEvent.Enqueued -> current

            MessageDeliveryEvent.ServerAccepted -> current.copy(
                status = laterOf(current.status, MessageDeliveryStatus.SENT)
            )

            is MessageDeliveryEvent.ReceiptsObserved -> {
                val recipients = event.recipientCount.coerceAtLeast(0)
                val read = maxOf(current.readCount, event.readCount.coerceAtLeast(0))
                    .coerceAtMost(recipients)
                val delivered = maxOf(
                    current.deliveredCount,
                    event.deliveredCount.coerceAtLeast(0),
                    read
                ).coerceAtMost(recipients)

                val observedStatus = when {
                    recipients > 0 && read >= recipients -> MessageDeliveryStatus.READ
                    recipients > 0 && delivered >= recipients -> MessageDeliveryStatus.DELIVERED
                    else -> MessageDeliveryStatus.SENT
                }

                MessageDeliverySnapshot(
                    status = laterOf(current.status, observedStatus),
                    recipientCount = recipients,
                    deliveredCount = delivered,
                    readCount = read
                )
            }
        }
    }

    /** Converts a server receipt aggregate into the canonical domain state. */
    fun fromServerReceipts(
        recipientCount: Int,
        deliveredCount: Int,
        readCount: Int
    ): MessageDeliverySnapshot = transition(
        current = MessageDeliverySnapshot(status = MessageDeliveryStatus.SENT),
        event = MessageDeliveryEvent.ReceiptsObserved(
            recipientCount = recipientCount,
            deliveredCount = deliveredCount,
            readCount = readCount
        )
    )

    private fun laterOf(
        first: MessageDeliveryStatus,
        second: MessageDeliveryStatus
    ): MessageDeliveryStatus =
        if (rank(first) >= rank(second)) first else second

    private fun rank(status: MessageDeliveryStatus): Int = when (status) {
        MessageDeliveryStatus.PENDING -> 0
        MessageDeliveryStatus.SENT -> 1
        MessageDeliveryStatus.DELIVERED -> 2
        MessageDeliveryStatus.READ -> 3
    }
}
