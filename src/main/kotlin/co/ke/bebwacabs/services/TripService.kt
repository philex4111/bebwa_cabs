package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.NewTrip
import co.ke.bebwacabs.repositories.TripRecord
import co.ke.bebwacabs.repositories.TripRepository
import co.ke.bebwacabs.repositories.TripCancellationResult
import co.ke.bebwacabs.repositories.UserRepository
import java.security.SecureRandom
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset

data class RequestTripCommand(
    val tripType: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val paymentMethod: String
)

data class TripRequestResult(val trip: TripRecord, val ridePin: String)

class TripService(
    private val userRepository: UserRepository,
    private val tripRepository: TripRepository,
    private val fareEstimateService: FareEstimateService,
    private val ridePinSecurity: RidePinSecurity,
    private val clock: Clock = Clock.systemUTC()
) {
    suspend fun requestTrip(riderId: Int, command: RequestTripCommand): TripRequestResult {
        val rider = userRepository.findById(riderId) ?: throw TripUserNotFoundException()
        if (rider.role != "RIDER" || !rider.isVerified) throw TripForbiddenException()

        validate(command)
        val estimate = fareEstimateService.estimate(
            GeoCoordinate(command.pickupLatitude, command.pickupLongitude),
            GeoCoordinate(command.dropoffLatitude, command.dropoffLongitude)
        )
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        val ridePin = secureRandom.nextInt(10_000).toString().padStart(4, '0')
        val record = tripRepository.create(
            NewTrip(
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
                baseFareMinor = estimate.breakdown.baseFareMinor,
                distanceFareMinor = estimate.breakdown.distanceFareMinor,
                timeFareMinor = estimate.breakdown.timeFareMinor,
                totalFareMinor = estimate.breakdown.totalFareMinor,
                distanceMeters = estimate.distanceMeters,
                durationSeconds = estimate.durationSeconds,
                paymentMethod = command.paymentMethod,
                ridePinHash = ridePinSecurity.hash(ridePin),
                requestedAt = now
            )
        )
        return TripRequestResult(record, ridePin)
    }

    suspend fun findForRider(tripId: Int, riderId: Int): TripRecord {
        val trip = tripRepository.findById(tripId) ?: throw TripNotFoundException()
        if (trip.riderId != riderId) throw TripForbiddenException()
        return trip
    }

    suspend fun cancelByRider(tripId: Int, riderId: Int, reason: String? = null): TripRecord {
        val normalizedReason = cancellationReason(reason, "Cancelled by rider")
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (tripRepository.cancelTrip(tripId, riderId, "RIDER", normalizedReason, now)) {
            TripCancellationResult.UPDATED -> Unit
            TripCancellationResult.NOT_FOUND -> throw TripNotFoundException()
            TripCancellationResult.FORBIDDEN -> throw TripForbiddenException()
            TripCancellationResult.INVALID_STATE -> throw InvalidTripTransitionException()
        }
        return findForRider(tripId, riderId)
    }

    private fun cancellationReason(reason: String?, fallback: String): String {
        val normalized = reason?.trim()?.takeIf(String::isNotEmpty) ?: fallback
        if (normalized.length > 500) throw InvalidTripCancellationException()
        return normalized
    }

    private fun validate(command: RequestTripCommand) {
        if (command.tripType !in TRIP_TYPES) throw InvalidTripRequestException("Unsupported trip type")
        if (command.paymentMethod !in PAYMENT_METHODS) throw InvalidTripRequestException("Unsupported payment method")
        listOf(command.pickupLatitude, command.dropoffLatitude).forEach {
            if (!it.isFinite() || it !in -90.0..90.0) throw InvalidTripRequestException("Invalid latitude")
        }
        listOf(command.pickupLongitude, command.dropoffLongitude).forEach {
            if (!it.isFinite() || it !in -180.0..180.0) throw InvalidTripRequestException("Invalid longitude")
        }
        if (command.pickupAddress.trim().length !in 1..500 || command.dropoffAddress.trim().length !in 1..500) {
            throw InvalidTripRequestException("Pickup and dropoff addresses are required")
        }
        if ((command.pickupLandmark?.length ?: 0) > 500 || (command.dropoffLandmark?.length ?: 0) > 500) {
            throw InvalidTripRequestException("Landmarks must be at most 500 characters")
        }
        if (command.pickupLatitude == command.dropoffLatitude && command.pickupLongitude == command.dropoffLongitude) {
            throw InvalidTripRequestException("Pickup and dropoff must be different")
        }
    }

    private fun toE6(value: Double): Long = (value * COORDINATE_SCALE).toLong()

    private companion object {
        val secureRandom = SecureRandom()
        const val COORDINATE_SCALE = 1_000_000.0
        val TRIP_TYPES = setOf("TOWN_DROP", "AIRPORT_TRANSFER", "ERRAND")
        val PAYMENT_METHODS = setOf("CASH", "MPESA")
    }
}

class TripUserNotFoundException : RuntimeException("Authenticated user was not found")
class TripNotFoundException : RuntimeException("Trip was not found")
class TripForbiddenException : RuntimeException("You are not allowed to access this trip")
class InvalidTripRequestException(message: String) : RuntimeException(message)
class InvalidTripTransitionException : RuntimeException("Trip cannot be cancelled in its current state")
class InvalidTripCancellationException : RuntimeException("Cancellation reason is too long")
