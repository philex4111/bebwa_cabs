package co.ke.bebwacabs

import co.ke.bebwacabs.models.ScheduledTrips
import co.ke.bebwacabs.models.TripEvents
import co.ke.bebwacabs.models.Trips
import co.ke.bebwacabs.models.Users
import co.ke.bebwacabs.models.Drivers
import co.ke.bebwacabs.models.Vehicles
import co.ke.bebwacabs.repositories.CancelScheduledTripResult
import co.ke.bebwacabs.repositories.ExposedScheduledTripRepository
import co.ke.bebwacabs.repositories.NewScheduledTrip
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction

class ScheduledTripRepositoryTest {
    @Test
    fun `scheduled booking and trip are created and cancelled atomically`() = runBlocking {
        val database = Database.connect(
            "jdbc:h2:mem:scheduled_trip_${System.nanoTime()};DB_CLOSE_DELAY=-1",
            driver = "org.h2.Driver"
        )
        val now = LocalDateTime.parse("2026-12-09T12:00:00")
        val scheduledAt = LocalDateTime.parse("2026-12-10T05:30:00")
        val dispatchAt = scheduledAt.minusMinutes(15)
        val riderId = transaction(database) {
            SchemaUtils.create(Users, Drivers, Vehicles, Trips, TripEvents, ScheduledTrips)
            Users.insert {
                it[phone] = "+254700000099"
                it[fullName] = "Scheduled Rider"
                it[role] = "RIDER"
                it[isVerified] = 1
                it[createdAt] = now
                it[updatedAt] = now
            }[Users.id]
        }
        val repository = ExposedScheduledTripRepository(database)

        val scheduled = repository.create(
            NewScheduledTrip(
                riderId = riderId,
                tripType = "TOWN_DROP",
                pickupLatitudeE6 = -1_286_389,
                pickupLongitudeE6 = 36_817_223,
                pickupAddress = "Nairobi CBD",
                pickupLandmark = null,
                dropoffLatitudeE6 = -1_300_000,
                dropoffLongitudeE6 = 36_830_000,
                dropoffAddress = "Westlands",
                dropoffLandmark = null,
                scheduledAt = scheduledAt,
                dispatchAvailableAt = dispatchAt,
                baseFareMinor = 10_000,
                distanceFareMinor = 5_000,
                timeFareMinor = 3_000,
                totalFareMinor = 18_000,
                distanceMeters = 5_000,
                durationSeconds = 600,
                paymentMethod = "CASH",
                ridePinHash = "pin-hash",
                createdAt = now
            )
        )

        assertNotNull(scheduled.tripId)
        assertEquals("SCHEDULED", scheduled.status)
        val result = repository.cancelForRider(scheduled.id, riderId, "Changed plans", now)
        assertEquals(CancelScheduledTripResult.UPDATED, result)
        transaction(database) {
            val trip = Trips.selectAll().single()
            val booking = ScheduledTrips.selectAll().single()
            assertEquals("CANCELLED", trip[Trips.status])
            assertEquals("CANCELLED", booking[ScheduledTrips.status])
            assertEquals("pin-hash", trip[Trips.ridePinHash])
            assertEquals(dispatchAt, trip[Trips.requestedAt])
            assertEquals(2, TripEvents.selectAll().count())
        }
    }
}
