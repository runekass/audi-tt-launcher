package no.kasseth.ttlauncher.feature.radio

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.Tile

/**
 * What radio widgets show and do. [onOpen] shows the list of stations. [onToggleFavoritesOnly] switches Next
 * and Previous between the favourites and every station.
 */
class RadioHandle(
    val state: RadioUiState,
    val onPlayOrStop: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onOpen: () -> Unit,
    val onToggleFavoritesOnly: () -> Unit = {},
)

/** Null where the radio cannot be used, such as in the editor; widgets then only show their name. */
val LocalRadio = compositionLocalOf<RadioHandle?> { null }

/** Below this height the widget shows one line and its buttons side by side. */
private val CompactHeight = 150.dp

/** Below this height there is no room for a line above the buttons, so the widget is one row however narrow. */
private val OneRowHeight = 104.dp

private val ButtonGap = 12.dp
private val TightGap = 8.dp

/**
 * Used only when larger buttons would leave out Previous and Next. Widgets are this small only on denser
 * screens, where 44 dp is still more pixels, and so a larger button, than 56 dp at the emulator's 160 dpi.
 */
private val MinButton = 44.dp
private val MaxButton = 72.dp

/** Widgets narrower than this have less padding, so their buttons keep their size. */
private val TightWidth = 220.dp

/** Room the station name needs beside the buttons in a one-row widget. */
private val NameWidth = 120.dp

private val MinLogo = 56.dp
private val MaxLogo = 140.dp

/** The star's touch area; the star itself is smaller. */
private val StarSize = 48.dp

/** Room above and below the station in a large widget: the top line with the star, and the gaps. */
private val LargeChrome = StarSize + 24.dp

/** The large widget needs this much height for the station, or it puts the name beside the star. */
private val LargeMiddle = 56.dp

@Composable
fun RadioWidget() {
    val radio = LocalRadio.current
    val state = radio?.state ?: RadioUiState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tight = maxWidth < TightWidth
        RadioWidgetContent(radio, state, padding = if (tight) 10.dp else 16.dp, gap = if (tight) TightGap else ButtonGap)
    }
}

@Composable
private fun RadioWidgetContent(radio: RadioHandle?, state: RadioUiState, padding: Dp, gap: Dp) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        val episode = state.episode
        // The star chooses stations; it has nothing to do while an episode is loaded.
        val showStar = radio != null && episode == null
        val star = if (showStar) StarSize + gap else 0.dp
        val besideName = ((maxWidth - NameWidth - gap - star) - gap * 2) / 3
        // One row when it is low, and when it is wide enough for the name and all three buttons side by side.
        val compact = maxHeight < OneRowHeight || (maxHeight < CompactHeight && besideName >= MinButton)
        val fitted = if (compact) besideName else (maxWidth - gap * 2) / 3
        val allButtons = fitted >= MinButton
        val buttonSize = if (compact) {
            minOf(maxHeight, if (allButtons) fitted else MaxButton).coerceIn(MinButton, MaxButton)
        } else {
            fitted.coerceIn(MinButton, MaxButton)
        }
        val station = state.station
        val hasPicture = station != null || episode != null
        val largeMiddle = maxHeight - buttonSize - LargeChrome
        when {
            compact -> {
                // The logo only when it leaves room for all three buttons.
                val logo = minOf(maxHeight, MaxLogo)
                val showLogo = hasPicture && (fitted - (logo + gap) / 3) >= MinButton
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showLogo) Picture(state, Modifier.size(logo))
                    Column(Modifier.weight(1f)) {
                        StatusLine(state)
                        StationName(state, maxFontSize = 28.sp)
                    }
                    if (radio != null) Controls(radio, allButtons, buttonSize, gap)
                    if (showStar) FavoritesOnlyStar(radio)
                }
            }
            largeMiddle < LargeMiddle -> {
                // Too low for a line of its own above the station: the name goes beside the star.
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            StatusLine(state)
                            StationName(state, maxFontSize = 32.sp)
                        }
                        if (showStar) FavoritesOnlyStar(radio)
                    }
                    if (radio != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Controls(radio, allButtons, buttonSize, gap)
                        }
                    }
                }
            }
            else -> {
                val logo = minOf(largeMiddle, maxWidth / 3, MaxLogo)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().height(StarSize), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { StatusLine(state) }
                        if (showStar) FavoritesOnlyStar(radio)
                    }
                    Row(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasPicture && logo >= MinLogo) Picture(state, Modifier.size(logo))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            StationName(state, maxFontSize = 48.sp)
                            // What is on only where it has room under the name.
                            if (largeMiddle >= LargeMiddle + 32.dp) {
                                (episode?.title ?: state.nowPlaying?.oneLine)?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (radio != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Controls(radio, allButtons, buttonSize, gap)
                        }
                    }
                }
            }
        }
    }
}

/** The radio card's buttons: 64 dp to touch, as everything used while driving. */
private val CardButton = 64.dp
private val CardLogo = 50.dp

/** Room in the card for the logo, the name and the buttons, from top to bottom. */
private val CardHeight = 138.dp

/**
 * The start page's radio card: the logo, the station and what is on, and Previous, Play or Stop and Next.
 * A tap elsewhere on the card opens Media, through [RadioHandle.onOpen]. [touch] is the buttons' size: larger
 * where the card is drawn scaled down, so they stay at least 48 dp; the logo then gives way.
 */
