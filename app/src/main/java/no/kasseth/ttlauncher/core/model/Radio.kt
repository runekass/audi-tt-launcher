package no.kasseth.ttlauncher.core.model

/**
 * [id] is stored with favourites and the last station: changing it loses them.
 * [logoUrl] is the broadcaster's current logo, preferred over [logoAsset], the copy bundled with the app
 * (a file name under assets/logos). Without either, the name is shown instead.
 * [nrkChannel] is the channel's name in NRK's programme service, for NRK stations only.
 */
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val logoAsset: String? = null,
    val nrkChannel: String? = null,
)

/**
 * Which stations Next and Previous step through, in order: the favourites if [current] is one of them,
 * otherwise every station. Each list wraps around at its ends.
 */
fun radioQueue(all: List<RadioStation>, favourites: List<String>, current: String?): List<RadioStation> {
    val favouriteStations = favourites.mapNotNull { id -> all.find { it.id == id } }
    return if (favouriteStations.any { it.id == current }) favouriteStations else all
}
