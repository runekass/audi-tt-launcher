package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryRulesTest {
    private val listening = PlayerFacts(wantsToListen = true, idle = false, hasError = false, hasItem = true)
    private val playing = listening.copy(ready = true)
    private val failed = listening.copy(idle = true, hasError = true)

    /**
     * Media3's stuck-player check stops the player with an error that is gone again a moment later, when the
     * playback thread confirms the stop. Before the fix the player then stayed stopped until Stop and Play.
     */
    private val stoppedWithoutError = listening.copy(idle = true, hasError = false)

    /** One attempt that fails again: the wait, the new source loading, and the stop. */
    private fun RetryRules.failOnce(): Long? {
        val delay = afterChange(failed)
        whenDue(failed)
        afterChange(listening)
        return delay
    }

    @Test
    fun aStoppedPlayerIsTriedAgainWhileRuneWantsToListenAlsoWhenTheErrorIsGone() {
        val rules = RetryRules()
        assertEquals(1_000L, rules.afterChange(stoppedWithoutError))
        assertTrue(rules.whenDue(stoppedWithoutError))
    }

    @Test
    fun anErrorIsTriedAgainWithGrowingPausesThatStopGrowingAtThirtySeconds() {
        val rules = RetryRules()
        val delays = List(8) { rules.failOnce() }
        assertEquals(listOf(1_000L, 2_000, 5_000, 10_000, 20_000, 30_000, 30_000, 30_000), delays)
    }

    @Test
    fun whileAnAttemptIsWaitingFurtherChangesDoNotAddAnother() {
        val rules = RetryRules()
        assertEquals(1_000L, rules.afterChange(failed))
        assertNull(rules.afterChange(stoppedWithoutError))
        assertNull(rules.afterChange(failed))
        assertTrue(rules.whenDue(stoppedWithoutError))
    }

    @Test
    fun afterSoundAgainTheNextPauseIsShort() {
        val rules = RetryRules()
        repeat(4) { rules.failOnce() }
        rules.afterChange(playing)
        assertEquals(1_000L, rules.afterChange(stoppedWithoutError))
    }

    @Test
    fun aStopFromRuneOrALostAudioFocusIsRespected() {
        val rules = RetryRules()
        assertEquals(1_000L, rules.afterChange(failed))
        val stopped = failed.copy(wantsToListen = false)
        assertNull(rules.afterChange(stopped))
        assertFalse(rules.whenDue(stopped))
        assertFalse(rules.shouldTryNow(stoppedWithoutError.copy(wantsToListen = false)))
        // Play again after Stop starts with a short pause.
        assertEquals(1_000L, rules.afterChange(failed))
    }

    @Test
    fun aCallLeavesThePlayerAloneBecauseItIsNotStopped() {
        // During a call Media3 keeps the player ready and only holds the sound back.
        assertNull(RetryRules().afterChange(playing))
        assertFalse(RetryRules().shouldTryNow(playing))
    }

    @Test
    fun aPlayerThatIsLoadingIsLeftAlone() {
        assertNull(RetryRules().afterChange(listening))
        assertFalse(RetryRules().shouldTryNow(listening))
    }

    @Test
    fun anEmptyPlayerIsNotTriedAgain() {
        val empty = stoppedWithoutError.copy(hasItem = false)
        assertNull(RetryRules().afterChange(empty))
        assertFalse(RetryRules().shouldTryNow(empty))
    }

    @Test
    fun theLogNamesTheCausesWithoutTheirMessagesWhichCanHoldAddresses() {
        val error = RuntimeException(
            "https://example.com/stream",
            java.io.IOException("https://example.com/stream", java.net.UnknownHostException("example.com")),
        )
        assertEquals("IOException > UnknownHostException", causeNames(error))
        assertEquals("nothing", causeNames(RuntimeException("https://example.com")))
    }

    @Test
    fun liveRadioStartsAgainAtTheLivePointAndAnEpisodeWhereItWas() {
        assertEquals(Restart.AtLivePoint, RetryRules().restart(isEpisode = false))
        assertEquals(Restart.WhereItWas, RetryRules().restart(isEpisode = true))
    }
}
