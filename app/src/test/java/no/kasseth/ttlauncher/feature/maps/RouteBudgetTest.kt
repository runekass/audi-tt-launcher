package no.kasseth.ttlauncher.feature.maps

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteBudgetTest {
    @Test
    fun takingCountsOneRoute() {
        val taken = RouteBudget("2026-12", used = 10).take()
        assertEquals(11, taken?.used)
        assertEquals(989, taken?.left)
    }

    @Test
    fun theThousandthRouteIsTheLast() {
        val last = RouteBudget("2026-12", used = 999).take()
        assertEquals(1_000, last?.used)
        assertTrue(last!!.exhausted)
        assertNull(last.take())
        assertEquals(0, last.left)
    }

    @Test
    fun lowFromNineHundred() {
        assertFalse(RouteBudget("2026-12", used = 899).low)
        assertTrue(RouteBudget("2026-12", used = 900).low)
    }

    @Test
    fun aNewMonthStartsFromNothing() {
        val december = RouteBudget("2026-12", used = 1_000)
        assertEquals(RouteBudget("2027-01"), december.on("2027-01"))
        assertEquals(december, december.on("2026-12"))
    }

    @Test
    fun theMonthIsGooglesPacificMonth() {
        // 07:00 on 1 January in Norway is still 31 December in California.
        assertEquals("2026-12", billingMonth(Instant.parse("2027-01-01T06:00:00Z")))
        assertEquals("2027-01", billingMonth(Instant.parse("2027-01-01T09:00:00Z")))
    }
}
