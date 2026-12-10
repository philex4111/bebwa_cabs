package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.services.FareEstimateService
import co.ke.bebwacabs.services.GeoCoordinate
import kotlinx.serialization.Serializable

class FareEstimateController(
    private val fareEstimateService: FareEstimateService
) {
    suspend fun estimate(request: FareEstimateRequest): FareEstimateResponse {
        val estimate = fareEstimateService.estimate(
            pickup = GeoCoordinate(request.pickupLatitude, request.pickupLongitude),
            dropoff = GeoCoordinate(request.dropoffLatitude, request.dropoffLongitude)
        )
        val fare = estimate.breakdown
        return FareEstimateResponse(
            distanceMeters = estimate.distanceMeters,
            durationSeconds = estimate.durationSeconds,
            isApproximate = estimate.isApproximate,
            baseFareMinor = fare.baseFareMinor,
            distanceFareMinor = fare.distanceFareMinor,
            timeFareMinor = fare.timeFareMinor,
            minimumFareAdjustmentMinor = fare.minimumFareAdjustmentMinor,
            totalFareMinor = fare.totalFareMinor,
            currency = fare.currency
        )
    }
}

@Serializable
data class FareEstimateRequest(
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val dropoffLatitude: Double,
    val dropoffLongitude: Double
)

@Serializable
data class FareEstimateResponse(
    val distanceMeters: Long,
    val durationSeconds: Long,
    val isApproximate: Boolean,
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val minimumFareAdjustmentMinor: Long,
    val totalFareMinor: Long,
    val currency: String
)
