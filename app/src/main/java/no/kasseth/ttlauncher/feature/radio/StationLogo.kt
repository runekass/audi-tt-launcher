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
import coil3.compose.AsyncImage
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.ui.theme.LocalSkin

/** Where a station's logo is looked for, in order: the broadcaster's site, then the copy bundled with the app. */
internal fun logoSources(station: RadioStation): List<String> = listOfNotNull(
    station.logoUrl,
    station.logoAsset?.let { "file:///android_asset/logos/$it" },
)

/**
 * Where the media screen's tiles look for the logo: the bundled copy first, so the wall is complete at once
 * without waiting for the network, then the broadcaster's site for a station without a copy.
 */
internal fun tileLogoSources(station: RadioStation): List<String> = logoSources(station).sortedBy { it.startsWith("https://") }

/**
 * The station's logo, fitted inside this space. Falls back to the bundled copy when the online one fails,
 * and to the station's name when there is no logo at all. Decorative: [contentDescription] is null by default,
 * because the name is nearly always written next to it.
 */
@Composable
fun StationLogo(station: RadioStation, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val sources = remember(station) { logoSources(station) }
    var tried by remember(station) { mutableIntStateOf(0) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (tried < sources.size) {
            AsyncImage(
                model = sources[tried],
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
