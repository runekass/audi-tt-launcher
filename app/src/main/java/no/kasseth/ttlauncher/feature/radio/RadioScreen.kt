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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.sp
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.NowPlaying
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.feature.podcast.PodcastHandle
import no.kasseth.ttlauncher.feature.podcast.PodcastStage
import no.kasseth.ttlauncher.feature.podcast.ShowsBar
import no.kasseth.ttlauncher.feature.podcast.PodcastSettings
import no.kasseth.ttlauncher.feature.podcast.SeasonPicker
import no.kasseth.ttlauncher.feature.podcast.ShowSearch
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.CornerGeometry
import no.kasseth.ttlauncher.ui.theme.HomeCorner
import no.kasseth.ttlauncher.ui.theme.MessagesCorner
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarHeight
import no.kasseth.ttlauncher.ui.theme.BarIconButton
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.ListRow
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.TabTitle

private val Gap = 12.dp
private val ToolWidth = 120.dp

/** The row with the sources, and Search and Settings at its right end. */
private val TopRowHeight = 64.dp

/** How long a short message, such as "added to favourites", stays. */
private val MessageTime = 2.5.seconds

/** The sources at the top of the radio screen. Names are saved while the screen is open. */
private enum class Source { RADIO, PODCASTS }

/** What Podcasts shows in place of the episodes: the months or seasons, or a search of the show's episodes. */
private enum class PodcastPanel { EPISODES, SEASONS, FIND }

/**
 * The media screen, laid out after Rune's media picture: the sources at the top with Settings (and, for
 * podcasts, Search) at the right; a curved carousel of every station with the current one large left of the
 * middle and a glass card beside it with what is on; a bar of numbered favourites, five at a time; and the
 * launcher's dock. A tap on the large station starts or stops the radio and a long press adds it to the
 * favourites or removes it. Settings lists the favourites, where they can be moved and removed. Podcasts
 * has the same frame, with the episode's picture and its buttons in the card, and its episodes on the right.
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
    // Read when a favourite or a follow is toggled, not when the screen was first composed: the toggles
    // below are passed on as function references, which Compose keeps between compositions, so a value
    // they captured directly would stay as it was and a long press could only ever add.
    val favorites by rememberUpdatedState(state.favorites)
    val podcastState by rememberUpdatedState(podcast.state)

    fun toggleFavorite(station: RadioStation) {
        val favorite = station.id in favorites
        onSetFavorite(station, !favorite)
        message = resources.getString(
            if (favorite) R.string.radio_favorite_removed else R.string.radio_favorite_added,
            station.name,
        )
    }

    fun toggleFollow(show: PodcastShow) {
        val following = podcastState.follows(show)
        podcast.onSetFollowed(show, !following)
        message = resources.getString(
            if (following) R.string.podcast_unfollowed else R.string.podcast_followed,
            show.title,
        )
    }

    val flatDock = LocalSkin.current.dock.color != null
    val inPanel = source == Source.PODCASTS && panel != PodcastPanel.EPISODES
    Box(Modifier.fillMaxSize()) {
        MediaBackground()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = if (flatDock) 0.dp else 8.dp)) {
            if (!showSettings && !inPanel) {
                // The stage, laid out in the screen's own coordinates after Rune's target picture.
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (source == Source.PODCASTS) {
                        PodcastStage(podcast, onOpenSeasons = { panel = PodcastPanel.SEASONS }, modifier = Modifier.fillMaxSize())
                    } else {
                        NowOn(radio, onPlay, onPlayOrStopStation, ::toggleFavorite, Modifier.fillMaxSize())
                    }
                    Row(Modifier.align(Alignment.TopCenter).offset(y = TabsTop), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // DAB, Bluetooth and Spotify are to come.
                        MediaTab(stringResource(R.string.radio_title), source == Source.RADIO) { source = Source.RADIO }
                        MediaTab(stringResource(R.string.podcast_title), source == Source.PODCASTS) { source = Source.PODCASTS }
                    }
                    Row(
                        // Left of the Messages corner.
                        Modifier.align(Alignment.TopEnd).offset(y = (TabsMiddle - TopButton.value / 2).dp)
                            .padding(end = CornerGeometry.Width.dp + Gap),
                        horizontalArrangement = Arrangement.spacedBy(Gap),
                    ) {
                        if (source == Source.PODCASTS) {
                            RoundButton(
                                R.drawable.ic_search,
                                stringResource(R.string.podcast_find),
                                TopButton,
                                enabled = podcast.state.show != null,
                            ) { panel = PodcastPanel.FIND }
                        }
                        RoundButton(
                            R.drawable.ic_dock_settings,
                            stringResource(if (source == Source.PODCASTS) R.string.podcast_settings else R.string.radio_settings),
                            TopButton,
                        ) { showSettings = true }
                    }
                    Box(
                        Modifier.offset(y = BarTop.dp).fillMaxWidth().height((BarBottom - BarTop).dp).padding(horizontal = 16.dp),
                    ) {
                        if (source == Source.PODCASTS) ShowsBar(podcast) else Favourites(state, onPlay)
                    }
                    message?.let { Message(it, Modifier.align(Alignment.TopCenter).offset(y = MessageTop)) }
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = Gap),
                    verticalArrangement = Arrangement.spacedBy(Gap),
                ) {
                    Box(Modifier.fillMaxWidth().height(TopRowHeight)) {
                        val title = when {
                            !showSettings -> podcast.state.show?.title.orEmpty()
                            source == Source.PODCASTS -> stringResource(R.string.podcast_settings)
                            else -> stringResource(R.string.radio_settings)
                        }
                        TabTitle(title, Modifier.align(Alignment.Center))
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
                        BackBar(stringResource(R.string.podcast_back)) { showSettings = false }
                    } else if (showSettings) {
                        FavouriteSettings(state, onRemove = ::toggleFavorite, onMove = onMoveFavorite, modifier = Modifier.weight(1f))
                        BackBar(stringResource(R.string.radio_back)) { showSettings = false }
                    } else {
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
                        BackBar(stringResource(R.string.podcast_back), ::closePanel)
                    }
                }
            }
            dock()
        }
        // Flush with the screen's top corners, over everything.
        HomeCorner(onClose, Modifier.align(Alignment.TopStart))
        // What Messages opens is not decided yet.
        MessagesCorner(onClick = null, modifier = Modifier.align(Alignment.TopEnd))
    }
}

/** Search and Settings at the top right: as large as every button used while driving. */
private val TopButton = 64.dp

