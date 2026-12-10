package co.ke.bebwacabs.services

import kotlinx.serialization.Serializable
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

data class WebSocketTicketPrincipal(val userId: Int, val role: String)

@Serializable
data class WebSocketTicketResponse(val ticket: String, val expiresAt: String)

/** Single-use, short-lived tickets for browser WebSocket clients that cannot set Authorization headers. */
class WebSocketTicketStore(
    private val clock: Clock = Clock.systemUTC(),
    private val random: SecureRandom = SecureRandom(),
    private val lifetimeSeconds: Long = 30
) {
    private data class Ticket(val principal: WebSocketTicketPrincipal, val expiresAt: Instant)
    private val tickets = ConcurrentHashMap<String, Ticket>()

    init {
        require(lifetimeSeconds in 5..120)
    }

    fun issue(userId: Int, role: String): WebSocketTicketResponse {
        require(userId > 0 && role in ALLOWED_ROLES)
        val now = clock.instant()
        tickets.entries.removeIf { !it.value.expiresAt.isAfter(now) }
        val token = ByteArray(TOKEN_BYTES).also(random::nextBytes)
            .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val expiresAt = now.plusSeconds(lifetimeSeconds)
        tickets[token] = Ticket(WebSocketTicketPrincipal(userId, role), expiresAt)
        return WebSocketTicketResponse(token, expiresAt.toString())
    }

    fun consume(token: String): WebSocketTicketPrincipal? {
        if (token.length !in 40..64) return null
        val ticket = tickets.remove(token) ?: return null
        return ticket.principal.takeIf { ticket.expiresAt.isAfter(clock.instant()) }
    }

    private companion object {
        const val TOKEN_BYTES = 32
        val ALLOWED_ROLES = setOf("RIDER", "DRIVER", "ADMIN")
    }
}
