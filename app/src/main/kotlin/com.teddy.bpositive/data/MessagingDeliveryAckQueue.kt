package com.teddy.bpositive.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * Durable local queue for FCM delivery receipts.
 *
 * The queue is committed to SharedPreferences before a JobScheduler job is requested,
 * so a process death after an FCM callback cannot silently discard the acknowledgement.
 * Items are scoped to the account that received the push and are never sent as another user.
 */
object MessagingDeliveryAckQueue {
    private const val TAG = "TeddyDeliveryAck"
    private const val PREFS = "teddy_delivery_ack_queue"
    private const val KEY_ITEMS = "items"

    data class Item(
        val userId: String,
        val conversationId: String,
        val messageId: String
    )

    @Synchronized
    fun enqueue(
        context: Context,
        userId: String,
        conversationId: String,
        messageId: String
    ) {
        if (userId.isBlank() || conversationId.isBlank() || messageId.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = readItems(prefs.getString(KEY_ITEMS, "[]"))
        if (items.none {
                it.userId == userId &&
                    it.conversationId == conversationId &&
                    it.messageId == messageId
            }
        ) {
            items.add(Item(userId, conversationId, messageId))
            // Never evict an unacknowledged receipt; the queue is drained by the persistent job.
            if (!writeItems(prefs, items)) {
                Log.e(TAG, "Could not persist delivery acknowledgement.")
                return
            }
        }
        MessagingOutboxJobScheduler.schedule(context.applicationContext)
    }

    /**
     * Sends this account's queued receipts in order. Failed items remain persisted
     * and cause the shared persistent JobScheduler job to retry with backoff.
     */
    fun process(
        context: Context,
        session: SupabaseSessionManager.Session,
        onComplete: (hasPending: Boolean) -> Unit
    ) {
        val userId = session.userId
        if (userId.isNullOrBlank()) {
            onComplete(true)
            return
        }

        val pending = synchronized(this) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            readItems(prefs.getString(KEY_ITEMS, "[]")).filter { it.userId == userId }
        }

        fun finish(hasPending: Boolean) {
            onComplete(hasPending)
        }

        fun processAt(index: Int) {
            if (index >= pending.size) {
                finish(hasPendingForUser(context, userId))
                return
            }

            val item = pending[index]
            MessagingRepository.markMessagesDelivered(
                session,
                item.conversationId,
                listOf(item.messageId)
            ) { result ->
                if (!result.success) {
                    Log.w(TAG, "Delivery acknowledgement remains queued: ${result.message}")
                    finish(true)
                } else {
                    remove(context, item)
                    processAt(index + 1)
                }
            }
        }

        if (pending.isEmpty()) finish(false) else processAt(0)
    }

    @Synchronized
    private fun remove(context: Context, item: Item) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = readItems(prefs.getString(KEY_ITEMS, "[]"))
        items.removeAll {
            it.userId == item.userId &&
                it.conversationId == item.conversationId &&
                it.messageId == item.messageId
        }
        if (!writeItems(prefs, items)) {
            Log.e(TAG, "Could not remove acknowledged delivery item; it will be retried idempotently.")
        }
    }

    @Synchronized
    private fun hasPendingForUser(context: Context, userId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return readItems(prefs.getString(KEY_ITEMS, "[]")).any { it.userId == userId }
    }

    private fun readItems(raw: String?): MutableList<Item> {
        val array = runCatching { JSONArray(raw ?: "[]") }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { value ->
                val userId = value.optString("user_id")
                val conversationId = value.optString("conversation_id")
                val messageId = value.optString("message_id")
                if (userId.isNotBlank() && conversationId.isNotBlank() && messageId.isNotBlank()) {
                    Item(userId, conversationId, messageId)
                } else null
            }
        }.toMutableList()
    }

    private fun writeItems(
        prefs: android.content.SharedPreferences,
        items: List<Item>
    ): Boolean {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("user_id", item.userId)
                    .put("conversation_id", item.conversationId)
                    .put("message_id", item.messageId)
            )
        }
        return prefs.edit().putString(KEY_ITEMS, array.toString()).commit()
    }
}
