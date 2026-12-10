package co.ke.bebwacabs

import co.ke.bebwacabs.services.FareConfiguration
import co.ke.bebwacabs.services.FareEstimateService
import co.ke.bebwacabs.services.GeoCoordinate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class FareConfigurationTest {
    @Test
    fun `development route estimate is approximate and produces positive distance and duration`() = runBlocking {
        val service = FareEstimateService(
            FareConfiguration.routingProvider("development") { name ->
                mapOf("FARE_ROUTING_MODE" to "straight_line_dev")[name]
            },
            FareConfiguration.tariffProvider { name ->
                mapOf(
                    "FARE_BASE_KES" to "100.00",
                    "FARE_RATE_PER_KM_KES" to "50.25",
                    "FARE_RATE_PER_MINUTE_KES" to "3.50",
                    "FARE_MINIMUM_KES" to "150"
                )[name]
            }
        )

        val estimate = service.estimate(GeoCoordinate(-1.286389, 36.817223), GeoCoordinate(-1.300000, 36.830000))

        assertTrue(estimate.distanceMeters > 0)
        assertTrue(estimate.durationSeconds > 0)
        assertTrue(estimate.isApproximate)
        assertEquals("KES", estimate.breakdown.currency)
        assertTrue(estimate.breakdown.totalFareMinor >= 15_000)
    }

    @Test
    fun `development route mode is rejected outside development`() {
        assertFailsWith<IllegalArgumentException> {
            FareConfiguration.routingProvider("production") { "straight_line_dev" }
        }
    }

    @Test
    fun `partial fare configuration is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            FareConfiguration.tariffProvider { name ->
                if (name == "FARE_BASE_KES") "100" else null
            }
        }
    }

    @Test
    fun `fare amounts with more than two decimal places are rejected`() {
        assertFailsWith<IllegalStateException> {
            FareConfiguration.tariffProvider { name ->
                mapOf(
                    "FARE_BASE_KES" to "100.001",
                    "FARE_RATE_PER_KM_KES" to "50",
                    "FARE_RATE_PER_MINUTE_KES" to "3",
                    "FARE_MINIMUM_KES" to "100"
                )[name]
            }
        }
    }
}
