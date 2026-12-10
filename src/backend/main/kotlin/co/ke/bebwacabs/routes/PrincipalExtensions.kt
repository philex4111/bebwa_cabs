package co.ke.bebwacabs.routes

import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.application.ApplicationCall

fun ApplicationCall.authenticatedUserId(requiredRole: String? = null): Int? {
    val principal = principal<JWTPrincipal>() ?: return null
    if (requiredRole != null && principal.payload.getClaim("role").asString() != requiredRole) return null
    val userId = principal.payload.getClaim("userId").asInt() ?: return null
    return userId.takeIf { it > 0 }
}