/** The tabs' touch area starts here, so their text is centred at [TabsMiddle] and their line at [TabsLine]. */
private val TabsTop = (TabsMiddle - TabPadding - TabText / 2).dp

private const val TabPadding = 12f
private const val TabText = 28f

/** A short message sits here, just above the bar. */
private val MessageTop = 372.dp

/** The tabs' line is as wide as in Rune's media picture. */
private val TabLine = 100.dp

/** A source at the top of the media screen, with the line under it when chosen. */
@Composable
private fun MediaTab(title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.clip(LocalSkin.current.shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = TabPadding.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            modifier = Modifier.height(TabText.dp),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = TabText.sp),
            color = if (selected) colors.primary else colors.onSurface,
            fontFamily = LocalSkin.current.font,
            maxLines = 1,
        )
        // The line's middle at TabsLine.
        val line = colors.primary
        Box(
            Modifier.padding(top = (TabsLine - TabsMiddle - TabText / 2 - 1f).dp).width(TabLine).height(2.dp)
                .drawBehind {
                    if (!selected) return@drawBehind
                    // A soft glow of about 8 dp round the line, strongest in its middle.
                    val glow = 8.dp.toPx()
                    val radius = size.width / 2 + glow
                    val middle = center
                    scale(1f, (size.height / 2 + glow) / radius, middle) {
                        drawCircle(
                            Brush.radialGradient(0f to line.copy(alpha = 0.35f), 1f to Color.Transparent, center = middle, radius = radius),
                            radius = radius,
                            center = middle,
                        )
                    }
                    // Brightest in the middle, fading towards both ends.
                    drawRect(Brush.horizontalGradient(0f to line.copy(alpha = 0.1f), 0.5f to line, 1f to line.copy(alpha = 0.1f)))
                },
        )
    }
}

/** The bar under a settings panel that goes back. */
@Composable
private fun BackBar(label: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Bar(height = PagedBarHeight) {
            BarSegment(onClick = onBack, modifier = Modifier.width(ToolWidth * 2)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** A short message over the bottom of the screen's middle, such as "added to favourites". */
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

/** The carousel of every station, with what is on in the glass card beside the large one. */
@Composable
private fun NowOn(
    radio: RadioHandle,
    onPlay: (RadioStation) -> Unit,
    onPlayOrStop: () -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    modifier: Modifier,
) {
    val state = radio.state
    val station = state.station
    val playing = state.stationStatus != RadioStatus.STOPPED
    val addLabel = stringResource(R.string.radio_favorite_add, station?.name.orEmpty())
    val removeLabel = stringResource(R.string.radio_favorite_remove, station?.name.orEmpty())
    RadioCarousel(
        // The carousel always runs through every station; the favourites have their own bar below.
        stations = state.stations,
        current = station,
        playing = playing,
        onPlay = onPlay,
        onTapCurrent = onPlayOrStop,
        onLongPress = onToggleFavorite,
        longPressLabel = { if (it.id in state.favorites) removeLabel else addLabel },
        tapLabel = stringResource(if (playing) R.string.radio_stop else R.string.radio_play),
        modifier = modifier,
    ) {
        statusText(state.stationStatus)?.let { CardLine(it, MaterialTheme.colorScheme.primary) }
        CardName(station?.name ?: stringResource(R.string.radio_choose))
        state.nowPlaying?.let { Programme(it) }
    }
}

/** Programme, then song and artist, each on its own line. */
@Composable
private fun Programme(now: NowPlaying) {
    now.programme?.let { CardLine(it, MaterialTheme.colorScheme.onSurfaceVariant) }
    now.title?.let { CardLine(it) }
    now.artist?.let { CardLine(it, MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** The favourites in the paged bar, numbered like preset buttons. The one playing is in the accent colour. */
@Composable
private fun Favourites(state: RadioUiState, onPlay: (RadioStation) -> Unit) {
    val favorites = state.favorites.mapNotNull { id -> state.stations.find { it.id == id } }
    val playingId = state.station?.id.takeIf { state.stationStatus != RadioStatus.STOPPED }
    PagedBar(
        names = favorites.map { it.name },
        chosen = favorites.indexOfFirst { it.id == playingId }.takeIf { it >= 0 },
        onClick = { onPlay(favorites[it]) },
        descriptions = favorites.mapIndexed { i, station -> stringResource(R.string.radio_favorite_number, i + 1, station.name) },
        empty = stringResource(R.string.radio_no_favorites),
        numbered = true,
    )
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
