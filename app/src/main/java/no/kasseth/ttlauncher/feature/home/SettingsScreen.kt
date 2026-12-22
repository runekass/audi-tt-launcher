package no.kasseth.ttlauncher.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.R

@Composable
fun SettingsScreen(onAndroidSettings: () -> Unit, onChooseHomeApp: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.dock_settings), style = MaterialTheme.typography.headlineMedium)
            LauncherButton(stringResource(R.string.apps_close), onClose)
        }
        LauncherButton(stringResource(R.string.settings_android), onAndroidSettings, Modifier.fillMaxWidth())
        LauncherButton(stringResource(R.string.dock_home_app), onChooseHomeApp, Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.settings_home_app_explanation),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScreenInfo()
    }
}

/** The screen's size and density, for HARDWARE_TESTS.md on a head unit without a shell. */
@Composable
private fun ScreenInfo() {
    // The launcher's window, which on the head unit is the whole screen less any system bars.
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    Text(
        stringResource(
            R.string.settings_screen_info,
            size.width,
            size.height,
            (density.density * 160).roundToInt(),
            (size.width / density.density).roundToInt(),
            (size.height / density.density).roundToInt(),
            (density.fontScale * 100).roundToInt(),
        ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
