package co.ke.bebwacabs.services

import co.ke.bebwacabs.repositories.DatabaseHealthRepository
import kotlinx.coroutines.CancellationException

class HealthService(
    private val databaseHealthRepository: DatabaseHealthRepository
) {
    suspend fun isReady(): Boolean = try {
        databaseHealthRepository.isAvailable()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        false
    }
}
