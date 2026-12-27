package no.kasseth.ttlauncher.feature.radio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.ui.theme.LocalSkin

/** Where a station's logo is looked for, in order: the broadcaster's site, then the copy bundled with the app. */
internal fun logoSources(station: RadioStation): List<String> = listOfNotNull(
    station.logoUrl,
    station.logoAsset?.let { "file:///android_asset/logos/$it" },
)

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

/**
 * The station's logo, fitted inside this space. With [trim], the see-through space round it is cropped first. Falls back to the bundled copy when the online one fails,
 * and to the station's name when there is no logo at all. Decorative: [contentDescription] is null by default,
 * because the name is nearly always written next to it.
 */
@Composable
fun StationLogo(station: RadioStation, modifier: Modifier = Modifier, contentDescription: String? = null, trim: Boolean = false) {
    val sources = remember(station) { logoSources(station) }
    var tried by remember(station) { mutableIntStateOf(0) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (tried < sources.size) {
            val context = LocalPlatformContext.current
            val source = sources[tried]
            AsyncImage(
                model = remember(source, trim) {
                    if (!trim) {
                        source
                    } else {
                        // Large enough that the cropped logo is still sharp on its plate.
                        ImageRequest.Builder(context).data(source).size(TrimmedSize).allowHardware(false)
                            .transformations(TrimEmptySpace).build()
                    }
                },
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                onError = { tried++ },
            )
        } else {
            BasicText(
                station.name,
                modifier = Modifier.padding(8.dp),
                style = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontFamily = LocalSkin.current.font,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 2,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 40.sp, stepSize = 2.sp),
            )
        }
    }
}
