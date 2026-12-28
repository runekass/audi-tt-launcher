package no.kasseth.ttlauncher.feature.maps

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.ui.theme.BarTextButton
import no.kasseth.ttlauncher.ui.theme.HomeButton
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.ListRow
import no.kasseth.ttlauncher.ui.theme.TabTitle

/**
 * What the dock's Navigation button opens: the route under way with its End button, searching for a
 * place (typing waits for "I am parked"), the recent places one tap from a route, and the navigation
 * apps. [route] is the name of the place guided to, or null. [budget] is null while loading.
 */
@Composable
fun NavigationScreen(
    route: String?,
    recent: List<Place>,
    budget: RouteBudget?,
    termsAccepted: Boolean,
    voice: Boolean,
    onVoice: (Boolean) -> Unit,
    onGo: (Place) -> Unit,
    onRename: (Place) -> Unit,
    onEnd: () -> Unit,
    onSearch: () -> Unit,
    onTerms: () -> Unit,
    onApps: () -> Unit,
    onHome: () -> Unit,
) {
    BackHandler(onBack = onHome)
    Column(modifier = Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header(onHome) {
            TabTitle(stringResource(R.string.dock_navigation))
            Spacer(Modifier.weight(1f))
            if (budget != null) {
                Text(
                    stringResource(R.string.navigation_routes_used, budget.used, "%,d".format(FreeRoutesPerMonth)),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (budget.low) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LazyColumn {
            if (route != null) {
                item {
                    ListRow(Modifier.fillMaxWidth()) {
                        RowIcon(R.drawable.ic_navigation)
                        RowText(stringResource(R.string.navigation_route_to, route), Modifier.weight(1f))
                        BarTextButton(stringResource(R.string.navigation_end), onEnd)
                    }
                }
            }
            if (!termsAccepted) {
                item {
                    ListRow(Modifier.fillMaxWidth()) {
                        RowText(stringResource(R.string.navigation_terms_needed), Modifier.weight(1f))
                        BarTextButton(stringResource(R.string.navigation_terms_read), onTerms)
                    }
                }
            }
            item {
                ListRow(Modifier.fillMaxWidth().clickable(onClick = onSearch)) {
                    RowIcon(R.drawable.ic_search)
                    RowText(stringResource(R.string.navigation_search), Modifier.weight(1f))
                }
            }
            item {
                ListRow(Modifier.fillMaxWidth().clickable(onClick = onApps)) {
                    RowIcon(R.drawable.ic_apps)
                    RowText(stringResource(R.string.navigation_apps), Modifier.weight(1f))
                }
            }
            item {
                // The same as the voice button on the map while a route runs.
                ListRow(Modifier.fillMaxWidth()) {
                    RowIcon(if (voice) R.drawable.ic_volume_on else R.drawable.ic_volume_off)
                    RowText(stringResource(R.string.navigation_voice), Modifier.weight(1f))
                    BarTextButton(stringResource(R.string.navigation_voice_on), { onVoice(true) }, chosen = voice)
                    BarTextButton(stringResource(R.string.navigation_voice_off), { onVoice(false) }, chosen = !voice)
                }
            }
            item {
                Text(
                    stringResource(R.string.navigation_recent),
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (recent.isEmpty()) {
                item { Note(stringResource(R.string.navigation_recent_none)) }
            }
            items(recent, key = { it.key }) { place -> PlaceRow(place, onGo, onRename) }
            item { Note(stringResource(R.string.navigation_explanation), Modifier.padding(top = 16.dp)) }
        }
    }
}

/**
 * A text field for a place or address, and what Google finds as suggestions, or Android's address lookup
 * as places with a Go button when Google cannot be used. The results come while typing, once it pauses
 * ([typedSearch]); Search looks up at once and puts the keyboard away. Choosing a suggestion starts the
 * route at once, under the words typed. Google's logo shows while Google answers, from the moment the
 * screen opens. Only open while parked. This screen never shows a map: Google's text may not be shown
 * with one.
 */
@Composable
fun PlaceSearchScreen(
    search: PlaceSearch,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var query by rememberSaveable { mutableStateOf("") }
    // Null before the first search.
    var results by remember { mutableStateOf<PlaceResults?>(null) }
    var searching by remember { mutableStateOf(false) }
    var unreachable by remember { mutableStateOf(false) }
    val fallback by search.fallback.collectAsState()
    val google = fallback == null && search.usesGoogle
    val unnamed = stringResource(R.string.places_unnamed)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val keyboard = LocalSoftwareKeyboardController.current
    // One lookup at a time: a newer one, typed or asked for, replaces the one still running.
    var lookup by remember { mutableStateOf<Job?>(null) }
    val lookUp = { text: String, wait: Long ->
        lookup?.cancel()
        lookup = scope.launch {
            delay(wait)
            searching = true
            unreachable = false
            results = search.find(text)
            searching = false
        }
    }
    val choose = { suggestion: Suggestion ->
        lookup?.cancel()
        lookup = scope.launch {
            searching = true
            unreachable = false
            when (val choice = search.choose(suggestion, query, unnamed)) {
                is PlaceChoice.Found -> onGo(choice.place)
                PlaceChoice.Unreachable -> unreachable = true
                // Google refused: the same words go to the address lookup at once.
                PlaceChoice.Fallback -> results = search.find(query.trim())
            }
            searching = false
        }
    }
    val valid = query.isNotBlank()
    val run = {
        if (valid) {
            // Out of the way, so every result shows.
            keyboard?.hide()
            lookUp(query.trim(), 0L)
        }
    }
    val type = { typed: String ->
        query = typed
        val text = typedSearch(typed)
        if (text != null) {
            lookUp(text, TypingPauseMillis)
        } else {
            // Too short to search: what was found for longer text no longer fits.
            lookup?.cancel()
            searching = false
            unreachable = false
            results = null
        }
    }

    // At the top of the screen, so the keyboard does not cover the field.
    Column(modifier = Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header(onHome) {
            TabTitle(stringResource(R.string.dock_navigation), selected = false, onClick = onBack)
            OutlinedTextField(
                value = query,
                onValueChange = { if (it.length <= DESTINATION_ADDRESS_MAX && it != query) type(it) },
                modifier = Modifier.weight(1f).focusRequester(focus),
                label = { Text(stringResource(R.string.navigation_search_field)) },
                textStyle = MaterialTheme.typography.titleLarge,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { run() }),
            )
            LauncherButton(stringResource(R.string.navigation_search_button), { run() }, enabled = valid)
        }
        if (google || fallback != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val reason = when (fallback) {
                    PlaceFallback.REFUSED -> R.string.places_fallback_refused
                    PlaceFallback.BUDGET -> R.string.places_fallback_budget
                    else -> null
                }
                if (reason != null) Note(stringResource(reason), Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                if (google) GoogleMapsLogo()
            }
        }
        val found = results
        val count = when (found) {
            is PlaceResults.Google -> found.suggestions.size
            is PlaceResults.Lookup -> found.places?.size
            null -> null
        }
        when {
            // The places found so far stay while the next lookup runs, so the list does not flicker.
            searching && (count == null || count == 0) -> Note(stringResource(R.string.navigation_searching))
            unreachable -> Note(stringResource(R.string.navigation_problem_unreachable))
            found is PlaceResults.Lookup && found.places == null -> Note(stringResource(R.string.navigation_search_failed))
            count == 0 -> Note(stringResource(R.string.navigation_search_none))
            found is PlaceResults.Google -> LazyColumn {
                items(found.suggestions, key = { it.placeId }) { suggestion -> SuggestionRow(suggestion, choose) }
            }
            found is PlaceResults.Lookup -> LazyColumn {
                items(found.places.orEmpty(), key = { it.key }) { place -> PlaceRow(place, onGo, onRename = null) }
            }
        }
    }
}

/**
 * Google's official Google Maps logo, unchanged, [height] high (16-19 dp) with the clear space Google
 * asks for: 10 dp at the sides and top, 5 dp below. TalkBack reads it as "Google Maps".
 */
@Composable
fun GoogleMapsLogo(modifier: Modifier = Modifier, height: Dp = 18.dp) {
    Image(
        painterResource(R.drawable.google_maps_logo_white),
        contentDescription = stringResource(R.string.google_maps),
        modifier = modifier
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 5.dp)
            .height(height)
            .aspectRatio(GoogleMapsLogoRatio),
    )
}

/** The logo files are 98 by 18 at mdpi. */
private const val GoogleMapsLogoRatio = 98f / 18f

/** Google's text for a suggestion, shown here only; a tap starts the route. */
@Composable
private fun SuggestionRow(suggestion: Suggestion, onChoose: (Suggestion) -> Unit) {
    ListRow(Modifier.fillMaxWidth().clickable { onChoose(suggestion) }, height = 64.dp) {
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(suggestion.main, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            suggestion.secondary?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BarTextButton(stringResource(R.string.navigation_go), { onChoose(suggestion) })
    }
}

@Composable
private fun Header(onHome: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeButton(onHome)
        content()
    }
}

/**
 * The name, with the rest of the address under it; a tap anywhere on the row starts the route. A place
 * found through Google shows only its label, with a small Google Maps mark. [onRename], if given, adds
 * a Rename button.
 */
@Composable
private fun PlaceRow(place: Place, onGo: (Place) -> Unit, onRename: ((Place) -> Unit)?) {
    ListRow(Modifier.fillMaxWidth().clickable { onGo(place) }, height = 64.dp) {
        if (place.fromGoogle) {
            Row(Modifier.weight(1f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    place.name,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                GoogleMapsLogo(height = 16.dp)
            }
        } else {
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(place.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (place.address != place.name) {
                    Text(
                        place.address,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (onRename != null) BarTextButton(stringResource(R.string.navigation_rename), { onRename(place) })
        BarTextButton(stringResource(R.string.navigation_go), { onGo(place) })
    }
}

@Composable
private fun RowIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(28.dp))
    Spacer(Modifier.width(12.dp))
}

@Composable
private fun RowText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun NavigationScreenPreview() {
    LauncherTheme {
        NavigationScreen(
            route = "Jernbanetorget",
            recent = listOf(
                Place("Moa", "", placeId = "preview-1"),
                Place("Moa 2", "", placeId = "preview-2"),
                Place("Jernbanetorget", "Jernbanetorget, 0154 Oslo"),
                Place("Holmenkollen", "Kongeveien 5, 0787 Oslo"),
            ),
            budget = RouteBudget("2026-12", used = 12),
            termsAccepted = false,
            voice = true,
            onVoice = {},
            onGo = {},
            onRename = {},
            onEnd = {},
            onSearch = {},
            onTerms = {},
            onApps = {},
            onHome = {},
        )
    }
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun NavigationScreenEmptyPreview() {
    LauncherTheme {
        NavigationScreen(
            route = null,
            recent = emptyList(),
            budget = RouteBudget("2026-12", used = 950),
            termsAccepted = true,
            voice = false,
            onVoice = {},
            onGo = {},
            onRename = {},
            onEnd = {},
            onSearch = {},
            onTerms = {},
            onApps = {},
            onHome = {},
        )
    }
}
