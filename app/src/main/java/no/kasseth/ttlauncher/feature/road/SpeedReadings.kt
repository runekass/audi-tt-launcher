package no.kasseth.ttlauncher.feature.road

/** A GPS speed the GPS trusts to within this (about 7 km/h) is used as it is. */
const val SureSpeedAccuracy = 2f

/** A speed trusted less than [SureSpeedAccuracy], but to within this (about 14 km/h), is used smoothed. */
const val UsableSpeedAccuracy = 4f

/** A less sure speed is the middle one of this many readings, so one wrong reading never counts. */
const val SmoothedReadings = 3

/** Readings older than this are not used for smoothing; the GPS gives one a second. */
const val SmoothOverMillis = 3_500L

/**
 * The car's speed from the GPS readings, one after the other. Among buildings, trees and hills the GPS often
 * trusts its speed less for many seconds on end though the speed is nearly right, and leaving all of those out
 * kept ending the speed warning. Not thread-safe: call from one thread.
 */
class SpeedReadings {
    private class Reading(val timeMillis: Long, val speedMps: Float)

    private val recent = ArrayDeque<Reading>()

    /**
     * The speed to use at [timeMillis], in m/s, or null when it cannot be known. [accuracyMps] is null when the
     * GPS does not say how sure it is; the speed is then used as it is.
     */
    fun update(timeMillis: Long, speedMps: Float?, accuracyMps: Float?): Float? {
        while (recent.isNotEmpty() && timeMillis - recent.first().timeMillis > SmoothOverMillis) recent.removeFirst()
        if (speedMps == null || (accuracyMps != null && accuracyMps > UsableSpeedAccuracy)) return null
        recent.addLast(Reading(timeMillis, speedMps))
        while (recent.size > SmoothedReadings) recent.removeFirst()
        return when {
            accuracyMps == null || accuracyMps <= SureSpeedAccuracy -> speedMps
            recent.size < SmoothedReadings -> null
            else -> recent.map { it.speedMps }.sorted()[SmoothedReadings / 2]
        }
    }

    fun reset() = recent.clear()
}
