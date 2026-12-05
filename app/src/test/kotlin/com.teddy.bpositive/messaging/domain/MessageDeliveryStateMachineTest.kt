package com.teddy.bpositive.messaging.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageDeliveryStateMachineTest {
    @Test
    fun deliveryProgressesMonotonicallyFromPendingToRead() {
        val sent = MessageDeliveryStateMachine.transition(
            MessageDeliverySnapshot(),
            MessageDeliveryEvent.ServerAccepted
        )
        val delivered = MessageDeliveryStateMachine.transition(
            sent,
            MessageDeliveryEvent.ReceiptsObserved(1, 1, 0)
        )
        val read = MessageDeliveryStateMachine.transition(
            delivered,
            MessageDeliveryEvent.ReceiptsObserved(1, 1, 1)
        )

        assertEquals(MessageDeliveryStatus.SENT, sent.status)
        assertEquals(MessageDeliveryStatus.DELIVERED, delivered.status)
        assertEquals(MessageDeliveryStatus.READ, read.status)
    }

    @Test
    fun staleReceiptObservationCannotRegressReadStatus() {
        val read = MessageDeliverySnapshot(
            status = MessageDeliveryStatus.READ,
            recipientCount = 1,
            deliveredCount = 1,
            readCount = 1
        )
        val stale = MessageDeliveryStateMachine.transition(
            read,
            MessageDeliveryEvent.ReceiptsObserved(1, 0, 0)
        )
        assertEquals(MessageDeliveryStatus.READ, stale.status)
    }

    @Test
    fun receiptCountsAreClampedAndReadImpliesDelivered() {
        val snapshot = MessageDeliveryStateMachine.fromServerReceipts(2, -4, 9)
        assertEquals(2, snapshot.recipientCount)
        assertEquals(2, snapshot.deliveredCount)
        assertEquals(2, snapshot.readCount)
        assertEquals(MessageDeliveryStatus.READ, snapshot.status)
    }

    @Test
    fun emptyReceiptAggregateRemainsSent() {
        val snapshot = MessageDeliveryStateMachine.fromServerReceipts(0, 0, 0)
        assertEquals(MessageDeliveryStatus.SENT, snapshot.status)
    }
}
