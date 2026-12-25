package no.kasseth.ttlauncher.feature.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertQueueTest {
    private var time = 0L
    private val queue = AlertQueue { time }

    /** As Settings give it by default: what the alert asks for. */
    private val asked: (Alert) -> AlertLevel = { it.wants }

    private fun alert(
        key: String,
        type: AlertType = AlertType.SPEED_CAMERA,
        secondsAway: Int? = null,
        expiresIn: Long = 60_000,
    ) = Alert(key, type, expiresAt = time + expiresIn, secondsAway = secondsAway)

    @Test
    fun `the highest priority is the main alert, and at most two more show as icons`() {
        queue.post(alert("bump", AlertType.SPEED_BUMP))
        queue.post(alert("crossing", AlertType.PEDESTRIAN_CROSSING))
        queue.post(alert("accident", AlertType.ACCIDENT))
        queue.post(alert("wildlife", AlertType.WILDLIFE))
        val shown = queue.shown(asked)
        assertEquals("accident", shown.main?.key)
        assertEquals(listOf("bump", "wildlife"), shown.small.map { it.key })
    }

    @Test
    fun `a check under way stays the main alert before all but critical ones`() {
        queue.post(Alert("check", AlertType.AVERAGE_SPEED, expiresAt = time + 60_000, metersAway = 2400, leading = true))
        queue.post(alert("bump", AlertType.SPEED_BUMP, secondsAway = 6))
        queue.post(alert("camera", secondsAway = 4))
        assertEquals("check", queue.shown(asked).main?.key)
        queue.post(alert("accident", AlertType.ACCIDENT, secondsAway = 30))
        val shown = queue.shown(asked)
        assertEquals("accident", shown.main?.key)
        assertEquals(listOf("check", "camera"), shown.small.map { it.key })
    }

    @Test
    fun `sounds come by priority, then by time to the point, one each`() {
        queue.post(alert("far camera", secondsAway = 15))
        queue.post(alert("near camera", secondsAway = 5))
        queue.post(alert("closed", AlertType.ROAD_CLOSED, secondsAway = 40))
        assertEquals("closed", queue.nextSound(asked)?.first?.key)
        assertEquals("near camera", queue.nextSound(asked)?.first?.key)
        assertEquals("far camera", queue.nextSound(asked)?.first?.key)
        assertNull(queue.nextSound(asked))
    }

    @Test
    fun `an alert set to icon only shows but never sounds`() {
        queue.post(alert("toll", AlertType.TOLL))
        assertEquals("toll", queue.shown(asked).main?.key)
        assertNull(queue.nextSound(asked))
    }

    @Test
    fun `an alert turned off is neither shown nor sounded`() {
        queue.post(alert("camera"))
        val off: (Alert) -> AlertLevel = { AlertLevel.OFF }
        assertNull(queue.shown(off).main)
        assertNull(queue.nextSound(off))
    }

    @Test
    fun `an expired alert is dropped before it is sounded`() {
        queue.post(alert("camera", expiresIn = 2_000))
        time += 2_000
        assertNull(queue.nextSound(asked))
        assertNull(queue.shown(asked).main)
    }

    @Test
    fun `an already expired alert is not taken`() {
        assertFalse(queue.post(alert("camera", expiresIn = 0)))
    }

    @Test
    fun `a passed alert is dropped before it is sounded`() {
        queue.post(alert("camera"))
        queue.passed("camera")
        assertNull(queue.nextSound(asked))
    }

    @Test
    fun `posting the same object again updates it without a second sound`() {
        queue.post(alert("camera", secondsAway = 15))
        assertEquals("camera", queue.nextSound(asked)?.first?.key)
        assertTrue(queue.post(alert("camera", secondsAway = 10)))
        assertNull(queue.nextSound(asked))
        assertEquals(10, queue.shown(asked).main?.secondsAway)
    }

    @Test
    fun `an object is alerted once per pass, and again on a later trip`() {
        queue.post(alert("camera"))
        queue.nextSound(asked)
        queue.passed("camera")
        time += 60_000
        assertFalse("GPS jitter after passing", queue.post(alert("camera")))
        time += RepeatAfterMillis
        assertTrue(queue.post(alert("camera")))
        assertEquals("camera", queue.nextSound(asked)?.first?.key)
    }

    @Test
    fun `an alert that expired in a GPS gap goes on, without a second sound`() {
        queue.post(alert("camera", expiresIn = 1_000))
        queue.nextSound(asked)
        time += 4_000
        assertFalse(queue.isActive("camera"))
        assertTrue(queue.post(alert("camera")))
        assertEquals("camera", queue.shown(asked).main?.key)
        assertNull(queue.nextSound(asked))
    }

    @Test
    fun `an alert that expired before it was sounded still sounds when it goes on`() {
        queue.post(alert("camera", expiresIn = 1_000))
        time += 4_000
        queue.post(alert("camera"))
        assertEquals("camera", queue.nextSound(asked)?.first?.key)
    }

    @Test
    fun `an object passed while its alert was expired is not alerted again`() {
        queue.post(alert("camera", expiresIn = 1_000))
        time += 4_000
        queue.passed("camera")
        assertFalse(queue.post(alert("camera")))
    }

    @Test
    fun `the over-limit warning sounds but is never a banner`() {
        queue.post(alert("over", AlertType.OVER_LIMIT))
        assertNull(queue.shown(asked).main)
        assertEquals(AlertLevel.CHIME, queue.nextSound(asked)?.second)
    }

    @Test
    fun `only a critical alert interrupts, and only a lower one`() {
        assertTrue(interrupts(AlertPriority.CRITICAL, AlertPriority.HIGH))
        assertFalse(interrupts(AlertPriority.CRITICAL, AlertPriority.CRITICAL))
        assertFalse(interrupts(AlertPriority.HIGH, AlertPriority.LOW))
        assertFalse(interrupts(AlertPriority.CRITICAL, null))
        assertFalse(interrupts(null, AlertPriority.LOW))
    }

    @Test
    fun `the waiting priority does not take the sound`() {
        queue.post(alert("closed", AlertType.ROAD_CLOSED))
        assertEquals(AlertPriority.CRITICAL, queue.waitingPriority(asked))
        assertEquals("closed", queue.nextSound(asked)?.first?.key)
        assertNull(queue.waitingPriority(asked))
    }

    @Test
    fun `settings can only lower what an alert asks for`() {
        val camera = alert("camera").copy(wants = AlertLevel.CHIME)
        assertEquals(AlertLevel.CHIME, effectiveLevel(camera, true, AlertLevel.SPEECH, muted = false, googleSpeaks = false))
        assertEquals(AlertLevel.ICON, effectiveLevel(camera, true, AlertLevel.ICON, muted = false, googleSpeaks = false))
        assertEquals(AlertLevel.OFF, effectiveLevel(camera, true, AlertLevel.OFF, muted = false, googleSpeaks = false))
        assertEquals(AlertLevel.OFF, effectiveLevel(camera, false, AlertLevel.SPEECH, muted = false, googleSpeaks = false))
    }

    @Test
    fun `muted alerts still show, without a sound`() {
        val closed = alert("closed", AlertType.ROAD_CLOSED)
        assertEquals(AlertLevel.ICON, effectiveLevel(closed, true, AlertLevel.SPEECH, muted = true, googleSpeaks = false))
    }

    @Test
    fun `while Google speaks, only critical alerts speak and the rest chime`() {
        val camera = alert("camera").copy(wants = AlertLevel.SPEECH)
        val closed = alert("closed", AlertType.ROAD_CLOSED)
        assertEquals(AlertLevel.CHIME, effectiveLevel(camera, true, AlertLevel.SPEECH, muted = false, googleSpeaks = true))
        assertEquals(AlertLevel.SPEECH, effectiveLevel(closed, true, AlertLevel.SPEECH, muted = false, googleSpeaks = true))
        assertEquals(AlertLevel.SPEECH, effectiveLevel(camera, true, AlertLevel.SPEECH, muted = false, googleSpeaks = false))
    }
}
