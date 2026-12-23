package no.kasseth.ttlauncher.feature.profiles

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.TopButton
import no.kasseth.ttlauncher.ui.theme.TopButtons

/**
 * The driver's own page, opened by their name at the top of the home screen. [onManage] is null when saved
 * data cannot be used. Phone names are not shown, since only the number is needed here.
 */
@Composable
fun ProfilePage(
    profile: Profile,
    onHome: () -> Unit,
    onSwitch: () -> Unit,
    onManage: (() -> Unit)?,
) {
    BackHandler(onBack = onHome)
    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopButtons {
            HomeButton(onHome, more = true)
            TopButton(R.drawable.ic_person, profile.name, onClick = {}, selected = true)
        }
        Text(
            stringResource(R.string.profile_page_theme, stringResource(profile.theme.title)),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            if (profile.isGuest) {
                stringResource(R.string.profile_page_guest)
            } else {
                stringResource(R.string.profile_page_phones, profile.phones.size)
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LauncherButton(stringResource(R.string.profile_page_switch), onSwitch, Modifier.weight(1f))
            LauncherButton(
                stringResource(R.string.profile_page_manage),
                { onManage?.invoke() },
                Modifier.weight(1f),
                enabled = onManage != null,
            )
        }
    }
}
