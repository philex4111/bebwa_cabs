package co.ke.bebwacabs.repositories

import java.time.LocalDateTime

data class NewTrip(
    val riderId: Int,
    val tripType: String,
    val pickupLatitudeE6: Long,
    val pickupLongitudeE6: Long,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitudeE6: Long,
    val dropoffLongitudeE6: Long,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val totalFareMinor: Long,
    val distanceMeters: Long,
    val durationSeconds: Long,
    val paymentMethod: String,
    val ridePinHash: String,
    val requestedAt: LocalDateTime
)

data class TripRecord(
    val id: Int,
    val riderId: Int,
    val driverId: Int?,
    val vehicleId: Int?,
    val tripType: String,
    val status: String,
    val pickupLatitudeE6: Long,
    val pickupLongitudeE6: Long,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitudeE6: Long,
    val dropoffLongitudeE6: Long,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val platformFeeMinor: Long,
    val driverNetPayoutMinor: Long,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long,
    val paymentMethod: String,
    val paymentStatus: String,
    val requestedAt: LocalDateTime,
    val acceptedAt: LocalDateTime?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

data class TripOfferRecord(
    val tripId: Int,
    val distanceToPickupMeters: Long,
    val tripType: String,
    val pickupLatitudeE6: Long,
    val pickupLongitudeE6: Long,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitudeE6: Long,
    val dropoffLongitudeE6: Long,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long,
    val driverNetPayoutMinor: Long,
    val paymentMethod: String,
    val requestedAt: LocalDateTime,
    val scheduledPickupAt: LocalDateTime? = null
)

enum class TripAcceptanceResult {
    ACCEPTED,
    TRIP_NOT_FOUND,
    TRIP_UNAVAILABLE,
    DRIVER_NOT_READY,
    DRIVER_BUSY,
    TOO_FAR
}

enum class TripProgressStep { EN_ROUTE_TO_PICKUP, ARRIVED, STARTED, COMPLETED }

enum class TripProgressResult { UPDATED, NOT_FOUND, FORBIDDEN, INVALID_TRANSITION, INVALID_PIN, PIN_LOCKED }
enum class TripCancellationResult { UPDATED, NOT_FOUND, FORBIDDEN, INVALID_STATE }

interface TripRepository {
    suspend fun create(request: NewTrip): TripRecord
    suspend fun findById(id: Int): TripRecord?
    suspend fun cancelTrip(
        tripId: Int,
        actorUserId: Int,
        actorType: String,
        reason: String,
        now: LocalDateTime
    ): TripCancellationResult
    suspend fun findOffersForDriver(
        driverUserId: Int,
        now: LocalDateTime,
        locationFreshnessSeconds: Long,
        limit: Int
    ): List<TripOfferRecord>
    suspend fun acceptRequestedTrip(
        tripId: Int,
        driverUserId: Int,
        now: LocalDateTime,
        locationFreshnessSeconds: Long,
        maximumPickupDistanceMeters: Long
    ): TripAcceptanceResult
    suspend fun progressTrip(
        tripId: Int,
        driverUserId: Int,
        step: TripProgressStep,
        now: LocalDateTime,
        ridePinHash: String? = null,
        legacyRidePin: String? = null
    ): TripProgressResult
    suspend fun findActiveTripForDriver(driverUserId: Int): TripRecord?
    suspend fun isActiveTripParticipant(tripId: Int, userId: Int): Boolean
    suspend fun isAssignedDriverOnActiveTrip(tripId: Int, driverUserId: Int): Boolean
}
