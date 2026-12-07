package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object WalletLedger : Table("wallet_ledger") {
    val id = integer("id").autoIncrement()
    val userId = integer("user_id").references(Users.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val driverId = integer("driver_id").references(Drivers.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val tripId = integer("trip_id").references(Trips.id, onDelete = ReferenceOption.SET_NULL).nullable()
    
    // Entry type: CREDIT, DEBIT
    val entryType = varchar("entry_type", 10)
    
    // Transaction type: RIDE_PAYMENT, RIDE_EARNING, PLATFORM_FEE, COMMISSION, CASHOUT, TOPUP, REFUND, BONUS, PENALTY
    val transactionType = varchar("transaction_type", 30)
    
    // Amount in cents (positive for credit, negative for debit)
    val amount = long("amount")
    
    // Balance after transaction (in cents)
    val balanceAfter = long("balance_after")
    
    // Payment method: CASH, MPESA, CARD, WALLET, BANK_TRANSFER
    val paymentMethod = varchar("payment_method", 20).nullable()
    
    // External reference (M-Pesa transaction ID, etc.)
    val externalRef = varchar("external_ref", 100).nullable()
    
    // Idempotency key for duplicate prevention
    val idempotencyKey = varchar("idempotency_key", 100).uniqueIndex().nullable()
    
    // Description
    val description = varchar("description", 500)
    
    val createdAt = datetime("created_at")

    override val primaryKey = PrimaryKey(id)
}

data class WalletEntry(
    val id: Int? = null,
    val userId: Int?,
    val driverId: Int?,
    val tripId: Int?,
    val entryType: String,
    val transactionType: String,
    val amount: Long,
    val balanceAfter: Long,
    val paymentMethod: String?,
    val externalRef: String?,
    val idempotencyKey: String?,
    val description: String,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class WalletEntryRequest(
    val userId: Int?,
    val driverId: Int?,
    val tripId: Int?,
    val entryType: String,
    val transactionType: String,
    val amount: Long,
    val paymentMethod: String?,
    val externalRef: String?,
    val idempotencyKey: String?,
    val description: String
)

data class WalletBalanceResponse(
    val userId: Int?,
    val driverId: Int?,
    val balance: Long,
    val currency: String = "KES"
)
