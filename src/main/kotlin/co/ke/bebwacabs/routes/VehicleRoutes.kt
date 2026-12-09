package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.VehicleApplicationRequest
import co.ke.bebwacabs.controllers.VehicleController
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*

fun Route.vehicleRoutes(controller: VehicleController) {
    route("/vehicles") {
        authenticate("auth-jwt") {
            post("/applications") {
                val userId = call.authenticatedUserId("DRIVER")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.Created, controller.apply(userId, call.receive<VehicleApplicationRequest>()))
            }

            get("/me/application") {
                val userId = call.authenticatedUserId()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)
                call.respond(HttpStatusCode.OK, controller.status(userId))
            }
        }
    }
}
