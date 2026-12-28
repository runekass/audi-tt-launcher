package no.kasseth.ttlauncher.feature.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.feature.speed.SpeedSign
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.NormalAlertWhite
import no.kasseth.ttlauncher.ui.theme.WarningAmber

private val BannerHeight = 88.dp
private val MuteSize = 64.dp
private val CriticalRed = Color(0xFFD0101E)
private val HighAmber = WarningAmber

/**
 * The alerts under way, over the top of the home screen: the most important one large, with its distance
 * counting down, at most two more as icons, and the mute. Nothing to answer; it goes by itself.
 * [muteSize] is larger where the banner is drawn scaled down, so the mute stays at least 48 dp to touch.
 */
@Composable
fun AlertBanner(modifier: Modifier = Modifier, muteSize: Dp = MuteSize) {
    val centre = rememberAlertCentre() ?: return
    val shown by centre.shown.collectAsStateWithLifecycle()
    val muted by centre.muted.collectAsStateWithLifecycle()
    val main = shown.main ?: return
    AlertBannerContent(main, shown.small, muted, onMute = { if (muted) centre.unmute() else centre.mute() }, modifier, muteSize)
}

/** A crossed-out speaker while alert sounds are muted, so a forgotten mute is seen; a tap turns them on. */
@Composable
fun AlertMutedIndicator(modifier: Modifier = Modifier) {
    val centre = rememberAlertCentre() ?: return
    val muted by centre.muted.collectAsStateWithLifecycle()
    if (!muted) return
    Box(
        modifier.size(52.dp).clip(CircleShape).clickable(onClick = centre::unmute),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_volume_off),
            contentDescription = stringResource(R.string.alert_muted),
            modifier = Modifier.size(30.dp),
            tint = WarningAmber,
        )
    }
}

/** Null in previews and the editor, which have no alerts. */
@Composable
private fun rememberAlertCentre(): AlertCentre? {
    if (LocalInspectionMode.current) return null
    val context = LocalContext.current
    return remember { (context.applicationContext as? LauncherApplication)?.alerts }
}

@Composable
private fun AlertBannerContent(
    main: Alert,
    small: List<Alert>,
    muted: Boolean,
    onMute: () -> Unit,
    modifier: Modifier,
    muteSize: Dp = MuteSize,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(maxOf(BannerHeight, muteSize + 8.dp))
            .clip(MaterialTheme.shapes.medium)
            .background(Color.Black.copy(alpha = 0.9f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.width(10.dp).fillMaxHeight().background(main.priority.color()))
        val limit = main.limitKmh
        if (limit != null) {
            SpeedSign(limit, over = false, Modifier.size(60.dp))
        } else {
            Icon(painterResource(main.type.icon), contentDescription = null, Modifier.size(56.dp), tint = main.priority.color())
        }
        Column(Modifier.weight(1f)) {
            Text(
                main.title ?: stringResource(main.type.label),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val average = main.average
            val distance = main.metersAway?.let { distanceText(it) }
                ?.let { if (average != null) stringResource(R.string.alert_average_left, it) else it }
            val speed = main.speedKmh?.let { stringResource(R.string.alert_speed, it) }
            val line = (listOfNotNull(distance, speed) + averageParts(average) + listOfNotNull(main.detail)).joinToString("  ·  ")
            if (line.isNotEmpty()) {
                Text(line, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
            }
        }
        small.forEach { alert ->
            Icon(
                painterResource(alert.type.icon),
                contentDescription = alert.title ?: stringResource(alert.type.label),
                modifier = Modifier.size(40.dp),
                tint = alert.priority.color(),
            )
        }
        Box(
            Modifier.padding(end = 12.dp).size(muteSize).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onMute),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
                contentDescription = stringResource(if (muted) R.string.alert_unmute else R.string.alert_mute),
                modifier = Modifier.size(34.dp),
                tint = if (muted) WarningAmber else Color.White,
            )
        }
    }
}

/**
 * An average speed check: the average so far, marked as estimated after a tunnel, and the speed to keep, or
 * "Slow down" when no speed would do.
 */
@Composable
private fun averageParts(average: AverageReading?): List<String> {
    if (average == null) return emptyList()
    return listOfNotNull(
        average.averageKmh?.let {
            stringResource(if (average.estimated) R.string.alert_average_estimated else R.string.alert_average_now, it)
        },
        if (average.slowDown) stringResource(R.string.alert_average_slow_down) else average.targetKmh?.let { stringResource(R.string.alert_average_keep, it) },
    )
}

/** To 10 m under 1 km, then to a tenth of a km, as the countdown is read at a glance. */
@Composable
private fun distanceText(meters: Int): String =
    if (meters < 1000) {
        stringResource(R.string.alert_meters, ((meters / 10.0).roundToInt() * 10).coerceAtLeast(0))
    } else {
        val tenths = (meters / 100.0).roundToInt()
        stringResource(R.string.alert_kilometers, "${tenths / 10}.${tenths % 10}")
    }

@Composable
private fun AlertPriority.color(): Color = when (this) {
    AlertPriority.CRITICAL -> CriticalRed
    AlertPriority.HIGH -> HighAmber
    AlertPriority.NORMAL -> NormalAlertWhite
    AlertPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Preview(widthDp = 990, heightDp = 100, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun AlertBannerPreview() {
    LauncherTheme {
        AlertBannerContent(
            main = Alert("1", AlertType.SPEED_CAMERA, expiresAt = Long.MAX_VALUE, metersAway = 240, limitKmh = 80, speedKmh = 84),
            small = listOf(
                Alert("2", AlertType.SLIPPERY_ROAD, expiresAt = Long.MAX_VALUE),
                Alert("3", AlertType.PEDESTRIAN_CROSSING, expiresAt = Long.MAX_VALUE),
            ),
            muted = false,
            onMute = {},
            modifier = Modifier,
        )
    }
}

@Preview(widthDp = 990, heightDp = 100, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun AlertBannerAveragePreview() {
    LauncherTheme {
        AlertBannerContent(
            main = Alert(
                "1", AlertType.AVERAGE_SPEED, expiresAt = Long.MAX_VALUE, metersAway = 2400, limitKmh = 80,
                average = AverageReading(averageKmh = 84, targetKmh = 76, slowDown = false, estimated = false),
            ),
            small = emptyList(),
            muted = false,
            onMute = {},
            modifier = Modifier,
        )
    }
}

@Preview(widthDp = 990, heightDp = 100, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun AlertBannerCriticalPreview() {
    LauncherTheme {
        AlertBannerContent(
            main = Alert("1", AlertType.ROAD_CLOSED, expiresAt = Long.MAX_VALUE, metersAway = 1500),
            small = emptyList(),
            muted = true,
            onMute = {},
            modifier = Modifier,
        )
    }
}
