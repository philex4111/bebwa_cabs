package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object OtpCodes : Table("otp_codes") {
    val id = integer("id").autoIncrement()
    val phone = varchar("phone", 20).index()
    val codeHash = varchar("code_hash", 64)
    val purpose = varchar("purpose", 30) // LOGIN, REGISTER, VERIFY_PHONE, RESET_PASSWORD
    val attempts = integer("attempts").default(0)
    val maxAttempts = integer("max_attempts").default(3)
    val expiresAt = datetime("expires_at")
    val isUsed = integer("is_used").default(0)
    val createdAt = datetime("created_at")

    override val primaryKey = PrimaryKey(id)
}

object OtpRequestLimits : Table("otp_request_limits") {
    val phone = varchar("phone", 20)
    val purpose = varchar("purpose", 30)
    val windowStartedAt = datetime("window_started_at")
    val requestCount = integer("request_count")
    val lastRequestedAt = datetime("last_requested_at")

    override val primaryKey = PrimaryKey(phone, purpose)
}

data class OtpCode(
    val id: Int? = null,
    val phone: String,
    val codeHash: String,
    val purpose: String,
    val attempts: Int = 0,
    val maxAttempts: Int = 3,
    val expiresAt: java.time.LocalDateTime,
    val isUsed: Boolean = false,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class OtpRequest(
    val phone: String,
    val purpose: String = "LOGIN"
)

data class OtpVerifyRequest(
    val phone: String,
    val code: String,
    val purpose: String = "LOGIN"
)

data class OtpResponse(
    val success: Boolean,
    val message: String,
    val expiresAt: java.time.LocalDateTime?
)
