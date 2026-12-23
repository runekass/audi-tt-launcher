package no.kasseth.ttlauncher.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.ZonedDateTime
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.DestinationConfig
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.LayoutTemplate
import no.kasseth.ttlauncher.core.model.hasMap
import no.kasseth.ttlauncher.core.model.WidgetConfig
import no.kasseth.ttlauncher.core.model.WidgetType
import no.kasseth.ttlauncher.feature.apps.AppPicker
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.feature.maps.DestinationEditor
import no.kasseth.ttlauncher.feature.maps.rememberLocationRequest
import no.kasseth.ttlauncher.feature.widgets.widgetName

private enum class Panel { GRID, ADD, APP_FOR_NEW, APP_FOR_SELECTED, PLACE_FOR_NEW, PLACE_FOR_SELECTED, TEMPLATE, DISCARD }

@Composable
fun EditorScreen(
    editor: LayoutEditor,
    apps: List<InstalledApp>?,
    now: ZonedDateTime,
    onSelect: (String) -> Unit,
    onPlace: (String, GridRect) -> Unit,
    onAdd: (WidgetType, WidgetConfig?) -> Unit,
    onConfigure: (String, WidgetConfig) -> Unit,
    onTemplate: (LayoutTemplate) -> Unit,
    onRemove: (String) -> Unit,
    onUndo: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    var panel by remember { mutableStateOf(Panel.GRID) }
    val askForLocation = rememberLocationRequest()
    val selected = editor.layout.widgets.find { it.id == editor.selectedId }
    val cancel = { if (editor.hasChanges) panel = Panel.DISCARD else onClose() }

    BackHandler { if (panel == Panel.GRID) cancel() else panel = Panel.GRID }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (panel) {
            Panel.GRID -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        editor.page.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected?.type == WidgetType.APP_SHORTCUT) {
                        LauncherButton(stringResource(R.string.app_choose), { panel = Panel.APP_FOR_SELECTED })
                    }
                    if (selected?.type == WidgetType.DESTINATION) {
                        LauncherButton(stringResource(R.string.destination_set), { panel = Panel.PLACE_FOR_SELECTED })
                    }
                    LauncherButton(stringResource(R.string.editor_layouts), { panel = Panel.TEMPLATE })
                    LauncherButton(stringResource(R.string.editor_add), { panel = Panel.ADD })
                    LauncherButton(
                        stringResource(R.string.editor_remove),
                        { editor.selectedId?.let(onRemove) },
                        enabled = editor.selectedId != null,
                    )
                    LauncherButton(stringResource(R.string.editor_undo), onUndo, enabled = editor.canUndo)
                    LauncherButton(stringResource(R.string.action_cancel), cancel)
                    LauncherButton(stringResource(R.string.action_save), onSave)
                }
                EditorGrid(
                    layout = editor.layout,
                    selectedId = editor.selectedId,
                    apps = apps,
                    now = now,
                    onSelect = onSelect,
                    onPlace = onPlace,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.editor_hint),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Panel.ADD -> AddWidget(
                editor = editor,
                onAdd = {
                    if (it == WidgetType.APP_SHORTCUT) {
                        panel = Panel.APP_FOR_NEW
                    } else if (it == WidgetType.DESTINATION) {
                        panel = Panel.PLACE_FOR_NEW
                    } else {
                        if (it == WidgetType.MAP || it == WidgetType.SPEED_LIMIT) askForLocation()
                        onAdd(it, null)
                        panel = Panel.GRID
                    }
                },
                onCancel = { panel = Panel.GRID },
            )
            Panel.APP_FOR_NEW -> AppPicker(
                apps = apps,
                onPick = {
                    onAdd(WidgetType.APP_SHORTCUT, it.toConfig())
                    panel = Panel.GRID
                },
                onCancel = { panel = Panel.GRID },
            )
            Panel.APP_FOR_SELECTED -> AppPicker(
                apps = apps,
                onPick = {
                    selected?.let { widget -> onConfigure(widget.id, it.toConfig()) }
                    panel = Panel.GRID
                },
                onCancel = { panel = Panel.GRID },
            )
            Panel.PLACE_FOR_NEW -> DestinationEditor(
                config = null,
                onSave = {
                    onAdd(WidgetType.DESTINATION, it)
                    panel = Panel.GRID
                },
                onCancel = { panel = Panel.GRID },
            )
            Panel.PLACE_FOR_SELECTED -> DestinationEditor(
                config = selected?.config as? DestinationConfig,
                onSave = {
                    selected?.let { widget -> onConfigure(widget.id, it) }
                    panel = Panel.GRID
                },
                onCancel = { panel = Panel.GRID },
            )
            Panel.TEMPLATE -> TemplatePicker(
                onPick = {
                    if (it.hasMap) askForLocation()
                    onTemplate(it)
                    panel = Panel.GRID
                },
                onCancel = { panel = Panel.GRID },
            )
            Panel.DISCARD -> ConfirmPanel(
                question = stringResource(R.string.editor_discard_question),
                confirmLabel = stringResource(R.string.editor_discard),
                cancelLabel = stringResource(R.string.editor_keep_editing),
                onConfirm = onClose,
                onCancel = { panel = Panel.GRID },
            )
        }
    }
}

@Composable
private fun AddWidget(editor: LayoutEditor, onAdd: (WidgetType) -> Unit, onCancel: () -> Unit) {
    // Every widget can shrink to one cell, so there is room for all types or for none.
    val hasRoom = editor.spotFor(WidgetType.CLOCK) != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.editor_add), style = MaterialTheme.typography.headlineMedium)
        LauncherButton(stringResource(R.string.action_cancel), onCancel)
    }
    if (!hasRoom) {
        Text(
            stringResource(R.string.editor_no_room),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    WidgetType.entries.forEach { type ->
        LauncherButton(widgetName(type), { onAdd(type) }, Modifier.fillMaxWidth(), enabled = hasRoom)
    }
}
