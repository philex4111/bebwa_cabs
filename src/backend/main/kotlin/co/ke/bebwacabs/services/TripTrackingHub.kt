package co.ke.bebwacabs.services

import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

@Serializable
data class TripLocationEvent(
    val type: String = "driver_location",
    val tripId: Int,
    val latitude: Double,
    val longitude: Double,
    val recordedAt: String
)

/** Single-process best-effort fanout; use a shared broker when running multiple app instances. */
class TripTrackingHub {
    private val subscribers = ConcurrentHashMap<Int, CopyOnWriteArraySet<Channel<TripLocationEvent>>>()

    fun subscribe(tripId: Int): Channel<TripLocationEvent> = Channel<TripLocationEvent>(capacity = 16).also { channel ->
        subscribers.computeIfAbsent(tripId) { CopyOnWriteArraySet() }.add(channel)
    }

    fun unsubscribe(tripId: Int, channel: Channel<TripLocationEvent>) {
        channel.close()
        subscribers[tripId]?.let { tripSubscribers ->
            tripSubscribers.remove(channel)
            if (tripSubscribers.isEmpty()) subscribers.remove(tripId, tripSubscribers)
        }
    }

    fun publish(tripId: Int, latitude: Double, longitude: Double) {
        val event = TripLocationEvent(
            tripId = tripId,
            latitude = latitude,
            longitude = longitude,
            recordedAt = Instant.now().toString()
        )
        subscribers[tripId]?.forEach { it.trySend(event) }
    }
}
