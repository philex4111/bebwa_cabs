package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.OtpVerificationResult
import co.ke.bebwacabs.models.User
import co.ke.bebwacabs.repositories.UserRepository
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset

class AuthService(
    private val userRepository: UserRepository,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val otpService: OtpService,
    private val tokenService: JwtTokenService,
    private val clock: Clock = Clock.systemUTC()
) {
    suspend fun register(phone: String, fullName: String, email: String?): OtpRequestResult {
        if (!otpService.deliveryConfigured) throw OtpDeliveryNotConfiguredException()
        val phoneE164 = phoneNumberNormalizer.normalize(phone)
        val normalizedName = fullName.trim()
        if (normalizedName.length !in 2..120) throw InvalidAuthRequestException("Full name must be 2 to 120 characters")

        val normalizedEmail = email?.trim()?.lowercase()?.takeIf(String::isNotEmpty)
        if (normalizedEmail != null && !EMAIL_PATTERN.matches(normalizedEmail)) {
            throw InvalidAuthRequestException("Enter a valid email address")
        }

        if (userRepository.findByPhone(phoneE164) != null ||
            (normalizedEmail != null && userRepository.findByEmail(normalizedEmail) != null)
        ) {
            throw AccountAlreadyExistsException()
        }

        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        try {
            userRepository.create(
                User(
                    phone = phoneE164,
                    email = normalizedEmail,
                    fullName = normalizedName,
                    role = "RIDER",
                    isVerified = false,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (cause: Exception) {
            if (userRepository.findByPhone(phoneE164) != null ||
                (normalizedEmail != null && userRepository.findByEmail(normalizedEmail) != null)
            ) {
                throw AccountAlreadyExistsException()
            }
            throw cause
        }

        otpService.issue(phoneE164, OtpPurpose.AUTHENTICATE)
        return OtpRequestResult(message = otpService.requestMessage)
    }

    suspend fun requestOtp(phone: String): OtpRequestResult {
        if (!otpService.deliveryConfigured) throw OtpDeliveryNotConfiguredException()
        val phoneE164 = phoneNumberNormalizer.normalize(phone)
        val user = userRepository.findByPhone(phoneE164)
        if (user != null) otpService.issue(phoneE164, OtpPurpose.AUTHENTICATE)
        // Keep the response body identical for known and unknown phone numbers.
        return OtpRequestResult(message = otpService.requestMessage)
    }

    suspend fun verifyOtp(phone: String, code: String): AuthSession {
        val phoneE164 = phoneNumberNormalizer.normalize(phone)
        val verification = otpService.verify(phoneE164, OtpPurpose.AUTHENTICATE, code)
        if (verification != OtpVerificationResult.VERIFIED) throw InvalidOtpException()

        val user = userRepository.findByPhone(phoneE164) ?: throw InvalidOtpException()
        val verifiedUser = if (user.isVerified) {
            user
        } else {
            userRepository.markVerified(
                id = requireNotNull(user.id),
                updatedAt = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
            ) ?: throw InvalidOtpException()
        }
        val token = tokenService.createAccessToken(verifiedUser, clock.instant())
        return AuthSession(
            accessToken = token.value,
            expiresInSeconds = token.expiresInSeconds,
            user = AuthUser(
                id = requireNotNull(verifiedUser.id),
                phone = verifiedUser.phone,
                email = verifiedUser.email,
                fullName = verifiedUser.fullName,
                role = verifiedUser.role
            )
        )
    }

    data class OtpRequestResult(
        val message: String = "If this phone can be used, a verification code has been sent.",
        val expiresInSeconds: Long = OTP_TTL_SECONDS
    )

    data class AuthSession(
        val accessToken: String,
        val expiresInSeconds: Long,
        val user: AuthUser
    )

    data class AuthUser(
        val id: Int,
        val phone: String,
        val email: String?,
        val fullName: String,
        val role: String
    )

    private companion object {
        val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        const val OTP_TTL_SECONDS = 300L
    }
}

class InvalidAuthRequestException(message: String) : RuntimeException(message)
class AccountAlreadyExistsException : RuntimeException("An account already exists for these details")
class InvalidOtpException : RuntimeException("The verification code is invalid or expired")
