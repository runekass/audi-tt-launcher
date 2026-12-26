package no.kasseth.ttlauncher.feature.speed

import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.traffic.TemporaryLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignChoiceTest {
    @Test
    fun liveHeldOrNothing() {
        assertEquals(SignChoice(SignState(80, live = true), null), chooseSign(80, 80, null, null))
        assertEquals(SignChoice(SignState(80, live = false, reason = R.string.speed_tunnel), null), chooseSign(null, 80, R.string.speed_tunnel, null))
        assertEquals(SignChoice(null, R.string.speed_loading), chooseSign(null, null, R.string.speed_loading, null))
    }

    @Test
    fun temporaryLimitIsNeverLiveAndNvdbIsNotUsed() {
        val withNumber = chooseSign(80, 80, null, TemporaryLimit(50))
        assertEquals(SignState(50, live = false, reason = R.string.speed_temporary), withNumber.sign)
        assertNull(withNumber.note)
        val withoutNumber = chooseSign(80, 80, null, TemporaryLimit(null))
        assertNull("NVDB's 80 is neither shown live nor kept", withoutNumber.sign)
        assertEquals(R.string.speed_temporary_unknown, withoutNumber.note)
    }
}
