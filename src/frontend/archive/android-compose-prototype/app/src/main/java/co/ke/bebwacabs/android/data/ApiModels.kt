package co.ke.bebwacabs.android.data

import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequest(val phone: String, val fullName: String, val email: String? = null)

@Serializable
data class OtpRequest(val phone: String)

@Serializable
data class OtpVerifyRequest(val phone: String, val code: String)

@Serializable
data class OtpRequestResponse(val message: String, val expiresInSeconds: Long)

@Serializable
data class AuthSessionResponse(
    val accessToken: String,
    val tokenType: String,
    val expiresInSeconds: Long,
    val user: AuthUser
)

@Serializable
data class AuthUser(val id: Int, val phone: String, val fullName: String, val role: String)

@Serializable
data class FareEstimateRequest(
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double
)

@Serializable
data class FareEstimateResponse(
    val distanceMeters: Long,
    val durationSeconds: Long,
    val isApproximate: Boolean,
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val minimumFareAdjustmentMinor: Long,
    val totalFareMinor: Long,
    val currency: String
)

@Serializable
data class RequestTripRequest(
    val tripType: String = "TOWN_DROP",
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val paymentMethod: String
)
