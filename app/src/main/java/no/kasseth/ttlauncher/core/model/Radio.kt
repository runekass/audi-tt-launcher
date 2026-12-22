package no.kasseth.ttlauncher.core.model

/** [id] is stored with favourites and the last station: changing it loses them. */
data class RadioStation(val id: String, val name: String, val streamUrl: String)

/**
 * Which stations Next and Previous step through, in order: the favourites if [current] is one of them,
 * otherwise every station. Each list wraps around at its ends.
 */
fun radioQueue(all: List<RadioStation>, favourites: List<String>, current: String?): List<RadioStation> {
    val favouriteStations = favourites.mapNotNull { id -> all.find { it.id == id } }
    return if (favouriteStations.any { it.id == current }) favouriteStations else all
}
