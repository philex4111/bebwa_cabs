package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.repositories.DriverApplicationStatus
import co.ke.bebwacabs.services.DriverApplicationCommand
import co.ke.bebwacabs.services.DriverService
import co.ke.bebwacabs.services.DriverApplicationReviewResponse
import kotlinx.serialization.Serializable

class DriverController(
    private val driverService: DriverService
) {
    suspend fun apply(userId: Int, request: DriverApplicationRequest): DriverApplicationResponse =
        driverService.apply(
            userId,
            DriverApplicationCommand(
                licenseNumber = request.licenseNumber,
                licenseExpiryDate = request.licenseExpiryDate,
                psvBadgeNumber = request.psvBadgeNumber,
                psvBadgeExpiryDate = request.psvBadgeExpiryDate,
                nationalId = request.nationalId
            )
        ).toResponse()

    suspend fun status(userId: Int): DriverApplicationResponse = driverService.applicationStatus(userId).toResponse()

    suspend fun availability(userId: Int, request: DriverAvailabilityRequest): DriverAvailabilityResponse {
        val online = driverService.setAvailability(userId, request.online, request.latitude, request.longitude)
        return DriverAvailabilityResponse(online)
    }

    suspend fun updateLocation(userId: Int, request: DriverLocationRequest): DriverLocationResponse {
        driverService.updateLocation(userId, request.latitude, request.longitude)
        return DriverLocationResponse("updated")
    }

    suspend fun pendingApplications(): List<DriverApplicationResponse> = driverService.pendingApplications().map { it.toResponse() }

    suspend fun reviewDetails(driverId: Int): DriverApplicationReviewResponse = driverService.reviewDetails(driverId)

    suspend fun review(driverId: Int, reviewerId: Int, request: DriverReviewRequest): DriverApplicationResponse =
        driverService.reviewApplication(driverId, reviewerId, request.approved, request.reason).toResponse()

    private fun DriverApplicationStatus.toResponse() = DriverApplicationResponse(
        driverId = id,
        status = verificationStatus,
        submittedAt = createdAt.toString(),
        reviewedAt = reviewedAt?.toString(),
        rejectionReason = rejectionReason
    )
}

@Serializable
data class DriverApplicationRequest(
    val licenseNumber: String,
    val licenseExpiryDate: String,
    val psvBadgeNumber: String? = null,
    val psvBadgeExpiryDate: String? = null,
    val nationalId: String
)

@Serializable
data class DriverApplicationResponse(
    val driverId: Int,
    val status: String,
    val submittedAt: String,
    val reviewedAt: String? = null,
    val rejectionReason: String? = null
)

@Serializable
data class DriverAvailabilityRequest(val online: Boolean, val latitude: Double? = null, val longitude: Double? = null)

@Serializable
data class DriverAvailabilityResponse(val online: Boolean)

@Serializable
data class DriverLocationRequest(val latitude: Double, val longitude: Double)

@Serializable
data class DriverLocationResponse(val status: String)

@Serializable
data class DriverReviewRequest(val approved: Boolean, val reason: String? = null)

@Serializable
data class DriverApplicationReviewResponseDto(
    val id: Int,
    val userId: Int,
    val licenseNumber: String,
    val licenseExpiry: String,
    val psvBadgeNumber: String?,
    val psvBadgeExpiry: String?,
    val nationalId: String,
    val status: String,
    val submittedAt: String
)

fun DriverApplicationReviewResponse.toDto() = DriverApplicationReviewResponseDto(
    id = id,
    userId = userId,
    licenseNumber = licenseNumber,
    licenseExpiry = licenseExpiry,
    psvBadgeNumber = psvBadgeNumber,
    psvBadgeExpiry = psvBadgeExpiry,
    nationalId = nationalId,
    status = status,
    submittedAt = submittedAt
)
