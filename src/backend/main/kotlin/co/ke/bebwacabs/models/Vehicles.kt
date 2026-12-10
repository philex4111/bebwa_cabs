package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object Vehicles : Table("vehicles") {
    val id = integer("id").autoIncrement()
    val driverId = integer("driver_id").uniqueIndex().references(Drivers.id, onDelete = ReferenceOption.CASCADE)
    val plateNumber = varchar("plate_number", 20).uniqueIndex()
    val make = varchar("make", 50)
    val model = varchar("model", 50)
    val year = integer("year")
    val color = varchar("color", 30)
    val capacity = integer("capacity").default(4)
    val fuelType = varchar("fuel_type", 20).default("PETROL") // PETROL, DIESEL, HYBRID, ELECTRIC
    val insuranceExpiry = datetime("insurance_expiry")
    val inspectionExpiry = datetime("inspection_expiry")
    val isActive = integer("is_active").default(1)
    val verificationStatus = varchar("verification_status", 20).default("PENDING")
    val reviewedBy = integer("reviewed_by").references(Users.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val reviewedAt = datetime("reviewed_at").nullable()
    val rejectionReason = varchar("rejection_reason", 500).nullable()
    val createdAt = datetime("created_at")
    val updatedAt = datetime("updated_at")

    override val primaryKey = PrimaryKey(id)
}

data class Vehicle(
    val id: Int? = null,
    val driverId: Int,
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int = 4,
    val fuelType: String = "PETROL",
    val insuranceExpiry: java.time.LocalDateTime,
    val inspectionExpiry: java.time.LocalDateTime,
    val isActive: Boolean = true,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    val updatedAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class VehicleRequest(
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int = 4,
    val fuelType: String = "PETROL",
    val insuranceExpiry: java.time.LocalDateTime,
    val inspectionExpiry: java.time.LocalDateTime
)

data class VehicleResponse(
    val id: Int,
    val driverId: Int,
    val plateNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val color: String,
    val capacity: Int,
    val fuelType: String,
    val insuranceExpiry: java.time.LocalDateTime,
    val inspectionExpiry: java.time.LocalDateTime,
    val isActive: Boolean,
    val verificationStatus: String,
    val createdAt: java.time.LocalDateTime
)
