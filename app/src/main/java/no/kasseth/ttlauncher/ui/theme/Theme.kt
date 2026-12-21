package no.kasseth.ttlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Neutral skin. Audi- and Mercedes-inspired skins come in Milestone 3. */
private val NeutralColors = darkColorScheme(
    primary = Color(0xFFFFB4A2),
    onPrimary = Color(0xFF2B0A03),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF17191C),
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFC9CDD2),
    outline = Color(0xFF8A9097),
)

@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NeutralColors, content = content)
}
