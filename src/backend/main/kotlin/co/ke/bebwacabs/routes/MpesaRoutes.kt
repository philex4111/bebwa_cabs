package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.DarajaCallbackAcknowledgement
import co.ke.bebwacabs.controllers.DarajaCallbackEnvelope
import co.ke.bebwacabs.controllers.MpesaController
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

fun Route.mpesaRoutes(controller: MpesaController) {
    route("/payments/mpesa") {
        post("/callback") {
            controller.handleCallback(call.receive<DarajaCallbackEnvelope>())
            call.respond(HttpStatusCode.OK, DarajaCallbackAcknowledgement())
        }
    }

    route("/trips/{tripId}/payment/mpesa") {
        authenticate("auth-jwt") {
            get {
                val riderId = call.authenticatedUserId("RIDER")
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()
                    ?.takeIf { it > 0 }
                    ?: return@get call.respond(HttpStatusCode.BadRequest)
                val status = controller.tripPaymentStatus(riderId, tripId)
                    ?: return@get call.respond(HttpStatusCode.NotFound)
                call.respond(HttpStatusCode.OK, status)
            }

            post("/reconcile") {
                val riderId = call.authenticatedUserId("RIDER")
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()
                    ?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                val status = controller.reconcileTripPayment(riderId, tripId)
                    ?: return@post call.respond(HttpStatusCode.NotFound)
                call.respond(HttpStatusCode.OK, status)
            }

            post {
                val riderId = call.authenticatedUserId("RIDER")
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val tripId = call.parameters["tripId"]?.toIntOrNull()
                    ?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                val idempotencyKey = call.request.headers["Idempotency-Key"].orEmpty()
                call.respond(HttpStatusCode.Accepted, controller.startTripPayment(riderId, tripId, idempotencyKey))
            }
        }
    }
}
