package no.kasseth.ttlauncher.feature.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.feature.home.LauncherButton

/** Loads icons. Shows none by default, which keeps previews working. */
val LocalAppIcons = staticCompositionLocalOf<suspend (InstalledApp) -> ImageBitmap?> { { null } }

@Composable
private fun AppIcon(app: InstalledApp?, size: Dp) {
    val load = LocalAppIcons.current
    var icon by remember(app) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(app) { icon = app?.let { load(it) } }
    Box(Modifier.size(size)) {
        // The app's name is always shown next to it, so the icon needs no description.
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

/** [apps] is null while loading. */
@Composable
fun AppShortcutWidget(config: AppShortcutConfig?, apps: List<InstalledApp>?) {
    val app = config?.let { apps?.find(it) }
    val title = app?.label ?: config?.label ?: stringResource(R.string.widget_app_shortcut)
    val note = when {
        config == null -> stringResource(R.string.app_none_chosen)
        apps != null && app == null -> stringResource(R.string.app_not_installed)
        else -> null
    }
    // While loading, the space is kept free so the text does not jump.
    val showIcon = app != null || (config != null && apps == null)
    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
        val wide = maxHeight < 130.dp
        val iconSize = if (maxHeight < 200.dp) 72.dp else 96.dp
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showIcon) AppIcon(app, 56.dp)
                Column { ShortcutText(title, note, TextAlign.Start) }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showIcon) AppIcon(app, iconSize)
                ShortcutText(title, note, TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ShortcutText(title: String, note: String?, align: TextAlign) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        textAlign = align,
        maxLines = if (note == null) 2 else 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (note != null) {
        Text(
            note,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [apps] is null while loading. */
@Composable
fun AppPicker(apps: List<InstalledApp>?, onPick: (InstalledApp) -> Unit, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.app_choose), style = MaterialTheme.typography.headlineMedium)
            LauncherButton(stringResource(R.string.action_cancel), onCancel)
        }
        if (apps.isNullOrEmpty()) {
            Text(
                stringResource(if (apps == null) R.string.apps_loading else R.string.apps_none),
                style = MaterialTheme.typography.titleLarge,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 280.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(apps, key = { it.key }) { app -> AppRow(app) { onPick(app) } }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(80.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(app, 48.dp)
            Text(app.label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
