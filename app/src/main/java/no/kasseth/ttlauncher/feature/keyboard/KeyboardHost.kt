package no.kasseth.ttlauncher.feature.keyboard

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import kotlinx.coroutines.awaitCancellation

/** What the key at the bottom right reads and does. */
enum class KeyAction { SEARCH, DONE, NEXT }

/** The field our keyboard types into, and what its action key does. */
class KeyboardTarget(
    val state: TextFieldState,
    val maxLength: Int,
    val capitals: Capitals,
    val action: KeyAction,
    val onAction: () -> Unit,
)

/**
 * Where our keyboard is shown: [target] is the field that has focus, null while none of ours has. With
 * [ownKeyboard] off (Settings, Keyboard, Android's) the fields use Android's keyboard as before.
 */
@Stable
class LauncherKeyboardHost {
    var ownKeyboard by mutableStateOf(true)
    var target by mutableStateOf<KeyboardTarget?>(null)
        private set

    fun attach(target: KeyboardTarget) {
        this.target = target
    }

    fun detach(target: KeyboardTarget) {
        if (this.target === target) this.target = null
    }
}

/** Null where no host is provided: the fields then use Android's keyboard. */
val LocalLauncherKeyboard = staticCompositionLocalOf<LauncherKeyboardHost?> { null }

/**
 * True while a keyboard is open, ours or Android's, so a screen can give its list the room: the media
 * screen leaves out its Back bar and menu, the place screens the space under the list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun keyboardOpen(): Boolean {
    val host = LocalLauncherKeyboard.current
    val ours = host != null && host.ownKeyboard && host.target != null
    return ours || WindowInsets.isImeVisible
}

/** Never starts Android's keyboard: the session waits until the field closes it. */
private val NoSystemKeyboard = PlatformTextInputInterceptor { _, _ -> awaitCancellation() }

/**
 * Wraps one of our text fields. While our keyboard is on, Android's keyboard is kept closed in it and ours
 * shows while it has focus; [content] puts the modifier it is given on the field. [onKeyboardAction] is the
 * field's own action, as for Android's keyboard; without one, Done and Search close the keyboard and Next
 * moves on to the next field.
 */
@Composable
fun KeyboardField(
    state: TextFieldState,
    maxLength: Int,
    keyboardOptions: KeyboardOptions,
    onKeyboardAction: KeyboardActionHandler?,
    content: @Composable (Modifier) -> Unit,
) {
    val host = LocalLauncherKeyboard.current
    if (host == null || !host.ownKeyboard) {
        content(Modifier)
        return
    }
    val focus = LocalFocusManager.current
    val action = keyActionOf(keyboardOptions.imeAction)
    val handler by rememberUpdatedState(onKeyboardAction)
    val target = remember(state, maxLength, keyboardOptions.capitalization, action) {
        KeyboardTarget(state, maxLength, capitalsOf(keyboardOptions.capitalization), action) {
            val default = {
                if (action == KeyAction.NEXT) focus.moveFocus(FocusDirection.Next) else focus.clearFocus()
                Unit
            }
            handler?.onKeyboardAction(default) ?: default()
        }
    }
    DisposableEffect(target) { onDispose { host.detach(target) } }
    InterceptPlatformTextInput(NoSystemKeyboard) {
        content(Modifier.onFocusChanged { if (it.hasFocus) host.attach(target) else host.detach(target) })
    }
}

private fun keyActionOf(ime: ImeAction): KeyAction = when (ime) {
    ImeAction.Search, ImeAction.Go -> KeyAction.SEARCH
    ImeAction.Next -> KeyAction.NEXT
    else -> KeyAction.DONE
}

private fun capitalsOf(capitalization: KeyboardCapitalization): Capitals = when (capitalization) {
    KeyboardCapitalization.Sentences, KeyboardCapitalization.Characters -> Capitals.FIRST
    KeyboardCapitalization.Words -> Capitals.WORDS
    else -> Capitals.NONE
}
