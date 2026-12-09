package co.ke.bebwacabs.repositories

import java.time.LocalDateTime

data class NewOtp(
    val phone: String,
    val purpose: String,
    val codeHash: String,
    val expiresAt: LocalDateTime,
    val createdAt: LocalDateTime,
    val maxAttempts: Int
)

enum class OtpVerificationResult {
    VERIFIED,
    INVALID,
    EXPIRED,
    LOCKED,
    NOT_FOUND
}

interface OtpRepository {
    suspend fun create(otp: NewOtp): Int
    suspend fun invalidate(id: Int)
    suspend fun verify(phone: String, purpose: String, candidateHash: String, now: LocalDateTime): OtpVerificationResult
}
