package no.kasseth.ttlauncher.feature.home

import kotlin.math.abs
import kotlin.math.exp

/**
 * The width of the flat dock's light, in dp. A bell curve this wide keeps the chosen button lit, then
 * falls far faster than a straight fade. Fitted to Rune's original, where the top line is #345C74 at x 300
 * and #2A455C at x 800 with the light over Media at x 512: about 0.21 and 0.05 of the way from the side's
 * colour to the middle's.
 */
const val DockLightWidth = 168f

/** How bright the dock's top line and its light are [distanceDp] from the light's centre: 1 there, near 0 far off. */
fun dockLight(distanceDp: Float): Float {
    val d = distanceDp / DockLightWidth
    return exp(-d * d)
}

/** Places along a line [width] dp wide, as shares of it, with the light there, for a gradient centred at [centre]. */
fun dockLightStops(centre: Float, width: Float, count: Int = 33): List<Pair<Float, Float>> {
    require(count >= 2 && width > 0f)
    return (0 until count).map { i ->
        val x = width * i / (count - 1)
        i.toFloat() / (count - 1) to dockLight(abs(x - centre))
    }
}
