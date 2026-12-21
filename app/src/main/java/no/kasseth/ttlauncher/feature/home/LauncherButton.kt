package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.ui.theme.Tile

/** Large button sized for use in a car. */
@Composable
fun LauncherButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** For one of several choices; null for an ordinary button. */
    chosen: Boolean? = null,
) {
    Tile(
        onClick = onClick,
        modifier = modifier.height(72.dp).alpha(if (enabled) 1f else 0.38f)
            .then(if (chosen != null) Modifier.semantics { selected = chosen } else Modifier),
        enabled = enabled,
        highlighted = chosen == true,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}
