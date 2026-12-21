package no.kasseth.ttlauncher.feature.profiles

import no.kasseth.ttlauncher.core.model.Profile

/**
 * Profiles that have at least one of the [connected] phones. Each profile counts once however many
 * of its phones are connected, and a phone shared by two profiles matches both.
 */
fun List<Profile>.matching(connected: Set<String>): List<Profile> =
    filter { profile -> !profile.isGuest && profile.phones.any { it.id in connected } }

/** True if waiting for more phones cannot change what these [matched] profiles lead to. */
fun List<Profile>.isDecidedBy(matched: List<Profile>): Boolean =
    matched.size > 1 || matched.size == count { !it.isGuest && it.phones.isNotEmpty() }
