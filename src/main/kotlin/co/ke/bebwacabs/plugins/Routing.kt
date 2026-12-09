package co.ke.bebwacabs.plugins

import co.ke.bebwacabs.controllers.AuthController
import co.ke.bebwacabs.controllers.FareEstimateController
import co.ke.bebwacabs.controllers.DriverController
import co.ke.bebwacabs.controllers.TripController
import co.ke.bebwacabs.controllers.VehicleController
import co.ke.bebwacabs.controllers.AdminController
import co.ke.bebwacabs.controllers.DispatchController
import co.ke.bebwacabs.controllers.WalletController
import co.ke.bebwacabs.controllers.MpesaController
import co.ke.bebwacabs.routes.adminRoutes
import co.ke.bebwacabs.routes.authRoutes
import co.ke.bebwacabs.routes.cityRoutes
import co.ke.bebwacabs.routes.driverRoutes
import co.ke.bebwacabs.routes.healthRoutes
import co.ke.bebwacabs.routes.tripRoutes
import co.ke.bebwacabs.routes.vehicleRoutes
import co.ke.bebwacabs.routes.mpesaRoutes
import io.ktor.server.application.*
import io.ktor.server.auth.authenticate
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import io.ktor.http.HttpStatusCode
import org.jetbrains.exposed.sql.Database

fun Application.configureRouting(
    database: Database,
    authController: AuthController,
    fareEstimateController: FareEstimateController,
    tripController: TripController,
    dispatchController: DispatchController,
    walletController: WalletController,
    mpesaController: MpesaController,
    driverController: DriverController,
    vehicleController: VehicleController,
    adminController: AdminController
) {
    routing {
        configureRateLimiting()

        healthRoutes(database)

        // Root endpoint
        get("/") {
            call.respondText("Bebwa Cabs API - Hello, World!", status = HttpStatusCode.OK)
        }

        // API routes
        route("/api") {
            configureApiRateLimiting()
            route("/auth") {
                configureAuthRateLimiting()
                authRoutes(authController)
            }
            cityRoutes()
            mpesaRoutes(mpesaController)
            driverRoutes(driverController, dispatchController, walletController)
            tripRoutes(fareEstimateController, tripController)
            vehicleRoutes(vehicleController)
            adminRoutes(adminController)
        }

        route("/ws") {
            configureWebSocketRateLimiting()
            // The temporary echo endpoint is authenticated until trip event channels are implemented.
            authenticate("auth-jwt") {
                webSocket {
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
}
