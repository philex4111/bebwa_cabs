package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.services.AuthService
import kotlinx.serialization.Serializable

class AuthController(
    private val authService: AuthService
) {
    suspend fun register(request: RegisterRequest): OtpRequestResponse {
        val result = authService.register(request.phone, request.fullName, request.email)
        return OtpRequestResponse(result.message, result.expiresInSeconds)
    }

    suspend fun requestOtp(request: OtpRequestBody): OtpRequestResponse {
        val result = authService.requestOtp(request.phone)
        return OtpRequestResponse(result.message, result.expiresInSeconds)
    }

    suspend fun verifyOtp(request: OtpVerifyBody): AuthSessionResponse {
        val result = authService.verifyOtp(request.phone, request.code)
        return AuthSessionResponse(
            accessToken = result.accessToken,
            tokenType = "Bearer",
            expiresInSeconds = result.expiresInSeconds,
            user = AuthUserResponse(
                id = result.user.id,
                phone = result.user.phone,
                email = result.user.email,
                fullName = result.user.fullName,
                role = result.user.role
            )
        )
    }
}

@Serializable
data class RegisterRequest(
    val phone: String,
    val fullName: String,
    val email: String? = null
)

@Serializable
data class OtpRequestBody(val phone: String)

@Serializable
data class OtpVerifyBody(val phone: String, val code: String)

@Serializable
data class OtpRequestResponse(
    val message: String,
    val expiresInSeconds: Long
)

@Serializable
data class AuthSessionResponse(
    val accessToken: String,
    val tokenType: String,
    val expiresInSeconds: Long,
    val user: AuthUserResponse
)

@Serializable
data class AuthUserResponse(
    val id: Int,
    val phone: String,
    val email: String?,
    val fullName: String,
    val role: String
)
