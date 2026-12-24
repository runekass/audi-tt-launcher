package no.kasseth.ttlauncher.feature.speed

import no.kasseth.ttlauncher.feature.maps.PositionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncStatusTest {
    @Test
    fun `a limit known for this road is green, even without a network`() {
        assertEquals(SyncStatus.LIVE, syncStatus(live = true, position = PositionStatus.GOOD, unreachable = false))
    }

    @Test
    fun `no position or no way to fetch limits is red`() {
        assertEquals(SyncStatus.NO_SIGNAL, syncStatus(live = false, position = PositionStatus.SEARCHING, unreachable = false))
        assertEquals(SyncStatus.NO_SIGNAL, syncStatus(live = false, position = PositionStatus.OFF, unreachable = false))
        assertEquals(SyncStatus.NO_SIGNAL, syncStatus(live = false, position = PositionStatus.GOOD, unreachable = true))
    }

    @Test
    fun `loading, an uncertain position or an unclear road is yellow`() {
        assertEquals(SyncStatus.SYNCING, syncStatus(live = false, position = PositionStatus.GOOD, unreachable = false))
        assertEquals(SyncStatus.SYNCING, syncStatus(live = false, position = PositionStatus.UNCERTAIN, unreachable = false))
    }
}
