package no.kasseth.ttlauncher.core.model

import no.kasseth.ttlauncher.core.model.WidgetType.APP_SHORTCUT
import no.kasseth.ttlauncher.core.model.WidgetType.CLOCK
import no.kasseth.ttlauncher.core.model.WidgetType.MAP
import no.kasseth.ttlauncher.core.model.WidgetType.SAMPLE_RADIO

/** [suggestedApps] are package names for an app shortcut, best first. */
data class TemplateSlot(val type: WidgetType, val rect: GridRect, val suggestedApps: List<String> = emptyList())

/**
 * A starting point for a page. Only copied into the page, so later changes here never affect saved pages.
 * Templates decide what is where; themes decide how it looks.
 */
enum class LayoutTemplate(val slots: List<TemplateSlot>) {
    /** Audi-inspired: two equal instruments over a row of large buttons. */
    CLASSIC(
        listOf(
            TemplateSlot(CLOCK, GridRect(0, 0, 2, 3)),
            TemplateSlot(SAMPLE_RADIO, GridRect(2, 0, 2, 3)),
        ) + (0..3).map { TemplateSlot(APP_SHORTCUT, GridRect(it, 3, 1, 1)) },
    ),

    /** Mercedes-inspired: a wide band over tall tiles. */
    WIDE(
        listOf(
            TemplateSlot(CLOCK, GridRect(0, 0, 4, 2)),
            TemplateSlot(SAMPLE_RADIO, GridRect(0, 2, 2, 2)),
            TemplateSlot(APP_SHORTCUT, GridRect(2, 2, 1, 2)),
            TemplateSlot(APP_SHORTCUT, GridRect(3, 2, 1, 2)),
        ),
    ),
    RADIO(
        listOf(
            TemplateSlot(SAMPLE_RADIO, GridRect(0, 0, 3, 4)),
            TemplateSlot(CLOCK, GridRect(3, 0, 1, 2)),
            TemplateSlot(APP_SHORTCUT, GridRect(3, 2, 1, 1), listOf(NRK_RADIO)),
            TemplateSlot(APP_SHORTCUT, GridRect(3, 3, 1, 1), listOf(SPOTIFY, YOUTUBE_MUSIC)),
        ),
    ),
    NAVIGATION(
        listOf(
            TemplateSlot(MAP, GridRect(0, 0, 3, 4)),
            TemplateSlot(CLOCK, GridRect(3, 0, 1, 1)),
            TemplateSlot(APP_SHORTCUT, GridRect(3, 1, 1, 2), listOf(GOOGLE_MAPS, WAZE)),
            TemplateSlot(APP_SHORTCUT, GridRect(3, 3, 1, 1), listOf(WAZE)),
        ),
    ),

    /** Suggests audio apps only: video apps wait for the driving restrictions of the video hub. */
    ENTERTAINMENT(
        listOf(
            TemplateSlot(SAMPLE_RADIO, GridRect(0, 0, 2, 2)),
            TemplateSlot(APP_SHORTCUT, GridRect(2, 0, 2, 2), listOf(SPOTIFY, YOUTUBE_MUSIC)),
            TemplateSlot(APP_SHORTCUT, GridRect(0, 2, 1, 2), listOf(NRK_RADIO)),
            TemplateSlot(APP_SHORTCUT, GridRect(1, 2, 1, 2), listOf(YOUTUBE_MUSIC)),
            TemplateSlot(APP_SHORTCUT, GridRect(2, 2, 1, 2)),
            TemplateSlot(CLOCK, GridRect(3, 2, 1, 2)),
        ),
    ),
    EMPTY(emptyList());

    /**
     * Widgets for a page. Each shortcut gets the first suggested app that [installed] knows; the other
     * shortcuts get the [chosen] apps, in order. No app is used twice, and shortcuts left over stay empty.
     */
    fun widgets(
        newId: () -> String,
        installed: (packageName: String) -> AppShortcutConfig?,
        chosen: List<AppShortcutConfig> = emptyList(),
    ): List<WidgetInstance> {
        val used = mutableSetOf<String>()
        fun firstUnused(apps: Sequence<AppShortcutConfig>) = apps.firstOrNull { used.add(it.packageName) }
        // Suggestions first, so a carried-over app does not take the place meant for another.
        val suggested = slots.map { slot -> firstUnused(slot.suggestedApps.asSequence().mapNotNull(installed)) }
        return slots.zip(suggested) { slot, suggestion ->
            val config = suggestion ?: if (slot.type == APP_SHORTCUT) firstUnused(chosen.asSequence()) else null
            WidgetInstance(newId(), slot.type, slot.rect, config)
        }
    }
}

/** Opened by tapping the map widget. */
const val GOOGLE_MAPS = "com.google.android.apps.maps"
val LayoutTemplate.hasMap: Boolean get() = slots.any { it.type == MAP }

private const val WAZE = "com.waze"
private const val SPOTIFY = "com.spotify.music"
private const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
private const val NRK_RADIO = "no.nrk.mobil.radio"
