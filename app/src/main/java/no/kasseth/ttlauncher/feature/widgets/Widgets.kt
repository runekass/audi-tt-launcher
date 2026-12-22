package no.kasseth.ttlauncher.feature.widgets

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType
import no.kasseth.ttlauncher.feature.apps.AppShortcutWidget
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.maps.DestinationWidget
import no.kasseth.ttlauncher.feature.maps.MapWidget
import no.kasseth.ttlauncher.core.model.DestinationConfig
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.Tile

/** [apps] is null while loading. */
@Composable
fun LauncherWidget(
    widget: WidgetInstance,
    now: ZonedDateTime,
    apps: List<InstalledApp>?,
    modifier: Modifier = Modifier,
) {
    Tile(modifier = modifier) {
        when (widget.type) {
            WidgetType.CLOCK -> ClockWidget(now)
            WidgetType.SAMPLE_RADIO ->
                SampleWidget(stringResource(R.string.sample_radio_title), stringResource(R.string.sample_radio_body))
            WidgetType.APP_SHORTCUT -> AppShortcutWidget(widget.config as? AppShortcutConfig, apps)
            WidgetType.MAP -> MapWidget()
            WidgetType.DESTINATION -> DestinationWidget(widget.config as? DestinationConfig)
        }
    }
}

/** Time in the device's 12/24-hour setting. */
@Composable
fun formatTime(now: ZonedDateTime): String {
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return now.format(DateTimeFormatter.ofPattern(pattern, LocalLocale.current.platformLocale))
}

@Composable
fun widgetName(type: WidgetType): String = stringResource(
    when (type) {
        WidgetType.CLOCK -> R.string.widget_clock
        WidgetType.SAMPLE_RADIO -> R.string.widget_sample_radio
        WidgetType.APP_SHORTCUT -> R.string.widget_app_shortcut
        WidgetType.MAP -> R.string.widget_map
        WidgetType.DESTINATION -> R.string.widget_destination
    },
)

/** Below this height a widget shows only its most important lines. */
private val CompactHeight = 150.dp

/** Below this width the clock abbreviates the weekday and month. */
private val FullDateWidth = 340.dp

@Composable
private fun ClockWidget(now: ZonedDateTime) {
    val locale = LocalLocale.current.platformLocale
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < CompactHeight
        val dateFields = if (maxWidth < FullDateWidth) "EEEdMMM" else "EEEEdMMMM"
        val datePattern = DateFormat.getBestDateTimePattern(locale, dateFields)
        Column(
            modifier = Modifier.fillMaxSize().padding(if (compact) 12.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BasicText(
                formatTime(now),
                modifier = Modifier.weight(1f, fill = false),
                style = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = LocalSkin.current.clockWeight,
                    fontFamily = LocalSkin.current.font,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 88.sp, stepSize = 2.sp),
            )
            if (!compact) {
                Text(
                    now.format(DateTimeFormatter.ofPattern(datePattern, locale)),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Placeholder that is always marked as a sample, so it cannot be mistaken for live data. */
@Composable
private fun SampleWidget(title: String, body: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < CompactHeight
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = if (compact) 8.dp else 20.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                stringResource(R.string.sample_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!compact) {
                Text(
                    body,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
