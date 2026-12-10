package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.ScheduledTrips
import co.ke.bebwacabs.models.TripEvents
import co.ke.bebwacabs.models.Trips
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.LocalDateTime

class ExposedScheduledTripRepository(private val database: Database) : ScheduledTripRepository {
    override suspend fun create(request: NewScheduledTrip): ScheduledTripRecord = withContext(Dispatchers.IO) {
        transaction(database) {
            val tripId = Trips.insert {
                it[riderId] = request.riderId
                it[tripType] = request.tripType
                it[status] = "REQUESTED"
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
                it[requestedAt] = request.dispatchAvailableAt
                it[createdAt] = request.createdAt
                it[updatedAt] = request.createdAt
            }[Trips.id]

            val scheduledTripId = ScheduledTrips.insert {
                it[riderId] = request.riderId
                it[ScheduledTrips.tripId] = tripId
                it[tripType] = request.tripType
                it[status] = STATUS_SCHEDULED
                it[pickupLat] = request.pickupLatitudeE6
                it[pickupLng] = request.pickupLongitudeE6
                it[pickupAddress] = request.pickupAddress
                it[pickupLandmark] = request.pickupLandmark
                it[dropoffLat] = request.dropoffLatitudeE6
                it[dropoffLng] = request.dropoffLongitudeE6
                it[dropoffAddress] = request.dropoffAddress
                it[dropoffLandmark] = request.dropoffLandmark
                it[scheduledAt] = request.scheduledAt
                it[estimatedFare] = request.totalFareMinor
                it[paymentMethod] = request.paymentMethod
                it[recurrence] = RECURRENCE_ONE_TIME
                it[recurrenceEndDate] = null
                it[assignedDriverId] = null
                it[assignedAt] = null
                it[cancelledBy] = null
                it[cancellationReason] = null
                it[createdAt] = request.createdAt
                it[updatedAt] = request.createdAt
            }[ScheduledTrips.id]

            TripEvents.insert {
                it[TripEvents.tripId] = tripId
                it[eventType] = "STATUS_CHANGE"
                it[previousStatus] = null
                it[newStatus] = "REQUESTED"
                it[actor] = "RIDER"
                it[actorId] = request.riderId
                it[metadata] = "{\"event\":\"TRIP_SCHEDULED\",\"scheduledTripId\":$scheduledTripId,\"scheduledAt\":\"${request.scheduledAt}\"}"
                it[createdAt] = request.createdAt
            }

            ScheduledTrips.selectAll().where { ScheduledTrips.id eq scheduledTripId }.single().toRecord()
        }
    }

    override suspend fun listForRider(riderId: Int, limit: Int): List<ScheduledTripRecord> = withContext(Dispatchers.IO) {
        transaction(database) {
            ScheduledTrips.selectAll()
                .where { ScheduledTrips.riderId eq riderId }
                .orderBy(ScheduledTrips.scheduledAt to SortOrder.ASC)
                .limit(limit)
                .map { it.toRecord() }
        }
    }

    override suspend fun findForRider(tripId: Int, riderId: Int): ScheduledTripRecord? = withContext(Dispatchers.IO) {
        transaction(database) {
            ScheduledTrips.selectAll()
                .where { (ScheduledTrips.id eq tripId) and (ScheduledTrips.riderId eq riderId) }
                .singleOrNull()
                ?.toRecord()
        }
    }

    override suspend fun cancelForRider(
        tripId: Int,
        riderId: Int,
        reason: String,
        now: LocalDateTime
    ): CancelScheduledTripResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val candidate = ScheduledTrips.selectAll()
                .where { (ScheduledTrips.id eq tripId) and (ScheduledTrips.riderId eq riderId) }
                .singleOrNull()
                ?: return@transaction CancelScheduledTripResult.NOT_FOUND

            val linkedTripId = candidate[ScheduledTrips.tripId]
            val linkedTrip = linkedTripId?.let { id ->
                Trips.selectAll().where { Trips.id eq id }.forUpdate().singleOrNull()
            }
            if (linkedTripId != null && (linkedTrip == null || linkedTrip[Trips.status] != "REQUESTED")) {
                return@transaction CancelScheduledTripResult.INVALID_STATE
            }

            val current = ScheduledTrips.selectAll()
                .where { (ScheduledTrips.id eq tripId) and (ScheduledTrips.riderId eq riderId) }
                .forUpdate()
                .singleOrNull()
                ?: return@transaction CancelScheduledTripResult.NOT_FOUND

            if (current[ScheduledTrips.tripId] != linkedTripId || current[ScheduledTrips.status] != STATUS_SCHEDULED ||
                !current[ScheduledTrips.scheduledAt].isAfter(now) ||
                (linkedTrip != null && linkedTrip[Trips.driverId] != null)
            ) {
                return@transaction CancelScheduledTripResult.INVALID_STATE
            }

            if (linkedTripId != null) {
                Trips.update({ Trips.id eq linkedTripId }) {
                    it[Trips.status] = STATUS_CANCELLED
                    it[Trips.cancelledBy] = "RIDER"
                    it[Trips.cancellationReason] = reason
                    it[Trips.cancellationFee] = 0
                    it[Trips.cancelledAt] = now
                    it[Trips.updatedAt] = now
                }
                TripEvents.insert {
                    it[TripEvents.tripId] = linkedTripId
                    it[eventType] = "STATUS_CHANGE"
                    it[previousStatus] = "REQUESTED"
                    it[newStatus] = STATUS_CANCELLED
                    it[actor] = "RIDER"
                    it[actorId] = riderId
                    it[metadata] = "{\"event\":\"SCHEDULED_TRIP_CANCELLED\",\"feeMinor\":0}"
                    it[createdAt] = now
                }
            }
            ScheduledTrips.update({ (ScheduledTrips.id eq tripId) and (ScheduledTrips.riderId eq riderId) }) {
                it[status] = STATUS_CANCELLED
                it[cancelledBy] = "RIDER"
                it[cancellationReason] = reason
                it[updatedAt] = now
            }
            CancelScheduledTripResult.UPDATED
        }
    }

    private fun ResultRow.toRecord() = ScheduledTripRecord(
        id = this[ScheduledTrips.id],
        riderId = this[ScheduledTrips.riderId],
        tripId = this[ScheduledTrips.tripId],
        tripType = this[ScheduledTrips.tripType],
        status = this[ScheduledTrips.status],
        pickupLatitudeE6 = this[ScheduledTrips.pickupLat],
        pickupLongitudeE6 = this[ScheduledTrips.pickupLng],
        pickupAddress = this[ScheduledTrips.pickupAddress],
        pickupLandmark = this[ScheduledTrips.pickupLandmark],
        dropoffLatitudeE6 = this[ScheduledTrips.dropoffLat],
        dropoffLongitudeE6 = this[ScheduledTrips.dropoffLng],
        dropoffAddress = this[ScheduledTrips.dropoffAddress],
        dropoffLandmark = this[ScheduledTrips.dropoffLandmark],
        scheduledAt = this[ScheduledTrips.scheduledAt],
        estimatedFareMinor = this[ScheduledTrips.estimatedFare],
        paymentMethod = this[ScheduledTrips.paymentMethod],
        recurrence = this[ScheduledTrips.recurrence],
        createdAt = this[ScheduledTrips.createdAt],
        updatedAt = this[ScheduledTrips.updatedAt]
    )

    private companion object {
        const val STATUS_SCHEDULED = "SCHEDULED"
        const val STATUS_CANCELLED = "CANCELLED"
        const val RECURRENCE_ONE_TIME = "ONE_TIME"
    }
}
