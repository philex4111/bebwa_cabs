package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.DriverRepository
import co.ke.bebwacabs.repositories.DuplicateVehicleApplicationException
import co.ke.bebwacabs.repositories.NewVehicleApplication
import co.ke.bebwacabs.repositories.VehicleApplicationStatus
import co.ke.bebwacabs.repositories.VehicleReviewResult
import co.ke.bebwacabs.repositories.UserRepository
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

data class VehicleApplicationCommand(
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int,
    val fuelType: String,
    val insuranceExpiryDate: String,
    val inspectionExpiryDate: String
)

class VehicleService(
    private val userRepository: UserRepository,
    private val driverRepository: DriverRepository,
    private val clock: Clock = Clock.systemUTC()
) {
    suspend fun apply(userId: Int, command: VehicleApplicationCommand): VehicleApplicationStatus {
        val user = userRepository.findById(userId) ?: throw DriverAccountNotFoundException()
        if (!user.isVerified || user.role != "DRIVER") throw DriverNotApprovedException()
        val driver = driverRepository.findApplicationByUserId(userId) ?: throw DriverProfileNotFoundException()
        if (driver.verificationStatus != "VERIFIED") throw DriverNotApprovedException()

        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        val plate = command.plateNumber.trim().uppercase().replace(" ", "")
        val make = command.make.trim()
        val model = command.model.trim()
        val color = command.color.trim()
        val fuel = command.fuelType.trim().uppercase()
        if (!PLATE_PATTERN.matches(plate)) throw InvalidVehicleApplicationException("Enter a valid registration plate")
        if (make.length !in 1..50 || model.length !in 1..50 || color.length !in 1..30) {
            throw InvalidVehicleApplicationException("Make, model, or color is invalid")
        }
        if (command.year !in MIN_VEHICLE_YEAR..LocalDate.now(clock).year + 1) {
            throw InvalidVehicleApplicationException("Vehicle year is outside the supported range")
        }
        if (command.capacity !in 1..8) throw InvalidVehicleApplicationException("Vehicle capacity must be between 1 and 8")
        if (fuel !in FUEL_TYPES) throw InvalidVehicleApplicationException("Unsupported fuel type")
        val insuranceExpiry = parseExpiry(command.insuranceExpiryDate, "insurance expiry")
        val inspectionExpiry = parseExpiry(command.inspectionExpiryDate, "inspection expiry")
        if (!insuranceExpiry.isAfter(now) || !inspectionExpiry.isAfter(now)) {
            throw InvalidVehicleApplicationException("Insurance and inspection documents must be current")
        }

        try {
            return driverRepository.createVehicleApplication(
                NewVehicleApplication(
                    driverId = driver.id,
                    plateNumber = plate,
                    make = make,
                    model = model,
                    year = command.year,
                    color = color,
                    capacity = command.capacity,
                    fuelType = fuel,
                    insuranceExpiry = insuranceExpiry,
                    inspectionExpiry = inspectionExpiry,
                    createdAt = now
                )
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: DuplicateVehicleApplicationException) {
            throw VehicleApplicationAlreadyExistsException()
        }
    }

    suspend fun status(userId: Int): VehicleApplicationStatus =
        driverRepository.findVehicleApplicationByUserId(userId) ?: throw VehicleApplicationNotFoundException()

    suspend fun pendingApplications(): List<VehicleApplicationStatus> = driverRepository.listVehicleApplications("PENDING")

    suspend fun review(
        vehicleId: Int,
        reviewerUserId: Int,
        approved: Boolean,
        reason: String?
    ): VehicleApplicationStatus {
        val normalizedReason = reason?.trim()?.takeIf(String::isNotEmpty)
        if (!approved && normalizedReason == null) throw InvalidVehicleReviewException("A reason is required when rejecting a vehicle")
        if ((normalizedReason?.length ?: 0) > 500) throw InvalidVehicleReviewException("Review reason must be at most 500 characters")
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (driverRepository.reviewVehicle(vehicleId, reviewerUserId, approved, normalizedReason, now)) {
            VehicleReviewResult.UPDATED -> Unit
            VehicleReviewResult.NOT_FOUND -> throw VehicleApplicationNotFoundException()
            VehicleReviewResult.INVALID_STATE -> throw VehicleApplicationAlreadyReviewedException()
            VehicleReviewResult.DOCUMENTS_EXPIRED -> throw VehicleDocumentsExpiredException()
        }
        val review = driverRepository.findVehicleApplicationById(vehicleId)
            ?: throw VehicleApplicationNotFoundException()
        return review
    }

    private fun parseExpiry(value: String, label: String): LocalDateTime {
        val date = try {
            LocalDate.parse(value)
        } catch (_: DateTimeParseException) {
            throw InvalidVehicleApplicationException("$label must use YYYY-MM-DD format")
        }
        return date.atStartOfDay()
    }

    private companion object {
        const val MIN_VEHICLE_YEAR = 1990
        val PLATE_PATTERN = Regex("^[A-Z]{2,3}[0-9]{3,4}[A-Z]$")
        val FUEL_TYPES = setOf("PETROL", "DIESEL", "HYBRID", "ELECTRIC")
    }
}

class InvalidVehicleApplicationException(message: String) : RuntimeException(message)
class VehicleApplicationAlreadyExistsException : RuntimeException("A vehicle application already exists or the plate is already registered")
class VehicleApplicationNotFoundException : RuntimeException("Vehicle application was not found")
class VehicleApplicationAlreadyReviewedException : RuntimeException("Vehicle application is no longer pending")
class VehicleDocumentsExpiredException : RuntimeException("Vehicle insurance or inspection has expired")
class InvalidVehicleReviewException(message: String) : RuntimeException(message)
