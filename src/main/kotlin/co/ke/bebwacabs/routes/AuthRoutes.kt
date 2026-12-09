package co.ke.bebwacabs.routes

import co.ke.bebwacabs.controllers.AuthController
import co.ke.bebwacabs.controllers.OtpRequestBody
import co.ke.bebwacabs.controllers.OtpVerifyBody
import co.ke.bebwacabs.controllers.RegisterRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*

fun Route.authRoutes(controller: AuthController) {
    post("/register") {
        call.respond(HttpStatusCode.Accepted, controller.register(call.receive<RegisterRequest>()))
    }

    post("/otp/request") {
        call.respond(HttpStatusCode.Accepted, controller.requestOtp(call.receive<OtpRequestBody>()))
    }

    post("/otp/verify") {
        call.respond(HttpStatusCode.OK, controller.verifyOtp(call.receive<OtpVerifyBody>()))
    }
}
