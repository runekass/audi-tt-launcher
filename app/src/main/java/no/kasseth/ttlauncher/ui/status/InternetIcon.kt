package no.kasseth.ttlauncher.ui.status

import no.kasseth.ttlauncher.core.net.NetworkState
import no.kasseth.ttlauncher.core.net.Transport

/** What the status row's internet icon shows. */
sealed interface InternetIcon {
    /** Crossed out when the internet is not reached, however good the signal. */
    val crossed: Boolean

    data class Wifi(override val crossed: Boolean) : InternetIcon

    /** The mobile signal, [lit] of 4 bars. */
    data class Bars(val lit: Int, override val crossed: Boolean) : InternetIcon

    /** Online by a way whose strength is not known: never guessed bars. */
    data class Online(override val crossed: Boolean) : InternetIcon
}

/**
 * The icon for [network] and the mobile signal's [level] (0 to 4, null when it cannot be had). On Wi-Fi the
 * Wi-Fi sign; on mobile data, or with no network but a signal, the bars; otherwise the plain online sign.
 */
fun internetIcon(network: NetworkState, level: Int?): InternetIcon {
    val crossed = !network.online
    val bars = level?.takeIf { it in 0..4 }
    return when (network.transport) {
        Transport.WIFI -> InternetIcon.Wifi(crossed)
        Transport.CELLULAR -> if (bars != null) InternetIcon.Bars(bars, crossed) else InternetIcon.Online(crossed)
        Transport.OTHER -> InternetIcon.Online(crossed)
        null -> if (bars != null) InternetIcon.Bars(bars, crossed = true) else InternetIcon.Online(crossed = true)
    }
}
