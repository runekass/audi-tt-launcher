package no.kasseth.ttlauncher.feature.radio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.keyboard.LauncherTextField
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.BarIconButton
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.ListRow

private val RowHeight = 80.dp
private val LogoSize = 64.dp

/** What the search shows above the list: a button to start typing, the parked question, or the field. */
private enum class Typing { NO, ASK, YES }

/**
 * A search of the stations in the app, and nothing else: the list of them all at once, in large rows with
 * logo and name, which can be used while driving; a tap plays the station and closes ([onPlay]). Typing a
 * name narrows the list, and is only for when the car is parked, as in Navigation.
 */
@Composable
fun StationSearch(
    stations: List<RadioStation>,
    current: RadioStation?,
    onPlay: (RadioStation) -> Unit,
    modifier: Modifier = Modifier,
) {
    var typing by rememberSaveable { mutableStateOf(Typing.NO) }
    val query = rememberTextFieldState()
    val typed = query.text.toString()
    val shown = remember(stations, typed) { stationsMatching(stations, typed) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (typing) {
            Typing.NO -> Bar {
                BarSegment(onClick = { typing = Typing.ASK }, modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.station_search_type), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Typing.ASK -> ConfirmPanel(
                question = stringResource(R.string.parked_question_typing),
                confirmLabel = stringResource(R.string.parked_confirm),
                onConfirm = { typing = Typing.YES },
                onCancel = { typing = Typing.NO },
            )
            Typing.YES -> NameField(query, onClose = {
                query.clearText()
                typing = Typing.NO
            })
        }
        if (typing == Typing.ASK) return@Column
        if (shown.isEmpty()) {
            Text(
                stringResource(R.string.station_search_none, typed.trim()),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(shown, key = { it.id }) { station ->
                StationRow(station, station.id == current?.id) { onPlay(station) }
            }
        }
    }
}

/** The text field, with the keyboard open at once, and Close beside it. */
@Composable
private fun NameField(query: TextFieldState, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LauncherTextField(
            state = query,
            label = stringResource(R.string.station_search_field),
            modifier = Modifier.weight(1f).focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = {
                keyboard?.hide()
                focusManager.clearFocus()
            },
        )
        Bar {
            BarIconButton(R.drawable.ic_close, stringResource(R.string.station_search_clear), onClose, width = 120.dp)
        }
    }
}

/** A large row: the logo and the name, the one on now in the accent colour. */
@Composable
private fun StationRow(station: RadioStation, isCurrent: Boolean, onClick: () -> Unit) {
    ListRow(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick), height = RowHeight) {
        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StationLogo(station, Modifier.size(LogoSize))
            Text(
                station.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
