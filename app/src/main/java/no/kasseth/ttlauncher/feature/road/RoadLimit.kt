package no.kasseth.ttlauncher.feature.road

import java.time.LocalDateTime
import no.kasseth.ttlauncher.feature.speed.Fix
import no.kasseth.ttlauncher.feature.speed.LimitStretch
import no.kasseth.ttlauncher.feature.speed.Match
import no.kasseth.ttlauncher.feature.speed.matchLimit

/** The road position lies on NVDB's own line, so the limit is looked for only this close to it. */
private const val OnRoadMeters = 5f

/**
 * The limit NVDB gives where [position] lies on the road, as for an estimated position in a tunnel, where the
 * speed sign keeps the last limit but no longer knows it. Matched as the speed sign matches the GPS, from the
 * point on the road and the way the car drives it, so a limit that differs by direction is told apart. Null
 * when it cannot be known: unsure of the road, no limit near, or limits that disagree.
 */
fun limitOnRoad(
    position: RoadPosition,
    stretches: Collection<LimitStretch>,
    now: LocalDateTime = LocalDateTime.now(),
    previous: Int? = null,
): Int? {
    if (position.certainty == Certainty.UNSURE) return null
    val point = position.point
    val bearing = position.forward?.let { forward ->
        val along = position.link.bearingAt(position.offset)
        (if (forward) along else (along + 180) % 360).toFloat()
    }
    return (matchLimit(Fix(point.lat, point.lon, OnRoadMeters, bearing), stretches, now, previous) as? Match.Limit)?.kmh
}
