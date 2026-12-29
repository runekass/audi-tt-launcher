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
import no.kasseth.ttlauncher.ui.fit.LocalScreenFit
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.TabTitle
import no.kasseth.ttlauncher.ui.theme.blurPossible

/**
 * The launcher's own settings, and the way to Android's. [onEdit], [onPages], [onProfiles] and [onTheme] are
 * null when saved data cannot be used; their buttons are then dimmed.
 */
@Composable
fun SettingsScreen(
    onAndroidSettings: () -> Unit,
    onChooseHomeApp: () -> Unit,
    onEdit: (() -> Unit)?,
    onPages: (() -> Unit)?,
    onProfiles: (() -> Unit)?,
    onSpeedWarning: () -> Unit,
    onAlerts: () -> Unit,
    onTrips: () -> Unit,
    onTheme: (() -> Unit)?,
    ownKeyboard: Boolean,
    onOwnKeyboard: (Boolean) -> Unit,
    blurredGlass: Boolean,
    onBlurredGlass: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeButton(onClose)
            TabTitle(stringResource(R.string.dock_settings))
        }
        // What used to be in the dock: the home screen's pages and the profiles.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LauncherButton(stringResource(R.string.settings_edit_page), { onEdit?.invoke() }, Modifier.weight(1f), enabled = onEdit != null)
            LauncherButton(stringResource(R.string.dock_pages), { onPages?.invoke() }, Modifier.weight(1f), enabled = onPages != null)
            LauncherButton(
                stringResource(R.string.dock_profiles),
                { onProfiles?.invoke() },
                Modifier.weight(1f),
                enabled = onProfiles != null,
            )
            LauncherButton(stringResource(R.string.settings_theme), { onTheme?.invoke() }, Modifier.weight(1f), enabled = onTheme != null)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LauncherButton(stringResource(R.string.settings_speed_warning), onSpeedWarning, Modifier.weight(1f))
            LauncherButton(stringResource(R.string.settings_alerts), onAlerts, Modifier.weight(1f))
            LauncherButton(stringResource(R.string.settings_trips), onTrips, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LauncherButton(
                stringResource(R.string.settings_keyboard_own),
                { onOwnKeyboard(true) },
                Modifier.weight(1f),
                chosen = ownKeyboard,
            )
            LauncherButton(
                stringResource(R.string.settings_keyboard_android),
                { onOwnKeyboard(false) },
                Modifier.weight(1f),
                chosen = !ownKeyboard,
            )
            // In the same row, so the screen's facts at the bottom still fit. Below Android 12 the glass can only be painted.
            val blurPossible = blurPossible()
            LauncherButton(
                stringResource(R.string.settings_glass_blurred),
                { onBlurredGlass(true) },
                Modifier.weight(1f),
                enabled = blurPossible,
                chosen = blurredGlass && blurPossible,
            )
            LauncherButton(
                stringResource(R.string.settings_glass_painted),
                { onBlurredGlass(false) },
                Modifier.weight(1f),
                chosen = !blurredGlass || !blurPossible,
            )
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

/**
 * The screen's real size, the system's density and text size, and the factor the launcher draws with to get at
 * least 1024 x 600 dp ([LocalScreenFit]), for HARDWARE_TESTS.md on a head unit without a shell.
 */
@Composable
private fun ScreenInfo() {
    // The launcher's window, which on the head unit is the whole screen less any system bars.
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val fit = LocalScreenFit.current
    val system = fit?.systemDensity ?: density.density
    Text(
        stringResource(
            R.string.settings_screen_info,
            size.width,
            size.height,
            (system * 160).roundToInt(),
            (size.width / system).roundToInt(),
            (size.height / system).roundToInt(),
            (density.fontScale * 100).roundToInt(),
            ((fit?.factor ?: 1f) * 100).roundToInt(),
            (size.width / density.density).roundToInt(),
            (size.height / density.density).roundToInt(),
        ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
