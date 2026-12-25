package no.kasseth.ttlauncher.feature.speed

import android.location.Location
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.maps.PositionStatus
import no.kasseth.ttlauncher.feature.maps.elapsedRealtimeMillis
import no.kasseth.ttlauncher.feature.maps.hasLocationPermission
import no.kasseth.ttlauncher.feature.maps.positionStatus
import no.kasseth.ttlauncher.feature.maps.rememberLocation
import no.kasseth.ttlauncher.feature.maps.rememberOnline
import no.kasseth.ttlauncher.ui.theme.LauncherTheme

/** Tiles within this distance of the car are fetched too, so the next one is ready before it is reached. */
private const val PrefetchMeters = 400.0

/** Below this speed the GPS bearing is noise, so it is not used to pick the road. */
private const val BearingFromSpeed = 3f
private const val BearingAccuracyDegrees = 30f
private const val SpeedAccuracyMetersPerSecond = 2f

/** While the car stays this close to where its heading was last trusted, as at a red light, that heading is kept. */
private const val KeepBearingMeters = 25f

/** A chime that cannot start within this long, as behind a long spoken alert, is dropped: it would come too late. */
private const val OverLimitChimeMillis = 3_000L

/** A touch target big enough to hit while driving. */
private val SoundButtonSize = 52.dp

private val SignWhite = Color(0xFFF2F2F2)
private val SignRed = Color(0xFFD0101E)
private val SignBlack = Color(0xFF111111)
private val LiveGreen = Color(0xFF4CAF50)
private val HeldAmber = Color(0xFFFFB300)
private val NoSignalRed = Color(0xFFF44336)

/** Below this height the source is left out. */
private val SourceHeight = 150.dp

/**
 * The speed limit of the road the car is on, from NVDB. Guidance only: the signs by the road always win.
 * When the limit cannot be known for the moment (the position is uncertain, two roads compete, the next
 * tile is loading), the last known limit stays on the sign with an icon saying it is not confirmed here.
 * Only a confirmed limit turns the sign red and plays the chime.
 */
@Composable
fun SpeedLimitWidget() {
    if (LocalInspectionMode.current) {
        SpeedLimitContent(SignState(80, live = true), SyncStatus.LIVE, note = null, speed = 72, over = false, soundOn = true, onToggleSound = {})
        return
    }
    val context = LocalContext.current
    val permitted = remember { hasLocationPermission(context) }
    val location = if (permitted) rememberLocation() else null
    val online = rememberOnline()
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) {
            delay(1_000)
            value = SystemClock.elapsedRealtime()
        }
    }
    val repository = remember { SpeedLimitRepository.get(context) }
    val center = location?.let { Tile.of(it.latitude, it.longitude) }
    val around = location?.let { Tile.near(it.latitude, it.longitude, PrefetchMeters) }
    var limits by remember { mutableStateOf<Limits>(Limits.Loading) }
    LaunchedEffect(center, around, online) {
        if (center == null || around == null) return@LaunchedEffect
        while (true) {
            val loaded = repository.load(center, around)
            // The previous tile's limits stay shown while the next one loads, as they cover the road near its edge.
            if (loaded is Limits.Ready || limits !is Limits.Ready) limits = loaded
            if (loaded is Limits.Ready && around.all { repository.has(it) }) break
            delay(RetryAfterMillis)
        }
    }

    val status = positionStatus(permitted, location?.accuracy, location?.let { now - it.elapsedRealtimeMillis() })
    val bearings = remember { BearingMemory() }
    // The last limit known for sure, as shown, and the ordinary limit of its road, used to stay on that road.
    var held by remember { mutableStateOf<Int?>(null) }
    var road by remember { mutableStateOf<Int?>(null) }
    val match = remember(location, limits, road) {
        val ready = limits as? Limits.Ready
        if (location == null || ready == null) null
        else matchLimit(bearings.fixOf(location), ready.stretches, previous = road)
    }
    val (kmh, note) = when (status) {
        PositionStatus.OFF -> null to R.string.map_position_off
        PositionStatus.SEARCHING -> null to R.string.map_position_searching
        PositionStatus.UNCERTAIN -> null to R.string.map_position_uncertain
        PositionStatus.GOOD -> when (limits) {
            Limits.Loading -> null to R.string.speed_loading
            Limits.Offline -> null to if (online) R.string.speed_unavailable else R.string.speed_offline
            is Limits.Ready -> when (match) {
                is Match.Limit -> match.kmh to null
                Match.Unsure -> null to R.string.speed_unsure
                Match.NoRoad, null -> null to R.string.speed_no_road
            }
        }
    }
    val roadKmh = (match as? Match.Limit)?.roadKmh?.takeIf { kmh != null }
    LaunchedEffect(kmh, roadKmh, status) {
        if (kmh != null) {
            held = kmh
            road = roadKmh
        } else if (status == PositionStatus.OFF) {
            held = null
            road = null
        }
    }
    val speed = location?.takeIf { status == PositionStatus.GOOD }?.speedKmh()
    val warning = rememberSpeedWarning()
    val soundOn = warning.settings.speedWarningSound
    val margin = kmh?.let { warning.settings.speedMarginFor(it) } ?: 0
    val delayMillis = warning.settings.speedWarningDelaySeconds * 1_000L
    // The chime goes through the alert centre, so it never plays over another alert's sound.
    val alerts = remember { (context.applicationContext as? LauncherApplication)?.alerts }
    val tracker = remember { OverLimitTracker() }
    var over by remember { mutableStateOf(false) }
    // Runs for every new position and whenever the limit or the position's status changes.
    LaunchedEffect(location, kmh, margin, delayMillis) {
        val time = SystemClock.elapsedRealtime()
        val state = tracker.update(time, speed, kmh, margin, delayMillis)
        over = state.over
        if (state.chime && soundOn) {
            alerts?.post(Alert(key = "over-limit-$time", type = AlertType.OVER_LIMIT, expiresAt = time + OverLimitChimeMillis))
        }
    }
    val variable = (match as? Match.Limit)?.variable?.takeIf { status == PositionStatus.GOOD && limits is Limits.Ready }
    val variableNote = variable?.let {
        stringResource(if (it.active == true) R.string.speed_variable_active else R.string.speed_variable_possible, stringResource(it.kind.label()))
    }
    val reason = note?.let { stringResource(it) }
    val last = held
    val sign = when {
        kmh != null -> SignState(kmh, live = true)
        last != null -> SignState(last, live = false, reason = reason)
        else -> null
    }
    SpeedLimitContent(
        sign = sign,
        sync = syncStatus(live = kmh != null, position = status, unreachable = limits is Limits.Offline),
        note = if (sign == null) reason else variableNote.takeIf { sign.live },
        speed = speed?.roundToInt(),
        over = over && kmh != null,
        soundOn = soundOn,
        onToggleSound = warning.setSound?.let { set -> { set(!soundOn) } },
    )
}

