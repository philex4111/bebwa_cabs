package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.services.DarajaStkCallback
import co.ke.bebwacabs.services.MpesaService
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class MpesaController(private val mpesaService: MpesaService) {
    suspend fun tripPaymentStatus(riderId: Int, tripId: Int) =
        mpesaService.tripPaymentStatus(riderId, tripId)

    suspend fun reconcileTripPayment(riderId: Int, tripId: Int) =
        mpesaService.reconcileTripPayment(riderId, tripId)

    suspend fun startTripPayment(riderId: Int, tripId: Int, idempotencyKey: String) =
        mpesaService.startTripPayment(riderId, tripId, idempotencyKey)

    suspend fun handleCallback(request: DarajaCallbackEnvelope) {
        val callback = request.body.stkCallback
        val items = callback.callbackMetadata?.items.orEmpty()
        fun itemValue(name: String): String? = items.firstOrNull { it.name == name }
            ?.value?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

        mpesaService.handleStkCallback(
            DarajaStkCallback(
                merchantRequestId = callback.merchantRequestId,
                checkoutRequestId = callback.checkoutRequestId,
                resultCode = callback.resultCode,
                resultDescription = callback.resultDescription,
                amountKes = itemValue("Amount")?.toLongOrNull(),
                receiptNumber = itemValue("MpesaReceiptNumber")
            )
        )
    }
}

@Serializable
data class DarajaCallbackEnvelope(@SerialName("Body") val body: DarajaCallbackBody)

@Serializable
data class DarajaCallbackBody(@SerialName("stkCallback") val stkCallback: DarajaStkCallbackBody)

@Serializable
data class DarajaStkCallbackBody(
    @SerialName("MerchantRequestID") val merchantRequestId: String? = null,
    @SerialName("CheckoutRequestID") val checkoutRequestId: String? = null,
    @SerialName("ResultCode") val resultCode: Int? = null,
    @SerialName("ResultDesc") val resultDescription: String? = null,
    @SerialName("CallbackMetadata") val callbackMetadata: DarajaCallbackMetadata? = null
)

@Serializable
data class DarajaCallbackMetadata(@SerialName("Item") val items: List<DarajaCallbackItem> = emptyList())

@Serializable
data class DarajaCallbackItem(
    @SerialName("Name") val name: String,
    @SerialName("Value") val value: JsonElement? = null
)

@Serializable
data class DarajaCallbackAcknowledgement(
    @SerialName("ResultCode") val resultCode: Int = 0,
    @SerialName("ResultDesc") val resultDescription: String = "Accepted"
)
