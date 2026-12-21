package no.kasseth.ttlauncher.feature.profiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.feature.home.LauncherButton

/**
 * Profiles with a phone [connected] come first. [onCancel] and [onManage] are null at startup,
 * when a profile has to be chosen.
 */
@Composable
fun ProfileChooser(
    profiles: List<Profile>,
    activeId: String?,
    connected: List<Profile>,
    simulated: Boolean,
    onChoose: (id: String) -> Unit,
    onManage: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
) {
    val connectedIds = connected.map { it.id }.toSet()
    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.profile_choose),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium,
            )
            if (onManage != null) LauncherButton(stringResource(R.string.profiles_manage), onManage)
            if (onCancel != null) LauncherButton(stringResource(R.string.action_cancel), onCancel)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(280.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(profiles.sortedBy { it.id !in connectedIds }, key = { it.id }) { profile ->
                ProfileCard(
                    profile = profile,
                    detail = when {
                        profile.id == activeId -> stringResource(R.string.profile_in_use)
                        profile.id !in connectedIds -> null
                        simulated -> stringResource(R.string.profile_simulated_phone_connected)
                        else -> stringResource(R.string.profile_phone_connected)
                    },
                    highlighted = profile.id == activeId || (activeId == null && profile.id in connectedIds),
                    onClick = { onChoose(profile.id) },
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(profile: Profile, detail: String?, highlighted: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(120.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (highlighted) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Text(
                profile.name,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Offers to switch to [offered], whose phone connected after startup. */
@Composable
fun ProfileOffer(
    offered: List<Profile>,
    simulated: Boolean,
    onSwitch: (id: String) -> Unit,
    onChoose: () -> Unit,
    onDismiss: () -> Unit,
) {
    val only = offered.singleOrNull()
    val message = if (only != null) stringResource(R.string.offer_one, only.name) else stringResource(R.string.offer_several)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (simulated) stringResource(R.string.offer_simulated, message) else message,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LauncherButton(stringResource(R.string.offer_dismiss), onDismiss)
            if (only != null) {
                LauncherButton(stringResource(R.string.offer_switch), { onSwitch(only.id) })
            } else {
                LauncherButton(stringResource(R.string.offer_choose), onChoose)
            }
        }
    }
}
