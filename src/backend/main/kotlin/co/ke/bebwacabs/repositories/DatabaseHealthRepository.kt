package co.ke.bebwacabs.repositories

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.transactions.transaction

interface DatabaseHealthRepository {
    suspend fun isAvailable(): Boolean
}

class ExposedDatabaseHealthRepository(
    private val database: Database
) : DatabaseHealthRepository {
    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        transaction(database) {
            exec("SELECT 1") { resultSet ->
                resultSet.next() && resultSet.getInt(1) == 1
            } ?: false
        }
    }
}
