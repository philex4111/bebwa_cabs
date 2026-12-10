package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.TripEvents
import co.ke.bebwacabs.models.Trips
import co.ke.bebwacabs.models.Drivers
import co.ke.bebwacabs.models.ScheduledTrips
import co.ke.bebwacabs.models.Vehicles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greaterEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.SortOrder
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDateTime

class ExposedTripRepository(
    private val database: Database
) : TripRepository {
    override suspend fun isActiveTripParticipant(tripId: Int, userId: Int): Boolean = withContext(Dispatchers.IO) {
        transaction(database) {
            val trip = Trips.selectAll().where {
                (Trips.id eq tripId) and (Trips.status inList ACTIVE_DRIVER_TRIP_STATUSES)
            }.singleOrNull() ?: return@transaction false
            if (trip[Trips.riderId] == userId) return@transaction true
            val driverId = trip[Trips.driverId] ?: return@transaction false
            Drivers.selectAll().where {
                (Drivers.id eq driverId) and (Drivers.userId eq userId)
            }.singleOrNull() != null
        }
    }

    override suspend fun isAssignedDriverOnActiveTrip(tripId: Int, driverUserId: Int): Boolean = withContext(Dispatchers.IO) {
        transaction(database) {
            val trip = Trips.selectAll().where {
                (Trips.id eq tripId) and (Trips.status inList ACTIVE_DRIVER_TRIP_STATUSES)
            }.singleOrNull() ?: return@transaction false
            val driverId = trip[Trips.driverId] ?: return@transaction false
            Drivers.selectAll().where {
                (Drivers.id eq driverId) and (Drivers.userId eq driverUserId)
            }.singleOrNull() != null
        }
    }

    override suspend fun create(request: NewTrip): TripRecord = withContext(Dispatchers.IO) {
        transaction(database) {
            val tripId = Trips.insert {
                it[riderId] = request.riderId
                it[tripType] = request.tripType
                it[status] = REQUESTED
                it[pickupLat] = request.pickupLatitudeE6
                it[pickupLng] = request.pickupLongitudeE6
                it[pickupAddress] = request.pickupAddress
                it[pickupLandmark] = request.pickupLandmark
                it[dropoffLat] = request.dropoffLatitudeE6
                it[dropoffLng] = request.dropoffLongitudeE6
                it[dropoffAddress] = request.dropoffAddress
                it[dropoffLandmark] = request.dropoffLandmark
                it[baseFare] = request.baseFareMinor
                it[distanceCharge] = request.distanceFareMinor
                it[timeCharge] = request.timeFareMinor
                it[longPickupBonus] = 0
                it[platformFee] = 0
                it[driverNetPayout] = request.totalFareMinor
                it[estimatedDistanceMeters] = request.distanceMeters
                it[estimatedDurationSeconds] = request.durationSeconds
                it[paymentMethod] = request.paymentMethod
                it[paymentStatus] = "PENDING"
                it[ridePin] = null
                it[ridePinHash] = request.ridePinHash
                it[ridePinFailedAttempts] = 0
                it[requestedAt] = request.requestedAt
                it[createdAt] = request.requestedAt
                it[updatedAt] = request.requestedAt
            }[Trips.id]

            TripEvents.insert {
                it[TripEvents.tripId] = tripId
                it[eventType] = "STATUS_CHANGE"
                it[previousStatus] = null
                it[newStatus] = REQUESTED
                it[actor] = "RIDER"
                it[actorId] = request.riderId
                it[metadata] = "{\"event\":\"TRIP_REQUESTED\"}"
                it[createdAt] = request.requestedAt
            }

            Trips.selectAll().where { Trips.id eq tripId }.single().toRecord()
        }
    }

    override suspend fun findById(id: Int): TripRecord? = withContext(Dispatchers.IO) {
        transaction(database) {
            Trips.selectAll().where { Trips.id eq id }.singleOrNull()?.toRecord()
        }
    }

    override suspend fun cancelTrip(
        tripId: Int,
        actorUserId: Int,
        actorType: String,
        reason: String,
        now: LocalDateTime
    ): TripCancellationResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val trip = Trips.selectAll().where { Trips.id eq tripId }.forUpdate().singleOrNull()
                ?: return@transaction TripCancellationResult.NOT_FOUND

            val currentStatus = trip[Trips.status]
            val authorized = when (actorType) {
                RIDER -> trip[Trips.riderId] == actorUserId
                DRIVER -> Drivers.selectAll().where { Drivers.userId eq actorUserId }
                    .singleOrNull()?.get(Drivers.id) == trip[Trips.driverId]
                else -> false
            }
            if (!authorized) return@transaction TripCancellationResult.FORBIDDEN
            val canCancel = currentStatus == REQUESTED && actorType == RIDER ||
                currentStatus in CANCELLABLE_ASSIGNED_STATUSES
            if (!canCancel) {
                return@transaction TripCancellationResult.INVALID_STATE
            }

            Trips.update({ Trips.id eq tripId }) {
                it[Trips.status] = CANCELLED
                it[Trips.cancelledBy] = actorType
                it[Trips.cancellationReason] = reason
                it[Trips.cancellationFee] = 0
                it[Trips.cancelledAt] = now
                it[Trips.updatedAt] = now
            }
            ScheduledTrips.update({ ScheduledTrips.tripId eq tripId }) {
                it[ScheduledTrips.status] = CANCELLED
                it[ScheduledTrips.cancelledBy] = actorType
                it[ScheduledTrips.cancellationReason] = reason
                it[ScheduledTrips.updatedAt] = now
            }
            TripEvents.insert {
                it[TripEvents.tripId] = tripId
                it[TripEvents.eventType] = "STATUS_CHANGE"
                it[TripEvents.previousStatus] = currentStatus
                it[TripEvents.newStatus] = CANCELLED
                it[TripEvents.actor] = actorType
                it[TripEvents.actorId] = actorUserId
                it[TripEvents.metadata] = "{\"event\":\"TRIP_CANCELLED\",\"feeMinor\":0}"
                it[TripEvents.createdAt] = now
            }
            TripCancellationResult.UPDATED
        }
    }

    override suspend fun findOffersForDriver(
        driverUserId: Int,
        now: LocalDateTime,
        locationFreshnessSeconds: Long,
        limit: Int
    ): List<TripOfferRecord> = withContext(Dispatchers.IO) {
        transaction(database) {
            val driver = eligibleDriver(driverUserId, now, locationFreshnessSeconds) ?: return@transaction emptyList()
            val latitude = driver[Drivers.currentLat] ?: return@transaction emptyList()
            val longitude = driver[Drivers.currentLng] ?: return@transaction emptyList()
            val latitudeDelta = kotlin.math.ceil(OFFER_SEARCH_RADIUS_METERS / METERS_PER_DEGREE * COORDINATE_SCALE).toLong()
            val longitudeDelta = kotlin.math.ceil(
                OFFER_SEARCH_RADIUS_METERS / (METERS_PER_DEGREE * kotlin.math.abs(kotlin.math.cos(Math.toRadians(latitude / COORDINATE_SCALE))).coerceAtLeast(0.01)) * COORDINATE_SCALE
            ).toLong()
            val minLatitude = (latitude - latitudeDelta).coerceAtLeast(-MAX_LATITUDE_E6)
            val maxLatitude = (latitude + latitudeDelta).coerceAtMost(MAX_LATITUDE_E6)
            val candidateRows = Trips.selectAll().where {
                (Trips.status eq REQUESTED) and
                    (Trips.requestedAt lessEq now) and
                    (Trips.pickupLat greaterEq minLatitude) and
                    (Trips.pickupLat lessEq maxLatitude) and
                    (Trips.pickupLng greaterEq longitude - longitudeDelta) and
                    (Trips.pickupLng lessEq longitude + longitudeDelta)
            }.orderBy(Trips.requestedAt to SortOrder.ASC).limit(limit).toList()
            val tripIds = candidateRows.map { it[Trips.id] }
            val scheduledPickupTimes = if (tripIds.isEmpty()) emptyMap() else {
                ScheduledTrips.selectAll().where { ScheduledTrips.tripId inList tripIds }
                    .associate { row -> row[ScheduledTrips.tripId]!! to row[ScheduledTrips.scheduledAt] }
            }
            candidateRows.mapNotNull { row ->
                    if (distanceMeters(latitude, longitude, row[Trips.pickupLat], row[Trips.pickupLng]) > OFFER_SEARCH_RADIUS_METERS) {
                        null
                    } else {
                        TripOfferRecord(
                            tripId = row[Trips.id],
                            distanceToPickupMeters = distanceMeters(latitude, longitude, row[Trips.pickupLat], row[Trips.pickupLng]),
                            tripType = row[Trips.tripType],
                            pickupLatitudeE6 = row[Trips.pickupLat],
                            pickupLongitudeE6 = row[Trips.pickupLng],
                            pickupAddress = row[Trips.pickupAddress],
                            pickupLandmark = row[Trips.pickupLandmark],
                            dropoffLatitudeE6 = row[Trips.dropoffLat],
                            dropoffLongitudeE6 = row[Trips.dropoffLng],
                            dropoffAddress = row[Trips.dropoffAddress],
                            dropoffLandmark = row[Trips.dropoffLandmark],
                            estimatedDistanceMeters = row[Trips.estimatedDistanceMeters],
                            estimatedDurationSeconds = row[Trips.estimatedDurationSeconds],
                            driverNetPayoutMinor = row[Trips.driverNetPayout],
                            paymentMethod = row[Trips.paymentMethod],
                            requestedAt = row[Trips.requestedAt],
                            scheduledPickupAt = scheduledPickupTimes[row[Trips.id]]
                        )
                    }
                }.take(limit)
        }
    }

    override suspend fun acceptRequestedTrip(
        tripId: Int,
        driverUserId: Int,
        now: LocalDateTime,
        locationFreshnessSeconds: Long,
        maximumPickupDistanceMeters: Long
    ): TripAcceptanceResult = withContext(Dispatchers.IO) {
        transaction(database) {
            // Locking the driver row serializes simultaneous accepts by the same driver.
            val driver = Drivers.selectAll().where { Drivers.userId eq driverUserId }.forUpdate().singleOrNull()
                ?: return@transaction TripAcceptanceResult.DRIVER_NOT_READY
            if (!driverIsEligible(driver, now, locationFreshnessSeconds)) {
                if (driver[Drivers.isOnline] == 1 && !driverDocumentsCurrent(driver, now)) {
                    Drivers.update({ Drivers.id eq driver[Drivers.id] }) {
                        it[Drivers.isOnline] = 0
                        it[Drivers.updatedAt] = now
                    }
                }
                return@transaction TripAcceptanceResult.DRIVER_NOT_READY
            }
            val latitude = driver[Drivers.currentLat] ?: return@transaction TripAcceptanceResult.DRIVER_NOT_READY
            val longitude = driver[Drivers.currentLng] ?: return@transaction TripAcceptanceResult.DRIVER_NOT_READY

            if (Trips.selectAll().where {
                    (Trips.driverId eq driver[Drivers.id]) and
                        (Trips.status inList ACTIVE_DRIVER_TRIP_STATUSES)
                }.any()
            ) return@transaction TripAcceptanceResult.DRIVER_BUSY

            val trip = Trips.selectAll().where { Trips.id eq tripId }.forUpdate().singleOrNull()
                ?: return@transaction TripAcceptanceResult.TRIP_NOT_FOUND
            if (trip[Trips.status] != REQUESTED || trip[Trips.driverId] != null) {
                return@transaction TripAcceptanceResult.TRIP_UNAVAILABLE
            }
            if (trip[Trips.requestedAt].isAfter(now)) return@transaction TripAcceptanceResult.TRIP_UNAVAILABLE
            if (distanceMeters(latitude, longitude, trip[Trips.pickupLat], trip[Trips.pickupLng]) > maximumPickupDistanceMeters) {
                return@transaction TripAcceptanceResult.TOO_FAR
            }

            val vehicleId = Vehicles.selectAll().where {
                (Vehicles.driverId eq driver[Drivers.id]) and
                    (Vehicles.verificationStatus eq VERIFIED) and
                    (Vehicles.isActive eq 1) and
                    (Vehicles.insuranceExpiry greater now) and
                    (Vehicles.inspectionExpiry greater now)
            }.singleOrNull()?.get(Vehicles.id) ?: return@transaction TripAcceptanceResult.DRIVER_NOT_READY

            Trips.update({ Trips.id eq tripId }) {
                it[Trips.driverId] = driver[Drivers.id]
                it[Trips.vehicleId] = vehicleId
                it[Trips.status] = ACCEPTED
                it[Trips.acceptedAt] = now
                it[Trips.updatedAt] = now
            }
            ScheduledTrips.update({ ScheduledTrips.tripId eq tripId }) {
                it[ScheduledTrips.status] = "DRIVER_ASSIGNED"
                it[ScheduledTrips.assignedDriverId] = driver[Drivers.id]
                it[ScheduledTrips.assignedAt] = now
                it[ScheduledTrips.updatedAt] = now
            }
            TripEvents.insert {
                it[TripEvents.tripId] = tripId
                it[eventType] = "STATUS_CHANGE"
                it[previousStatus] = REQUESTED
                it[newStatus] = ACCEPTED
                it[actor] = "DRIVER"
                it[actorId] = driverUserId
                it[metadata] = "{\"event\":\"TRIP_ACCEPTED\",\"vehicleId\":$vehicleId}"
                it[createdAt] = now
            }
            TripAcceptanceResult.ACCEPTED
        }
    }

    override suspend fun progressTrip(
        tripId: Int,
        driverUserId: Int,
        step: TripProgressStep,
        now: LocalDateTime,
        ridePinHash: String?,
        legacyRidePin: String?
    ): TripProgressResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val driverId = Drivers.selectAll().where { Drivers.userId eq driverUserId }
                .singleOrNull()?.get(Drivers.id)
                ?: return@transaction TripProgressResult.FORBIDDEN
            val trip = Trips.selectAll().where { Trips.id eq tripId }.forUpdate().singleOrNull()
                ?: return@transaction TripProgressResult.NOT_FOUND
            if (trip[Trips.driverId] != driverId) return@transaction TripProgressResult.FORBIDDEN

            val previousStatus = trip[Trips.status]
            val expectedPrevious = when (step) {
                TripProgressStep.EN_ROUTE_TO_PICKUP -> ACCEPTED
                TripProgressStep.ARRIVED -> EN_ROUTE_TO_PICKUP
                TripProgressStep.STARTED -> ARRIVED
                TripProgressStep.COMPLETED -> STARTED
            }
            if (previousStatus != expectedPrevious) return@transaction TripProgressResult.INVALID_TRANSITION

            if (step == TripProgressStep.STARTED) {
                if (trip[Trips.ridePinFailedAttempts] >= MAX_RIDE_PIN_ATTEMPTS) {
                    return@transaction TripProgressResult.PIN_LOCKED
                }
                val storedHash = trip[Trips.ridePinHash]
                val hashMatches = storedHash != null && ridePinHash != null && constantTimeEquals(storedHash, ridePinHash)
                val legacyMatches = storedHash == null && trip[Trips.ridePin] != null && legacyRidePin != null &&
                    constantTimeEquals(trip[Trips.ridePin]!!, legacyRidePin)
                if (!hashMatches && !legacyMatches) {
                    val attempts = trip[Trips.ridePinFailedAttempts] + 1
                    Trips.update({ Trips.id eq tripId }) { it[ridePinFailedAttempts] = attempts; it[updatedAt] = now }
                    TripEvents.insert {
                        it[TripEvents.tripId] = tripId
                        it[TripEvents.eventType] = "PIN_VERIFICATION"
                        it[TripEvents.previousStatus] = previousStatus
                        it[TripEvents.newStatus] = previousStatus
                        it[TripEvents.actor] = "DRIVER"
                        it[TripEvents.actorId] = driverUserId
                        it[TripEvents.metadata] = "{\"result\":\"FAILED\",\"attempt\":$attempts}"
                        it[TripEvents.createdAt] = now
                    }
                    return@transaction if (attempts >= MAX_RIDE_PIN_ATTEMPTS) {
                        TripProgressResult.PIN_LOCKED
                    } else {
                        TripProgressResult.INVALID_PIN
                    }
                }
            }

            Trips.update({ Trips.id eq tripId }) {
                it[Trips.status] = step.name
                it[updatedAt] = now
                when (step) {
                    TripProgressStep.EN_ROUTE_TO_PICKUP -> Unit
                    TripProgressStep.ARRIVED -> Unit
                    TripProgressStep.STARTED -> {
                        it[Trips.startedAt] = now
                        // Retain neither clear-text nor hashed PIN after successful verification.
                        it[Trips.ridePin] = null
                        it[Trips.ridePinHash] = null
                    }
                    TripProgressStep.COMPLETED -> {
                        it[Trips.completedAt] = now
                        val startedAt = trip[Trips.startedAt]
                        val durationMinutes = startedAt?.let { Duration.between(it, now).toMinutes() } ?: 0L
                        it[Trips.actualDurationMin] = durationMinutes.coerceAtLeast(0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    }
                }
            }
            val scheduledStatus = when (step) {
                TripProgressStep.EN_ROUTE_TO_PICKUP, TripProgressStep.ARRIVED -> "DRIVER_ASSIGNED"
                TripProgressStep.STARTED -> "IN_PROGRESS"
                TripProgressStep.COMPLETED -> "COMPLETED"
            }
            ScheduledTrips.update({ ScheduledTrips.tripId eq tripId }) {
                it[ScheduledTrips.status] = scheduledStatus
                it[ScheduledTrips.updatedAt] = now
            }
            if (step == TripProgressStep.STARTED) {
                TripEvents.insert {
                    it[TripEvents.tripId] = tripId
                    it[TripEvents.eventType] = "PIN_VERIFICATION"
                    it[TripEvents.previousStatus] = previousStatus
                    it[TripEvents.newStatus] = previousStatus
                    it[TripEvents.actor] = "DRIVER"
                    it[TripEvents.actorId] = driverUserId
                    it[TripEvents.metadata] = "{\"result\":\"SUCCESS\"}"
                    it[TripEvents.createdAt] = now
                }
            }
            TripEvents.insert {
                it[TripEvents.tripId] = tripId
                it[TripEvents.eventType] = "STATUS_CHANGE"
                it[TripEvents.previousStatus] = previousStatus
                it[TripEvents.newStatus] = step.name
                it[TripEvents.actor] = "DRIVER"
                it[TripEvents.actorId] = driverUserId
                it[TripEvents.metadata] = "{\"event\":\"TRIP_${step.name}\"}"
                it[TripEvents.createdAt] = now
            }
            TripProgressResult.UPDATED
        }
    }

    override suspend fun findActiveTripForDriver(driverUserId: Int): TripRecord? = withContext(Dispatchers.IO) {
        transaction(database) {
            val driverId = Drivers.selectAll().where { Drivers.userId eq driverUserId }
                .singleOrNull()?.get(Drivers.id) ?: return@transaction null
            Trips.selectAll().where {
                (Trips.driverId eq driverId) and (Trips.status inList ACTIVE_DRIVER_TRIP_STATUSES)
            }.orderBy(Trips.acceptedAt to SortOrder.DESC)
                .limit(1)
                .singleOrNull()?.toRecord()
        }
    }

    private fun constantTimeEquals(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), actual.toByteArray(Charsets.UTF_8))

    private fun eligibleDriver(driverUserId: Int, now: LocalDateTime, locationFreshnessSeconds: Long) =
        Drivers.selectAll().where { Drivers.userId eq driverUserId }.singleOrNull()
            ?.takeIf { driverIsEligible(it, now, locationFreshnessSeconds) }

    private fun driverIsEligible(
        driver: ResultRow,
        now: LocalDateTime,
        locationFreshnessSeconds: Long
    ): Boolean {
        val locationUpdatedAt = driver[Drivers.lastLocationUpdate]
        if (driver[Drivers.verificationStatus] != VERIFIED || driver[Drivers.isOnline] != 1) return false
        if (driver[Drivers.currentLat] == null || driver[Drivers.currentLng] == null) return false
        if (locationUpdatedAt == null || locationUpdatedAt.isBefore(now.minusSeconds(locationFreshnessSeconds))) return false
        if (!driverDocumentsCurrent(driver, now)) return false
        return Vehicles.selectAll().where {
            (Vehicles.driverId eq driver[Drivers.id]) and
                (Vehicles.verificationStatus eq VERIFIED) and
                (Vehicles.isActive eq 1) and
                (Vehicles.insuranceExpiry greater now) and
                (Vehicles.inspectionExpiry greater now)
        }.any()
    }

    private fun driverDocumentsCurrent(driver: ResultRow, now: LocalDateTime): Boolean =
        driver[Drivers.licenseExpiry].isAfter(now) &&
            (driver[Drivers.psvBadgeExpiry]?.isAfter(now) != false)

    private fun distanceMeters(lat1E6: Long, lon1E6: Long, lat2E6: Long, lon2E6: Long): Long {
        val lat1 = Math.toRadians(lat1E6 / COORDINATE_SCALE)
        val lat2 = Math.toRadians(lat2E6 / COORDINATE_SCALE)
        val deltaLat = lat2 - lat1
        val deltaLon = Math.toRadians((lon2E6 - lon1E6) / COORDINATE_SCALE)
        val a = kotlin.math.sin(deltaLat / 2).let { it * it } +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) *
            kotlin.math.sin(deltaLon / 2).let { it * it }
        return (EARTH_RADIUS_METERS * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))).toLong()
    }

    private fun ResultRow.toRecord() = TripRecord(
        id = this[Trips.id],
        riderId = this[Trips.riderId],
        driverId = this[Trips.driverId],
        vehicleId = this[Trips.vehicleId],
        tripType = this[Trips.tripType],
        status = this[Trips.status],
        pickupLatitudeE6 = this[Trips.pickupLat],
        pickupLongitudeE6 = this[Trips.pickupLng],
        pickupAddress = this[Trips.pickupAddress],
        pickupLandmark = this[Trips.pickupLandmark],
        dropoffLatitudeE6 = this[Trips.dropoffLat],
        dropoffLongitudeE6 = this[Trips.dropoffLng],
        dropoffAddress = this[Trips.dropoffAddress],
        dropoffLandmark = this[Trips.dropoffLandmark],
        baseFareMinor = this[Trips.baseFare],
        distanceFareMinor = this[Trips.distanceCharge],
        timeFareMinor = this[Trips.timeCharge],
        platformFeeMinor = this[Trips.platformFee],
        driverNetPayoutMinor = this[Trips.driverNetPayout],
        estimatedDistanceMeters = this[Trips.estimatedDistanceMeters],
        estimatedDurationSeconds = this[Trips.estimatedDurationSeconds],
        paymentMethod = this[Trips.paymentMethod],
        paymentStatus = this[Trips.paymentStatus],
        requestedAt = this[Trips.requestedAt],
        acceptedAt = this[Trips.acceptedAt],
        createdAt = this[Trips.createdAt],
        updatedAt = this[Trips.updatedAt]
    )

    private companion object {
        const val REQUESTED = "REQUESTED"
        const val CANCELLED = "CANCELLED"
        const val ACCEPTED = "ACCEPTED"
        const val EN_ROUTE_TO_PICKUP = "EN_ROUTE_TO_PICKUP"
        const val ARRIVED = "ARRIVED"
        const val STARTED = "STARTED"
        const val COMPLETED = "COMPLETED"
        const val RIDER = "RIDER"
        const val DRIVER = "DRIVER"
        const val VERIFIED = "VERIFIED"
        const val COORDINATE_SCALE = 1_000_000.0
        const val EARTH_RADIUS_METERS = 6_371_000.0
        const val OFFER_SEARCH_RADIUS_METERS = 10_000L
        const val METERS_PER_DEGREE = 111_320.0
        const val MAX_LATITUDE_E6 = 90_000_000L
        val ACTIVE_DRIVER_TRIP_STATUSES = listOf("ACCEPTED", "EN_ROUTE_TO_PICKUP", "ARRIVED", "STARTED")
        val CANCELLABLE_ASSIGNED_STATUSES = listOf("ACCEPTED", "EN_ROUTE_TO_PICKUP", "ARRIVED")
        const val MAX_RIDE_PIN_ATTEMPTS = 5
    }
}
