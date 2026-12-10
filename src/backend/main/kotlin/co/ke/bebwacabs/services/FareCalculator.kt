package co.ke.bebwacabs.services

import java.math.BigDecimal
import java.math.RoundingMode

/** Rates are expressed in the currency's minor unit (for KES, cents). */
data class FareTariff(
    val baseFareMinor: Long,
    val ratePerKmMinor: Long,
    val ratePerMinuteMinor: Long,
    val minimumFareMinor: Long,
    val currency: String = "KES"
) {
    init {
        require(baseFareMinor >= 0)
        require(ratePerKmMinor >= 0)
        require(ratePerMinuteMinor >= 0)
        require(minimumFareMinor >= 0)
        require(currency.matches(Regex("[A-Z]{3}")))
    }
}

data class FareBreakdown(
    val baseFareMinor: Long,
    val distanceFareMinor: Long,
    val timeFareMinor: Long,
    val minimumFareAdjustmentMinor: Long,
    val totalFareMinor: Long,
    val currency: String
)

class FareCalculator {
    fun quote(route: RouteEstimate, tariff: FareTariff): FareBreakdown {
        require(route.distanceMeters > 0) { "Route distance must be positive" }
        require(route.durationSeconds > 0) { "Route duration must be positive" }

        val distanceFare = BigDecimal.valueOf(route.distanceMeters)
            .multiply(BigDecimal.valueOf(tariff.ratePerKmMinor))
            .divide(METERS_PER_KILOMETER, 0, RoundingMode.HALF_UP)
            .longValueExact()

        val timeFare = BigDecimal.valueOf(route.durationSeconds)
            .multiply(BigDecimal.valueOf(tariff.ratePerMinuteMinor))
            .divide(SECONDS_PER_MINUTE, 0, RoundingMode.HALF_UP)
            .longValueExact()

        val subtotal = Math.addExact(
            Math.addExact(tariff.baseFareMinor, distanceFare),
            timeFare
        )
        val minimumAdjustment = (tariff.minimumFareMinor - subtotal).coerceAtLeast(0)
        val total = Math.addExact(subtotal, minimumAdjustment)

        return FareBreakdown(
            baseFareMinor = tariff.baseFareMinor,
            distanceFareMinor = distanceFare,
            timeFareMinor = timeFare,
            minimumFareAdjustmentMinor = minimumAdjustment,
            totalFareMinor = total,
            currency = tariff.currency
        )
    }

    private companion object {
        val METERS_PER_KILOMETER = BigDecimal.valueOf(1_000)
        val SECONDS_PER_MINUTE = BigDecimal.valueOf(60)
    }
}
