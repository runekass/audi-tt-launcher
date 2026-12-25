package no.kasseth.ttlauncher.feature.road

import no.kasseth.ttlauncher.feature.speed.Tile
import org.junit.Assert.assertEquals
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
}
