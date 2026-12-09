package co.ke.bebwacabs.controllers

import co.ke.bebwacabs.repositories.DriverWalletSnapshot
import co.ke.bebwacabs.services.WalletService
import kotlinx.serialization.Serializable

class WalletController(private val walletService: WalletService) {
    suspend fun driverWallet(userId: Int): DriverWalletResponse = walletService.driverWallet(userId).toResponse()

    private fun DriverWalletSnapshot.toResponse() = DriverWalletResponse(
        driverId = driverId,
        balanceMinor = balanceMinor,
        currency = currency,
        entries = entries.map { entry ->
            DriverWalletEntryResponse(
                id = entry.id,
                tripId = entry.tripId,
                transactionType = entry.transactionType,
                amountMinor = entry.amountMinor,
                balanceAfterMinor = entry.balanceAfterMinor,
                paymentMethod = entry.paymentMethod,
                externalRef = entry.externalRef,
                description = entry.description,
                createdAt = entry.createdAt.toString()
            )
        }
    )
}

@Serializable
data class DriverWalletResponse(
    val driverId: Int,
    val balanceMinor: Long,
    val currency: String,
    val entries: List<DriverWalletEntryResponse>
)

@Serializable
data class DriverWalletEntryResponse(
    val id: Int,
    val tripId: Int?,
    val transactionType: String,
    val amountMinor: Long,
    val balanceAfterMinor: Long,
    val paymentMethod: String?,
    val externalRef: String?,
    val description: String,
    val createdAt: String
)
