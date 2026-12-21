package no.kasseth.ttlauncher.feature.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.core.data.PageRepository
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.LayoutTemplate
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.WidgetConfig
import no.kasseth.ttlauncher.core.model.WidgetType
import no.kasseth.ttlauncher.feature.apps.AppCatalog
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.editor.LayoutEditor

const val MAX_PAGE_NAME_LENGTH = 24

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(val profileId: String, val pages: List<Page>) : HomeUiState

    /** Saved pages are unreadable. The screen shows the default layout, so it is still usable. */
    data object LoadFailed : HomeUiState
}

/** [activeProfile] is the id of the profile whose pages are shown, or null before one is chosen. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: PageRepository,
    catalog: AppCatalog,
    private val activeProfile: StateFlow<String?>,
) : ViewModel() {

    /** Can briefly hold the previous profile's pages after a switch: compare [HomeUiState.Ready.profileId]. */
    val uiState: StateFlow<HomeUiState> = activeProfile.filterNotNull()
        .flatMapLatest { profileId ->
            repository.pages(profileId)
                .map<List<Page>, HomeUiState> { HomeUiState.Ready(profileId, it) }
                .catch {
                    Log.e(TAG, "Loading pages failed", it)
                    emit(HomeUiState.LoadFailed)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    /** Apps that can be opened, or null while loading. */
    val apps: StateFlow<List<InstalledApp>?> = catalog.apps
        .catch {
            Log.e(TAG, "Loading apps failed", it)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** Emits when a change could not be saved. */
    val saveFailures: Flow<Unit> = failures.receiveAsFlow()

    fun addPage(name: String, template: LayoutTemplate) {
        val profileId = activeProfile.value ?: return
        val widgets = template.widgets(::newId, ::installedApp)
        save { repository.add(profileId, name, widgets) }
    }

    private fun newId() = UUID.randomUUID().toString()

    private fun installedApp(packageName: String) = apps.value?.find { it.packageName == packageName }?.toConfig()

    /** Ignores blank names. */
    fun renamePage(id: String, name: String) {
        val cleaned = name.trim().take(MAX_PAGE_NAME_LENGTH)
        if (cleaned.isNotEmpty()) save { repository.rename(id, cleaned) }
    }

    fun movePage(id: String, offset: Int) = save { repository.move(id, offset) }

    fun deletePage(id: String) = save { repository.delete(id) }

    private val _editor = MutableStateFlow<LayoutEditor?>(null)

    /** The page being edited, or null. */
    val editor: StateFlow<LayoutEditor?> = _editor.asStateFlow()

    fun startEditing(page: Page) {
        _editor.value = LayoutEditor(page)
    }

    fun edit(change: LayoutEditor.() -> LayoutEditor) = _editor.update { it?.change() }

    fun addWidget(type: WidgetType, config: WidgetConfig?) =
        edit { add(newId(), type, config) }

    /** Replaces the page being edited. Its chosen apps move along, as far as there are shortcuts for them. */
    fun applyTemplate(template: LayoutTemplate) = edit {
        val chosen = layout.widgets.mapNotNull { it.config as? AppShortcutConfig }
        replaceAll(template.widgets(::newId, ::installedApp, chosen))
    }

    fun discardEditing() {
        _editor.value = null
    }

    /** Editing ends only once the layout is stored, so a failed save loses nothing. */
    fun saveEditing() {
        val saving = _editor.value ?: return
        save {
            if (saving.hasChanges) repository.saveLayout(saving.page.id, saving.layout)
            _editor.compareAndSet(saving, null)
        }
    }

    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Saving pages failed", e)
                failures.trySend(Unit)
            }
        }
    }

    private companion object {
        const val TAG = "HomeViewModel"
    }
}
