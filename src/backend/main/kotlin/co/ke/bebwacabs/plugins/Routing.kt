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
import co.ke.bebwacabs.controllers.ScheduledTripController
import co.ke.bebwacabs.repositories.TripRepository
import co.ke.bebwacabs.routes.authenticatedUserId
import co.ke.bebwacabs.services.TripTrackingHub
import co.ke.bebwacabs.services.TripLocationEvent
import co.ke.bebwacabs.services.DriverService
import co.ke.bebwacabs.services.WebSocketTicketStore
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import co.ke.bebwacabs.routes.adminRoutes
import co.ke.bebwacabs.routes.authRoutes
import co.ke.bebwacabs.routes.cityRoutes
import co.ke.bebwacabs.routes.driverRoutes
import co.ke.bebwacabs.routes.healthRoutes
import co.ke.bebwacabs.routes.tripRoutes
import co.ke.bebwacabs.routes.vehicleRoutes
import co.ke.bebwacabs.routes.mpesaRoutes
import co.ke.bebwacabs.routes.scheduledTripRoutes
import io.ktor.server.application.*
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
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
    scheduledTripController: ScheduledTripController,
    driverController: DriverController,
    vehicleController: VehicleController,
    adminController: AdminController,
    tripRepository: TripRepository,
    tripTrackingHub: TripTrackingHub,
    driverService: DriverService,
    webSocketTicketStore: WebSocketTicketStore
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
            authenticate("auth-jwt") {
                post("/realtime/ticket") {
                    val principal = call.principal<io.ktor.server.auth.jwt.JWTPrincipal>()
                    val userId = call.authenticatedUserId()
                        ?: return@post call.respond(HttpStatusCode.Unauthorized)
                    val role = principal?.payload?.getClaim("role")?.asString()
                        ?: return@post call.respond(HttpStatusCode.Unauthorized)
                    call.respond(HttpStatusCode.Created, webSocketTicketStore.issue(userId, role))
                }
            }
            route("/auth") {
                configureAuthRateLimiting()
                authRoutes(authController)
            }
            cityRoutes()
            mpesaRoutes(mpesaController)
            driverRoutes(driverController, dispatchController, walletController)
            tripRoutes(fareEstimateController, tripController)
            scheduledTripRoutes(scheduledTripController)
            vehicleRoutes(vehicleController)
            adminRoutes(adminController)
        }

        route("/ws") {
            configureWebSocketRateLimiting()
            webSocket("/trips/{tripId}") {
                val authFrame = withTimeoutOrNull(5.seconds) { incoming.receive() }
                if (authFrame !is Frame.Text) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "A WebSocket ticket is required"))
                    return@webSocket
                }
                val authText = authFrame.readText()
                if (authText.length > 1_024) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "WebSocket authentication message is too large"))
                    return@webSocket
                }
                val authMessage = runCatching { Json.decodeFromString<WebSocketAuthMessage>(authText) }.getOrNull()
                val session = authMessage?.takeIf { it.type == "auth" }
                    ?.let { webSocketTicketStore.consume(it.ticket) }
                if (session == null) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "WebSocket ticket is invalid or expired"))
                    return@webSocket
                }
                val tripId = call.parameters["tripId"]?.toIntOrNull()?.takeIf { it > 0 }
                val userId = session.userId
                val role = session.role
                if (tripId == null || !tripRepository.isActiveTripParticipant(tripId, userId)) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Trip channel is unavailable"))
                    return@webSocket
                }

                val subscription = tripTrackingHub.subscribe(tripId)
                try {
                    coroutineScope {
                        launch {
                            for (event in subscription) outgoing.send(Frame.Text(Json.encodeToString(event)))
                        }
                        for (frame in incoming) {
                            if (frame !is Frame.Text) continue
                            val message = frame.readText()
                            if (message.length > 1_024 || role != "DRIVER" ||
                                !tripRepository.isAssignedDriverOnActiveTrip(tripId, userId)
                            ) {
                                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Location update is not allowed"))
                                break
                            }
                            val location = runCatching { Json.decodeFromString<DriverLocationMessage>(message) }.getOrNull()
                            if (location?.type != "location" || !location.latitude.isFinite() ||
                                location.latitude !in -90.0..90.0 || !location.longitude.isFinite() ||
                                location.longitude !in -180.0..180.0
                            ) {
                                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Invalid location update"))
                                break
                            }
                            try {
                                driverService.updateLocation(userId, location.latitude, location.longitude)
                            } catch (cause: kotlinx.coroutines.CancellationException) {
                                throw cause
                            } catch (_: Exception) {
                                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Driver location update was rejected"))
                                break
                            }
                            tripTrackingHub.publish(tripId, location.latitude, location.longitude)
                        }
                    }
                } finally {
                    tripTrackingHub.unsubscribe(tripId, subscription)
                }
            }
        }
    }
}

@Serializable
private data class DriverLocationMessage(val type: String, val latitude: Double, val longitude: Double)

@Serializable
private data class WebSocketAuthMessage(val type: String, val ticket: String)
