package no.kasseth.ttlauncher.feature.maps

import no.kasseth.ttlauncher.core.model.DestinationConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationTest {
    @Test
    fun `addresses are sent to the map app safely encoded`() {
        assertEquals("google.navigation:q=Karl%20Johans%20gate%201%2C%20Oslo&mode=d", navigationUri(" Karl Johans gate 1, Oslo "))
        assertEquals("geo:0,0?q=Tr%C3%B8ndelag%20%26%20%C3%85s%3Fx%3D1", searchUri("Trøndelag & Ås?x=1"))
    }

    @Test
    fun `a route handed to Google Maps goes to the place itself when its position is known`() {
        assertEquals("google.navigation:q=59.9633,10.6681&mode=d", navigationUri(Place("Holmenkollen", "Oslo", 59.9633, 10.6681)))
        assertEquals("google.navigation:q=Storgata%201&mode=d", navigationUri(Place("Home", "Storgata 1")))
    }

    @Test
    fun `the address is the name when none is given`() {
        assertEquals(DestinationConfig("Storgata 1", "Storgata 1"), destinationOf("  ", " Storgata 1 "))
        assertEquals(DestinationConfig("Home", "Storgata 1"), destinationOf(" Home", "Storgata 1"))
    }
}
