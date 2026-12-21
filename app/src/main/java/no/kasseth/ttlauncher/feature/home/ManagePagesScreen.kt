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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.Page

@Composable
fun ManagePagesScreen(
    pages: List<Page>,
    onAdd: (name: String) -> Unit,
    onRename: (id: String, name: String) -> Unit,
    onMove: (id: String, offset: Int) -> Unit,
    onDelete: (id: String) -> Unit,
    onDone: () -> Unit,
) {
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val renaming = pages.find { it.id == renamingId }
    val deleting = pages.find { it.id == deletingId }

    BackHandler {
        when {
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
            renaming != null -> RenamePage(
                page = renaming,
                onSave = {
                    onRename(renaming.id, it)
                    renamingId = null
                },
                onCancel = { renamingId = null },
            )
            deleting != null -> ConfirmDelete(
                page = deleting,
                onDelete = {
                    onDelete(deleting.id)
                    deletingId = null
                },
                onCancel = { deletingId = null },
            )
            else -> PageList(
                pages = pages,
                onAdd = onAdd,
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
    onAdd: (String) -> Unit,
    onRename: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onDone: () -> Unit,
) {
    val newPageName = stringResource(R.string.page_default_name, pages.size + 1)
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
        LauncherButton(stringResource(R.string.pages_add), { onAdd(newPageName) })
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

/** Kept at the top of the screen, so the keyboard does not cover it. */
@Composable
private fun RenamePage(page: Page, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable(page.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(page.name, selection = TextRange(0, page.name.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val valid = name.text.isNotBlank()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { if (it.text.length <= MAX_PAGE_NAME_LENGTH) name = it },
            modifier = Modifier.weight(1f).focusRequester(focus),
            label = { Text(stringResource(R.string.page_name_label)) },
            textStyle = MaterialTheme.typography.titleLarge,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { if (valid) onSave(name.text) }),
        )
        LauncherButton(stringResource(R.string.action_cancel), onCancel)
        LauncherButton(stringResource(R.string.action_save), { onSave(name.text) }, enabled = valid)
    }
}

@Composable
private fun ConfirmDelete(page: Page, onDelete: () -> Unit, onCancel: () -> Unit) {
    Text(
        stringResource(R.string.page_delete_question, page.name),
        style = MaterialTheme.typography.headlineMedium,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LauncherButton(stringResource(R.string.action_cancel), onCancel)
        LauncherButton(stringResource(R.string.page_delete), onDelete)
    }
}
