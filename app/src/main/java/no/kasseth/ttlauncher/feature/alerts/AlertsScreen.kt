package no.kasseth.ttlauncher.feature.alerts

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.traffic.Freshness
import no.kasseth.ttlauncher.feature.traffic.TrafficStatus
import no.kasseth.ttlauncher.ui.theme.BarTextButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.ListRow
import no.kasseth.ttlauncher.ui.theme.TabTitle

private val ChoiceWidth = 96.dp

/** The types set here; the over-limit chime follows Settings > Speed warning. */
private val ListedTypes = AlertType.entries.filter { it.listed }

/**
 * Settings > Alerts, as a list like the podcasts: alerts on or off, the mute and how long it lasts, the
 * spoken language, and for each type whether it is off, an icon, a chime or speech. Only big buttons and
 * no typing; the test alerts wait for "I am parked".
 */
@Composable
fun AlertsScreen(
    prefs: AlertPrefs,
    muted: Boolean,
    voice: VoiceStatus,
    roadMessages: TrafficStatus,
    onEnabled: (Boolean) -> Unit,
    onMuted: (Boolean) -> Unit,
    onMuteMode: (MuteMode) -> Unit,
    onLanguage: (SpeechLanguage) -> Unit,
    onLevel: (AlertType, AlertLevel) -> Unit,
    onTest: () -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header(onHome) {
            TabTitle(stringResource(R.string.dock_settings), selected = false, onClick = onBack)
            TabTitle(stringResource(R.string.settings_alerts))
        }
        LazyColumn {
            item {
                ChoiceRow(R.drawable.ic_warning, stringResource(R.string.alerts_enabled)) {
                    Choice(stringResource(R.string.alerts_on), prefs.enabled) { onEnabled(true) }
                    Choice(stringResource(R.string.alerts_off), !prefs.enabled) { onEnabled(false) }
                }
            }
            item {
                ChoiceRow(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on, stringResource(R.string.alerts_sounds)) {
                    Choice(stringResource(R.string.alerts_sounds_on), !muted) { onMuted(false) }
                    Choice(stringResource(R.string.alerts_sounds_muted), muted) { onMuted(true) }
                }
            }
            item {
                ChoiceRow(null, stringResource(R.string.alerts_mute_lasts)) {
                    Choice(stringResource(R.string.alerts_mute_trip), prefs.muteMode == MuteMode.TRIP) { onMuteMode(MuteMode.TRIP) }
                    Choice(stringResource(R.string.alerts_mute_hour), prefs.muteMode == MuteMode.HOUR) { onMuteMode(MuteMode.HOUR) }
                    Choice(stringResource(R.string.alerts_mute_until_on), prefs.muteMode == MuteMode.UNTIL_ON) {
                        onMuteMode(MuteMode.UNTIL_ON)
                    }
                }
            }
            item {
                ChoiceRow(null, stringResource(R.string.alerts_language)) {
                    Choice(stringResource(R.string.alerts_language_nb), prefs.language == SpeechLanguage.NORWEGIAN) {
                        onLanguage(SpeechLanguage.NORWEGIAN)
                    }
                    Choice(stringResource(R.string.alerts_language_en), prefs.language == SpeechLanguage.ENGLISH) {
                        onLanguage(SpeechLanguage.ENGLISH)
                    }
                }
            }
            when (voice) {
                VoiceStatus.NO_LANGUAGE -> item { Note(stringResource(R.string.alerts_voice_missing)) }
                VoiceStatus.NO_ENGINE -> item { Note(stringResource(R.string.alerts_voice_none)) }
                else -> Unit
            }
            item { RoadMessagesRow(roadMessages) }
            item {
                ListRow(Modifier.fillMaxWidth().clickable(onClick = onTest)) {
                    RowIcon(R.drawable.ic_warning)
                    RowText(stringResource(R.string.alerts_test), Modifier.weight(1f))
                }
            }
            item { Title(stringResource(R.string.alerts_types)) }
            items(ListedTypes, key = { it.name }) { type ->
                val level = prefs.levelFor(type)
                ListRow(Modifier.fillMaxWidth()) {
                    RowIcon(type.icon)
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(stringResource(type.label), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(type.priority.label()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    AlertLevel.entries.forEach { option ->
                        Choice(stringResource(option.label()), level == option) { onLevel(type, option) }
                    }
                }
            }
            item { Note(stringResource(R.string.alerts_explanation), Modifier.padding(top = 16.dp)) }
        }
    }
}

/** How old Statens vegvesen's road messages are: never shown as current when they are not. */
@Composable
private fun RoadMessagesRow(status: TrafficStatus) {
    val minutes = status.minutes
    val text = when {
        status.freshness == Freshness.FRESH && minutes != null -> stringResource(R.string.traffic_status_fresh, minutes)
        status.freshness == Freshness.OLD && minutes != null -> stringResource(R.string.traffic_status_old, minutes)
        else -> stringResource(R.string.traffic_status_not_checked)
    }
    ListRow(Modifier.fillMaxWidth()) {
        RowIcon(R.drawable.ic_warning)
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.traffic_status), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (status.freshness == Freshness.FRESH) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Send a test alert of each type; only while parked. Its banner shows on the home screen. */
@Composable
fun AlertTestScreen(onSend: (AlertType) -> Unit, onHome: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header(onHome) {
            TabTitle(stringResource(R.string.settings_alerts), selected = false, onClick = onBack)
            TabTitle(stringResource(R.string.alerts_test))
        }
        LazyColumn {
            item { Note(stringResource(R.string.alerts_test_note), Modifier.padding(bottom = 8.dp)) }
            items(ListedTypes, key = { it.name }) { type ->
                ListRow(Modifier.fillMaxWidth()) {
                    RowIcon(type.icon)
                    RowText(stringResource(type.label), Modifier.weight(1f))
                    BarTextButton(stringResource(R.string.alerts_test_send), { onSend(type) })
                }
            }
        }
    }
}

@Composable
private fun Header(onHome: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeButton(onHome)
        content()
    }
}

