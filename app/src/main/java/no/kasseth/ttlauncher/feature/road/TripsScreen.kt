package no.kasseth.ttlauncher.feature.road

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.util.Locale
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.BarTextButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.ListRow
import no.kasseth.ttlauncher.ui.theme.TabTitle

private val ChoiceWidth = 96.dp

/**
 * Settings > Trips: records the GPS positions of each drive on the unit, for testing the road position on
 * real trips. Off by default. [message] is the result of the last copy or delete.
 */
@Composable
fun TripsScreen(
    record: Boolean,
    summary: TripSummary,
    message: String?,
    onRecord: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeButton(onHome)
            TabTitle(stringResource(R.string.dock_settings), selected = false, onClick = onBack)
            TabTitle(stringResource(R.string.settings_trips))
        }
        LazyColumn {
            item {
                Line(R.drawable.ic_navigation, stringResource(R.string.trips_record)) {
                    BarTextButton(stringResource(R.string.alerts_on), { onRecord(true) }, chosen = record, minWidth = ChoiceWidth)
                    BarTextButton(stringResource(R.string.alerts_off), { onRecord(false) }, chosen = !record, minWidth = ChoiceWidth)
                }
            }
            item {
                val size = String.format(Locale.ROOT, "%.1f", summary.bytes / 1_048_576.0)
                val count = pluralStringResource(R.plurals.trips_count, summary.count, summary.count)
                Line(null, stringResource(R.string.trips_saved, count, size)) {
                    if (summary.count > 0) {
                        BarTextButton(stringResource(R.string.trips_copy), onCopy)
                        BarTextButton(stringResource(R.string.trips_delete), onDelete)
                    }
                }
            }
            if (message != null) item { Note(message) }
            item { Note(stringResource(R.string.trips_explanation), Modifier.padding(top = 16.dp)) }
        }
    }
}

@Composable
private fun Line(@DrawableRes icon: Int?, title: String, actions: @Composable () -> Unit) {
    ListRow(Modifier.fillMaxWidth()) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(28.dp))
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.width(44.dp))
        }
        Text(
            title,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun TripsPreview() {
    LauncherTheme {
        TripsScreen(true, TripSummary(3, 1_400_000), null, {}, {}, {}, {}, {})
    }
}
