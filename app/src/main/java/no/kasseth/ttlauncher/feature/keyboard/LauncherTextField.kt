package no.kasseth.ttlauncher.feature.keyboard

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The launcher's one-line text field, with our keyboard (or Android's, as Settings says). At most
 * [maxLength] characters, typed or pasted.
 */
@Composable
fun LauncherTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    maxLength: Int = DefaultMaxLength,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    KeyboardField(state, maxLength, keyboardOptions, onKeyboardAction) { keyboard ->
        OutlinedTextField(
            state = state,
            modifier = modifier.then(keyboard),
            label = { Text(label) },
            textStyle = MaterialTheme.typography.titleLarge,
            inputTransformation = InputTransformation.maxLengthReject(maxLength),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
        )
    }
}
