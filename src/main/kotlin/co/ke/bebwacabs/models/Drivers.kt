package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object Drivers : Table("drivers") {
    val id = integer("id").autoIncrement()
    val userId = integer("user_id").uniqueIndex().references(Users.id, onDelete = ReferenceOption.CASCADE)
    val licenseNumber = varchar("license_number", 50).uniqueIndex()
    val licenseExpiry = datetime("license_expiry")
    val psvBadgeNumber = varchar("psv_badge_number", 50).uniqueIndex().nullable()
    val psvBadgeExpiry = datetime("psv_badge_expiry").nullable()
    val nationalId = varchar("national_id", 20).uniqueIndex()
    val verificationStatus = varchar("verification_status", 30).default("PENDING") // PENDING, VERIFIED, REJECTED
    val isOnline = integer("is_online").default(0)
    val currentLat = long("current_lat").nullable()
    val currentLng = long("current_lng").nullable()
    val lastLocationUpdate = datetime("last_location_update").nullable()
    val walletBalance = long("wallet_balance").default(0) // in cents
    val commissionDebt = long("commission_debt").default(0) // in cents
    val rating = integer("rating").default(500) // 0-500 (5.00)
    val totalTrips = integer("total_trips").default(0)
    val createdAt = datetime("created_at")
    val updatedAt = datetime("updated_at")

    override val primaryKey = PrimaryKey(id)
}

data class Driver(
    val id: Int? = null,
    val userId: Int,
    val licenseNumber: String,
    val licenseExpiry: java.time.LocalDateTime,
    val psvBadgeNumber: String?,
    val psvBadgeExpiry: java.time.LocalDateTime?,
    val nationalId: String,
    val verificationStatus: String = "PENDING",
    val isOnline: Boolean = false,
    val currentLat: Long?,
    val currentLng: Long?,
    val lastLocationUpdate: java.time.LocalDateTime?,
    val walletBalance: Long = 0,
    val commissionDebt: Long = 0,
    val rating: Int = 500,
    val totalTrips: Int = 0,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    val updatedAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class DriverRequest(
    val userId: Int,
    val licenseNumber: String,
    val licenseExpiry: java.time.LocalDateTime,
    val psvBadgeNumber: String?,
    val psvBadgeExpiry: java.time.LocalDateTime?,
    val nationalId: String
)

data class DriverResponse(
    val id: Int,
    val userId: Int,
    val licenseNumber: String,
    val licenseExpiry: java.time.LocalDateTime,
    val psvBadgeNumber: String?,
    val psvBadgeExpiry: java.time.LocalDateTime?,
    val nationalId: String,
    val verificationStatus: String,
    val isOnline: Boolean,
    val currentLat: Long?,
    val currentLng: Long?,
    val lastLocationUpdate: java.time.LocalDateTime?,
    val walletBalance: Long,
    val commissionDebt: Long,
    val rating: Int,
    val totalTrips: Int,
    val createdAt: java.time.LocalDateTime
)