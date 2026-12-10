package co.ke.bebwacabs

import co.ke.bebwacabs.services.TripTrackingHub
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class TripTrackingHubTest {
    @Test
    fun `location updates are isolated by trip and delivered to subscribers`() = runBlocking {
        val hub = TripTrackingHub()
        val tripOne = hub.subscribe(1)
        val tripTwo = hub.subscribe(2)
        try {
            hub.publish(1, -1.28, 36.82)

            val event = tripOne.receive()
            assertEquals("driver_location", event.type)
            assertEquals(1, event.tripId)
            assertEquals(-1.28, event.latitude)
            assertEquals(36.82, event.longitude)
            assertEquals(false, tripTwo.tryReceive().isSuccess)
        } finally {
            hub.unsubscribe(1, tripOne)
            hub.unsubscribe(2, tripTwo)
        }
    }
}
