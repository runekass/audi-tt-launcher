package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/**
 * The flat dock's light, after Rune's target picture in ice blue, turned to the chosen colour: the band,
 * its top line from [lineMiddle] at the light's centre to [lineSide] at the screen's sides, the chosen
 * button's glass and line, the dividers, and the icons and names. The media screen's lit favourite uses
 * the chosen button's part of it.
 */
class DockLight(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    // The band's glass, from Rune's glass picture; the streaks are drawn over it.
    val bandTop = tint(0xFF142029)
    val bandBottom = tint(0xFF171F2A)
    val lineMiddle = tint(0xFF54CDEE)
    val lineSide = tint(0xFF2B4052)
    val chosenTop = tint(0xFF142C3F)
    val chosenBottom = tint(0xFF2C607C)
    val chosenLine = tint(0xFF2DCDF5)
    val divider = tint(0xFF4E8CAC)
    val dividerLit = tint(0xFF5ACDF0)
    val off = tint(0xFF86B3CA)
    val on = tint(0xFF7FE6FB)
}

/**
 * The chosen button's glass, over the whole [DrawScope]: darker at the top, a little light just under
 * [lightFrom] (the dock's top line), and a 2 dp line along the bottom.
 */
fun DrawScope.chosenGlass(light: DockLight, lightFrom: Float = 0f) {
    drawRect(Brush.verticalGradient(listOf(light.chosenTop, light.chosenBottom)))
    drawRect(
        Brush.verticalGradient(
            0f to light.lineMiddle.copy(alpha = 0.22f),
            1f to Color.Transparent,
            startY = lightFrom,
            endY = lightFrom + 12.dp.toPx(),
        ),
        topLeft = Offset(0f, lightFrom),
        size = Size(size.width, 12.dp.toPx()),
    )
    val line = 2.dp.toPx()
    drawRect(light.chosenLine, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
}

/** A soft glow of about [width] round [rect], in the chosen line's colour, drawn behind it. */
fun DrawScope.chosenGlow(light: DockLight, rect: Rect, width: Float, radius: Float = 0f) {
    edgeGlow(rect, radius, width, light.chosenLine.copy(alpha = 0.35f))
}
