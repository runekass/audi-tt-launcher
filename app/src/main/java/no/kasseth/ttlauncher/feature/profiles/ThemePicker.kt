package no.kasseth.ttlauncher.feature.profiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.ThemeId
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.Accent
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.Tile
import no.kasseth.ttlauncher.ui.theme.look
import no.kasseth.ttlauncher.ui.theme.screenBackground

/** Large enough to hit while driving. */
private val ColourHeight = 72.dp

/**
 * The themes, each shown in its own look and chosen colour, and below them the colours of the theme in use,
 * as large buttons. [accents] holds the colour chosen for each theme. A choice applies at once.
 */
@Composable
fun ThemePicker(
    profileName: String,
    current: ThemeId,
    accents: Map<ThemeId, String>,
    onPick: (ThemeId) -> Unit,
    onPickAccent: (ThemeId, String) -> Unit,
    onDone: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.theme_title, profileName),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LauncherButton(stringResource(R.string.pages_done), onDone)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeId.entries.forEach { theme ->
            LauncherTheme(theme, accents[theme]) {
                ThemeCard(theme, chosen = theme == current, onClick = { onPick(theme) }, Modifier.weight(1f))
            }
        }
    }
    Text(stringResource(R.string.theme_colour), style = MaterialTheme.typography.titleLarge)
    val look = current.look
    val chosen = look.accent(accents[current])
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        look.accents.forEach { accent ->
            ColourButton(accent, accent.key == chosen.key, { onPickAccent(current, accent.key) }, Modifier.weight(1f))
        }
        // Fewer colours do not stretch into wide buttons.
        repeat(MaxColours - look.accents.size) { Box(Modifier.weight(1f)) }
    }
}

/** The most colours any theme has; the buttons have the same width in every theme. */
private val MaxColours = ThemeId.entries.maxOf { it.look.accents.size }

@Composable
private fun ColourButton(accent: Accent, chosen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Tile(onClick, modifier.height(ColourHeight).semantics { selected = chosen }, highlighted = chosen) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(28.dp).background(accent.color, CircleShape))
            Text(
                stringResource(accent.name),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ThemeCard(theme: ThemeId, chosen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val skin = LocalSkin.current
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { selected = chosen },
        shape = skin.shape,
        contentColor = colors.onBackground,
        border = if (chosen) BorderStroke(4.dp, colors.primary) else BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.screenBackground().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Tile(Modifier.fillMaxWidth().height(96.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    // An example of the clock, not the time.
                    Text("10:08", fontSize = 48.sp, fontWeight = skin.clockWeight, fontFamily = skin.font, maxLines = 1)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(20.dp).background(colors.primary, skin.shape))
                Text(stringResource(theme.title), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            }
            Text(
                stringResource(theme.description),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal val ThemeId.title
    get() = when (this) {
        ThemeId.NEUTRAL -> R.string.theme_neutral
        ThemeId.SPORT -> R.string.theme_sport
        ThemeId.ELEGANCE -> R.string.theme_elegance
    }

private val ThemeId.description
    get() = when (this) {
        ThemeId.NEUTRAL -> R.string.theme_neutral_description
        ThemeId.SPORT -> R.string.theme_sport_description
        ThemeId.ELEGANCE -> R.string.theme_elegance_description
    }

@Preview(widthDp = 1024, heightDp = 600)
@Composable
private fun ThemePickerPreview() {
    LauncherTheme(ThemeId.ELEGANCE, "coral") {
        Column(Modifier.fillMaxSize().screenBackground().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemePicker("Rune", ThemeId.ELEGANCE, mapOf(ThemeId.ELEGANCE to "coral"), {}, { _, _ -> }, {})
        }
    }
}
