package no.kasseth.ttlauncher.feature.radio

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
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

private val ButtonGap = 12.dp
private val MinButton = 56.dp
private val MaxButton = 72.dp

/** Room the station name needs beside the buttons in a one-row widget. */
private val NameWidth = 120.dp

private val MinLogo = 56.dp
private val MaxLogo = 140.dp

/** The star's touch area; the star itself is smaller. */
private val StarSize = 48.dp

/** Room above and below the station in a large widget: the top line with the star, and the gaps. */
private val LargeChrome = StarSize + 24.dp

@Composable
fun RadioWidget() {
    val radio = LocalRadio.current
    val state = radio?.state ?: RadioUiState()
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val compact = maxHeight < CompactHeight
        val star = if (radio != null) StarSize + ButtonGap else 0.dp
        val rowWidth = if (compact) maxWidth - NameWidth - ButtonGap - star else maxWidth
        val fitted = (rowWidth - ButtonGap * 2) / 3
        val allButtons = fitted >= MinButton
        val buttonSize = if (compact) {
            minOf(maxHeight, if (allButtons) fitted else MaxButton).coerceIn(MinButton, MaxButton)
        } else {
            fitted.coerceIn(MinButton, MaxButton)
        }
        val station = state.station
        if (compact) {
            // The logo only when it leaves room for all three buttons.
            val logo = minOf(maxHeight, MaxLogo)
            val showLogo = station != null && (fitted - (logo + ButtonGap) / 3) >= MinButton
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showLogo) StationLogo(station, Modifier.size(logo))
                Column(Modifier.weight(1f)) {
                    StatusLine(state)
                    StationName(state, maxFontSize = 28.sp)
                }
                if (radio != null) {
                    Controls(radio, allButtons, buttonSize)
                    FavoritesOnlyStar(radio)
                }
            }
        } else {
            val logo = minOf(maxHeight - buttonSize - LargeChrome, maxWidth / 3, MaxLogo)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().height(StarSize), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { StatusLine(state) }
                    if (radio != null) FavoritesOnlyStar(radio)
                }
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (station != null && logo >= MinLogo) StationLogo(station, Modifier.size(logo))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        StationName(state, maxFontSize = 48.sp)
                        state.nowPlaying?.let {
                            Text(
                                it.oneLine,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (radio != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Controls(radio, allButtons, buttonSize)
                    }
                }
            }
        }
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

@Composable
private fun StatusLine(state: RadioUiState) {
    val status = statusText(state.status)
    Text(
        status ?: stringResource(R.string.radio_title),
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
        state.station?.name ?: stringResource(R.string.radio_choose),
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

@Composable
fun Controls(radio: RadioHandle, allButtons: Boolean, size: Dp) {
    val playing = radio.state.status != RadioStatus.STOPPED
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGap), verticalAlignment = Alignment.CenterVertically) {
        if (allButtons) RoundButton(R.drawable.ic_radio_previous, stringResource(R.string.radio_previous), size, radio.onPrevious)
        RoundButton(
            if (playing) R.drawable.ic_radio_stop else R.drawable.ic_radio_play,
            stringResource(if (playing) R.string.radio_stop else R.string.radio_play),
            size,
            radio.onPlayOrStop,
        )
        if (allButtons) RoundButton(R.drawable.ic_radio_next, stringResource(R.string.radio_next), size, radio.onNext)
    }
}

@Composable
fun RoundButton(@DrawableRes icon: Int, description: String, size: Dp, onClick: () -> Unit) {
    Tile(onClick = onClick, modifier = Modifier.size(size)) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            modifier = Modifier.fillMaxSize().padding(size / 5),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
