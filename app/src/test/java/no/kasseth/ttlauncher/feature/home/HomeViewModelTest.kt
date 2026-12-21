package no.kasseth.ttlauncher.feature.home

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import no.kasseth.ttlauncher.core.data.PageRepository
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.Page
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private class FakeRepository(override val pages: Flow<List<Page>>) : PageRepository {
        val renames = mutableListOf<String>()
        override suspend fun add(name: String) = throw IllegalStateException("disk full")
        override suspend fun rename(id: String, name: String) { renames += name }
        override suspend fun move(id: String, offset: Int) = Unit
        override suspend fun delete(id: String) = Unit
    }

    private val pages = listOf(Page("1", "Home", DefaultHomeLayout))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `loaded pages are shown`() = runTest {
        val state = HomeViewModel(FakeRepository(flowOf(pages))).uiState.first { it != HomeUiState.Loading }
        assertEquals(HomeUiState.Ready(pages), state)
    }

    @Test
    fun `unreadable pages give a failed state instead of a crash`() = runTest {
        val repository = FakeRepository(flow { throw IllegalStateException("bad database") })
        val state = HomeViewModel(repository).uiState.first { it != HomeUiState.Loading }
        assertEquals(HomeUiState.LoadFailed, state)
    }

    @Test
    fun `failed save is reported`() = runTest {
        val viewModel = HomeViewModel(FakeRepository(flowOf(pages)))
        viewModel.addPage("New")
        viewModel.saveFailures.first()
    }

    @Test
    fun `names are trimmed and shortened, and blank names ignored`() = runTest {
        val repository = FakeRepository(flowOf(pages))
        val viewModel = HomeViewModel(repository)
        viewModel.renamePage("1", "  Music ")
        viewModel.renamePage("1", "   ")
        viewModel.renamePage("1", "x".repeat(100))
        assertEquals(listOf("Music", "x".repeat(MAX_PAGE_NAME_LENGTH)), repository.renames)
    }
}
