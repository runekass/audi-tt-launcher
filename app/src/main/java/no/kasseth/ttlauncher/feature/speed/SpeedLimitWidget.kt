package no.kasseth.ttlauncher.feature.speed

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.CarSpeedWhite
import no.kasseth.ttlauncher.ui.theme.LauncherTheme
import no.kasseth.ttlauncher.ui.theme.WarningAmber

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
 * The speed limit of the road the car is on, from NVDB, as worked out by [SpeedSignModel] for the whole
 * app. Guidance only: the signs by the road always win. When the limit cannot be known for the moment
 * (the position is uncertain, two roads compete, the next tile is loading, a tunnel), the last known limit
 * stays on the sign with an icon saying it is not confirmed here. Only a confirmed limit turns the sign red
 * and plays the chime.
 */
@Composable
fun SpeedLimitWidget() {
    if (LocalInspectionMode.current) {
        SpeedLimitContent(SpeedSignState(SignState(80, live = true), SyncStatus.LIVE, speed = 72), priorityRoad = true, onToggleSound = {})
        return
    }
    val context = LocalContext.current
    val app = remember { context.applicationContext as LauncherApplication }
    val model = app.speedSign
    val state by model.state.collectAsStateWithLifecycle()
    val priorityRoad by app.roadAlerts.priorityRoad.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    SpeedLimitContent(state, priorityRoad) {
        scope.launch {
            try {
                model.setSound(!state.soundOn)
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

/** [onToggleSound] is null where the setting cannot be saved. [priorityRoad] shows the diamond. */
@Composable
private fun SpeedLimitContent(state: SpeedSignState, priorityRoad: Boolean = false, onToggleSound: (() -> Unit)?) {
    val sign = state.sign
    val reason = (sign?.reason ?: state.note)?.let { stringResource(it) }
    val variableNote = state.variable?.let {
        stringResource(if (it.active == true) R.string.speed_variable_active else R.string.speed_variable_possible, stringResource(it.kind.label()))
    }
    val note = if (sign == null) reason else variableNote
    Box(Modifier.fillMaxSize()) {
        SignAndNotes(sign?.kmh, note, state.speed, state.over, priorityRoad)
        SignStatus(state.sync, reason, Modifier.align(Alignment.TopStart))
        if (onToggleSound != null) SoundButton(state.soundOn, onToggleSound, Modifier.align(Alignment.TopEnd))
    }
}

private val DiamondYellow = Color(0xFFF6C700)

/** The priority road sign: a yellow diamond in a white edge, with a thin dark rim so it stands out on dark glass. */
@Composable
private fun PriorityDiamond(modifier: Modifier) {
    val description = stringResource(R.string.speed_priority_road)
    Canvas(modifier.size(DiamondSize).semantics { contentDescription = description }) {
        fun diamond(inset: Float) = androidx.compose.ui.graphics.Path().apply {
            val c = size.width / 2
            moveTo(c, inset)
            lineTo(size.width - inset, c)
            lineTo(c, size.height - inset)
            lineTo(inset, c)
            close()
        }
        drawPath(diamond(0f), SignBlack)
        drawPath(diamond(size.width * 0.04f), SignWhite)
        drawPath(diamond(size.width * 0.2f), DiamondYellow)
    }
}

/** As tall as the speed line it stands on, so it takes room from the sign rather than covering the notes. */
private val DiamondSize = 32.dp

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
            tint = if (on) MaterialTheme.colorScheme.onSurfaceVariant else WarningAmber,
        )
    }
}

@Composable
private fun SignAndNotes(kmh: Int?, note: String?, speed: Int?, over: Boolean, priorityRoad: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
        val showSource = maxHeight >= SourceHeight
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            SpeedSign(kmh, over = over, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
            // The diamond on the line under the sign, before the car's speed: in the layout, never over a note.
            if (speed != null || priorityRoad) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (priorityRoad) PriorityDiamond(Modifier)
                    if (speed != null) {
                        Text(
                            stringResource(R.string.speed_current, speed),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (over) FontWeight.Bold else null,
                            color = if (over) SignRed else CarSpeedWhite,
                            maxLines = 1,
                        )
                    }
                }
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
        SpeedLimitContent(SpeedSignState(SignState(80, live = true), SyncStatus.LIVE, speed = 76), priorityRoad = true, onToggleSound = {})
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitOverPreview() {
    LauncherTheme {
        SpeedLimitContent(
            SpeedSignState(SignState(80, live = true), SyncStatus.LIVE, speed = 91, over = true, soundOn = false),
            onToggleSound = {},
        )
    }
}

/** The fullest sign: three digits, over the limit, a note and the diamond, none over another. */
@Preview(widthDp = 238, heightDp = 212, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitPriorityFullPreview() {
    LauncherTheme {
        SpeedLimitContent(
            SpeedSignState(SignState(110, live = true), SyncStatus.LIVE, variable = VariableNote(VariableKind.SCHOOL, null), speed = 121, over = true),
            priorityRoad = true,
            onToggleSound = {},
        )
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitTunnelPreview() {
    LauncherTheme {
        SpeedLimitContent(
            SpeedSignState(SignState(80, live = false, reason = R.string.speed_tunnel), SyncStatus.SYNCING),
            onToggleSound = {},
        )
    }
}

@Preview(widthDp = 220, heightDp = 200, showBackground = true, backgroundColor = 0xFF101114)
@Composable
private fun SpeedLimitNothingYetPreview() {
    LauncherTheme {
        SpeedLimitContent(SpeedSignState(note = R.string.map_position_searching), onToggleSound = {})
    }
}
