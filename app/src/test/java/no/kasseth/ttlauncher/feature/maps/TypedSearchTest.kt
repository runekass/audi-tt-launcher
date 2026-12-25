package no.kasseth.ttlauncher.feature.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypedSearchTest {
    @Test
    fun twoLettersAreNotSearchedWhileTyping() {
        assertNull(typedSearch(""))
        assertNull(typedSearch("Ål"))
        assertNull(typedSearch("  Ål  "))
    }

    @Test
    fun threeLettersOrMoreAreSearchedWithoutTheSpacesAround() {
        assertEquals("Åle", typedSearch("Åle"))
        assertEquals("Storgata 5", typedSearch(" Storgata 5 "))
    }
}
