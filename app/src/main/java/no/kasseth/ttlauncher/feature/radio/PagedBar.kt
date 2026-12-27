package no.kasseth.ttlauncher.feature.radio

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import no.kasseth.ttlauncher.ui.theme.LocalSkin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarSegment

/** The bar at the bottom of the media screen, and its paging buttons, are this tall: easy to hit while driving. */
val PagedBarHeight = 64.dp

/**
 * [names] in one bar, [PerPage] at a time in equal parts, with ‹ and › beside it to turn the page, like the
 * favourites bar in Rune's media picture. [chosen] is in the accent colour, and its page is shown whenever
 * it changes. With [numbered], each has its number before it, like preset buttons. [descriptions] is what
 * TalkBack reads for each; [empty] is shown when there are none.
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
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PageButton(R.drawable.ic_chevron_left, stringResource(R.string.media_page_back), enabled = shown > 0) {
            page = shown - 1
        }
        val edge = mediaColors().edge
        val skin = LocalSkin.current
        // A thin, even outline all round, without the glow along the bottom of the other bars.
        Row(
            Modifier.weight(1f).height(PagedBarHeight).clip(skin.shape).background(skin.tile, skin.shape)
                .border(1.dp, edge, skin.shape),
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
            val items = pageItems(shown, count).toList()
            for (slot in 0 until PerPage) {
                if (slot > 0) BarDivider()
                val i = items.getOrNull(slot)
                if (i == null) {
                    // Empty parts keep the others the same width on the last page.
                    Box(Modifier.weight(1f).fillMaxHeight())
                    continue
                }
                val isChosen = i == chosen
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
                            color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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

/** ‹ or ›, framed like the bar beside it. */
@Composable
private fun PageButton(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val edge = mediaColors().edge
    Box(
        Modifier.size(PagedBarHeight).clip(skin.shape).background(skin.tile, skin.shape).border(1.dp, edge, skin.shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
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
