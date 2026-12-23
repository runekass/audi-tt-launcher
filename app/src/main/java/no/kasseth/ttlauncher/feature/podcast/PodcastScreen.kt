package no.kasseth.ttlauncher.feature.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.ui.theme.BarLabelButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.EpisodeProgress
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.formatDuration
import no.kasseth.ttlauncher.feature.radio.RadioStatus
import no.kasseth.ttlauncher.feature.radio.statusText
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.ListRow
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarIconButton
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.LocalSkin

/** What the podcast part of the radio screen shows and does. */
class PodcastHandle(
    val state: PodcastUiState,
    val onChoose: (PodcastShow) -> Unit,
    val onPlay: (PodcastEpisode) -> Unit,
    val onPlayOrPause: () -> Unit,
    val onSkipBack: () -> Unit,
    val onSkipForward: () -> Unit,
    val onRetry: () -> Unit,
    val onSetFollowed: (PodcastShow, Boolean) -> Unit,
    val onSearch: (String) -> Unit,
    val onClearSearch: () -> Unit,
    val onLoadOlder: () -> Unit,
    val onLoadSeasons: () -> Unit,
    val onChooseSeason: (Season?) -> Unit,
    val onSearchShow: (String) -> Unit,
    val onClearShowSearch: () -> Unit,
    val onLoadCategories: () -> Unit,
    val onOpenCategory: (NrkCategory) -> Unit,
    val onCloseCategory: () -> Unit,
)

private val Gap = 12.dp
private val ToolWidth = 120.dp
private val ShowWidth = 220.dp
private val EpisodeHeight = 72.dp
private val SeasonHeight = 56.dp
private const val ChoiceColumns = 4
private const val NamedColumns = 2
private const val CategoryColumns = 3

/**
 * The episode playing, or loaded, on the left with its picture and how far it has got; the chosen show's
 * newest episodes on the right; the shows in a bar below, like the radio's favourites.
 */
@Composable
fun PodcastPane(podcast: PodcastHandle, onOpenSeasons: () -> Unit, modifier: Modifier = Modifier) {
    val state = podcast.state
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Playing(state, Modifier.weight(0.4f).fillMaxHeight())
            Column(Modifier.weight(0.6f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.show != null) SeasonButton(state.season, onOpenSeasons)
                Episodes(podcast, Modifier.weight(1f).fillMaxWidth())
            }
        }
        Shows(podcast)
    }
}

/** Back 15 seconds, Play or Pause, Forward 30 seconds; for the radio screen's tool bar. */
@Composable
fun PodcastTools(podcast: PodcastHandle) {
    val loaded = podcast.state.playing != null
    val playing = podcast.state.status != RadioStatus.STOPPED
    BarIconButton(
        R.drawable.ic_skip_back,
        stringResource(R.string.podcast_skip_back),
        podcast.onSkipBack,
        enabled = loaded,
        width = ToolWidth,
    )
    BarDivider()
    BarIconButton(
        if (playing) R.drawable.ic_pause else R.drawable.ic_radio_play,
        stringResource(if (playing) R.string.podcast_pause else R.string.radio_play),
        podcast.onPlayOrPause,
        enabled = loaded,
        width = ToolWidth,
    )
    BarDivider()
    BarIconButton(
        R.drawable.ic_skip_forward,
        stringResource(R.string.podcast_skip_forward),
        podcast.onSkipForward,
        enabled = loaded,
        width = ToolWidth,
    )
}

