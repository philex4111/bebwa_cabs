package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object ScheduledTrips : Table("scheduled_trips") {
    val id = integer("id").autoIncrement()
    val riderId = integer("rider_id").references(Users.id, onDelete = ReferenceOption.CASCADE)
    val tripId = integer("trip_id").references(Trips.id, onDelete = ReferenceOption.CASCADE).nullable()
    
    // Trip type: TOWN_DROP, AIRPORT_TRANSFER, ERRAND
    val tripType = varchar("trip_type", 20)
    
    // Status: SCHEDULED, CONFIRMED, DRIVER_ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED
    val status = varchar("status", 30).default("SCHEDULED")
    
    // Pickup location
    val pickupLat = long("pickup_lat")
    val pickupLng = long("pickup_lng")
    val pickupAddress = varchar("pickup_address", 500)
    val pickupLandmark = varchar("pickup_landmark", 500).nullable()
    
    // Dropoff location
    val dropoffLat = long("dropoff_lat")
    val dropoffLng = long("dropoff_lng")
    val dropoffAddress = varchar("dropoff_address", 500)
    val dropoffLandmark = varchar("dropoff_landmark", 500).nullable()
    
    // Scheduled time
    val scheduledAt = datetime("scheduled_at")
    
    // Fare estimate (in cents)
    val estimatedFare = long("estimated_fare")
    val paymentMethod = varchar("payment_method", 20)
    
    // Recurring: ONE_TIME, DAILY, WEEKLY, MONTHLY
    val recurrence = varchar("recurrence", 20).default("ONE_TIME")
    val recurrenceEndDate = datetime("recurrence_end_date").nullable()
    
    // Driver assignment
    val assignedDriverId = integer("assigned_driver_id").references(Drivers.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val assignedAt = datetime("assigned_at").nullable()
    
    // Cancellation
    val cancelledBy = varchar("cancelled_by", 20).nullable()
    val cancellationReason = varchar("cancellation_reason", 500).nullable()
    
    val createdAt = datetime("created_at")
    val updatedAt = datetime("updated_at")

    override val primaryKey = PrimaryKey(id)
}

data class ScheduledTrip(
    val id: Int? = null,
    val riderId: Int,
    val tripId: Int?,
    val tripType: String,
    val status: String = "SCHEDULED",
    val pickupLat: Long,
    val pickupLng: Long,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLat: Long,
    val dropoffLng: Long,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val scheduledAt: java.time.LocalDateTime,
    val estimatedFare: Long,
    val paymentMethod: String,
    val recurrence: String = "ONE_TIME",
    val recurrenceEndDate: java.time.LocalDateTime?,
    val assignedDriverId: Int?,
    val assignedAt: java.time.LocalDateTime?,
    val cancelledBy: String?,
    val cancellationReason: String?,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    val updatedAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class ScheduledTripRequest(
    val riderId: Int,
    val tripType: String,
    val pickupLat: Long,
    val pickupLng: Long,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLat: Long,
    val dropoffLng: Long,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val scheduledAt: java.time.LocalDateTime,
    val paymentMethod: String,
    val recurrence: String = "ONE_TIME",
    val recurrenceEndDate: java.time.LocalDateTime?
)

data class ScheduledTripResponse(
    val id: Int,
    val riderId: Int,
    val tripId: Int?,
    val tripType: String,
    val status: String,
    val pickupAddress: String,
    val dropoffAddress: String,
    val scheduledAt: java.time.LocalDateTime,
    val estimatedFare: Long,
    val paymentMethod: String,
    val assignedDriverId: Int?
)