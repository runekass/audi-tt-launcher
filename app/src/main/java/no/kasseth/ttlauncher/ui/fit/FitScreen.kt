package no.kasseth.ttlauncher.ui.fit

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** How the launcher fits the screen, for Settings' last line. Null outside [FitScreen], as in previews. */
val LocalScreenFit = staticCompositionLocalOf<ScreenFit?> { null }

/**
 * Draws [content] with a density that gives at least 1024 x 600 dp ([screenFit]). The whole screen is used,
 * not the window, so the density stays the same when the system bars are swiped in. Android's text size
 * setting still counts. Google's maps, toasts and Google's own dialogs are drawn by Android at the system's
 * density, so their text and buttons do not follow.
 */
@Composable
fun FitScreen(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val system = LocalDensity.current
    // A new configuration (a new density or size) gives a new fit.
    val configuration = LocalConfiguration.current
    val fit = remember(configuration, system.density) {
        val (width, height) = screenSizePx(context)
        screenFit(width, height, system.density)
    }
    val density = remember(fit, system.fontScale) { Density(fit.density, system.fontScale) }
    CompositionLocalProvider(LocalDensity provides density, LocalScreenFit provides fit, content = content)
}

/** The whole screen in px, with the system bars, whether they show or not. */
private fun screenSizePx(context: Context): Pair<Int, Int> {
    val windows = context.getSystemService(WindowManager::class.java)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = windows.maximumWindowMetrics.bounds
        bounds.width() to bounds.height()
    } else {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windows.defaultDisplay.getRealMetrics(metrics)
        metrics.widthPixels to metrics.heightPixels
    }
}
