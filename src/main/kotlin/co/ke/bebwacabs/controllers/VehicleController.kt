package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.repositories.VehicleApplicationStatus
import co.ke.bebwacabs.services.VehicleApplicationCommand
import co.ke.bebwacabs.services.VehicleService
import kotlinx.serialization.Serializable

class VehicleController(
    private val vehicleService: VehicleService
) {
    suspend fun apply(userId: Int, request: VehicleApplicationRequest): VehicleApplicationResponse =
        vehicleService.apply(
            userId,
            VehicleApplicationCommand(
                plateNumber = request.plateNumber,
                make = request.make,
                model = request.model,
                year = request.year,
                color = request.color,
                capacity = request.capacity,
                fuelType = request.fuelType,
                insuranceExpiryDate = request.insuranceExpiryDate,
                inspectionExpiryDate = request.inspectionExpiryDate
            )
        ).toResponse()

    suspend fun status(userId: Int): VehicleApplicationResponse = vehicleService.status(userId).toResponse()
    suspend fun pending(): List<VehicleApplicationResponse> = vehicleService.pendingApplications().map { it.toResponse() }

    suspend fun review(vehicleId: Int, reviewerUserId: Int, request: VehicleReviewRequest): VehicleApplicationResponse =
        vehicleService.review(vehicleId, reviewerUserId, request.approved, request.reason).toResponse()

    private fun VehicleApplicationStatus.toResponse() = VehicleApplicationResponse(
        id = id,
        driverId = driverId,
        plateNumber = plateNumber,
        make = make,
        model = model,
        year = year,
        color = color,
        capacity = capacity,
        fuelType = fuelType,
        insuranceExpiry = insuranceExpiry.toString(),
        inspectionExpiry = inspectionExpiry.toString(),
        status = verificationStatus,
        isActive = isActive,
        submittedAt = createdAt.toString(),
        reviewedAt = reviewedAt?.toString(),
        rejectionReason = rejectionReason
    )
}

@Serializable
data class VehicleApplicationRequest(
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int = 4,
    val fuelType: String = "PETROL",
    val insuranceExpiryDate: String,
    val inspectionExpiryDate: String
)

@Serializable
data class VehicleApplicationResponse(
    val id: Int,
    val driverId: Int,
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int,
    val fuelType: String,
    val insuranceExpiry: String,
    val inspectionExpiry: String,
    val status: String,
    val isActive: Boolean,
    val submittedAt: String,
    val reviewedAt: String? = null,
    val rejectionReason: String? = null
)

@Serializable
data class VehicleReviewRequest(val approved: Boolean, val reason: String? = null)
