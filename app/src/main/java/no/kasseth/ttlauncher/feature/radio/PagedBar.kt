package no.kasseth.ttlauncher.feature.radio

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.DockLight
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import no.kasseth.ttlauncher.ui.theme.chosenGlass
import no.kasseth.ttlauncher.ui.theme.chosenGlow

/** The touch area of the bar at the bottom of the media screen, and of its paging buttons: easy to hit while driving. */
val PagedBarHeight = 64.dp

/** What is drawn of the bar and its buttons, in the middle of their touch area, as in Rune's target. */
private val BandHeight = 48.dp
private val DividerWidth = 1.dp
private val GlowWidth = 6.dp

/**
 * [names] in one bar, [PerPage] at a time in equal parts, with ‹ and › beside it to turn the page, like the
 * favourites bar in Rune's media picture. [chosen] has the chosen dock button's light, and its page is shown
 * whenever it changes. With [numbered], each has its number before it, like preset buttons. [descriptions]
 * is what TalkBack reads for each; [empty] is shown when there are none.
 */
@Composable
fun PagedBar(
    names: List<String>,
    chosen: Int?,
    onClick: (Int) -> Unit,
    descriptions: List<String>,
    empty: String,
    modifier: Modifier = Modifier,
    numbered: Boolean = false,
) {
    val count = names.size
    var page by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(chosen, count) { chosen?.let { pageOf(it, count) }?.let { page = it } }
    val shown = clampPage(page, count)
    val pages = pageCount(count)
    val items = pageItems(shown, count).toList()
    val chosenSlot = chosen?.let { items.indexOf(it) }?.takeIf { it >= 0 }
    val colors = mediaColors()
    val accent = MaterialTheme.colorScheme.primary
    val light = remember(accent) { DockLight(accent) }
    val shape = LocalSkin.current.shape
    Row(
        modifier.fillMaxWidth().height(PagedBarHeight),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageButton(R.drawable.ic_chevron_left, stringResource(R.string.media_page_back), enabled = shown > 0) {
            page = shown - 1
        }
        Row(
            Modifier.weight(1f).fillMaxHeight().drawBehind {
                // The band, 48 dp in the middle of the 64 dp touch area.
                val top = (size.height - BandHeight.toPx()) / 2
                val band = Size(size.width, BandHeight.toPx())
                val bandOutline = shape.createOutline(band, layoutDirection, this@drawBehind)
                val outline = Path().apply { addOutline(bandOutline) }
                val bandRadius = (bandOutline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
                val slot = chosenSlot?.let {
                    val divider = DividerWidth.toPx()
                    val width = (size.width - (PerPage - 1) * divider) / PerPage
                    Rect(Offset(it * (width + divider), top), Size(width, band.height))
                }
                // The glow only outside the band, so a lit end does not show its square corners in the band's round ones.
                if (slot != null) {
                    translate(0f, top) {
                        clipPath(outline, ClipOp.Difference) {
                            // At the bar's ends it follows the band's round corners.
                            val atEnd = chosenSlot == 0 || chosenSlot == PerPage - 1
                            translate(0f, -top) { chosenGlow(light, slot, GlowWidth.toPx(), if (atEnd) bandRadius else 0f) }
                        }
                    }
                }
                translate(0f, top) {
                    clipPath(outline) {
                        drawRect(
                            Brush.horizontalGradient(0f to colors.barEnd, 0.5f to colors.barMiddle, 1f to colors.barEnd),
                            size = band,
                        )
                        if (slot != null) {
                            clipRect(slot.left, 0f, slot.right, band.height) {
                                translate(slot.left, 0f) {
                                    // chosenGlass fills its DrawScope; draw it in the slot's own size.
                                    drawGlassIn(light, slot.size)
                                }
                            }
                        }
                    }
                    drawPath(outline, colors.edge, style = Stroke(1.dp.toPx()))
                }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (count == 0) {
                Text(
                    empty,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                return@Row
            }
            for (slot in 0 until PerPage) {
                if (slot > 0) {
                    val lit = chosenSlot != null && (slot == chosenSlot || slot - 1 == chosenSlot)
                    Box(
                        Modifier.width(DividerWidth).height(BandHeight * 0.6f).background(
                            if (lit) light.dividerLit else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        ),
                    )
                }
                val i = items.getOrNull(slot)
                if (i == null) {
                    // Empty parts keep the others the same width on the last page.
                    Box(Modifier.weight(1f).fillMaxHeight())
                    continue
                }
                val isChosen = slot == chosenSlot
                BarSegment(
                    onClick = { onClick(i) },
                    modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {
                        contentDescription = descriptions[i]
                        selected = isChosen
                    },
                    padding = 10.dp,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (numbered) {
                            Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            names[i],
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (isChosen) FontWeight.SemiBold else null,
                            color = if (isChosen) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        PageButton(R.drawable.ic_chevron_right, stringResource(R.string.media_page_next), enabled = shown < pages - 1) {
            page = shown + 1
        }
    }
}

/** The chosen dock button's glass in a part [size] large, at the DrawScope's top left. */
private fun DrawScope.drawGlassIn(light: DockLight, size: Size) {
    inset(0f, 0f, this.size.width - size.width, this.size.height - size.height) { chosenGlass(light) }
}

/** ‹ or ›: 48 dp drawn, framed like the bar beside it, in a 64 dp touch area. */
@Composable
private fun PageButton(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val colors = mediaColors()
    Box(
        Modifier.size(PagedBarHeight).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(BandHeight).clip(skin.shape).background(colors.barArrow, skin.shape).border(1.dp, colors.edge, skin.shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(icon),
                contentDescription = description,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.3f),
            )
        }
    }
}
