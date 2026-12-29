package no.kasseth.ttlauncher.feature.speed

import androidx.compose.ui.graphics.Color
import no.kasseth.ttlauncher.ui.theme.CarSpeedWhite

/** The red of a real limit sign. */
internal val SignRed = Color(0xFFD0101E)

/**
 * How the start page's speed card looks: the colour of the car's speed, whether the glass has its lit corners,
 * and its edge from the top left to the bottom right (null for the usual edge in the accent).
 */
data class SpeedCardLook(val number: Color, val lit: Boolean, val edge: List<Color>?)

/**
 * Over the limit the card is like an urgent alert: nearly opaque glass without the lit corners, an edge in red,
 * and the speed in [OverRed], as the sign red is too dark on the glass (SpeedCardLookTest). The sign keeps its
 * real red.
 */
fun speedCardLook(over: Boolean): SpeedCardLook = if (over) {
    SpeedCardLook(OverRed, lit = false, edge = listOf(OverRed, OverRed.copy(alpha = 0.75f), OverRed.copy(alpha = 0.5f)))
} else {
    SpeedCardLook(CarSpeedWhite, lit = true, edge = null)
}

/**
 * The car's speed over the limit: brighter than the sign red, so it reads at 4.5:1 on the urgent glass in every
 * colour, painted and blurred. #FF453A, as asked for, reached only 3.9:1 at the glass's lightest (its top, with
 * a streak); this is the nearest red that reaches 4.5 (4.66 painted, 4.54 blurred).
 */
internal val OverRed = Color(0xFFFF645A)
