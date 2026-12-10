package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.AdminController
import co.ke.bebwacabs.controllers.DriverReviewRequest
import co.ke.bebwacabs.controllers.VehicleReviewRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*

fun Route.adminRoutes(controller: AdminController) {
    authenticate("auth-jwt") {
        route("/admin") {
            get("/driver-applications") {
                if (call.authenticatedUserId("ADMIN") == null) return@get call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.OK, controller.pendingDriverApplications())
            }

            get("/driver-applications/{driverId}") {
                if (call.authenticatedUserId("ADMIN") == null) return@get call.respond(HttpStatusCode.Forbidden)
                val driverId = call.parameters["driverId"]?.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, controller.driverApplication(driverId))
            }

            post("/driver-applications/{driverId}/review") {
                val adminId = call.authenticatedUserId("ADMIN")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val driverId = call.parameters["driverId"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, controller.reviewDriver(driverId, adminId, call.receive<DriverReviewRequest>()))
            }

            get("/vehicle-applications") {
                if (call.authenticatedUserId("ADMIN") == null) return@get call.respond(HttpStatusCode.Forbidden)
                call.respond(HttpStatusCode.OK, controller.pendingVehicleApplications())
            }

            post("/vehicle-applications/{vehicleId}/review") {
                val adminId = call.authenticatedUserId("ADMIN")
                    ?: return@post call.respond(HttpStatusCode.Forbidden)
                val vehicleId = call.parameters["vehicleId"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest)
                call.respond(HttpStatusCode.OK, controller.reviewVehicle(vehicleId, adminId, call.receive<VehicleReviewRequest>()))
            }
        }
    }
}
