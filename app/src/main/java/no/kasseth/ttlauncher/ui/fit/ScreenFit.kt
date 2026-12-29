package no.kasseth.ttlauncher.ui.fit

import kotlin.math.min

/*
 * The launcher is laid out for a screen of at least 1024 x 600 dp, the XTRONS's screen at 160 dpi. A head
 * unit or a setting with a higher density gives fewer dp, so the launcher draws with a lower density of its
 * own, never higher than the system's. Plain Kotlin, so it can be tested.
 */

/** The least screen the launcher is laid out for, in dp. */
const val FitWidthDp = 1024f
const val FitHeightDp = 600f

/**
 * How the launcher draws on a screen of [widthPx] x [heightPx] at the system's [systemDensity] (px per dp):
 * [factor] times the system's density, so the screen is at least [FitWidthDp] x [FitHeightDp] dp.
 */
data class ScreenFit(val widthPx: Int, val heightPx: Int, val systemDensity: Float, val factor: Float) {
    val density get() = systemDensity * factor
    val widthDp get() = widthPx / density
    val heightDp get() = heightPx / density
}

/**
 * The factor is min(1, width / 1024, height / 600), in the system's dp: 1 where the screen already has the room.
 * The text size setting is not part of it; it still makes text larger or smaller.
 */
fun screenFit(widthPx: Int, heightPx: Int, systemDensity: Float): ScreenFit {
    if (widthPx <= 0 || heightPx <= 0 || systemDensity <= 0f) return ScreenFit(widthPx, heightPx, systemDensity, 1f)
    val widthDp = widthPx / systemDensity
    val heightDp = heightPx / systemDensity
    val factor = min(1f, min(widthDp / FitWidthDp, heightDp / FitHeightDp))
    return ScreenFit(widthPx, heightPx, systemDensity, factor)
}
