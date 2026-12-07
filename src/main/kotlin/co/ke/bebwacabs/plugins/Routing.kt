package co.ke.bebwacabs.plugins

import co.ke.bebwacabs.routes.authRoutes
import co.ke.bebwacabs.routes.cityRoutes
import co.ke.bebwacabs.routes.driverRoutes
import co.ke.bebwacabs.routes.healthRoutes
import co.ke.bebwacabs.routes.tripRoutes
import co.ke.bebwacabs.routes.vehicleRoutes
import io.ktor.server.application.*
import io.ktor.server.auth.authenticate
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import io.ktor.http.HttpStatusCode

fun Application.configureRouting() {
    routing {
        configureRateLimiting()

        healthRoutes()

        // Root endpoint
        get("/") {
            call.respondText("Bebwa Cabs API - Hello, World!", status = HttpStatusCode.OK)
        }

        // API routes
        route("/api") {
            cityRoutes()
            authRoutes()
            driverRoutes()
            tripRoutes()
            vehicleRoutes()
        }

        // The temporary echo endpoint is authenticated until trip event channels are implemented.
        authenticate("auth-jwt") {
            webSocket("/ws") {
                for (frame in incoming) {
                    if (frame is Frame.Text) {
                        val text = frame.readText()
                        if (text.length > 4_096) {
                            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Message too large"))
                            return@webSocket
                        }
                        outgoing.send(Frame.Text("YOU SAID: $text"))
                        if (text.equals("bye", ignoreCase = true)) {
                            close(CloseReason(CloseReason.Codes.NORMAL, "Client said BYE"))
                        }
                    }
                }
            }
        }
    }
}
