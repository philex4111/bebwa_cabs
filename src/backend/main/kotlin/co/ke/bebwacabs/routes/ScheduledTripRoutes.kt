package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.CancelTripRequest
import co.ke.bebwacabs.controllers.CreateScheduledTripRequest
import co.ke.bebwacabs.controllers.ScheduledTripController
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.request.receiveNullable
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

fun Route.scheduledTripRoutes(controller: ScheduledTripController) {
    authenticate("auth-jwt") {
        route("/scheduled-trips") {
            post {
                val riderId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                call.respond(HttpStatusCode.Created, controller.create(riderId, call.receive<CreateScheduledTripRequest>()))
            }

            get {
                val riderId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val rawLimit = call.request.queryParameters["limit"]
                val limit = if (rawLimit == null) 50 else rawLimit.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, controller.list(riderId, limit))
            }

            get("/{tripId}") {
                val riderId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, controller.get(riderId, tripId))
            }

            post("/{tripId}/cancel") {
                val riderId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                val request = call.receiveNullable<CancelTripRequest>()
                call.respond(HttpStatusCode.OK, controller.cancel(riderId, tripId, request?.reason))
            }
        }
    }
}
