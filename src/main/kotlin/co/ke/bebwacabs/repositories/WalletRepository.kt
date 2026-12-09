package co.ke.bebwacabs.repositories

import java.time.LocalDateTime

data class DriverWalletEntry(
    val id: Int,
    val tripId: Int?,
    val transactionType: String,
    val amountMinor: Long,
    val balanceAfterMinor: Long,
    val paymentMethod: String?,
    val externalRef: String?,
    val description: String,
    val createdAt: LocalDateTime
)

data class DriverWalletSnapshot(
    val driverId: Int,
    val balanceMinor: Long,
    val currency: String = "KES",
    val entries: List<DriverWalletEntry>
)

enum class TripPaymentSettlementResult {
    SETTLED,
    ALREADY_SETTLED,
    SETTLED_WITH_DIFFERENT_RECEIPT,
    TRIP_NOT_FOUND,
    TRIP_NOT_COMPLETED,
    WRONG_PAYMENT_METHOD,
    AMOUNT_MISMATCH,
    DRIVER_NOT_ASSIGNED,
    DUPLICATE_RECEIPT,
    AMOUNT_OVERFLOW
}

interface WalletRepository {
    suspend fun findDriverWallet(userId: Int, limit: Int): DriverWalletSnapshot?
    suspend fun settleConfirmedMpesaTripPayment(
        tripId: Int,
        receiptNumber: String,
        paidAmountMinor: Long,
        now: LocalDateTime
    ): TripPaymentSettlementResult
}
