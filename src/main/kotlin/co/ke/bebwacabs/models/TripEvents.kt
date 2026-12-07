package co.ke.bebwacabs.models

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime

object TripEvents : Table("trip_events") {
    val id = integer("id").autoIncrement()
    val tripId = integer("trip_id").references(Trips.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val eventType = varchar("event_type", 30) // STATUS_CHANGE, LOCATION_UPDATE, PAYMENT, PIN_VERIFICATION, etc.
    val previousStatus = varchar("previous_status", 30).nullable()
    val newStatus = varchar("new_status", 30).nullable()
    val actor = varchar("actor", 20) // RIDER, DRIVER, SYSTEM
    val actorId = integer("actor_id")
    val metadata = varchar("metadata", 2000).nullable() // JSON string
    val createdAt = datetime("created_at")

    override val primaryKey = PrimaryKey(id)
}

data class TripEvent(
    val id: Int? = null,
    val tripId: Int?,
    val eventType: String,
    val previousStatus: String?,
    val newStatus: String?,
    val actor: String,
    val actorId: Int,
    val metadata: String?,
    val createdAt: java.time.LocalDateTime = java.time.LocalDateTime.now()
)

data class TripEventRequest(
    val tripId: Int,
    val eventType: String,
    val previousStatus: String?,
    val newStatus: String?,
    val actor: String,
    val actorId: Int,
    val metadata: String?
)
