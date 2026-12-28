package no.kasseth.ttlauncher.feature.keyboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.home.dockLightStops
import no.kasseth.ttlauncher.ui.theme.DockLight
import no.kasseth.ttlauncher.ui.theme.IceBlue
import no.kasseth.ttlauncher.ui.theme.chosenGlass
import no.kasseth.ttlauncher.ui.theme.tintOf

/** The keyboard's colours after Rune's picture in ice blue, turned to the theme's accent as the dock's are. */
private class KeyboardLook(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val band = tint(0xFF162029)
    val middle = tint(0xFF46606F)
    val side = tint(0xFF424A55)
    val special = tint(0xFF29323D)
    val pressed = tint(0xFF378BAA)
    val glow = tint(0xFF46C8F0)
    // Measured in the picture: a 1.5 dp edge about 24 levels lighter than the key (#5A6A76 on #42525E,
    // #3E4C56 on #29343E), and a thin dark ring just outside it.
    val edge = Color.White.copy(alpha = 0.12f)
    val ring = Color.Black.copy(alpha = 0.3f)
    val light = DockLight(accent)
}

/**
 * Gives the screens in [content] our keyboard: while one of our fields has focus the keyboard is under the
 * screen, which gets the room above it, and Back closes it. With [ownKeyboard] off the fields use Android's.
 */
@Composable
fun WithLauncherKeyboard(ownKeyboard: Boolean, content: @Composable () -> Unit) {
    val host = remember { LauncherKeyboardHost() }
    SideEffect { host.ownKeyboard = ownKeyboard }
    CompositionLocalProvider(LocalLauncherKeyboard provides host) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            val target = host.target
            if (target != null && host.ownKeyboard) {
                val focus = LocalFocusManager.current
                BackHandler { focus.clearFocus() }
                LauncherKeyboard(target, Modifier.navigationBarsPadding())
            }
        }
    }
}

/** The keyboard's height on the screen: 600 less 371, as in the picture. */
val KeyboardHeightDp = KeyboardHeight.dp

/**
 * The launcher's own keyboard, typing into [target]. A key works as soon as it is touched, and several
 * fingers can be down at once; a held backspace deletes on. Every key is a button for TalkBack.
 */
@Composable
fun LauncherKeyboard(target: KeyboardTarget, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val look = remember(accent) { KeyboardLook(accent) }
    var symbols by remember { mutableStateOf(false) }
    var shifted by remember { mutableStateOf(false) }
    val keys = remember(symbols) { keyboardKeys(symbols) }
    val pressed = remember { mutableStateMapOf<PointerId, Key>() }
    val repeats = remember { mutableMapOf<PointerId, Job>() }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(target)
    // Read by the touch handling, which keeps running when 123 changes the keys under a finger.
    val currentKeys by rememberUpdatedState(keys)

    // The text and cursor our own last key press left. Shift is worked out in the press itself; this
    // only catches changes made otherwise (a tap that moves the cursor, the clear button, a paste), and so
    // never undoes a shift tapped just after a letter.
    val ownEdit = remember { mutableStateOf<Pair<String, TextRange>?>(null) }
    LaunchedEffect(target) {
        snapshotFlow { target.state.text.toString() to target.state.selection }.collect { now ->
            if (now == ownEdit.value) return@collect
            val (text, selection) = now
            shifted = capitalNext(target.capitals, text.substring(0, selection.min.coerceAtMost(text.length)))
        }
    }

    fun apply(field: KeyboardTarget, result: KeyResult) {
        val change = result.change ?: return
        field.state.apply(change)
        ownEdit.value = field.state.text.toString() to field.state.selection
        shifted = result.shiftedAfter
    }

    fun press(key: Key) {
        val field = current
        val state = field.state
        val start = state.selection.start
        val end = state.selection.end
        when (key.kind) {
            KeyKind.CHAR -> apply(
                field,
                pressTyping(state.text, start, end, key.char, shifted && !symbols, field.capitals, field.maxLength),
            )
            KeyKind.SPACE -> apply(field, pressTyping(state.text, start, end, ' ', false, field.capitals, field.maxLength))
            KeyKind.BACKSPACE -> apply(field, pressBackspace(state.text, start, end, shifted, field.capitals))
            KeyKind.SHIFT -> shifted = !shifted
            KeyKind.LAYER -> symbols = !symbols
            KeyKind.ACTION -> field.onAction()
        }
    }

    val labels = KeyLabels(
        action = stringResource(
            when (target.action) {
                KeyAction.SEARCH -> R.string.keyboard_search
                KeyAction.DONE -> R.string.keyboard_done
                KeyAction.NEXT -> R.string.keyboard_next
            },
        ),
        shift = stringResource(R.string.keyboard_shift),
        backspace = stringResource(R.string.keyboard_backspace),
        space = stringResource(R.string.keyboard_space),
        layer = stringResource(if (symbols) R.string.keyboard_letters else R.string.keyboard_numbers),
        comma = stringResource(R.string.keyboard_comma),
        period = stringResource(R.string.keyboard_period),
        search = target.action == KeyAction.SEARCH,
        symbols = symbols,
    )

    BoxWithConstraints(
        modifier.fillMaxWidth().height(KeyboardHeightDp).drawBehind { band(look) }
            .pointerInput(Unit) {
                val sx = size.width / density / KeyboardFrame
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (change.changedToDown()) {
                                val key = keyAt(currentKeys, change.position.x / density / sx, change.position.y / density)
                                if (key != null) {
                                    pressed[change.id] = key
                                    press(key)
                                    if (key.kind == KeyKind.BACKSPACE) {
                                        repeats[change.id] = scope.launch {
                                            var repeat = 0
                                            while (isActive) {
                                                delay(backspaceDelay(repeat++).milliseconds)
                                                press(key)
                                            }
                                        }
                                    }
                                }
                                change.consume()
                            } else if (change.changedToUp() || !change.pressed) {
                                pressed.remove(change.id)
                                repeats.remove(change.id)?.cancel()
                                change.consume()
                            }
                        }
                    }
                }
            },
    ) {
        val sx = maxWidth.value / KeyboardFrame
        val down = pressed.values.toSet()
        keys.forEach { key ->
            KeyView(
                key = key,
                look = look,
                sx = sx,
                pressed = key in down,
                shifted = shifted,
                labels = labels,
                onPress = { press(key) },
            )
        }
    }
}

