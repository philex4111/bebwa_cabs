package co.ke.bebwacabs.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

fun Route.cityRoutes() {
    get("/cities") {
        call.respond(HttpStatusCode.OK, listOf("Nairobi", "Mombasa", "Kisumu", "Nakuru", "Eldoret"))
    }
}
