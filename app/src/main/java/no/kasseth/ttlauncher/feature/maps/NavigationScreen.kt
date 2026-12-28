package no.kasseth.ttlauncher.feature.maps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndSelectAll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.LauncherTheme

/**
 * What the dock's Navigation button opens, in the place search's glass look: the route under way with its
 * End button, searching for a place (typing waits for "I am parked"), the recent places, where a tap on the
 * row starts the route, then the navigation apps and the voice. [route] is the name of the place guided to,
 * or null. [budget] is null while loading; it shows in the strip at the bottom.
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
    val look = rememberPlaceLook()
    PlaceScreen(
        onHome = onHome,
        field = null,
        list = {
            LazyColumn(Modifier.weight(1f)) {
                if (route != null) {
                    item {
                        PlaceListRow(
                            stringResource(R.string.navigation_route_to, route),
                            onClick = null,
                            icon = R.drawable.ic_navigation,
                            iconTint = look.searchIcon,
                        ) { PlaceRowButton(stringResource(R.string.navigation_end), onEnd, width = 160.dp) }
                    }
                }
                if (!termsAccepted) {
                    item {
                        PlaceListRow(stringResource(R.string.navigation_terms_needed), onClick = onTerms, icon = null) {
                            PlaceRowButton(stringResource(R.string.navigation_terms_read), onTerms)
                        }
                    }
                }
                item {
                    PlaceListRow(
                        stringResource(R.string.navigation_search),
                        onClick = onSearch,
                        icon = R.drawable.ic_search,
                        iconTint = look.searchIcon,
                    )
                }
                // The recent places right under the search, so they are at hand; then the apps and the voice.
                item { PlaceNote(stringResource(R.string.navigation_recent), Modifier.padding(top = 8.dp), height = 40.dp) }
                if (recent.isEmpty()) {
                    item { PlaceNote(stringResource(R.string.navigation_recent_none)) }
                }
                itemsIndexed(recent, key = { _, place -> place.key }) { _, place ->
                    PlaceRow(place, onGo, onRename)
                }
                item {
                    PlaceListRow(
                        stringResource(R.string.navigation_apps),
                        onClick = onApps,
                        icon = R.drawable.ic_apps,
                        iconTint = look.searchIcon,
                    )
                }
                item {
                    // The same as the voice button on the map while a route runs.
                    PlaceListRow(
                        stringResource(R.string.navigation_voice),
                        onClick = null,
                        icon = if (voice) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
                        iconTint = look.searchIcon,
                    ) {
                        PlaceRowButton(stringResource(R.string.navigation_voice_on), { onVoice(true) }, lit = voice)
                        PlaceRowButton(stringResource(R.string.navigation_voice_off), { onVoice(false) }, lit = !voice)
                    }
                }
                item { PlaceNote(stringResource(R.string.navigation_explanation), Modifier.padding(vertical = 8.dp)) }
            }
        },
        strip = budget?.let {
            {
                Text(
                    stringResource(R.string.navigation_routes_used, it.used, "%,d".format(FreeRoutesPerMonth)),
                    modifier = Modifier.padding(start = 63.dp, top = 8.dp, bottom = 8.dp),
                    color = if (it.low) look.lit else look.grey,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
}

/**
 * The glass field for a place or address, and what Google finds as suggestions under it, or Android's
 * address lookup when Google cannot be used. The results come while typing, once it pauses
 * ([typedSearch]); the keyboard's Search looks up at once and puts the keyboard away. A tap on a row starts
 * the route at once, under the words typed. Google's logo stands at the start of the field while Google is
 * used ([showsGoogleLogo]), and in the strip at the bottom of the list while Google's suggestions are listed
 * ([showsGoogleLogoInStrip]). Only open while parked. This screen never
 * shows a map: Google's text may not be shown with one.
 */
