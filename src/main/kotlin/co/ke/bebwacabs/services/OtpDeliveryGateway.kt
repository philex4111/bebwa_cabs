package co.ke.bebwacabs.services

enum class OtpPurpose {
    AUTHENTICATE,
    LOGIN,
    REGISTER,
    VERIFY_PHONE,
    RESET_PASSWORD
}

interface OtpDeliveryGateway {
    val isConfigured: Boolean
    suspend fun send(phoneE164: String, code: String, purpose: OtpPurpose)
}

class UnconfiguredOtpDeliveryGateway : OtpDeliveryGateway {
    override val isConfigured: Boolean = false

    override suspend fun send(phoneE164: String, code: String, purpose: OtpPurpose) {
        throw OtpDeliveryNotConfiguredException()
    }
}

class OtpDeliveryNotConfiguredException : RuntimeException("OTP delivery provider is not configured")
