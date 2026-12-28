package no.kasseth.ttlauncher.feature.alerts

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTest {
    private fun camera(meters: Int?) = Alert("c", AlertType.SPEED_CAMERA, expiresAt = 1, metersAway = meters)

    @Test
    fun `alerts are spoken in Norwegian by default and in English when chosen`() {
        assertEquals("Fotoboks om 300 meter", spokenText(camera(300), SpeechLanguage.NORWEGIAN))
        assertEquals("Speed camera in 300 metres", spokenText(camera(300), SpeechLanguage.ENGLISH))
        assertEquals(SpeechLanguage.NORWEGIAN, AlertPrefs().language)
    }

    @Test
    fun `without a distance only the name is said`() {
        assertEquals("Fotoboks", spokenText(camera(null), SpeechLanguage.NORWEGIAN))
        assertEquals("Fotoboks", spokenText(camera(0), SpeechLanguage.NORWEGIAN))
    }

    @Test
    fun `distances are rounded as they are read`() {
        assertEquals("om 40 meter", distance(37, SpeechLanguage.NORWEGIAN))
        assertEquals("om 250 meter", distance(262, SpeechLanguage.NORWEGIAN))
        assertEquals("om 1 kilometer", distance(990, SpeechLanguage.NORWEGIAN))
        assertEquals("om 1,5 kilometer", distance(1_460, SpeechLanguage.NORWEGIAN))
        assertEquals("in 1 kilometre", distance(1_020, SpeechLanguage.ENGLISH))
        assertEquals("in 2.5 kilometres", distance(2_500, SpeechLanguage.ENGLISH))
        assertEquals("in 3 kilometres", distance(3_040, SpeechLanguage.ENGLISH))
    }

    @Test
    fun `a title replaces the name`() {
        val alert = camera(500).copy(title = "Rv. 4")
        assertEquals("Rv. 4 om 500 meter", spokenText(alert, SpeechLanguage.NORWEGIAN))
    }

    @Test
    fun `every type has a default sound no louder than its priority allows`() {
        AlertType.entries.filter { it.priority < AlertPriority.CRITICAL }.forEach {
            assert(it.defaultLevel < AlertLevel.SPEECH) { "${it.name} speaks by default" }
        }
        // A pedestrian crossing may chime, but only where the road alerts ask for it (fast roads or too fast).
        val special = setOf(AlertType.PEDESTRIAN_CROSSING, AlertType.PRIORITY_ROAD)
        AlertType.entries.filter { it.priority == AlertPriority.LOW && it !in special }.forEach {
            assertEquals(AlertLevel.ICON, it.defaultLevel)
        }
        assertEquals(AlertLevel.CHIME, AlertType.PEDESTRIAN_CROSSING.defaultLevel)
        // The priority road diamond stays off until Rune has seen it in the car.
        assertEquals(AlertLevel.OFF, AlertType.PRIORITY_ROAD.defaultLevel)
    }

    @Test
    fun `unknown stored names fall back to the defaults`() {
        assertEquals(null, enumOrNull<MuteMode>("FOREVER"))
        assertEquals(MuteMode.HOUR, enumOrNull<MuteMode>("HOUR"))
        assertEquals(AlertLevel.SPEECH, AlertPrefs().levelFor(AlertType.ACCIDENT))
        assertEquals(AlertLevel.OFF, AlertPrefs(levels = mapOf(AlertType.ACCIDENT to AlertLevel.OFF)).levelFor(AlertType.ACCIDENT))
    }
}
