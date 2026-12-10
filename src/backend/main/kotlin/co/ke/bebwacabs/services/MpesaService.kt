package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.TripPaymentSettlementResult
import co.ke.bebwacabs.repositories.PrepareTripPaymentStatus
import co.ke.bebwacabs.repositories.TripPaymentRepository
import co.ke.bebwacabs.repositories.TripPaymentStatusSnapshot
import co.ke.bebwacabs.repositories.WalletRepository
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.time.Duration

/**
 * Settlement entry point for a Daraja adapter after it has confirmed a payment
 * with Safaricom. Never call this with an unverified public callback payload.
 */
class MpesaService(
    private val walletRepository: WalletRepository,
    private val paymentRepository: TripPaymentRepository,
    private val darajaGateway: DarajaMpesaGateway,
    private val clock: Clock = Clock.systemUTC()
) {
    suspend fun tripPaymentStatus(riderId: Int, tripId: Int): MpesaPaymentStatusResponse? =
        paymentRepository.latestForRider(tripId, riderId)?.toResponse(tripId)

    suspend fun reconcileTripPayment(riderId: Int, tripId: Int): MpesaPaymentStatusResponse? {
        val attempt = paymentRepository.latestForRider(tripId, riderId) ?: return null
        if (attempt.status !in ACTIVE_PAYMENT_STATUSES) return attempt.toResponse(tripId)
        val checkoutId = attempt.checkoutRequestId ?: return attempt.toResponse(tripId)

        reconcileAttempt(attempt.attemptId, attempt.checkoutRequestId)
        return paymentRepository.latestForRider(tripId, riderId)?.toResponse(tripId)
    }

    suspend fun reconcileStalePayments(batchSize: Int = 50, age: Duration = Duration.ofMinutes(2)) {
        val cutoff = now().minusNanos(age.toNanos())
        paymentRepository.staleAttempts(cutoff, batchSize).forEach { attempt ->
            val checkoutId = attempt.checkoutRequestId ?: return@forEach
            reconcileAttempt(attempt.attemptId, checkoutId)
        }
    }

    private suspend fun reconcileAttempt(attemptId: Long, checkoutId: String) {
        val query = try {
            darajaGateway.queryStkPush(checkoutId)
        } catch (cause: CancellationException) {
            throw cause
        } catch (_: Exception) {
            paymentRepository.markReconciliationRequired(attemptId, now())
            return
        }

        val code = query.resultCode
        when {
            code == null || code == "0" || code == "4999" || code.startsWith("5") ->
                paymentRepository.markReconciliationRequired(attemptId, now())
            else -> paymentRepository.markFailed(
                attemptId = attemptId,
                resultCode = code,
                resultDescription = query.resultDescription.orEmpty(),
                now = now()
            )
        }
    }

    suspend fun startTripPayment(riderId: Int, tripId: Int, idempotencyKey: String): MpesaPaymentAttemptResponse {
        val key = try {
            UUID.fromString(idempotencyKey).toString()
        } catch (_: IllegalArgumentException) {
            throw InvalidMpesaRequestException()
        }
        darajaGateway.validateReady()
        val now = now()
        val prepared = paymentRepository.prepareTripPayment(tripId, riderId, key, now)
        val payment = when (prepared.status) {
            PrepareTripPaymentStatus.READY -> prepared.payment ?: throw DarajaRequestFailedException("Payment attempt could not be created")
            PrepareTripPaymentStatus.NOT_FOUND -> throw TripPaymentNotFoundException()
            PrepareTripPaymentStatus.FORBIDDEN -> throw TripPaymentForbiddenException()
            PrepareTripPaymentStatus.NOT_PAYABLE -> throw TripNotReadyForSettlementException()
            PrepareTripPaymentStatus.AMOUNT_NOT_WHOLE_KES -> throw MpesaFarePrecisionException()
            PrepareTripPaymentStatus.ACTIVE_ATTEMPT -> throw MpesaPaymentAlreadyPendingException()
        }

        if (!payment.isNew) return payment.toResponse()

        val accepted = try {
            darajaGateway.initiateStkPush(
                DarajaStkPushRequest(
                    phoneNumber = payment.phoneNumber.removePrefix("+"),
                    amountKes = payment.amountKes,
                    accountReference = "B${payment.tripId}",
                    transactionDescription = "Bebwa trip ${payment.tripId}"
                )
            )
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            // A timeout can happen after Safaricom accepted the request; keep this attempt locked for reconciliation.
            paymentRepository.markReconciliationRequired(payment.attemptId, now())
            throw DarajaRequestFailedException("M-Pesa request could not be confirmed; do not retry with a new payment key")
        }

        if (!paymentRepository.markStkAccepted(
                payment.attemptId,
                accepted.checkoutRequestId,
                accepted.merchantRequestId,
                now()
            )
        ) {
            paymentRepository.markReconciliationRequired(payment.attemptId, now())
            throw DarajaRequestFailedException("M-Pesa request needs reconciliation")
        }

        return MpesaPaymentAttemptResponse(
            tripId = payment.tripId,
            status = "PENDING",
            checkoutRequestId = accepted.checkoutRequestId,
            customerMessage = accepted.customerMessage
        )
    }

    suspend fun handleStkCallback(callback: DarajaStkCallback): MpesaCallbackResult {
        val checkoutId = callback.checkoutRequestId?.takeIf { it.length in 1..100 }
            ?: throw InvalidMpesaCallbackException()
        val payment = paymentRepository.findByCheckoutRequestId(checkoutId)
            ?: return MpesaCallbackResult("UNKNOWN")
        if (payment.status == "SUCCEEDED" || payment.status == "FAILED") return MpesaCallbackResult(payment.status)
        if (!paymentRepository.recordCallbackReceived(checkoutId, now())) return MpesaCallbackResult("UNKNOWN")
        if (callback.merchantRequestId != payment.merchantRequestId) {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }

        val query = try {
            darajaGateway.queryStkPush(checkoutId)
        } catch (cause: CancellationException) {
            throw cause
        } catch (_: Exception) {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }

        if (query.resultCode != "0") {
            if (callback.resultCode != null && callback.resultCode != 0 && query.resultCode == callback.resultCode.toString()) {
                paymentRepository.markFailed(payment.attemptId, query.resultCode, query.resultDescription.orEmpty(), now())
                return MpesaCallbackResult("FAILED")
            }
            return MpesaCallbackResult("PENDING")
        }

        if (callback.resultCode != 0) {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }

        val amountKes = callback.amountKes ?: run {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }
        val receipt = callback.receiptNumber?.takeIf { it.matches(RECEIPT_PATTERN) } ?: run {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }
        val amountMinor = try {
            Math.multiplyExact(amountKes, MINOR_UNITS_PER_KES)
        } catch (_: ArithmeticException) {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }
        if (amountKes != payment.amountKes) {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }

        try {
            settleConfirmedTripPayment(payment.tripId, receipt, amountMinor)
        } catch (cause: CancellationException) {
            throw cause
        } catch (_: Exception) {
            paymentRepository.markReconciliationRequiredByCheckout(checkoutId, now())
            return MpesaCallbackResult("RECONCILIATION_REQUIRED")
        }
        paymentRepository.markSucceeded(payment.attemptId, receipt, now())
        return MpesaCallbackResult("SUCCEEDED")
    }

    suspend fun settleConfirmedTripPayment(
        tripId: Int,
        receiptNumber: String,
        paidAmountMinor: Long
    ) {
        if (!receiptNumber.matches(RECEIPT_PATTERN) || paidAmountMinor <= 0) {
            throw InvalidMpesaConfirmationException()
        }
        when (walletRepository.settleConfirmedMpesaTripPayment(
            tripId = tripId,
            receiptNumber = receiptNumber,
            paidAmountMinor = paidAmountMinor,
            now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        )) {
            TripPaymentSettlementResult.SETTLED,
            TripPaymentSettlementResult.ALREADY_SETTLED -> Unit
            TripPaymentSettlementResult.SETTLED_WITH_DIFFERENT_RECEIPT -> throw TripAlreadySettledException()
            TripPaymentSettlementResult.TRIP_NOT_FOUND -> throw TripPaymentNotFoundException()
            TripPaymentSettlementResult.TRIP_NOT_COMPLETED -> throw TripNotReadyForSettlementException()
            TripPaymentSettlementResult.WRONG_PAYMENT_METHOD -> throw WrongTripPaymentMethodException()
            TripPaymentSettlementResult.AMOUNT_MISMATCH -> throw MpesaAmountMismatchException()
            TripPaymentSettlementResult.DRIVER_NOT_ASSIGNED -> throw TripDriverNotAssignedException()
            TripPaymentSettlementResult.DUPLICATE_RECEIPT -> throw MpesaReceiptAlreadyUsedException()
            TripPaymentSettlementResult.AMOUNT_OVERFLOW -> throw WalletAmountOverflowException()
        }
    }

    private fun now(): LocalDateTime = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)

    private companion object {
        val RECEIPT_PATTERN = Regex("^[A-Z0-9]{8,20}$")
        const val MINOR_UNITS_PER_KES = 100L
    }
}

