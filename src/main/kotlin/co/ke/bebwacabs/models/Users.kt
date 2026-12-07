package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object Users : Table("users") {
    val id = integer("id").autoIncrement()
    val phone = varchar("phone", 20).uniqueIndex()
    val email = varchar("email", 255).uniqueIndex().nullable()
    val fullName = varchar("full_name", 255)
    val passwordHash = varchar("password_hash", 255)
    val role = varchar("role", 20) // RIDER, DRIVER, ADMIN
    val isVerified = integer("is_verified").default(0)
    val createdAt = datetime("created_at")
    val updatedAt = datetime("updated_at")

    override val primaryKey = PrimaryKey(id)
}

data class User(
    val id: Int? = null,
    val phone: String,
    val email: String?,
    val fullName: String,
    val passwordHash: String,
    val role: String,
    val isVerified: Boolean = false,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    val updatedAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class UserRequest(
    val phone: String,
    val email: String?,
    val fullName: String,
    val password: String,
    val role: String = "RIDER"
)

data class UserResponse(
    val id: Int,
    val phone: String,
    val email: String?,
    val fullName: String,
    val role: String,
    val isVerified: Boolean,
    val createdAt: java.time.LocalDateTime
)