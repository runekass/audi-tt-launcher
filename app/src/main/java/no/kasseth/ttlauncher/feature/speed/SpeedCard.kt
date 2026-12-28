package no.kasseth.ttlauncher.feature.speed

import androidx.annotation.StringRes

/**
 * What the start page's speed card shows, from the same [SpeedSignState] as the speed widget. [limitLive]
 * is false for the last known limit, kept while the current one cannot be known: the card then shows it
 * faded, never as live. [over] only with a live limit. [note] is why there is no limit, or a variable limit's
 * note beside a live one; [variable] holds that note's parts.
 */
data class SpeedCard(
    val speed: Int?,
    val limit: Int?,
    val limitLive: Boolean,
    val over: Boolean,
    @StringRes val note: Int?,
    val variable: VariableNote?,
    val sync: SyncStatus,
    val soundOn: Boolean,
)

fun speedCard(state: SpeedSignState): SpeedCard {
    val sign = state.sign
    val live = sign?.live == true
    return SpeedCard(
        speed = state.speed,
        limit = sign?.kmh,
        limitLive = live,
        over = state.over && live,
        note = if (sign == null) state.note else null,
        variable = state.variable?.takeIf { live },
        sync = state.sync,
        soundOn = state.soundOn,
    )
}