@kotlinx.serialization.Serializable
data class MpesaPaymentAttemptResponse(
    val tripId: Int,
    val status: String,
    val checkoutRequestId: String?,
    val customerMessage: String? = null
)

@kotlinx.serialization.Serializable
data class MpesaPaymentStatusResponse(
    val tripId: Int,
    val status: String,
    val amountKes: Long,
    val currency: String,
    val requestedAt: String,
    val updatedAt: String
)

private fun TripPaymentStatusSnapshot.toResponse(tripId: Int) = MpesaPaymentStatusResponse(
    tripId = tripId,
    status = status,
    amountKes = amountMinor / 100L,
    currency = currency,
    requestedAt = requestedAt.toString(),
    updatedAt = updatedAt.toString()
)

private val ACTIVE_PAYMENT_STATUSES = setOf("REQUESTED", "PENDING", "RECONCILIATION_REQUIRED")

@kotlinx.serialization.Serializable
data class MpesaCallbackResult(val status: String)

data class DarajaStkCallback(
    val merchantRequestId: String?,
    val checkoutRequestId: String?,
    val resultCode: Int?,
    val resultDescription: String?,
    val amountKes: Long?,
    val receiptNumber: String?
)

private fun co.ke.bebwacabs.repositories.PreparedTripPayment.toResponse() = MpesaPaymentAttemptResponse(
    tripId = tripId,
    status = status,
    checkoutRequestId = checkoutRequestId
)

