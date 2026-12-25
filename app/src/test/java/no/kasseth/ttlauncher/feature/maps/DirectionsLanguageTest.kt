package no.kasseth.ttlauncher.feature.maps

import no.kasseth.ttlauncher.feature.alerts.AlertPrefs
import no.kasseth.ttlauncher.feature.alerts.SpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectionsLanguageTest {
    @Test
    fun norwegianAlertsGiveNorwegianDirections() {
        assertEquals("nb-NO", directionsLanguageTag(SpeechLanguage.NORWEGIAN))
    }

    @Test
    fun englishAlertsGiveEnglishDirectionsEvenOnANorwegianUnit() {
        assertEquals("en-GB", directionsLanguageTag(SpeechLanguage.ENGLISH))
    }

    @Test
    fun directionsAreNorwegianUntilAnotherLanguageIsChosen() {
        assertEquals("nb-NO", directionsLanguageTag(AlertPrefs().language))
    }
}
