package no.kasseth.ttlauncher.feature.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.DefaultGrid
import no.kasseth.ttlauncher.core.model.LayoutTemplate
import no.kasseth.ttlauncher.core.model.WidgetType
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.Tile

/** The caller handles Back. */
@Composable
fun TemplatePicker(onPick: (LayoutTemplate) -> Unit, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.template_choose), style = MaterialTheme.typography.headlineMedium)
            LauncherButton(stringResource(R.string.action_cancel), onCancel)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(280.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(LayoutTemplate.entries, key = { it.name }) { template ->
                Tile(onClick = { onPick(template) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Miniature(template, Modifier.fillMaxWidth().height(112.dp))
                        Text(
                            stringResource(template.title),
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                        )
                        Text(
                            stringResource(template.description),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** The template's widgets as labelled outlines. Hidden from screen readers, which get the description. */
@Composable
private fun Miniature(template: LayoutTemplate, modifier: Modifier) {
    val gap = 4.dp
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        val columnStep = (maxWidth + gap) / DefaultGrid.columns
        val rowStep = (maxHeight + gap) / DefaultGrid.rows
        template.slots.forEach { slot ->
            Box(
                Modifier
                    .offset(columnStep * slot.rect.col, rowStep * slot.rect.row)
                    .size(columnStep * slot.rect.colSpan - gap, rowStep * slot.rect.rowSpan - gap)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(slot.type.shortName),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private val WidgetType.shortName
    get() = when (this) {
        WidgetType.CLOCK -> R.string.widget_clock
        WidgetType.RADIO -> R.string.radio_short
        WidgetType.APP_SHORTCUT -> R.string.template_app
        WidgetType.MAP -> R.string.widget_map
        WidgetType.DESTINATION -> R.string.widget_destination
        WidgetType.SPEED_LIMIT -> R.string.speed_short
    }

val LayoutTemplate.title: Int
    get() = when (this) {
        LayoutTemplate.CLASSIC -> R.string.template_classic
        LayoutTemplate.WIDE -> R.string.template_wide
        LayoutTemplate.RADIO -> R.string.template_radio
        LayoutTemplate.NAVIGATION -> R.string.template_navigation
        LayoutTemplate.ENTERTAINMENT -> R.string.template_entertainment
        LayoutTemplate.EMPTY -> R.string.template_empty
    }

/** Whether [title] says what the page is for, and so suits as its name. */
val LayoutTemplate.namesPage: Boolean
    get() = this in setOf(LayoutTemplate.RADIO, LayoutTemplate.NAVIGATION, LayoutTemplate.ENTERTAINMENT)

private val LayoutTemplate.description
    get() = when (this) {
        LayoutTemplate.CLASSIC -> R.string.template_classic_description
        LayoutTemplate.WIDE -> R.string.template_wide_description
        LayoutTemplate.RADIO -> R.string.template_radio_description
        LayoutTemplate.NAVIGATION -> R.string.template_navigation_description
        LayoutTemplate.ENTERTAINMENT -> R.string.template_entertainment_description
        LayoutTemplate.EMPTY -> R.string.template_empty_description
    }
