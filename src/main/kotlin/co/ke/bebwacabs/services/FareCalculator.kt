package co.ke.bebwacabs.services

import java.math.BigDecimal
import java.math.RoundingMode

class FareCalculator {
    fun calculateFare(
        baseFare: Long,
        distanceKm: Double,
        ratePerKm: Long,
        durationMin: Double,
        ratePerMin: Long,
        bonus: Long = 0
    ): Long {
        require(baseFare >= 0) { "baseFare must not be negative" }
        require(distanceKm.isFinite() && distanceKm >= 0) { "distanceKm must be finite and non-negative" }
        require(ratePerKm >= 0) { "ratePerKm must not be negative" }
        require(durationMin.isFinite() && durationMin >= 0) { "durationMin must be finite and non-negative" }
        require(ratePerMin >= 0) { "ratePerMin must not be negative" }
        require(bonus >= 0) { "bonus must not be negative" }

        val distanceCharge = BigDecimal.valueOf(distanceKm)
            .multiply(BigDecimal.valueOf(ratePerKm))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        val timeCharge = BigDecimal.valueOf(durationMin)
            .multiply(BigDecimal.valueOf(ratePerMin))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        return Math.addExact(Math.addExact(Math.addExact(baseFare, distanceCharge), timeCharge), bonus)
    }
}
