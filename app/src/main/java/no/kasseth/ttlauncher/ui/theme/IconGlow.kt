package no.kasseth.ttlauncher.ui.theme

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat

/** The glow is this much stronger than the blurred shape, as thin lines spread thin. */
private const val IconGlowGain = 1.8f

/**
 * A glow for [icon] drawn [width] by [height], made once: the icon in white with room round it, blurred by
 * [radius] (see [blurAlpha]), to be drawn tinted behind it, [radius] times two larger on every side. It
 * follows the icon's shape, with no blur while drawing, which is too heavy for the head unit. Null if the
 * icon cannot be drawn.
 */
@Composable
fun rememberIconGlow(@DrawableRes icon: Int, width: Dp, height: Dp, radius: Dp): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(icon, width, height, radius, density) {
        val w = with(density) { width.roundToPx() }
        val h = with(density) { height.roundToPx() }
        val blur = with(density) { radius.roundToPx() }
        val drawable = ContextCompat.getDrawable(context, icon)?.mutate() ?: return@remember null
        val room = 2 * blur
        val fullWidth = w + 2 * room
        val fullHeight = h + 2 * room
        val bitmap = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
        drawable.setBounds(room, room, room + w, room + h)
        drawable.setTint(android.graphics.Color.WHITE)
        drawable.draw(android.graphics.Canvas(bitmap))
        val pixels = IntArray(fullWidth * fullHeight)
        bitmap.getPixels(pixels, 0, fullWidth, 0, 0, fullWidth, fullHeight)
        val blurred = blurAlpha(IntArray(pixels.size) { pixels[it] ushr 24 }, fullWidth, fullHeight, blur)
        for (i in pixels.indices) {
            val alpha = (blurred[i] * IconGlowGain).toInt().coerceAtMost(255)
            pixels[i] = (alpha shl 24) or 0xFFFFFF
        }
        bitmap.setPixels(pixels, 0, fullWidth, 0, 0, fullWidth, fullHeight)
        bitmap.asImageBitmap()
    }
}
