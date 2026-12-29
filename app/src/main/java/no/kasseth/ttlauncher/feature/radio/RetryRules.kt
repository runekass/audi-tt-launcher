package no.kasseth.ttlauncher.feature.radio

/** What the retry rules need to know about the player, without Media3's classes. */
data class PlayerFacts(
    /** The user wants to listen: Play was pressed and not Stop. A call does not change this. */
    val wantsToListen: Boolean,
    /** The player has stopped loading and playing: Media3's STATE_IDLE. */
    val idle: Boolean,
    /** The player holds an error. Not needed for a new attempt: the error may already be gone. */
    val hasError: Boolean,
    /** There is a station or an episode in the player. */
    val hasItem: Boolean,
    /** The player has sound to play: Media3's STATE_READY. */
    val ready: Boolean = false,
)

/** Where an attempt starts: live radio at the live point, an episode where it was. */
enum class Restart { AtLivePoint, WhereItWas }

/**
 * When to try again after the sound has stopped, with growing pauses, so a tunnel or a dead zone does not
 * end playback. Used by the Reconnector in [RadioService], which carries out what these rules decide.
 */
class RetryRules(private val delaysMs: LongArray = DelaysMs) {
    private var attempt = 0
    private var waiting = false

    /**
     * Called on each change of the player. Returns how long to wait before trying again, or null when no
     * new attempt is to be waited for. The pauses start short again once there is sound, or after Stop.
     */
    fun afterChange(facts: PlayerFacts): Long? {
        if (facts.ready || !facts.wantsToListen) attempt = 0
        if (!facts.wantsToListen) waiting = false
        if (waiting || !shouldTryNow(facts)) return null
        waiting = true
        return delaysMs[minOf(attempt, delaysMs.lastIndex)].also { attempt++ }
    }

    /** Called when the wait is over: whether to start the player again now. */
    fun whenDue(facts: PlayerFacts): Boolean {
        waiting = false
        return shouldTryNow(facts)
    }

    /**
     * Whether the player is to be started again. Any stop while the user wants to listen counts, also one
     * whose error is already gone, as after Media3's stuck-player check.
     */
    fun shouldTryNow(facts: PlayerFacts): Boolean = facts.wantsToListen && facts.idle && facts.hasItem

    /** Where a new attempt starts. */
    fun restart(isEpisode: Boolean): Restart = if (isEpisode) Restart.WhereItWas else Restart.AtLivePoint

    companion object {
        val DelaysMs = longArrayOf(1_000, 2_000, 5_000, 10_000, 20_000, 30_000)
    }
}
