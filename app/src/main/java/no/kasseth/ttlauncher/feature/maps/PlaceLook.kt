package no.kasseth.ttlauncher.feature.maps

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.keyboard.KeyboardField
import no.kasseth.ttlauncher.feature.keyboard.keyboardOpen
import no.kasseth.ttlauncher.ui.status.StatusRow
import no.kasseth.ttlauncher.ui.theme.HomeCorner
import no.kasseth.ttlauncher.ui.theme.IceBlue
import no.kasseth.ttlauncher.ui.theme.tintOf

/**
 * The place search's look, after Rune's keyboard-target picture (dp on 1024 x 600) in ice blue, turned to
 * the theme's accent as the dock's colours are. Shared by the search, the Navigation screen and Rename.
 */
class PlaceLook(private val accent: Color) {
    private fun tint(color: Long) = tintOf(Color(color), accent, IceBlue.color)
    val fieldGlass = tint(0xFF2B4657)
    val fieldEdge = tint(0xFF56A0C3)
    val fieldGlow = tint(0xFF46C8F0)
    val searchIcon = tint(0xFF76D5F5)
    val listTop = tint(0xFF213442)
    val listBottom = tint(0xFF263D4F)
    val listEdge = tint(0xFF34505F)
    val divider = tint(0xFF34495A)
    val grey = tint(0xFFA9BBC9)
    val pin = tint(0xFFA8B8C2)
    val clear = tint(0xFF8F9FAC)
    val clearMark = tint(0xFF202E3C)
    val lit = tint(0xFF7FE6FB)
}

@Composable
fun rememberPlaceLook(): PlaceLook {
    val accent = MaterialTheme.colorScheme.primary
    return remember(accent) { PlaceLook(accent) }
}

/** Where the picture puts the field and the list, on a 1024 dp wide screen. */
private const val Frame = 1024f
private const val BoxLeft = 74f
private const val BoxRight = 950f
private const val FieldTop = 76f
private const val FieldHeight = 62f
private const val ListTop = 158f

/** Rows of the list are this tall; the whole row is its touch area. */
val PlaceRowHeight = 73.dp

private val Radius = 12.dp
private val Shape = RoundedCornerShape(Radius)

/** The text's start in the field and in the rows, so they line up as in the picture. */
private val TextStart = 63.dp
private val IconCentre = 32.dp

/** The logo in the field: 98 x 18 dp with 10 dp clear on each side, so the text starts 118 dp in. */
private val LogoTextStart = 10.dp + 18.dp * (98f / 18f) + 10.dp
private val LogoLift = 2.5.dp

/**
 * A screen of the place search's look: Home in the top corner and the status row as on the media screen,
 * [field] at the picture's place and a glass box under it with [list], down to the keyboard. [strip] is
 * at the bottom of the box, always above the keyboard.
 */
@Composable
fun PlaceScreen(
    onHome: () -> Unit,
    field: (@Composable () -> Unit)?,
    list: @Composable ColumnScope.() -> Unit,
    strip: (@Composable RowScope.() -> Unit)? = null,
) {
    val look = rememberPlaceLook()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sx = maxWidth.value / Frame
        val start = (BoxLeft * sx).dp
        val width = ((BoxRight - BoxLeft) * sx).dp
        // Less room under the box while the keyboard is open, so more of the list shows.
        val bottom = if (keyboardOpen()) 8.dp else 16.dp
        // Clear of the system bars as the media screen is; with them hidden, as on the head unit, nothing moves.
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(bottom = bottom)) {
            if (field != null) {
                Box(Modifier.padding(start = start, top = FieldTop.dp).width(width).height(FieldHeight.dp)) { field() }
            }
            val gap = if (field != null) (ListTop - FieldTop - FieldHeight).dp else 0.dp
            val top = if (field != null) gap else FieldTop.dp
            Column(
                Modifier.padding(start = start, top = top).width(width).weight(1f)
                    .clip(Shape)
                    .drawBehind { listGlass(look) },
            ) {
                Column(Modifier.weight(1f).fillMaxWidth(), content = list)
                if (strip != null) {
                    Box(Modifier.fillMaxWidth().height(1.dp).drawBehind { drawRect(look.divider) })
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = strip)
                }
            }
        }
        StatusRow(Modifier.align(Alignment.TopStart).safeDrawingPadding())
        HomeCorner(onHome, Modifier.align(Alignment.TopStart))
    }
}

private fun DrawScope.listGlass(look: PlaceLook) {
    val radius = CornerRadius(Radius.toPx())
    drawRoundRect(Brush.verticalGradient(listOf(look.listTop, look.listBottom)), cornerRadius = radius)
    val line = 1.dp.toPx()
    drawRoundRect(
        look.listEdge,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = radius,
        style = Stroke(line),
    )
}

/**
 * The glass field: [icon] at the start, the text in 28 sp, and a clear button with a 64 dp touch area at
 * the end while there is text. [placeholder] shows while it is empty; at most [maxLength] characters. With
 * [googleLogo], Google's official Google Maps logo stands at the start in place of [icon], unchanged and 18 dp
 * high with its clear space, and the text starts after it.
 */
