package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.repositories.TripRecord
import co.ke.bebwacabs.services.RequestTripCommand
import co.ke.bebwacabs.services.TripService
import kotlinx.serialization.Serializable

class TripController(
    private val tripService: TripService
) {
    suspend fun request(riderId: Int, request: RequestTripRequest): TripResponse {
        val result = tripService.requestTrip(
            riderId,
            RequestTripCommand(
                tripType = request.tripType,
                pickupLatitude = request.pickupLatitude,
                pickupLongitude = request.pickupLongitude,
                pickupAddress = request.pickupAddress,
                pickupLandmark = request.pickupLandmark,
                dropoffLatitude = request.dropoffLatitude,
                dropoffLongitude = request.dropoffLongitude,
                dropoffAddress = request.dropoffAddress,
                dropoffLandmark = request.dropoffLandmark,
                paymentMethod = request.paymentMethod
            )
        )
        return result.trip.toResponse(ridePin = result.ridePin)
    }

    suspend fun get(tripId: Int, riderId: Int): TripResponse =
        tripService.findForRider(tripId, riderId).toResponse()

    suspend fun cancel(tripId: Int, riderId: Int, reason: String? = null): TripResponse =
        tripService.cancelByRider(tripId, riderId, reason).toResponse()

    private fun TripRecord.toResponse(ridePin: String? = null) = TripResponse(
        id = id,
        riderId = riderId,
        driverId = driverId,
        vehicleId = vehicleId,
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
        baseFareMinor = baseFareMinor,
        distanceFareMinor = distanceFareMinor,
        timeFareMinor = timeFareMinor,
        platformFeeMinor = platformFeeMinor,
        driverNetPayoutMinor = driverNetPayoutMinor,
        estimatedDistanceMeters = estimatedDistanceMeters,
        estimatedDurationSeconds = estimatedDurationSeconds,
        paymentMethod = paymentMethod,
        paymentStatus = paymentStatus,
        ridePin = ridePin,
        createdAt = createdAt.toString()
    )
}

@Serializable
data class RequestTripRequest(
    val tripType: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String? = null,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String? = null,
    val paymentMethod: String
)

@Serializable
data class CancelTripRequest(val reason: String? = null)

@Serializable
data class TripResponse(
    val id: Int,
    val riderId: Int,
    val driverId: Int?,
    val vehicleId: Int?,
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
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val platformFeeMinor: Long,
    val driverNetPayoutMinor: Long,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long,
    val paymentMethod: String,
    val paymentStatus: String,
    val ridePin: String?,
    val createdAt: String
)
