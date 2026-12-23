package no.kasseth.ttlauncher.feature.speed

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HolidaysTest {
    @Test
    fun easterSundays() {
        assertEquals(LocalDate.of(2025, 4, 20), easterSunday(2025))
        assertEquals(LocalDate.of(2026, 4, 5), easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), easterSunday(2027))
        assertEquals(LocalDate.of(2038, 4, 25), easterSunday(2038))
    }

    @Test
    fun norwegianHolidaysIn2026() {
        val holidays = listOf(
            "2026-01-01", "2026-04-02", "2026-04-03", "2026-04-05", "2026-04-06", "2026-05-01",
            "2026-05-14", "2026-05-17", "2026-05-24", "2026-05-25", "2026-12-25", "2026-12-26",
        ).map(LocalDate::parse)
        holidays.forEach { assertTrue(it.toString(), isNorwegianHoliday(it)) }
        val year = generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == 2026 }
        assertEquals(holidays, year.filter(::isNorwegianHoliday).toList())
    }

    @Test
    fun christmasEveAndEasterSaturdayAreNotHolidays() {
        assertFalse(isNorwegianHoliday(LocalDate.of(2026, 12, 24)))
        assertFalse(isNorwegianHoliday(LocalDate.of(2026, 4, 4)))
    }
}
