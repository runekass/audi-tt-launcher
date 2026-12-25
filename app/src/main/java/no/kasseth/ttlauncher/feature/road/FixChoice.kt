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
