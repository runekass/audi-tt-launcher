package no.kasseth.ttlauncher.feature.radio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.NowPlaying
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.feature.podcast.PodcastHandle
import no.kasseth.ttlauncher.feature.podcast.PodcastPane
import no.kasseth.ttlauncher.feature.podcast.PodcastSettings
import no.kasseth.ttlauncher.feature.podcast.PodcastTools
import no.kasseth.ttlauncher.feature.podcast.SeasonPicker
import no.kasseth.ttlauncher.feature.podcast.ShowSearch
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarHeight
import no.kasseth.ttlauncher.ui.theme.BarIconButton
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.ListRow
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.TabTitle

private val Gap = 12.dp
private val StepButton = 72.dp
private val FavouriteWidth = 200.dp
private val ToolWidth = 120.dp

/** How long a short message, such as "added to favourites", stays. */
private val MessageTime = 2.5.seconds

/** The sources at the top of the radio screen. Names are saved while the screen is open. */
private enum class Source { RADIO, PODCASTS }

/** What Podcasts shows in place of the episodes: the months or seasons, or a search of the show's episodes. */
private enum class PodcastPanel { EPISODES, SEASONS, FIND }

/**
 * The radio, laid out like the MBUX radio: Home and the sources at the top, Previous and Next beside a
 * carousel of every station with what is on above it, a bar of numbered favourites, and a tool bar.
 * A long press on the station in the middle adds it to the favourites or removes it. Settings lists the
 * favourites, where they can be removed. The Podcasts source has the same bars, with episodes in the middle.
 * [onPlayOrStopStation] is the radio's own Play and Stop, which starts a station even while an episode is loaded.
 */
