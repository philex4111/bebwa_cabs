package co.ke.bebwacabs.services

data class GeoCoordinate(val latitude: Double, val longitude: Double)

data class RouteEstimate(
    val distanceMeters: Long,
    val durationSeconds: Long
)

interface RoutingProvider {
    val isConfigured: Boolean
    suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate): RouteEstimate
}

class UnconfiguredRoutingProvider : RoutingProvider {
    override val isConfigured: Boolean = false

    override suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate): RouteEstimate {
        throw RoutingProviderNotConfiguredException()
    }
}

class RoutingProviderNotConfiguredException : RuntimeException("Routing provider is not configured")

interface FareTariffProvider {
    fun currentTariff(): FareTariff?
}

class UnconfiguredFareTariffProvider : FareTariffProvider {
    override fun currentTariff(): FareTariff? = null
}

class FareTariffNotConfiguredException : RuntimeException("Fare tariff is not configured")
