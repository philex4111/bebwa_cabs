package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.FareEstimateController
import co.ke.bebwacabs.controllers.FareEstimateRequest
import co.ke.bebwacabs.controllers.RequestTripRequest
import co.ke.bebwacabs.controllers.TripController
import co.ke.bebwacabs.controllers.CancelTripRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.request.receiveNullable
import io.ktor.server.response.respond
import io.ktor.server.routing.*

fun Route.tripRoutes(fareEstimateController: FareEstimateController, tripController: TripController) {
    route("/trips") {
        post("/fare-estimate") {
            call.respond(
                HttpStatusCode.OK,
                fareEstimateController.estimate(call.receive<FareEstimateRequest>())
            )
        }

        authenticate("auth-jwt") {
            post {
                val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                call.respond(HttpStatusCode.Created, tripController.request(userId, call.receive<RequestTripRequest>()))
            }

            get("/{tripId}") {
                val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, tripController.get(tripId, userId))
            }

            post("/{tripId}/cancel") {
                val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asInt()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                val request = call.receiveNullable<CancelTripRequest>()
                call.respond(HttpStatusCode.OK, tripController.cancel(tripId, userId, request?.reason))
            }
        }
    }
}
