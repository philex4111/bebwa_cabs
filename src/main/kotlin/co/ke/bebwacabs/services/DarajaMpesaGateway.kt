package co.ke.bebwacabs.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64

enum class DarajaEnvironment(val baseUrl: String) {
    SANDBOX("https://sandbox.safaricom.co.ke"),
    PRODUCTION("https://api.safaricom.co.ke")
}

data class DarajaMpesaConfig(
    val environment: DarajaEnvironment,
    val consumerKey: String,
    val consumerSecret: String,
    val shortcode: String,
    val passkey: String,
    val callbackUrl: String?
) {
    fun validateForStkPush() {
        require(consumerKey.isNotBlank() && consumerSecret.isNotBlank() && passkey.isNotBlank()) {
            "M-Pesa Daraja credentials are not configured"
        }
        require(shortcode.matches(Regex("^[0-9]{5,7}$"))) { "M-Pesa shortcode is invalid" }
        val callback = callbackUrl?.let(::URI)
            ?: throw IllegalStateException("MPESA_CALLBACK_URL must be configured before enabling STK Push")
        require(callback.scheme.equals("https", ignoreCase = true) && callback.host != null) {
            "MPESA_CALLBACK_URL must be a public HTTPS URL"
        }
    }

    companion object {
        fun fromEnvironment(read: (String) -> String? = ::readSetting): DarajaMpesaConfig? {
            val environment = read("MPESA_ENVIRONMENT")?.trim()?.lowercase()
                ?.let { value ->
                    when (value) {
                        "sandbox" -> DarajaEnvironment.SANDBOX
                        "production" -> DarajaEnvironment.PRODUCTION
                        else -> throw IllegalStateException("MPESA_ENVIRONMENT must be sandbox or production")
                    }
                } ?: return null

            return DarajaMpesaConfig(
                environment = environment,
                consumerKey = read("MPESA_CONSUMER_KEY").orEmpty(),
                consumerSecret = read("MPESA_CONSUMER_SECRET").orEmpty(),
                shortcode = read("MPESA_SHORTCODE").orEmpty(),
                passkey = read("MPESA_PASSKEY").orEmpty(),
                callbackUrl = read("MPESA_CALLBACK_URL")?.trim()?.takeIf(String::isNotEmpty)
            )
        }

        private fun readSetting(name: String): String? =
            System.getenv(name) ?: System.getProperty(name)
    }
}

data class DarajaStkPushRequest(
    val phoneNumber: String,
    val amountKes: Long,
    val accountReference: String,
    val transactionDescription: String
)

data class DarajaStkPushAccepted(
    val merchantRequestId: String,
    val checkoutRequestId: String,
    val customerMessage: String?
)

data class DarajaStkQueryResult(
    val resultCode: String?,
    val resultDescription: String?
)

