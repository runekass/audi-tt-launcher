package no.kasseth.ttlauncher.feature.speed

/** Back under only this far below the warning speed, so the sign does not flicker at the edge. */
const val UnderByKmh = 2

/** No second chime for the same limit within this time, even after dipping under. */
const val ChimeAgainAfterMillis = 30_000L

/** The warning starts above this speed. GPS speed is the real speed; the speedometer reads a little high. */
fun warningSpeed(limit: Int, marginKmh: Int): Int = limit + marginKmh.coerceAtLeast(0)

data class OverLimitState(val over: Boolean, val chime: Boolean)

/**
 * Whether the car is over the limit, from one GPS speed a second. [update] is given null for the speed or the
 * limit whenever either is unknown, which always ends a warning: no warning is given on a guess.
 */
class OverLimitTracker {
    private var aboveSince: Long? = null
    private var over = false
    private var overWarning: Int? = null
    private var lastChimeAt: Long? = null
    private var lastChimeLimit: Int? = null

    /**
     * [delayMillis] is how long the car must stay above the warning speed first, so a GPS blip or a short
     * overtake does not count. With 0 the first reading above it warns.
     */
    fun update(timeMillis: Long, speedKmh: Float?, limit: Int?, marginKmh: Int, delayMillis: Long): OverLimitState {
        if (speedKmh == null || limit == null) {
            aboveSince = null
            over = false
            return OverLimitState(over = false, chime = false)
        }
        val warning = warningSpeed(limit, marginKmh)
        // A new limit or margin is judged afresh, so entering a lower limit too fast chimes again.
        if (over && warning != overWarning) {
            over = false
            aboveSince = null
        }
        if (over) {
            if (speedKmh <= warning - UnderByKmh) {
                over = false
                aboveSince = null
            }
            return OverLimitState(over, chime = false)
        }
        if (speedKmh <= warning) {
            aboveSince = null
            return OverLimitState(over = false, chime = false)
        }
        val since = aboveSince ?: timeMillis.also { aboveSince = it }
        if (timeMillis - since < delayMillis) return OverLimitState(over = false, chime = false)
        over = true
        overWarning = warning
        val chimedLately = lastChimeAt?.let { timeMillis - it < ChimeAgainAfterMillis } == true
        val chime = !(chimedLately && lastChimeLimit == limit)
        if (chime) {
            lastChimeAt = timeMillis
            lastChimeLimit = limit
        }
        return OverLimitState(over = true, chime = chime)
    }
}
