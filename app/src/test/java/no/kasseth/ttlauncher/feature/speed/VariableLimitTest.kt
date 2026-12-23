package no.kasseth.ttlauncher.feature.speed

import java.time.DayOfWeek
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VariableLimitTest {
    /** 21 December 2026 is a Monday. */
    private fun at(month: Int, day: Int, hour: Int = 12, minute: Int = 0) = LocalDateTime.of(2026, month, day, hour, minute)

    private fun rule(
        kind: VariableKind = VariableKind.SCHOOL,
        weekday: String? = null,
        dateFrom: String? = null,
        dateTo: String? = null,
        timeFrom: String? = null,
        timeTo: String? = null,
    ) = VariableRule.fromNvdb(kind, weekday, dateFrom, dateTo, timeFrom, timeTo)

    @Test
    fun schoolOnWeekdaysAtSchoolTimes() {
        val school = rule(weekday = "Hverdager u/ lørdag", timeFrom = "07:00", timeTo = "17:00")
        assertEquals(true, school.appliesAt(at(12, 21, 7, 0)))
        assertEquals(true, school.appliesAt(at(12, 23, 16, 59)))
        assertEquals(false, school.appliesAt(at(12, 21, 17, 0)))
        assertEquals(false, school.appliesAt(at(12, 26, 10, 0)))
    }

    @Test
    fun hverdagerAreNeverPublicHolidays() {
        // Ascension Day 2026 is Thursday 14 May; Boxing Day 2026 is a Saturday.
        val school = rule(weekday = "Hverdager u/ lørdag", timeFrom = "07:00", timeTo = "17:00")
        assertEquals(false, school.appliesAt(at(5, 14, 10, 0)))
        assertEquals(true, school.appliesAt(at(5, 13, 10, 0)))
        assertEquals(false, rule(weekday = "Hverdager").appliesAt(at(12, 26)))
        assertEquals(true, rule(weekday = "Hverdager").appliesAt(at(12, 19)))
        // A day named outright still holds on a holiday: Easter Monday 2026 is 6 April.
        assertEquals(true, rule(weekday = "Mandag").appliesAt(at(4, 6)))
    }

    @Test
    fun hverdagerIncludeSaturday() {
        assertEquals((1..6).map(DayOfWeek::of).toSet(), VariableRule.daysOf("Hverdager"))
        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), VariableRule.daysOf("Lørdag og søndag"))
    }

    @Test
    fun datesIncludeBothEndsAndRunOverTheNewYear() {
        val summer = rule(VariableKind.SUMMER, dateFrom = "06-01", dateTo = "08-31")
        assertEquals(true, summer.appliesAt(at(6, 1)))
        assertEquals(true, summer.appliesAt(at(8, 31, 23, 0)))
        assertEquals(false, summer.appliesAt(at(9, 1)))
        val winter = rule(VariableKind.ENVIRONMENT, dateFrom = "11-01", dateTo = "04-05")
        assertEquals(true, winter.appliesAt(at(12, 21)))
        assertEquals(true, winter.appliesAt(at(4, 5)))
        assertEquals(false, winter.appliesAt(at(6, 1)))
    }

    @Test
    fun anEndAloneMeansFromTheStartOfTheDay() {
        val summer = rule(VariableKind.SUMMER, dateFrom = "06-01", dateTo = "08-31", timeTo = "23:59")
        assertEquals(true, summer.appliesAt(at(7, 1, 0, 0)))
        assertEquals(true, summer.appliesAt(at(7, 1, 23, 59)))
        val morning = rule(timeTo = "09:00")
        assertEquals(true, morning.appliesAt(at(7, 1, 8, 0)))
        assertEquals(false, morning.appliesAt(at(7, 1, 9, 0)))
    }

    @Test
    fun timesRunPastMidnight() {
        val night = rule(timeFrom = "22:00", timeTo = "06:00")
        assertEquals(true, night.appliesAt(at(7, 1, 23, 0)))
        assertEquals(true, night.appliesAt(at(7, 1, 5, 0)))
        assertEquals(false, night.appliesAt(at(7, 1, 12, 0)))
    }

    @Test
    fun withoutScheduleOrUnreadableItCannotBeKnown() {
        assertNull(rule(VariableKind.ENVIRONMENT).appliesAt(at(1, 10)))
        assertNull(rule(weekday = "Hver dag").appliesAt(at(1, 10)))
        assertNull(rule(dateFrom = "13-40", dateTo = "01-01").appliesAt(at(1, 10)))
        assertNull(rule(dateFrom = "06-01").appliesAt(at(6, 10)))
    }

    @Test
    fun encodeAndDecode() {
        val rules = listOf(
            rule(weekday = "Hverdager u/ lørdag", timeFrom = "07:00", timeTo = "17:00"),
            rule(VariableKind.SUMMER, dateFrom = "06-01", dateTo = "08-31", timeTo = "23:59"),
            rule(VariableKind.ENVIRONMENT),
            rule(weekday = "Hver dag"),
        )
        rules.forEach { assertEquals(it, VariableRule.decode(it.encode())) }
        assertTrue(VariableRule.decode(rules[0].encode())!!.workdays)
        assertEquals(false, VariableRule.decode("S/1.2.3.4.5/-/-/07:00/17:00")!!.workdays)
        assertNull(VariableRule.decode("S/h/-/-/-/-"))
        assertTrue(VariableRule.decode(rules[3].encode())!!.unreadable)
        assertNull(VariableRule.decode("S/1.2"))
        assertNull(VariableRule.decode("X/-/-/-/-/-"))
        assertNull(VariableRule.decode("S/-/06-01/-/25:00/-"))
    }
}
