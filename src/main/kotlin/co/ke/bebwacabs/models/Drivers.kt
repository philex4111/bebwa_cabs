package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object Drivers : Table("drivers") {
    val id = integer("id").autoIncrement()
    val userId = integer("user_id").uniqueIndex().references(Users.id, onDelete = ReferenceOption.CASCADE)
    // Identity values in these columns are AES-GCM ciphertext, never plaintext.
    val licenseNumber = varchar("license_number", 200)
    val licenseNumberHash = varchar("license_number_hash", 64).uniqueIndex()
    val licenseExpiry = datetime("license_expiry")
    val psvBadgeNumber = varchar("psv_badge_number", 200).nullable()
    val psvBadgeNumberHash = varchar("psv_badge_number_hash", 64).uniqueIndex().nullable()
    val psvBadgeExpiry = datetime("psv_badge_expiry").nullable()
    val nationalId = varchar("national_id", 100)
    val nationalIdHash = varchar("national_id_hash", 64).uniqueIndex()
    val verificationStatus = varchar("verification_status", 30).default("PENDING") // PENDING, VERIFIED, REJECTED
    val reviewedBy = integer("reviewed_by").references(Users.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val reviewedAt = datetime("reviewed_at").nullable()
    val rejectionReason = varchar("rejection_reason", 500).nullable()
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
    val encryptedLicenseNumber: String,
    val licenseNumberHash: String,
    val licenseExpiry: java.time.LocalDateTime,
    val encryptedPsvBadgeNumber: String?,
    val psvBadgeNumberHash: String?,
    val psvBadgeExpiry: java.time.LocalDateTime?,
    val encryptedNationalId: String,
    val nationalIdHash: String,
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

data class DriverResponse(
    val id: Int,
    val userId: Int,
    val verificationStatus: String,
    val isOnline: Boolean,
    val createdAt: java.time.LocalDateTime
)
