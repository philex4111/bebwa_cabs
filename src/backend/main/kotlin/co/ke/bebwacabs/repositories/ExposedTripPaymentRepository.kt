package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.TripPaymentAttempts
import co.ke.bebwacabs.models.Trips
import co.ke.bebwacabs.models.Users
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.LocalDateTime

class ExposedTripPaymentRepository(private val database: Database) : TripPaymentRepository {
    override suspend fun staleAttempts(updatedBefore: LocalDateTime, limit: Int): List<PreparedTripPayment> =
        withContext(Dispatchers.IO) {
            require(limit in 1..500)
            transaction(database) {
                TripPaymentAttempts.selectAll()
                    .where {
                        (TripPaymentAttempts.status inList ACTIVE_STATUSES) and
                            (TripPaymentAttempts.checkoutRequestId.isNotNull()) and
                            (TripPaymentAttempts.updatedAt lessEq updatedBefore)
                    }
                    .orderBy(TripPaymentAttempts.updatedAt to SortOrder.ASC)
                    .limit(limit)
                    .mapNotNull { row ->
                        val phone = Users.selectAll().where { Users.id eq row[TripPaymentAttempts.riderId] }
                            .singleOrNull()?.get(Users.phone) ?: return@mapNotNull null
                        row.toPreparedPayment(phone, isNew = false)
                    }
            }
        }

    override suspend fun latestForRider(tripId: Int, riderId: Int): TripPaymentStatusSnapshot? =
        withContext(Dispatchers.IO) {
            transaction(database) {
                TripPaymentAttempts.selectAll()
                    .where {
                        (TripPaymentAttempts.tripId eq tripId) and
                            (TripPaymentAttempts.riderId eq riderId)
                    }
                    .orderBy(
                        TripPaymentAttempts.requestedAt to SortOrder.DESC,
                        TripPaymentAttempts.id to SortOrder.DESC
                    )
                    .limit(1)
                    .singleOrNull()
                    ?.let { attempt ->
                        TripPaymentStatusSnapshot(
                            attemptId = attempt[TripPaymentAttempts.id],
                            status = attempt[TripPaymentAttempts.status],
                            amountMinor = attempt[TripPaymentAttempts.amountMinor],
                            currency = attempt[TripPaymentAttempts.currency],
                            requestedAt = attempt[TripPaymentAttempts.requestedAt],
                            updatedAt = attempt[TripPaymentAttempts.updatedAt],
                            checkoutRequestId = attempt[TripPaymentAttempts.checkoutRequestId]
                        )
                    }
            }
        }

