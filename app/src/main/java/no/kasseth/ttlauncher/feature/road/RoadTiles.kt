package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import no.kasseth.ttlauncher.feature.speed.Tile

/** Tiles within this distance of the car are fetched whichever way it drives. */
const val PrefetchMeters = 400.0

/**
 * Tiles this far ahead are fetched too. A speed camera is alerted 15 s before, 460 m at 110 km/h, and the
 * tile must be fetched and read before that.
 */
const val PrefetchAheadMeters = 1_500.0

/** Shorter than any tile is wide, so none is stepped over. */
private const val AheadStepMeters = 500.0

private const val MetersPerDegree = 6_371_000.0 * PI / 180

/** The road network tiles to have for a car at [lat], [lon], and further ahead when its [heading] is known. */
fun roadTiles(lat: Double, lon: Double, heading: Double?): Set<Tile> = buildSet {
    addAll(Tile.near(lat, lon, PrefetchMeters))
    if (heading == null) return@buildSet
    val north = cos(heading * PI / 180) / MetersPerDegree
    val east = sin(heading * PI / 180) / (MetersPerDegree * cos(lat * PI / 180).coerceAtLeast(0.1))
    var ahead = AheadStepMeters
    while (ahead <= PrefetchAheadMeters) {
        add(Tile.of(lat + north * ahead, lon + east * ahead))
        ahead += AheadStepMeters
    }
}