/**
 * The limit on the sign. [live] is false for the last known limit, kept while the current one cannot be
 * known; [reason] says why.
 */
private data class SignState(val kmh: Int, val live: Boolean, val reason: String? = null)

/** GPS speed, only when the GPS itself trusts it to within about 7 km/h. */
private fun Location.speedKmh(): Float? {
    if (!hasSpeed()) return null
    if (hasSpeedAccuracy() && speedAccuracyMetersPerSecond > SpeedAccuracyMetersPerSecond) return null
    return speed * 3.6f
}

/** [setSound] is null where the settings cannot be saved, as in previews. */
private class SpeedWarning(val settings: GlobalSettings, val setSound: ((Boolean) -> Unit)?)

/** The warning's settings, shared with the Speed warning page in Settings. */
@Composable
private fun rememberSpeedWarning(): SpeedWarning {
    val context = LocalContext.current
    val repository = remember { (context.applicationContext as? LauncherApplication)?.settingsRepository }
        ?: return SpeedWarning(GlobalSettings(), null)
    val settings by repository.settings.collectAsStateWithLifecycle(GlobalSettings())
    val scope = rememberCoroutineScope()
    return SpeedWarning(settings) { on ->
        scope.launch {
            try {
                repository.setSpeedWarningSound(on)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The button simply stays as it was; the setting in Settings can be tried again.
            }
        }
    }
}

private fun VariableKind.label(): Int = when (this) {
    VariableKind.SCHOOL -> R.string.speed_variable_school
    VariableKind.ENVIRONMENT -> R.string.speed_variable_environment
    VariableKind.SUMMER -> R.string.speed_variable_summer
    VariableKind.WINTER -> R.string.speed_variable_winter
    VariableKind.OTHER -> R.string.speed_variable_other
}

/**
 * The car's heading, only when the GPS trusts it. A heading taken while moving is kept while the car
 * stands still near the same spot, so a road whose two directions differ stays known at a red light.
 */
private class BearingMemory {
    private var last: Location? = null

    fun fixOf(location: Location): Fix {
        val trusted = location.hasBearing() && location.hasSpeed() && location.speed >= BearingFromSpeed &&
            (!location.hasBearingAccuracy() || location.bearingAccuracyDegrees <= BearingAccuracyDegrees)
        if (trusted) last = location
        val bearing = when {
            trusted -> location.bearing
            else -> last?.takeIf { it.distanceTo(location) <= KeepBearingMeters }?.bearing
        }
        if (bearing == null) last = null
        return Fix(location.latitude, location.longitude, location.accuracy, bearing)
    }
}

