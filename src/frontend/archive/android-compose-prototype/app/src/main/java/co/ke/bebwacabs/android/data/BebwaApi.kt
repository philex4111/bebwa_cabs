package co.ke.bebwacabs.android.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.contentType
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class BebwaApi(baseUrl: String) {
    private val root = baseUrl.trimEnd('/')
    private val client = HttpClient(Android) {
        expectSuccess = false
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 20_000
            socketTimeoutMillis = 15_000
        }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    suspend fun register(request: RegisterRequest): OtpRequestResponse =
        post("/api/auth/register", request)

    suspend fun requestOtp(request: OtpRequest): OtpRequestResponse =
        post("/api/auth/otp/request", request)

    suspend fun verifyOtp(request: OtpVerifyRequest): AuthSessionResponse =
        post("/api/auth/otp/verify", request)

    suspend fun estimateFare(request: FareEstimateRequest): FareEstimateResponse =
        post("/api/trips/fare-estimate", request)

    suspend fun requestTrip(request: RequestTripRequest, token: String): String {
        val response = client.post("$root/api/trips") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        response.requireSuccess()
        return response.bodyAsText()
    }

    private suspend inline fun <reified TResponse : Any, reified TRequest : Any> post(
        path: String,
        request: TRequest
    ): TResponse {
        val response = client.post("$root$path") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        response.requireSuccess()
        return response.body()
    }

    private suspend fun HttpResponse.requireSuccess() {
        if (status.value !in 200..299) {
            val body = bodyAsText().take(400)
            val message = when (status) {
                HttpStatusCode.ServiceUnavailable -> "Service is not configured yet. $body"
                HttpStatusCode.Unauthorized -> "Your session expired. Please sign in again."
                else -> "Request failed (${status.value}). ${body.ifBlank { status.description }}"
            }
            throw BebwaApiException(message)
        }
    }
}

class BebwaApiException(message: String) : Exception(message)
