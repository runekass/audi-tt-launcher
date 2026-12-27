package no.kasseth.ttlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import no.kasseth.ttlauncher.core.model.ThemeId

/** The skin in use, for what [MaterialTheme] does not cover. */
val LocalSkin = staticCompositionLocalOf { NeutralSkin }

/** [accent] is the key of one of the [theme]'s colours; null or one it does not have gives its first. */
@Composable
fun LauncherTheme(theme: ThemeId = ThemeId.NEUTRAL, accent: String? = null, content: @Composable () -> Unit) {
    val skin = remember(theme, accent) { theme.look.skin(accent) }
    val typography = remember(skin) { Typography().withFont(skin) }
    CompositionLocalProvider(LocalSkin provides skin) {
        MaterialTheme(colorScheme = skin.colors, typography = typography, content = content)
    }
}

/** Covers the styles the launcher uses. */
private fun Typography.withFont(skin: Skin) = copy(
    headlineMedium = headlineMedium.copy(fontFamily = skin.font),
    headlineSmall = headlineSmall.copy(fontFamily = skin.font),
    titleLarge = titleLarge.copy(fontFamily = skin.font),
    titleMedium = titleMedium.copy(fontFamily = skin.font),
    bodyLarge = bodyLarge.copy(fontFamily = skin.font),
    labelLarge = labelLarge.copy(fontFamily = skin.font),
)
