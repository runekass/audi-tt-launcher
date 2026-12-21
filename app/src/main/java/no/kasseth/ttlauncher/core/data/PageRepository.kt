package no.kasseth.ttlauncher.core.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import no.kasseth.ttlauncher.core.model.DefaultGrid
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetInstance

interface PageRepository {
    /** The profile's pages in display order. Never emits an empty list for a profile that exists. */
    fun pages(profileId: String): Flow<List<Page>>
    suspend fun add(profileId: String, name: String, widgets: List<WidgetInstance> = emptyList())
    suspend fun rename(id: String, name: String)
    suspend fun move(id: String, offset: Int)
    suspend fun delete(id: String)
    suspend fun saveLayout(pageId: String, layout: PageLayout)
}

class RoomPageRepository(
    private val dao: PageDao,
    private val firstPageName: () -> String,
) : PageRepository {

    override fun pages(profileId: String): Flow<List<Page>> = flow {
        val first = newPage(profileId, firstPageName())
        val widgets = DefaultHomeLayout.widgets.map { it.copy(id = newId()).toEntity(first.id) }
        dao.insertIfEmpty(first, widgets)
        emitAll(dao.observePages(profileId).map { pages -> pages.map { it.toPage() } })
    }

    override suspend fun add(profileId: String, name: String, widgets: List<WidgetInstance>) {
        val page = newPage(profileId, name)
        dao.append(page, widgets.map { it.toEntity(page.id) })
    }

    override suspend fun rename(id: String, name: String) = dao.rename(id, name)
    override suspend fun move(id: String, offset: Int) = dao.move(id, offset)
    override suspend fun delete(id: String) = dao.deleteUnlessLast(id)
    override suspend fun saveLayout(pageId: String, layout: PageLayout) =
        dao.replaceWidgets(pageId, layout.widgets.map { it.toEntity(pageId) })

    private fun newPage(profileId: String, name: String) = PageEntity(
        newId(), profileId, name, position = 0, gridColumns = DefaultGrid.columns, gridRows = DefaultGrid.rows,
    )

    private fun newId() = UUID.randomUUID().toString()
}
