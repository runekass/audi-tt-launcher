package no.kasseth.ttlauncher.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * The map cards' glass in Elegance, measured in Rune's map picture in ice blue and turned to the accent: a
 * dark blue fill, nearly opaque so the map does not show through the text, and an edge lit along the top.
 * The fill is Elegance's glass and stays dark blue in every colour, as the tiles do; the edge follows it.
 */
private class CardLight(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val fillTop = Color(0xFF1E3142).copy(alpha = 0.95f)
    val fillBottom = Color(0xFF182633).copy(alpha = 0.95f)
    val edgeTop = tint(0xFF43677E)
    val edgeBottom = tint(0xFF2A4253)
}

private val CardShape = RoundedCornerShape(12.dp)
private val CardEdge = 1.5.dp

/** The dark ring round each card, which sets it off from the map. */
private val CardShadow = 3.dp

/**
 * A card over the map on the start page. Elegance has its own glass; the other themes use their tiles, with a
 * thin edge in the accent where the tile has none, so the card reads on the map.
 */
@Composable
fun MapCard(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val skin = LocalSkin.current
    val accent = MaterialTheme.colorScheme.primary
    val look = if (skin.topBar != null) {
        val light = remember(accent) { CardLight(accent) }
        modifier
            .drawBehind {
                val ring = CardShadow.toPx()
                val radius = 12.dp.toPx()
                drawRoundRect(
                    Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(-ring / 2, -ring / 2),
                    size = Size(size.width + ring, size.height + ring),
                    cornerRadius = CornerRadius(radius + ring / 2),
                    style = Stroke(ring),
                )
            }
            .clip(CardShape)
            .background(Brush.verticalGradient(listOf(light.fillTop, light.fillBottom)))
            .border(BorderStroke(CardEdge, Brush.verticalGradient(listOf(light.edgeTop, light.edgeBottom))), CardShape)
    } else {
        modifier
            .clip(skin.shape)
            .background(skin.tile)
            .border(skin.tileBorder ?: BorderStroke(1.dp, accent.copy(alpha = 0.45f)), skin.shape)
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(look, content = content)
    }
}
