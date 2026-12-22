package no.kasseth.ttlauncher.feature.radio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.Tile

/** Every station, favourites first. A tap plays a station; the star adds or removes a favourite. */
@Composable
fun RadioScreen(
    radio: RadioHandle,
    onPlay: (RadioStation) -> Unit,
    onSetFavorite: (RadioStation, Boolean) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val state = radio.state
    val favorites = state.favorites.mapNotNull { id -> state.stations.find { it.id == id } }
    val others = state.stations - favorites.toSet()
    val playingId = state.station?.id.takeIf { state.status != RadioStatus.STOPPED }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    statusText(state.status) ?: stringResource(R.string.radio_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    listOfNotNull(state.station?.name, state.nowPlaying?.oneLine).joinToString(" · ")
                        .ifEmpty { stringResource(R.string.radio_choose) },
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Controls(radio, allButtons = true, size = 72.dp)
            LauncherButton(stringResource(R.string.apps_close), onClose)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 300.dp),
            modifier = Modifier.weight(1f).fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (favorites.isNotEmpty()) {
                header(R.string.radio_favorites, hint = R.string.radio_favorites_hint)
                items(favorites, key = { "favorite-${it.id}" }) { station ->
                    StationTile(station, playing = station.id == playingId, favorite = true, onPlay, onSetFavorite)
                }
                header(R.string.radio_all_stations)
            }
            items(others, key = { it.id }) { station ->
                StationTile(station, playing = station.id == playingId, favorite = false, onPlay, onSetFavorite)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.header(title: Int, hint: Int? = null) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "header-$title") {
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            if (hint != null) {
                Text(
                    stringResource(hint),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StationTile(
    station: RadioStation,
    playing: Boolean,
    favorite: Boolean,
    onPlay: (RadioStation) -> Unit,
    onSetFavorite: (RadioStation, Boolean) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(
            onClick = { onPlay(station) },
            modifier = Modifier.weight(1f).height(88.dp).semantics { selected = playing },
            highlighted = playing,
        ) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    station.name,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        RoundButton(
            if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
            stringResource(
                if (favorite) R.string.radio_favorite_remove else R.string.radio_favorite_add,
                station.name,
            ),
            size = 88.dp,
            onClick = { onSetFavorite(station, !favorite) },
        )
    }
}
