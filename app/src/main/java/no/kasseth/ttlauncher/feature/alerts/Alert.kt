package no.kasseth.ttlauncher.feature.alerts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import no.kasseth.ttlauncher.R

/** In rising order, so a higher one compares greater. */
enum class AlertPriority { LOW, NORMAL, HIGH, CRITICAL }

/**
 * How an alert is given, in rising order. [OFF] is only a setting: the type is not alerted at all.
 * [ICON] is shown without a sound.
 */
enum class AlertLevel { OFF, ICON, CHIME, SPEECH }

/**
 * Every kind of alert. [defaultLevel] is the most it gives until changed in Settings > Alerts. [banner] is
 * false for the over-limit warning, which is the red sign and its chime, never a banner. [listed] is
 * false for types set elsewhere: the over-limit chime follows Settings > Speed warning.
 */
enum class AlertType(
    val priority: AlertPriority,
    val defaultLevel: AlertLevel,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val banner: Boolean = true,
    val listed: Boolean = true,
) {
    ACCIDENT(AlertPriority.CRITICAL, AlertLevel.SPEECH, R.string.alert_accident, R.drawable.ic_warning),
    ROAD_CLOSED(AlertPriority.CRITICAL, AlertLevel.SPEECH, R.string.alert_road_closed, R.drawable.ic_block),
    /** A ferry on the way is cancelled, suspended or not running: the way is closed, as for ROAD_CLOSED. */
    FERRY_CANCELLED(AlertPriority.CRITICAL, AlertLevel.SPEECH, R.string.alert_ferry_cancelled, R.drawable.ic_ferry),
    LEVEL_CROSSING(AlertPriority.CRITICAL, AlertLevel.SPEECH, R.string.alert_level_crossing, R.drawable.ic_warning),
    SPEED_CAMERA(AlertPriority.HIGH, AlertLevel.CHIME, R.string.alert_speed_camera, R.drawable.ic_camera),
    AVERAGE_SPEED(AlertPriority.HIGH, AlertLevel.CHIME, R.string.alert_average_speed, R.drawable.ic_timer),
    SPEED_BUMP(AlertPriority.HIGH, AlertLevel.CHIME, R.string.alert_speed_bump, R.drawable.ic_warning),
    NEW_LIMIT(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_new_limit, R.drawable.ic_warning),
    SLIPPERY_ROAD(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_slippery_road, R.drawable.ic_warning),
    WILDLIFE(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_wildlife, R.drawable.ic_warning),
    /** Road messages: convoy driving, landslides that leave the road open, floods and strong wind. */
    ROAD_WARNING(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_road_warning, R.drawable.ic_warning),
    /** Road messages: road works, traffic lights, lanes closed and short closures. */
    ROAD_WORKS(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_road_works, R.drawable.ic_build),
    /** Google changed the route while guiding: a chime and "New route, arrival 17:12", never spoken. */
    ROUTE_CHANGED(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_route_changed, R.drawable.ic_navigation),
    /** A ferry on the way is delayed (a chime) or has a changed timetable (an icon). */
    FERRY(AlertPriority.NORMAL, AlertLevel.CHIME, R.string.alert_ferry, R.drawable.ic_ferry),
    /** An icon, chiming only where the road alerts ask for it: at 60 km/h and up, or over the limit. */
    PEDESTRIAN_CROSSING(AlertPriority.LOW, AlertLevel.CHIME, R.string.alert_pedestrian_crossing, R.drawable.ic_warning),
    TOLL(AlertPriority.LOW, AlertLevel.ICON, R.string.alert_toll, R.drawable.ic_toll),
    SERVICE(AlertPriority.LOW, AlertLevel.ICON, R.string.alert_service, R.drawable.ic_build),
    /** Sign 204 on the car's road ahead: a chime, never spoken. */
    STOP(AlertPriority.HIGH, AlertLevel.CHIME, R.string.alert_stop, R.drawable.ic_sign_stop),
    /** Sign 202 on the car's road ahead: an icon with its distance, never spoken. */
    GIVE_WAY(AlertPriority.NORMAL, AlertLevel.ICON, R.string.alert_give_way, R.drawable.ic_sign_give_way),
    /** Sign 208 as it is passed, for a few seconds. */
    PRIORITY_END(AlertPriority.LOW, AlertLevel.ICON, R.string.alert_priority_end, R.drawable.ic_sign_priority_end),
    /**
     * The diamond beside the speed sign while the car is surely on a priority road: never a banner or a
     * sound, only its setting. Off until Rune has seen it: NVDB's priority roads miss 29 of Indre Fosen's
     * 173 priority road plates (2026-12-27).
     */
    PRIORITY_ROAD(AlertPriority.LOW, AlertLevel.OFF, R.string.alert_priority_road, R.drawable.ic_sign_priority_road, banner = false),
    OVER_LIMIT(
        AlertPriority.HIGH,
        AlertLevel.CHIME,
        R.string.alert_over_limit,
        R.drawable.ic_warning,
        banner = false,
        listed = false,
    ),
}

/**
 * One alert. [key] names the object it is about, such as one speed camera: posting the same key again
 * updates the alert (a countdown) without sounding it again, and once passed it is not alerted again on
 * this pass. [wants] is the most the source asks for, such as a chime only when over the limit; Settings
 * can only lower it. [expiresAt] is in [android.os.SystemClock.elapsedRealtime] time.
 *
 * [title] replaces the type's name, shown and spoken. [detail] is a short note shown after the distance,
 * never spoken, such as a message's age or its place in words. [limitKmh] shows a speed sign beside the alert, and
 * [speedKmh] the car's own speed beside the distance. [alsoFollows] is a second type whose setting the
 * alert must obey too, as a camera's over-limit chime goes when Speed camera is turned off. [average] is
 * what an average speed check under way shows. A [leading] alert, as a check under way, stays the main one
 * before all but critical alerts.
 */
data class Alert(
    val key: String,
    val type: AlertType,
    val expiresAt: Long,
    val wants: AlertLevel = type.defaultLevel,
    val metersAway: Int? = null,
    val secondsAway: Int? = null,
    val title: String? = null,
    val detail: String? = null,
    val limitKmh: Int? = null,
    val speedKmh: Int? = null,
    val alsoFollows: AlertType? = null,
    val average: AverageReading? = null,
    val leading: Boolean = false,
) {
    val priority: AlertPriority get() = type.priority
}

/**
 * An average speed check under way: the average so far ([averageKmh], null for the first seconds), and the
 * speed to keep for the average to end at the limit, never over it ([targetKmh]), which is the limit once
 * the time allowed is used up; or [slowDown] without a number when the speed would be unreasonably low.
 * [estimated] once part of it was driven without GPS, as in a tunnel.
 */
data class AverageReading(
    val averageKmh: Int?,
    val targetKmh: Int?,
    val slowDown: Boolean,
    val estimated: Boolean,
)
