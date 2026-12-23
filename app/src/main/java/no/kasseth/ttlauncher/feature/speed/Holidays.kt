package no.kasseth.ttlauncher.feature.speed

import java.time.LocalDate
import java.time.MonthDay

/** Norway's fixed public holidays: New Year's Day, 1 May, 17 May, Christmas Day and Boxing Day. */
private val FixedHolidays = setOf(
    MonthDay.of(1, 1),
    MonthDay.of(5, 1),
    MonthDay.of(5, 17),
    MonthDay.of(12, 25),
    MonthDay.of(12, 26),
)

/**
 * Whether [date] is a public holiday in Norway (helligdag or høytidsdag). The moving ones follow Easter:
 * Maundy Thursday, Good Friday, Easter Sunday and Monday, Ascension Day, Whit Sunday and Whit Monday.
 */
fun isNorwegianHoliday(date: LocalDate): Boolean {
    if (MonthDay.from(date) in FixedHolidays) return true
    val easter = easterSunday(date.year)
    return listOf(-3L, -2L, 0L, 1L, 39L, 49L, 50L).any { easter.plusDays(it) == date }
}

/** Easter Sunday in the Gregorian calendar (the anonymous Gregorian algorithm). */
internal fun easterSunday(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val d = b / 4
    val e = b % 4
    val f = (b + 8) / 25
    val g = (b - f + 1) / 3
    val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4
    val k = c % 4
    val l = (32 + 2 * e + 2 * i - h - k) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val month = (h + l - 7 * m + 114) / 31
    val day = (h + l - 7 * m + 114) % 31 + 1
    return LocalDate.of(year, month, day)
}
