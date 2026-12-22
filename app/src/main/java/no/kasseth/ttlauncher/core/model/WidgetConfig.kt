package no.kasseth.ttlauncher.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Settings of one widget. Stored as JSON: the serial names and property names must stay the same. */
@Serializable
sealed interface WidgetConfig

/** [label] is the app's name when it was chosen, shown while the app is loading or missing. */
@Serializable
@SerialName("app")
data class AppShortcutConfig(
    val packageName: String,
    val activityName: String,
    val label: String,
) : WidgetConfig

/** A place to drive to. [address] is searched for as written; [name] is what the button shows. */
@Serializable
@SerialName("destination")
data class DestinationConfig(
    val name: String,
    val address: String,
) : WidgetConfig
