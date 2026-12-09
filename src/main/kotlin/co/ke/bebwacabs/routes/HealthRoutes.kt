package co.ke.bebwacabs.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.serialization.Serializable
import co.ke.bebwacabs.controllers.HealthController
import co.ke.bebwacabs.repositories.ExposedDatabaseHealthRepository
import co.ke.bebwacabs.services.HealthService
import org.jetbrains.exposed.sql.Database

@Serializable
private data class HealthResponse(val status: String, val timestamp: Long)

fun Route.healthRoutes(database: Database) {
    val controller = HealthController(
        HealthService(ExposedDatabaseHealthRepository(database))
    )

    get("/health") {
        call.respond(HttpStatusCode.OK, HealthResponse("ok", System.currentTimeMillis()))
    }

    get("/health/ready") {
        val result = controller.readiness()
        call.respond(result.statusCode, result.body)
    }
}
