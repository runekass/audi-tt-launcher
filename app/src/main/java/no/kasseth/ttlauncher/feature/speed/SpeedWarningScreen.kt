package no.kasseth.ttlauncher.feature.speed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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

/** Limits per row of cards: two rows of three fit the head unit's screen. */
private const val CardsPerRow = 3

private val StepButtonWidth = 72.dp

/**
 * The over-limit warning's sound, how long the car must be over first, and how far over each limit it
 * starts. Only big buttons and no typing, so nothing here needs the "I am parked" question.
 * [onBack] returns to Settings.
 */
@Composable
fun SpeedWarningScreen(
    settings: GlobalSettings,
    onSound: (Boolean) -> Unit,
    onDelay: (Int) -> Unit,
    onMargin: (limit: Int, kmh: Int) -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val delays = GlobalSettings.SpeedDelays
    val delay = settings.speedWarningDelaySeconds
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
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LauncherButton(
                stringResource(
                    if (settings.speedWarningSound) R.string.speed_settings_sound_on else R.string.speed_settings_sound_off,
                ),
                { onSound(!settings.speedWarningSound) },
                Modifier.weight(1f),
            )
            Stepper(
                value = if (delay == 0) {
                    stringResource(R.string.speed_settings_delay_none)
                } else {
                    stringResource(R.string.speed_settings_delay, delay)
                },
                detail = null,
                onLess = { onDelay((delay - 1).coerceIn(delays)) }.takeIf { delay > delays.first },
                onMore = { onDelay((delay + 1).coerceIn(delays)) }.takeIf { delay < delays.last },
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            stringResource(R.string.speed_settings_margins),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GlobalSettings.SpeedLimitsWithMargin.chunked(CardsPerRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { limit ->
                    LimitMargin(limit, settings.speedMarginFor(limit), onMargin, Modifier.weight(1f))
                }
            }
        }
        Text(
            stringResource(R.string.speed_settings_explanation),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One limit's sign, its margin and the speed it warns above. */
@Composable
private fun LimitMargin(limit: Int, margin: Int, onMargin: (Int, Int) -> Unit, modifier: Modifier) {
    val margins = GlobalSettings.SpeedMargins
    Row(
        modifier.height(72.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedSign(limit, over = false, Modifier.size(56.dp))
        Stepper(
            value = stringResource(R.string.speed_settings_margin_value, margin),
            detail = stringResource(R.string.speed_settings_margin_above, warningSpeed(limit, margin)),
            onLess = { onMargin(limit, (margin - 1).coerceIn(margins)) }.takeIf { margin > margins.first },
            onMore = { onMargin(limit, (margin + 1).coerceIn(margins)) }.takeIf { margin < margins.last },
            modifier = Modifier.weight(1f),
        )
    }
}

/** − value + with big buttons; a null action dims its button at the end of the range. */
@Composable
private fun Stepper(value: String, detail: String?, onLess: (() -> Unit)?, onMore: (() -> Unit)?, modifier: Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LauncherButton(stringResource(R.string.speed_less), { onLess?.invoke() }, Modifier.width(StepButtonWidth), enabled = onLess != null)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        LauncherButton(stringResource(R.string.speed_more), { onMore?.invoke() }, Modifier.width(StepButtonWidth), enabled = onMore != null)
    }
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedWarningPreview() {
    LauncherTheme {
        SpeedWarningScreen(
            settings = GlobalSettings(speedWarningMargins = mapOf(30 to 3, 50 to 4, 60 to 5, 80 to 5, 90 to 6, 110 to 8)),
            onSound = {},
            onDelay = {},
            onMargin = { _, _ -> },
            onHome = {},
            onBack = {},
        )
    }
}
