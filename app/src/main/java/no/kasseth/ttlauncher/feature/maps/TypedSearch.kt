package no.kasseth.ttlauncher.feature.maps

/** Place search runs by itself once typing has paused for this long. */
const val TypingPauseMillis = 500L

/** Fewer letters than this give too many places to be of use, and are not searched while typing. */
const val TypedSearchMinLength = 3

/** What to look up for the text typed so far, or null while it is too short to search by itself. */
fun typedSearch(typed: String): String? = typed.trim().takeIf { it.length >= TypedSearchMinLength }