/** What the keys without a letter read, and say to TalkBack. */
private class KeyLabels(
    val action: String,
    val shift: String,
    val backspace: String,
    val space: String,
    val layer: String,
    val comma: String,
    val period: String,
    /** Search has a magnifier before its name, as in the picture. */
    val search: Boolean,
    val symbols: Boolean,
)

@Composable
private fun KeyView(
    key: Key,
    look: KeyboardLook,
    sx: Float,
    pressed: Boolean,
    shifted: Boolean,
    labels: KeyLabels,
    onPress: () -> Unit,
) {
    val description = when (key.kind) {
        KeyKind.CHAR -> when (key.char) {
            ',' -> labels.comma
            '.' -> labels.period
            else -> letterFor(key.char, shifted).toString()
        }
        KeyKind.SPACE -> labels.space
        KeyKind.BACKSPACE -> labels.backspace
        KeyKind.SHIFT -> labels.shift
        KeyKind.LAYER -> labels.layer
        KeyKind.ACTION -> labels.action
    }
    val fill = when {
        pressed -> look.pressed
        key.kind == KeyKind.CHAR || key.kind == KeyKind.SPACE -> lerp(look.middle, look.side, sideShare(key))
        else -> look.special
    }
    Box(
        Modifier.offset(x = (key.left * sx).dp, y = key.top.dp).size((key.width * sx).dp, KeyHeight.dp)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    onPress()
                    true
                }
            }
            .drawBehind { keyFace(key, fill, look, pressed) },
        contentAlignment = Alignment.Center,
    ) {
        val lit = look.light.on
        when (key.kind) {
            KeyKind.CHAR -> Text(
                // Capitals on the keys, as in the picture; the signs as they are.
                key.char.uppercaseChar().toString(),
                color = Color.White,
                fontSize = 28.sp,
                maxLines = 1,
            )
            KeyKind.SPACE -> Text(labels.space, color = Color.White, fontSize = 20.sp, maxLines = 1)
            KeyKind.LAYER -> Text(if (labels.symbols) "ABC" else "123", color = Color.White, fontSize = 22.sp, maxLines = 1)
            KeyKind.SHIFT -> Canvas(Modifier.size(28.dp)) { shiftArrow(if (shifted) lit else Color.White, filled = shifted) }
            KeyKind.BACKSPACE -> Canvas(Modifier.size(width = 34.dp, height = 26.dp)) { backspaceMark(Color.White) }
            KeyKind.ACTION -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (labels.search) {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = lit, modifier = Modifier.size(24.dp))
                }
                Text(labels.action, color = lit, fontSize = 21.sp, maxLines = 1)
            }
        }
    }
}

