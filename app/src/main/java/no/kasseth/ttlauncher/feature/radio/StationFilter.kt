package no.kasseth.ttlauncher.feature.radio

import java.util.Locale
import no.kasseth.ttlauncher.core.model.RadioStation

/**
 * The [stations] whose name has every word of [query] in it, in any order and any case, in the wall's
 * order. Spaces and dashes do not count, so "p1" finds "P 1" and "p 1" finds "P1". An empty query gives them all.
 */
fun stationsMatching(stations: List<RadioStation>, query: String): List<RadioStation> {
    val words = query.lowercase(Locale.ROOT).split(Separators).filter { it.isNotEmpty() }
    if (words.isEmpty()) return stations
    val joined = words.joinToString("")
    return stations.filter { station ->
        val name = station.name.lowercase(Locale.ROOT)
        val bare = name.replace(Separators, "")
        words.all { it in name } || joined in bare
    }
}

private val Separators = Regex("[\\s\\-_.]+")
