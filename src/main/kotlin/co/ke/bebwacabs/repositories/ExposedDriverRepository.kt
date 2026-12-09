package co.ke.bebwacabs.repositories

import co.ke.bebwacabs.models.Drivers
import co.ke.bebwacabs.models.Users
import co.ke.bebwacabs.models.Vehicles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.SortOrder
import java.time.LocalDateTime

class ExposedDriverRepository(
    private val database: Database
) : DriverRepository {
    override suspend fun findApplicationByUserId(userId: Int): DriverApplicationStatus? = withContext(Dispatchers.IO) {
        transaction(database) {
            Drivers.selectAll()
                .where { Drivers.userId eq userId }
                .singleOrNull()
                ?.toStatus()
        }
    }

    override suspend fun createApplication(application: NewDriverApplication): DriverApplicationStatus = withContext(Dispatchers.IO) {
        try {
            transaction(database) {
                val id = Drivers.insert {
                    it[userId] = application.userId
                    it[licenseNumber] = application.encryptedLicenseNumber
                    it[licenseNumberHash] = application.licenseNumberHash
                    it[licenseExpiry] = application.licenseExpiry
                    it[psvBadgeNumber] = application.encryptedPsvBadgeNumber
                    it[psvBadgeNumberHash] = application.psvBadgeNumberHash
                    it[psvBadgeExpiry] = application.psvBadgeExpiry
                    it[nationalId] = application.encryptedNationalId
                    it[nationalIdHash] = application.nationalIdHash
                    it[verificationStatus] = "PENDING"
                    it[isOnline] = 0
                    it[walletBalance] = 0
                    it[commissionDebt] = 0
                    it[rating] = 500
                    it[totalTrips] = 0
                    it[createdAt] = application.createdAt
                    it[updatedAt] = application.createdAt
                }[Drivers.id]

                DriverApplicationStatus(id, application.userId, "PENDING", application.createdAt)
            }
        } catch (cause: Exception) {
            if (cause.hasSqlState("23505")) throw DuplicateDriverApplicationException()
            throw cause
        }
    }

    override suspend fun listApplications(status: String): List<DriverApplicationStatus> = withContext(Dispatchers.IO) {
        transaction(database) {
            Drivers.selectAll()
                .where { Drivers.verificationStatus eq status }
                .orderBy(Drivers.createdAt to SortOrder.ASC)
                .map { it.toStatus() }
        }
    }

    override suspend fun findApplicationForReview(driverId: Int): DriverApplicationReview? = withContext(Dispatchers.IO) {
        transaction(database) {
            Drivers.selectAll()
                .where { Drivers.id eq driverId }
                .singleOrNull()
                ?.let {
                    DriverApplicationReview(
                        id = it[Drivers.id],
                        userId = it[Drivers.userId],
                        encryptedLicenseNumber = it[Drivers.licenseNumber],
                        licenseExpiry = it[Drivers.licenseExpiry],
                        encryptedPsvBadgeNumber = it[Drivers.psvBadgeNumber],
                        psvBadgeExpiry = it[Drivers.psvBadgeExpiry],
                        encryptedNationalId = it[Drivers.nationalId],
                        verificationStatus = it[Drivers.verificationStatus],
                        createdAt = it[Drivers.createdAt]
                    )
                }
        }
    }

    override suspend fun reviewApplication(
        driverId: Int,
        reviewerUserId: Int,
        approved: Boolean,
        reason: String?,
        now: LocalDateTime
    ): DriverReviewResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val driver = Drivers.selectAll().where { Drivers.id eq driverId }.forUpdate().singleOrNull()
                ?: return@transaction DriverReviewResult.NOT_FOUND
            if (driver[Drivers.verificationStatus] != "PENDING") return@transaction DriverReviewResult.INVALID_STATE
            if (approved && (
                    !driver[Drivers.licenseExpiry].isAfter(now) ||
                        driver[Drivers.psvBadgeExpiry]?.isAfter(now) == false
                    )
            ) return@transaction DriverReviewResult.DOCUMENTS_EXPIRED

            val nextStatus = if (approved) "VERIFIED" else "REJECTED"
            Drivers.update({ Drivers.id eq driverId }) {
                it[verificationStatus] = nextStatus
                it[reviewedBy] = reviewerUserId
                it[reviewedAt] = now
                it[rejectionReason] = reason
                it[updatedAt] = now
                if (!approved) it[isOnline] = 0
            }
            if (approved) {
                Users.update({ Users.id eq driver[Drivers.userId] }) {
                    it[role] = "DRIVER"
                    it[updatedAt] = now
                }
            }
            DriverReviewResult.UPDATED
        }
    }

    override suspend fun setAvailability(
        userId: Int,
        online: Boolean,
        latitudeE6: Long?,
        longitudeE6: Long?,
        now: LocalDateTime
    ): DriverAvailabilityResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val driver = Drivers.selectAll().where { Drivers.userId eq userId }.forUpdate().singleOrNull()
                ?: return@transaction DriverAvailabilityResult.NOT_FOUND
            if (driver[Drivers.verificationStatus] != "VERIFIED") return@transaction DriverAvailabilityResult.NOT_APPROVED

            if (online) {
                if (!driverDocumentsCurrent(driver, now) || !hasValidApprovedVehicle(driver[Drivers.id], now)) {
                    return@transaction DriverAvailabilityResult.VEHICLE_NOT_READY
                }
                if (latitudeE6 == null || longitudeE6 == null) return@transaction DriverAvailabilityResult.VEHICLE_NOT_READY
                Drivers.update({ Drivers.id eq driver[Drivers.id] }) {
                    it[isOnline] = 1
                    it[currentLat] = latitudeE6
                    it[currentLng] = longitudeE6
                    it[lastLocationUpdate] = now
                    it[updatedAt] = now
                }
            } else {
                Drivers.update({ Drivers.id eq driver[Drivers.id] }) {
                    it[isOnline] = 0
                    it[updatedAt] = now
                }
            }
            DriverAvailabilityResult.UPDATED
        }
    }

    override suspend fun updateLocation(
        userId: Int,
        latitudeE6: Long,
        longitudeE6: Long,
        now: LocalDateTime
    ): DriverAvailabilityResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val driver = Drivers.selectAll().where { Drivers.userId eq userId }.forUpdate().singleOrNull()
                ?: return@transaction DriverAvailabilityResult.NOT_FOUND
            if (driver[Drivers.verificationStatus] != "VERIFIED") return@transaction DriverAvailabilityResult.NOT_APPROVED
            if (driver[Drivers.isOnline] != 1) return@transaction DriverAvailabilityResult.OFFLINE
            if (!driverDocumentsCurrent(driver, now) || !hasValidApprovedVehicle(driver[Drivers.id], now)) {
                Drivers.update({ Drivers.id eq driver[Drivers.id] }) {
                    it[isOnline] = 0
                    it[updatedAt] = now
                }
                return@transaction DriverAvailabilityResult.VEHICLE_NOT_READY
            }

            Drivers.update({ Drivers.id eq driver[Drivers.id] }) {
                it[currentLat] = latitudeE6
                it[currentLng] = longitudeE6
                it[lastLocationUpdate] = now
                it[updatedAt] = now
            }
            DriverAvailabilityResult.UPDATED
        }
    }

    override suspend fun createVehicleApplication(application: NewVehicleApplication): VehicleApplicationStatus = withContext(Dispatchers.IO) {
        try {
            transaction(database) {
                val id = Vehicles.insert {
                    it[driverId] = application.driverId
                    it[plateNumber] = application.plateNumber
                    it[make] = application.make
                    it[model] = application.model
                    it[year] = application.year
                    it[color] = application.color
                    it[capacity] = application.capacity
                    it[fuelType] = application.fuelType
                    it[insuranceExpiry] = application.insuranceExpiry
                    it[inspectionExpiry] = application.inspectionExpiry
                    it[isActive] = 0
                    it[verificationStatus] = "PENDING"
                    it[createdAt] = application.createdAt
                    it[updatedAt] = application.createdAt
                }[Vehicles.id]

                Vehicles.selectAll().where { Vehicles.id eq id }.single().toVehicleStatus()
            }
        } catch (cause: Exception) {
            if (cause.hasSqlState("23505")) throw DuplicateVehicleApplicationException()
            throw cause
        }
    }

    override suspend fun findVehicleApplicationByUserId(userId: Int): VehicleApplicationStatus? = withContext(Dispatchers.IO) {
        transaction(database) {
            val driverId = Drivers.selectAll().where { Drivers.userId eq userId }.singleOrNull()?.get(Drivers.id)
                ?: return@transaction null
            Vehicles.selectAll().where { Vehicles.driverId eq driverId }.singleOrNull()?.toVehicleStatus()
        }
    }

    override suspend fun findVehicleApplicationById(vehicleId: Int): VehicleApplicationStatus? = withContext(Dispatchers.IO) {
        transaction(database) {
            Vehicles.selectAll().where { Vehicles.id eq vehicleId }.singleOrNull()?.toVehicleStatus()
        }
    }

    override suspend fun listVehicleApplications(status: String): List<VehicleApplicationStatus> = withContext(Dispatchers.IO) {
        transaction(database) {
            Vehicles.selectAll()
                .where { Vehicles.verificationStatus eq status }
                .orderBy(Vehicles.createdAt to SortOrder.ASC)
                .map { it.toVehicleStatus() }
        }
    }

    override suspend fun reviewVehicle(
        vehicleId: Int,
        reviewerUserId: Int,
        approved: Boolean,
        reason: String?,
        now: LocalDateTime
    ): VehicleReviewResult = withContext(Dispatchers.IO) {
        transaction(database) {
            val vehicle = Vehicles.selectAll().where { Vehicles.id eq vehicleId }.forUpdate().singleOrNull()
                ?: return@transaction VehicleReviewResult.NOT_FOUND
            if (vehicle[Vehicles.verificationStatus] != "PENDING") return@transaction VehicleReviewResult.INVALID_STATE
            if (approved && (
                    !vehicle[Vehicles.insuranceExpiry].isAfter(now) ||
                        !vehicle[Vehicles.inspectionExpiry].isAfter(now)
                    )
            ) return@transaction VehicleReviewResult.DOCUMENTS_EXPIRED

            Vehicles.update({ Vehicles.id eq vehicleId }) {
                it[verificationStatus] = if (approved) "VERIFIED" else "REJECTED"
                it[isActive] = if (approved) 1 else 0
                it[reviewedBy] = reviewerUserId
                it[reviewedAt] = now
                it[rejectionReason] = reason
                it[updatedAt] = now
            }
            VehicleReviewResult.UPDATED
        }
    }

    private fun org.jetbrains.exposed.sql.ResultRow.toVehicleStatus() = VehicleApplicationStatus(
        id = this[Vehicles.id],
        driverId = this[Vehicles.driverId],
        plateNumber = this[Vehicles.plateNumber],
        make = this[Vehicles.make],
        model = this[Vehicles.model],
        year = this[Vehicles.year],
        color = this[Vehicles.color],
        capacity = this[Vehicles.capacity],
        fuelType = this[Vehicles.fuelType],
        insuranceExpiry = this[Vehicles.insuranceExpiry],
        inspectionExpiry = this[Vehicles.inspectionExpiry],
        verificationStatus = this[Vehicles.verificationStatus],
        isActive = this[Vehicles.isActive] == 1,
        createdAt = this[Vehicles.createdAt],
        reviewedAt = this[Vehicles.reviewedAt],
        rejectionReason = this[Vehicles.rejectionReason]
    )

    private fun org.jetbrains.exposed.sql.ResultRow.toStatus() = DriverApplicationStatus(
        id = this[Drivers.id],
        userId = this[Drivers.userId],
        verificationStatus = this[Drivers.verificationStatus],
        createdAt = this[Drivers.createdAt],
        reviewedAt = this[Drivers.reviewedAt],
        rejectionReason = this[Drivers.rejectionReason]
    )

    private fun driverDocumentsCurrent(driver: org.jetbrains.exposed.sql.ResultRow, now: LocalDateTime): Boolean =
        driver[Drivers.licenseExpiry].isAfter(now) &&
            (driver[Drivers.psvBadgeExpiry]?.isAfter(now) != false)

    private fun hasValidApprovedVehicle(driverId: Int, now: LocalDateTime): Boolean =
        Vehicles.selectAll().where {
            (Vehicles.driverId eq driverId) and
                (Vehicles.verificationStatus eq "VERIFIED") and
                (Vehicles.isActive eq 1) and
                (Vehicles.insuranceExpiry greater now) and
                (Vehicles.inspectionExpiry greater now)
        }.any()

    private fun Throwable.hasSqlState(state: String): Boolean {
        var current: Throwable? = this
        while (current != null) {
            if ((current as? java.sql.SQLException)?.sqlState == state) return true
            current = current.cause
        }
        return false
    }
}