/** The band, and the dock's lit line along its top with its light falling a little way down. */
private fun DrawScope.band(look: KeyboardLook) {
    drawRect(look.band)
    val stops = dockLightStops(size.width / density / 2, size.width / density)
    val light = look.light
    val line = Brush.horizontalGradient(*stops.map { (at, f) -> at to lerp(light.lineSide, light.lineMiddle, f) }.toTypedArray())
    val glow = Brush.horizontalGradient(*stops.map { (at, f) -> at to light.lineMiddle.copy(alpha = 0.18f * f) }.toTypedArray())
    val reach = 14.dp.toPx()
    drawRect(glow, size = Size(size.width, reach))
    // The glow fades out downwards.
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 1f to look.band, startY = 0f, endY = reach),
        size = Size(size.width, reach),
    )
    drawRect(line, size = Size(size.width, 2.dp.toPx()))
}

/** A key: its colour, a faint light edge, a glow while pressed, and Search's glass and lit outline. */
private fun DrawScope.keyFace(key: Key, fill: Color, look: KeyboardLook, pressed: Boolean) {
    val radius = KeyRadius.dp.toPx()
    if (pressed) {
        for (i in 5 downTo 1) {
            val spread = i * 1.5.dp.toPx()
            drawRoundRect(
                look.glow.copy(alpha = 0.06f * (6 - i)),
                topLeft = Offset(-spread, -spread),
                size = Size(size.width + 2 * spread, size.height + 2 * spread),
                cornerRadius = CornerRadius(radius + spread),
                style = Stroke(1.5.dp.toPx()),
            )
        }
    }
    if (!pressed) {
        val ring = 1.dp.toPx()
        drawRoundRect(
            look.ring,
            topLeft = Offset(-ring / 2, -ring / 2),
            size = Size(size.width + ring, size.height + ring),
            cornerRadius = CornerRadius(radius + ring / 2),
            style = Stroke(ring),
        )
    }
    if (key.kind == KeyKind.ACTION && !pressed) {
        val shape = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
        }
        clipPath(shape) { chosenGlass(look.light) }
    } else {
        drawRoundRect(fill, cornerRadius = CornerRadius(radius))
    }
    val line = 1.5.dp.toPx()
    drawRoundRect(
        if (key.kind == KeyKind.ACTION || pressed) look.light.chosenLine else look.edge,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(radius - line / 2),
        style = Stroke(line),
    )
}

/** Shift's arrow: an outline, filled while shift is on. */
private fun DrawScope.shiftArrow(color: Color, filled: Boolean) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.5f, h * 0.1f)
        lineTo(w * 0.92f, h * 0.55f)
        lineTo(w * 0.68f, h * 0.55f)
        lineTo(w * 0.68f, h * 0.9f)
        lineTo(w * 0.32f, h * 0.9f)
        lineTo(w * 0.32f, h * 0.55f)
        lineTo(w * 0.08f, h * 0.55f)
        close()
    }
    if (filled) drawPath(path, color)
    drawPath(path, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
}

/** Backspace: a key shape pointing left with a cross in it. */
private fun DrawScope.backspaceMark(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = 2.dp.toPx()
    val path = Path().apply {
        moveTo(w * 0.3f, h * 0.08f)
        lineTo(w * 0.95f, h * 0.08f)
        lineTo(w * 0.95f, h * 0.92f)
        lineTo(w * 0.3f, h * 0.92f)
        lineTo(w * 0.04f, h * 0.5f)
        close()
    }
    drawPath(path, color, style = Stroke(stroke, join = StrokeJoin.Round))
    val cx = w * 0.62f
    val cy = h * 0.5f
    val arm = h * 0.18f
    drawLine(color, Offset(cx - arm, cy - arm), Offset(cx + arm, cy + arm), stroke, StrokeCap.Round)
    drawLine(color, Offset(cx - arm, cy + arm), Offset(cx + arm, cy - arm), stroke, StrokeCap.Round)
}

private fun TextFieldState.apply(change: TextChange) {
    edit {
        replace(change.start, change.end, change.text)
        selection = TextRange(change.cursor)
    }
}
