package no.kasseth.ttlauncher.feature.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import no.kasseth.ttlauncher.ui.theme.BarTextButton
import no.kasseth.ttlauncher.ui.theme.ListRow

private enum class Task { RENAME, DELETE, PHONES, THEME }

/** [knownPhones] is empty if phones cannot be detected. */
@Composable
fun ManageProfilesScreen(
    profiles: List<Profile>,
    knownPhones: List<Phone>,
    simulated: Boolean,
    onAdd: (name: String) -> Unit,
    onCopy: (id: String, name: String) -> Unit,
    onRename: (id: String, name: String) -> Unit,
    onDelete: (id: String) -> Unit,
    onSetPhoneUse: (profileId: String, phone: Phone, calls: Boolean, music: Boolean) -> Unit,
    onSetTheme: (id: String, theme: ThemeId) -> Unit,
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
                onSetUse = { phone, calls, music -> onSetPhoneUse(profile.id, phone, calls, music) },
                onDone = finishTask,
            )
            Task.THEME -> ThemePicker(
                profileName = profile!!.name,
                current = profile.theme,
                onPick = { onSetTheme(profile.id, it) },
                onDone = finishTask,
            )
            null -> ProfileList(profiles, knownPhones.isNotEmpty(), onAdd, onCopy, start, onStartup, onDone)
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
                if (!profile.isGuest && canLinkPhones) {
                    BarDivider()
                    BarTextButton(stringResource(R.string.profile_phones), { onTask(Task.PHONES, profile.id) })
                }
                BarDivider()
                BarTextButton(stringResource(R.string.profile_theme), { onTask(Task.THEME, profile.id) })
                if (!profile.isGuest) {
                    BarDivider()
                    BarTextButton(stringResource(R.string.page_rename), { onTask(Task.RENAME, profile.id) })
                    BarDivider()
                    BarTextButton(stringResource(R.string.page_delete), { onTask(Task.DELETE, profile.id) })
                }
                BarDivider()
                BarTextButton(stringResource(R.string.profile_copy), { onCopy(profile.id, copyName) })
            }
        }
    }
}

@Composable
private fun ProfilePhones(
    profile: Profile,
    others: List<Profile>,
    knownPhones: List<Phone>,
    simulated: Boolean,
    onSetUse: (phone: Phone, calls: Boolean, music: Boolean) -> Unit,
    onDone: () -> Unit,
) {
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
        items(knownPhones, key = { it.id }) { phone ->
            val linked = profile.phones.find { it.id == phone.id }
            val sharedWith = others.filter { other -> other.phones.any { it.id == phone.id } }
            ListRow(Modifier.fillMaxWidth(), height = PhoneRowHeight) {
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(phone.name, style = MaterialTheme.typography.titleLarge)
                    val detail = if (linked != null && sharedWith.isNotEmpty()) {
                        stringResource(R.string.phone_also_linked, sharedWith.joinToString { it.name })
                    } else {
                        null
                    }
                    if (detail != null) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val calls = linked?.calls == true
                val music = linked?.music == true
                BarDivider()
                BarTextButton(stringResource(R.string.phone_calls), { onSetUse(phone, !calls, music) }, chosen = calls)
                BarDivider()
                BarTextButton(stringResource(R.string.phone_music), { onSetUse(phone, calls, !music) }, chosen = music)
            }
        }
    }
}

/** Room for a phone's name and the line under it saying which other profiles have it. */
private val PhoneRowHeight = 72.dp

@Composable
internal fun SimulatedNote(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
