package co.ke.bebwacabs.plugins

import io.github.flaxoos.ktor.server.plugins.ratelimiter.*
import io.github.flaxoos.ktor.server.plugins.ratelimiter.implementations.*
import io.ktor.server.routing.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

fun Route.configureRateLimiting() {
    install(RateLimiting) {
        guardAcceptedHandler()
        rateLimiter {
            type = TokenBucket::class
            capacity = 100
            rate = 10.seconds
        }
    }
}

fun Route.configureApiRateLimiting() {
    install(RateLimiting) {
        guardAcceptedHandler()
        rateLimiter {
            type = TokenBucket::class
            capacity = 60
            rate = 1.minutes
        }
    }
}

fun Route.configureAuthRateLimiting() {
    install(RateLimiting) {
        guardAcceptedHandler()
        rateLimiter {
            type = TokenBucket::class
            capacity = 10
            rate = 1.minutes
        }
    }
}

fun Route.configureWebSocketRateLimiting() {
    install(RateLimiting) {
        guardAcceptedHandler()
        rateLimiter {
            type = TokenBucket::class
            capacity = 30
            rate = 1.minutes
        }
    }
}

private fun RateLimitingConfiguration.guardAcceptedHandler() {
    callAcceptedHandler = { result ->
        if (!response.isCommitted && !response.isSent) {
            response.headers.append("X-RateLimit-Remaining", "${result.remaining}")
            response.headers.append("X-RateLimit-Measured-by", result.rateLimiter.callVolumeUnit.name)
        }
    }
}
