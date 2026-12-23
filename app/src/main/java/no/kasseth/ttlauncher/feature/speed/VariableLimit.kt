package no.kasseth.ttlauncher.feature.speed

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import java.util.Locale

/** NVDB type 721, "Fartsgrense, variabel": a limit for a set time, such as outside a school. */
enum class VariableKind(val code: String) {
    SCHOOL("S"),
    ENVIRONMENT("M"),
    SUMMER("So"),
    WINTER("V"),
    OTHER("O"),
    ;

    companion object {
        /** NVDB's names for the types. */
        fun fromNvdb(name: String?): VariableKind = when (name) {
            "Skole" -> SCHOOL
            "Miljøfartsgrense" -> ENVIRONMENT
            "Sommerfartsgrense" -> SUMMER
            "Vinterfartsgrense" -> WINTER
            else -> OTHER
        }

        fun fromCode(code: String): VariableKind? = entries.find { it.code == code }
    }
}

/**
 * When a variable limit applies, as NVDB gives it: days of the week, a span of dates in the year and a span
 * of time in the day, each optional. Text that cannot be read is kept as [unreadable], so the rule is
 * then never trusted. Dates are NVDB's "MM-DD". [workdays] marks days given as "hverdager", which by
 * law are never public holidays.
 */
data class VariableRule(
    val kind: VariableKind,
    val days: Set<DayOfWeek>? = null,
    val dateFrom: MonthDay? = null,
    val dateTo: MonthDay? = null,
    val timeFrom: LocalTime? = null,
    val timeTo: LocalTime? = null,
    val unreadable: Boolean = false,
    val workdays: Boolean = false,
) {
    /**
     * True or false when the rule says, null when it cannot be known: an environmental limit switched on
     * only on bad-air days, a rule with no schedule at all, or one whose schedule could not be read.
     */
    fun appliesAt(time: LocalDateTime): Boolean? {
        if (unreadable) return null
        if ((dateFrom == null) != (dateTo == null)) return null
        if (days == null && dateFrom == null && timeFrom == null && timeTo == null) return null
        if (days != null && time.dayOfWeek !in days) return false
        if (workdays && isNorwegianHoliday(time.toLocalDate())) return false
        if (dateFrom != null && dateTo != null && !inSpan(MonthDay.from(time), dateFrom, dateTo)) return false
        if (timeFrom != null || timeTo != null) {
            // NVDB often gives only an end, such as summer limits "to 23:59": the day's start is then meant.
            val from = timeFrom ?: LocalTime.MIDNIGHT
            val clock = time.toLocalTime()
            // "23:59" is the end of the day, the last minute included.
            val inTime = if (timeTo == null || timeTo == LocalTime.of(23, 59)) clock >= from else inTimeSpan(clock, from, timeTo)
            if (!inTime) return false
        }
        return true
    }

    /** A line of the tile cache: `kind/days/dateFrom/dateTo/timeFrom/timeTo`, with `-` for none. */
    fun encode(): String = if (unreadable) {
        "${kind.code}/?"
    } else {
        listOf(
            kind.code,
            days?.sorted()?.joinToString(".", postfix = if (workdays) "h" else "") { it.value.toString() } ?: "-",
            dateFrom?.let { String.format(Locale.ROOT, "%02d-%02d", it.monthValue, it.dayOfMonth) } ?: "-",
            dateTo?.let { String.format(Locale.ROOT, "%02d-%02d", it.monthValue, it.dayOfMonth) } ?: "-",
            timeFrom?.toString() ?: "-",
            timeTo?.toString() ?: "-",
        ).joinToString("/")
    }

    companion object {
        /** From NVDB's property texts; anything not understood makes the rule [unreadable]. */
        fun fromNvdb(
            kind: VariableKind,
            weekday: String?,
            dateFrom: String?,
            dateTo: String?,
            timeFrom: String?,
            timeTo: String?,
        ): VariableRule {
            val days = weekday?.let(::daysOf)
            val from = dateFrom?.let(::monthDay)
            val to = dateTo?.let(::monthDay)
            val start = timeFrom?.let(::time)
            val end = timeTo?.let(::time)
            val unreadable = (weekday != null && days == null) || (dateFrom != null && from == null) ||
                (dateTo != null && to == null) || (timeFrom != null && start == null) || (timeTo != null && end == null)
            val workdays = days != null && weekday.trim().startsWith("Hverdager")
            return VariableRule(kind, days, from, to, start, end, unreadable, workdays)
        }

        /** Null if the cache line is damaged. */
        fun decode(text: String): VariableRule? {
            val parts = text.split('/')
            val kind = VariableKind.fromCode(parts[0]) ?: return null
            if (parts.size == 2 && parts[1] == "?") return VariableRule(kind, unreadable = true)
            if (parts.size != 6) return null
            val workdays = parts[1].endsWith('h')
            val days = parts[1].takeIf { it != "-" }?.removeSuffix("h")?.let { value ->
                value.split('.').map { day -> day.toIntOrNull()?.takeIf { it in 1..7 }?.let(DayOfWeek::of) ?: return null }.toSet()
            }
            val from = parts[2].takeIf { it != "-" }?.let { monthDay(it) ?: return null }
            val to = parts[3].takeIf { it != "-" }?.let { monthDay(it) ?: return null }
            val start = parts[4].takeIf { it != "-" }?.let { time(it) ?: return null }
            val end = parts[5].takeIf { it != "-" }?.let { time(it) ?: return null }
            if (workdays && days == null) return null
            return VariableRule(kind, days, from, to, start, end, workdays = workdays)
        }

        /** NVDB's weekday choices. In Norwegian, "hverdager" are Monday to Saturday. */
        internal fun daysOf(text: String): Set<DayOfWeek>? = when (text.trim()) {
            "Mandag" -> setOf(DayOfWeek.MONDAY)
            "Tirsdag" -> setOf(DayOfWeek.TUESDAY)
            "Onsdag" -> setOf(DayOfWeek.WEDNESDAY)
            "Torsdag" -> setOf(DayOfWeek.THURSDAY)
            "Fredag" -> setOf(DayOfWeek.FRIDAY)
            "Lørdag" -> setOf(DayOfWeek.SATURDAY)
            "Søndag" -> setOf(DayOfWeek.SUNDAY)
            "Hverdager" -> (1..6).map(DayOfWeek::of).toSet()
            "Hverdager u/ lørdag" -> (1..5).map(DayOfWeek::of).toSet()
            "Lørdag og søndag" -> setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            else -> null
        }

        /** "MM-DD". */
        private fun monthDay(text: String): MonthDay? {
            val (month, day) = text.trim().split('-').takeIf { it.size == 2 } ?: return null
            return try {
                MonthDay.of(month.toInt(), day.toInt())
            } catch (_: Exception) {
                null
            }
        }

        /** "HH:MM". */
        private fun time(text: String): LocalTime? = try {
            LocalTime.parse(text.trim())
        } catch (_: Exception) {
            null
        }

        /** Both ends included; a span such as 11-01 to 04-30 runs over the new year. */
        private fun inSpan(day: MonthDay, from: MonthDay, to: MonthDay): Boolean =
            if (!from.isAfter(to)) !day.isBefore(from) && !day.isAfter(to) else !day.isBefore(from) || !day.isAfter(to)

        /** From included, to not; a span such as 22:00 to 06:00 runs past midnight. */
        private fun inTimeSpan(time: LocalTime, from: LocalTime, to: LocalTime): Boolean =
            if (from < to) time >= from && time < to else time >= from || time < to
    }
}
