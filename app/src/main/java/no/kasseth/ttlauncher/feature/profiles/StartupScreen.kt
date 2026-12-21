package no.kasseth.ttlauncher.feature.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.StartupMode
import no.kasseth.ttlauncher.feature.home.LauncherButton

/** Simulated phones and when they connect; see [SimulatedPhoneSource]. */
class SimulatedPhones(
    val phones: List<Phone>,
    val delays: Map<String, Int>,
    val onSetDelay: (phoneId: String, seconds: Int?) -> Unit,
)

@Composable
fun StartupScreen(
    settings: GlobalSettings,
    automaticAvailable: Boolean,
    simulated: SimulatedPhones?,
    onMode: (StartupMode) -> Unit,
    onTimeout: (seconds: Int) -> Unit,
    onRunStartup: () -> Unit,
    onDone: () -> Unit,
) {
    BackHandler(onBack = onDone)
    // What actually happens if Automatic was chosen but phones can no longer be detected.
    val mode = settings.startupMode.takeIf { it != StartupMode.AUTOMATIC || automaticAvailable } ?: StartupMode.LAST_ACTIVE

    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChoiceRow(stringResource(R.string.startup_title), MaterialTheme.typography.headlineMedium) {
            LauncherButton(stringResource(R.string.startup_run), onRunStartup)
            LauncherButton(stringResource(R.string.pages_done), onDone)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StartupMode.entries.forEach { choice ->
                    LauncherButton(
                        label = stringResource(choice.label),
                        onClick = { onMode(choice) },
                        modifier = Modifier.weight(1f),
                        enabled = choice != StartupMode.AUTOMATIC || automaticAvailable,
                        chosen = choice == mode,
                    )
                }
            }
            Text(stringResource(mode.explanation), style = MaterialTheme.typography.titleMedium)
            if (!automaticAvailable) {
                Text(
                    stringResource(R.string.startup_automatic_unavailable),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (mode == StartupMode.AUTOMATIC) {
                ChoiceRow(stringResource(R.string.startup_wait)) {
                    GlobalSettings.DiscoveryTimeouts.forEach { seconds ->
                        LauncherButton(
                            label = stringResource(R.string.startup_seconds, seconds),
                            onClick = { onTimeout(seconds) },
                            chosen = seconds == settings.discoveryTimeoutSeconds,
                        )
                    }
                }
                if (simulated != null) {
                    SimulatedNote(stringResource(R.string.startup_simulated))
                    simulated.phones.forEach { phone ->
                        ChoiceRow(phone.name) {
                            SimulatedPhoneSource.DelayChoices.forEach { seconds ->
                                LauncherButton(
                                    label = seconds?.let { stringResource(R.string.startup_seconds, it) }
                                        ?: stringResource(R.string.startup_phone_never),
                                    onClick = { simulated.onSetDelay(phone.id, seconds) },
                                    chosen = seconds == simulated.delays[phone.id],
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    choices: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = style)
        choices()
    }
}

private val StartupMode.label
    get() = when (this) {
        StartupMode.ALWAYS_ASK -> R.string.startup_ask
        StartupMode.LAST_ACTIVE -> R.string.startup_last
        StartupMode.AUTOMATIC -> R.string.startup_automatic
    }

private val StartupMode.explanation
    get() = when (this) {
        StartupMode.ALWAYS_ASK -> R.string.startup_ask_explanation
        StartupMode.LAST_ACTIVE -> R.string.startup_last_explanation
        StartupMode.AUTOMATIC -> R.string.startup_automatic_explanation
    }