@Composable
fun PlaceSearchScreen(
    search: PlaceSearch,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val field = rememberTextFieldState()
    // Null before the first search.
    var results by remember { mutableStateOf<PlaceResults?>(null) }
    var searching by remember { mutableStateOf(false) }
    var unreachable by remember { mutableStateOf(false) }
    val fallback by search.fallback.collectAsState()
    val unnamed = stringResource(R.string.places_unnamed)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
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
            val typed = field.text.toString()
            when (val choice = search.choose(suggestion, typed, unnamed)) {
                is PlaceChoice.Found -> onGo(choice.place)
                PlaceChoice.Unreachable -> unreachable = true
                // Google refused: the same words go to the address lookup at once.
                PlaceChoice.Fallback -> results = search.find(typed.trim())
            }
            searching = false
        }
    }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { typed ->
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
    }
    val run = KeyboardActionHandler {
        val text = field.text.toString().trim()
        if (text.isNotEmpty()) {
            // Either keyboard out of the way, so every result shows.
            keyboard?.hide()
            focusManager.clearFocus()
            lookUp(text, 0L)
        }
    }

    val found = results
    val count = when (found) {
        is PlaceResults.Google -> found.suggestions.size
        is PlaceResults.Lookup -> found.places?.size
        null -> null
    }
    // In the field while Google is used; in the strip only while its suggestions are listed.
    val fieldLogo = showsGoogleLogo(search.usesGoogle, found)
    val stripLogo = showsGoogleLogoInStrip(search.usesGoogle, found, unreachable)
    val reason = when (fallback) {
        PlaceFallback.REFUSED -> R.string.places_fallback_refused
        PlaceFallback.BUDGET -> R.string.places_fallback_budget
        else -> null
    }
    PlaceScreen(
        onHome = onHome,
        field = {
            PlaceField(
                state = field,
                placeholder = stringResource(R.string.navigation_search_field),
                maxLength = DESTINATION_ADDRESS_MAX,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                onKeyboardAction = run,
                modifier = Modifier.focusRequester(focus),
                googleLogo = fieldLogo,
            )
        },
        list = {
            when {
                // The places found so far stay while the next lookup runs, so the list does not flicker.
                searching && (count == null || count == 0) -> PlaceNote(stringResource(R.string.navigation_searching))
                unreachable -> PlaceNote(stringResource(R.string.navigation_problem_unreachable))
                found is PlaceResults.Lookup && found.places == null -> PlaceNote(stringResource(R.string.navigation_search_failed))
                count == 0 -> PlaceNote(stringResource(R.string.navigation_search_none))
                found is PlaceResults.Google -> LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(found.suggestions, key = { _, it -> it.placeId }) { i, suggestion ->
                        PlaceListRow(
                            suggestion.main,
                            onClick = { choose(suggestion) },
                            subtitle = suggestion.secondary,
                            last = i == found.suggestions.lastIndex,
                        )
                    }
                }
                found is PlaceResults.Lookup -> LazyColumn(Modifier.weight(1f)) {
                    val places = found.places.orEmpty()
                    itemsIndexed(places, key = { _, it -> it.key }) { i, place ->
                        PlaceRow(place, onGo, onRename = null, last = i == places.lastIndex)
                    }
                }
            }
        },
        strip = when {
            stripLogo -> { { StripSpacer(); GoogleMapsLogo() } }
            reason != null -> { { PlaceStripNote(stringResource(reason)) } }
            else -> null
        },
    )
}

/**
 * Renaming a recent place, in the same look: the glass field with the name chosen, and Save and Cancel as
 * rows under it. The keyboard's Done saves too. Only open while parked.
 */
@Composable
fun PlaceNameScreen(name: String, onSave: (String) -> Unit, onCancel: () -> Unit, onHome: () -> Unit) {
    BackHandler(onBack = onCancel)
    val field = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        field.setTextAndSelectAll(name)
        focus.requestFocus()
    }
    val save = { if (field.text.isNotBlank()) onSave(field.text.toString()) }
    PlaceScreen(
        onHome = onHome,
        field = {
            PlaceField(
                state = field,
                placeholder = stringResource(R.string.navigation_rename_label),
                maxLength = MaxPlaceLabelLength,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onKeyboardAction = { save() },
                modifier = Modifier.focusRequester(focus),
                icon = R.drawable.ic_edit,
            )
        },
        list = {
            PlaceListRow(stringResource(R.string.action_save), onClick = save, icon = null)
            PlaceListRow(stringResource(R.string.action_cancel), onClick = onCancel, icon = null, last = true)
        },
    )
}

/** A grey note in the strip at the bottom of the list. */
@Composable
private fun PlaceStripNote(text: String) {
    val look = rememberPlaceLook()
    Text(
        text,
        modifier = Modifier.padding(start = 63.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        color = look.grey,
        fontSize = 17.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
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

/**
 * A place: its name, with the rest of the address under it; a tap on the row starts the route. A place
 * found through Google shows only its label, with a small Google Maps mark. [onRename], if given, adds a
 * Rename button.
 */
@Composable
private fun PlaceRow(place: Place, onGo: (Place) -> Unit, onRename: ((Place) -> Unit)?, last: Boolean = false) {
    PlaceListRow(
        place.name,
        onClick = { onGo(place) },
        subtitle = place.address.takeIf { !place.fromGoogle && it.isNotBlank() && it != place.name },
        last = last,
        titleEnd = if (place.fromGoogle) { { GoogleMapsLogo(height = 16.dp) } } else null,
        trailing = onRename?.let { rename -> { PlaceRowButton(stringResource(R.string.navigation_rename), { rename(place) }) } },
    )
}

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF0A0F14)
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

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF0A0F14)
@Composable
private fun PlaceNamePreview() {
    LauncherTheme {
        PlaceNameScreen("Moa", onSave = {}, onCancel = {}, onHome = {})
    }
}

/** The same look turned to another accent. */
@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF0A0F14)
@Composable
private fun NavigationScreenAmberPreview() {
    LauncherTheme(accent = "amber") {
        NavigationScreen(
            route = null,
            recent = listOf(Place("Moa", "", placeId = "preview-1"), Place("Holmenkollen", "Kongeveien 5, 0787 Oslo")),
            budget = RouteBudget("2026-12", used = 950),
            termsAccepted = true,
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

@Preview(widthDp = 1024, heightDp = 600, showBackground = true, backgroundColor = 0xFF0A0F14)
@Composable
private fun PlaceNameVioletPreview() {
    LauncherTheme(accent = "violet") {
        PlaceNameScreen("Moa", onSave = {}, onCancel = {}, onHome = {})
    }
}
