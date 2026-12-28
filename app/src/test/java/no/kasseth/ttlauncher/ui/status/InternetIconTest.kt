package no.kasseth.ttlauncher.ui.status

import no.kasseth.ttlauncher.core.net.NetworkState
import no.kasseth.ttlauncher.core.net.Transport
import org.junit.Assert.assertEquals
import org.junit.Test

class InternetIconTest {
    private val mobile = NetworkState(online = true, transport = Transport.CELLULAR)

    @Test
    fun `mobile data shows the signal's bars`() {
        assertEquals(InternetIcon.Bars(3, crossed = false), internetIcon(mobile, 3))
        assertEquals(InternetIcon.Bars(0, crossed = false), internetIcon(mobile, 0))
    }

    @Test
    fun `without a signal strength the plain online sign, never guessed bars`() {
        assertEquals(InternetIcon.Online(crossed = false), internetIcon(mobile, null))
        assertEquals(InternetIcon.Online(crossed = false), internetIcon(mobile, 7))
    }

    @Test
    fun `on Wi-Fi the Wi-Fi sign, whatever the mobile signal`() {
        assertEquals(InternetIcon.Wifi(crossed = false), internetIcon(NetworkState(true, Transport.WIFI), 4))
    }

    @Test
    fun `crossed out when the internet is not reached, even with a strong signal`() {
        assertEquals(InternetIcon.Bars(4, crossed = true), internetIcon(NetworkState(false, Transport.CELLULAR), 4))
        assertEquals(InternetIcon.Wifi(crossed = true), internetIcon(NetworkState(false, Transport.WIFI), null))
        assertEquals(InternetIcon.Bars(4, crossed = true), internetIcon(NetworkState(false, null), 4))
        assertEquals(InternetIcon.Online(crossed = true), internetIcon(NetworkState(false, null), null))
    }

    @Test
    fun `another way online shows the plain sign`() {
        assertEquals(InternetIcon.Online(crossed = false), internetIcon(NetworkState(true, Transport.OTHER), 2))
    }
}
