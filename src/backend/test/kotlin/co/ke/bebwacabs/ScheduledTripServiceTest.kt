package co.ke.bebwacabs

import co.ke.bebwacabs.models.User
import co.ke.bebwacabs.repositories.CancelScheduledTripResult
import co.ke.bebwacabs.repositories.NewScheduledTrip
import co.ke.bebwacabs.repositories.ScheduledTripRecord
import co.ke.bebwacabs.repositories.ScheduledTripRepository
import co.ke.bebwacabs.repositories.UserRepository
import co.ke.bebwacabs.services.FareCalculator
import co.ke.bebwacabs.services.FareEstimateService
import co.ke.bebwacabs.services.FareTariff
import co.ke.bebwacabs.services.GeoCoordinate
import co.ke.bebwacabs.services.InvalidScheduledTripRequestException
import co.ke.bebwacabs.services.RequestScheduledTripCommand
import co.ke.bebwacabs.services.RidePinSecurity
import co.ke.bebwacabs.services.RouteEstimate
import co.ke.bebwacabs.services.RoutingProvider
import co.ke.bebwacabs.services.ScheduledTripService
import co.ke.bebwacabs.services.TripForbiddenException
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ScheduledTripServiceTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `one-time booking saves UTC time and backend calculated fare`() = runBlocking {
        val repository = FakeScheduledTripRepository()
        val service = service(repository)

        val result = service.request(7, validCommand("2026-12-10T08:30:00+03:00"))

        assertEquals(LocalDateTime.parse("2026-12-10T05:30:00"), repository.created?.scheduledAt)
        assertEquals(LocalDateTime.parse("2026-12-10T05:15:00"), repository.created?.dispatchAvailableAt)
        assertEquals(18_000L, repository.created?.totalFareMinor)
        assertTrue(RidePinSecurity("test-secret").matches(result.ridePin, repository.created!!.ridePinHash))
        assertEquals(7, result.scheduledTrip.riderId)
        assertEquals(5, result.scheduledTrip.tripId)
        assertEquals("SCHEDULED", result.scheduledTrip.status)
        assertEquals("ONE_TIME", result.scheduledTrip.recurrence)
    }

    @Test
    fun `booking cannot be made by an unverified rider`() = runBlocking {
        val repository = FakeScheduledTripRepository()
        val service = service(repository, verified = false)

        assertFailsWith<TripForbiddenException> {
            runBlocking { service.request(7, validCommand("2026-12-10T08:30:00+03:00")) }
        }
        assertTrue(repository.created == null)
    }

    @Test
    fun `booking rejects timestamps without an explicit UTC offset`() = runBlocking {
        val repository = FakeScheduledTripRepository()
        val service = service(repository)

        assertFailsWith<InvalidScheduledTripRequestException> {
            runBlocking { service.request(7, validCommand("2026-12-10T08:30:00")) }
        }
        assertTrue(repository.created == null)
    }

    private fun service(repository: FakeScheduledTripRepository, verified: Boolean = true): ScheduledTripService {
        val users = object : UserRepository {
            override suspend fun findById(id: Int) =
                if (id == 7) User(id = id, phone = "+254700000007", email = null, fullName = "Rider", role = "RIDER", isVerified = verified) else null
            override suspend fun findByPhone(phone: String): User? = null
            override suspend fun findByEmail(email: String): User? = null
            override suspend fun create(user: User): User = user
            override suspend fun markVerified(id: Int, updatedAt: LocalDateTime): User? = null
        }
        val routing = object : RoutingProvider {
            override val isConfigured = true
            override suspend fun estimateRoute(origin: GeoCoordinate, destination: GeoCoordinate) = RouteEstimate(5_000, 600)
        }
        val fareService = FareEstimateService(
            routingProvider = routing,
            fareTariffProvider = co.ke.bebwacabs.services.ConfiguredFareTariffProvider(
                FareTariff(baseFareMinor = 10_000, ratePerKmMinor = 0, ratePerMinuteMinor = 0, minimumFareMinor = 18_000)
            ),
            fareCalculator = FareCalculator()
        )
        return ScheduledTripService(
            userRepository = users,
            scheduledTripRepository = repository,
            fareEstimateService = fareService,
            ridePinSecurity = RidePinSecurity("test-secret"),
            clock = clock
        )
    }

    private fun validCommand(scheduledAt: String) = RequestScheduledTripCommand(
        tripType = "TOWN_DROP",
        pickupLatitude = -1.286389,
        pickupLongitude = 36.817223,
        pickupAddress = "  Nairobi CBD ",
        pickupLandmark = null,
        dropoffLatitude = -1.300000,
        dropoffLongitude = 36.830000,
        dropoffAddress = "Westlands",
        dropoffLandmark = null,
        scheduledAt = scheduledAt,
        paymentMethod = "CASH"
    )

    private class FakeScheduledTripRepository : ScheduledTripRepository {
        var created: NewScheduledTrip? = null
        private var record: ScheduledTripRecord? = null

        override suspend fun create(request: NewScheduledTrip): ScheduledTripRecord {
            created = request
            return ScheduledTripRecord(
                id = 12,
                riderId = request.riderId,
                tripId = 5,
                tripType = request.tripType,
                status = "SCHEDULED",
                pickupLatitudeE6 = request.pickupLatitudeE6,
                pickupLongitudeE6 = request.pickupLongitudeE6,
                pickupAddress = request.pickupAddress,
                pickupLandmark = request.pickupLandmark,
                dropoffLatitudeE6 = request.dropoffLatitudeE6,
                dropoffLongitudeE6 = request.dropoffLongitudeE6,
                dropoffAddress = request.dropoffAddress,
                dropoffLandmark = request.dropoffLandmark,
                scheduledAt = request.scheduledAt,
                estimatedFareMinor = request.totalFareMinor,
                paymentMethod = request.paymentMethod,
                recurrence = "ONE_TIME",
                createdAt = request.createdAt,
                updatedAt = request.createdAt
            ).also { record = it }
        }

        override suspend fun listForRider(riderId: Int, limit: Int) = record?.takeIf { it.riderId == riderId }?.let(::listOf).orEmpty()
        override suspend fun findForRider(tripId: Int, riderId: Int) = record?.takeIf { it.id == tripId && it.riderId == riderId }
        override suspend fun cancelForRider(tripId: Int, riderId: Int, reason: String, now: LocalDateTime) = CancelScheduledTripResult.NOT_FOUND
    }
}
