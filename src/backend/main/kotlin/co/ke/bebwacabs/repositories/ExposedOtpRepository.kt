package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.OtpCodes
import co.ke.bebwacabs.models.OtpRequestLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq

class ExposedOtpRepository(
    private val database: Database
) : OtpRepository {
    override suspend fun create(otp: NewOtp): Int = withContext(Dispatchers.IO) {
        transaction(database) {
            reserveRateLimit(otp)
            OtpCodes.insert {
                it[phone] = otp.phone
                it[purpose] = otp.purpose
                it[codeHash] = otp.codeHash
                it[attempts] = 0
                it[maxAttempts] = otp.maxAttempts
                it[expiresAt] = otp.expiresAt
                it[isUsed] = 0
                it[createdAt] = otp.createdAt
            }[OtpCodes.id]
        }
    }

    private fun org.jetbrains.exposed.sql.Transaction.reserveRateLimit(otp: NewOtp) {
        OtpRequestLimits.insertIgnore {
            it[phone] = otp.phone
            it[purpose] = otp.purpose
            it[windowStartedAt] = otp.createdAt
            it[requestCount] = 0
            it[lastRequestedAt] = otp.createdAt.minusSeconds(COOLDOWN_SECONDS)
        }

        val limit = OtpRequestLimits.selectAll()
            .where {
                (OtpRequestLimits.phone eq otp.phone) and
                    (OtpRequestLimits.purpose eq otp.purpose)
            }
            .forUpdate()
            .single()

        val windowStartedAt = limit[OtpRequestLimits.windowStartedAt]
        val requestCount = limit[OtpRequestLimits.requestCount]
        val lastRequestedAt = limit[OtpRequestLimits.lastRequestedAt]
        val windowExpired = !windowStartedAt.isAfter(otp.createdAt.minusHours(WINDOW_HOURS))
        if (windowExpired) {
            OtpRequestLimits.update({
                (OtpRequestLimits.phone eq otp.phone) and (OtpRequestLimits.purpose eq otp.purpose)
            }) {
                it[OtpRequestLimits.windowStartedAt] = otp.createdAt
                it[OtpRequestLimits.requestCount] = 1
                it[OtpRequestLimits.lastRequestedAt] = otp.createdAt
            }
            return
        }

        if (requestCount >= MAX_REQUESTS_PER_WINDOW || lastRequestedAt.isAfter(otp.createdAt.minusSeconds(COOLDOWN_SECONDS))) {
            throw OtpRequestRateLimitException()
        }

        OtpRequestLimits.update({
            (OtpRequestLimits.phone eq otp.phone) and (OtpRequestLimits.purpose eq otp.purpose)
        }) {
            it[OtpRequestLimits.requestCount] = requestCount + 1
            it[OtpRequestLimits.lastRequestedAt] = otp.createdAt
        }
    }

    override suspend fun invalidate(id: Int) {
        withContext(Dispatchers.IO) {
        transaction(database) {
            OtpCodes.update({ OtpCodes.id eq id }) {
                it[isUsed] = 1
            }
        }
        }
    }

    override suspend fun verify(
        phone: String,
        purpose: String,
        candidateHash: String,
        now: java.time.LocalDateTime
    ): OtpVerificationResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val otp = OtpCodes.selectAll()
                .where {
                    (OtpCodes.phone eq phone) and
                        (OtpCodes.purpose eq purpose) and
                        (OtpCodes.isUsed eq 0)
                }
                .orderBy(OtpCodes.createdAt to SortOrder.DESC)
                .limit(1)
                .forUpdate()
                .singleOrNull()
                ?: return@transaction OtpVerificationResult.NOT_FOUND

            val id = otp[OtpCodes.id]
            val attempts = otp[OtpCodes.attempts]
            val maxAttempts = otp[OtpCodes.maxAttempts]
            val codeHash = otp[OtpCodes.codeHash]

            if (otp[OtpCodes.expiresAt].isBefore(now)) {
                OtpCodes.update({ OtpCodes.id eq id }) { it[isUsed] = 1 }
                return@transaction OtpVerificationResult.EXPIRED
            }

            if (attempts >= maxAttempts) {
                OtpCodes.update({ OtpCodes.id eq id }) { it[isUsed] = 1 }
                return@transaction OtpVerificationResult.LOCKED
            }

            if (java.security.MessageDigest.isEqual(
                    codeHash.toByteArray(Charsets.US_ASCII),
                    candidateHash.toByteArray(Charsets.US_ASCII)
                )
            ) {
                OtpCodes.update({ OtpCodes.id eq id }) { it[isUsed] = 1 }
                OtpVerificationResult.VERIFIED
            } else {
                val nextAttempts = attempts + 1
                OtpCodes.update({ OtpCodes.id eq id }) {
                    it[OtpCodes.attempts] = nextAttempts
                    if (nextAttempts >= maxAttempts) it[isUsed] = 1
                }
                if (nextAttempts >= maxAttempts) OtpVerificationResult.LOCKED else OtpVerificationResult.INVALID
            }
        }
    }

    private companion object {
        const val MAX_REQUESTS_PER_WINDOW = 5
        const val WINDOW_HOURS = 1L
        const val COOLDOWN_SECONDS = 30L
    }
}

class OtpRequestRateLimitException : RuntimeException("OTP request rate limit exceeded")
