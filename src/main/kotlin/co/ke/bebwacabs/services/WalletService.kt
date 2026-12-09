package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.DriverWalletSnapshot
import co.ke.bebwacabs.repositories.WalletRepository

class WalletService(private val walletRepository: WalletRepository) {
    suspend fun driverWallet(userId: Int): DriverWalletSnapshot =
        walletRepository.findDriverWallet(userId, LEDGER_PAGE_SIZE) ?: throw DriverWalletNotFoundException()

    private companion object {
        const val LEDGER_PAGE_SIZE = 50
    }
}

class DriverWalletNotFoundException : RuntimeException("Driver wallet was not found")
