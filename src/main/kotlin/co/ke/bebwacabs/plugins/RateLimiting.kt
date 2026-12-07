package co.ke.bebwacabs.plugins

import io.github.flaxoos.ktor.server.plugins.ratelimiter.*
import io.github.flaxoos.ktor.server.plugins.ratelimiter.implementations.*
import io.ktor.server.routing.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

fun Route.configureRateLimiting() {
    // Auth endpoints are mounted under /api/auth.
    route("/api/auth") {
        install(RateLimiting) {
            rateLimiter {
                type = TokenBucket::class
                capacity = 10
                rate = 1.minutes
            }
        }
    }

    // API endpoints: moderate limit (60 req/min)
    route("/api") {
        install(RateLimiting) {
            rateLimiter {
                type = TokenBucket::class
                capacity = 60
                rate = 1.minutes
            }
        }
    }

    // WebSocket: lenient limit (30 req/min)
    route("/ws") {
        install(RateLimiting) {
            rateLimiter {
                type = TokenBucket::class
                capacity = 30
                rate = 1.minutes
            }
        }
    }

    // Default fallback for other routes (100 req/10s)
    install(RateLimiting) {
        rateLimiter {
            type = TokenBucket::class
            capacity = 100
            rate = 10.seconds
        }
    }
}
