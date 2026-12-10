package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.CancelScheduledTripResult
import co.ke.bebwacabs.repositories.NewScheduledTrip
import co.ke.bebwacabs.repositories.ScheduledTripRecord
import co.ke.bebwacabs.repositories.ScheduledTripRepository
import co.ke.bebwacabs.repositories.UserRepository
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

data class RequestScheduledTripCommand(
    val tripType: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val scheduledAt: String,
    val paymentMethod: String
)

data class ScheduledTripCreationResult(val scheduledTrip: ScheduledTripRecord, val ridePin: String)

class ScheduledTripService(
    private val userRepository: UserRepository,
    private val scheduledTripRepository: ScheduledTripRepository,
    private val fareEstimateService: FareEstimateService,
    private val ridePinSecurity: RidePinSecurity,
    private val dispatchLeadMinutes: Long = 15,
    private val clock: Clock = Clock.systemUTC()
) {
    init {
        require(dispatchLeadMinutes in 1..60) { "Scheduled trip dispatch lead must be between 1 and 60 minutes" }
    }

    suspend fun request(riderId: Int, command: RequestScheduledTripCommand): ScheduledTripCreationResult {
        val rider = userRepository.findById(riderId) ?: throw TripUserNotFoundException()
        if (rider.role != "RIDER" || !rider.isVerified) throw TripForbiddenException()

        validate(command)
        val scheduledAt = parseScheduledAt(command.scheduledAt)
        val now = now()
        val minimumLeadTime = java.time.Duration.ofMinutes(maxOf(MINIMUM_BOOKING_LEAD_MINUTES, dispatchLeadMinutes + 5))
        if (scheduledAt.isBefore(now.plus(minimumLeadTime)) || scheduledAt.isAfter(now.plus(MAXIMUM_ADVANCE_TIME))) {
            throw InvalidScheduledTripRequestException(
                "Schedule pickup at least ${minimumLeadTime.toMinutes()} minutes and no more than 90 days ahead"
            )
        }

        val estimate = fareEstimateService.estimate(
            GeoCoordinate(command.pickupLatitude, command.pickupLongitude),
            GeoCoordinate(command.dropoffLatitude, command.dropoffLongitude)
        )
        val ridePin = secureRandom.nextInt(10_000).toString().padStart(4, '0')
        val breakdown = estimate.breakdown
        val scheduledTrip = scheduledTripRepository.create(
            NewScheduledTrip(
                riderId = riderId,
                tripType = command.tripType,
                pickupLatitudeE6 = toE6(command.pickupLatitude),
                pickupLongitudeE6 = toE6(command.pickupLongitude),
                pickupAddress = command.pickupAddress.trim(),
                pickupLandmark = command.pickupLandmark?.trim()?.takeIf(String::isNotEmpty),
                dropoffLatitudeE6 = toE6(command.dropoffLatitude),
                dropoffLongitudeE6 = toE6(command.dropoffLongitude),
                dropoffAddress = command.dropoffAddress.trim(),
                dropoffLandmark = command.dropoffLandmark?.trim()?.takeIf(String::isNotEmpty),
                scheduledAt = scheduledAt,
                dispatchAvailableAt = scheduledAt.minusMinutes(dispatchLeadMinutes),
                baseFareMinor = breakdown.baseFareMinor,
                distanceFareMinor = breakdown.distanceFareMinor,
                timeFareMinor = breakdown.timeFareMinor,
                totalFareMinor = breakdown.totalFareMinor,
                distanceMeters = estimate.distanceMeters,
                durationSeconds = estimate.durationSeconds,
                paymentMethod = command.paymentMethod,
                ridePinHash = ridePinSecurity.hash(ridePin),
                createdAt = now
            )
        )
        return ScheduledTripCreationResult(scheduledTrip, ridePin)
    }

    suspend fun list(riderId: Int, limit: Int): List<ScheduledTripRecord> {
        if (limit !in 1..100) throw InvalidScheduledTripRequestException("Limit must be between 1 and 100")
        return scheduledTripRepository.listForRider(riderId, limit)
    }

    suspend fun get(riderId: Int, tripId: Int): ScheduledTripRecord =
        scheduledTripRepository.findForRider(tripId, riderId) ?: throw ScheduledTripNotFoundException()

    suspend fun cancel(riderId: Int, tripId: Int, reason: String?): ScheduledTripRecord {
        val normalizedReason = reason?.trim()?.takeIf(String::isNotEmpty) ?: "Cancelled by rider"
        if (normalizedReason.length > 500) throw InvalidScheduledTripRequestException("Cancellation reason must be at most 500 characters")
        when (scheduledTripRepository.cancelForRider(tripId, riderId, normalizedReason, now())) {
            CancelScheduledTripResult.UPDATED -> Unit
            CancelScheduledTripResult.NOT_FOUND -> throw ScheduledTripNotFoundException()
            CancelScheduledTripResult.INVALID_STATE -> throw ScheduledTripInvalidStateException()
        }
        return get(riderId, tripId)
    }

    private fun validate(command: RequestScheduledTripCommand) {
        if (command.tripType !in TRIP_TYPES) throw InvalidScheduledTripRequestException("Unsupported trip type")
        if (command.paymentMethod !in PAYMENT_METHODS) throw InvalidScheduledTripRequestException("Unsupported payment method")
        listOf(command.pickupLatitude, command.dropoffLatitude).forEach {
            if (!it.isFinite() || it !in -90.0..90.0) throw InvalidScheduledTripRequestException("Invalid latitude")
        }
        listOf(command.pickupLongitude, command.dropoffLongitude).forEach {
            if (!it.isFinite() || it !in -180.0..180.0) throw InvalidScheduledTripRequestException("Invalid longitude")
        }
        if (command.pickupAddress.trim().length !in 1..500 || command.dropoffAddress.trim().length !in 1..500) {
            throw InvalidScheduledTripRequestException("Pickup and dropoff addresses are required")
        }
        if ((command.pickupLandmark?.length ?: 0) > 500 || (command.dropoffLandmark?.length ?: 0) > 500) {
            throw InvalidScheduledTripRequestException("Landmarks must be at most 500 characters")
        }
        if (command.pickupLatitude == command.dropoffLatitude && command.pickupLongitude == command.dropoffLongitude) {
            throw InvalidScheduledTripRequestException("Pickup and dropoff must be different")
        }
        parseScheduledAt(command.scheduledAt)
    }

    private fun parseScheduledAt(value: String): LocalDateTime = try {
        OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime()
    } catch (_: DateTimeParseException) {
        throw InvalidScheduledTripRequestException("scheduledAt must be an ISO-8601 date-time with a UTC offset")
    }

    private fun toE6(value: Double): Long = (value * COORDINATE_SCALE).toLong()
    private fun now(): LocalDateTime = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)

    private companion object {
        const val COORDINATE_SCALE = 1_000_000.0
        const val MINIMUM_BOOKING_LEAD_MINUTES = 30L
        val MAXIMUM_ADVANCE_TIME = java.time.Duration.ofDays(90)
        val TRIP_TYPES = setOf("TOWN_DROP", "AIRPORT_TRANSFER", "ERRAND")
        val PAYMENT_METHODS = setOf("CASH", "MPESA")
        val secureRandom = SecureRandom()
    }
}

class InvalidScheduledTripRequestException(message: String) : RuntimeException(message)
class ScheduledTripNotFoundException : RuntimeException("Scheduled trip was not found")
class ScheduledTripInvalidStateException : RuntimeException("Scheduled trip can no longer be cancelled")
