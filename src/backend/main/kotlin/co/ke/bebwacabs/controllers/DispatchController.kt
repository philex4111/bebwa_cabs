package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.repositories.TripRecord
import co.ke.bebwacabs.services.DispatchService
import co.ke.bebwacabs.repositories.TripProgressStep
import kotlinx.serialization.Serializable

class DispatchController(private val dispatchService: DispatchService) {
    suspend fun offers(driverUserId: Int): List<DriverTripOfferResponse> =
        dispatchService.offersForDriver(driverUserId).map { offer ->
            DriverTripOfferResponse(
                tripId = offer.tripId,
                tripType = offer.tripType,
                pickupLatitude = offer.pickupLatitude,
                pickupLongitude = offer.pickupLongitude,
                pickupAddress = offer.pickupAddress,
                pickupLandmark = offer.pickupLandmark,
                dropoffLatitude = offer.dropoffLatitude,
                dropoffLongitude = offer.dropoffLongitude,
                dropoffAddress = offer.dropoffAddress,
                dropoffLandmark = offer.dropoffLandmark,
                distanceToPickupMeters = offer.distanceToPickupMeters,
                estimatedDistanceMeters = offer.estimatedDistanceMeters,
                estimatedDurationSeconds = offer.estimatedDurationSeconds,
                driverNetPayoutMinor = offer.driverNetPayoutMinor,
                paymentMethod = offer.paymentMethod,
                requestedAt = offer.requestedAt,
                scheduledPickupAt = offer.scheduledPickupAt
            )
        }

    suspend fun accept(driverUserId: Int, tripId: Int): DriverTripAcceptedResponse =
        dispatchService.acceptOffer(driverUserId, tripId).toAcceptedResponse()

    suspend fun activeTrip(driverUserId: Int): DriverActiveTripResponse? =
        dispatchService.activeTrip(driverUserId)?.toActiveTripResponse()

    suspend fun enRoute(driverUserId: Int, tripId: Int): DriverTripProgressResponse =
        progress(driverUserId, tripId, TripProgressStep.EN_ROUTE_TO_PICKUP)

    suspend fun arrived(driverUserId: Int, tripId: Int): DriverTripProgressResponse =
        progress(driverUserId, tripId, TripProgressStep.ARRIVED)

    suspend fun start(driverUserId: Int, tripId: Int, request: StartTripRequest): DriverTripProgressResponse =
        progress(driverUserId, tripId, TripProgressStep.STARTED, request.ridePin)

    suspend fun complete(driverUserId: Int, tripId: Int): DriverTripProgressResponse =
        progress(driverUserId, tripId, TripProgressStep.COMPLETED)

    suspend fun cancel(driverUserId: Int, tripId: Int, request: CancelTripRequest): DriverTripProgressResponse =
        dispatchService.cancelTrip(driverUserId, tripId, request.reason).let {
            DriverTripProgressResponse(it.id, it.status, it.updatedAt.toString())
        }

    private suspend fun progress(
        driverUserId: Int,
        tripId: Int,
        step: TripProgressStep,
        ridePin: String? = null
    ): DriverTripProgressResponse = dispatchService.progressTrip(driverUserId, tripId, step, ridePin).let {
        DriverTripProgressResponse(it.id, it.status, it.updatedAt.toString())
    }

    private fun TripRecord.toAcceptedResponse() = DriverTripAcceptedResponse(
        tripId = id,
        status = status,
        pickupAddress = pickupAddress,
        dropoffAddress = dropoffAddress,
        acceptedAt = (acceptedAt ?: updatedAt).toString()
    )

    private fun TripRecord.toActiveTripResponse() = DriverActiveTripResponse(
        tripId = id,
        status = status,
        tripType = tripType,
        pickupLatitude = pickupLatitudeE6 / 1_000_000.0,
        pickupLongitude = pickupLongitudeE6 / 1_000_000.0,
        pickupAddress = pickupAddress,
        pickupLandmark = pickupLandmark,
        dropoffLatitude = dropoffLatitudeE6 / 1_000_000.0,
        dropoffLongitude = dropoffLongitudeE6 / 1_000_000.0,
        dropoffAddress = dropoffAddress,
        dropoffLandmark = dropoffLandmark,
        driverNetPayoutMinor = driverNetPayoutMinor,
        paymentMethod = paymentMethod,
        requestedAt = requestedAt.toString(),
        acceptedAt = acceptedAt?.toString()
    )
}

@Serializable
data class DriverTripOfferResponse(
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

@Serializable
data class DriverTripAcceptedResponse(
    val tripId: Int,
    val status: String,
    val pickupAddress: String,
    val dropoffAddress: String,
    val acceptedAt: String
)

@Serializable
data class StartTripRequest(val ridePin: String)

@Serializable
data class DriverTripProgressResponse(
    val tripId: Int,
    val status: String,
    val updatedAt: String
)

@Serializable
data class DriverActiveTripResponse(
    val tripId: Int,
    val status: String,
    val tripType: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val driverNetPayoutMinor: Long,
    val paymentMethod: String,
    val requestedAt: String,
    val acceptedAt: String?
)
