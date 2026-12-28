package no.kasseth.ttlauncher.feature.radio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.StationLists
import no.kasseth.ttlauncher.core.model.canRemove
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.feature.keyboard.LauncherTextField
import no.kasseth.ttlauncher.ui.theme.Bar
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarIconButton
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.ListRow

private val ToolWidth = 120.dp
private val LogoSize = 48.dp

/**
 * The stations part of the radio's settings, under the favourites: every station on the wall with a button
 * that hides it (the app's own) or deletes it (an added one), Add a station, and the hidden ones with
 * Put back. The last visible station has no button. [onAdd] opens the search, [onAskDelete] the question.
 */
fun LazyListScope.stationItems(
    lists: StationLists,
    onHide: (RadioStation) -> Unit,
    onRestore: (RadioStation) -> Unit,
    onAskDelete: (RadioStation) -> Unit,
    onAdd: () -> Unit,
) {
    item(key = "stations-title") { SectionTitle(R.string.stations_title, R.string.stations_hint) }
    items(lists.visible, key = { "station-${it.id}" }) { station ->
        StationRow(station) {
            if (!canRemove(lists, station.id)) return@StationRow
            BarDivider()
            if (station.added) {
                BarIconButton(R.drawable.ic_delete, stringResource(R.string.station_delete, station.name), { onAskDelete(station) }, width = ToolWidth)
            } else {
                BarIconButton(R.drawable.ic_block, stringResource(R.string.station_hide, station.name), { onHide(station) }, width = ToolWidth)
            }
        }
    }
    item(key = "stations-add") {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            LauncherButton(stringResource(R.string.station_add), onAdd)
        }
    }
    if (lists.hidden.isNotEmpty()) {
        item(key = "hidden-title") { SectionTitle(R.string.stations_hidden, null) }
        items(lists.hidden, key = { "hidden-${it.id}" }) { station ->
            StationRow(station) {
                BarDivider()
                BarSegment(onClick = { onRestore(station) }, modifier = Modifier.width(ToolWidth * 2)) {
                    Text(stringResource(R.string.station_restore), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: Int, hint: Int?) {
    Column(Modifier.padding(top = 16.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
        if (hint != null) {
            Text(stringResource(hint), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A station's logo and name, with [buttons] at the right end, in the podcast list's rows. */
@Composable
private fun StationRow(station: RadioStation, buttons: @Composable () -> Unit) {
    ListRow(Modifier.fillMaxWidth()) {
        Row(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StationLogo(station, Modifier.size(LogoSize))
            Text(station.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        buttons()
    }
}

/** The one question before an added station is deleted: it also goes from every profile's favourites. */
@Composable
fun ConfirmDeleteStation(station: RadioStation, onDelete: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    ConfirmPanel(
        question = stringResource(R.string.station_delete_question, station.name),
        confirmLabel = stringResource(R.string.station_delete_confirm),
        onConfirm = onDelete,
        onCancel = onCancel,
        modifier = modifier,
    )
}

/** What the add screen shows: first the parked question, then the search, then one station found. */
private enum class AddStep { ASK, SEARCH, CHOSEN }


/**
 * Adding a station from Radio Browser, only while parked: a search of Norway's stations, or of every
 * country; the stations the app already has are marked and cannot be added again. A station chosen is
 * shown with its name, which may be changed, and Test, which plays it apart from the radio; Save comes only
 * once it plays. What was playing comes back after the test, also if it fails or the screen closes.
 */
@Composable
fun AddStation(
    editor: StationEditor,
    tester: StationTester,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableStateOf(AddStep.ASK) }
    val scope = rememberCoroutineScope()
    val directory = remember(editor) { DirectorySearch(editor::search, scope) }
    val search by directory.state.collectAsStateWithLifecycle()
    val norwayOnly by directory.norwayOnly.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<DirectoryStation?>(null) }
    val lists by editor.lists.collectAsStateWithLifecycle()
    // Leaving the screen ends a test and brings back what was playing.
    DisposableEffect(tester) { onDispose { tester.finish() } }

    when (step) {
        AddStep.ASK -> ConfirmPanel(
            question = stringResource(R.string.parked_question_stations),
            confirmLabel = stringResource(R.string.parked_confirm),
            onConfirm = { step = AddStep.SEARCH },
            onCancel = onDone,
            modifier = modifier,
        )
        AddStep.SEARCH -> Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DirectoryField(onSearch = directory::search)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LauncherButton(stringResource(R.string.station_search_norway), { directory.setNorwayOnly(true) }, chosen = norwayOnly)
                LauncherButton(stringResource(R.string.station_search_world), { directory.setNorwayOnly(false) }, chosen = !norwayOnly)
            }
            when (val s = search) {
                SearchState.Idle -> Notice(stringResource(R.string.station_directory_note))
                SearchState.Searching -> Notice(stringResource(R.string.station_directory_searching))
                is SearchState.Done -> when (val answer = s.answer) {
                    DirectoryAnswer.Unreachable -> Notice(stringResource(R.string.station_directory_unreachable))
                    DirectoryAnswer.Broken -> Notice(stringResource(R.string.station_directory_broken))
                    is DirectoryAnswer.Found -> if (answer.stations.isEmpty()) {
                        Notice(stringResource(R.string.station_directory_none, s.query))
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(answer.stations, key = { it.uuid }) { found ->
                                FoundRow(found, alreadyInApp(found, lists), similarInApp(found, lists)) {
                                    chosen = found
                                    step = AddStep.CHOSEN
                                }
                            }
                        }
                    }
                }
            }
        }
        AddStep.CHOSEN -> {
            val found = chosen
            if (found == null) {
                step = AddStep.SEARCH
                return
            }
            ChosenStation(
                found,
                editor,
                tester,
                onBack = {
                    tester.finish()
                    step = AddStep.SEARCH
                },
                onSaved = {
                    tester.finish()
                    onDone()
                },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The search field, with the keyboard open at once. */
@Composable
private fun DirectoryField(onSearch: (String) -> Unit) {
    val query = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() {
        // Either keyboard closes, so the stations found show.
        keyboard?.hide()
        focusManager.clearFocus()
        onSearch(query.text.toString())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LauncherTextField(
            state = query,
            label = stringResource(R.string.station_directory_field),
            modifier = Modifier.weight(1f).focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { submit() },
        )
        Bar {
            BarIconButton(R.drawable.ic_search, stringResource(R.string.station_directory_search), ::submit, width = ToolWidth)
        }
    }
}

/**
 * A station found: logo, name, codec and bitrate. One the app has is marked and cannot be chosen; one with
 * the name of a station in the app, in another format, is marked Similar and can be chosen.
 */
@Composable
private fun FoundRow(found: DirectoryStation, inApp: RadioStation?, similar: RadioStation?, onChoose: () -> Unit) {
    val preview = remember(found) { RadioStation(addedStationId(found), found.name, found.url, logoUrl = found.favicon) }
    ListRow(
        Modifier.fillMaxWidth().clickable(enabled = inApp == null, role = Role.Button, onClick = onChoose),
        height = 72.dp,
    ) {
        Row(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StationLogo(preview, Modifier.size(LogoSize))
            Column(Modifier.weight(1f)) {
                Text(found.name.trim(), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(found.codec, found.bitrate.takeIf { it > 0 }?.let { "$it kbit/s" }, found.countrycode).joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (inApp != null) {
                Text(
                    stringResource(R.string.station_in_app),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (similar != null) {
                Text(
                    stringResource(R.string.station_similar, similar.name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp),
                )
            }
        }
    }
}

/** One station found: its name to change, Test, and Save once it plays. */
@Composable
private fun ChosenStation(
    found: DirectoryStation,
    editor: StationEditor,
    tester: StationTester,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier,
) {
    val name = rememberSaveable(found.uuid, saver = TextFieldState.Saver) { TextFieldState(found.name.trim()) }
    val typedName = name.text.toString()
    val test by tester.state.collectAsStateWithLifecycle()
    val station = remember(found, typedName) { stationToSave(found, typedName) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LauncherTextField(
            state = name,
            label = stringResource(R.string.station_name),
            modifier = Modifier.fillMaxWidth(),
            // Done closes the keyboard, which covers Test and Save.
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            onKeyboardAction = {
                keyboard?.hide()
                focusManager.clearFocus()
            },
        )
        Text(
            listOfNotNull(found.codec, found.bitrate.takeIf { it > 0 }?.let { "$it kbit/s" }, found.countrycode).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.fillMaxWidth()) {
            val t = test
            Notice(
                if (station == null) {
                    stringResource(R.string.station_test_not_https)
                } else when (t) {
                    TestState.Idle -> stringResource(R.string.station_test_note)
                    TestState.Trying -> stringResource(R.string.station_test_trying)
                    TestState.Plays -> stringResource(R.string.station_test_plays)
                    is TestState.Failed -> stringResource(
                        when (t.problem) {
                            StreamProblem.NOT_HTTPS -> R.string.station_test_not_https
                            StreamProblem.NO_ANSWER -> R.string.station_test_no_answer
                            StreamProblem.NOT_AUDIO -> R.string.station_test_not_audio
                        },
                    )
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LauncherButton(stringResource(R.string.station_back_to_results), onBack)
            LauncherButton(
                stringResource(if (test == TestState.Trying || test == TestState.Plays) R.string.station_test_again else R.string.station_test),
                onClick = {
                    station ?: return@LauncherButton
                    editor.countClick(found)
                    tester.start(station.streamUrl)
                },
                enabled = station != null,
            )
            LauncherButton(
                stringResource(R.string.station_save),
                onClick = {
                    station ?: return@LauncherButton
                    editor.save(station)
                    onSaved()
                },
                enabled = station != null && test == TestState.Plays,
            )
        }
    }
}
