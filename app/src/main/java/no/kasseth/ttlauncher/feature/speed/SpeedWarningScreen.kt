package no.kasseth.ttlauncher.feature.speed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.TabTitle

/** Steps of the warning margin; one tap each, so it can be changed without typing. */
private const val MarginStep = 1

/**
 * The over-limit warning's sound and how far over the limit it starts. Only big buttons and no typing, so
 * nothing here needs the "I am parked" question. [onBack] returns to Settings.
 */
@Composable
fun SpeedWarningScreen(
    soundOn: Boolean,
    marginKmh: Int,
    onSound: (Boolean) -> Unit,
    onMargin: (Int) -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val margins = GlobalSettings.SpeedMargins
    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeButton(onHome)
            TabTitle(stringResource(R.string.dock_settings), selected = false, onClick = onBack)
            TabTitle(stringResource(R.string.settings_speed_warning))
        }
        LauncherButton(
            stringResource(if (soundOn) R.string.speed_settings_sound_on else R.string.speed_settings_sound_off),
            { onSound(!soundOn) },
            Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LauncherButton(
                stringResource(R.string.speed_settings_margin_less),
                { onMargin((marginKmh - MarginStep).coerceIn(margins)) },
                Modifier.width(220.dp),
                enabled = marginKmh > margins.first,
            )
            Text(
                stringResource(R.string.speed_settings_margin, marginKmh),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            LauncherButton(
                stringResource(R.string.speed_settings_margin_more),
                { onMargin((marginKmh + MarginStep).coerceIn(margins)) },
                Modifier.width(220.dp),
                enabled = marginKmh < margins.last,
            )
        }
        Text(
            stringResource(
                R.string.speed_settings_example,
                warningSpeed(30, marginKmh),
                warningSpeed(80, marginKmh),
                warningSpeed(110, marginKmh),
            ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.speed_settings_explanation),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedWarningPreview() {
    LauncherTheme {
        SpeedWarningScreen(soundOn = true, marginKmh = 5, onSound = {}, onMargin = {}, onHome = {}, onBack = {})
    }
}
