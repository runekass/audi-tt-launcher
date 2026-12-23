package no.kasseth.ttlauncher.core.model

/** [id] identifies the phone and is private: never log it. */
data class Phone(val id: String, val name: String)

/**
 * A phone that belongs to a profile, and what the user wants it used for: at least one of the two.
 * These are wishes: whether the head unit can follow them is unknown until Milestone 5.
 */
data class LinkedPhone(val phone: Phone, val calls: Boolean = true, val music: Boolean = true) {
    val id: String get() = phone.id
}

/** Names are stored in the database: renaming one resets the profiles that use it. */
enum class ThemeId { NEUTRAL, SPORT, ELEGANCE }

/** A group of apps with its own tab. Names are stored in the database: renaming one loses the user's choices. */
enum class AppHub { NAVIGATION, VIDEO }

/** The guest profile always exists and has no phones. */
data class Profile(
    val id: String,
    val name: String,
    val isGuest: Boolean = false,
    val phones: List<LinkedPhone> = emptyList(),
    val theme: ThemeId = ThemeId.NEUTRAL,
    /** Per hub, the packages the user added (true) or removed (false). Other apps follow their own category. */
    val hubChoices: Map<AppHub, Map<String, Boolean>> = emptyMap(),
    /** Station ids, in the order they were added. */
    val radioFavorites: List<String> = emptyList(),
    val lastStationId: String? = null,
    /** Next and Previous step through [radioFavorites] only, rather than every station. */
    val radioFavoritesOnly: Boolean = false,
    /** The podcast shows followed, in the order they were followed. A title may be empty if unknown. */
    val podcastShows: List<PodcastShow> = emptyList(),
)

/** Names are stored in the settings: renaming one loses the user's choice. */
enum class StartupMode { ALWAYS_ASK, LAST_ACTIVE, AUTOMATIC }

data class GlobalSettings(
    val startupMode: StartupMode = StartupMode.LAST_ACTIVE,
    val discoveryTimeoutSeconds: Int = 10,
    val lastProfileId: String? = null,
    /** A chime when going over the limit; the sign turns red either way. */
    val speedWarningSound: Boolean = true,
    /** For each of [SpeedLimitsWithMargin]: the warning starts above the limit plus this many km/h. */
    val speedWarningMargins: Map<Int, Int> = SpeedLimitsWithMargin.associateWith { DefaultSpeedMargin },
    /** How long the car must be over before the warning. */
    val speedWarningDelaySeconds: Int = DefaultSpeedDelay,
) {
    /**
     * The margin for any limit. Limits without their own (40, 70, 100, 120) use the one below them, so a
     * 70 road gets the 60 margin; anything under 30 gets the 30 margin.
     */
    fun speedMarginFor(limit: Int): Int {
        val own = SpeedLimitsWithMargin.lastOrNull { it <= limit } ?: SpeedLimitsWithMargin.first()
        return speedWarningMargins[own] ?: DefaultSpeedMargin
    }

    companion object {
        val DiscoveryTimeouts = listOf(5, 10, 15, 20)
        val SpeedLimitsWithMargin = listOf(30, 50, 60, 80, 90, 110)
        val SpeedMargins = 0..20
        val SpeedDelays = 0..10
        const val DefaultSpeedMargin = 5
        const val DefaultSpeedDelay = 2
    }
}
