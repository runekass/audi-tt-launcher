package no.kasseth.ttlauncher.app

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.feature.home.HomeScreen
import no.kasseth.ttlauncher.feature.home.HomeUiState
import no.kasseth.ttlauncher.feature.home.HomeViewModel
import no.kasseth.ttlauncher.feature.home.ManagePagesScreen
import no.kasseth.ttlauncher.feature.widgets.rememberCurrentTime

/** [homePresses] emits each time the device's Home button is pressed. */
@Composable
fun LauncherApp(
    viewModel: HomeViewModel,
    homePresses: Flow<Unit>,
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

        var managingPages by rememberSaveable { mutableStateOf(false) }
        val pagerState = rememberPagerState { pages.size }
        val scope = rememberCoroutineScope()

        LaunchedEffect(homePresses) {
            homePresses.collect {
                managingPages = false
                pagerState.scrollToPage(0)
            }
        }

        if (managingPages && !loadFailed) {
            ManagePagesScreen(
                pages = pages,
                onAdd = viewModel::addPage,
                onRename = viewModel::renamePage,
                onMove = viewModel::movePage,
                onDelete = viewModel::deletePage,
                onDone = { managingPages = false },
            )
        } else {
            HomeScreen(
                pages = pages,
                pagerState = pagerState,
                now = rememberCurrentTime(),
                onHome = { scope.launch { pagerState.animateScrollToPage(0) } },
                onManagePages = { managingPages = true }.takeUnless { loadFailed },
                onOpenSettings = onOpenSettings,
                onChooseHomeApp = onChooseHomeApp,
                notice = if (loadFailed) stringResource(R.string.pages_load_failed) else null,
            )
        }
    }
}
