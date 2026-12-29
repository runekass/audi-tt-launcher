package no.kasseth.ttlauncher.ui.theme

import android.os.Build
import android.util.Log
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil

/*
 * The frosted glass's map (2026-12-29). The map page's map is drawn once for each frame into [GlassBackdrop.layer]
 * and from there to the screen, unchanged. Each card over it draws the same layer again, moved to its own place,
 * blurred and dimmed ([BlurredGlass]), clipped to its own shape, under its tint. The card records that only when it
 * or the map moves on the screen; after that the GPU draws the map's new frames into it by itself, and nothing
 * is drawn again while the map shows nothing new. Google's map draws through a TextureView, which can be
 * recorded; a SurfaceView cannot, so while one is shown the cards are painted glass instead.
 */

/** Settings' Glass: Blurred (true) or Painted. */
val LocalBlurredGlass = staticCompositionLocalOf { true }

/** The map behind the cards, on the map page only; null elsewhere and wherever the glass is painted. */
val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/** Blur needs RenderEffect, from Android 12. */
fun blurPossible(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Stable
class GlassBackdrop internal constructor(val layer: GraphicsLayer) {
    /** Where the map is on the screen, in pixels. */
    var origin by mutableStateOf(Offset.Zero)
        internal set

    /** False while a SurfaceView is shown, which the layer would record as a hole. */
    var recordable by mutableStateOf(true)
        internal set

    /** The satellite picture is far lighter than the dark map, so it is dimmed more ([BlurredGlass.matrix]). */
    var satellite by mutableStateOf(false)
}

/**
 * The backdrop for a page with a map, or null when the glass is painted there: in a theme without glass, with
 * Painted chosen, below Android 12 and in previews.
 */
@Composable
fun rememberGlassBackdrop(): GlassBackdrop? {
    val wanted = LocalBlurredGlass.current && LocalSkin.current.topBar != null && blurPossible() && !LocalInspectionMode.current
    if (!wanted) return null
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { GlassBackdrop(layer) }
    val view = LocalView.current
    DisposableEffect(view, backdrop) {
        val check = {
            val now = !view.rootView.showsSurfaceView()
            if (now != backdrop.recordable) {
                Log.d(Tag, if (now) "The map can be recorded: blurred glass" else "A SurfaceView is shown: painted glass")
                backdrop.recordable = now
            }
        }
        val listener = ViewTreeObserver.OnGlobalLayoutListener { check() }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        check()
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    return backdrop
}

private const val Tag = "Glass"

private fun View.showsSurfaceView(): Boolean {
    if (!isShown) return false
    if (this is SurfaceView) return true
    if (this is ViewGroup) for (i in 0 until childCount) if (getChildAt(i).showsSurfaceView()) return true
    return false
}

/** Draws the map into [backdrop]'s layer and from there, unchanged, to the screen. */
fun Modifier.glassBackdropSource(backdrop: GlassBackdrop?): Modifier =
    if (backdrop == null) {
        this
    } else {
        onGloballyPositioned { backdrop.origin = it.positionInRoot() }
            .drawWithContent {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop.layer)
            }
    }

/** A card's own blurred copy of [backdrop]: [layer] is the card's, [at] where the card is on the screen. */
class BlurBehind(val backdrop: GlassBackdrop, val layer: GraphicsLayer, val at: () -> Offset)

/** A card's blurred map, recorded [margin] pixels larger all round so the blur has map at its edges. */
internal class PreparedBlur(val layer: GraphicsLayer, val margin: Float)

/** Records the part of the map under the card, for a card at [at] over a map at [origin]. */
internal fun CacheDrawScope.prepareBlur(behind: BlurBehind, origin: Offset, at: Offset, satellite: Boolean): PreparedBlur {
    val radius = BlurredGlass.Blur.toPx()
    val margin = ceil(radius)
    val layer = behind.layer
    layer.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
    layer.colorFilter = ColorFilter.colorMatrix(BlurredGlass.matrix(satellite))
    val from = at - origin
    val size = IntSize(ceil(size.width + 2 * margin).toInt(), ceil(size.height + 2 * margin).toInt())
    layer.record(this, layoutDirection, size) {
        translate(margin - from.x, margin - from.y) { drawLayer(behind.backdrop.layer) }
    }
    return PreparedBlur(layer, margin)
}

internal fun DrawScope.drawBlur(blur: PreparedBlur) {
    translate(-blur.margin, -blur.margin) { drawLayer(blur.layer) }
}
