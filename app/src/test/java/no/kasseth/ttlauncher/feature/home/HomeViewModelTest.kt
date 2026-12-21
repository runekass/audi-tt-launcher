package no.kasseth.ttlauncher.feature.home

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import no.kasseth.ttlauncher.core.data.PageRepository
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.LayoutTemplate
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.feature.apps.AppCatalog
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private class FakeRepository(private val saved: Flow<List<Page>>) : PageRepository {
        val renames = mutableListOf<String>()
        override fun pages(profileId: String) = saved.map { pages -> pages.map { it.copy(name = "$profileId ${it.name}") } }
        val added = mutableListOf<List<WidgetInstance>>()
        override suspend fun add(profileId: String, name: String, widgets: List<WidgetInstance>) {
            if (name == "fail") throw IllegalStateException("disk full")
            added += widgets
        }
        override suspend fun rename(id: String, name: String) { renames += name }
        override suspend fun move(id: String, offset: Int) = Unit
        override suspend fun delete(id: String) = Unit
        var failLayouts = false
        val savedLayouts = mutableListOf<PageLayout>()
        override suspend fun saveLayout(pageId: String, layout: PageLayout) {
            if (failLayouts) throw IllegalStateException("disk full")
            savedLayouts += layout
        }
    }

    private class FakeCatalog(override val apps: Flow<List<InstalledApp>>) : AppCatalog {
        override suspend fun icon(app: InstalledApp): ImageBitmap? = null
    }

    private val activeProfile = MutableStateFlow<String?>("p")

    private fun viewModel(repository: PageRepository, apps: Flow<List<InstalledApp>> = flowOf(emptyList())) =
        HomeViewModel(repository, FakeCatalog(apps), activeProfile)

    private val pages = listOf(Page("1", "Home", DefaultHomeLayout))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `loaded pages are shown`() = runTest {
        val state = viewModel(FakeRepository(flowOf(pages))).uiState.first { it != HomeUiState.Loading }
        assertEquals(HomeUiState.Ready("p", listOf(pages[0].copy(name = "p Home"))), state)
    }

    @Test
    fun `switching profile shows that profile's pages`() = runTest {
        activeProfile.value = null
        val viewModel = viewModel(FakeRepository(flowOf(pages)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertEquals(HomeUiState.Loading, viewModel.uiState.value)
        listOf("p", "q").forEach { profile ->
            activeProfile.value = profile
            runCurrent()
            assertEquals(HomeUiState.Ready(profile, listOf(pages[0].copy(name = "$profile Home"))), viewModel.uiState.value)
        }
    }

    @Test
    fun `unreadable pages give a failed state instead of a crash`() = runTest {
        val repository = FakeRepository(flow { throw IllegalStateException("bad database") })
        val state = viewModel(repository).uiState.first { it != HomeUiState.Loading }
        assertEquals(HomeUiState.LoadFailed, state)
    }

    @Test
    fun `failed save is reported`() = runTest {
        val viewModel = viewModel(FakeRepository(flowOf(pages)))
        viewModel.addPage("fail", LayoutTemplate.EMPTY)
        viewModel.saveFailures.first()
    }

    @Test
    fun `names are trimmed and shortened, and blank names ignored`() = runTest {
        val repository = FakeRepository(flowOf(pages))
        val viewModel = viewModel(repository)
        viewModel.renamePage("1", "  Music ")
        viewModel.renamePage("1", "   ")
        viewModel.renamePage("1", "x".repeat(100))
        assertEquals(listOf("Music", "x".repeat(MAX_PAGE_NAME_LENGTH)), repository.renames)
    }

    @Test
    fun `saving stores the edited layout and ends editing`() = runTest {
        val repository = FakeRepository(flowOf(pages))
        val viewModel = viewModel(repository)
        viewModel.startEditing(pages[0])
        viewModel.edit { remove("default-radio") }
        viewModel.saveEditing()
        assertEquals(listOf("default-clock", "default-shortcut"), repository.savedLayouts.single().widgets.map { it.id })
        assertNull(viewModel.editor.value)
    }

    @Test
    fun `failed save keeps the changes on screen`() = runTest {
        val repository = FakeRepository(flowOf(pages)).apply { failLayouts = true }
        val viewModel = viewModel(repository)
        viewModel.startEditing(pages[0])
        viewModel.edit { remove("default-radio") }
        viewModel.saveEditing()
        viewModel.saveFailures.first()
        assertNotNull(viewModel.editor.value)
    }

    @Test
    fun `discarding saves nothing`() = runTest {
        val repository = FakeRepository(flowOf(pages))
        val viewModel = viewModel(repository)
        viewModel.startEditing(pages[0])
        viewModel.edit { remove("default-radio") }
        viewModel.discardEditing()
        assertNull(viewModel.editor.value)
        assertEquals(emptyList<PageLayout>(), repository.savedLayouts)
    }

    @Test
    fun `new page gets the installed app its template suggests`() = runTest {
        val waze = InstalledApp("com.waze", "com.waze.Main", "Waze")
        val repository = FakeRepository(flowOf(pages))
        val viewModel = viewModel(repository, flowOf(listOf(waze)))
        backgroundScope.launch { viewModel.apps.collect {} }
        viewModel.apps.first { it != null }
        viewModel.addPage("Navigation", LayoutTemplate.NAVIGATION)
        assertEquals(listOf(waze.toConfig()), repository.added.single().mapNotNull { it.config })
    }

    @Test
    fun `template replaces the edited page but keeps its chosen app, and can be undone`() = runTest {
        val viewModel = viewModel(FakeRepository(flowOf(pages)))
        val app = AppShortcutConfig("a", "a.Main", "A")
        viewModel.startEditing(pages[0])
        viewModel.edit { configure("default-shortcut", app) }
        val before = viewModel.editor.value!!.layout
        viewModel.applyTemplate(LayoutTemplate.CLASSIC)
        val after = viewModel.editor.value!!.layout
        assertEquals(LayoutTemplate.CLASSIC.slots.map { it.rect }, after.widgets.map { it.rect })
        assertEquals(listOf(app), after.widgets.mapNotNull { it.config })
        viewModel.edit { undo() }
        assertEquals(before, viewModel.editor.value!!.layout)
    }

    @Test
    fun `failing app list becomes empty instead of a crash`() = runTest {
        val viewModel = viewModel(FakeRepository(flowOf(pages)), flow { throw IllegalStateException("no apps") })
        assertEquals(emptyList<InstalledApp>(), viewModel.apps.first { it != null })
    }
}
