package no.kasseth.ttlauncher.feature.alerts

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertPrefsTest {
    private val cameraOverLimit = Alert("nvdb-1-over", AlertType.OVER_LIMIT, expiresAt = 0, alsoFollows = AlertType.SPEED_CAMERA)

    @Test
    fun `a camera's over-limit chime follows the Speed camera setting too`() {
        assertEquals(AlertLevel.CHIME, AlertPrefs().levelFor(cameraOverLimit))
        val cameraOff = AlertPrefs(levels = mapOf(AlertType.SPEED_CAMERA to AlertLevel.OFF))
        assertEquals(AlertLevel.OFF, cameraOff.levelFor(cameraOverLimit))
        val cameraIcon = AlertPrefs(levels = mapOf(AlertType.SPEED_CAMERA to AlertLevel.ICON))
        assertEquals(AlertLevel.ICON, cameraIcon.levelFor(cameraOverLimit))
    }

    @Test
    fun `the speed sign's own over-limit chime is not touched by the camera setting`() {
        val own = Alert("over-limit-5", AlertType.OVER_LIMIT, expiresAt = 0)
        val cameraOff = AlertPrefs(levels = mapOf(AlertType.SPEED_CAMERA to AlertLevel.OFF))
        assertEquals(AlertLevel.CHIME, cameraOff.levelFor(own))
    }
}
