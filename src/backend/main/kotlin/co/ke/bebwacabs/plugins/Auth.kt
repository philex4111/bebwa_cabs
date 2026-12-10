package co.ke.bebwacabs.plugins

import co.ke.bebwacabs.services.JwtTokenService
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*

fun Application.configureAuth(): JwtTokenService {
    val jwtSecret = System.getenv("JWT_SECRET")
        ?: System.getProperty("JWT_SECRET")
        ?: throw IllegalStateException("JWT_SECRET must be set in the process environment or a local .env file")
    require(jwtSecret.length >= 32 && !jwtSecret.startsWith("your-", ignoreCase = true)) {
        "JWT_SECRET must be a randomly generated secret with at least 32 characters"
    }
    val jwtIssuer = System.getenv("JWT_ISSUER") ?: System.getProperty("JWT_ISSUER")
        ?: environment.config.property("jwt.issuer").getString()
    val jwtAudience = System.getenv("JWT_AUDIENCE") ?: System.getProperty("JWT_AUDIENCE")
        ?: environment.config.property("jwt.audience").getString()

    val tokenService = JwtTokenService(jwtSecret, jwtIssuer, jwtAudience)

    install(Authentication) {
        jwt("auth-jwt") {
            realm = "bebwa-cabs"
            verifier(tokenService.verifier)
            validate { credential ->
                val userId = credential.payload.getClaim("userId").asInt()
                val role = credential.payload.getClaim("role").asString()
                val subjectId = credential.payload.subject?.toIntOrNull()
                if (userId != null && userId > 0 && subjectId == userId &&
                    role in setOf("RIDER", "DRIVER", "ADMIN") && credential.payload.expiresAt != null
                ) {
                    JWTPrincipal(credential.payload)
                } else null
            }
        }
    }

    return tokenService
}
