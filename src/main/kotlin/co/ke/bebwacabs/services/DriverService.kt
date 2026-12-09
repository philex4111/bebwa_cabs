package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.DriverApplicationStatus
import co.ke.bebwacabs.repositories.DriverApplicationReview
import co.ke.bebwacabs.repositories.DriverRepository
import co.ke.bebwacabs.repositories.DriverReviewResult
import co.ke.bebwacabs.repositories.DriverAvailabilityResult
import co.ke.bebwacabs.repositories.DuplicateDriverApplicationException
import co.ke.bebwacabs.repositories.NewDriverApplication
import co.ke.bebwacabs.repositories.UserRepository
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

data class DriverApplicationCommand(
    val licenseNumber: String,
    val licenseExpiryDate: String,
    val psvBadgeNumber: String?,
    val psvBadgeExpiryDate: String?,
    val nationalId: String
)

class DriverService(
    private val userRepository: UserRepository,
    private val driverRepository: DriverRepository,
    private val piiCipher: DriverPiiCipher?,
    private val clock: Clock = Clock.systemUTC()
) {
    suspend fun apply(userId: Int, command: DriverApplicationCommand): DriverApplicationStatus {
        val user = userRepository.findById(userId) ?: throw DriverAccountNotFoundException()
        if (!user.isVerified) throw DriverAccountNotVerifiedException()
        if (user.role != "RIDER") throw DriverAccountNotEligibleException()
        if (driverRepository.findApplicationByUserId(userId) != null) throw DriverApplicationAlreadyExistsException()
        val cipher = piiCipher ?: throw DriverPiiProtectionNotConfiguredException()

        val licenseNumber = command.licenseNumber.trim().uppercase()
        val nationalId = command.nationalId.trim()
        val psvBadgeNumber = command.psvBadgeNumber?.trim()?.uppercase()?.takeIf(String::isNotEmpty)
        val licenseExpiry = parseExpiry(command.licenseExpiryDate, "license expiry")
        val psvBadgeExpiry = command.psvBadgeExpiryDate?.takeIf(String::isNotBlank)
            ?.let { parseExpiry(it, "PSV badge expiry") }

        if (!LICENSE_PATTERN.matches(licenseNumber)) throw InvalidDriverApplicationException("Enter a valid licence number")
        if (!NATIONAL_ID_PATTERN.matches(nationalId)) throw InvalidDriverApplicationException("Enter a valid national ID")
        if (psvBadgeNumber != null && !PSV_PATTERN.matches(psvBadgeNumber)) {
            throw InvalidDriverApplicationException("Enter a valid PSV badge number")
        }
        if ((psvBadgeNumber == null) != (psvBadgeExpiry == null)) {
            throw InvalidDriverApplicationException("PSV badge number and expiry must be provided together")
        }

        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        if (!licenseExpiry.isAfter(now)) throw InvalidDriverApplicationException("Driving licence must not be expired")
        if (psvBadgeExpiry != null && !psvBadgeExpiry.isAfter(now)) {
            throw InvalidDriverApplicationException("PSV badge must not be expired")
        }

        val application = try {
            driverRepository.createApplication(
                NewDriverApplication(
                    userId = userId,
                    encryptedLicenseNumber = cipher.encrypt(licenseNumber),
                    licenseNumberHash = cipher.blindIndex(licenseNumber),
                    licenseExpiry = licenseExpiry,
                    encryptedPsvBadgeNumber = psvBadgeNumber?.let(cipher::encrypt),
                    psvBadgeNumberHash = psvBadgeNumber?.let(cipher::blindIndex),
                    psvBadgeExpiry = psvBadgeExpiry,
                    encryptedNationalId = cipher.encrypt(nationalId),
                    nationalIdHash = cipher.blindIndex(nationalId),
                    createdAt = now
                )
            )
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: DuplicateDriverApplicationException) {
            throw DriverApplicationDetailsInUseException()
        }
        return application
    }

    suspend fun applicationStatus(userId: Int): DriverApplicationStatus =
        driverRepository.findApplicationByUserId(userId) ?: throw DriverApplicationNotFoundException()

    suspend fun setAvailability(userId: Int, online: Boolean, latitude: Double?, longitude: Double?): Boolean {
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        val latitudeE6: Long?
        val longitudeE6: Long?
        if (online) {
            val lat = latitude ?: throw InvalidDriverLocationException()
            val lon = longitude ?: throw InvalidDriverLocationException()
            validateLocation(lat, lon)
            latitudeE6 = (lat * COORDINATE_SCALE).toLong()
            longitudeE6 = (lon * COORDINATE_SCALE).toLong()
        } else {
            latitudeE6 = null
            longitudeE6 = null
        }

        return when (driverRepository.setAvailability(userId, online, latitudeE6, longitudeE6, now)) {
            DriverAvailabilityResult.UPDATED -> online
            DriverAvailabilityResult.NOT_FOUND -> throw DriverProfileNotFoundException()
            DriverAvailabilityResult.NOT_APPROVED -> throw DriverNotApprovedException()
            DriverAvailabilityResult.VEHICLE_NOT_READY -> throw DriverVehicleNotReadyException()
            DriverAvailabilityResult.OFFLINE -> throw DriverNotOnlineException()
        }
    }

    suspend fun updateLocation(userId: Int, latitude: Double, longitude: Double) {
        validateLocation(latitude, longitude)
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (driverRepository.updateLocation(
            userId,
            (latitude * COORDINATE_SCALE).toLong(),
            (longitude * COORDINATE_SCALE).toLong(),
            now
        )) {
            DriverAvailabilityResult.UPDATED -> Unit
            DriverAvailabilityResult.NOT_FOUND -> throw DriverProfileNotFoundException()
            DriverAvailabilityResult.NOT_APPROVED -> throw DriverNotApprovedException()
            DriverAvailabilityResult.VEHICLE_NOT_READY -> throw DriverVehicleNotReadyException()
            DriverAvailabilityResult.OFFLINE -> throw DriverNotOnlineException()
        }
    }

    suspend fun pendingApplications(): List<DriverApplicationStatus> = driverRepository.listApplications("PENDING")

    suspend fun reviewDetails(driverId: Int): DriverApplicationReviewResponse {
        val cipher = piiCipher ?: throw DriverPiiProtectionNotConfiguredException()
        val review = driverRepository.findApplicationForReview(driverId) ?: throw DriverApplicationNotFoundException()
        return DriverApplicationReviewResponse(
            id = review.id,
            userId = review.userId,
            licenseNumber = cipher.decrypt(review.encryptedLicenseNumber),
            licenseExpiry = review.licenseExpiry.toString(),
            psvBadgeNumber = review.encryptedPsvBadgeNumber?.let(cipher::decrypt),
            psvBadgeExpiry = review.psvBadgeExpiry?.toString(),
            nationalId = cipher.decrypt(review.encryptedNationalId),
            status = review.verificationStatus,
            submittedAt = review.createdAt.toString()
        )
    }

    suspend fun reviewApplication(
        driverId: Int,
        reviewerUserId: Int,
        approved: Boolean,
        reason: String?
    ): DriverApplicationStatus {
        val normalizedReason = reason?.trim()?.takeIf(String::isNotEmpty)
        if (!approved && normalizedReason == null) throw InvalidDriverReviewException("A reason is required when rejecting an application")
        if (normalizedReason != null && normalizedReason.length > 500) throw InvalidDriverReviewException("Review reason must be at most 500 characters")
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (driverRepository.reviewApplication(driverId, reviewerUserId, approved, normalizedReason, now)) {
            DriverReviewResult.UPDATED -> Unit
            DriverReviewResult.NOT_FOUND -> throw DriverApplicationNotFoundException()
            DriverReviewResult.INVALID_STATE -> throw DriverApplicationAlreadyReviewedException()
            DriverReviewResult.DOCUMENTS_EXPIRED -> throw DriverDocumentsExpiredException()
        }
        val reviewed = driverRepository.findApplicationForReview(driverId) ?: throw DriverApplicationNotFoundException()
        return driverRepository.findApplicationByUserId(reviewed.userId) ?: throw DriverApplicationNotFoundException()
    }

    private fun parseExpiry(value: String, label: String): LocalDateTime {
        val date = try {
            LocalDate.parse(value)
        } catch (_: DateTimeParseException) {
            throw InvalidDriverApplicationException("$label must use YYYY-MM-DD format")
        }
        return date.atStartOfDay()
    }

    private fun validateLocation(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || latitude !in -90.0..90.0 || !longitude.isFinite() || longitude !in -180.0..180.0) {
            throw InvalidDriverLocationException()
        }
    }

    private companion object {
        val LICENSE_PATTERN = Regex("^[A-Z0-9/-]{4,50}$")
        val NATIONAL_ID_PATTERN = Regex("^[0-9]{7,10}$")
        val PSV_PATTERN = Regex("^[A-Z0-9/-]{2,50}$")
        const val COORDINATE_SCALE = 1_000_000.0
    }
}

