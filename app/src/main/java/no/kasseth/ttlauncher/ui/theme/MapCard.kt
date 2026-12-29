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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CardShape = RoundedCornerShape(GlassRadius)

/**
 * A card over the map: the map page's cards, its notices and offers, and the alerts. Elegance has its painted
 * [glass]; the other themes use their tiles, with a thin edge in the accent where the tile has none, so the
 * card reads on the map. [edge] gives the glass's edge other colours, from the top left to the bottom right,
 * as for an urgent alert, which also has no [lit] corners; [tileEdge] is the same for the other themes' tiles.
 */
@Composable
fun MapCard(
    modifier: Modifier = Modifier,
    edge: List<Color>? = null,
    tileEdge: Color? = null,
    lit: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val skin = LocalSkin.current
    val accent = MaterialTheme.colorScheme.primary
    val look = if (skin.topBar != null) {
        val light = remember(accent) { GlassLight(accent) }
        modifier.glass(light, edge = edge, lit = lit).clip(CardShape)
    } else {
        val border = tileEdge?.let { BorderStroke(2.dp, it) } ?: skin.tileBorder ?: BorderStroke(1.dp, accent.copy(alpha = 0.45f))
        modifier
            .clip(skin.shape)
            .background(skin.tile)
            .border(border, skin.shape)
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(look, content = content)
    }
}
