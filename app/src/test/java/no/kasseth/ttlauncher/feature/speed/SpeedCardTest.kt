package no.kasseth.ttlauncher.feature.speed

import no.kasseth.ttlauncher.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedCardTest {
    @Test
    fun `a live limit and the speed are shown as live`() {
        val card = speedCard(SpeedSignState(SignState(80, live = true), SyncStatus.LIVE, speed = 78))
        assertEquals(78, card.speed)
        assertEquals(80, card.limit)
        assertTrue(card.limitLive)
        assertFalse(card.over)
        assertNull(card.note)
    }

    @Test
    fun `over the limit only with a live limit`() {
        assertTrue(speedCard(SpeedSignState(SignState(80, live = true), SyncStatus.LIVE, speed = 95, over = true)).over)
        assertFalse(speedCard(SpeedSignState(SignState(80, live = false), SyncStatus.SYNCING, speed = 95, over = true)).over)
    }

    @Test
    fun `an old limit is never shown as live`() {
        val card = speedCard(SpeedSignState(SignState(80, live = false, reason = R.string.speed_tunnel), SyncStatus.SYNCING))
        assertEquals(80, card.limit)
        assertFalse(card.limitLive)
        assertEquals(SyncStatus.SYNCING, card.sync)
    }

    @Test
    fun `without a limit the card says why`() {
        val card = speedCard(SpeedSignState(note = R.string.map_position_searching))
        assertNull(card.limit)
        assertFalse(card.limitLive)
        assertEquals(R.string.map_position_searching, card.note)
        assertEquals(SyncStatus.NO_SIGNAL, card.sync)
    }

    @Test
    fun `a variable limit's note only beside a live limit`() {
        val school = VariableNote(VariableKind.SCHOOL, active = true)
        assertEquals(school, speedCard(SpeedSignState(SignState(30, live = true), SyncStatus.LIVE, variable = school)).variable)
        assertNull(speedCard(SpeedSignState(SignState(30, live = false), SyncStatus.SYNCING, variable = school)).variable)
    }
}
