package no.kasseth.ttlauncher.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.LayoutTemplate
import no.kasseth.ttlauncher.core.model.hasMap
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.feature.editor.TemplatePicker
import no.kasseth.ttlauncher.feature.editor.namesPage
import no.kasseth.ttlauncher.feature.editor.title
import no.kasseth.ttlauncher.feature.maps.rememberLocationRequest

@Composable
fun ManagePagesScreen(
    pages: List<Page>,
    onAdd: (name: String, template: LayoutTemplate) -> Unit,
    onRename: (id: String, name: String) -> Unit,
    onMove: (id: String, offset: Int) -> Unit,
    onDelete: (id: String) -> Unit,
    onDone: () -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val renaming = pages.find { it.id == renamingId }
    val deleting = pages.find { it.id == deletingId }

    BackHandler {
        when {
            adding -> adding = false
            renaming != null -> renamingId = null
            deleting != null -> deletingId = null
            else -> onDone()
        }
    }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            adding -> {
                val numberedName = stringResource(R.string.page_default_name, pages.size + 1)
                val resources = LocalResources.current
                val askForLocation = rememberLocationRequest()
                TemplatePicker(
                    onPick = {
                        if (it.hasMap) askForLocation()
                        onAdd(if (it.namesPage) resources.getString(it.title) else numberedName, it)
                        adding = false
                    },
                    onCancel = { adding = false },
                )
            }
            renaming != null -> NameEditor(
                name = renaming.name,
                label = stringResource(R.string.page_name_label),
                maxLength = MAX_PAGE_NAME_LENGTH,
                onSave = {
                    onRename(renaming.id, it)
                    renamingId = null
                },
                onCancel = { renamingId = null },
            )
            deleting != null -> ConfirmPanel(
                question = stringResource(R.string.page_delete_question, deleting.name),
                confirmLabel = stringResource(R.string.page_delete),
                onConfirm = {
                    onDelete(deleting.id)
                    deletingId = null
                },
                onCancel = { deletingId = null },
            )
            else -> PageList(
                pages = pages,
                onAdd = { adding = true },
                onRename = { renamingId = it },
                onMove = onMove,
                onDelete = { deletingId = it },
                onDone = onDone,
            )
        }
    }
}

@Composable
private fun PageList(
    pages: List<Page>,
    onAdd: () -> Unit,
    onRename: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onDone: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.pages_title),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
        )
        LauncherButton(stringResource(R.string.pages_add), onAdd)
        LauncherButton(stringResource(R.string.pages_done), onDone)
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    page.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LauncherButton(stringResource(R.string.page_move_up), { onMove(page.id, -1) }, enabled = index > 0)
                LauncherButton(
                    stringResource(R.string.page_move_down),
                    { onMove(page.id, 1) },
                    enabled = index < pages.lastIndex,
                )
                LauncherButton(stringResource(R.string.page_rename), { onRename(page.id) })
                LauncherButton(
                    stringResource(R.string.page_delete),
                    { onDelete(page.id) },
                    enabled = pages.size > 1,
                )
            }
        }
    }
}
