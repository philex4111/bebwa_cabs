package co.ke.bebwacabs.services

import kotlin.math.ceil
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class GeoCoordinate(val latitude: Double, val longitude: Double)

data class RouteEstimate(
    val distanceMeters: Long,
    val durationSeconds: Long
)

interface RoutingProvider {
    val isConfigured: Boolean
    val isApproximate: Boolean get() = false
    suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate): RouteEstimate
}

class UnconfiguredRoutingProvider : RoutingProvider {
    override val isConfigured: Boolean = false

    override suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate): RouteEstimate {
        throw RoutingProviderNotConfiguredException()
    }
}

/** Road routing through an OSRM-compatible server that the operator has selected and configured. */
class OsrmRoutingProvider(
    private val baseUri: URI,
    allowInsecureLoopback: Boolean = false,
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) : RoutingProvider {
    init {
        val host = baseUri.host?.lowercase()
        val loopback = host in setOf("localhost", "127.0.0.1", "::1", "[::1]")
        require(baseUri.host != null && baseUri.userInfo == null && baseUri.query == null && baseUri.fragment == null) {
            "ROUTING_BASE_URL must be an HTTP(S) origin or path without credentials, query, or fragment"
        }
        require(baseUri.scheme.equals("https", ignoreCase = true) ||
            (allowInsecureLoopback && baseUri.scheme.equals("http", ignoreCase = true) && loopback)
        ) { "ROUTING_BASE_URL must use HTTPS except for a local development server" }
    }

    override val isConfigured: Boolean = true

    override suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate): RouteEstimate =
        withContext(Dispatchers.IO) {
            val url = buildString {
                append(baseUri.toString().trimEnd('/'))
                append("/route/v1/driving/")
                append(origin.longitude).append(',').append(origin.latitude)
                append(';').append(destination.longitude).append(',').append(destination.latitude)
                append("?overview=false&steps=false")
            }
            val request = try {
                HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("Accept", "application/json")
                    .GET()
                    .build()
            } catch (_: IllegalArgumentException) {
                throw RoutingProviderRequestFailedException()
            }
            val response = try {
                client.send(request, HttpResponse.BodyHandlers.ofString())
            } catch (cause: CancellationException) {
                throw cause
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw RoutingProviderRequestFailedException()
            } catch (_: IOException) {
                throw RoutingProviderRequestFailedException()
            }
            if (response.statusCode() !in 200..299) throw RoutingProviderRequestFailedException()

            try {
                val root = json.parseToJsonElement(response.body()).jsonObject
                if (root["code"]?.jsonPrimitive?.content != "Ok") throw RoutingProviderRequestFailedException()
                val route = root["routes"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?: throw RoutingProviderRequestFailedException()
                val distanceMeters = route["distance"]?.jsonPrimitive?.doubleOrNull
                    ?: throw RoutingProviderRequestFailedException()
                val durationSeconds = route["duration"]?.jsonPrimitive?.doubleOrNull
                    ?: throw RoutingProviderRequestFailedException()
                if (!distanceMeters.isFinite() || distanceMeters <= 0.0 ||
                    !durationSeconds.isFinite() || durationSeconds <= 0.0 ||
                    distanceMeters >= Long.MAX_VALUE.toDouble() || durationSeconds >= Long.MAX_VALUE.toDouble()
                ) throw RoutingProviderRequestFailedException()
                RouteEstimate(distanceMeters.roundToLong(), durationSeconds.roundToLong().coerceAtLeast(1))
            } catch (cause: RoutingProviderRequestFailedException) {
                throw cause
            } catch (_: Exception) {
                throw RoutingProviderRequestFailedException()
            }
        }
}

class RoutingProviderRequestFailedException : RuntimeException("Road routing service could not return a route")

/**
 * Development-only estimate for wiring the trip flow before a road-routing provider is selected.
 * It uses great-circle distance and a configurable detour factor; it is not suitable for production
 * dispatch or final fare settlement.
 */
class StraightLineDevelopmentRoutingProvider(
    private val detourFactor: Double = 1.3,
    private val averageSpeedKph: Double = 25.0
) : RoutingProvider {
    init {
        require(detourFactor.isFinite() && detourFactor in 1.0..3.0)
        require(averageSpeedKph.isFinite() && averageSpeedKph in 5.0..80.0)
    }

    override val isConfigured: Boolean = true
    override val isApproximate: Boolean = true

    override suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate): RouteEstimate {
        val distanceMeters = (greatCircleMeters(origin, destination) * detourFactor).toLong()
        require(distanceMeters > 0) { "Route distance must be positive" }
        val durationSeconds = ceil(distanceMeters / (averageSpeedKph * METERS_PER_KILOMETER) * SECONDS_PER_HOUR)
            .toLong()
            .coerceAtLeast(1)
        return RouteEstimate(distanceMeters, durationSeconds)
    }

    private fun greatCircleMeters(a: GeoCoordinate, b: GeoCoordinate): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val deltaLat = lat2 - lat1
        val deltaLon = Math.toRadians(b.longitude - a.longitude)
        val haversine = sin(deltaLat / 2).let { it * it } +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) *
            sin(deltaLon / 2).let { it * it }
        return EARTH_RADIUS_METERS * 2 * kotlin.math.atan2(sqrt(haversine), sqrt(1 - haversine))
    }

    private companion object {
        const val EARTH_RADIUS_METERS = 6_371_000.0
        const val METERS_PER_KILOMETER = 1_000.0
        const val SECONDS_PER_HOUR = 3_600.0
    }
}

class RoutingProviderNotConfiguredException : RuntimeException("Routing provider is not configured")

interface FareTariffProvider {
    fun currentTariff(): FareTariff?
}

class UnconfiguredFareTariffProvider : FareTariffProvider {
    override fun currentTariff(): FareTariff? = null
}

class ConfiguredFareTariffProvider(private val tariff: FareTariff) : FareTariffProvider {
    override fun currentTariff(): FareTariff = tariff
}

class FareTariffNotConfiguredException : RuntimeException("Fare tariff is not configured")
