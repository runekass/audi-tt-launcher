package no.kasseth.ttlauncher.feature.speed

import androidx.annotation.StringRes
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.traffic.TemporaryLimit

/** The sign, and the note shown under it when there is none. */
data class SignChoice(val sign: SignState?, @StringRes val note: Int?)

/**
 * What the speed sign shows: the live limit [liveKmh]; else the last known [heldKmh], marked not live with
 * [note] as the reason; else nothing but [note]. Where a road message gives a temporary limit, that comes
 * first and is never live, since only the road's own signs know when it applies: its number when the
 * message gives one, otherwise only a note. Then NVDB's limit is neither shown live nor kept.
 */
fun chooseSign(liveKmh: Int?, heldKmh: Int?, @StringRes note: Int?, temporary: TemporaryLimit?): SignChoice {
    if (temporary != null) {
        val kmh = temporary.kmh ?: return SignChoice(null, R.string.speed_temporary_unknown)
        return SignChoice(SignState(kmh, live = false, reason = R.string.speed_temporary), null)
    }
    val sign = when {
        liveKmh != null -> SignState(liveKmh, live = true)
        heldKmh != null -> SignState(heldKmh, live = false, reason = note)
        else -> null
    }
    return SignChoice(sign, if (sign == null) note else null)
}
