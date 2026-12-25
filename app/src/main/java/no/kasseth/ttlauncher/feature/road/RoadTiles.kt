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

/** The tiles to have the speed limits for: [center], where the car is, must be there; [around] should be. */
data class LimitTiles(val center: Tile, val around: Set<Tile>) {
    /** Whether these tiles already cover what [wanted] asks for, so a load is not started over. */
    fun covers(wanted: LimitTiles) = center == wanted.center && around.containsAll(wanted.around)
}

/**
 * The speed limit tiles for a car whose last position is [lat], [lon]. On an estimated position, as in a
 * tunnel, that position stays at the tunnel's mouth, so the tiles follow the estimate along the road
 * instead. Tiles ahead are included when the way the car drives is known.
 */
fun limitTiles(position: RoadPosition?, lat: Double, lon: Double): LimitTiles {
    val estimate = position?.takeIf { it.certainty == Certainty.ESTIMATED }?.point
    val atLat = estimate?.lat ?: lat
    val atLon = estimate?.lon ?: lon
    val heading = position?.takeIf { it.certainty != Certainty.UNSURE }?.heading
    return LimitTiles(Tile.of(atLat, atLon), roadTiles(atLat, atLon, heading))
}