/** [sign] is null when no limit has been known yet; [speed] is the car's speed when the GPS trusts it. */
@Composable
private fun SpeedLimitContent(
    sign: SignState?,
    sync: SyncStatus,
    note: String?,
    speed: Int?,
    over: Boolean,
    soundOn: Boolean,
    onToggleSound: (() -> Unit)?,
) {
    Box(Modifier.fillMaxSize()) {
        SignAndNotes(sign?.kmh, note, speed, over)
        SignStatus(sync, sign?.reason ?: note, Modifier.align(Alignment.TopStart))
        if (onToggleSound != null) SoundButton(soundOn, onToggleSound, Modifier.align(Alignment.TopEnd))
    }
}

/** A bolt, always shown: green when the limit is known for this road, yellow while finding it, red without a signal. */
@Composable
private fun SignStatus(sync: SyncStatus, reason: String?, modifier: Modifier) {
    val description = when (sync) {
        SyncStatus.LIVE -> stringResource(R.string.speed_live)
        SyncStatus.SYNCING -> stringResource(R.string.speed_syncing, reason.orEmpty()).trimEnd(' ', ':')
        SyncStatus.NO_SIGNAL -> stringResource(R.string.speed_no_signal, reason.orEmpty()).trimEnd(' ', ':')
    }
    Box(modifier.size(SoundButtonSize), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.ic_bolt),
            contentDescription = description,
            modifier = Modifier.size(28.dp),
            tint = when (sync) {
                SyncStatus.LIVE -> LiveGreen
                SyncStatus.SYNCING -> HeldAmber
                SyncStatus.NO_SIGNAL -> NoSignalRed
            },
        )
    }
}

/** Mutes or unmutes the chime with one tap; the red sign is never muted. */
@Composable
private fun SoundButton(on: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .size(SoundButtonSize)
            .clip(CircleShape)
            .clickable(
                onClickLabel = stringResource(if (on) R.string.speed_mute else R.string.speed_unmute),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (on) R.drawable.ic_volume_on else R.drawable.ic_volume_off),
            contentDescription = stringResource(if (on) R.string.speed_sound_on else R.string.speed_sound_off),
            modifier = Modifier.size(28.dp),
            tint = if (on) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SignAndNotes(kmh: Int?, note: String?, speed: Int?, over: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
        val showSource = maxHeight >= SourceHeight
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            SpeedSign(kmh, over = over, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
            if (speed != null) {
                Text(
                    stringResource(R.string.speed_current, speed),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = if (over) FontWeight.Bold else null,
                    color = if (over) SignRed else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showSource && speed == null && note == null) {
                Text(
                    stringResource(R.string.speed_source),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * A Norwegian limit sign; with no limit, only a faint ring, so nothing can be read as a limit. Over the
 * limit the whole sign turns red, steady and without blinking.
 */
@Composable
internal fun SpeedSign(kmh: Int?, over: Boolean, modifier: Modifier) {
    val description = kmh?.let {
        stringResource(if (over) R.string.speed_over_description else R.string.speed_sign_description, it)
    }
    val faint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    BoxWithConstraints(
        modifier.semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        val ring = maxWidth * 0.12f
        Canvas(Modifier.matchParentSize()) {
            val stroke = ring.toPx()
            val outer = size.minDimension / 2
            if (kmh != null) {
                drawCircle(if (over) SignRed else SignWhite, radius = outer)
                drawCircle(SignRed, radius = outer - stroke / 2, style = Stroke(stroke))
            } else {
                drawCircle(faint, radius = outer - stroke / 6, style = Stroke(stroke / 3))
            }
        }
        if (kmh != null) {
            Box(Modifier.fillMaxSize().padding(ring * 1.25f), contentAlignment = Alignment.Center) {
                BasicText(
                    kmh.toString(),
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(
                        color = if (over) SignWhite else SignBlack,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 160.sp, stepSize = 2.sp),
                )
            }
        }
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitPreview() {
    LauncherTheme {
        SpeedLimitContent(SignState(80, live = true), SyncStatus.LIVE, note = null, speed = 76, over = false, soundOn = true, onToggleSound = {})
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitOverPreview() {
    LauncherTheme {
        SpeedLimitContent(SignState(80, live = true), SyncStatus.LIVE, note = null, speed = 91, over = true, soundOn = false, onToggleSound = {})
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitUnsurePreview() {
    LauncherTheme {
        SpeedLimitContent(
            SignState(80, live = false, reason = "Unsure which road"),
            SyncStatus.SYNCING,
            note = null,
            speed = 78,
            over = false,
            soundOn = true,
            onToggleSound = {},
        )
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitNothingYetPreview() {
    LauncherTheme {
        SpeedLimitContent(null, SyncStatus.NO_SIGNAL, note = "Finding position…", speed = null, over = false, soundOn = true, onToggleSound = {})
    }
}