@Composable
fun PlaceField(
    state: TextFieldState,
    placeholder: String,
    maxLength: Int,
    keyboardOptions: KeyboardOptions,
    onKeyboardAction: KeyboardActionHandler,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_search,
    googleLogo: Boolean = false,
) {
    val look = rememberPlaceLook()
    val textStart = if (googleLogo) LogoTextStart else TextStart
    KeyboardField(state, maxLength, keyboardOptions, onKeyboardAction) { keyboard ->
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxSize().then(keyboard),
        inputTransformation = InputTransformation.maxLengthReject(maxLength),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TextStyle(color = Color.White, fontSize = 28.sp),
        cursorBrush = SolidColor(look.searchIcon),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        decorator = { inner ->
            Box(Modifier.fillMaxSize().drawBehind { fieldGlass(look) }, contentAlignment = Alignment.CenterStart) {
                if (googleLogo) {
                    // 10 dp clear at its left, right and top and 5 dp under it (in GoogleMapsLogo); moved up
                    // by half the difference, so the logo itself is in the middle of the field's height.
                    GoogleMapsLogo(Modifier.offset(y = -LogoLift))
                } else {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        tint = look.searchIcon,
                        modifier = Modifier.offset(x = IconCentre - 16.dp).size(32.dp),
                    )
                }
                Box(Modifier.padding(start = textStart, end = 64.dp).fillMaxWidth()) {
                    if (state.text.isEmpty()) {
                        Text(placeholder, color = look.grey, fontSize = 28.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
                if (state.text.isNotEmpty()) {
                    ClearButton(look, { state.clearText() }, Modifier.align(Alignment.CenterEnd))
                }
            }
        },
    )
    }
}

/** The field's glass: a soft glow round it, the fill, and a 1.5 dp edge. */
private fun DrawScope.fieldGlass(look: PlaceLook) {
    val radius = Radius.toPx()
    for (i in 6 downTo 1) {
        val spread = i * 1.5.dp.toPx()
        drawRoundRect(
            look.fieldGlow.copy(alpha = 0.035f * (7 - i)),
            topLeft = Offset(-spread, -spread),
            size = Size(size.width + 2 * spread, size.height + 2 * spread),
            cornerRadius = CornerRadius(radius + spread),
            style = Stroke(1.5.dp.toPx()),
        )
    }
    drawRoundRect(look.fieldGlass, cornerRadius = CornerRadius(radius))
    val line = 1.5.dp.toPx()
    drawRoundRect(
        look.fieldEdge,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(radius - line / 2),
        style = Stroke(line),
    )
}

/** A grey circle with a dark cross, 24 dp, in a 64 dp touch area. */
@Composable
private fun ClearButton(look: PlaceLook, onClick: () -> Unit, modifier: Modifier) {
    val description = stringResource(R.string.navigation_clear)
    Box(
        modifier.size(64.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            drawCircle(look.clear)
            val arm = size.minDimension * 0.22f
            val c = center
            val width = 2.2.dp.toPx()
            drawLine(look.clearMark, Offset(c.x - arm, c.y - arm), Offset(c.x + arm, c.y + arm), width, StrokeCap.Round)
            drawLine(look.clearMark, Offset(c.x - arm, c.y + arm), Offset(c.x + arm, c.y - arm), width, StrokeCap.Round)
        }
    }
}

/**
 * One row of the list, 73 dp: [icon] (a pin by default), [title] in semibold 21 and [subtitle] in grey 17
 * under it, and [trailing] at the end. A tap anywhere on the row does [onClick]; a thin line divides it
 * from the next unless it is [last].
 */
@Composable
fun PlaceListRow(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes icon: Int? = R.drawable.ic_place_pin,
    iconTint: Color? = null,
    last: Boolean = false,
    titleEnd: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val look = rememberPlaceLook()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(PlaceRowHeight)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(TextStart), contentAlignment = Alignment.CenterStart) {
                if (icon != null) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        tint = iconTint ?: look.pin,
                        modifier = Modifier.offset(x = IconCentre - 14.dp).size(28.dp),
                    )
                }
            }
            Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f, fill = false),
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    titleEnd?.invoke()
                }
                if (subtitle != null) {
                    Text(subtitle, color = look.grey, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing?.invoke(this)
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).drawBehind { drawRect(look.divider) })
    }
}

/** A short note in the list, in grey, as tall as a row unless [height] says otherwise. */
@Composable
fun PlaceNote(text: String, modifier: Modifier = Modifier, height: Dp = PlaceRowHeight) {
    val look = rememberPlaceLook()
    Box(Modifier.fillMaxWidth().heightIn(min = height).then(modifier), contentAlignment = Alignment.CenterStart) {
        Text(
            text,
            modifier = Modifier.padding(start = TextStart, end = 16.dp),
            color = look.grey,
            fontSize = 17.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A word as a button at the end of a row, 64 dp high at least; [lit] in the accent's light. */
@Composable
fun PlaceRowButton(label: String, onClick: () -> Unit, lit: Boolean = false, width: Dp = 120.dp) {
    val look = rememberPlaceLook()
    Box(
        Modifier.width(width).height(PlaceRowHeight).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (lit) look.lit else Color.White, fontSize = 21.sp, maxLines = 1)
    }
}

/** Space at the end of a strip, so its contents keep off the box's rounded corner. */
@Composable
fun RowScope.StripSpacer() = Spacer(Modifier.weight(1f))
