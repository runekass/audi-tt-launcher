package no.kasseth.ttlauncher.feature.maps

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.TabTitle

/**
 * Where directions run, and how many of the month's free routes are used. Two big buttons and no typing;
 * the first choice of the launcher asks whether the car is parked before Google's terms are shown.
 * [budget] is null while loading.
 */
@Composable
fun NavigationSettingsScreen(
    inLauncher: Boolean,
    budget: RouteBudget?,
    onChoose: (inLauncher: Boolean) -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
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
            TabTitle(stringResource(R.string.settings_navigation))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LauncherButton(
                stringResource(R.string.navigation_in_launcher),
                { onChoose(true) },
                Modifier.weight(1f),
                chosen = inLauncher,
            )
            LauncherButton(
                stringResource(R.string.navigation_in_google_maps),
                { onChoose(false) },
                Modifier.weight(1f),
                chosen = !inLauncher,
            )
        }
        if (budget != null) {
            Text(
                stringResource(R.string.navigation_routes_used, budget.used, "%,d".format(FreeRoutesPerMonth)),
                style = MaterialTheme.typography.headlineSmall,
                color = if (budget.low) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            stringResource(R.string.navigation_explanation),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun NavigationSettingsPreview() {
    LauncherTheme {
        NavigationSettingsScreen(
            inLauncher = true,
            budget = RouteBudget("2026-12", used = 12),
            onChoose = {},
            onHome = {},
            onBack = {},
        )
    }
}
