package no.kasseth.ttlauncher.feature.speed

import kotlin.math.ceil

/** Over the limit only after this long above it, so a GPS blip or a short overtake does not count. */
const val OverAfterMillis = 2_000L

/** Back under only this far below the warning speed, so the sign does not flicker at the edge. */
const val UnderByKmh = 2

/** No second chime for the same limit within this time, even after dipping under. */
const val ChimeAgainAfterMillis = 30_000L

/** 3 km/h, or 5 % on faster roads: 33 at 30, 84 at 80, 116 at 110. GPS speed is the real speed. */
fun warningSpeed(limit: Int): Int = limit + maxOf(3, ceil(limit * 0.05).toInt())

data class OverLimitState(val over: Boolean, val chime: Boolean)

/**
 * Whether the car is over the limit, from one GPS speed a second. [update] is given null for the speed or the
 * limit whenever either is unknown, which always ends a warning: no warning is given on a guess.
 */
class OverLimitTracker {
    private var aboveSince: Long? = null
    private var over = false
    private var overLimit: Int? = null
    private var lastChimeAt: Long? = null
    private var lastChimeLimit: Int? = null

    fun update(timeMillis: Long, speedKmh: Float?, limit: Int?): OverLimitState {
        if (speedKmh == null || limit == null) {
            aboveSince = null
            over = false
            return OverLimitState(over = false, chime = false)
        }
        val warning = warningSpeed(limit)
        // A new limit is judged afresh, so entering a lower limit too fast chimes again.
        if (over && limit != overLimit) {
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
        if (timeMillis - since < OverAfterMillis) return OverLimitState(over = false, chime = false)
        over = true
        overLimit = limit
        val chimedLately = lastChimeAt?.let { timeMillis - it < ChimeAgainAfterMillis } == true
        val chime = !(chimedLately && lastChimeLimit == limit)
        if (chime) {
            lastChimeAt = timeMillis
            lastChimeLimit = limit
        }
        return OverLimitState(over = true, chime = chime)
    }
}
