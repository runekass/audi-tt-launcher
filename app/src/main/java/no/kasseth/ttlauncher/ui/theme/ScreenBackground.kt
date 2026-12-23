package no.kasseth.ttlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The screen behind everything: the skin's colours from top to bottom, lit by a soft glow in the accent
 * colour rising from the bottom, and a little light from the top left, so it is not a flat black.
 * Kept faint, so text stays readable and the screen stays dark at night.
 */
@Composable
fun Modifier.screenBackground(): Modifier {
    val skin = LocalSkin.current
    val accent = MaterialTheme.colorScheme.primary
    val light = skin.tileColors.first()
    return drawWithCache {
        val glow = Brush.radialGradient(
            0f to accent.copy(alpha = 0.16f),
            0.5f to accent.copy(alpha = 0.06f),
            1f to Color.Transparent,
            center = Offset(size.width * 0.5f, size.height * 1.1f),
            radius = size.width * 0.75f,
        )
        val sheen = Brush.radialGradient(
            0f to light.copy(alpha = 0.55f),
            1f to Color.Transparent,
            center = Offset(size.width * 0.15f, -size.height * 0.15f),
            radius = size.width * 0.65f,
        )
        onDrawBehind {
            drawRect(skin.screen)
            drawRect(sheen)
            drawRect(glow)
        }
    }
}
