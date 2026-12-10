package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

/** Durable state for an STK Push request and its later reconciliation. */
object TripPaymentAttempts : Table("trip_payment_attempts") {
    val id = long("id").autoIncrement()
    val tripId = integer("trip_id").references(Trips.id, onDelete = ReferenceOption.RESTRICT)
    val riderId = integer("rider_id").references(Users.id, onDelete = ReferenceOption.RESTRICT)
    val idempotencyKey = varchar("idempotency_key", 36).uniqueIndex()
    val status = varchar("status", 30).default("REQUESTED")
    val currency = varchar("currency", 3).default("KES")
    val amountMinor = long("amount_minor")
    val checkoutRequestId = varchar("checkout_request_id", 100).nullable().uniqueIndex()
    val merchantRequestId = varchar("merchant_request_id", 100).nullable().uniqueIndex()
    val mpesaReceiptNumber = varchar("mpesa_receipt_number", 30).nullable().uniqueIndex()
    val providerResultCode = varchar("provider_result_code", 20).nullable()
    val providerResultDescription = varchar("provider_result_description", 500).nullable()
    val callbackReceivedAt = datetime("callback_received_at").nullable()
    val requestedAt = datetime("requested_at")
    val updatedAt = datetime("updated_at")
    val completedAt = datetime("completed_at").nullable()

    override val primaryKey = PrimaryKey(id)
}