@Composable
fun RadioCardContent(modifier: Modifier = Modifier, touch: Dp = CardButton) {
    // 8 above, 2 between, as in the picture; what is left is the logo's row.
    val row = (CardHeight - 8.dp - 2.dp - touch).coerceIn(28.dp, CardLogo)
    val radio = LocalRadio.current
    val state = radio?.state ?: RadioUiState()
    Column(
        modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(row),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.station != null || state.episode != null) Picture(state, Modifier.size(row))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                StationName(state, maxFontSize = 22.sp)
                val line = statusText(state.status) ?: state.episode?.title ?: state.nowPlaying?.oneLine
                if (line != null) {
                    Text(
                        line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (radio != null) {
            val playing = state.status != RadioStatus.STOPPED
            val episode = state.episode != null
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CardButton(
                    if (episode) R.drawable.ic_skip_back else R.drawable.ic_radio_previous,
                    stringResource(if (episode) R.string.podcast_skip_back else R.string.radio_previous),
                    touch,
                    radio.onPrevious,
                )
                CardButton(
                    when {
                        !playing -> R.drawable.ic_radio_play
                        episode -> R.drawable.ic_pause
                        else -> R.drawable.ic_radio_stop
                    },
                    stringResource(
                        when {
                            !playing -> R.string.radio_play
                            episode -> R.string.podcast_pause
                            else -> R.string.radio_stop
                        },
                    ),
                    touch,
                    radio.onPlayOrStop,
                )
                CardButton(
                    if (episode) R.drawable.ic_skip_forward else R.drawable.ic_radio_next,
                    stringResource(if (episode) R.string.podcast_skip_forward else R.string.radio_next),
                    touch,
                    radio.onNext,
                )
            }
        }
    }
}

/** A plain icon in the accent with a 64 dp touch area, so the card stays quiet over the map. */
@Composable
private fun CardButton(@DrawableRes icon: Int, description: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(34.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Filled when Next and Previous step through the favourites only; outlined when they step through every
 * station. Read by TalkBack as a switch.
 */
@Composable
private fun FavoritesOnlyStar(radio: RadioHandle) {
    val on = radio.state.favoritesOnly
    Box(
        Modifier.size(StarSize)
            .clip(CircleShape)
            .toggleable(value = on, role = Role.Switch, onValueChange = { radio.onToggleFavoritesOnly() }),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (on) R.drawable.ic_star else R.drawable.ic_star_outline),
            contentDescription = stringResource(R.string.radio_favorites_only),
            modifier = Modifier.size(32.dp),
            tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The episode's picture, or the station's logo. */
@Composable
private fun Picture(state: RadioUiState, modifier: Modifier) {
    val episode = state.episode
    val station = state.station
    when {
        episode != null -> AsyncImage(
            model = episode.imageUrl,
            contentDescription = null,
            modifier = modifier.clip(LocalSkin.current.shape),
            contentScale = ContentScale.Crop,
        )
        station != null -> StationLogo(station, modifier)
    }
}

@Composable
private fun StatusLine(state: RadioUiState) {
    val status = statusText(state.status)
    Text(
        status ?: stringResource(if (state.episode != null) R.string.podcast_title else R.string.radio_title),
        style = MaterialTheme.typography.titleMedium,
        color = if (status != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Null while playing or off, when the station name says enough. */
@Composable
fun statusText(status: RadioStatus): String? = when (status) {
    RadioStatus.STOPPED, RadioStatus.PLAYING -> null
    RadioStatus.CONNECTING -> stringResource(R.string.radio_connecting)
    RadioStatus.RECONNECTING -> stringResource(R.string.radio_reconnecting)
    RadioStatus.INTERRUPTED -> stringResource(R.string.radio_interrupted)
}

@Composable
private fun StationName(state: RadioUiState, maxFontSize: TextUnit) {
    BasicText(
        state.episode?.showTitle ?: state.station?.name ?: stringResource(R.string.radio_choose),
        style = TextStyle(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            fontFamily = LocalSkin.current.font,
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = maxFontSize, stepSize = 2.sp),
    )
}

/** Previous, Play or Stop, Next; for an episode, Back 15 seconds, Play or Pause, Forward 30 seconds. */
@Composable
fun Controls(radio: RadioHandle, allButtons: Boolean, size: Dp, gap: Dp = ButtonGap) {
    val playing = radio.state.status != RadioStatus.STOPPED
    val episode = radio.state.episode != null
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        if (allButtons) {
            if (episode) {
                RoundButton(R.drawable.ic_skip_back, stringResource(R.string.podcast_skip_back), size, onClick = radio.onPrevious)
            } else {
                RoundButton(R.drawable.ic_radio_previous, stringResource(R.string.radio_previous), size, onClick = radio.onPrevious)
            }
        }
        RoundButton(
            when {
                !playing -> R.drawable.ic_radio_play
                episode -> R.drawable.ic_pause
                else -> R.drawable.ic_radio_stop
            },
            stringResource(
                when {
                    !playing -> R.string.radio_play
                    episode -> R.string.podcast_pause
                    else -> R.string.radio_stop
                },
            ),
            size,
            onClick = radio.onPlayOrStop,
        )
        if (allButtons) {
            if (episode) {
                RoundButton(R.drawable.ic_skip_forward, stringResource(R.string.podcast_skip_forward), size, onClick = radio.onNext)
            } else {
                RoundButton(R.drawable.ic_radio_next, stringResource(R.string.radio_next), size, onClick = radio.onNext)
            }
        }
    }
}

@Composable
fun RoundButton(@DrawableRes icon: Int, description: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    Tile(onClick = onClick, modifier = Modifier.size(size), enabled = enabled) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.fillMaxSize().padding(size / 5),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.3f),
        )
    }
}
