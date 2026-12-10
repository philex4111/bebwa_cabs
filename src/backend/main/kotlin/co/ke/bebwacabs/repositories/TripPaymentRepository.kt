package co.ke.bebwacabs.repositories

import java.time.LocalDateTime

data class PreparedTripPayment(
    val attemptId: Long,
    val tripId: Int,
    val riderId: Int,
    val idempotencyKey: String,
    val status: String,
    val amountMinor: Long,
    val amountKes: Long,
    val phoneNumber: String,
    val checkoutRequestId: String?,
    val merchantRequestId: String?,
    val isNew: Boolean
)

enum class PrepareTripPaymentStatus {
    READY,
    NOT_FOUND,
    FORBIDDEN,
    NOT_PAYABLE,
    AMOUNT_NOT_WHOLE_KES,
    ACTIVE_ATTEMPT
}

data class PrepareTripPaymentResult(
    val status: PrepareTripPaymentStatus,
    val payment: PreparedTripPayment? = null
)

data class TripPaymentStatusSnapshot(
    val attemptId: Long,
    val status: String,
    val amountMinor: Long,
    val currency: String,
    val requestedAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val checkoutRequestId: String?
)

interface TripPaymentRepository {
    suspend fun staleAttempts(updatedBefore: LocalDateTime, limit: Int): List<PreparedTripPayment>

    suspend fun prepareTripPayment(
        tripId: Int,
        riderId: Int,
        idempotencyKey: String,
        now: LocalDateTime
    ): PrepareTripPaymentResult

    suspend fun latestForRider(tripId: Int, riderId: Int): TripPaymentStatusSnapshot?

    suspend fun markStkAccepted(
        attemptId: Long,
        checkoutRequestId: String,
        merchantRequestId: String,
        now: LocalDateTime
    ): Boolean

    suspend fun markReconciliationRequired(attemptId: Long, now: LocalDateTime)
    suspend fun markReconciliationRequiredByCheckout(checkoutRequestId: String, now: LocalDateTime)
    suspend fun findByCheckoutRequestId(checkoutRequestId: String): PreparedTripPayment?
    suspend fun recordCallbackReceived(checkoutRequestId: String, now: LocalDateTime): Boolean
    suspend fun markFailed(attemptId: Long, resultCode: String, resultDescription: String, now: LocalDateTime)
    suspend fun markSucceeded(attemptId: Long, receiptNumber: String, now: LocalDateTime)
}
