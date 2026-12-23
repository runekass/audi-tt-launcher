package no.kasseth.ttlauncher.feature.speed

import android.location.Location
import android.os.SystemClock
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.DisposableEffect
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

private val SignWhite = Color(0xFFF2F2F2)
private val SignRed = Color(0xFFD0101E)
private val SignBlack = Color(0xFF111111)

/** Below this height the source is left out. */
private val SourceHeight = 150.dp

/**
 * The speed limit of the road the car is on, from NVDB. Guidance only: the signs by the road always win,
 * and the widget shows no number whenever the position or the road is uncertain.
 */
@Composable
fun SpeedLimitWidget() {
    if (LocalInspectionMode.current) {
        SpeedLimitContent(kmh = 80, note = null, overAt = null)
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
    val match = remember(location, limits) {
        val ready = limits as? Limits.Ready
        if (location == null || ready == null) null else matchLimit(location.toFix(), ready.stretches)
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
    val speed = location?.takeIf { status == PositionStatus.GOOD }?.speedKmh()
    val soundOn = rememberSpeedWarningSound()
    val chime = remember { Chime(context) }
    DisposableEffect(chime) { onDispose { chime.release() } }
    val tracker = remember { OverLimitTracker() }
    var over by remember { mutableStateOf(false) }
    // Runs for every new position and whenever the limit or the position's status changes.
    LaunchedEffect(location, kmh) {
        val state = tracker.update(SystemClock.elapsedRealtime(), speed, kmh)
        over = state.over
        if (state.chime && soundOn) chime.play()
    }
    SpeedLimitContent(kmh, note?.let { stringResource(it) }, overAt = speed?.roundToInt()?.takeIf { over && kmh != null })
}

/** GPS speed, only when the GPS itself trusts it to within about 7 km/h. */
private fun Location.speedKmh(): Float? {
    if (!hasSpeed()) return null
    if (hasSpeedAccuracy() && speedAccuracyMetersPerSecond > SpeedAccuracyMetersPerSecond) return null
    return speed * 3.6f
}

@Composable
private fun rememberSpeedWarningSound(): Boolean {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as? LauncherApplication)?.settingsRepository?.settings }
        ?: return true
    return settings.collectAsStateWithLifecycle(GlobalSettings()).value.speedWarningSound
}

private fun Location.toFix(): Fix {
    val bearingTrusted = hasBearing() && hasSpeed() && speed >= BearingFromSpeed &&
        (!hasBearingAccuracy() || bearingAccuracyDegrees <= BearingAccuracyDegrees)
    return Fix(latitude, longitude, accuracy, if (bearingTrusted) bearing else null)
}

/** [overAt] is the car's speed while it is over the limit, else null. */
@Composable
private fun SpeedLimitContent(kmh: Int?, note: String?, overAt: Int?) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
        val showSource = maxHeight >= SourceHeight
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            SpeedSign(kmh, over = overAt != null, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
            if (overAt != null) {
                Text(
                    stringResource(R.string.speed_current, overAt),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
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
            if (showSource && overAt == null) {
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
private fun SpeedSign(kmh: Int?, over: Boolean, modifier: Modifier) {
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
    LauncherTheme { SpeedLimitContent(kmh = 80, note = null, overAt = null) }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitOverPreview() {
    LauncherTheme { SpeedLimitContent(kmh = 80, note = null, overAt = 91) }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitUnsurePreview() {
    LauncherTheme { SpeedLimitContent(kmh = null, note = "Unsure which road", overAt = null) }
}
