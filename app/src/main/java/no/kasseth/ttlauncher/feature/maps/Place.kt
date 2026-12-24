package no.kasseth.ttlauncher.feature.maps

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.DestinationConfig

/** Recent places kept, newest first. */
const val MaxRecentPlaces = 8

/**
 * Somewhere to drive to. [lat] and [lon] are known once the address has been looked up, as for search
 * results and recent places; a destination button has only its address.
 */
@Serializable
data class Place(val name: String, val address: String, val lat: Double? = null, val lon: Double? = null) {
    companion object {
        fun of(destination: DestinationConfig) = Place(destination.name, destination.address)
    }
}

/** [place] first, without another entry for the same address, and at most [MaxRecentPlaces]. */
fun List<Place>.withRecent(place: Place): List<Place> =
    (listOf(place) + filterNot { it.address.equals(place.address, ignoreCase = true) }).take(MaxRecentPlaces)

private val json = Json { ignoreUnknownKeys = true }

fun encodePlaces(places: List<Place>): String = json.encodeToString(places)

/** Damaged text gives an empty list, so the screen still opens. */
fun decodePlaces(text: String?): List<Place> =
    text?.let { runCatching { json.decodeFromString<List<Place>>(it) }.getOrNull() }.orEmpty()
