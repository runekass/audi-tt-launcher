package no.kasseth.ttlauncher.feature.widgets

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.WidgetType

@Composable
fun LauncherWidget(type: WidgetType, now: ZonedDateTime, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        when (type) {
            WidgetType.CLOCK -> ClockWidget(now)
            WidgetType.SAMPLE_RADIO ->
                SampleWidget(stringResource(R.string.sample_radio_title), stringResource(R.string.sample_radio_body))
            WidgetType.SAMPLE_SHORTCUT ->
                SampleWidget(stringResource(R.string.sample_shortcut_title), stringResource(R.string.sample_shortcut_body))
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
private fun ClockWidget(now: ZonedDateTime) {
    val locale = LocalLocale.current.platformLocale
    val datePattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(formatTime(now), fontSize = 88.sp, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
        Text(
            now.format(DateTimeFormatter.ofPattern(datePattern, locale)),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Placeholder that is always marked as a sample, so it cannot be mistaken for live data. */
@Composable
private fun SampleWidget(title: String, body: String) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center) {
        Text(
            stringResource(R.string.sample_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            body,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
