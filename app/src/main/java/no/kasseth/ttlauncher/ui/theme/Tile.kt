package no.kasseth.ttlauncher.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** The surface behind every widget and card. */
@Composable
fun Tile(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val skin = LocalSkin.current
    Surface(
        modifier = modifier.background(skin.tile, skin.shape),
        shape = skin.shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = skin.tileBorder,
        content = content,
    )
}

/**
 * A tile that can be tapped: every button that is not in a [Bar]. It has the same glow along the bottom as
 * the bars and the buttons at the top of the screen. [highlighted] marks what is chosen: in the skin's
 * [ChosenLook] where it has one, otherwise with a frame in the accent.
 */
@Composable
fun Tile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val skin = LocalSkin.current
    val chosen = highlighted && skin.chosen != null
    Surface(
        onClick = onClick,
        modifier = modifier.then(if (chosen) Modifier.chosenBackground(skin.shape) else Modifier.accentGlow(skin.shape)),
        enabled = enabled,
        shape = skin.shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (highlighted && !chosen) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        content = content,
    )
}

/** How thick the accent line under what is chosen is. */
private val ChosenLine = 2.dp

/**
 * The skin's look for what is chosen, such as the dock's button for the screen shown: a gradient made from the
 * accent, with a line in the accent along the bottom. Nothing in a skin without a [ChosenLook].
 */
@Composable
fun Modifier.chosenBackground(shape: Shape = RectangleShape): Modifier {
    val look = LocalSkin.current.chosen ?: return this
    val accent = MaterialTheme.colorScheme.primary
    return clip(shape).drawBehind {
        drawRect(look.brush)
        val line = ChosenLine.toPx()
        drawRect(accent, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
}
