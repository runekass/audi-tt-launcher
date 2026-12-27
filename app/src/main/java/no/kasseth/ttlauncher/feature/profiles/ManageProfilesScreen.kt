package no.kasseth.ttlauncher.feature.profiles

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.ThemeId
import no.kasseth.ttlauncher.feature.home.ConfirmPanel
import no.kasseth.ttlauncher.feature.home.LauncherButton
import no.kasseth.ttlauncher.feature.home.NameEditor
import no.kasseth.ttlauncher.ui.theme.BarDivider
import no.kasseth.ttlauncher.ui.theme.BarIconButton
import no.kasseth.ttlauncher.ui.theme.BarSegment
import no.kasseth.ttlauncher.ui.theme.BarTextButton
import no.kasseth.ttlauncher.ui.theme.ListButtonWidth
import no.kasseth.ttlauncher.ui.theme.ListRow

private enum class Task { RENAME, DELETE, PHONES, THEME }

/** [canLinkPhones] is false if this unit cannot list phones at all; the Phones button is then hidden. */
@Composable
fun ManageProfilesScreen(
    profiles: List<Profile>,
    knownPhones: KnownPhones,
    canLinkPhones: Boolean,
    onRefreshPhones: () -> Unit,
    simulated: Boolean,
    onAdd: (name: String) -> Unit,
    onCopy: (id: String, name: String) -> Unit,
    onRename: (id: String, name: String) -> Unit,
    onDelete: (id: String) -> Unit,
    onSetPhoneUse: (profileId: String, phone: Phone, calls: Boolean, music: Boolean) -> Unit,
    onSetTheme: (id: String, theme: ThemeId) -> Unit,
    /** The colour chosen for each theme. */
    accents: Map<ThemeId, String>,
    onSetAccent: (ThemeId, String) -> Unit,
    onStartup: () -> Unit,
    onDone: () -> Unit,
) {
    var task by rememberSaveable { mutableStateOf<Task?>(null) }
    var profileId by rememberSaveable { mutableStateOf<String?>(null) }
    val profile = profiles.find { it.id == profileId }
    val finishTask = { task = null }
    val start = { newTask: Task, id: String ->
        profileId = id
        task = newTask
    }

    BackHandler { if (task != null) finishTask() else onDone() }

    Column(
        modifier = Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (task.takeIf { profile != null }) {
            Task.RENAME -> NameEditor(
                name = profile!!.name,
                label = stringResource(R.string.profile_name_label),
                maxLength = MAX_PROFILE_NAME_LENGTH,
                onSave = {
                    onRename(profile.id, it)
                    finishTask()
                },
                onCancel = finishTask,
            )
            Task.DELETE -> ConfirmPanel(
                question = stringResource(R.string.profile_delete_question, profile!!.name),
                confirmLabel = stringResource(R.string.page_delete),
                onConfirm = {
                    onDelete(profile.id)
                    finishTask()
                },
                onCancel = finishTask,
            )
            Task.PHONES -> ProfilePhones(
                profile = profile!!,
                others = profiles.filter { it.id != profile.id },
                knownPhones = knownPhones,
                simulated = simulated,
                onRefresh = onRefreshPhones,
                onSetUse = { phone, calls, music -> onSetPhoneUse(profile.id, phone, calls, music) },
                onDone = finishTask,
            )
            Task.THEME -> ThemePicker(
                profileName = profile!!.name,
                current = profile.theme,
                accents = accents,
                onPick = { onSetTheme(profile.id, it) },
                onPickAccent = onSetAccent,
                onDone = finishTask,
            )
            null -> ProfileList(profiles, canLinkPhones, onAdd, onCopy, start, onStartup, onDone)
        }
    }
}

@Composable
private fun ProfileList(
    profiles: List<Profile>,
    canLinkPhones: Boolean,
    onAdd: (String) -> Unit,
    onCopy: (String, String) -> Unit,
    onTask: (Task, String) -> Unit,
    onStartup: () -> Unit,
    onDone: () -> Unit,
) {
    // The guest profile is not counted.
    val newName = stringResource(R.string.profile_default_name, profiles.size)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.profiles_title),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
        )
        LauncherButton(stringResource(R.string.profiles_startup), onStartup)
        LauncherButton(stringResource(R.string.profiles_add), { onAdd(newName) })
        LauncherButton(stringResource(R.string.pages_done), onDone)
    }
    // A list like the podcasts: plain rows with a line under each, the buttons at the end.
    LazyColumn {
        items(profiles, key = { it.id }) { profile ->
            val copyName = stringResource(R.string.profile_copy_name, profile.name)
            ListRow(Modifier.fillMaxWidth()) {
                Text(
                    profile.name,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Icons, so the row stays short; TalkBack reads what each does to which profile.
                if (!profile.isGuest && canLinkPhones) {
                    BarDivider()
                    ProfileIcon(R.drawable.ic_smartphone, stringResource(R.string.profile_phones, profile.name)) {
                        onTask(Task.PHONES, profile.id)
                    }
                }
                BarDivider()
                ProfileIcon(R.drawable.ic_palette, stringResource(R.string.profile_theme, profile.name)) {
                    onTask(Task.THEME, profile.id)
                }
                if (!profile.isGuest) {
                    BarDivider()
                    ProfileIcon(R.drawable.ic_edit, stringResource(R.string.profile_rename, profile.name)) {
                        onTask(Task.RENAME, profile.id)
                    }
                    BarDivider()
                    ProfileIcon(R.drawable.ic_delete, stringResource(R.string.profile_delete, profile.name)) {
                        onTask(Task.DELETE, profile.id)
                    }
                }
                BarDivider()
                ProfileIcon(R.drawable.ic_copy, stringResource(R.string.profile_copy, profile.name)) {
                    onCopy(profile.id, copyName)
                }
            }
        }
    }
}

