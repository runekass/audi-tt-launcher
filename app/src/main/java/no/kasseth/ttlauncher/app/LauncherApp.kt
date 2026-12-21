package no.kasseth.ttlauncher.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.apps.find
import no.kasseth.ttlauncher.feature.editor.EditorScreen
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.home.HomeScreen
import no.kasseth.ttlauncher.feature.home.HomeUiState
import no.kasseth.ttlauncher.feature.home.HomeViewModel
import no.kasseth.ttlauncher.feature.home.ManagePagesScreen
import no.kasseth.ttlauncher.feature.widgets.rememberCurrentTime

private enum class Destination { HOME, CONFIRM_EDIT, CONFIRM_PAGES, PAGES }

/** [homePresses] emits each time the device's Home button is pressed. */
@Composable
fun LauncherApp(
    viewModel: HomeViewModel,
    homePresses: Flow<Unit>,
    onOpenApp: (InstalledApp?, AppShortcutConfig) -> Unit,
    onOpenSettings: () -> Unit,
    onChooseHomeApp: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.saveFailures.collect {
            Toast.makeText(context, R.string.pages_save_failed, Toast.LENGTH_LONG).show()
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val pages = when (val current = state) {
            HomeUiState.Loading -> return@Surface
            HomeUiState.LoadFailed -> listOf(Page("fallback", stringResource(R.string.page_home), DefaultHomeLayout))
            is HomeUiState.Ready -> current.pages
        }
        val loadFailed = state == HomeUiState.LoadFailed

        val editor by viewModel.editor.collectAsStateWithLifecycle()
        var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
        val pagerState = rememberPagerState { pages.size }
        val scope = rememberCoroutineScope()

        LaunchedEffect(homePresses) {
            homePresses.collect {
                destination = Destination.HOME
                viewModel.discardEditing()
                pagerState.scrollToPage(0)
            }
        }

        val apps by viewModel.apps.collectAsStateWithLifecycle()
        val now = rememberCurrentTime()
        val goHome = { destination = Destination.HOME }
        val editing = editor

        when {
            editing != null -> EditorScreen(
                editor = editing,
                apps = apps,
                now = now,
                onSelect = { viewModel.edit { select(it) } },
                onPlace = { id, rect -> viewModel.edit { place(id, rect) } },
                onAdd = viewModel::addWidget,
                onConfigure = { id, config -> viewModel.edit { configure(id, config) } },
                onRemove = { viewModel.edit { remove(it) } },
                onUndo = { viewModel.edit { undo() } },
                onSave = viewModel::saveEditing,
                onClose = viewModel::discardEditing,
            )
            loadFailed || destination == Destination.HOME -> HomeScreen(
                pages = pages,
                pagerState = pagerState,
                apps = apps,
                now = now,
                onOpenApp = { onOpenApp(apps?.find(it), it) },
                onHome = { scope.launch { pagerState.animateScrollToPage(0) } },
                onEdit = { destination = Destination.CONFIRM_EDIT }.takeUnless { loadFailed },
                onManagePages = { destination = Destination.CONFIRM_PAGES }.takeUnless { loadFailed },
                onOpenSettings = onOpenSettings,
                onChooseHomeApp = onChooseHomeApp,
                notice = if (loadFailed) stringResource(R.string.pages_load_failed) else null,
            )
            destination == Destination.PAGES -> ManagePagesScreen(
                pages = pages,
                onAdd = viewModel::addPage,
                onRename = viewModel::renamePage,
                onMove = viewModel::movePage,
                onDelete = viewModel::deletePage,
                onDone = goHome,
            )
            else -> ConfirmParked(
                onConfirm = {
                    if (destination == Destination.CONFIRM_PAGES) {
                        destination = Destination.PAGES
                    } else {
                        goHome()
                        pages.getOrNull(pagerState.currentPage)?.let(viewModel::startEditing)
                    }
                },
                onCancel = goHome,
            )
        }
    }
}

/** Stands in for a real parked signal, which the car has not been shown to provide. */
@Composable
private fun ConfirmParked(onConfirm: () -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    ConfirmPanel(
        question = stringResource(R.string.parked_question),
        confirmLabel = stringResource(R.string.parked_confirm),
        onConfirm = onConfirm,
        onCancel = onCancel,
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
    )
}
