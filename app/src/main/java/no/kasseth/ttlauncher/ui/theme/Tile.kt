package no.kasseth.ttlauncher.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The surface behind every widget, button and card. */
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

/** A tile that can be tapped. [highlighted] marks what is chosen. */
@Composable
fun Tile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val skin = LocalSkin.current
    Surface(
        onClick = onClick,
        modifier = modifier.background(skin.tile, skin.shape),
        enabled = enabled,
        shape = skin.shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (highlighted) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else skin.tileBorder,
        content = content,
    )
}
