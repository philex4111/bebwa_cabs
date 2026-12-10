package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.Drivers
import co.ke.bebwacabs.models.TripEvents
import co.ke.bebwacabs.models.Trips
import co.ke.bebwacabs.models.WalletLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException

class ExposedWalletRepository(private val database: Database) : WalletRepository {
    override suspend fun findDriverWallet(userId: Int, limit: Int): DriverWalletSnapshot? = withContext(Dispatchers.IO) {
        transaction(database) {
            val driver = Drivers.selectAll().where { Drivers.userId eq userId }.singleOrNull()
                ?: return@transaction null
            val driverId = driver[Drivers.id]
            val entries = WalletLedger.selectAll()
                .where { WalletLedger.driverId eq driverId }
                .orderBy(WalletLedger.createdAt to SortOrder.DESC, WalletLedger.id to SortOrder.DESC)
                .limit(limit)
                .map { it.toDriverEntry() }
            DriverWalletSnapshot(
                driverId = driverId,
                balanceMinor = driver[Drivers.walletBalance],
                entries = entries
            )
        }
    }

    override suspend fun settleConfirmedMpesaTripPayment(
        tripId: Int,
        receiptNumber: String,
        paidAmountMinor: Long,
        now: LocalDateTime
    ): TripPaymentSettlementResult = withContext(Dispatchers.IO) {
        try {
          transaction(database) {
            val trip = Trips.selectAll().where { Trips.id eq tripId }.forUpdate().singleOrNull()
                ?: return@transaction TripPaymentSettlementResult.TRIP_NOT_FOUND
            if (trip[Trips.paymentStatus] == PAYMENT_COMPLETED) {
                return@transaction if (trip[Trips.mpesaTransactionId] == receiptNumber) {
                    TripPaymentSettlementResult.ALREADY_SETTLED
                } else {
                    TripPaymentSettlementResult.SETTLED_WITH_DIFFERENT_RECEIPT
                }
            }
            if (trip[Trips.status] != TRIP_COMPLETED) return@transaction TripPaymentSettlementResult.TRIP_NOT_COMPLETED
            if (trip[Trips.paymentMethod] != PAYMENT_MPESA) return@transaction TripPaymentSettlementResult.WRONG_PAYMENT_METHOD
            if (paidAmountMinor <= 0) return@transaction TripPaymentSettlementResult.AMOUNT_MISMATCH

            val expectedAmount = try {
                Math.addExact(
                    Math.addExact(
                        Math.addExact(trip[Trips.baseFare], trip[Trips.distanceCharge]),
                        Math.addExact(trip[Trips.timeCharge], trip[Trips.longPickupBonus])
                    ),
                    trip[Trips.platformFee]
                )
            } catch (_: ArithmeticException) {
                return@transaction TripPaymentSettlementResult.AMOUNT_OVERFLOW
            }
            if (paidAmountMinor != expectedAmount) return@transaction TripPaymentSettlementResult.AMOUNT_MISMATCH
            val driverId = trip[Trips.driverId] ?: return@transaction TripPaymentSettlementResult.DRIVER_NOT_ASSIGNED
            val earning = trip[Trips.driverNetPayout]
            if (earning <= 0) return@transaction TripPaymentSettlementResult.AMOUNT_MISMATCH

            val driver = Drivers.selectAll().where { Drivers.id eq driverId }.forUpdate().singleOrNull()
                ?: return@transaction TripPaymentSettlementResult.DRIVER_NOT_ASSIGNED
            if (WalletLedger.selectAll().where { WalletLedger.externalRef eq receiptNumber }.any()) {
                return@transaction TripPaymentSettlementResult.DUPLICATE_RECEIPT
            }
            val idempotencyKey = "trip:$tripId:driver-earning"
            if (WalletLedger.selectAll().where { WalletLedger.idempotencyKey eq idempotencyKey }.any()) {
                return@transaction TripPaymentSettlementResult.ALREADY_SETTLED
            }
            val newBalance = try {
                Math.addExact(driver[Drivers.walletBalance], earning)
            } catch (_: ArithmeticException) {
                return@transaction TripPaymentSettlementResult.AMOUNT_OVERFLOW
            }

            WalletLedger.insert {
                it[WalletLedger.userId] = null
                it[WalletLedger.driverId] = driverId
                it[WalletLedger.tripId] = tripId
                it[WalletLedger.entryType] = "CREDIT"
                it[WalletLedger.transactionType] = "RIDE_EARNING"
                it[WalletLedger.amount] = earning
                it[WalletLedger.balanceAfter] = newBalance
                it[WalletLedger.paymentMethod] = PAYMENT_MPESA
                it[WalletLedger.externalRef] = receiptNumber
                it[WalletLedger.idempotencyKey] = idempotencyKey
                it[WalletLedger.description] = "Driver earnings for trip $tripId"
                it[WalletLedger.createdAt] = now
            }
            Drivers.update({ Drivers.id eq driverId }) {
                it[Drivers.walletBalance] = newBalance
                it[Drivers.updatedAt] = now
            }
            Trips.update({ Trips.id eq tripId }) {
                it[Trips.paymentStatus] = PAYMENT_COMPLETED
                it[Trips.mpesaTransactionId] = receiptNumber
                it[Trips.updatedAt] = now
            }
            TripEvents.insert {
                it[TripEvents.tripId] = tripId
                it[TripEvents.eventType] = "PAYMENT"
                it[TripEvents.previousStatus] = PAYMENT_PENDING
                it[TripEvents.newStatus] = PAYMENT_COMPLETED
                it[TripEvents.actor] = "SYSTEM"
                it[TripEvents.actorId] = 0
                it[TripEvents.metadata] = "{\"method\":\"MPESA\",\"amountMinor\":$paidAmountMinor}"
                it[TripEvents.createdAt] = now
            }
            TripPaymentSettlementResult.SETTLED
          }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            if (cause.hasSqlState("23505")) TripPaymentSettlementResult.DUPLICATE_RECEIPT else throw cause
        }
    }

    private fun ResultRow.toDriverEntry() = DriverWalletEntry(
        id = this[WalletLedger.id],
        tripId = this[WalletLedger.tripId],
        transactionType = this[WalletLedger.transactionType],
        amountMinor = this[WalletLedger.amount],
        balanceAfterMinor = this[WalletLedger.balanceAfter],
        paymentMethod = this[WalletLedger.paymentMethod],
        externalRef = this[WalletLedger.externalRef],
        description = this[WalletLedger.description],
        createdAt = this[WalletLedger.createdAt]
    )

    private fun Throwable.hasSqlState(state: String): Boolean {
        var current: Throwable? = this
        while (current != null) {
            if ((current as? java.sql.SQLException)?.sqlState == state) return true
            current = current.cause
        }
        return false
    }

    private companion object {
        const val TRIP_COMPLETED = "COMPLETED"
        const val PAYMENT_PENDING = "PENDING"
        const val PAYMENT_COMPLETED = "COMPLETED"
        const val PAYMENT_MPESA = "MPESA"
    }
}
