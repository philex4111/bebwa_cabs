package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.NewOtp
import co.ke.bebwacabs.repositories.OtpRepository
import co.ke.bebwacabs.repositories.OtpVerificationResult
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset

data class OtpIssued(
    val expiresAt: LocalDateTime
)

class OtpDeliveryException(cause: Throwable) : RuntimeException("Could not deliver verification code", cause)

class OtpService(
    private val otpRepository: OtpRepository,
    private val deliveryGateway: OtpDeliveryGateway,
    private val otpSecurity: OtpSecurity,
    private val clock: Clock = Clock.systemUTC()
) {
    val deliveryConfigured: Boolean
        get() = deliveryGateway.isConfigured

    val requestMessage: String
        get() = deliveryGateway.requestMessage

    suspend fun issue(phoneE164: String, purpose: OtpPurpose): OtpIssued {
        if (!deliveryGateway.isConfigured) throw OtpDeliveryNotConfiguredException()
        require(phoneE164.matches(Regex("\\+[1-9][0-9]{7,14}"))) { "Phone must be in E.164 format" }

        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        val expiresAt = now.plus(OTP_TTL)
        val code = otpSecurity.generateCode()
        val id = otpRepository.create(
            NewOtp(
                phone = phoneE164,
                purpose = purpose.name,
                codeHash = otpSecurity.hash(phoneE164, purpose.name, code),
                expiresAt = expiresAt,
                createdAt = now,
                maxAttempts = MAX_ATTEMPTS
            )
        )

        try {
            deliveryGateway.send(phoneE164, code, purpose)
        } catch (cancellation: CancellationException) {
            otpRepository.invalidate(id)
            throw cancellation
        } catch (cause: Exception) {
            otpRepository.invalidate(id)
            throw OtpDeliveryException(cause)
        }

        return OtpIssued(expiresAt)
    }

    suspend fun verify(phoneE164: String, purpose: OtpPurpose, code: String): OtpVerificationResult {
        if (!phoneE164.matches(Regex("\\+[1-9][0-9]{7,14}")) || !code.matches(Regex("[0-9]{6}"))) {
            return OtpVerificationResult.INVALID
        }

        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        val candidateHash = otpSecurity.hash(phoneE164, purpose.name, code)
        return otpRepository.verify(phoneE164, purpose.name, candidateHash, now)
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        val OTP_TTL = java.time.Duration.ofMinutes(5)
    }
}
