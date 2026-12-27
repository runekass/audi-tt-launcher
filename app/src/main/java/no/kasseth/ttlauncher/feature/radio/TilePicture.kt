package no.kasseth.ttlauncher.feature.radio

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Size
import coil3.toBitmap
import coil3.transform.Transformation
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.core.model.RadioStation

/** Empty pixels round a tile's picture, so its edges stay smooth when it is bent onto the wall. */
const val TilePad = 2

/**
 * A station's logo drawn once on its plate with round corners, [side] pixels square inside [TilePad]
 * empty pixels. It has mipmaps, so it stays smooth when drawn small on the wall.
 */
class TilePicture(val bitmap: Bitmap, val side: Int)

/** A see-through logo is drawn this large before its empty space is cropped. */
private const val TrimmedSize = 480

/** Crops the see-through space round a logo, so only its drawn part is fitted (see [drawnBounds]). */
private object TrimEmptySpace : Transformation() {
    override val cacheKey = "trim-empty-space"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val pixels = IntArray(input.width * input.height)
        input.getPixels(pixels, 0, input.width, 0, 0, input.width, input.height)
        val (left, top, right, bottom) = drawnBounds(pixels, input.width, input.height) ?: return input
        if (left == 0 && top == 0 && right == input.width && bottom == input.height) return input
        return Bitmap.createBitmap(input, left, top, right - left, bottom - top)
    }
}

/** The pictures made, kept while the launcher runs: a few dozen of about 110 kB each. */
private val Made = LruCache<String, TilePicture>(48)

/**
 * The tile pictures of [stations], [side] pixels square with corners of [corner] pixels, by station id. A
 * station is missing until its picture is made; the name in [nameColor] stands in for a missing logo.
 */
@Composable
fun rememberTilePictures(stations: List<RadioStation>, side: Int, corner: Float, nameColor: Int, context: PlatformContext): Map<String, TilePicture> {
    val pictures = remember(side) { mutableStateMapOf<String, TilePicture>() }
    LaunchedEffect(stations, side) {
        for (station in stations) {
            if (pictures.containsKey(station.id)) continue
            val key = "${station.id}:$side"
            val picture = Made.get(key) ?: run {
                val seeThrough = logoPlate(station.id) != null
                val logo = loadLogo(context, station, side, seeThrough)
                withContext(Dispatchers.Default) {
                    TilePicture(drawTile(logo, station, side, corner, seeThrough, nameColor), side)
                }.also { Made.put(key, it) }
            }
            pictures[station.id] = picture
        }
    }
    return pictures
}

/** The logo, from the first source that answers (the bundled copy first), at least twice as large as it is drawn; null if none does. */
private suspend fun loadLogo(context: PlatformContext, station: RadioStation, side: Int, trim: Boolean): Bitmap? {
    val loader = SingletonImageLoader.get(context)
    for (source in tileLogoSources(station)) {
        val request = ImageRequest.Builder(context).data(source)
            .size(if (trim) maxOf(TrimmedSize, side * 3) else side * 2)
            .allowHardware(false)
            .apply { if (trim) transformations(TrimEmptySpace) }
            .build()
        val result = runCatching { loader.execute(request) }.getOrNull()
        if (result is SuccessResult) return result.image.toBitmap()
    }
    return null
}

/** The plate behind [station]'s logo, as ARGB: Rune's colour for a see-through logo, otherwise dark glass. */
private fun plateColor(station: RadioStation): Int = (0xFF000000 or (logoPlate(station.id) ?: 0x0C1622)).toInt()

/**
 * Draws the tile: the plate, and the logo smoothly scaled down to fill it (or [LogoShare] of it, when
 * [seeThrough]), centred, with the round corners cut smoothly. Without a logo, the station's name.
 */
private fun drawTile(logo: Bitmap?, station: RadioStation, side: Int, corner: Float, seeThrough: Boolean, nameColor: Int): Bitmap {
    val full = side + 2 * TilePad
    // First the square content, then cut with the rounded shape so its corners are smooth.
    val content = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(content)
    canvas.drawColor(plateColor(station))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    if (logo != null && logo.width > 0 && logo.height > 0) {
        val box = if (seeThrough) side * LogoShare else side.toFloat()
        val scale = min(box / logo.width, box / logo.height)
        val w = (logo.width * scale).roundToInt().coerceAtLeast(1)
        val h = (logo.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = smoothScale(logo, w, h)
        canvas.drawBitmap(scaled, (TilePad + (side - w) / 2).toFloat(), (TilePad + (side - h) / 2).toFloat(), paint)
    } else {
        drawName(canvas, station.name, side, nameColor)
    }
    val out = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888)
    val shape = Path().apply {
        addRoundRect(RectF(TilePad.toFloat(), TilePad.toFloat(), (TilePad + side).toFloat(), (TilePad + side).toFloat()), corner, corner, Path.Direction.CW)
    }
    val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    Canvas(out).drawPath(shape, cut)
    content.recycle()
    out.setHasMipMap(true)
    out.prepareToDraw()
    return out
}

/** [source] made [width] x [height], halved with smoothing first while it is twice as large or more. */
private fun smoothScale(source: Bitmap, width: Int, height: Int): Bitmap {
    var current = source
    for (step in halvingSteps(source.width, width)) {
        val stepHeight = (current.height * step.toFloat() / current.width).roundToInt().coerceAtLeast(1)
        current = Bitmap.createScaledBitmap(current, step, stepHeight, true)
    }
    return if (current.width == width && current.height == height) current else Bitmap.createScaledBitmap(current, width, height, true)
}

/** The station's name, bold and centred, in one line or two, as large as fits. */
private fun drawName(canvas: Canvas, name: String, side: Int, color: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        textSize = 100f
    }
    val room = side * 0.84f
    val oneLine = min(side * 0.24f, 100f * room / paint.measureText(name))
    val space = name.indexOf(' ', name.length / 2).takeIf { it > 0 } ?: name.lastIndexOf(' ')
    val lines = if (oneLine < side * 0.14f && space > 0) listOf(name.substring(0, space), name.substring(space + 1)) else listOf(name)
    paint.textSize = lines.minOf { min(side * 0.24f, 100f * room / paint.measureText(it)) }
    val lineHeight = paint.textSize * 1.15f
    val middle = TilePad + side / 2f
    lines.forEachIndexed { i, line ->
        val y = middle + (i - (lines.size - 1) / 2f) * lineHeight - (paint.ascent() + paint.descent()) / 2
        canvas.drawText(line, TilePad + side / 2f, y, paint)
    }
}
