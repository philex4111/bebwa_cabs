package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.repositories.ScheduledTripRecord
import co.ke.bebwacabs.services.RequestScheduledTripCommand
import co.ke.bebwacabs.services.ScheduledTripService
import kotlinx.serialization.Serializable
import java.time.ZoneOffset

class ScheduledTripController(private val service: ScheduledTripService) {
    suspend fun create(riderId: Int, request: CreateScheduledTripRequest): ScheduledTripResponse {
        val result = service.request(
            riderId,
            RequestScheduledTripCommand(
                tripType = request.tripType,
                pickupLatitude = request.pickupLatitude,
                pickupLongitude = request.pickupLongitude,
                pickupAddress = request.pickupAddress,
                pickupLandmark = request.pickupLandmark,
                dropoffLatitude = request.dropoffLatitude,
                dropoffLongitude = request.dropoffLongitude,
                dropoffAddress = request.dropoffAddress,
                dropoffLandmark = request.dropoffLandmark,
                scheduledAt = request.scheduledAt,
                paymentMethod = request.paymentMethod
            )
        )
        return result.scheduledTrip.toResponse().copy(ridePin = result.ridePin)
    }

    suspend fun list(riderId: Int, limit: Int): List<ScheduledTripResponse> =
        service.list(riderId, limit).map { it.toResponse() }

    suspend fun get(riderId: Int, tripId: Int): ScheduledTripResponse =
        service.get(riderId, tripId).toResponse()

    suspend fun cancel(riderId: Int, tripId: Int, reason: String?): ScheduledTripResponse =
        service.cancel(riderId, tripId, reason).toResponse()

    private fun ScheduledTripRecord.toResponse() = ScheduledTripResponse(
        id = id,
        tripId = tripId,
        tripType = tripType,
        status = status,
        pickupLatitude = pickupLatitudeE6 / 1_000_000.0,
        pickupLongitude = pickupLongitudeE6 / 1_000_000.0,
        pickupAddress = pickupAddress,
        pickupLandmark = pickupLandmark,
        dropoffLatitude = dropoffLatitudeE6 / 1_000_000.0,
        dropoffLongitude = dropoffLongitudeE6 / 1_000_000.0,
        dropoffAddress = dropoffAddress,
        dropoffLandmark = dropoffLandmark,
        scheduledAt = scheduledAt.atOffset(ZoneOffset.UTC).toString(),
        estimatedFareMinor = estimatedFareMinor,
        currency = "KES",
        paymentMethod = paymentMethod,
        recurrence = recurrence,
        createdAt = createdAt.atOffset(ZoneOffset.UTC).toString(),
        updatedAt = updatedAt.atOffset(ZoneOffset.UTC).toString()
    )
}

@Serializable
data class CreateScheduledTripRequest(
    val tripType: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String? = null,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String? = null,
    /** ISO-8601 timestamp with offset, for example 2026-12-10T08:30:00+03:00. */
    val scheduledAt: String,
    val paymentMethod: String
)

@Serializable
data class ScheduledTripResponse(
    val id: Int,
    val tripId: Int?,
    val ridePin: String? = null,
    val tripType: String,
    val status: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val scheduledAt: String,
    val estimatedFareMinor: Long,
    val currency: String,
    val paymentMethod: String,
    val recurrence: String,
    val createdAt: String,
    val updatedAt: String
)
