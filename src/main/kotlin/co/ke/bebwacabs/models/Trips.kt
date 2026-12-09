package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object Trips : Table("trips") {
    val id = integer("id").autoIncrement()
    val riderId = integer("rider_id").references(Users.id, onDelete = ReferenceOption.CASCADE)
    val driverId = integer("driver_id").references(Drivers.id, onDelete = ReferenceOption.CASCADE).nullable()
    val vehicleId = integer("vehicle_id").references(Vehicles.id, onDelete = ReferenceOption.CASCADE).nullable()
    
    // Trip type: TOWN_DROP, AIRPORT_TRANSFER, ERRAND
    val tripType = varchar("trip_type", 20)
    
    // Status: REQUESTED, OFFERED, ACCEPTED, EN_ROUTE_TO_PICKUP, ARRIVED, STARTED, COMPLETED, CANCELLED, DISPUTED
    val status = varchar("status", 30).default("REQUESTED")
    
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
    
    // Fare breakdown (all in cents)
    val baseFare = long("base_fare")
    val distanceCharge = long("distance_charge")
    val timeCharge = long("time_charge")
    val longPickupBonus = long("long_pickup_bonus").default(0)
    val platformFee = long("platform_fee")
    val driverNetPayout = long("driver_net_payout")
    
    // Distance and duration
    val estimatedDistanceMeters = long("estimated_distance_meters")
    val estimatedDurationSeconds = long("estimated_duration_seconds")
    val actualDistanceKm = integer("actual_distance_km").nullable()
    val actualDurationMin = integer("actual_duration_min").nullable()
    
    // Payment
    val paymentMethod = varchar("payment_method", 20) // CASH, MPESA, CARD, WALLET
    val paymentStatus = varchar("payment_status", 20).default("PENDING") // PENDING, COMPLETED, FAILED, REFUNDED
    val mpesaTransactionId = varchar("mpesa_transaction_id", 100).nullable()
    
    // PIN for ride start verification
    val ridePin = varchar("ride_pin", 4).nullable()
    val ridePinHash = varchar("ride_pin_hash", 64).nullable()
    val ridePinFailedAttempts = integer("ride_pin_failed_attempts").default(0)
    
    // Cancellation
    val cancelledBy = varchar("cancelled_by", 20).nullable() // RIDER, DRIVER, SYSTEM
    val cancellationReason = varchar("cancellation_reason", 500).nullable()
    val cancellationFee = long("cancellation_fee").default(0)
    
    // Timestamps
    val requestedAt = datetime("requested_at")
    val offeredAt = datetime("offered_at").nullable()
    val acceptedAt = datetime("accepted_at").nullable()
    val startedAt = datetime("started_at").nullable()
    val completedAt = datetime("completed_at").nullable()
    val cancelledAt = datetime("cancelled_at").nullable()
    val createdAt = datetime("created_at")
    val updatedAt = datetime("updated_at")

    override val primaryKey = PrimaryKey(id)
}

data class Trip(
    val id: Int? = null,
    val riderId: Int,
    val driverId: Int?,
    val vehicleId: Int?,
    val tripType: String,
    val status: String = "REQUESTED",
    val pickupLat: Long,
    val pickupLng: Long,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffLat: Long,
    val dropoffLng: Long,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val baseFare: Long,
    val distanceCharge: Long,
    val timeCharge: Long,
    val longPickupBonus: Long = 0,
    val platformFee: Long,
    val driverNetPayout: Long,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long,
    val actualDistanceKm: Int?,
    val actualDurationMin: Int?,
    val paymentMethod: String,
    val paymentStatus: String = "PENDING",
    val mpesaTransactionId: String?,
    val ridePinHash: String?,
    val ridePinFailedAttempts: Int = 0,
    val cancelledBy: String?,
    val cancellationReason: String?,
    val cancellationFee: Long = 0,
    val requestedAt: java.time.LocalDateTime,
    val offeredAt: java.time.LocalDateTime?,
    val acceptedAt: java.time.LocalDateTime?,
    val startedAt: java.time.LocalDateTime?,
    val completedAt: java.time.LocalDateTime?,
    val cancelledAt: java.time.LocalDateTime?,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    val updatedAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class TripRequest(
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
    val paymentMethod: String,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long
)

data class TripOfferResponse(
    val id: Int,
    val tripType: String,
    val pickupAddress: String,
    val pickupLandmark: String?,
    val dropoffAddress: String,
    val dropoffLandmark: String?,
    val estimatedDistanceMeters: Long,
    val estimatedDurationSeconds: Long,
    val driverNetPayout: Long,
    val paymentMethod: String,
    val offeredAt: java.time.LocalDateTime
)

data class TripResponse(
    val id: Int,
    val riderId: Int,
    val driverId: Int?,
    val vehicleId: Int?,
    val tripType: String,
    val status: String,
    val pickupAddress: String,
    val dropoffAddress: String,
    val baseFare: Long,
    val distanceCharge: Long,
    val timeCharge: Long,
    val longPickupBonus: Long,
    val platformFee: Long,
    val driverNetPayout: Long,
    val paymentMethod: String,
    val paymentStatus: String,
    val ridePin: String?,
    val createdAt: java.time.LocalDateTime
)
