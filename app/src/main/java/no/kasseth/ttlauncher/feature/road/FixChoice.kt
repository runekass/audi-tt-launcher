package no.kasseth.ttlauncher.feature.road

/** A worse position from another provider is taken only when the better one is this old. */
const val PreferBetterMillis = 2_000L

/**
 * Whether a new position replaces the one held, when several providers (fused, GPS, network) report at
 * once: never an older one, and a clearly less accurate one only once the better one is
 * [PreferBetterMillis] old. Otherwise a rough network position every few seconds would pull the car off
 * the road and back. Times are elapsed-realtime nanoseconds, accuracies metres.
 */
fun replacesFix(newNanos: Long, newAccuracy: Float, oldNanos: Long, oldAccuracy: Float): Boolean {
    if (newNanos <= oldNanos) return false
    val newerMillis = (newNanos - oldNanos) / 1_000_000
    return newAccuracy <= oldAccuracy + 10 || newerMillis > PreferBetterMillis
}

/** A network position is not taken until the satellites have been quiet for this long. */
const val PreferSatelliteMillis = 10_000L

/** One reported position, as far as choosing between them goes. */
data class FixReport(val nanos: Long, val accuracy: Float, val satellite: Boolean)

/**
 * Which of the positions reported by several providers the car's position follows. A network position (Wi-Fi
 * or mobile masts) can claim to be nearly as accurate as the GPS and still be far off, so it is never taken
 * within [PreferSatelliteMillis] of a good satellite one, nor while the car is moved along its road without
 * GPS, as in a tunnel: the estimate is better. A satellite position replaces a network one at once. Two of
 * the same sort are judged by [replacesFix].
 */
class FixFilter {
    private var held: FixReport? = null
    private var lastSatelliteNanos: Long? = null

    /** Whether [new] is taken; [estimating] is whether the car is on an estimated position now. */
    fun takes(new: FixReport, estimating: Boolean, goodAccuracy: Float): Boolean {
        val old = held
        if (old != null && new.nanos <= old.nanos) return false
        val good = new.satellite && new.accuracy <= goodAccuracy
        if (good) lastSatelliteNanos = new.nanos
        val last = lastSatelliteNanos
        val taken = when {
            !new.satellite && last != null &&
                (estimating || new.nanos - last < PreferSatelliteMillis * 1_000_000) -> false
            old == null -> true
            good && !old.satellite -> true
            else -> replacesFix(new.nanos, new.accuracy, old.nanos, old.accuracy)
        }
        if (taken) held = new
        return taken
    }

    fun reset() {
        held = null
        lastSatelliteNanos = null
    }
}