@Composable
private fun Playing(state: PodcastUiState, modifier: Modifier) {
    val episode = state.playing
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val skin = LocalSkin.current
        // The theme's tile with a podcast sign, until an episode's picture is there to cover it.
        Box(
            Modifier.weight(1f, fill = false).aspectRatio(1f).clip(skin.shape)
                .background(skin.tile, skin.shape)
                .border(skin.barBorder, skin.shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_podcast),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(0.4f),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            )
            AsyncImage(
                model = episode?.imageUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        if (episode == null) {
            Text(
                stringResource(R.string.podcast_choose),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = LocalSkin.current.font,
            )
            Text(
                stringResource(R.string.podcast_source),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        statusText(state.status)?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        Text(
            episode.showTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            episode.title,
            style = MaterialTheme.typography.titleLarge,
            fontFamily = LocalSkin.current.font,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.durationMs > 0) {
            LinearProgressIndicator(
                progress = { (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Text(
                stringResource(R.string.podcast_position, formatDuration(state.positionMs), formatDuration(state.durationMs)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Episodes(podcast: PodcastHandle, modifier: Modifier) {
    val state = podcast.state
    when (val episodes = state.episodes) {
        EpisodeList.Loading -> Notice(stringResource(R.string.podcast_loading), modifier)
        EpisodeList.Failed -> Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
            Notice(stringResource(R.string.podcast_failed), Modifier)
            Bar {
                BarSegment(onClick = podcast.onRetry, modifier = Modifier.width(ToolWidth * 2)) {
                    Text(stringResource(R.string.podcast_retry), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        is EpisodeList.Ready -> if (episodes.episodes.isEmpty()) {
            Notice(stringResource(R.string.podcast_no_episodes), modifier)
        } else {
            val list = rememberLazyListState()
            // A new show, or month, starts at its newest episode.
            LaunchedEffect(state.show?.id, state.season?.id) { list.scrollToItem(0) }
            LazyColumn(modifier, state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(episodes.episodes, key = { it.id }) { episode ->
                    EpisodeRow(
                        episode,
                        state.progress[episode.id],
                        playing = episode.id == state.playing?.episodeId,
                        onPlay = { podcast.onPlay(episode) },
                    )
                }
                if (episodes.hasOlder || episodes.olderFailed) {
                    item(key = "older") { OlderButton(episodes, podcast.onLoadOlder) }
                }
            }
        }
    }
}

/** Which episodes are listed: the newest, or a month or season. A press opens the months and seasons. */
@Composable
private fun SeasonButton(season: Season?, onOpen: () -> Unit) {
    Bar(Modifier.fillMaxWidth(), height = SeasonHeight) {
        BarLabelButton(
            R.drawable.ic_calendar,
            season?.title ?: stringResource(R.string.podcast_newest),
            onOpen,
            Modifier.weight(1f),
        )
    }
}

/**
 * The months or seasons of the show listed, to list one's episodes ([PodcastHandle.onChooseSeason]) and go
 * back ([onDone]). A show by month, such as Heia Fotball with over ten years of them, offers the years first,
 * then the months of the year chosen. Newest episodes comes first in both.
 */
@Composable
fun SeasonPicker(podcast: PodcastHandle, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val state = podcast.state
    LaunchedEffect(state.show?.id) { podcast.onLoadSeasons() }
    var year by rememberSaveable(state.show?.id) { mutableStateOf(state.season?.let(::yearOf)) }
    fun choose(season: Season?) {
        podcast.onChooseSeason(season)
        onDone()
    }
    when (val seasons = state.seasons) {
        null, SeasonList.Loading -> Notice(stringResource(R.string.podcast_seasons_loading), modifier)
        SeasonList.Failed -> Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
            Notice(stringResource(R.string.podcast_seasons_failed), Modifier)
            Bar {
                BarSegment(onClick = podcast.onLoadSeasons, modifier = Modifier.width(ToolWidth * 2)) {
                    Text(stringResource(R.string.podcast_retry), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        is SeasonList.Ready -> {
            val all = seasons.seasons.seasons
            val byYear = all.groupBy(::yearOf).takeIf { seasons.seasons.byMonth && null !in it.keys }
            val shownYear = year
            Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
                when {
                    all.isEmpty() -> {
                        Notice(stringResource(R.string.podcast_seasons_none), Modifier)
                        Choices(listOf(null), state.season, ::choose) { stringResource(R.string.podcast_newest) }
                    }
                    byYear == null -> {
                        Text(stringResource(R.string.podcast_pick_season), style = MaterialTheme.typography.titleLarge)
                        // Named seasons get room for their names.
                        Choices(listOf(null) + all, state.season, ::choose, columns = NamedColumns) {
                            it?.title ?: stringResource(R.string.podcast_newest)
                        }
                    }
                    shownYear == null || shownYear !in byYear -> {
                        Text(stringResource(R.string.podcast_pick_year), style = MaterialTheme.typography.titleLarge)
                        val years = byYear.keys.filterNotNull()
                        val chosenYear = state.season?.let(::yearOf)
                        YearChoices(years, chosenYear, onNewest = { choose(null) }, onYear = { year = it })
                    }
                    else -> {
                        Text(
                            stringResource(R.string.podcast_pick_month, shownYear),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Choices(
                            listOf(null) + byYear.getValue(shownYear),
                            state.season,
                            { season -> if (season == null) year = null else choose(season) },
                            newestChosen = false,
                        ) {
                            it?.title?.removeSuffix(" $shownYear") ?: stringResource(R.string.podcast_all_years)
                        }
                    }
                }
            }
        }
    }
}

/** The year of a month NRK names "202504"; null for any other name. */
private fun yearOf(season: Season): String? =
    season.id.takeIf { it.length == 6 && it.all(Char::isDigit) }?.take(4)

/**
 * Large buttons, four to a row. The one listed is in the accent colour; null, the first, stands for the
 * newest episodes, or for going back to the years, which is never in the accent colour ([newestChosen]).
 */
@Composable
private fun Choices(
    seasons: List<Season?>,
    chosen: Season?,
    onChoose: (Season?) -> Unit,
    newestChosen: Boolean = true,
    columns: Int = ChoiceColumns,
    label: @Composable (Season?) -> String,
) {
    LazyVerticalGrid(
        GridCells.Fixed(columns),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        items(seasons, key = { it?.id ?: "newest" }) { season ->
            val selected = if (season == null) newestChosen && chosen == null else season.id == chosen?.id
            ChoiceButton(label(season), selected) { onChoose(season) }
        }
    }
}

@Composable
private fun YearChoices(years: List<String>, chosen: String?, onNewest: () -> Unit, onYear: (String) -> Unit) {
    LazyVerticalGrid(
        GridCells.Fixed(ChoiceColumns),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        item(key = "newest") { ChoiceButton(stringResource(R.string.podcast_newest), selected = chosen == null, onNewest) }
        items(years, key = { it }) { year -> ChoiceButton(year, selected = year == chosen) { onYear(year) } }
    }
}

@Composable
private fun ChoiceButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Bar(Modifier.fillMaxWidth(), plain = true) {
        BarSegment(onClick = onClick, modifier = Modifier.weight(1f).semantics { this.selected = selected }) {
            Text(
                label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (selected) FontWeight.SemiBold else null,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Searches the episodes of the show listed. Asks first whether the car is parked, since it means typing. A
 * press on an episode plays it ([onPlayFound]).
 */
@Composable
fun ShowSearch(
    podcast: PodcastHandle,
    onPlayFound: (PodcastEpisode) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = podcast.state
    val show = state.show ?: return
    var parked by rememberSaveable { mutableStateOf(false) }
    if (!parked) {
        ConfirmPanel(
            question = stringResource(R.string.podcast_search_question),
            confirmLabel = stringResource(R.string.parked_confirm),
            onConfirm = { parked = true },
            onCancel = onClose,
            modifier = modifier,
        )
        return
    }
    val search = state.showSearch
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        SearchField(searchedFor(search), stringResource(R.string.podcast_find_field), podcast.onSearchShow, onClose)
        when (search) {
            PodcastSearch.Idle -> Unit
            is PodcastSearch.Searching -> Notice(stringResource(R.string.podcast_searching), Modifier)
            is PodcastSearch.Failed -> Notice(stringResource(R.string.podcast_search_failed), Modifier)
            is PodcastSearch.Done -> if (search.episodes.isEmpty()) {
                Notice(stringResource(R.string.podcast_find_none, show.title, search.query), Modifier)
            } else {
                Notice(stringResource(R.string.podcast_find_results, show.title, search.query), Modifier)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(search.episodes, key = { it.id }) { episode ->
                        EpisodeRow(
                            episode,
                            state.progress[episode.id],
                            playing = episode.id == state.playing?.episodeId,
                            onPlay = { onPlayFound(episode) },
                        )
                    }
                }
            }
        }
    }
}

/** A text field with Search and Close beside it. The keyboard opens at once, and hides on Search. */
@Composable
private fun SearchField(initial: String?, label: String, onSearch: (String) -> Unit, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf(initial.orEmpty()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() {
        keyboard?.hide()
        onSearch(query)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.weight(1f).focusRequester(focus),
            label = { Text(label) },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )
        Bar {
            BarIconButton(R.drawable.ic_search, stringResource(R.string.podcast_search), ::submit, width = ToolWidth)
            BarDivider()
            BarIconButton(R.drawable.ic_close, stringResource(R.string.podcast_search_close), onClose, width = ToolWidth)
        }
    }
}

/** Fetches the next 30 older episodes; says so while it does, and offers to try again if it failed. */
@Composable
private fun OlderButton(episodes: EpisodeList.Ready, onLoadOlder: () -> Unit) {
    Bar(Modifier.fillMaxWidth()) {
        BarSegment(onClick = onLoadOlder, modifier = Modifier.weight(1f), enabled = !episodes.loadingOlder) {
            Text(
                stringResource(
                    when {
                        episodes.loadingOlder -> R.string.podcast_loading_older
                        episodes.olderFailed -> R.string.podcast_older_failed
                        else -> R.string.podcast_older
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Notice(text: String, modifier: Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Title, then date, length and how much is left; with [showName], the show's name first, for episodes of
 * several shows. The one loaded in the player is in the accent colour.
 */
@Composable
private fun EpisodeRow(
    episode: PodcastEpisode,
    progress: EpisodeProgress?,
    playing: Boolean,
    onPlay: () -> Unit,
    showName: Boolean = false,
) {
    val details = listOfNotNull(
        episode.showTitle.takeIf { showName },
        shortDate(episode.date),
        episode.durationMs.takeIf { it > 0 }?.let { stringResource(R.string.podcast_minutes, minutes(it)) },
        when {
            progress == null || progress.positionMs <= 0 -> null
            progress.finished -> stringResource(R.string.podcast_heard)
            progress.durationMs > 0 ->
                stringResource(R.string.podcast_minutes_left, minutes(progress.durationMs - progress.positionMs))
            else -> null
        },
    ).joinToString(" · ")
    ListRow(Modifier.fillMaxWidth(), height = EpisodeHeight) {
        BarSegment(
            onClick = onPlay,
            modifier = Modifier.weight(1f).semantics { selected = playing },
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (playing) FontWeight.SemiBold else null,
                    color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    details,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The shows in one bar. The one whose episodes are listed is in the accent colour. */
@Composable
private fun Shows(podcast: PodcastHandle) {
    val state = podcast.state
    Bar(Modifier.fillMaxWidth()) {
        val list = rememberLazyListState()
        val shown = state.shows.indexOfFirst { it.id == state.show?.id }
        LaunchedEffect(shown) { if (shown >= 0) list.animateScrollToItem(shown) }
        LazyRow(Modifier.weight(1f).fillMaxHeight(), state = list, verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(state.shows, key = { _, it -> it.id }) { i, show ->
                val chosen = show.id == state.show?.id
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i > 0) BarDivider()
                    BarSegment(
                        onClick = { podcast.onChoose(show) },
                        modifier = Modifier.widthIn(max = ShowWidth).semantics(mergeDescendants = true) {
                            contentDescription = show.title
                            selected = chosen
                        },
                    ) {
                        Text(
                            show.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (chosen) FontWeight.SemiBold else null,
                            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // The last show is closed off too, so it does not run into the empty bar.
                    if (i == state.shows.lastIndex) BarDivider()
                }
            }
        }
    }
}

/** What Podcast settings shows. Names are saved while the screen is open. */
private enum class SettingsStep { SHOWS, CONFIRM_PARKED, SEARCH, CONFIRM_BROWSE, BROWSE }

/**
 * The shows followed that are not in the catalog, then every show in the catalog, each with a star that
 * follows it or stops following it. A press on a name lists its episodes ([onOpen]). Search NRK asks first
 * whether the car is parked, since it means typing; so does Browse NRK, since it means reading long lists.
 */
@Composable
fun PodcastSettings(
    podcast: PodcastHandle,
    onToggle: (PodcastShow) -> Unit,
    onOpen: (PodcastShow) -> Unit,
    onPlayFound: (PodcastEpisode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableStateOf(SettingsStep.SHOWS) }
    when (step) {
        SettingsStep.SHOWS -> FollowList(
            podcast,
            onToggle,
            onOpen,
            onSearch = { step = SettingsStep.CONFIRM_PARKED },
            onBrowse = { step = SettingsStep.CONFIRM_BROWSE },
            modifier,
        )
        SettingsStep.CONFIRM_BROWSE -> ConfirmPanel(
            question = stringResource(R.string.podcast_browse_question),
            confirmLabel = stringResource(R.string.parked_confirm),
            onConfirm = { step = SettingsStep.BROWSE },
            onCancel = { step = SettingsStep.SHOWS },
            modifier = modifier,
        )
        SettingsStep.BROWSE -> Browse(
            podcast,
            onToggle,
            onOpen,
            onPlayFound,
            onClose = {
                podcast.onCloseCategory()
                step = SettingsStep.SHOWS
            },
            modifier,
        )
        SettingsStep.CONFIRM_PARKED -> ConfirmPanel(
            question = stringResource(R.string.podcast_search_question),
            confirmLabel = stringResource(R.string.parked_confirm),
            onConfirm = { step = SettingsStep.SEARCH },
            onCancel = { step = SettingsStep.SHOWS },
            modifier = modifier,
        )
        SettingsStep.SEARCH -> Search(
            podcast,
            onToggle,
            onOpen,
            onPlayFound,
            onClose = {
                podcast.onClearSearch()
                step = SettingsStep.SHOWS
            },
            modifier,
        )
    }
}

@Composable
private fun FollowList(
    podcast: PodcastHandle,
    onToggle: (PodcastShow) -> Unit,
    onOpen: (PodcastShow) -> Unit,
    onSearch: () -> Unit,
    onBrowse: () -> Unit,
    modifier: Modifier,
) {
    val state = podcast.state
    val found = state.followed.filter { show -> state.catalog.none { it.id == show.id } }
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.podcast_shows), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.podcast_shows_hint),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Bar {
                    BarLabelButton(R.drawable.ic_apps, stringResource(R.string.podcast_browse), onBrowse)
                    BarDivider()
                    BarLabelButton(R.drawable.ic_search, stringResource(R.string.podcast_search), onSearch)
                }
            }
        }
        items(found + state.catalog, key = { it.id }) { show ->
            ShowRow(show, state.follows(show), onToggle, onOpen)
        }
    }
}

@Composable
private fun Search(
    podcast: PodcastHandle,
    onToggle: (PodcastShow) -> Unit,
    onOpen: (PodcastShow) -> Unit,
    onPlayFound: (PodcastEpisode) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val state = podcast.state
    val search = state.search
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        SearchField(searchedFor(search), stringResource(R.string.podcast_search_field), podcast.onSearch, onClose)
        when (search) {
            PodcastSearch.Idle -> Unit
            is PodcastSearch.Searching -> Notice(stringResource(R.string.podcast_searching), Modifier)
            is PodcastSearch.Failed -> Notice(stringResource(R.string.podcast_search_failed), Modifier)
            is PodcastSearch.Done -> if (search.shows.isEmpty() && search.episodes.isEmpty()) {
                Notice(stringResource(R.string.podcast_search_none, search.query), Modifier)
            } else {
                Notice(stringResource(R.string.podcast_search_results, search.query), Modifier)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Gap)) {
                    items(search.shows, key = { "show/${it.id}" }) { show ->
                        ShowRow(show, state.follows(show), onToggle, onOpen)
                    }
                    if (search.episodes.isNotEmpty()) {
                        item(key = "episodes") {
                            Text(stringResource(R.string.podcast_search_episodes), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    items(search.episodes, key = { "episode/${it.id}" }) { episode ->
                        EpisodeRow(
                            episode,
                            state.progress[episode.id],
                            playing = episode.id == state.playing?.episodeId,
                            onPlay = { onPlayFound(episode) },
                            showName = true,
                        )
                    }
                }
            }
        }
    }
}

/**
 * NRK's categories, as on radio.nrk.no; then the rows of the one chosen, as NRK's editors made them that
 * day; then the podcasts and episodes in the row chosen. A press on a show lists its episodes ([onOpen]),
 * a press on an episode plays it ([onPlayFound]).
 */
@Composable
private fun Browse(
    podcast: PodcastHandle,
    onToggle: (PodcastShow) -> Unit,
    onOpen: (PodcastShow) -> Unit,
    onPlayFound: (PodcastEpisode) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val state = podcast.state
    val browse = state.browse
    val open = browse.open
    LaunchedEffect(Unit) { podcast.onLoadCategories() }
    var rowIndex by rememberSaveable(open?.id) { mutableStateOf<Int?>(null) }
    val rows = (browse.rows as? Fetched.Ready)?.value
    val row = rowIndex?.let { rows?.getOrNull(it) }
    val featured = stringResource(R.string.podcast_featured)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    open == null -> stringResource(R.string.podcast_categories)
                    row == null -> open.title
                    else -> "${open.title}: ${row.title ?: featured}"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Bar {
                if (open != null) {
                    BarSegment(
                        onClick = { if (row != null) rowIndex = null else podcast.onCloseCategory() },
                        modifier = Modifier.width(ToolWidth * 2),
                    ) {
                        Text(
                            stringResource(if (row != null) R.string.podcast_browse_rows else R.string.podcast_browse_categories),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    BarDivider()
                }
                BarIconButton(R.drawable.ic_close, stringResource(R.string.podcast_browse_close), onClose, width = ToolWidth)
            }
        }
        when {
            open == null -> when (val categories = browse.categories) {
                null, Fetched.Loading -> Notice(stringResource(R.string.podcast_categories_loading), Modifier)
                Fetched.Failed -> Retry(stringResource(R.string.podcast_categories_failed), podcast.onLoadCategories)
                is Fetched.Ready -> LazyVerticalGrid(
                    GridCells.Fixed(CategoryColumns),
                    horizontalArrangement = Arrangement.spacedBy(Gap),
                    verticalArrangement = Arrangement.spacedBy(Gap),
                ) {
                    items(categories.value, key = { it.id }) { category ->
                        ChoiceButton(category.title, selected = false) { podcast.onOpenCategory(category) }
                    }
                }
            }
            rows == null -> when (browse.rows) {
                Fetched.Failed -> Retry(stringResource(R.string.podcast_category_failed, open.title)) {
                    podcast.onOpenCategory(open)
                }
                else -> Notice(stringResource(R.string.podcast_category_loading, open.title), Modifier)
            }
            rows.isEmpty() -> Notice(stringResource(R.string.podcast_category_none, open.title), Modifier)
            row == null -> LazyVerticalGrid(
                GridCells.Fixed(NamedColumns),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalArrangement = Arrangement.spacedBy(Gap),
            ) {
                items(rows.size) { i ->
                    val each = rows[i]
                    ChoiceButton(
                        stringResource(R.string.podcast_row, each.title ?: featured, each.shows.size + each.episodes.size),
                        selected = false,
                    ) { rowIndex = i }
                }
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(row.shows, key = { "show/${it.id}" }) { show ->
                    ShowRow(show, state.follows(show), onToggle, onOpen)
                }
                items(row.episodes, key = { "episode/${it.id}" }) { episode ->
                    EpisodeRow(
                        episode,
                        state.progress[episode.id],
                        playing = episode.id == state.playing?.episodeId,
                        onPlay = { onPlayFound(episode) },
                        showName = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun Retry(text: String, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
        Notice(text, Modifier)
        Bar {
            BarSegment(onClick = onRetry, modifier = Modifier.width(ToolWidth * 2)) {
                Text(stringResource(R.string.podcast_retry), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun searchedFor(search: PodcastSearch): String? = when (search) {
    PodcastSearch.Idle -> null
    is PodcastSearch.Searching -> search.query
    is PodcastSearch.Failed -> search.query
    is PodcastSearch.Done -> search.query
}

/** The show's name, which lists its episodes, and a star that follows it or stops following it. */
@Composable
private fun ShowRow(show: PodcastShow, following: Boolean, onToggle: (PodcastShow) -> Unit, onOpen: (PodcastShow) -> Unit) {
    val openLabel = stringResource(R.string.podcast_open_show, show.title)
    ListRow(Modifier.fillMaxWidth()) {
        BarSegment(
            onClick = { onOpen(show) },
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = openLabel },
        ) {
            Text(
                show.title,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BarDivider()
        BarIconButton(
            if (following) R.drawable.ic_star else R.drawable.ic_star_outline,
            stringResource(if (following) R.string.podcast_unfollow else R.string.podcast_follow, show.title),
            onClick = { onToggle(show) },
            width = ToolWidth,
        )
    }
}

private fun minutes(ms: Long): Int = ((ms + 59_999) / 60_000).toInt().coerceAtLeast(1)

private val ShortDate = DateTimeFormatter.ofPattern("d MMM")
private val LongDate = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * "17 Dec" in the last twelve months, "7 Feb 2014" before, in the device's language; null if NRK's date
 * cannot be read. Older episodes need the year to be told apart.
 */
private fun shortDate(iso: String?): String? = try {
    iso?.let {
        val date = OffsetDateTime.parse(it)
        date.format(if (date.isAfter(OffsetDateTime.now().minusMonths(11))) ShortDate else LongDate)
    }
} catch (_: Exception) {
    null
}
