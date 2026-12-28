package no.kasseth.ttlauncher.feature.radio

import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.StationLists

/** How a search of the directory is going. */
sealed interface SearchState {
    data object Idle : SearchState
    data object Searching : SearchState
    data class Done(val answer: DirectoryAnswer, val query: String) : SearchState
}

/**
 * The search on the Add a station screen. A new search cancels the one before it, so a late answer never
 * replaces a newer one. Choosing Norway or All countries after a search searches again with the same words.
 */
class DirectorySearch(
    private val search: suspend (query: String, norwayOnly: Boolean) -> DirectoryAnswer,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<SearchState>(SearchState.Idle)
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private val _norwayOnly = MutableStateFlow(true)
    val norwayOnly: StateFlow<Boolean> = _norwayOnly.asStateFlow()

    private var lastQuery: String? = null
    private var job: Job? = null
    private var generation = 0

    /** Searches for [query]; blank words are ignored. */
    fun search(query: String) {
        val words = query.trim()
        if (words.isEmpty()) return
        lastQuery = words
        run(words, _norwayOnly.value)
    }

    /** Norway or every country; after a search, the same words are searched again there. */
    fun setNorwayOnly(norwayOnly: Boolean) {
        if (_norwayOnly.value == norwayOnly) return
        _norwayOnly.value = norwayOnly
        lastQuery?.let { run(it, norwayOnly) }
    }

    private fun run(words: String, norwayOnly: Boolean) {
        job?.cancel()
        val mine = ++generation
        _state.value = SearchState.Searching
        job = scope.launch {
            val answer = search(words, norwayOnly)
            // A search whose fetch could not be stopped in time is still not shown over a newer one.
            if (mine == generation) _state.value = SearchState.Done(answer, words)
        }
    }
}

/**
 * A station in the app with the same name as [found], when it is not the same stream: "Radio Rock (NO)"
 * in the directory and the app's "Radio Rock". Null when [found] is already in the app by stream or id.
 */
fun similarInApp(found: DirectoryStation, lists: StationLists): RadioStation? {
    if (alreadyInApp(found, lists) != null) return null
    val key = nameKey(found.name).ifEmpty { return null }
    return lists.all.find { nameKey(it.name) == key }
}

/** Endings that only say where or in what format: "(NO)", "[AAC]". */
private val BracketEnding = Regex("""\s*[(\[][^()\[\]]*[)\]]\s*$""")

/** A name to compare: without letter case, spaces, dashes, and endings in brackets such as "(NO)". */
fun nameKey(name: String): String {
    var rest = name.trim()
    while (true) {
        val shorter = BracketEnding.replace(rest, "")
        if (shorter == rest || shorter.isBlank()) break
        rest = shorter
    }
    return rest.lowercase(Locale.ROOT).filterNot { it.isWhitespace() || it == '-' || it == '–' || it == '—' }
}
