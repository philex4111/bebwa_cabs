package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.User
import co.ke.bebwacabs.models.Users
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update

class ExposedUserRepository(
    private val database: Database
) : UserRepository {
    override suspend fun findById(id: Int): User? = withContext(Dispatchers.IO) {
        transaction(database) {
            Users.selectAll()
                .where { Users.id eq id }
                .singleOrNull()
                ?.toUser()
        }
    }

    override suspend fun findByPhone(phone: String): User? = withContext(Dispatchers.IO) {
        transaction(database) {
            Users.selectAll()
                .where { Users.phone eq phone }
                .singleOrNull()
                ?.toUser()
        }
    }

    override suspend fun findByEmail(email: String): User? = withContext(Dispatchers.IO) {
        transaction(database) {
            Users.selectAll()
                .where { Users.email eq email }
                .singleOrNull()
                ?.toUser()
        }
    }

    override suspend fun create(user: User): User = withContext(Dispatchers.IO) {
        transaction(database) {
            val insertedId = Users.insert {
                it[phone] = user.phone
                it[email] = user.email
                it[fullName] = user.fullName
                it[role] = user.role
                it[isVerified] = if (user.isVerified) 1 else 0
                it[createdAt] = user.createdAt
                it[updatedAt] = user.updatedAt
            }[Users.id]

            Users.selectAll()
                .where { Users.id eq insertedId }
                .single()
                .toUser()
        }
    }

    private fun ResultRow.toUser() = User(
        id = this[Users.id],
        phone = this[Users.phone],
        email = this[Users.email],
        fullName = this[Users.fullName],
        role = this[Users.role],
        isVerified = this[Users.isVerified] == 1,
        createdAt = this[Users.createdAt],
        updatedAt = this[Users.updatedAt]
    )

    override suspend fun markVerified(id: Int, updatedAt: java.time.LocalDateTime): User? = withContext(Dispatchers.IO) {
        transaction(database) {
            val updatedRows = Users.update({ Users.id eq id }) {
                it[isVerified] = 1
                it[Users.updatedAt] = updatedAt
            }
            if (updatedRows == 0) {
                null
            } else {
                Users.selectAll().where { Users.id eq id }.singleOrNull()?.toUser()
            }
        }
    }
}
