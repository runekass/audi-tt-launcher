package no.kasseth.ttlauncher.core.model

/**
 * [id] is stored with favourites and the last station: changing it loses them.
 * [logoUrl] is the broadcaster's current logo, preferred over [logoAsset], the copy bundled with the app
 * (a file name under assets/logos). Without either, the name is shown instead.
 * [nrkChannel] is the channel's name in NRK's programme service, for NRK stations only.
 * [added] stations were found in the station directory and saved by Rune; the others come with the app.
 * With [resolveOnPlay], [streamUrl] is a playlist or an address that hands out an expiring one, and is
 * read again each time the station is played.
 */
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val logoAsset: String? = null,
    val nrkChannel: String? = null,
    val added: Boolean = false,
    val resolveOnPlay: Boolean = false,
)

/** [ids] with [id] moved [offset] places, stopping at the ends. Unchanged if [id] is not in it. */
fun moved(ids: List<String>, id: String, offset: Int): List<String> {
    val from = ids.indexOf(id)
    if (from < 0) return ids
    val to = (from + offset).coerceIn(0, ids.lastIndex)
    return ids.toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Which stations Next and Previous step through, in order, wrapping around at the ends: the favourites if
 * [favouritesOnly] is chosen and there are any, otherwise every station.
 */
fun radioQueue(all: List<RadioStation>, favourites: List<String>, favouritesOnly: Boolean): List<RadioStation> {
    val favouriteStations = favourites.mapNotNull { id -> all.find { it.id == id } }
    return if (favouritesOnly && favouriteStations.isNotEmpty()) favouriteStations else all
}

/**
 * The station after [current] in [queue], or before it if [offset] is negative, wrapping around. A station
 * outside the queue, such as one that is not a favourite, steps to the queue's first or last station.
 */
fun stepIn(queue: List<RadioStation>, current: String, offset: Int): RadioStation? {
    if (queue.isEmpty()) return null
    val index = queue.indexOfFirst { it.id == current }
    return when {
        index >= 0 -> queue[Math.floorMod(index + offset, queue.size)]
        offset > 0 -> queue.first()
        else -> queue.last()
    }
}

/**
 * The list given to the player, so the steering wheel and notification step like the launcher does: the queue,
 * with [current] first if it is not in it.
 */
fun playerQueue(queue: List<RadioStation>, current: RadioStation): List<RadioStation> =
    if (queue.any { it.id == current.id }) queue else listOf(current) + queue
