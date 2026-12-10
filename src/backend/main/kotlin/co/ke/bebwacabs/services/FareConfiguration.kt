package co.ke.bebwacabs.services

import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI

/** Builds explicitly opt-in development estimates and validates rate configuration once at startup. */
object FareConfiguration {
    fun routingProvider(
        appEnvironment: String,
        read: (String) -> String? = ::readSetting
    ): RoutingProvider = when (read("FARE_ROUTING_MODE")?.trim()?.lowercase()) {
        null, "", "disabled" -> UnconfiguredRoutingProvider()
        "straight_line_dev" -> {
            require(appEnvironment.equals("development", ignoreCase = true)) {
                "FARE_ROUTING_MODE=straight_line_dev is only allowed when APP_ENV=development"
            }
            StraightLineDevelopmentRoutingProvider(
                detourFactor = read("FARE_ESTIMATED_DETOUR_FACTOR")?.toDoubleOrNull() ?: 1.3,
                averageSpeedKph = read("FARE_ESTIMATED_SPEED_KPH")?.toDoubleOrNull() ?: 25.0
            )
        }
        "osrm" -> {
            val configuredUrl = read("ROUTING_BASE_URL")?.trim()?.takeIf(String::isNotEmpty)
                ?: throw IllegalStateException("ROUTING_BASE_URL must be configured when FARE_ROUTING_MODE=osrm")
            val baseUri = try {
                URI.create(configuredUrl)
            } catch (_: IllegalArgumentException) {
                throw IllegalStateException("ROUTING_BASE_URL is invalid")
            }
            OsrmRoutingProvider(
                baseUri = baseUri,
                allowInsecureLoopback = appEnvironment.equals("development", ignoreCase = true)
            )
        }
        else -> throw IllegalStateException("FARE_ROUTING_MODE must be disabled, straight_line_dev, or osrm")
    }

    fun tariffProvider(read: (String) -> String? = ::readSetting): FareTariffProvider {
        val names = listOf(
            "FARE_BASE_KES",
            "FARE_RATE_PER_KM_KES",
            "FARE_RATE_PER_MINUTE_KES",
            "FARE_MINIMUM_KES"
        )
        val values = names.map { name -> read(name)?.trim()?.takeIf(String::isNotEmpty) }
        if (values.all { it == null }) return UnconfiguredFareTariffProvider()
        require(values.all { it != null }) {
            "Configure all fare rates: ${names.joinToString(", ")}"
        }
        val amountsMinor = values.mapIndexed { index, value -> toMinorUnits(names[index], value!!) }
        require(amountsMinor[3] > 0) { "FARE_MINIMUM_KES must be greater than zero" }
        return ConfiguredFareTariffProvider(
            FareTariff(
                baseFareMinor = amountsMinor[0],
                ratePerKmMinor = amountsMinor[1],
                ratePerMinuteMinor = amountsMinor[2],
                minimumFareMinor = amountsMinor[3]
            )
        )
    }

    private fun toMinorUnits(name: String, value: String): Long = try {
        BigDecimal(value)
            .movePointRight(2)
            .setScale(0, RoundingMode.UNNECESSARY)
            .longValueExact()
            .also { require(it >= 0) }
    } catch (_: Exception) {
        throw IllegalStateException("$name must be a non-negative KES amount with at most two decimals")
    }

    private fun readSetting(name: String): String? = System.getenv(name) ?: System.getProperty(name)
}
