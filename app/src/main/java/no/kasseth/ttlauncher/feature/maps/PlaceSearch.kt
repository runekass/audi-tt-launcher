package no.kasseth.ttlauncher.feature.maps

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.kasseth.ttlauncher.feature.speed.GeoPoint

/** Why the search uses Android's address lookup instead of Google. */
enum class PlaceFallback {
    /** Google refused (such as 403 or 429) or gave an answer the app could not read. */
    REFUSED,

    /** The month's Google place calls are used up. */
    BUDGET,
}

/** What one search found. */
sealed interface PlaceResults {
    /** Google's suggestions; their text may be shown in the suggestion list only. */
    data class Google(val suggestions: List<Suggestion>) : PlaceResults

    /** Android's address lookup; null when it could not be reached. */
    data class Lookup(val places: List<Place>?) : PlaceResults
}

/**
 * Whether Google's logo stands at the start of the search field, in place of the magnifier: only with
 * Google's answers, or before the first search while Google is used. Not with the address lookup's answers,
 * also when only that one search went to the lookup because Google could not be reached, nor once Google
 * refused or the month's calls are used up.
 */
fun showsGoogleLogo(usesGoogle: Boolean, results: PlaceResults?): Boolean =
    usesGoogle && (results == null || results is PlaceResults.Google)

/**
 * Whether the strip under the list shows Google's logo: only while Google's suggestions are listed, so not
 * before the first search (the field's logo is enough then), not when Google found nothing, and not while
 * a note that the chosen place [unreachable] takes the list's place.
 */
fun showsGoogleLogoInStrip(usesGoogle: Boolean, results: PlaceResults?, unreachable: Boolean): Boolean =
    usesGoogle && !unreachable && results is PlaceResults.Google && results.suggestions.isNotEmpty()

/** What choosing a Google suggestion gave. */
sealed interface PlaceChoice {
    data class Found(val place: Place) : PlaceChoice

    /** Google could not be reached: the place cannot be found right now. */
    data object Unreachable : PlaceChoice

    /** Google refused, or the month's calls are used up: the search now uses the address lookup. */
    data object Fallback : PlaceChoice
}

/**
 * One opening of the place search. Google is asked first, while [places] is set and the month's calls
 * last; one session token covers the words typed until a suggestion is chosen, and the place details
 * end it. A refusal or a broken answer switches this search to Android's address lookup at once, with a
 * short note ([fallback]); nothing is retried. Without a network, that search alone goes to the lookup.
 */
class PlaceSearch(
    private val places: GooglePlaces?,
    private val lookup: suspend (String) -> List<Place>?,
    private val takeCall: suspend (PlaceCall) -> Boolean,
    private val position: () -> GeoPoint?,
    private val recent: suspend () -> List<Place>,
    private val now: () -> Long = System::currentTimeMillis,
    private val newToken: () -> String = { UUID.randomUUID().toString() },
) {
    private val reason = MutableStateFlow(if (places == null) PlaceFallback.REFUSED else null)

    /** Null while Google is used; otherwise why not. */
    val fallback: StateFlow<PlaceFallback?> = reason.asStateFlow()

    /** Whether Google answers this search now, so its logo is shown. */
    val usesGoogle: Boolean get() = places != null && reason.value == null

    private var token: String? = null

    suspend fun find(query: String): PlaceResults {
        val google = places
        if (google == null || reason.value != null) return PlaceResults.Lookup(lookup(query))
        if (!takeCall(PlaceCall.SUGGEST)) {
            reason.value = PlaceFallback.BUDGET
            return PlaceResults.Lookup(lookup(query))
        }
        val session = token ?: newToken().also { token = it }
        return when (val answer = google.suggest(query, position(), session)) {
            is PlacesAnswer.Found -> PlaceResults.Google(answer.value)
            PlacesAnswer.Unreachable -> PlaceResults.Lookup(lookup(query))
            is PlacesAnswer.Refused, PlacesAnswer.Broken -> {
                reason.value = PlaceFallback.REFUSED
                PlaceResults.Lookup(lookup(query))
            }
        }
    }

    /**
     * The place behind [suggestion], labelled from [typed] (or [unnamed] if nothing usable was typed),
     * never with Google's text; this ends the session.
     */
    suspend fun choose(suggestion: Suggestion, typed: String, unnamed: String): PlaceChoice {
        val google = places ?: return PlaceChoice.Fallback
        val session = token
        token = null
        if (!takeCall(PlaceCall.DETAILS)) {
            reason.value = PlaceFallback.BUDGET
            return PlaceChoice.Fallback
        }
        return when (val answer = google.details(suggestion.placeId, session)) {
            is PlacesAnswer.Found -> {
                val label = labelFor(typed.ifBlank { unnamed }, answer.value.placeId, recent())
                PlaceChoice.Found(Place.google(label, answer.value, now()))
            }
            PlacesAnswer.Unreachable -> PlaceChoice.Unreachable
            is PlacesAnswer.Refused, PlacesAnswer.Broken -> {
                reason.value = PlaceFallback.REFUSED
                PlaceChoice.Fallback
            }
        }
    }
}
