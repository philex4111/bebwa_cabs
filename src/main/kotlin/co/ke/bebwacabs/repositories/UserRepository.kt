package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.User
import java.time.LocalDateTime

interface UserRepository {
    suspend fun findById(id: Int): User?
    suspend fun findByPhone(phone: String): User?
    suspend fun findByEmail(email: String): User?
    suspend fun create(user: User): User
    suspend fun markVerified(id: Int, updatedAt: LocalDateTime): User?
}
