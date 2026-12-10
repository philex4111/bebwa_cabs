package co.ke.bebwacabs

import co.ke.bebwacabs.services.WebSocketTicketStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull

class WebSocketTicketStoreTest {
    @Test
    fun `ticket is short lived and can only be consumed once`() {
        val store = WebSocketTicketStore(
            clock = Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC)
        )
        val issued = store.issue(42, "RIDER")

        assertEquals("2026-12-09T10:00:30Z", issued.expiresAt)
        assertEquals(42, store.consume(issued.ticket)?.userId)
        assertNull(store.consume(issued.ticket))
    }

    @Test
    fun `expired ticket is rejected`() {
        val clock = MutableClock(Instant.parse("2026-12-09T10:00:00Z"))
        val store = WebSocketTicketStore(clock = clock)
        val ticket = store.issue(7, "DRIVER")
        clock.advanceSeconds(31)
        assertNull(store.consume(ticket.ticket))
    }

    private class MutableClock(private var current: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(current, zone)
        override fun instant(): Instant = current
        fun advanceSeconds(seconds: Long) { current = current.plusSeconds(seconds) }
    }
}
