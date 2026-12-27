package no.kasseth.ttlauncher.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Light along the edge of a rounded [rect] with corners of [radius], from [color] at the edge to nothing
 * [width] away: outwards, or inwards with [inside]. Made of gradients, linear along the sides and radial in
 * the corners, so it fades smoothly without steps and without a blur, which is too heavy for the head unit.
 * Outwards it is drawn behind what it lights, which covers the middle; inwards, on top of its fill and
 * inside its clip.
 */
fun DrawScope.edgeGlow(rect: Rect, radius: Float, width: Float, color: Color, inside: Boolean = false) {
    if (width <= 0f) return
    val clear = color.copy(alpha = 0f)
    val (l, t, r, b) = rect
    val inner = l + radius to r - radius
    val innerY = t + radius to b - radius
    if (inside) {
        side(Offset(inner.first, t), Size(inner.second - inner.first, width), Brush.verticalGradient(listOf(color, clear), t, t + width))
        side(Offset(inner.first, b - width), Size(inner.second - inner.first, width), Brush.verticalGradient(listOf(clear, color), b - width, b))
        side(Offset(l, innerY.first), Size(width, innerY.second - innerY.first), Brush.horizontalGradient(listOf(color, clear), l, l + width))
        side(Offset(r - width, innerY.first), Size(width, innerY.second - innerY.first), Brush.horizontalGradient(listOf(clear, color), r - width, r))
        val start = ((radius - width) / radius).coerceAtLeast(0f)
        for ((centre, corner) in corners(rect, radius)) {
            drawRect(Brush.radialGradient(start to clear, 1f to color, center = centre, radius = radius), corner.topLeft, corner.size)
        }
    } else {
        side(Offset(inner.first, t - width), Size(inner.second - inner.first, width), Brush.verticalGradient(listOf(clear, color), t - width, t))
        side(Offset(inner.first, b), Size(inner.second - inner.first, width), Brush.verticalGradient(listOf(color, clear), b, b + width))
        side(Offset(l - width, innerY.first), Size(width, innerY.second - innerY.first), Brush.horizontalGradient(listOf(clear, color), l - width, l))
        side(Offset(r, innerY.first), Size(width, innerY.second - innerY.first), Brush.horizontalGradient(listOf(color, clear), r, r + width))
        val outer = radius + width
        val start = radius / outer
        for ((centre, corner) in corners(rect, radius)) {
            // The corner's square, grown outwards by the glow's width.
            val grown = Rect(
                if (centre.x < rect.center.x) corner.left - width else corner.left,
                if (centre.y < rect.center.y) corner.top - width else corner.top,
                if (centre.x < rect.center.x) corner.right else corner.right + width,
                if (centre.y < rect.center.y) corner.bottom else corner.bottom + width,
            )
            drawRect(Brush.radialGradient(start to color, 1f to clear, center = centre, radius = outer), grown.topLeft, grown.size)
        }
    }
}

private fun DrawScope.side(topLeft: Offset, size: Size, brush: Brush) {
    if (size.width > 0f && size.height > 0f) drawRect(brush, topLeft, size)
}

/** Each corner's centre of curvature, with the square between it and the corner. */
private fun corners(rect: Rect, radius: Float): List<Pair<Offset, Rect>> = listOf(
    Offset(rect.left + radius, rect.top + radius) to Rect(rect.left, rect.top, rect.left + radius, rect.top + radius),
    Offset(rect.right - radius, rect.top + radius) to Rect(rect.right - radius, rect.top, rect.right, rect.top + radius),
    Offset(rect.right - radius, rect.bottom - radius) to Rect(rect.right - radius, rect.bottom - radius, rect.right, rect.bottom),
    Offset(rect.left + radius, rect.bottom - radius) to Rect(rect.left, rect.bottom - radius, rect.left + radius, rect.bottom),
)
