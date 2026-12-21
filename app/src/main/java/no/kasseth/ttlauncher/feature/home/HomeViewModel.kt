package no.kasseth.ttlauncher.feature.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.core.data.PageRepository
import no.kasseth.ttlauncher.core.model.Page

const val MAX_PAGE_NAME_LENGTH = 24

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(val pages: List<Page>) : HomeUiState

    /** Saved pages are unreadable. The screen shows the default layout, so it is still usable. */
    data object LoadFailed : HomeUiState
}

class HomeViewModel(private val repository: PageRepository) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = repository.pages
        .map<List<Page>, HomeUiState> { HomeUiState.Ready(it) }
        .catch {
            Log.e(TAG, "Loading pages failed", it)
            emit(HomeUiState.LoadFailed)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** Emits when a change could not be saved. */
    val saveFailures: Flow<Unit> = failures.receiveAsFlow()

    fun addPage(name: String) = save { repository.add(name) }

    /** Ignores blank names. */
    fun renamePage(id: String, name: String) {
        val cleaned = name.trim().take(MAX_PAGE_NAME_LENGTH)
        if (cleaned.isNotEmpty()) save { repository.rename(id, cleaned) }
    }

    fun movePage(id: String, offset: Int) = save { repository.move(id, offset) }

    fun deletePage(id: String) = save { repository.delete(id) }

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
