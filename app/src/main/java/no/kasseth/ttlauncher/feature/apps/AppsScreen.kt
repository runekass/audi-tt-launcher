package no.kasseth.ttlauncher.feature.apps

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.HomeButton

private enum class Step { BROWSE, CONFIRM_CHOOSE, CHOOSE, CONFIRM_VIDEO, NO_PLAY_STORE }

/**
 * Every installed app, with tabs for navigation and video. Video apps ask whether the car is parked
 * each time. [onSetInHub] is null when choices cannot be saved. Opens on [initialHub], or all apps if null.
 */
@Composable
fun AppsScreen(
    apps: List<InstalledApp>?,
    hubChoices: Map<AppHub, Map<String, Boolean>>,
    onOpen: (InstalledApp) -> Unit,
    onSetInHub: ((AppHub, packageName: String, shown: Boolean) -> Unit)?,
    onClose: () -> Unit,
    initialHub: AppHub? = null,
) {
    var hub by rememberSaveable { mutableStateOf(initialHub) }
    var step by rememberSaveable { mutableStateOf(Step.BROWSE) }
    var videoKey by rememberSaveable { mutableStateOf<String?>(null) }
    val browse = { step = Step.BROWSE }
    val current = hub
    val inHub = current?.let { apps?.inHub(it, hubChoices) }.orEmpty()

    BackHandler { if (step == Step.BROWSE) onClose() else browse() }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (step) {
            Step.BROWSE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeButton(onClose)
                    LauncherButton(stringResource(R.string.apps_all), { hub = null }, chosen = current == null)
                    AppHub.entries.forEach {
                        LauncherButton(stringResource(it.title), { hub = it }, chosen = current == it)
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    ) {
                        if (current == null) {
                            LauncherButton(
                                stringResource(R.string.play_store),
                                {
                                    val store = apps?.find { it.packageName == PLAY_STORE }
                                    if (store != null) onOpen(store) else step = Step.NO_PLAY_STORE
                                },
                                enabled = apps != null,
                            )
                        } else if (onSetInHub != null) {
                            LauncherButton(stringResource(R.string.hub_choose), { step = Step.CONFIRM_CHOOSE })
                        }
                    }
                }
                AppGrid(
                    apps = if (current == null || apps == null) apps else inHub,
                    onClick = { app ->
                        // Also from the list of all apps, so the question cannot be missed by taking another tab.
                        if (apps.orEmpty().inHub(AppHub.VIDEO, hubChoices).contains(app)) {
                            videoKey = app.key
                            step = Step.CONFIRM_VIDEO
                        } else {
                            onOpen(app)
                        }
                    },
                    emptyText = stringResource(if (current == null) R.string.apps_none else R.string.hub_empty),
                )
            }
            Step.CONFIRM_CHOOSE -> ConfirmPanel(
                question = stringResource(R.string.parked_question),
                confirmLabel = stringResource(R.string.parked_confirm),
                onConfirm = { step = Step.CHOOSE },
                onCancel = browse,
            )
            Step.CHOOSE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.hub_choose_title, current?.let { stringResource(it.title) }.orEmpty()),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    LauncherButton(stringResource(R.string.pages_done), browse)
                }
                AppGrid(
                    apps = apps,
                    onClick = { app -> if (current != null) onSetInHub?.invoke(current, app.packageName, app !in inHub) },
                    isChosen = { it in inHub },
                )
            }
            Step.CONFIRM_VIDEO -> ConfirmPanel(
                question = stringResource(R.string.video_question),
                confirmLabel = stringResource(R.string.parked_confirm),
                onConfirm = {
                    browse()
                    apps?.find { it.key == videoKey }?.let(onOpen)
                },
                onCancel = browse,
            )
            Step.NO_PLAY_STORE -> ConfirmPanel(
                question = stringResource(R.string.play_store_missing),
                confirmLabel = stringResource(R.string.action_ok),
                onConfirm = browse,
                onCancel = null,
            )
        }
    }
}

private val AppHub.title
    get() = when (this) {
        AppHub.NAVIGATION -> R.string.template_navigation
        AppHub.VIDEO -> R.string.hub_video
    }
