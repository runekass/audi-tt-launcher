package no.kasseth.ttlauncher.feature.alerts

/**
 * An object passed is not alerted again for this long, nor is an expired one sounded again, so GPS jitter
 * cannot repeat it.
 */
const val RepeatAfterMillis = 5 * 60_000L

/** Small icons shown beside the main alert. */
const val MaxSmallAlerts = 2

/** What the banner shows: the most important alert, and at most [MaxSmallAlerts] more as icons. */
data class ShownAlerts(val main: Alert? = null, val small: List<Alert> = emptyList())

/**
 * The alerts under way, and the rules for which are shown and sounded. Plain Kotlin, with the clock given,
 * so it can be tested without a device. Not thread safe: the alert centre uses it on the main thread.
 *
 * The `level` given to each call is how each alert is to be given now, after Settings, the mute and
 * Google's voice; an alert at [AlertLevel.OFF] is neither shown nor sounded.
 */
class AlertQueue(private val now: () -> Long) {
    private class Entry(var alert: Alert, val postedAt: Long, var sounded: Boolean = false)

    private val active = LinkedHashMap<String, Entry>()
    private val done = HashMap<String, Long>()

    /** Expired without being passed, as when the GPS is gone for a moment: may go on, but not sound twice. */
    private class Lapsed(val at: Long, val sounded: Boolean)

    private val lapsed = HashMap<String, Lapsed>()

    /**
     * Adds [alert], or updates the alert with its key, such as a new distance. Returns false when it is
     * not taken: already expired, or its object was passed lately. An alert that expired without its object
     * being passed goes on when posted again, without a second sound.
     */
    fun post(alert: Alert): Boolean {
        purge()
        val time = now()
        if (alert.expiresAt <= time) return false
        if (alert.key in done) return false
        val entry = active[alert.key]
        if (entry != null) {
            entry.alert = alert
        } else {
            active[alert.key] = Entry(alert, time, sounded = lapsed.remove(alert.key)?.sounded == true)
        }
        return true
    }

    /** The car has passed the object: the alert goes at once and is not given again on this pass. */
    fun passed(key: String) {
        purge()
        val known = active.remove(key) != null
        if (lapsed.remove(key) != null || known) done[key] = now()
    }

    fun shown(level: (Alert) -> AlertLevel): ShownAlerts {
        purge()
        val visible = active.values
            .filter { it.alert.type.banner && level(it.alert) != AlertLevel.OFF }
            .sortedWith(order)
            .map { it.alert }
        return ShownAlerts(visible.firstOrNull(), visible.drop(1).take(MaxSmallAlerts))
    }

    /**
     * The next alert to sound, and how, marked as sounded so it is never sounded twice: the highest
     * priority first, then the nearest in time. Null when nothing is waiting.
     */
    fun nextSound(level: (Alert) -> AlertLevel): Pair<Alert, AlertLevel>? {
        purge()
        val next = active.values
            .filter { !it.sounded && level(it.alert) >= AlertLevel.CHIME }
            .minWithOrNull(order) ?: return null
        next.sounded = true
        return next.alert to level(next.alert)
    }

    /** The priority of the next sound waiting, without taking it. */
    fun waitingPriority(level: (Alert) -> AlertLevel): AlertPriority? {
        purge()
        return active.values
            .filter { !it.sounded && level(it.alert) >= AlertLevel.CHIME }
            .minWithOrNull(order)?.alert?.priority
    }

    fun isActive(key: String): Boolean {
        purge()
        return key in active
    }

    /** Drops expired alerts, and forgets objects passed or expired long enough ago. */
    private fun purge() {
        val time = now()
        val expired = active.values.filter { it.alert.expiresAt <= time }
        expired.forEach {
            active.remove(it.alert.key)
            lapsed[it.alert.key] = Lapsed(time, it.sounded)
        }
        done.entries.removeAll { time - it.value >= RepeatAfterMillis }
        lapsed.entries.removeAll { time - it.value.at >= RepeatAfterMillis }
    }

    private companion object {
        /**
         * Critical first, then a leading alert (a check under way), then by priority, soonest reached,
         * nearest and the oldest.
         */
        val order: Comparator<Entry> = compareByDescending<Entry> { it.alert.priority == AlertPriority.CRITICAL }
            .thenByDescending { it.alert.leading }
            .thenByDescending { it.alert.priority }
            .thenBy(nullsLast<Int>()) { it.alert.secondsAway }
            .thenBy(nullsLast<Int>()) { it.alert.metersAway }
            .thenBy { it.postedAt }
    }
}

/** A critical alert may cut off a sound of lower priority; nothing else interrupts. */
fun interrupts(waiting: AlertPriority?, playing: AlertPriority?): Boolean =
    waiting == AlertPriority.CRITICAL && playing != null && playing < AlertPriority.CRITICAL

/**
 * How [alert] is given: the least of what it asks for and what Settings allow for its type. Muted, it is
 * shown without a sound. While Google speaks the directions, only a critical alert may speak; the rest
 * chime, so the two voices do not talk over each other.
 */
fun effectiveLevel(
    alert: Alert,
    enabled: Boolean,
    setting: AlertLevel,
    muted: Boolean,
    googleSpeaks: Boolean,
): AlertLevel {
    if (!enabled || setting == AlertLevel.OFF) return AlertLevel.OFF
    var level = minOf(alert.wants, setting)
    if (muted) level = minOf(level, AlertLevel.ICON)
    if (level == AlertLevel.SPEECH && googleSpeaks && alert.priority < AlertPriority.CRITICAL) level = AlertLevel.CHIME
    return level
}
