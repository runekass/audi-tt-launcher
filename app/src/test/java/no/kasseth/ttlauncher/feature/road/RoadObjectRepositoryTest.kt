package no.kasseth.ttlauncher.feature.road

import kotlinx.coroutines.runBlocking
import no.kasseth.ttlauncher.feature.speed.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoadObjectRepositoryTest {
    private val empty = """{"objekter":[],"metadata":{"returnert":0,"sidestørrelse":800}}"""

    private fun plate(id: Long, post: Long) = """
        {"id":$id,"egenskaper":[{"id":1894,"verdi":"Trafikk i metreringsretning"}],
         "lokasjon":{"vegsystemreferanser":[{"strekning":{"retning":"MED"}}],
           "stedfestinger":[{"type":"Punkt","veglenkesekvensid":10,"relativPosisjon":0.5,"retning":"MED"}]},
         "relasjoner":{"foreldre":[{"type":{"id":95,"navn":"Skiltpunkt"},"vegobjekter":[$post]}]}}
    """.trimIndent()

    private val distance = """{"objekter":[{"id":3,"relasjoner":{"foreldre":[{"type":{"id":95},"vegobjekter":[700]}]}}],"metadata":{"returnert":1,"sidestørrelse":800}}"""

    @Test
    fun aGiveWayPlateOnAPostWithADistancePlateIsAnAdvanceSign() = runBlocking {
        val repository = RoadObjectRepository(null, { url ->
            when {
                url.contains("5530%3D7781") -> distance
                url.contains("5530%3D7642") -> """{"objekter":[${plate(1, 700)},${plate(2, 701)}],"metadata":{"returnert":2,"sidestørrelse":800}}"""
                else -> empty
            }
        })
        val tile = Tile(3180, 250)
        val objects = repository.load(setOf(tile))[tile]!!
        assertEquals(listOf(1L to true, 2L to false), objects.filter { it.kind == RoadObjectKind.GIVE_WAY }.map { it.id to it.advance })
    }

    @Test
    fun aTileWhoseDistancePlatesCannotBeHadIsNotHad() = runBlocking {
        val repository = RoadObjectRepository(null, { url -> if (url.contains("5530%3D7781")) null else empty })
        val tile = Tile(3180, 250)
        assertNull(repository.load(setOf(tile))[tile])
    }
}
