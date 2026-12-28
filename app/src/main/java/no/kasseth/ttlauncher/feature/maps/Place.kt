package no.kasseth.ttlauncher.feature.maps

import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.DestinationConfig

/** Recent places kept, newest first. */
const val MaxRecentPlaces = 8

/** Google allows a place's position to be kept for at most 30 days; its place ID may be kept. */
const val PositionKeepDays = 30L
private val PositionKeepMillis = TimeUnit.DAYS.toMillis(PositionKeepDays)

/** The longest label, as for a page's name. */
const val MaxPlaceLabelLength = 40

/**
 * Somewhere to drive to. [lat] and [lon] are known once the address has been looked up, as for search
 * results and recent places; a destination button has only its address.
 *
 * A place found through Google has a [placeId] and no [address]: its [name] is the words Rune typed (or
 * his own name for it), never Google's name or address, which may not be kept. Its position was
 * fetched at [fetchedAt] (epoch milliseconds) and is dropped after [PositionKeepDays] days.
 */
@Serializable
data class Place(
    val name: String,
    val address: String,
    val lat: Double? = null,
    val lon: Double? = null,
    val placeId: String? = null,
    val fetchedAt: Long? = null,
) {
    val fromGoogle: Boolean get() = placeId != null

    /** What makes two entries the same place: the place ID for Google's, else the address. */
    val key: String get() = placeId?.let { "google:$it" } ?: "address:${address.lowercase(Locale.ROOT)}"

    /** The position, if one is known and still allowed to be used at [now]. */
    fun positionAt(now: Long): Pair<Double, Double>? {
        val la = lat ?: return null
        val lo = lon ?: return null
        if (fromGoogle && !positionFresh(now)) return null
        return la to lo
    }

    private fun positionFresh(now: Long): Boolean {
        val at = fetchedAt ?: return false
        return now - at in 0 until PositionKeepMillis
    }

    /** This place without a position Google no longer allows to be kept at [now]. */
    fun withoutOldPosition(now: Long): Place =
        if (!fromGoogle || (lat == null && lon == null && fetchedAt == null) || positionFresh(now)) this
        else copy(lat = null, lon = null, fetchedAt = null)

    companion object {
        fun of(destination: DestinationConfig) = Place(destination.name, destination.address)

        /** A place found through Google, under [label], with the position fetched at [now]. */
        fun google(label: String, fix: PlaceFix, now: Long) =
            Place(label, address = "", lat = fix.lat, lon = fix.lon, placeId = fix.placeId, fetchedAt = now)
    }
}

/** [place] first, without another entry for the same place, and at most [MaxRecentPlaces]. */
fun List<Place>.withRecent(place: Place): List<Place> =
    (listOf(place) + filterNot { it.key == place.key }).take(MaxRecentPlaces)

/** Every place without positions older than [PositionKeepDays] days. */
fun List<Place>.withoutOldPositions(now: Long): List<Place> = map { it.withoutOldPosition(now) }

/** [typed] trimmed, inner spaces joined, with a capital first letter. */
fun cleanLabel(typed: String): String =
    typed.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").take(MaxPlaceLabelLength).trim()
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

/**
 * The label for the place [placeId] chosen after typing [typed]. A place already among [recent] keeps the
 * label it has; another place with the same label gets a number ("Moa 2"), so the two are never mixed up.
 */
fun labelFor(typed: String, placeId: String, recent: List<Place>): String {
    recent.firstOrNull { it.placeId == placeId }?.let { return it.name }
    return uniqueLabel(cleanLabel(typed), "google:$placeId", recent)
}

/** [recent] with [place] renamed to [newName], numbered if another place has that name; unchanged if blank. */
fun List<Place>.renamed(place: Place, newName: String): List<Place> {
    val clean = cleanLabel(newName)
    if (clean.isEmpty()) return this
    val label = uniqueLabel(clean, place.key, this)
    return map { if (it.key == place.key) it.copy(name = label) else it }
}

private fun uniqueLabel(base: String, ownKey: String, recent: List<Place>): String {
    val taken = recent.filter { it.key != ownKey }.map { it.name.lowercase(Locale.getDefault()) }.toSet()
    if (base.lowercase(Locale.getDefault()) !in taken) return base
    var n = 2
    while ("$base $n".lowercase(Locale.getDefault()) in taken) n++
    return "$base $n"
}

private val json = Json { ignoreUnknownKeys = true }

fun encodePlaces(places: List<Place>): String = json.encodeToString(places)

/** Damaged text gives an empty list, so the screen still opens. */
fun decodePlaces(text: String?): List<Place> =
    text?.let { runCatching { json.decodeFromString<List<Place>>(it) }.getOrNull() }.orEmpty()
