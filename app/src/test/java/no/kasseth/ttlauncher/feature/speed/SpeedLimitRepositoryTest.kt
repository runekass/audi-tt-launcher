package no.kasseth.ttlauncher.feature.speed

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedLimitRepositoryTest {
    private val tile = Tile(3000, 250)

    private fun answer(id: Long, kmh: Int, returned: Int = 1, next: String = "next-token") = """
        {"objekter": [{"id": $id, "egenskaper": [{"id": 2021, "verdi": $kmh}],
                       "geometri": {"wkt": "LINESTRING (60.0 10.0, 60.01 10.0)"}}],
         "metadata": {"returnert": $returned, "sidestørrelse": 1, "neste": {"start": "$next"}}}
    """

    private class FakeNet(var answers: (String) -> String?) {
        val asked = mutableListOf<String>()
        suspend fun fetch(url: String): String? = answers(url).also { asked += url }
    }

    private fun temporaryDir(): File = Files.createTempDirectory("nvdb").toFile().apply { deleteOnExit() }

    private val noObjects = """{"objekter": [], "metadata": {"returnert": 0, "sidestørrelse": 800}}"""

    @Test
    fun fetchesEveryPage() = runTest {
        val net = FakeNet { url ->
            when {
                "/721?" in url -> noObjects
                "start=" in url -> answer(2, 50, returned = 0)
                else -> answer(1, 80)
            }
        }
        val repository = SpeedLimitRepository(null, net::fetch) { 0L }
        val limits = repository.load(tile, setOf(tile)) as Limits.Ready
        assertEquals(listOf(80, 50), limits.stretches.map { it.kmh })
        assertEquals(3, net.asked.size)
    }

    @Test
    fun fetchesTheVariableLimitsToo() = runTest {
        val variable = """
            {"objekter": [{"id": 9, "egenskaper": [{"id": 7023, "verdi": 30}, {"id": 7016, "verdi": "Skole"}],
                           "geometri": {"wkt": "LINESTRING (60.0 10.0, 60.01 10.0)"}}],
             "metadata": {"returnert": 1, "sidestørrelse": 800}}
        """
        val net = FakeNet { url -> if ("/721?" in url) variable else answer(1, 50, returned = 0) }
        val limits = SpeedLimitRepository(null, net::fetch) { 0L }.load(tile, setOf(tile)) as Limits.Ready
        assertEquals(VariableKind.SCHOOL, limits.stretches.single { it.id == 9L }.rule!!.kind)
    }

    @Test
    fun withoutTheVariableLimitsTheTileFails() = runTest {
        val net = FakeNet { url -> if ("/721?" in url) null else answer(1, 50, returned = 0) }
        assertEquals(Limits.Offline, SpeedLimitRepository(null, net::fetch) { 0L }.load(tile, setOf(tile)))
    }

    @Test
    fun aFileOfTheFirstFormatIsUsedButFetchedAgain() = runTest {
        val dir = temporaryDir()
        File(dir, "${tile.row}_${tile.col}.txt").writeText("1000\n1;80;60.0 10.0,60.01 10.0\n")
        val net = FakeNet { null }
        val limits = SpeedLimitRepository(dir, net::fetch) { 2_000L }.load(tile, setOf(tile)) as Limits.Ready
        assertEquals(80, limits.stretches.single().kmh)
        assertEquals(1, net.asked.size)
    }

    @Test
    fun directionRuleAndPlacesSurviveTheFile() {
        val rule = VariableRule.fromNvdb(VariableKind.SCHOOL, "Hverdager u/ lørdag", null, null, "07:00", "17:00")
        val placements = listOf(LimitPlacement(625292, 0.1, 0.4, Travel.WITH), LimitPlacement(625293, 0.0, 1.0))
        val stretch = LimitStretch(3, 30, listOf(listOf(GeoPoint(60.0, 10.0), GeoPoint(60.01, 10.0))), Travel.AGAINST, rule, placements)
        val (fetchedAt, stretches) = decodeTileText(encodeTile(5L, listOf(stretch)).lines())!!
        assertEquals(5L, fetchedAt)
        assertEquals(stretch, stretches.single())
        val unplaced = stretch.copy(placements = emptyList())
        assertEquals(unplaced, decodeTileText(encodeTile(5L, listOf(unplaced)).lines())!!.second.single())
    }

    @Test
    fun aFileWithoutPlacesIsUsedButFetchedAgain() = runTest {
        val dir = temporaryDir()
        File(dir, "${tile.row}_${tile.col}.txt").writeText("2;1000\n1;80;B;-;60.0 10.0,60.01 10.0\n")
        val net = FakeNet { null }
        val limits = SpeedLimitRepository(dir, net::fetch) { 2_000L }.load(tile, setOf(tile)) as Limits.Ready
        assertEquals(80, limits.stretches.single().kmh)
        assertTrue(limits.stretches.single().placements.isEmpty())
        assertEquals(1, net.asked.size)
    }

    @Test
    fun offlineWithNothingSaved() = runTest {
        val repository = SpeedLimitRepository(null, { null }) { 0L }
        assertEquals(Limits.Offline, repository.load(tile, setOf(tile)))
    }

    @Test
    fun savedTileIsUsedAfterRestartWithoutAsking() = runTest {
        val dir = temporaryDir()
        var time = 1_000L
        SpeedLimitRepository(dir, { answer(1, 80, returned = 0) }) { time }.load(tile, setOf(tile))
        time += FreshForMillis - 1
        val net = FakeNet { null }
        val limits = SpeedLimitRepository(dir, net::fetch) { time }.load(tile, setOf(tile)) as Limits.Ready
        assertEquals(80, limits.stretches.single().kmh)
        assertTrue(net.asked.isEmpty())
    }

    @Test
    fun oldTileIsAskedForAgainButUsedWhileOffline() = runTest {
        val dir = temporaryDir()
        var time = 1_000L
        SpeedLimitRepository(dir, { answer(1, 80, returned = 0) }) { time }.load(tile, setOf(tile))
        time += FreshForMillis + 1
        val net = FakeNet { null }
        val limits = SpeedLimitRepository(dir, net::fetch) { time }.load(tile, setOf(tile)) as Limits.Ready
        assertEquals(80, limits.stretches.single().kmh)
        assertEquals(1, net.asked.size)
    }

    @Test
    fun tileOlderThanAMonthIsNotUsed() = runTest {
        val dir = temporaryDir()
        var time = 1_000L
        SpeedLimitRepository(dir, { answer(1, 80, returned = 0) }) { time }.load(tile, setOf(tile))
        time += UsableForMillis + 1
        assertEquals(Limits.Offline, SpeedLimitRepository(dir, { null }) { time }.load(tile, setOf(tile)))
    }

    @Test
    fun failedTileIsNotAskedForAgainAtOnce() = runTest {
        var time = 0L
        val net = FakeNet { null }
        val repository = SpeedLimitRepository(null, net::fetch) { time }
        repository.load(tile, setOf(tile))
        time += RetryAfterMillis - 1
        repository.load(tile, setOf(tile))
        assertEquals(1, net.asked.size)
        time += 2
        repository.load(tile, setOf(tile))
        assertEquals(2, net.asked.size)
    }

    @Test
    fun aStretchInTwoTilesIsCountedOnce() = runTest {
        val repository = SpeedLimitRepository(null, { answer(7, 60, returned = 0) }) { 0L }
        val limits = repository.load(tile, setOf(tile, Tile(3001, 250))) as Limits.Ready
        assertEquals(1, limits.stretches.size)
    }

    @Test
    fun damagedFileIsIgnored() {
        assertEquals(null, decodeStretches(listOf("1;80;B;-;60.0 10.0,60.01"), placed = false))
        assertEquals(null, decodeStretches(listOf("1;80;B;S/9/-/-/-/-;60.0 10.0,60.01 10.0"), placed = false))
        assertEquals(null, decodeStretches(listOf("1;80;B;-;60.0 10.0,60.01 10.0;5 0.1 x W")))
        val text = encodeTile(5L, listOf(LimitStretch(1, 80, listOf(listOf(GeoPoint(60.0, 10.0), GeoPoint(60.01, 10.0))))))
        assertEquals(80, decodeStretches(text.lines().drop(1))!!.single().kmh)
    }
}