/** Daraja OAuth and STK Push transport. Callback payloads are deliberately handled elsewhere. */
class DarajaMpesaGateway(
    private val config: DarajaMpesaConfig,
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build(),
    private val clock: Clock = Clock.systemUTC(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    @Volatile
    private var cachedToken: CachedToken? = null

    fun validateReady() {
        try {
            config.validateForStkPush()
        } catch (_: IllegalArgumentException) {
            throw MpesaProviderNotConfiguredException()
        } catch (_: IllegalStateException) {
            throw MpesaProviderNotConfiguredException()
        }
    }

    suspend fun initiateStkPush(command: DarajaStkPushRequest): DarajaStkPushAccepted = withContext(Dispatchers.IO) {
        config.validateForStkPush()
        require(command.phoneNumber.matches(KENYAN_MSISDN)) { "Phone number must be normalized to 2547XXXXXXXX or 2541XXXXXXXX" }
        require(command.amountKes > 0) { "M-Pesa amount must be positive" }
        require(command.accountReference.matches(ACCOUNT_REFERENCE)) { "M-Pesa account reference is invalid" }
        require(command.transactionDescription.length in 1..100) { "M-Pesa transaction description is invalid" }

        val timestamp = TIMESTAMP.format(clock.instant().atZone(ZoneId.of("Africa/Nairobi")))
        val password = Base64.getEncoder().encodeToString(
            "${config.shortcode}${config.passkey}$timestamp".toByteArray(StandardCharsets.UTF_8)
        )
        val body = json.encodeToString(
            DarajaStkPushBody(
                businessShortCode = config.shortcode,
                password = password,
                timestamp = timestamp,
                transactionType = "CustomerPayBillOnline",
                amount = command.amountKes,
                partyA = command.phoneNumber,
                partyB = config.shortcode,
                phoneNumber = command.phoneNumber,
                callBackUrl = config.callbackUrl!!,
                accountReference = command.accountReference,
                transactionDesc = command.transactionDescription
            )
        )
        val request = HttpRequest.newBuilder(URI.create("${config.environment.baseUrl}/mpesa/stkpush/v1/processrequest"))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer ${accessToken()}")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) throw DarajaRequestFailedException("M-Pesa STK request was rejected")
        val parsed = decode<DarajaStkPushResponse>(response.body(), "M-Pesa STK response was invalid")
        if (parsed.responseCode != "0" || parsed.checkoutRequestId.isNullOrBlank() || parsed.merchantRequestId.isNullOrBlank()) {
            throw DarajaRequestFailedException("M-Pesa did not accept the STK request")
        }
        DarajaStkPushAccepted(
            merchantRequestId = parsed.merchantRequestId,
            checkoutRequestId = parsed.checkoutRequestId,
            customerMessage = parsed.customerMessage
        )
    }

    suspend fun queryStkPush(checkoutRequestId: String): DarajaStkQueryResult = withContext(Dispatchers.IO) {
        config.validateForStkPush()
        require(checkoutRequestId.length in 1..100) { "Checkout request ID is invalid" }
        val timestamp = TIMESTAMP.format(clock.instant().atZone(ZoneId.of("Africa/Nairobi")))
        val password = Base64.getEncoder().encodeToString(
            "${config.shortcode}${config.passkey}$timestamp".toByteArray(StandardCharsets.UTF_8)
        )
        val body = json.encodeToString(
            DarajaStkQueryBody(
                businessShortCode = config.shortcode,
                password = password,
                timestamp = timestamp,
                checkoutRequestId = checkoutRequestId
            )
        )
        val request = HttpRequest.newBuilder(URI.create("${config.environment.baseUrl}/mpesa/stkpushquery/v1/query"))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer ${accessToken()}")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) throw DarajaRequestFailedException("M-Pesa payment status could not be checked")
        val parsed = decode<DarajaStkQueryResponse>(response.body(), "M-Pesa payment status response was invalid")
        DarajaStkQueryResult(parsed.resultCode, parsed.resultDescription)
    }

    private fun accessToken(): String {
        val now = clock.instant()
        cachedToken?.takeIf { now.isBefore(it.expiresAt.minusSeconds(30)) }?.let { return it.value }
        synchronized(this) {
            val current = clock.instant()
            cachedToken?.takeIf { current.isBefore(it.expiresAt.minusSeconds(30)) }?.let { return it.value }
            val credentials = Base64.getEncoder().encodeToString(
                "${config.consumerKey}:${config.consumerSecret}".toByteArray(StandardCharsets.UTF_8)
            )
            val request = HttpRequest.newBuilder(
                URI.create("${config.environment.baseUrl}/oauth/v1/generate?grant_type=client_credentials")
            )
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Basic $credentials")
                .header("Accept", "application/json")
                .GET()
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() !in 200..299) throw DarajaRequestFailedException("M-Pesa authentication failed")
            val token = decode<DarajaTokenResponse>(response.body(), "M-Pesa authentication response was invalid")
            val value = token.accessToken?.takeIf(String::isNotBlank)
                ?: throw DarajaRequestFailedException("M-Pesa authentication response did not include an access token")
            val lifetime = token.expiresIn?.toLongOrNull()?.coerceIn(60, 86_400) ?: 300L
            cachedToken = CachedToken(value, current.plusSeconds(lifetime))
            return value
        }
    }

    private inline fun <reified T> decode(body: String, message: String): T =
        try {
            json.decodeFromString<T>(body)
        } catch (_: Exception) {
            throw DarajaRequestFailedException(message)
        }

    private data class CachedToken(val value: String, val expiresAt: Instant)

    @Serializable
    private data class DarajaTokenResponse(
        @SerialName("access_token") val accessToken: String? = null,
        @SerialName("expires_in") val expiresIn: String? = null
    )

    @Serializable
    private data class DarajaStkPushBody(
        @SerialName("BusinessShortCode") val businessShortCode: String,
        @SerialName("Password") val password: String,
        @SerialName("Timestamp") val timestamp: String,
        @SerialName("TransactionType") val transactionType: String,
        @SerialName("Amount") val amount: Long,
        @SerialName("PartyA") val partyA: String,
        @SerialName("PartyB") val partyB: String,
        @SerialName("PhoneNumber") val phoneNumber: String,
        @SerialName("CallBackURL") val callBackUrl: String,
        @SerialName("AccountReference") val accountReference: String,
        @SerialName("TransactionDesc") val transactionDesc: String
    )

    @Serializable
    private data class DarajaStkPushResponse(
        @SerialName("ResponseCode") val responseCode: String? = null,
        @SerialName("MerchantRequestID") val merchantRequestId: String? = null,
        @SerialName("CheckoutRequestID") val checkoutRequestId: String? = null,
        @SerialName("CustomerMessage") val customerMessage: String? = null
    )

    @Serializable
    private data class DarajaStkQueryBody(
        @SerialName("BusinessShortCode") val businessShortCode: String,
        @SerialName("Password") val password: String,
        @SerialName("Timestamp") val timestamp: String,
        @SerialName("CheckoutRequestID") val checkoutRequestId: String
    )

    @Serializable
    private data class DarajaStkQueryResponse(
        @SerialName("ResultCode") val resultCode: String? = null,
        @SerialName("ResultDesc") val resultDescription: String? = null
    )

    private companion object {
        val TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
        val KENYAN_MSISDN = Regex("^254[17][0-9]{8}$")
        val ACCOUNT_REFERENCE = Regex("^[A-Za-z0-9._-]{1,12}$")
    }
}

class DarajaRequestFailedException(message: String) : RuntimeException(message)
class MpesaProviderNotConfiguredException : RuntimeException("M-Pesa Daraja sandbox configuration is incomplete")
