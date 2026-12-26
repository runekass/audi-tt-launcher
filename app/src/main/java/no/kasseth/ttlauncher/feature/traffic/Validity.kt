package no.kasseth.ttlauncher.feature.traffic

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The hours in the messages are Norwegian clock time. */
val NorwegianTime: ZoneId = ZoneId.of("Europe/Oslo")

/** How finely [firstHolding] looks for when a message begins to hold. */
private val StepToStart: Duration = Duration.ofMinutes(1)

/**
 * Whether the record holds at [at]: within its overall times and, if it has periods, within one of them, on
 * one of its days and within its hours. Night closures and planned works hold only within their hours.
 */
fun Validity.holdsAt(at: Instant, zone: ZoneId = NorwegianTime): Boolean {
    if (start != null && at.isBefore(start)) return false
    if (end != null && at.isAfter(end)) return false
    return periods.isEmpty() || periods.any { it.holdsAt(at, zone) }
}

fun ValidPeriod.holdsAt(at: Instant, zone: ZoneId = NorwegianTime): Boolean {
    if (from != null && at.isBefore(from)) return false
    if (until != null && at.isAfter(until)) return false
    val local = at.atZone(zone)
    val day = local.dayOfWeek
    fun onDay(d: java.time.DayOfWeek) = days.isEmpty() || d in days
    if (hours.isEmpty()) return onDay(day)
    // Whole seconds, so "until 23:59:59" lasts to midnight.
    val time = local.toLocalTime().truncatedTo(ChronoUnit.SECONDS)
    return hours.any { h ->
        if (!h.end.isBefore(h.start)) {
            onDay(day) && !time.isBefore(h.start) && !time.isAfter(h.end)
        } else {
            // Past midnight: the evening belongs to the day, the early morning to the day before.
            (onDay(day) && !time.isBefore(h.start)) || (onDay(day.minus(1)) && !time.isAfter(h.end))
        }
    }
}

/**
 * The first moment from [from] to [until] at which the record holds, to the minute, or null if it does not
 * hold within that time. For a closure that begins before the car gets there.
 */
fun Validity.firstHolding(from: Instant, until: Instant, zone: ZoneId = NorwegianTime): Instant? {
    if (holdsAt(from, zone)) return from
    var at = from.truncatedTo(ChronoUnit.MINUTES).plus(StepToStart)
    while (!at.isAfter(until)) {
        if (holdsAt(at, zone)) return at
        at = at.plus(StepToStart)
    }
    return null
}