    override suspend fun prepareTripPayment(
        tripId: Int,
        riderId: Int,
        idempotencyKey: String,
        now: LocalDateTime
    ): PrepareTripPaymentResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val trip = Trips.selectAll().where { Trips.id eq tripId }.forUpdate().singleOrNull()
                ?: return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.NOT_FOUND)
            if (trip[Trips.riderId] != riderId) return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.FORBIDDEN)

            val user = Users.selectAll().where { Users.id eq riderId }.singleOrNull()
                ?: return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.FORBIDDEN)
            if (user[Users.role] != "RIDER" || user[Users.isVerified] != 1) {
                return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.FORBIDDEN)
            }

            val priorByKey = TripPaymentAttempts.selectAll()
                .where { TripPaymentAttempts.idempotencyKey eq idempotencyKey }
                .singleOrNull()
            if (priorByKey != null) {
                if (priorByKey[TripPaymentAttempts.tripId] != tripId || priorByKey[TripPaymentAttempts.riderId] != riderId) {
                    return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.FORBIDDEN)
                }
                return@transaction PrepareTripPaymentResult(
                    PrepareTripPaymentStatus.READY,
                    priorByKey.toPreparedPayment(user[Users.phone], isNew = false)
                )
            }

            if (trip[Trips.status] != TRIP_COMPLETED || trip[Trips.paymentStatus] != PAYMENT_PENDING ||
                trip[Trips.paymentMethod] != PAYMENT_MPESA
            ) return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.NOT_PAYABLE)

            val active = TripPaymentAttempts.selectAll()
                .where {
                    (TripPaymentAttempts.tripId eq tripId) and
                        (TripPaymentAttempts.status inList ACTIVE_STATUSES)
                }
                .singleOrNull()
            if (active != null) return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.ACTIVE_ATTEMPT)

            val amountMinor = try {
                Math.addExact(
                    Math.addExact(trip[Trips.baseFare], trip[Trips.distanceCharge]),
                    Math.addExact(trip[Trips.timeCharge], Math.addExact(trip[Trips.longPickupBonus], trip[Trips.platformFee]))
                )
            } catch (_: ArithmeticException) {
                return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.NOT_PAYABLE)
            }
            if (amountMinor <= 0 || amountMinor % MINOR_UNITS_PER_KES != 0L) {
                return@transaction PrepareTripPaymentResult(PrepareTripPaymentStatus.AMOUNT_NOT_WHOLE_KES)
            }

            TripPaymentAttempts.insert {
                it[TripPaymentAttempts.tripId] = tripId
                it[TripPaymentAttempts.riderId] = riderId
                it[TripPaymentAttempts.idempotencyKey] = idempotencyKey
                it[TripPaymentAttempts.status] = STATUS_REQUESTED
                it[TripPaymentAttempts.currency] = "KES"
                it[TripPaymentAttempts.amountMinor] = amountMinor
                it[TripPaymentAttempts.requestedAt] = now
                it[TripPaymentAttempts.updatedAt] = now
            }
            val attempt = TripPaymentAttempts.selectAll()
                .where { TripPaymentAttempts.idempotencyKey eq idempotencyKey }
                .single()
            PrepareTripPaymentResult(
                PrepareTripPaymentStatus.READY,
                attempt.toPreparedPayment(user[Users.phone], isNew = true)
            )
        }
    }

    override suspend fun markStkAccepted(
        attemptId: Long,
        checkoutRequestId: String,
        merchantRequestId: String,
        now: LocalDateTime
    ): Boolean = withContext(Dispatchers.IO) {
        transaction(database) {
            TripPaymentAttempts.update({
                (TripPaymentAttempts.id eq attemptId) and (TripPaymentAttempts.status eq STATUS_REQUESTED)
            }) {
                it[TripPaymentAttempts.status] = STATUS_PENDING
                it[TripPaymentAttempts.checkoutRequestId] = checkoutRequestId
                it[TripPaymentAttempts.merchantRequestId] = merchantRequestId
                it[TripPaymentAttempts.updatedAt] = now
            } == 1
        }
    }

    override suspend fun markReconciliationRequired(attemptId: Long, now: LocalDateTime) {
        withContext(Dispatchers.IO) {
            transaction(database) {
                TripPaymentAttempts.update({
                    (TripPaymentAttempts.id eq attemptId) and (TripPaymentAttempts.status inList ACTIVE_STATUSES)
                }) {
                    it[TripPaymentAttempts.status] = STATUS_RECONCILIATION_REQUIRED
                    it[TripPaymentAttempts.updatedAt] = now
                }
            }
        }
    }

    override suspend fun markReconciliationRequiredByCheckout(checkoutRequestId: String, now: LocalDateTime) {
        withContext(Dispatchers.IO) {
            transaction(database) {
                TripPaymentAttempts.update({
                    (TripPaymentAttempts.checkoutRequestId eq checkoutRequestId) and
                        (TripPaymentAttempts.status inList listOf(STATUS_REQUESTED, STATUS_PENDING))
                }) {
                    it[TripPaymentAttempts.status] = STATUS_RECONCILIATION_REQUIRED
                    it[TripPaymentAttempts.updatedAt] = now
                }
            }
        }
    }

    override suspend fun findByCheckoutRequestId(checkoutRequestId: String): PreparedTripPayment? = withContext(Dispatchers.IO) {
        transaction(database) {
            val row = TripPaymentAttempts.selectAll()
                .where { TripPaymentAttempts.checkoutRequestId eq checkoutRequestId }
                .singleOrNull() ?: return@transaction null
            val phone = Users.selectAll().where { Users.id eq row[TripPaymentAttempts.riderId] }
                .singleOrNull()?.get(Users.phone) ?: return@transaction null
            row.toPreparedPayment(phone, isNew = false)
        }
    }

    override suspend fun recordCallbackReceived(checkoutRequestId: String, now: LocalDateTime): Boolean = withContext(Dispatchers.IO) {
        transaction(database) {
            TripPaymentAttempts.update({
                TripPaymentAttempts.checkoutRequestId eq checkoutRequestId
            }) {
                it[TripPaymentAttempts.callbackReceivedAt] = now
                it[TripPaymentAttempts.updatedAt] = now
            } == 1
        }
    }

    override suspend fun markFailed(attemptId: Long, resultCode: String, resultDescription: String, now: LocalDateTime) {
        withContext(Dispatchers.IO) {
            transaction(database) {
                TripPaymentAttempts.update({
                    (TripPaymentAttempts.id eq attemptId) and (TripPaymentAttempts.status inList ACTIVE_STATUSES)
                }) {
                    it[TripPaymentAttempts.status] = STATUS_FAILED
                    it[TripPaymentAttempts.providerResultCode] = resultCode.take(20)
                    it[TripPaymentAttempts.providerResultDescription] = resultDescription.take(500)
                    it[TripPaymentAttempts.updatedAt] = now
                    it[TripPaymentAttempts.completedAt] = now
                }
            }
        }
    }

    override suspend fun markSucceeded(attemptId: Long, receiptNumber: String, now: LocalDateTime) {
        withContext(Dispatchers.IO) {
            transaction(database) {
                TripPaymentAttempts.update({
                    (TripPaymentAttempts.id eq attemptId) and (TripPaymentAttempts.status inList ACTIVE_STATUSES)
                }) {
                    it[TripPaymentAttempts.status] = STATUS_SUCCEEDED
                    it[TripPaymentAttempts.mpesaReceiptNumber] = receiptNumber
                    it[TripPaymentAttempts.providerResultCode] = "0"
                    it[TripPaymentAttempts.providerResultDescription] = "Payment confirmed by Daraja STK query"
                    it[TripPaymentAttempts.updatedAt] = now
                    it[TripPaymentAttempts.completedAt] = now
                }
            }
        }
    }

    private fun ResultRow.toPreparedPayment(phone: String, isNew: Boolean) = PreparedTripPayment(
        attemptId = this[TripPaymentAttempts.id],
        tripId = this[TripPaymentAttempts.tripId],
        riderId = this[TripPaymentAttempts.riderId],
        idempotencyKey = this[TripPaymentAttempts.idempotencyKey],
        status = this[TripPaymentAttempts.status],
        amountMinor = this[TripPaymentAttempts.amountMinor],
        amountKes = this[TripPaymentAttempts.amountMinor] / MINOR_UNITS_PER_KES,
        phoneNumber = phone,
        checkoutRequestId = this[TripPaymentAttempts.checkoutRequestId],
        merchantRequestId = this[TripPaymentAttempts.merchantRequestId],
        isNew = isNew
    )

    private companion object {
        const val TRIP_COMPLETED = "COMPLETED"
        const val PAYMENT_PENDING = "PENDING"
        const val PAYMENT_MPESA = "MPESA"
        const val STATUS_REQUESTED = "REQUESTED"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_SUCCEEDED = "SUCCEEDED"
        const val STATUS_RECONCILIATION_REQUIRED = "RECONCILIATION_REQUIRED"
        const val MINOR_UNITS_PER_KES = 100L
        val ACTIVE_STATUSES = listOf(STATUS_REQUESTED, STATUS_PENDING, STATUS_RECONCILIATION_REQUIRED)
    }
}
