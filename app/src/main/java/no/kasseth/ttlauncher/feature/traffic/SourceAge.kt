package no.kasseth.ttlauncher.feature.traffic

/** How a source's copy may be used, from its age. */
enum class Freshness {
    /** As new as the fetching allows. */
    FRESH,

    /** Fetches have failed for a while: still used, with its age shown, and never spoken. */
    OLD,

    /** Too old to use, or never fetched: "not checked", and never taken to mean there is nothing. */
    NOT_CHECKED,
}

/**
 * The limits for one source, from how often it is fetched: old after two and a half intervals (two missed
 * fetches), not checked after six. Each source has its own, so a source fetched seldom is not called old
 * too soon. [spokenWithinMillis] is how lately a message must have been confirmed to be spoken.
 */
data class SourceAge(val intervalMillis: Long, val spokenWithinMillis: Long) {
    val oldAfterMillis: Long get() = intervalMillis * 5 / 2
    val notCheckedAfterMillis: Long get() = intervalMillis * 6

    fun freshness(ageMillis: Long?): Freshness = when {
        ageMillis == null || ageMillis < 0 -> Freshness.NOT_CHECKED
        ageMillis >= notCheckedAfterMillis -> Freshness.NOT_CHECKED
        ageMillis >= oldAfterMillis -> Freshness.OLD
        else -> Freshness.FRESH
    }

    /** Whether a message confirmed [ageMillis] ago may be spoken. */
    fun mayBeSpoken(ageMillis: Long?): Boolean = ageMillis != null && ageMillis in 0..spokenWithinMillis
}

/**
 * How old a copy fetched at [fetchedAt] is at [nowMillis], both wall clock. Null when the clock is behind the
 * fetch: the age is not known, so the copy is "not checked" and fetched again, never taken as fresh.
 */
fun copyAgeMillis(fetchedAt: Long, nowMillis: Long): Long? = (nowMillis - fetchedAt).takeIf { it >= 0 }

/** Whether a new fetch is due: never fetched, as old as [intervalMillis], or the box no longer reaches. */
fun fetchDue(ageMillis: Long?, intervalMillis: Long, needsNewBox: Boolean): Boolean =
    ageMillis == null || ageMillis >= intervalMillis || needsNewBox

/** The road messages: fetched every 5 minutes while driving, spoken only when confirmed within 15. */
val RoadMessagesAge = SourceAge(intervalMillis = 5 * 60_000L, spokenWithinMillis = 15 * 60_000L)

/**
 * The boxes along the route ahead: fetched every 15 minutes, so old after 37.5 and not checked after 90.
 * Spoken under the same rule as the car's box: only when confirmed within 15 minutes.
 */
val RouteMessagesAge = SourceAge(intervalMillis = 15 * 60_000L, spokenWithinMillis = 15 * 60_000L)
