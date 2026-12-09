package co.ke.bebwacabs.repositories

import java.time.LocalDateTime

data class NewDriverApplication(
    val userId: Int,
    val encryptedLicenseNumber: String,
    val licenseNumberHash: String,
    val licenseExpiry: LocalDateTime,
    val encryptedPsvBadgeNumber: String?,
    val psvBadgeNumberHash: String?,
    val psvBadgeExpiry: LocalDateTime?,
    val encryptedNationalId: String,
    val nationalIdHash: String,
    val createdAt: LocalDateTime
)

data class DriverApplicationStatus(
    val id: Int,
    val userId: Int,
    val verificationStatus: String,
    val createdAt: LocalDateTime,
    val reviewedAt: LocalDateTime? = null,
    val rejectionReason: String? = null
)

data class DriverApplicationReview(
    val id: Int,
    val userId: Int,
    val encryptedLicenseNumber: String,
    val licenseExpiry: LocalDateTime,
    val encryptedPsvBadgeNumber: String?,
    val psvBadgeExpiry: LocalDateTime?,
    val encryptedNationalId: String,
    val verificationStatus: String,
    val createdAt: LocalDateTime
)

enum class DriverReviewResult { UPDATED, NOT_FOUND, INVALID_STATE, DOCUMENTS_EXPIRED }
enum class DriverAvailabilityResult { UPDATED, NOT_FOUND, NOT_APPROVED, VEHICLE_NOT_READY, OFFLINE }

data class DriverAvailability(
    val isOnline: Boolean,
    val latitudeE6: Long?,
    val longitudeE6: Long?,
    val lastLocationUpdate: LocalDateTime?
)

data class NewVehicleApplication(
    val driverId: Int,
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int,
    val fuelType: String,
    val insuranceExpiry: LocalDateTime,
    val inspectionExpiry: LocalDateTime,
    val createdAt: LocalDateTime
)

data class VehicleApplicationStatus(
    val id: Int,
    val driverId: Int,
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int,
    val fuelType: String,
    val insuranceExpiry: LocalDateTime,
    val inspectionExpiry: LocalDateTime,
    val verificationStatus: String,
    val isActive: Boolean,
    val createdAt: LocalDateTime,
    val reviewedAt: LocalDateTime? = null,
    val rejectionReason: String? = null
)

enum class VehicleReviewResult { UPDATED, NOT_FOUND, INVALID_STATE, DOCUMENTS_EXPIRED }

interface DriverRepository {
    suspend fun findApplicationByUserId(userId: Int): DriverApplicationStatus?
    suspend fun createApplication(application: NewDriverApplication): DriverApplicationStatus
    suspend fun listApplications(status: String): List<DriverApplicationStatus>
    suspend fun findApplicationForReview(driverId: Int): DriverApplicationReview?
    suspend fun reviewApplication(driverId: Int, reviewerUserId: Int, approved: Boolean, reason: String?, now: LocalDateTime): DriverReviewResult
    suspend fun setAvailability(userId: Int, online: Boolean, latitudeE6: Long?, longitudeE6: Long?, now: LocalDateTime): DriverAvailabilityResult
    suspend fun updateLocation(userId: Int, latitudeE6: Long, longitudeE6: Long, now: LocalDateTime): DriverAvailabilityResult
    suspend fun createVehicleApplication(application: NewVehicleApplication): VehicleApplicationStatus
    suspend fun findVehicleApplicationByUserId(userId: Int): VehicleApplicationStatus?
    suspend fun findVehicleApplicationById(vehicleId: Int): VehicleApplicationStatus?
    suspend fun listVehicleApplications(status: String): List<VehicleApplicationStatus>
    suspend fun reviewVehicle(vehicleId: Int, reviewerUserId: Int, approved: Boolean, reason: String?, now: LocalDateTime): VehicleReviewResult
}

class DuplicateDriverApplicationException : RuntimeException("Driver application details are already in use")
class DuplicateVehicleApplicationException : RuntimeException("A vehicle application already exists or the plate is in use")
