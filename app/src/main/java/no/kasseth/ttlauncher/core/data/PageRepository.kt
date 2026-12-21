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

interface PageRepository {
    /** Pages in display order. Never emits an empty list. */
    val pages: Flow<List<Page>>
    suspend fun add(name: String)
    suspend fun rename(id: String, name: String)
    suspend fun move(id: String, offset: Int)
    suspend fun delete(id: String)
    suspend fun saveLayout(pageId: String, layout: PageLayout)
}

class RoomPageRepository(
    private val dao: PageDao,
    private val firstPageName: () -> String,
) : PageRepository {

    override val pages: Flow<List<Page>> = flow {
        val first = newPage(firstPageName())
        val widgets = DefaultHomeLayout.widgets.map { it.copy(id = newId()).toEntity(first.id) }
        dao.insertIfEmpty(first, widgets)
        emitAll(dao.observePages().map { pages -> pages.map { it.toPage() } })
    }

    override suspend fun add(name: String) = dao.append(newPage(name))
    override suspend fun rename(id: String, name: String) = dao.rename(id, name)
    override suspend fun move(id: String, offset: Int) = dao.move(id, offset)
    override suspend fun delete(id: String) = dao.deleteUnlessLast(id)
    override suspend fun saveLayout(pageId: String, layout: PageLayout) =
        dao.replaceWidgets(pageId, layout.widgets.map { it.toEntity(pageId) })

    private fun newPage(name: String) =
        PageEntity(newId(), name, position = 0, gridColumns = DefaultGrid.columns, gridRows = DefaultGrid.rows)

    private fun newId() = UUID.randomUUID().toString()
}