@Composable
fun RadioScreen(
    radio: RadioHandle,
    podcast: PodcastHandle,
    onPlay: (RadioStation) -> Unit,
    onPlayOrStopStation: () -> Unit,
    onSetFavorite: (RadioStation, Boolean) -> Unit,
    onMoveFavorite: (RadioStation, Int) -> Unit,
    onClose: () -> Unit,
    /** The launcher's dock, along the bottom, below the radio's own bars. */
    dock: @Composable () -> Unit = {},
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // Opens on what is loaded in the player.
    var source by rememberSaveable { mutableStateOf(if (radio.state.episode != null) Source.PODCASTS else Source.RADIO) }
    var panel by rememberSaveable { mutableStateOf(PodcastPanel.EPISODES) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            delay(MessageTime)
            message = null
        }
    }
    fun closePanel() {
        if (panel == PodcastPanel.FIND) podcast.onClearShowSearch()
        panel = PodcastPanel.EPISODES
    }
    BackHandler {
        when {
            showSettings -> showSettings = false
            panel != PodcastPanel.EPISODES -> closePanel()
            else -> onClose()
        }
    }
    val resources = LocalResources.current
    val state = radio.state

    fun toggleFavorite(station: RadioStation) {
        val favorite = station.id in state.favorites
        onSetFavorite(station, !favorite)
        message = resources.getString(
            if (favorite) R.string.radio_favorite_removed else R.string.radio_favorite_added,
            station.name,
        )
    }

    fun toggleFollow(show: PodcastShow) {
        val following = podcast.state.follows(show)
        podcast.onSetFollowed(show, !following)
        message = resources.getString(
            if (following) R.string.podcast_unfollowed else R.string.podcast_followed,
            show.title,
        )
    }

    val flatDock = LocalSkin.current.dock.color != null
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = if (flatDock) 0.dp else 8.dp)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = Gap),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            Box(Modifier.fillMaxWidth().height(BarHeight)) {
                HomeButton(onClose, Modifier.align(Alignment.CenterStart))
                val inPanel = source == Source.PODCASTS && panel != PodcastPanel.EPISODES
                if (inPanel && !showSettings) {
                    TabTitle(podcast.state.show?.title.orEmpty(), Modifier.align(Alignment.Center))
                } else if (showSettings) {
                    TabTitle(
                        stringResource(if (source == Source.PODCASTS) R.string.podcast_settings else R.string.radio_settings),
                        Modifier.align(Alignment.Center),
                    )
                } else {
                    // DAB, Bluetooth and Spotify are to come.
                    Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        TabTitle(
                            stringResource(R.string.radio_title),
                            selected = source == Source.RADIO,
                            onClick = { source = Source.RADIO },
                        )
                        TabTitle(
                            stringResource(R.string.podcast_title),
                            selected = source == Source.PODCASTS,
                            onClick = { source = Source.PODCASTS },
                        )
                    }
                }
            }
            if (showSettings && source == Source.PODCASTS) {
                Box(Modifier.weight(1f)) {
                    PodcastSettings(
                        podcast,
                        onToggle = ::toggleFollow,
                        onOpen = { show ->
                            podcast.onChoose(show)
                            podcast.onClearSearch()
                            showSettings = false
                        },
                        // Plays it and goes back to Podcasts, with its show's episodes listed.
                        onPlayFound = { episode ->
                            podcast.onPlay(episode)
                            podcast.onChoose(PodcastShow(episode.showId, episode.showTitle))
                            podcast.onClearSearch()
                            showSettings = false
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    message?.let { Message(it, Modifier.align(Alignment.BottomCenter)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Bar {
                        BarSegment(onClick = { showSettings = false }, modifier = Modifier.width(ToolWidth * 2)) {
                            Text(stringResource(R.string.podcast_back), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            } else if (source == Source.PODCASTS && panel != PodcastPanel.EPISODES) {
                if (panel == PodcastPanel.SEASONS) {
                    SeasonPicker(podcast, onDone = ::closePanel, modifier = Modifier.weight(1f).fillMaxWidth())
                } else {
                    ShowSearch(
                        podcast,
                        onPlayFound = { episode ->
                            podcast.onPlay(episode)
                            closePanel()
                        },
                        onClose = ::closePanel,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Bar {
                        BarSegment(onClick = ::closePanel, modifier = Modifier.width(ToolWidth * 2)) {
                            Text(stringResource(R.string.podcast_back), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            } else if (source == Source.PODCASTS) {
                PodcastPane(podcast, onOpenSeasons = { panel = PodcastPanel.SEASONS }, modifier = Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Bar {
                        PodcastTools(podcast)
                        BarDivider()
                        BarIconButton(
                            R.drawable.ic_search,
                            stringResource(R.string.podcast_find),
                            { panel = PodcastPanel.FIND },
                            enabled = podcast.state.show != null,
                            width = ToolWidth,
                        )
                        BarDivider()
                        BarIconButton(
                            R.drawable.ic_settings,
                            stringResource(R.string.podcast_settings),
                            { showSettings = true },
                            width = ToolWidth,
                        )
                    }
                }
            } else if (showSettings) {
                FavouriteSettings(state, onRemove = ::toggleFavorite, onMove = onMoveFavorite, modifier = Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Bar {
                        BarSegment(onClick = { showSettings = false }, modifier = Modifier.width(ToolWidth * 2)) {
                            Text(stringResource(R.string.radio_back), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            } else {
                Box(Modifier.weight(1f)) {
                    NowOn(radio, onPlay, ::toggleFavorite, Modifier.fillMaxSize())
                    message?.let { Message(it, Modifier.align(Alignment.BottomCenter)) }
                }
                Favourites(state, onPlay)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Bar {
                        val playing = state.stationStatus != RadioStatus.STOPPED
                        BarIconButton(
                            if (playing) R.drawable.ic_radio_stop else R.drawable.ic_radio_play,
                            stringResource(if (playing) R.string.radio_stop else R.string.radio_play),
                            onPlayOrStopStation,
                            width = ToolWidth,
                        )
                        BarDivider()
                        BarIconButton(
                            R.drawable.ic_settings,
                            stringResource(R.string.radio_settings),
                            { showSettings = true },
                            width = ToolWidth,
                        )
                    }
                }
            }
        }
        dock()
    }
}

/** The tab in the top left corner, like MBUX's, that goes back to the home screen. */
@Composable
private fun Message(text: String, modifier: Modifier) {
    Text(
        text,
        modifier = modifier
            .background(MaterialTheme.colorScheme.inverseSurface, LocalSkin.current.shape)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.inverseOnSurface,
    )
}

/** Previous and Next, the carousel of every station, and what is on above it. */
@Composable
private fun NowOn(
    radio: RadioHandle,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    modifier: Modifier,
) {
    val state = radio.state
    val station = state.station
    // The carousel always runs through every station; the favourites have their own bar below.
    val all = state.stations
    val index = all.indexOfFirst { it.id == station?.id }
    // With two stations, the other one is shown once, as the next.
    fun neighbour(offset: Int) = when {
        index < 0 || all.size < 2 || (all.size == 2 && offset < 0) -> null
        else -> all[Math.floorMod(index + offset, all.size)]
    }
    // The arrows move the carousel, so they play the neighbour shown. With no station yet, they start one.
    fun step(offset: Int) = neighbour(offset)?.let(onPlay) ?: if (offset < 0) radio.onPrevious() else radio.onNext()
    val addLabel = stringResource(R.string.radio_favorite_add, station?.name.orEmpty())
    val removeLabel = stringResource(R.string.radio_favorite_remove, station?.name.orEmpty())

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.padding(top = 96.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            RoundButton(R.drawable.ic_radio_previous, stringResource(R.string.radio_previous), StepButton) { step(-1) }
            RoundButton(R.drawable.ic_radio_next, stringResource(R.string.radio_next), StepButton) { step(1) }
        }
        RadioCarousel(
            stations = all,
            current = station,
            onPlay = onPlay,
            onLongPress = onToggleFavorite,
            longPressLabel = { if (it.id in state.favorites) removeLabel else addLabel },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            // Above the logos on the right, which are dimmed behind it, like the MBUX radio.
            Column(
                Modifier.align(Alignment.TopEnd).fillMaxWidth(0.62f)
                    .background(
                        // The screen's own top colour, so the box dims the logos without darkening the screen.
                        Brush.verticalGradient(
                            0f to LocalSkin.current.screenColors.first().copy(alpha = 0.55f),
                            0.75f to LocalSkin.current.screenColors.first().copy(alpha = 0.35f),
                            1f to Color.Transparent,
                        ),
                    )
                    .padding(start = 16.dp, end = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                statusText(state.stationStatus)?.let {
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
}

/** Programme, then song and artist; the song may take two lines. */
@Composable
private fun Programme(now: NowPlaying) {
    now.programme?.let {
        Text(
            it,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    now.title?.let {
        Text(it, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    now.artist?.let {
        Text(
            it,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The favourites in one bar, numbered like preset buttons. The one playing is in the accent colour. */
@Composable
private fun Favourites(state: RadioUiState, onPlay: (RadioStation) -> Unit) {
    val favorites = state.favorites.mapNotNull { id -> state.stations.find { it.id == id } }
    val playingId = state.station?.id.takeIf { state.stationStatus != RadioStatus.STOPPED }
    Bar(Modifier.fillMaxWidth()) {
        if (favorites.isEmpty()) {
            Text(
                stringResource(R.string.radio_no_favorites),
                modifier = Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Bar
        }
        LazyRow(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(favorites, key = { _, it -> it.id }) { i, station ->
                val playing = station.id == playingId
                val description = stringResource(R.string.radio_favorite_number, i + 1, station.name)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i > 0) BarDivider()
                    BarSegment(
                        onClick = { onPlay(station) },
                        modifier = Modifier.width(FavouriteWidth).semantics(mergeDescendants = true) {
                            contentDescription = description
                            selected = playing
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${i + 1}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                station.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = if (playing) FontWeight.SemiBold else null,
                                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // The last favourite is closed off too, so it does not run into the empty bar.
                    if (i == favorites.lastIndex) BarDivider()
                }
            }
        }
    }
}

/**
 * The favourites in order, each with buttons that move it up or down and one that removes it. Buttons
 * rather than dragging, which is hard to hit in a moving car.
 */
@Composable
private fun FavouriteSettings(
    state: RadioUiState,
    onRemove: (RadioStation) -> Unit,
    onMove: (RadioStation, Int) -> Unit,
    modifier: Modifier,
) {
    val favorites = state.favorites.mapNotNull { id -> state.stations.find { it.id == id } }
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        item {
            Column {
                Text(stringResource(R.string.radio_favorites), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(if (favorites.isEmpty()) R.string.radio_no_favorites else R.string.radio_favorites_hint),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsIndexed(favorites, key = { _, it -> it.id }) { i, station ->
            ListRow(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.weight(1f).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(station.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BarDivider()
                BarIconButton(
                    R.drawable.ic_arrow_up,
                    stringResource(R.string.radio_favorite_up, station.name),
                    onClick = { onMove(station, -1) },
                    enabled = i > 0,
                    width = ToolWidth,
                )
                BarDivider()
                BarIconButton(
                    R.drawable.ic_arrow_down,
                    stringResource(R.string.radio_favorite_down, station.name),
                    onClick = { onMove(station, 1) },
                    enabled = i < favorites.lastIndex,
                    width = ToolWidth,
                )
                BarDivider()
                BarIconButton(
                    R.drawable.ic_close,
                    stringResource(R.string.radio_favorite_remove, station.name),
                    onClick = { onRemove(station) },
                    width = ToolWidth,
                )
            }
        }
    }
}