@Composable
private fun ChoiceRow(@DrawableRes icon: Int?, title: String, choices: @Composable () -> Unit) {
    ListRow(Modifier.fillMaxWidth()) {
        if (icon != null) RowIcon(icon) else Spacer(Modifier.width(44.dp))
        RowText(title, Modifier.weight(1f))
        choices()
    }
}

@Composable
private fun Choice(label: String, chosen: Boolean, onClick: () -> Unit) {
    BarTextButton(label, onClick, chosen = chosen, minWidth = ChoiceWidth)
}

@Composable
private fun RowIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(28.dp))
    Spacer(Modifier.width(12.dp))
}

@Composable
private fun RowText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun AlertPriority.label() = when (this) {
    AlertPriority.CRITICAL -> R.string.alerts_priority_critical
    AlertPriority.HIGH -> R.string.alerts_priority_high
    AlertPriority.NORMAL -> R.string.alerts_priority_normal
    AlertPriority.LOW -> R.string.alerts_priority_low
}

private fun AlertLevel.label() = when (this) {
    AlertLevel.OFF -> R.string.alerts_level_off
    AlertLevel.ICON -> R.string.alerts_level_icon
    AlertLevel.CHIME -> R.string.alerts_level_chime
    AlertLevel.SPEECH -> R.string.alerts_level_speech
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun AlertsScreenPreview() {
    LauncherTheme {
        AlertsScreen(
            prefs = AlertPrefs(levels = mapOf(AlertType.WILDLIFE to AlertLevel.OFF)),
            muted = false,
            voice = VoiceStatus.NO_LANGUAGE,
            roadMessages = TrafficStatus(Freshness.FRESH, 2),
            onEnabled = {},
            onMuted = {},
            onMuteMode = {},
            onLanguage = {},
            onLevel = { _, _ -> },
            onTest = {},
            onHome = {},
            onBack = {},
        )
    }
}
