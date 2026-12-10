package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.TripAcceptanceResult
import co.ke.bebwacabs.repositories.TripCancellationResult
import co.ke.bebwacabs.repositories.TripOfferRecord
import co.ke.bebwacabs.repositories.TripRecord
import co.ke.bebwacabs.repositories.TripRepository
import co.ke.bebwacabs.repositories.TripProgressResult
import co.ke.bebwacabs.repositories.TripProgressStep
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset

data class DriverTripOffer(
    val tripId: Int,
    val tripType: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val distanceToPickupMeters: Long,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long,
    val driverNetPayoutMinor: Long,
    val paymentMethod: String,
    val requestedAt: String,
    val scheduledPickupAt: String?
)

class DispatchService(
    private val tripRepository: TripRepository,
    private val ridePinSecurity: RidePinSecurity,
    private val clock: Clock = Clock.systemUTC()
) {
    suspend fun offersForDriver(driverUserId: Int): List<DriverTripOffer> {
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        return tripRepository.findOffersForDriver(
            driverUserId = driverUserId,
            now = now,
            locationFreshnessSeconds = LOCATION_FRESHNESS_SECONDS,
            limit = OFFER_CANDIDATE_LIMIT
        ).map { it.toOffer() }
            .sortedBy(DriverTripOffer::distanceToPickupMeters)
    }

    suspend fun acceptOffer(driverUserId: Int, tripId: Int): TripRecord {
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (tripRepository.acceptRequestedTrip(
            tripId = tripId,
            driverUserId = driverUserId,
            now = now,
            locationFreshnessSeconds = LOCATION_FRESHNESS_SECONDS,
            maximumPickupDistanceMeters = MAX_PICKUP_DISTANCE_METERS
        )) {
            TripAcceptanceResult.ACCEPTED -> Unit
            TripAcceptanceResult.TRIP_NOT_FOUND -> throw TripOfferNotFoundException()
            TripAcceptanceResult.TRIP_UNAVAILABLE -> throw TripOfferUnavailableException()
            TripAcceptanceResult.DRIVER_NOT_READY -> throw DriverDispatchNotReadyException()
            TripAcceptanceResult.DRIVER_BUSY -> throw DriverAlreadyHasActiveTripException()
            TripAcceptanceResult.TOO_FAR -> throw TripOfferOutOfRangeException()
        }
        return tripRepository.findById(tripId) ?: throw TripOfferNotFoundException()
    }

    suspend fun progressTrip(driverUserId: Int, tripId: Int, step: TripProgressStep, ridePin: String? = null): TripRecord {
        val pinHash = if (step == TripProgressStep.STARTED) {
            val pin = ridePin ?: throw InvalidRidePinException()
            if (!RIDE_PIN_PATTERN.matches(pin)) throw InvalidRidePinException()
            ridePinSecurity.hash(pin)
        } else {
            null
        }
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (tripRepository.progressTrip(
            tripId = tripId,
            driverUserId = driverUserId,
            step = step,
            now = now,
            ridePinHash = pinHash,
            legacyRidePin = ridePin
        )) {
            TripProgressResult.UPDATED -> Unit
            TripProgressResult.NOT_FOUND -> throw TripOfferNotFoundException()
            TripProgressResult.FORBIDDEN -> throw TripDriverForbiddenException()
            TripProgressResult.INVALID_TRANSITION -> throw InvalidTripProgressException()
            TripProgressResult.INVALID_PIN -> throw RidePinVerificationFailedException()
            TripProgressResult.PIN_LOCKED -> throw RidePinAttemptsExceededException()
        }
        return tripRepository.findById(tripId) ?: throw TripOfferNotFoundException()
    }

    suspend fun activeTrip(driverUserId: Int): TripRecord? = tripRepository.findActiveTripForDriver(driverUserId)

    suspend fun cancelTrip(driverUserId: Int, tripId: Int, reason: String?): TripRecord {
        val normalizedReason = reason?.trim()?.takeIf(String::isNotEmpty) ?: "Cancelled by driver"
        if (normalizedReason.length > MAX_CANCELLATION_REASON_LENGTH) throw InvalidTripCancellationException()
        val now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        when (tripRepository.cancelTrip(tripId, driverUserId, "DRIVER", normalizedReason, now)) {
            TripCancellationResult.UPDATED -> Unit
            TripCancellationResult.NOT_FOUND -> throw TripOfferNotFoundException()
            TripCancellationResult.FORBIDDEN -> throw TripDriverForbiddenException()
            TripCancellationResult.INVALID_STATE -> throw InvalidTripProgressException()
        }
        return tripRepository.findById(tripId) ?: throw TripOfferNotFoundException()
    }

    private fun TripOfferRecord.toOffer() = DriverTripOffer(
            tripId = tripId,
            tripType = tripType,
            pickupLatitude = pickupLatitudeE6 / COORDINATE_SCALE,
            pickupLongitude = pickupLongitudeE6 / COORDINATE_SCALE,
            pickupAddress = pickupAddress,
            pickupLandmark = pickupLandmark,
            dropoffLatitude = dropoffLatitudeE6 / COORDINATE_SCALE,
            dropoffLongitude = dropoffLongitudeE6 / COORDINATE_SCALE,
            dropoffAddress = dropoffAddress,
            dropoffLandmark = dropoffLandmark,
            distanceToPickupMeters = distanceToPickupMeters,
            estimatedDistanceMeters = estimatedDistanceMeters,
            estimatedDurationSeconds = estimatedDurationSeconds,
            driverNetPayoutMinor = driverNetPayoutMinor,
            paymentMethod = paymentMethod,
            requestedAt = requestedAt.toString(),
            scheduledPickupAt = scheduledPickupAt?.atOffset(ZoneOffset.UTC)?.toString()
        )

    private companion object {
        const val LOCATION_FRESHNESS_SECONDS = 120L
        const val MAX_PICKUP_DISTANCE_METERS = 10_000L
        const val OFFER_CANDIDATE_LIMIT = 200
        const val COORDINATE_SCALE = 1_000_000.0
        const val MAX_CANCELLATION_REASON_LENGTH = 500
        val RIDE_PIN_PATTERN = Regex("^[0-9]{4}$")
    }
}

class TripOfferNotFoundException : RuntimeException("Trip offer was not found")
class TripOfferUnavailableException : RuntimeException("Trip offer is no longer available")
class DriverDispatchNotReadyException : RuntimeException("Driver is not eligible to accept trips")
class DriverAlreadyHasActiveTripException : RuntimeException("Driver already has an active trip")
class TripOfferOutOfRangeException : RuntimeException("Trip pickup is outside the driver's offer range")
class TripDriverForbiddenException : RuntimeException("Driver does not own this trip")
class InvalidTripProgressException : RuntimeException("Trip cannot move to that status")
class InvalidRidePinException : RuntimeException("Ride PIN must be four digits")
class RidePinVerificationFailedException : RuntimeException("Ride PIN did not match")
class RidePinAttemptsExceededException : RuntimeException("Ride PIN verification is locked after too many attempts")