class InvalidMpesaConfirmationException : RuntimeException("M-Pesa confirmation fields are invalid")
class TripPaymentNotFoundException : RuntimeException("Trip was not found")
class TripNotReadyForSettlementException : RuntimeException("Trip must be completed before settlement")
class WrongTripPaymentMethodException : RuntimeException("Trip is not payable through M-Pesa")
class MpesaAmountMismatchException : RuntimeException("Confirmed amount does not match the trip fare")
class TripDriverNotAssignedException : RuntimeException("Trip has no assigned driver")
class MpesaReceiptAlreadyUsedException : RuntimeException("M-Pesa receipt was already used")
class WalletAmountOverflowException : RuntimeException("Wallet balance would exceed the supported amount")
class TripAlreadySettledException : RuntimeException("Trip payment was settled with a different receipt")
class InvalidMpesaRequestException : RuntimeException("A valid Idempotency-Key UUID is required")
class InvalidMpesaCallbackException : RuntimeException("M-Pesa callback is invalid")
class TripPaymentForbiddenException : RuntimeException("You are not allowed to pay for this trip")
class MpesaFarePrecisionException : RuntimeException("This trip fare cannot be charged as a whole KES amount")
class MpesaPaymentAlreadyPendingException : RuntimeException("A payment attempt is already active for this trip")
