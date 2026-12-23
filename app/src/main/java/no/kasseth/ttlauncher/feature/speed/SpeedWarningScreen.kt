package no.kasseth.ttlauncher.feature.speed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import no.kasseth.ttlauncher.core.model.SpeedMarginMode
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.TabTitle

/** Limits per row of cards: three fit the head unit's width; the 11 signs make four rows, so the page scrolls. */
private const val CardsPerRow = 3

private val StepButtonWidth = 72.dp

/** The limits the examples are given for. */
private val ExampleLimits = listOf(30, 50, 80, 110)

/**
 * The over-limit warning: its sound, how long the car must be over first, and how far over the limit it
 * starts. By default the same km/h or the same percent for every limit; as an advanced choice, a margin
 * for each sign. Only big buttons and no typing, so nothing here needs the "I am parked" question.
 * [onBack] returns to Settings.
 */
@Composable
fun SpeedWarningScreen(
    settings: GlobalSettings,
    onSound: (Boolean) -> Unit,
    onDelay: (Int) -> Unit,
    onMode: (SpeedMarginMode) -> Unit,
    onKmh: (Int) -> Unit,
    onPercent: (Int) -> Unit,
    onSignMargin: (limit: Int, kmh: Int) -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val delays = GlobalSettings.SpeedDelays
    val delay = settings.speedWarningDelaySeconds
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                SpeedMarginMode.KMH to R.string.speed_mode_kmh,
                SpeedMarginMode.PERCENT to R.string.speed_mode_percent,
                SpeedMarginMode.EACH_SIGN to R.string.speed_mode_each,
            ).forEach { (mode, label) ->
                LauncherButton(
                    stringResource(label),
                    { onMode(mode) },
                    Modifier.weight(1f),
                    chosen = settings.speedMarginMode == mode,
                )
            }
        }
        when (settings.speedMarginMode) {
            SpeedMarginMode.KMH -> SameForAll(
                value = stringResource(R.string.speed_settings_margin_value, settings.speedMarginKmh),
                current = settings.speedMarginKmh,
                range = GlobalSettings.SpeedMargins,
                onChange = onKmh,
                settings = settings,
            )
            SpeedMarginMode.PERCENT -> SameForAll(
                value = stringResource(R.string.speed_settings_percent_value, settings.speedMarginPercent),
                current = settings.speedMarginPercent,
                range = GlobalSettings.SpeedPercents,
                onChange = onPercent,
                settings = settings,
            )
            SpeedMarginMode.EACH_SIGN -> {
                GlobalSettings.SpeedLimitsWithMargin.chunked(CardsPerRow).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { limit ->
                            SignMargin(limit, settings.signMarginFor(limit), onSignMargin, Modifier.weight(1f))
                        }
                        // A short last row keeps its cards in their columns.
                        repeat(CardsPerRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Note(stringResource(R.string.speed_settings_explanation))
    }
}

/** One stepper for every limit, with what it means at a few of them. */
@Composable
private fun SameForAll(value: String, current: Int, range: IntRange, onChange: (Int) -> Unit, settings: GlobalSettings) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Stepper(
            value = value,
            detail = null,
            onLess = { onChange((current - 1).coerceIn(range)) }.takeIf { current > range.first },
            onMore = { onChange((current + 1).coerceIn(range)) }.takeIf { current < range.last },
            modifier = Modifier.weight(1f),
        )
        val above = ExampleLimits.map { warningSpeed(it, settings.speedMarginFor(it)) }
        Text(
            stringResource(R.string.speed_settings_examples, above[0], above[1], above[2], above[3]),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** One limit's sign, its margin and the speed it warns above. */
@Composable
private fun SignMargin(limit: Int, margin: Int, onMargin: (Int, Int) -> Unit, modifier: Modifier) {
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

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedWarningPreview() {
    LauncherTheme {
        SpeedWarningScreen(
            settings = GlobalSettings(speedMarginMode = SpeedMarginMode.PERCENT),
            onSound = {},
            onDelay = {},
            onMode = {},
            onKmh = {},
            onPercent = {},
            onSignMargin = { _, _ -> },
            onHome = {},
            onBack = {},
        )
    }
}
