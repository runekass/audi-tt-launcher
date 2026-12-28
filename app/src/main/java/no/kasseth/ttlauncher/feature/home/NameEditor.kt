package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.keyboard.LauncherTextField

/** Edits [name]. Keep it at the top of the screen, so the keyboard does not cover it. The caller handles Back. */
@Composable
fun NameEditor(name: String, label: String, maxLength: Int, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val edited = rememberTextFieldState(name, initialSelection = TextRange(0, name.length))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val valid = edited.text.isNotBlank()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LauncherTextField(
            state = edited,
            label = label,
            modifier = Modifier.weight(1f).focusRequester(focus),
            maxLength = maxLength,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            onKeyboardAction = { if (valid) onSave(edited.text.toString()) },
        )
        LauncherButton(stringResource(R.string.action_cancel), onCancel)
        LauncherButton(stringResource(R.string.action_save), { onSave(edited.text.toString()) }, enabled = valid)
    }
}
