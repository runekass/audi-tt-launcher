package no.kasseth.ttlauncher.feature.road

import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadTilesTest {
    /** The middle of a tile near Mastemyr. */
    private val lat = 59.83
    private val lon = 10.86
    private val here = Tile.of(lat, lon)

    @Test
    fun withoutAHeadingOnlyTheTilesNearTheCar() {
        assertEquals(setOf(here), roadTiles(lat, lon, null))
    }

    @Test
    fun theTileAheadIsFetchedEarly() {
        assertEquals(setOf(here, Tile(here.row + 1, here.col)), roadTiles(lat, lon, 0.0))
        assertEquals(setOf(here, Tile(here.row, here.col + 1)), roadTiles(lat, lon, 90.0))
        assertEquals(setOf(here, Tile(here.row - 1, here.col)), roadTiles(lat, lon, 180.0))
    }

    @Test
    fun noTileIsSteppedOverWhereTilesAreNarrow() {
        // In Finnmark a tile is about 1.5 km wide.
        val tiles = roadTiles(71.0, 25.78, 90.0)
        val columns = tiles.map { it.col }.distinct().sorted()
        assertTrue(columns.size >= 2)
        assertEquals((columns.first()..columns.last()).toList(), columns)
    }

    private val north = RoadLink(
        id = "T", sequence = 1, from = 0.0, to = 1.0, startNode = "a", endNode = "b", kind = LinkKind.ROAD,
        category = RoadCategory.E, road = "E6", street = null, points = listOf(GeoPoint(lat, lon), GeoPoint(lat + 0.1, lon)),
    )

    private fun onNorth(offset: Double, certainty: Certainty) = RoadPosition(north, offset, true, 22f, certainty, 5.0, 0L)

    @Test
    fun inATunnelTheLimitsFollowTheEstimatedPosition() {
        // The last GPS position is at the mouth; the car is estimated 6 km further north, over two tiles on.
        val wanted = limitTiles(onNorth(6_000.0, Certainty.ESTIMATED), lat, lon)
        assertEquals(Tile.of(lat + 6_000 / 111_195.0, lon), wanted.center)
        assertTrue(wanted.center.row > here.row + 1)
        assertTrue(Tile(wanted.center.row, here.col) in wanted.around)
    }

    @Test
    fun withAGpsPositionTheLimitsAreLoadedWhereItIsAndAhead() {
        val wanted = limitTiles(onNorth(0.0, Certainty.SURE), lat, lon)
        assertEquals(here, wanted.center)
        assertEquals(setOf(here, Tile(here.row + 1, here.col)), wanted.around)
        // Unsure of the road, or without one, its heading is not trusted.
        assertEquals(setOf(here), limitTiles(onNorth(0.0, Certainty.UNSURE), lat, lon).around)
        assertEquals(setOf(here), limitTiles(null, lat, lon).around)
    }

    @Test
    fun aLoadIsNotStartedOverWhileItCoversWhatIsNeeded() {
        val ahead = LimitTiles(here, setOf(here, Tile(here.row + 1, here.col)))
        assertTrue(ahead.covers(LimitTiles(here, setOf(here))))
        assertFalse(LimitTiles(here, setOf(here)).covers(ahead))
        assertFalse(ahead.covers(LimitTiles(Tile(here.row + 1, here.col), setOf(here))))
    }
}