/**
 * The profile's devices, as in MBUX: first a row to pair a new phone, then one row per phone with a
 * phone and a music button that light up when chosen. Phones linked earlier but not paired now stay
 * listed, so they can still be unlinked. The list is read again whenever this screen comes back, as after
 * pairing in Bluetooth settings.
 */
@Composable
private fun ProfilePhones(
    profile: Profile,
    others: List<Profile>,
    knownPhones: KnownPhones,
    simulated: Boolean,
    onRefresh: () -> Unit,
    onSetUse: (phone: Phone, calls: Boolean, music: Boolean) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        onRefresh()
        onPauseOrDispose {}
    }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askedOnce = true
        onRefresh()
    }
    val askPermission = {
        val name = BluetoothPhoneSource.Permission
        // Android stops showing the question after it has been turned down; the app's settings remain.
        if (name == null || askedOnce) openAppSettings(context) else permission.launch(name)
    }
    val paired = knownPhones.phones
    val linkedOnly = profile.phones.map { it.phone }.filter { linked -> paired.none { it.id == linked.id } }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.phones_title, profile.name),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LauncherButton(stringResource(R.string.pages_done), onDone)
    }
    if (simulated) SimulatedNote(stringResource(R.string.phones_simulated))
    Text(
        stringResource(R.string.phones_use_not_applied),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LazyColumn {
        item(key = "pair") {
            ActionRow(
                title = stringResource(R.string.phones_pair),
                detail = stringResource(R.string.phones_pair_hint),
                icon = R.drawable.ic_bluetooth,
                onClick = { openBluetoothSettings(context) },
            )
        }
        when (knownPhones.problem) {
            PhoneProblem.PERMISSION -> item(key = "permission") {
                MessageRow(stringResource(R.string.phones_permission), stringResource(R.string.phones_allow), askPermission)
            }
            PhoneProblem.BLUETOOTH_OFF -> item(key = "off") {
                MessageRow(stringResource(R.string.phones_bluetooth_off), stringResource(R.string.phones_turn_on)) {
                    openBluetoothSettings(context)
                }
            }
            null -> if (paired.isEmpty() && linkedOnly.isEmpty()) {
                item(key = "none") {
                    // How many other devices Android's Bluetooth has paired tells whether pairing reaches Android at all.
                    val others = knownPhones.otherDevices
                    val text = if (others == 0) {
                        stringResource(R.string.phones_none_at_all)
                    } else {
                        pluralStringResource(R.plurals.phones_none_others, others, others)
                    }
                    MessageRow(text, action = null, onAction = {})
                }
            }
        }
        items(paired + linkedOnly, key = { it.id }) { phone ->
            val linked = profile.phones.find { it.id == phone.id }
            val sharedWith = others.filter { other -> other.phones.any { it.id == phone.id } }
            val detail = when {
                phone in linkedOnly -> stringResource(R.string.phone_not_paired)
                linked != null && sharedWith.isNotEmpty() ->
                    stringResource(R.string.phone_also_linked, sharedWith.joinToString { it.name })
                else -> null
            }
            val calls = linked?.calls == true
            val music = linked?.music == true
            ListRow(Modifier.fillMaxWidth(), height = PhoneRowHeight) {
                RowText(phone.name, detail, Modifier.weight(1f))
                BarDivider()
                BarIconButton(
                    R.drawable.ic_phone,
                    stringResource(R.string.phone_use_calls, phone.name),
                    onClick = { onSetUse(phone, !calls, music) },
                    width = ListButtonWidth,
                    chosen = calls,
                )
                BarDivider()
                BarIconButton(
                    R.drawable.ic_music,
                    stringResource(R.string.phone_use_music, phone.name),
                    onClick = { onSetUse(phone, calls, !music) },
                    width = ListButtonWidth,
                    chosen = music,
                )
            }
        }
    }
}

@Composable
private fun ProfileIcon(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    BarIconButton(icon, description, onClick, width = ListButtonWidth)
}

/** A whole row that does one thing, with its name in the accent colour, like MBUX's "Connect a new device". */
@Composable
private fun ActionRow(title: String, detail: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    ListRow(Modifier.fillMaxWidth(), height = PhoneRowHeight) {
        BarSegment(onClick, Modifier.weight(1f), padding = 4.dp) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(icon), contentDescription = null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text(detail, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Why phones are missing, with what to do about it at the end. */
@Composable
private fun MessageRow(text: String, action: String?, onAction: () -> Unit) {
    ListRow(Modifier.fillMaxWidth()) {
        RowText(text, detail = null, Modifier.weight(1f))
        if (action != null) {
            BarDivider()
            BarTextButton(action, onAction)
        }
    }
}

@Composable
private fun RowText(title: String, detail: String?, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The system's Bluetooth settings, where phones are paired; Android's settings if a unit has no such page. */
private fun openBluetoothSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        openOrIgnore(context, Intent(Settings.ACTION_SETTINGS))
    }
}

private fun openAppSettings(context: Context) {
    openOrIgnore(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
}

private fun openOrIgnore(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Nothing to open on this unit; the row stays, so the user is not left guessing.
    }
}

/** Room for a phone's name and the line under it saying which other profiles have it. */
private val PhoneRowHeight = 72.dp

@Composable
internal fun SimulatedNote(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
