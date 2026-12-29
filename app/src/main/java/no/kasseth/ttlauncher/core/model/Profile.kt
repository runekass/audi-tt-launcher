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
    /** How the margin above the limit is set. */
    val speedMarginMode: SpeedMarginMode = SpeedMarginMode.KMH,
    /** [SpeedMarginMode.KMH]: the same km/h above every limit. */
    val speedMarginKmh: Int = DefaultSpeedMargin,
    /** [SpeedMarginMode.PERCENT]: the same share of every limit. */
    val speedMarginPercent: Int = DefaultSpeedPercent,
    /**
     * [SpeedMarginMode.EACH_SIGN]: km/h for those of [SpeedLimitsWithMargin] that have been set; the others
     * start at [speedMarginKmh].
     */
    val speedWarningMargins: Map<Int, Int> = emptyMap(),
    /** How long the car must be over before the warning. */
    val speedWarningDelaySeconds: Int = DefaultSpeedDelay,
    /** The key of the colour chosen for each theme; a theme not here, or a key it no longer has, uses its first. */
    val accents: Map<ThemeId, String> = emptyMap(),
    /** The launcher's own keyboard in its text fields; false gives Android's. */
    val ownKeyboard: Boolean = true,
    /**
     * Elegance's glass over the map: blurred, or painted as on the dock. Blurred needs Android 12; below that,
     * and wherever the map cannot be recorded, the glass is painted whatever this says.
     */
    val blurredGlass: Boolean = true,
) {
    /** The margin in km/h for any limit, by [speedMarginMode]. */
    fun speedMarginFor(limit: Int): Int = when (speedMarginMode) {
        SpeedMarginMode.KMH -> speedMarginKmh
        SpeedMarginMode.PERCENT -> percentOf(limit, speedMarginPercent)
        SpeedMarginMode.EACH_SIGN -> signMarginFor(limit)
    }

    /**
     * Every Norwegian limit has its own sign. A value not in the list (should NVDB ever give one) uses the
     * sign below it, so it never borrows a larger margin from a faster road; under 5 gets the 5 margin.
     */
    fun signMarginFor(limit: Int): Int {
        val own = SpeedLimitsWithMargin.lastOrNull { it <= limit } ?: SpeedLimitsWithMargin.first()
        return speedWarningMargins[own] ?: speedMarginKmh
    }

    companion object {
        val DiscoveryTimeouts = listOf(5, 10, 15, 20)

        /** Every limit NVDB allows for a road in Norway (the data catalogue, type 105, property 2021). */
        val SpeedLimitsWithMargin = listOf(5, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110)
        val SpeedMargins = 0..20
        val SpeedPercents = 0..20
        val SpeedDelays = 0..10

        /**
         * The police's margin in Norway: 3 km/h up to 100 and 3 % above. 3 % of 110 is 3.3, so +3 km/h is
         * the rule on every Norwegian sign, only 0.3 km/h early at 110.
         */
        const val DefaultSpeedMargin = 3
        const val DefaultSpeedPercent = 3
        const val DefaultSpeedDelay = 2

        /** Rounded to whole km/h, halves up: 5 % of 30 is 2, 10 % of 80 is 8. */
        fun percentOf(limit: Int, percent: Int): Int = (limit * percent + 50) / 100
    }
}

/** Names are stored in the settings: renaming one loses the user's choice. */
enum class SpeedMarginMode { KMH, PERCENT, EACH_SIGN }
