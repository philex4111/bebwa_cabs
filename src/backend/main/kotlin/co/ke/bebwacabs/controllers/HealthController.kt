package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.services.HealthService
import io.ktor.http.HttpStatusCode

class HealthController(
    private val healthService: HealthService
) {
    suspend fun readiness(): ReadinessResult = if (healthService.isReady()) {
        ReadinessResult(
            statusCode = HttpStatusCode.OK,
            body = ReadinessResponse(status = "ready", database = "available")
        )
    } else {
        ReadinessResult(
            statusCode = HttpStatusCode.ServiceUnavailable,
            body = ReadinessResponse(status = "not_ready", database = "unavailable")
        )
    }
}

data class ReadinessResult(
    val statusCode: HttpStatusCode,
    val body: ReadinessResponse
)

@kotlinx.serialization.Serializable
data class ReadinessResponse(
    val status: String,
    val database: String
)
