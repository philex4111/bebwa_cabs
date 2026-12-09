package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.DriverApplicationRequest
import co.ke.bebwacabs.controllers.DriverAvailabilityRequest
import co.ke.bebwacabs.controllers.DriverLocationRequest
import co.ke.bebwacabs.controllers.DriverController
import co.ke.bebwacabs.controllers.DispatchController
import co.ke.bebwacabs.controllers.StartTripRequest
import co.ke.bebwacabs.controllers.CancelTripRequest
import co.ke.bebwacabs.controllers.WalletController
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.request.receiveNullable
import io.ktor.server.response.respond
import io.ktor.server.routing.*

fun Route.driverRoutes(controller: DriverController, dispatchController: DispatchController, walletController: WalletController) {
    route("/drivers") {
        authenticate("auth-jwt") {
            post("/applications") {
                val userId = call.authenticatedUserId()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                call.respond(HttpStatusCode.Created, controller.apply(userId, call.receive<DriverApplicationRequest>()))
            }

            get("/me/application") {
                val userId = call.authenticatedUserId()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)
                call.respond(HttpStatusCode.OK, controller.status(userId))
            }

            put("/me/availability") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@put call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.OK, controller.availability(userId, call.receive<DriverAvailabilityRequest>()))
            }

            put("/me/location") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@put call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.OK, controller.updateLocation(userId, call.receive<DriverLocationRequest>()))
            }

            get("/me/trip-offers") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@get call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.OK, dispatchController.offers(userId))
            }

            get("/me/trips/active") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@get call.respond(HttpStatusCode.Forbidden)
                val activeTrip = dispatchController.activeTrip(userId)
                if (activeTrip == null) call.respond(HttpStatusCode.NoContent)
                else call.respond(HttpStatusCode.OK, activeTrip)
            }

            get("/me/wallet") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@get call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.OK, walletController.driverWallet(userId))
            }

            post("/me/trip-offers/{tripId}/accept") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, dispatchController.accept(userId, tripId))
            }

            post("/me/trips/{tripId}/en-route") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, dispatchController.enRoute(userId, tripId))
            }

            post("/me/trips/{tripId}/arrived") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, dispatchController.arrived(userId, tripId))
            }

            post("/me/trips/{tripId}/start") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, dispatchController.start(userId, tripId, call.receive<StartTripRequest>()))
            }

            post("/me/trips/{tripId}/complete") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, dispatchController.complete(userId, tripId))
            }

            post("/me/trips/{tripId}/cancel") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                val request = call.receiveNullable<CancelTripRequest>() ?: CancelTripRequest()
                call.respond(HttpStatusCode.OK, dispatchController.cancel(userId, tripId, request))
            }
        }
    }
}
