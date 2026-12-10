package co.ke.bebwacabs.repositories

import java.time.LocalDateTime

data class NewScheduledTrip(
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
    val scheduledAt: LocalDateTime,
    val dispatchAvailableAt: LocalDateTime,
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val totalFareMinor: Long,
    val distanceMeters: Long,
    val durationSeconds: Long,
    val paymentMethod: String,
    val ridePinHash: String,
    val createdAt: LocalDateTime
)

data class ScheduledTripRecord(
    val id: Int,
    val riderId: Int,
    val tripId: Int?,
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
    val scheduledAt: LocalDateTime,
    val estimatedFareMinor: Long,
    val paymentMethod: String,
    val recurrence: String,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
)

enum class CancelScheduledTripResult { UPDATED, NOT_FOUND, INVALID_STATE }

interface ScheduledTripRepository {
    suspend fun create(request: NewScheduledTrip): ScheduledTripRecord
    suspend fun listForRider(riderId: Int, limit: Int): List<ScheduledTripRecord>
    suspend fun findForRider(tripId: Int, riderId: Int): ScheduledTripRecord?
    suspend fun cancelForRider(
        tripId: Int,
        riderId: Int,
        reason: String,
        now: LocalDateTime
    ): CancelScheduledTripResult
}
