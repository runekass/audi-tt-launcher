package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The validity of the real samples, at Norwegian clock times. */
class ValidityTest {
    private fun oslo(text: String): Instant = LocalDateTime.parse(text).atZone(NorwegianTime).toInstant()

    private val night = messagesOf("night_closure").messages.single { it.kind == MessageKind.CLOSED }.validity
    private val daytime = messagesOf("daytime_roadworks_one_way").messages.single().validity

    @Test
    fun nightClosureHoldsOnlyAtNight() {
        assertFalse("before it begins", night.holdsAt(oslo("2027-01-04T21:59")))
        assertTrue("Monday evening", night.holdsAt(oslo("2027-01-04T22:00")))
        assertTrue("to midnight", night.holdsAt(oslo("2027-01-04T23:59:59.500")))
        assertTrue("past midnight", night.holdsAt(oslo("2027-01-05T00:00:30")))
        assertTrue("early Tuesday", night.holdsAt(oslo("2027-01-05T05:30")))
        assertFalse("Tuesday daytime", night.holdsAt(oslo("2027-01-05T12:00")))
        assertTrue("Tuesday evening", night.holdsAt(oslo("2027-01-05T22:30")))
        assertTrue("early Wednesday", night.holdsAt(oslo("2027-01-06T04:00")))
        assertFalse("after its end", night.holdsAt(oslo("2027-01-06T05:31")))
        assertFalse("Wednesday evening", night.holdsAt(oslo("2027-01-06T22:30")))
    }

    @Test
    fun daytimeWorksOnWeekdaysAlsoInSummer() {
        // The hours say +01:00 also in June; they are clock time, so 07:00 in summer is 07:00 on the clock.
        assertFalse(daytime.holdsAt(oslo("2026-06-15T06:59")))
        assertTrue(daytime.holdsAt(oslo("2026-06-15T07:00")))
        assertTrue(daytime.holdsAt(oslo("2026-06-15T18:59")))
        assertFalse(daytime.holdsAt(oslo("2026-06-15T19:01")))
        assertFalse("Saturday", daytime.holdsAt(oslo("2026-06-20T10:00")))
        assertTrue("winter", daytime.holdsAt(oslo("2026-12-28T10:00")))
    }

    @Test
    fun firstHoldingFindsTheStart() {
        assertEquals(oslo("2027-01-04T22:00"), night.firstHolding(oslo("2027-01-04T21:40"), oslo("2027-01-04T22:30")))
        assertNull(night.firstHolding(oslo("2027-01-04T21:00"), oslo("2027-01-04T21:30")))
        val inside = oslo("2027-01-04T23:00:15")
        assertEquals(inside, night.firstHolding(inside, inside.plusSeconds(60)))
    }

    @Test
    fun withoutPeriodsTheOverallTimesDecide() {
        val accident = messagesOf("accident").messages.first().validity
        assertTrue(accident.holdsAt(Instant.parse("2026-12-25T23:00:00Z")))
        assertFalse(accident.holdsAt(Instant.parse("2026-12-26T00:00:00Z")))
        assertTrue("until further notice", Validity(Instant.EPOCH, null).holdsAt(Instant.parse("2030-01-01T00:00:00Z")))
    }
}
