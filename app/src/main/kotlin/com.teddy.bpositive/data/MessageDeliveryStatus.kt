package com.teddy.bpositive.data

/**
 * Compatibility-facing alias. The canonical delivery state belongs to Messaging Domain;
 * existing UI and data callers keep their current import path during the migration.
 */
typealias MessageDeliveryStatus = com.teddy.bpositive.messaging.domain.MessageDeliveryStatus
