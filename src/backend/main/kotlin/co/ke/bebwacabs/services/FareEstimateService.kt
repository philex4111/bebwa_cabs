package co.ke.bebwacabs.services

class FareEstimateService(
    private val routingProvider: RoutingProvider,
    private val fareTariffProvider: FareTariffProvider,
    private val fareCalculator: FareCalculator = FareCalculator()
) {
    suspend fun estimate(
        pickup: GeoCoordinate,
        dropoff: GeoCoordinate
    ): FareEstimate {
        validateCoordinate(pickup)
        validateCoordinate(dropoff)

        if (!routingProvider.isConfigured) throw RoutingProviderNotConfiguredException()
        val tariff = fareTariffProvider.currentTariff() ?: throw FareTariffNotConfiguredException()
        val route = routingProvider.estimateRoute(pickup, dropoff)
        val breakdown = fareCalculator.quote(route, tariff)

        return FareEstimate(
            distanceMeters = route.distanceMeters,
            durationSeconds = route.durationSeconds,
            breakdown = breakdown,
            isApproximate = routingProvider.isApproximate
        )
    }

    private fun validateCoordinate(point: GeoCoordinate) {
        if (!point.latitude.isFinite() || point.latitude !in -90.0..90.0 ||
            !point.longitude.isFinite() || point.longitude !in -180.0..180.0
        ) {
            throw InvalidFareRequestException()
        }
    }
}

data class FareEstimate(
    val distanceMeters: Long,
    val durationSeconds: Long,
    val breakdown: FareBreakdown,
    val isApproximate: Boolean = false
)

class InvalidFareRequestException : RuntimeException("Pickup and dropoff coordinates are invalid")
