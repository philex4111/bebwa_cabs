package co.ke.bebwacabs.services

import org.slf4j.LoggerFactory

enum class OtpPurpose {
    AUTHENTICATE,
    LOGIN,
    REGISTER,
    VERIFY_PHONE,
    RESET_PASSWORD
}

interface OtpDeliveryGateway {
    val isConfigured: Boolean
    val requestMessage: String
        get() = "If this phone can be used, a verification code has been sent."
    suspend fun send(phoneE164: String, code: String, purpose: OtpPurpose)
}

class UnconfiguredOtpDeliveryGateway : OtpDeliveryGateway {
    override val isConfigured: Boolean = false

    override suspend fun send(phoneE164: String, code: String, purpose: OtpPurpose) {
        throw OtpDeliveryNotConfiguredException()
    }
}

/** Local-only gateway. Application startup restricts this to development with an in-memory H2 database. */
class DevelopmentConsoleOtpDeliveryGateway : OtpDeliveryGateway {
    override val isConfigured: Boolean = true
    override val requestMessage: String = "Development mode: check the backend terminal for the verification code."

    @Suppress("UNUSED_PARAMETER")
    override suspend fun send(phoneE164: String, code: String, purpose: OtpPurpose) {
        logger.warn("LOCAL DEVELOPMENT OTP for {}: {}", purpose, code)
    }

    private companion object {
        val logger = LoggerFactory.getLogger(DevelopmentConsoleOtpDeliveryGateway::class.java)
    }
}

class OtpDeliveryNotConfiguredException : RuntimeException("OTP delivery provider is not configured")
