package co.ke.bebwacabs.services

import co.ke.bebwacabs.models.User
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.interfaces.JWTVerifier
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.UUID

data class IssuedAccessToken(
    val value: String,
    val expiresInSeconds: Long
)

class JwtTokenService(
    secret: String,
    private val issuer: String,
    private val audience: String,
    private val lifetime: Duration = Duration.ofMinutes(15)
) {
    private val secretKey = secret
    private val algorithm = Algorithm.HMAC256(secretKey)
    val verifier: JWTVerifier = JWT.require(algorithm)
        .withIssuer(issuer)
        .withAudience(audience)
        .build()

    fun createAccessToken(user: User, now: Instant = Instant.now()): IssuedAccessToken {
        val id = requireNotNull(user.id) { "Cannot create a token for a user without an ID" }
        val expiresAt = now.plus(lifetime)
        val token = JWT.create()
            .withIssuer(issuer)
            .withAudience(audience)
            .withSubject(id.toString())
            .withJWTId(UUID.randomUUID().toString())
            .withClaim("userId", id)
            .withClaim("role", user.role)
            .withIssuedAt(Date.from(now))
            .withExpiresAt(Date.from(expiresAt))
            .sign(algorithm)

        return IssuedAccessToken(token, lifetime.seconds)
    }

    fun createOtpSecurity(): OtpSecurity = OtpSecurity(secretKey)

    fun createRidePinSecurity(): RidePinSecurity = RidePinSecurity(secretKey)
}
