package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R

/** A question with a confirm button, and a cancel button unless [onCancel] is null. The caller handles Back. */
@Composable
fun ConfirmPanel(
    question: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: (() -> Unit)?,
    modifier: Modifier = Modifier,
    cancelLabel: String = stringResource(R.string.action_cancel),
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(question, style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onCancel != null) LauncherButton(cancelLabel, onCancel)
            LauncherButton(confirmLabel, onConfirm)
        }
    }
}