class DriverAccountNotFoundException : RuntimeException("Account was not found")
class DriverAccountNotVerifiedException : RuntimeException("Verify your phone before applying as a driver")
class DriverAccountNotEligibleException : RuntimeException("This account cannot submit a driver application")
class DriverApplicationAlreadyExistsException : RuntimeException("A driver application already exists")
class DriverApplicationDetailsInUseException : RuntimeException("Driver application details are already in use")
class DriverApplicationNotFoundException : RuntimeException("Driver application was not found")
class DriverPiiProtectionNotConfiguredException : RuntimeException("Driver identity protection is not configured")
class InvalidDriverApplicationException(message: String) : RuntimeException(message)
class DriverProfileNotFoundException : RuntimeException("Driver profile was not found")
class DriverNotApprovedException : RuntimeException("Driver account is not approved")
class DriverVehicleNotReadyException : RuntimeException("An approved vehicle with current documents is required to go online")
class DriverNotOnlineException : RuntimeException("Driver must be online to update location")
class InvalidDriverLocationException : RuntimeException("Valid latitude and longitude are required")
class InvalidDriverReviewException(message: String) : RuntimeException(message)
class DriverApplicationAlreadyReviewedException : RuntimeException("Driver application is no longer pending")
class DriverDocumentsExpiredException : RuntimeException("Driver documents have expired and cannot be approved")

data class DriverApplicationReviewResponse(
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
