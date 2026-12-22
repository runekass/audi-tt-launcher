package no.kasseth.ttlauncher.feature.podcast

import androidx.compose.foundation.background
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
)

private val Gap = 12.dp
private val ToolWidth = 120.dp
private val ShowWidth = 220.dp
private val EpisodeHeight = 72.dp

/**
 * The episode playing, or loaded, on the left with its picture and how far it has got; the chosen show's
 * newest episodes on the right; the shows in a bar below, like the radio's favourites.
 */
@Composable
fun PodcastPane(podcast: PodcastHandle, modifier: Modifier = Modifier) {
    val state = podcast.state
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Playing(state, Modifier.weight(0.4f).fillMaxHeight())
            Episodes(podcast, Modifier.weight(0.6f).fillMaxHeight())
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
        Box(
            Modifier.weight(1f, fill = false).aspectRatio(1f).clip(LocalSkin.current.shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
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
            // A new show starts at its newest episode.
            LaunchedEffect(state.show?.id) { list.scrollToItem(0) }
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
    Bar(Modifier.fillMaxWidth(), height = EpisodeHeight) {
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
                }
            }
        }
    }
}

/** What Podcast settings shows. Names are saved while the screen is open. */
private enum class SettingsStep { SHOWS, CONFIRM_PARKED, SEARCH }

/**
 * The shows followed that are not in the catalog, then every show in the catalog, each with a star that
 * follows it or stops following it. A press on a name lists its episodes ([onOpen]). Search NRK asks first
 * whether the car is parked, since it means typing.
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
        SettingsStep.SHOWS -> FollowList(podcast, onToggle, onOpen, onSearch = { step = SettingsStep.CONFIRM_PARKED }, modifier)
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
    var query by rememberSaveable { mutableStateOf(searchedFor(search).orEmpty()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() {
        keyboard?.hide()
        podcast.onSearch(query)
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).focusRequester(focus),
                label = { Text(stringResource(R.string.podcast_search_field)) },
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
    Bar(Modifier.fillMaxWidth()) {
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
