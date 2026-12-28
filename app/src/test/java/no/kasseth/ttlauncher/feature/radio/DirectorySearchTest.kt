package no.kasseth.ttlauncher.feature.radio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.stationLists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DirectorySearchTest {
    private val scope = TestScope(StandardTestDispatcher())

    private fun found(name: String) = DirectoryStation(uuid = name, name = name, url = "https://$name.example/live".replace(" ", ""))
    private fun answer(vararg names: String) = DirectoryAnswer.Found(names.map(::found))

    /** Answers each search when the test says so, in any order. */
    private class Directory {
        val asked = mutableListOf<Pair<String, Boolean>>()
        val answers = mutableListOf<CompletableDeferred<DirectoryAnswer>>()
        suspend fun search(query: String, norwayOnly: Boolean): DirectoryAnswer {
            asked += query to norwayOnly
            val answer = CompletableDeferred<DirectoryAnswer>().also { answers += it }
            return answer.await()
        }
    }

    @Test
    fun `a late answer to an older search does not replace a newer one`() {
        val directory = Directory()
        val search = DirectorySearch(directory::search, scope)
        search.search("rock")
        scope.runCurrent()
        search.search("jazz")
        scope.runCurrent()
        directory.answers[1].complete(answer("Jazz"))
        scope.runCurrent()
        directory.answers[0].complete(answer("Rock"))
        scope.runCurrent()
        assertEquals(SearchState.Done(answer("Jazz"), "jazz"), search.state.value)
    }

    @Test
    fun `a search that cannot be stopped still does not replace a newer one`() {
        val late = CompletableDeferred<DirectoryAnswer>()
        var calls = 0
        val search = DirectorySearch({ q, _ ->
            if (calls++ == 0) withContext(NonCancellable) { late.await() } else answer(q)
        }, scope)
        search.search("rock")
        scope.runCurrent()
        search.search("jazz")
        scope.runCurrent()
        late.complete(answer("Rock"))
        scope.runCurrent()
        assertEquals(SearchState.Done(answer("jazz"), "jazz"), search.state.value)
    }

    @Test
    fun `a new search shows Searching until its own answer comes`() {
        val directory = Directory()
        val search = DirectorySearch(directory::search, scope)
        search.search("rock")
        scope.runCurrent()
        directory.answers[0].complete(answer("Rock"))
        scope.runCurrent()
        search.search("jazz")
        assertEquals(SearchState.Searching, search.state.value)
    }

    @Test
    fun `choosing a country after a search searches again with the same words`() {
        val directory = Directory()
        val search = DirectorySearch(directory::search, scope)
        search.search("  radio rock ")
        scope.runCurrent()
        search.setNorwayOnly(false)
        scope.runCurrent()
        search.setNorwayOnly(false)
        search.setNorwayOnly(true)
        scope.runCurrent()
        assertEquals(listOf("radio rock" to true, "radio rock" to false, "radio rock" to true), directory.asked)
        directory.answers[2].complete(answer("Radio Rock"))
        directory.answers[1].complete(answer("World Rock"))
        scope.runCurrent()
        assertEquals(SearchState.Done(answer("Radio Rock"), "radio rock"), search.state.value)
    }

    @Test
    fun `choosing a country before any search only chooses it`() {
        val directory = Directory()
        val search = DirectorySearch(directory::search, scope)
        search.setNorwayOnly(false)
        search.search("   ")
        scope.runCurrent()
        assertEquals(emptyList<Pair<String, Boolean>>(), directory.asked)
        assertEquals(false, search.norwayOnly.value)
        assertEquals(SearchState.Idle, search.state.value)
        search.search("jazz")
        scope.runCurrent()
        assertEquals(listOf("jazz" to false), directory.asked)
    }

    @Test
    fun `names are compared without case, spaces, dashes and endings in brackets`() {
        assertEquals("radiorock", nameKey("Radio Rock (NO)"))
        assertEquals("radiorock", nameKey(" radio-rock "))
        assertEquals("p4norge", nameKey("P4 Norge (AAC HQ) [128k]"))
        assertEquals("p4lydenavnorge", nameKey("P4 – Lyden av Norge"))
        assertEquals("(no)", nameKey("(NO)"))
    }

    @Test
    fun `the same name in another format is similar, the same stream is in the app`() {
        val rock = RadioStation("radio-rock", "Radio Rock", "https://live-bauerno.sharp-stream.com/radiorock_no_aac")
        val jazz = RadioStation("nrk-jazz", "NRK Jazz", "https://lyd.nrk.no/icecast/aac/high/x/jazz")
        val lists = stationLists(listOf(rock, jazz), emptyList(), setOf("nrk-jazz"))
        val rockMp3 = DirectoryStation("u1", "Radio Rock (NO)", "https://live-bauerno.sharp-stream.com/radiorock_no_mp3")
        val rockAac = DirectoryStation("u2", "Radio Rock Norway AAC", "https://live-bauerno.sharp-stream.com/radiorock_no_aac")
        val jazzMp3 = DirectoryStation("u3", "NRK-Jazz", "https://lyd.nrk.no/nrk_radio_jazz_mp3_h")
        assertEquals(rock, similarInApp(rockMp3, lists))
        assertNull(similarInApp(rockAac, lists))
        assertEquals(rock, alreadyInApp(rockAac, lists))
        assertEquals(jazz, similarInApp(jazzMp3, lists))
        assertNull(similarInApp(DirectoryStation("u4", "Radio Rocket", "https://x.example/a"), lists))
    }
}
