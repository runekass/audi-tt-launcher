package no.kasseth.ttlauncher.feature.radio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.NowPlaying
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.Tile

private val Gap = 12.dp
private val StepButton = 80.dp
private val CurrentLogo = 200.dp
private val NeighbourLogo = 96.dp
private val Picture = 112.dp
private val FavouriteHeight = 96.dp

/**
 * The radio, laid out like the MBUX radio: sources at the top, the station with its neighbours and what is on,
 * numbered favourites, and All stations, Play or Stop, and Close at the bottom.
 * All stations shows every station, where favourites are chosen.
 */
@Composable
fun RadioScreen(
    radio: RadioHandle,
    onPlay: (RadioStation) -> Unit,
    onSetFavorite: (RadioStation, Boolean) -> Unit,
    onClose: () -> Unit,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (showAll) showAll = false else onClose() }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        if (showAll) {
            StationList(radio.state, onPlay, onSetFavorite, Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                LauncherButton(stringResource(R.string.radio_back), { showAll = false }, Modifier.weight(1f))
                PlayOrStop(radio, Modifier.weight(1f))
                LauncherButton(stringResource(R.string.apps_close), onClose, Modifier.weight(1f))
            }
        } else {
            Sources()
            NowOn(radio, onPlay, Modifier.weight(1f))
            Favourites(radio.state, onPlay)
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                LauncherButton(stringResource(R.string.radio_all_stations), { showAll = true }, Modifier.weight(1f))
                PlayOrStop(radio, Modifier.weight(1f))
                LauncherButton(stringResource(R.string.apps_close), onClose, Modifier.weight(1f))
            }
        }
    }
}

/** Only internet radio for now; DAB, Bluetooth and Spotify are to come. */
@Composable
private fun Sources() {
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        LauncherButton(stringResource(R.string.radio_title), onClick = {}, chosen = true)
    }
}

@Composable
private fun PlayOrStop(radio: RadioHandle, modifier: Modifier) {
    val playing = radio.state.status != RadioStatus.STOPPED
    LauncherButton(
        stringResource(if (playing) R.string.radio_stop else R.string.radio_play),
        radio.onPlayOrStop,
        modifier,
    )
}

/** Previous and Next, the station between its neighbours in the queue, and what is on. */
@Composable
private fun NowOn(radio: RadioHandle, onPlay: (RadioStation) -> Unit, modifier: Modifier) {
    val state = radio.state
    val station = state.station
    // The carousel always runs through every station; the favourites have their own row below.
    val all = state.stations
    val index = all.indexOfFirst { it.id == station?.id }
    // With two stations, the other one is shown once, as the next.
    fun neighbour(offset: Int) = when {
        index < 0 || all.size < 2 || (all.size == 2 && offset < 0) -> null
        else -> all[Math.floorMod(index + offset, all.size)]
    }
    // The arrows move the carousel, so they play the neighbour shown. With no station yet, they start one.
    fun step(offset: Int) = neighbour(offset)?.let(onPlay) ?: if (offset < 0) radio.onPrevious() else radio.onNext()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
            RoundButton(R.drawable.ic_radio_previous, stringResource(R.string.radio_previous), StepButton) { step(-1) }
            RoundButton(R.drawable.ic_radio_next, stringResource(R.string.radio_next), StepButton) { step(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
            Neighbour(neighbour(-1), onPlay)
            Tile(Modifier.size(CurrentLogo)) {
                if (station != null) StationLogo(station, Modifier.fillMaxSize().padding(20.dp))
            }
            Neighbour(neighbour(1), onPlay)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            statusText(state.status)?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }
            Text(
                station?.name ?: stringResource(R.string.radio_choose),
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = LocalSkin.current.font,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            state.nowPlaying?.let { Programme(it) }
        }
    }
}

/** A dimmed logo beside the current station; a tap plays it. Keeps its space when there is none. */
@Composable
private fun Neighbour(station: RadioStation?, onPlay: (RadioStation) -> Unit) {
    if (station == null) {
        Spacer(Modifier.width(NeighbourLogo))
        return
    }
    Tile(
        onClick = { onPlay(station) },
        modifier = Modifier.size(NeighbourLogo).alpha(0.6f)
            .clearAndSetSemantics { contentDescription = station.name },
    ) {
        StationLogo(station, Modifier.fillMaxSize().padding(12.dp))
    }
}

@Composable
private fun Programme(now: NowPlaying) {
    Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            now.programme?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            now.title?.let {
                Text(it, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            now.artist?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        now.imageUrl?.let {
            AsyncImage(
                model = it,
                contentDescription = stringResource(R.string.radio_programme_picture),
                modifier = Modifier.size(Picture).clip(LocalSkin.current.shape),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** The favourites, numbered like preset buttons. */
@Composable
private fun Favourites(state: RadioUiState, onPlay: (RadioStation) -> Unit) {
    val favorites = state.favorites.mapNotNull { id -> state.stations.find { it.id == id } }
    val playingId = state.station?.id.takeIf { state.status != RadioStatus.STOPPED }
    if (favorites.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(FavouriteHeight), contentAlignment = Alignment.CenterStart) {
            Text(
                stringResource(R.string.radio_no_favorites),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyRow(Modifier.fillMaxWidth().height(FavouriteHeight), horizontalArrangement = Arrangement.spacedBy(Gap)) {
        itemsIndexed(favorites, key = { _, it -> it.id }) { i, station ->
            val description = stringResource(R.string.radio_favorite_number, i + 1, station.name)
            Tile(
                onClick = { onPlay(station) },
                modifier = Modifier.width(176.dp).fillMaxHeight()
                    .clearAndSetSemantics {
                        contentDescription = description
                        selected = station.id == playingId
                    },
                highlighted = station.id == playingId,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(Gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", style = MaterialTheme.typography.headlineMedium)
                    StationLogo(station, Modifier.size(72.dp))
                }
            }
        }
    }
}

/** Every station, favourites first. A tap plays a station; the star adds or removes a favourite. */
@Composable
private fun StationList(
    state: RadioUiState,
    onPlay: (RadioStation) -> Unit,
    onSetFavorite: (RadioStation, Boolean) -> Unit,
    modifier: Modifier,
) {
    val favorites = state.favorites.mapNotNull { id -> state.stations.find { it.id == id } }
    val others = state.stations - favorites.toSet()
    val playingId = state.station?.id.takeIf { state.status != RadioStatus.STOPPED }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 300.dp),
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalArrangement = Arrangement.spacedBy(Gap),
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

private fun LazyGridScope.header(title: Int, hint: Int? = null) {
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
            Row(
                Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StationLogo(station, Modifier.size(64.dp))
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
