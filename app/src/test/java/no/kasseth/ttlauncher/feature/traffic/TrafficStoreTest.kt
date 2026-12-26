package no.kasseth.ttlauncher.feature.traffic

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrafficStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val box = trafficBox(63.553, 10.237)

    private fun TrafficStore.download(text: String): File = downloadFile().also { it.writeText(text) }

    @Test
    fun goodAnswerIsSavedAndReadBack() {
        val store = TrafficStore(folder.newFolder("messages"))
        assertNull(store.load())
        val answer = store.receive(store.download(sample("night_closure")), box, fetchedAt = 1_000L)
        assertTrue(answer is SituationAnswer.Messages)
        val copy = TrafficStore(folder.root.resolve("messages")).load()!!
        assertEquals(1_000L, copy.fetchedAt)
        assertEquals(box.encode(), copy.box.encode())
        assertEquals(2, copy.messages.size)
    }

    @Test
    fun brokenAnswerKeepsTheLastGoodCopy() {
        val dir = folder.newFolder("messages")
        val store = TrafficStore(dir)
        store.receive(store.download(sample("night_closure")), box, fetchedAt = 1_000L)
        val cut = sample("accident").let { it.substring(0, it.length / 2) }
        val broken = store.download(cut)
        assertSame(SituationAnswer.Broken, store.receive(broken, box, fetchedAt = 2_000L))
        assertFalse("thrown away", broken.exists())
        val error = store.download("<?xml version=\"1.0\"?><ows:ExceptionReport/>")
        assertSame(SituationAnswer.Broken, store.receive(error, box, fetchedAt = 3_000L))
        val copy = store.load()!!
        assertEquals("the old copy, with its own age", 1_000L, copy.fetchedAt)
        assertEquals(2, copy.messages.size)
    }

    @Test
    fun emptyValidAnswerReplacesTheCopy() {
        val store = TrafficStore(folder.newFolder("messages"))
        store.receive(store.download(sample("night_closure")), box, fetchedAt = 1_000L)
        store.receive(store.download("""{"type":"FeatureCollection","features":[],"numberMatched":0,"numberReturned":0}"""), box, fetchedAt = 2_000L)
        val copy = store.load()!!
        assertEquals(2_000L, copy.fetchedAt)
        assertTrue(copy.messages.isEmpty())
    }

    @Test
    fun lookupsAreKeptOnDiskAndFailuresAreNot() = runBlocking {
        val dir = folder.newFolder("refs")
        val asked = mutableListOf<String>()
        var online = false
        val answer = """{"vegsystemreferanse": {"vegsystem": {"vegkategori": "F", "fase": "V", "nummer": 715},
            "strekning": {"strekning": 3, "delstrekning": 1, "arm": false, "retning": "MED", "meter": 3712.0}}, "kommune": 5054}"""
        val fetch: suspend (String) -> String? = { url -> asked += url; if (online) answer else null }
        val cache = RoadRefCache(dir, fetch, wallClock = { 10_000L })
        cache.loadSaved()
        assertFalse(cache.lookUpRef(72360, 0.5))
        assertFalse("a failure is not remembered", cache.hasRef(72360, 0.5))
        online = true
        assertTrue(cache.lookUpRef(72360, 0.5))
        assertEquals(RoadRef("FV715", 50, 3, 1, 3712.0), cache.ref(72360, 0.5))

        val again = RoadRefCache(dir, fetch, wallClock = { 20_000L })
        again.loadSaved()
        assertEquals(RoadRef("FV715", 50, 3, 1, 3712.0), again.ref(72360, 0.5))
        assertEquals("read from disk, not asked again", 2, asked.size)

        val stale = RoadRefCache(dir, fetch, wallClock = { 10_000L + RoadRefCacheMillis + 1 })
        stale.loadSaved()
        assertFalse("old lookups are asked again", stale.hasRef(72360, 0.5))
    }
}
