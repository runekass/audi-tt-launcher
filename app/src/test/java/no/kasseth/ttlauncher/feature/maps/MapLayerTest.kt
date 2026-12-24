package no.kasseth.ttlauncher.feature.maps

import org.junit.Assert.assertEquals
import org.junit.Test

class MapLayerTest {
    @Test
    fun `the stored kind of map is read back, and anything else is the default map`() {
        assertEquals(MapLayer.SATELLITE, mapLayerOf(MapLayer.SATELLITE.name))
        assertEquals(MapLayer.DEFAULT, mapLayerOf(null))
        assertEquals(MapLayer.DEFAULT, mapLayerOf("TERRAIN"))
    }
}
