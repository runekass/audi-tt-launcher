package no.kasseth.ttlauncher.ui.status

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import no.kasseth.ttlauncher.feature.alerts.AlertMutedIndicator
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.flowOf
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.core.net.Transport
import no.kasseth.ttlauncher.feature.maps.GuidanceState
import no.kasseth.ttlauncher.feature.maps.arrivalText
import no.kasseth.ttlauncher.feature.widgets.formatTime
import no.kasseth.ttlauncher.feature.widgets.rememberCurrentTime
import no.kasseth.ttlauncher.ui.theme.IceBlue
import no.kasseth.ttlauncher.ui.theme.tintOf

/** The row's middle, and its text. */
const val StatusRowMiddle = 28f
private val StatusText = 20.sp

/** The arrival starts here, right of the Home corner; the clock ends here, left of the Messages corner. */
private const val ArrivalLeft = 124f
private const val ClockRight = 900f

/** The width the row's places are given for; a wider screen spreads them out. */
private const val Frame = 1024f

/** The status row's colours in ice blue, turned to the theme's accent. */
private class StatusColors(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val text = Color.White
    val distance = tint(0xFFDCEBF3)
    val unlit = tint(0xFF3D5567)
}

/**
 * The row along the top of a screen, after Rune's picture of his Mercedes and the media-screen target: the
 * arrival while a route runs at the left, the internet and the clock at the right, all centred at y 28,
 * without a background and not tappable. Shared, so the map screen can have it too.
 */
@Composable
fun StatusRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as? LauncherApplication }
    val accent = MaterialTheme.colorScheme.primary
    val colors = remember(accent) { StatusColors(accent) }
    BoxWithConstraints(modifier.fillMaxWidth().height((StatusRowMiddle * 2).dp)) {
        val sx = maxWidth.value / Frame
        if (app != null) {
            val guiding by app.guidance.state.collectAsStateWithLifecycle()
            val turn by app.guidance.nextTurn.collectAsStateWithLifecycle()
            // Only while a route runs; without a value, nothing.
            val arrival = if (guiding is GuidanceState.Guiding) arrivalText(turn) else null
            if (arrival != null) {
                ArrivalPart(arrival.time, arrival.distance, colors, Modifier.align(Alignment.CenterStart).offset(x = (ArrivalLeft * sx).dp))
            }
        }
        StatusSigns(Modifier.align(Alignment.CenterEnd).padding(end = statusSignsEnd(maxWidth.value).dp))
    }
}

/** How far from the right edge of a [width] dp wide row the clock ends: left of the Messages corner. */
fun statusSignsEnd(width: Float): Float = (width - ClockRight * width / Frame).coerceAtLeast(0f)

/**
 * The internet sign and the clock, as at the right of the status row. [muted] adds the crossed-out speaker
 * before them while alert sounds are muted, as the map start page has no other place for it.
 */
@Composable
fun StatusSigns(modifier: Modifier = Modifier, muted: Boolean = false) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as? LauncherApplication }
    val accent = MaterialTheme.colorScheme.primary
    val colors = remember(accent) { StatusColors(accent) }
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (muted) AlertMutedIndicator()
        if (app != null) {
            val network by app.network.state.collectAsStateWithLifecycle()
            // The mobile signal is listened to only while the bars could show.
            val levels = remember(network.transport == Transport.WIFI) {
                if (network.transport == Transport.WIFI) flowOf(null) else app.network.signalLevel
            }
            val level by levels.collectAsStateWithLifecycle(null)
            InternetSign(internetIcon(network, level), colors)
        }
        Text(
            formatTime(rememberCurrentTime()),
            color = colors.text,
            fontSize = StatusText,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** A small chequered flag, the arrival time, a thin divider and the distance left ("10:12 | 8 km"). */
@Composable
private fun ArrivalPart(time: String, distance: String?, colors: StatusColors, modifier: Modifier) {
    val description = distance?.let { stringResource(R.string.navigation_arrival_distance, time, it) }
        ?: stringResource(R.string.navigation_arrival, time)
    Row(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_status_arrival), contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.text)
        Text(time, color = colors.text, fontSize = StatusText, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (distance != null) {
            Box(Modifier.width(1.dp).height(20.dp).padding(vertical = 1.dp).drawDivider(colors.distance))
            Text(distance, color = colors.distance, fontSize = StatusText, maxLines = 1)
        }
    }
}

private fun Modifier.drawDivider(color: Color) = drawBehind { drawRect(color.copy(alpha = 0.6f)) }

/** Wi-Fi, 4 bars or the plain online sign, crossed out when the internet is not reached. */
@Composable
private fun InternetSign(icon: InternetIcon, colors: StatusColors) {
    val description = when (icon) {
        is InternetIcon.Wifi -> stringResource(if (icon.crossed) R.string.status_wifi_offline else R.string.status_wifi)
        is InternetIcon.Bars -> if (icon.crossed) {
            stringResource(R.string.status_mobile_offline)
        } else {
            stringResource(R.string.status_mobile, icon.lit)
        }
        is InternetIcon.Online -> stringResource(if (icon.crossed) R.string.status_offline else R.string.status_online)
    }
    Box(Modifier.size(24.dp).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        when (icon) {
            is InternetIcon.Wifi -> Icon(painterResource(R.drawable.ic_status_wifi), null, Modifier.size(24.dp), tint = colors.text)
            is InternetIcon.Online -> Icon(painterResource(R.drawable.ic_status_online), null, Modifier.size(22.dp), tint = colors.text)
            is InternetIcon.Bars -> Canvas(Modifier.size(22.dp, 18.dp)) { drawBars(icon.lit, colors) }
        }
        if (icon.crossed) Canvas(Modifier.size(24.dp)) { drawCross(colors) }
    }
}

/** Four bars rising to the right, [lit] of them in white and the rest unlit. */
private fun DrawScope.drawBars(lit: Int, colors: StatusColors) {
    val gap = 2.dp.toPx()
    val width = (size.width - 3 * gap) / 4
    for (i in 0 until 4) {
        val height = size.height * (i + 1) / 4
        drawRoundRect(
            if (i < lit) colors.text else colors.unlit,
            topLeft = Offset(i * (width + gap), size.height - height),
            size = androidx.compose.ui.geometry.Size(width, height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()),
        )
    }
}

/** A line from top left to bottom right, with a dark edge so it stands out over the icon. */
private fun DrawScope.drawCross(colors: StatusColors) {
    val inset = 2.dp.toPx()
    val from = Offset(inset, inset)
    val to = Offset(size.width - inset, size.height - inset)
    drawLine(Color.Black, from, to, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(colors.text, from, to, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
}
