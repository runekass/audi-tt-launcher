package no.kasseth.ttlauncher.feature.profiles

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import no.kasseth.ttlauncher.core.data.GUEST_PROFILE_ID
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.data.SettingsRepository
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.SpeedMarginMode
import no.kasseth.ttlauncher.core.model.StartupMode
import no.kasseth.ttlauncher.core.model.ThemeId

const val MAX_PROFILE_NAME_LENGTH = 24

enum class StartupPhase {
    /** Profiles and settings are being read. */
    LOADING,

    /** The last used profile is shown while looking for phones. */
    WAITING,

    /** The user has to choose a profile. */
    CHOOSING,
    DONE,
}

/** [activeId] is null until the first profile is chosen. */
data class ProfileSession(
    val phase: StartupPhase = StartupPhase.LOADING,
    val activeId: String? = null,
)

/** Decides which profile is in use. "Startup" is each time this is created, or [startUp] is called. */
class ProfileViewModel(
    private val repository: ProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val phones: PhoneSource,
) : ViewModel() {

    /** Null while loading. Empty if they cannot be read. */
    val profiles: StateFlow<List<Profile>?> = repository.profiles
        .catch {
            Log.e(TAG, "Loading profiles failed", it)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val settings: StateFlow<GlobalSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, GlobalSettings())

    private val _session = MutableStateFlow(ProfileSession())
    val session: StateFlow<ProfileSession> = _session.asStateFlow()

    val activeId: StateFlow<String?> = session.map { it.activeId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val connected = MutableStateFlow(emptySet<String>())

    /** Phones already taken into account, by choosing a profile or turning down an offer. */
    private val handled = MutableStateFlow(emptySet<String>())

    /** Profiles whose phone is connected now. */
    val connectedProfiles: StateFlow<List<Profile>> =
        combine(profiles, connected) { profiles, connected -> profiles.orEmpty().matching(connected) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Profiles to offer because their phone connected after startup. The profile in use never changes by itself. */
    val offer: StateFlow<List<Profile>> =
        combine(profiles, connected, handled, session) { profiles, connected, handled, session ->
            val all = profiles.orEmpty()
            val inUse = all.find { it.id == session.activeId }?.phones.orEmpty().map { it.id }
            if (session.phase == StartupPhase.DONE) all.matching(connected - handled - inUse.toSet()) else emptyList()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val failures = Channel<Unit>(Channel.CONFLATED)

    /** Emits when a change could not be saved. */
    val saveFailures: Flow<Unit> = failures.receiveAsFlow()

    val automaticAvailable: Boolean = phones.isAvailable

    /** Phones paired with the head unit, or why there are none. */
    val knownPhones: StateFlow<KnownPhones> = phones.knownPhones

    /** Whether the Phones screen is offered at all. */
    val canLinkPhones: Boolean = phones.canLink

    /** Reads the paired phones again: when the Phones screen comes back, as after pairing one. */
    fun refreshPhones() = phones.refresh()

    private val simulator = phones as? SimulatedPhoneSource

    /** The simulated phones, for setting when each connects; empty if the phones are real. */
    val simulatedPhones: List<Phone> = simulator?.phones.orEmpty()

    /** Seconds until each simulated phone connects, or null if the phones are real. */
    val simulatedDelays: StateFlow<Map<String, Int>>? = simulator?.delays
        ?.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private var startup: Job? = null
    private var search: Job? = null

    init {
        startUp()
    }

    fun startUp() {
        startup?.cancel()
        search?.cancel()
        connected.value = emptySet()
        handled.value = emptySet()
        _session.update { it.copy(phase = StartupPhase.LOADING) }
        startup = viewModelScope.launch {
            val available = profiles.filterNotNull().first()
            val settings = settingsRepository.settings.first()
            val last = available.find { it.id == settings.lastProfileId } ?: available.firstOrNull()
            when {
                last == null -> use(GUEST_PROFILE_ID)
                settings.startupMode == StartupMode.ALWAYS_ASK -> _session.update { it.copy(phase = StartupPhase.CHOOSING) }
                settings.startupMode == StartupMode.AUTOMATIC && phones.isAvailable ->
                    findProfile(last, settings.discoveryTimeoutSeconds)
                else -> use(last.id)
            }
        }
    }

    private suspend fun findProfile(meanwhile: Profile, timeoutSeconds: Int) {
        _session.value = ProfileSession(StartupPhase.WAITING, meanwhile.id)
        search = viewModelScope.launch {
            phones.connected
                .catch { Log.e(TAG, "Looking for phones failed", it) }
                .collect { connected.value = it }
        }
        withTimeoutOrNull(timeoutSeconds * 1_000L) {
            combine(profiles.filterNotNull(), connected) { all, connected -> all.isDecidedBy(all.matching(connected)) }
                .first { it }
        }
        val matched = profiles.value.orEmpty().matching(connected.value)
        handled.value = connected.value
        when (matched.size) {
            // Not remembered as the last used profile, because nobody chose it.
            0 -> use(GUEST_PROFILE_ID)
            1 -> {
                use(matched.single().id)
                remember(matched.single().id)
            }
            else -> _session.update { it.copy(phase = StartupPhase.CHOOSING) }
        }
    }

    /** Keeps the profile on screen, for when the user starts changing something. Phones then only lead to an offer. */
    fun stopWaiting() {
        if (_session.value.phase != StartupPhase.WAITING) return
        startup?.cancel()
        _session.update { it.copy(phase = StartupPhase.DONE) }
    }

    /** The user's own choice. */
    fun choose(id: String) {
        startup?.cancel()
        handled.value = connected.value
        use(id)
        remember(id)
    }

    fun dismissOffer() {
        handled.value = connected.value
    }

    fun setStartupMode(mode: StartupMode) = save { settingsRepository.setStartupMode(mode) }

    fun setDiscoveryTimeout(seconds: Int) = save { settingsRepository.setDiscoveryTimeout(seconds) }

    fun setSpeedWarningSound(on: Boolean) = save { settingsRepository.setSpeedWarningSound(on) }

    fun setSpeedMarginMode(mode: SpeedMarginMode) = save { settingsRepository.setSpeedMarginMode(mode) }

    fun setSpeedMarginKmh(kmh: Int) = save { settingsRepository.setSpeedMarginKmh(kmh) }

    fun setSpeedMarginPercent(percent: Int) = save { settingsRepository.setSpeedMarginPercent(percent) }

    fun setSpeedWarningMargin(limit: Int, kmh: Int) = save { settingsRepository.setSpeedWarningMargin(limit, kmh) }

    fun setSpeedWarningDelay(seconds: Int) = save { settingsRepository.setSpeedWarningDelay(seconds) }

    fun add(name: String) = save { repository.add(name) }

    /** Copies the profile's pages, theme and hub apps, but not its phones. */
    fun copy(id: String, name: String) = save { repository.add(name.take(MAX_PROFILE_NAME_LENGTH), copyFrom = id) }

    /** Ignores blank names. */
    fun rename(id: String, name: String) {
        val cleaned = name.trim().take(MAX_PROFILE_NAME_LENGTH)
        if (cleaned.isNotEmpty()) save { repository.rename(id, cleaned) }
    }

    /** Deleting the profile in use switches to the guest profile. */
    fun delete(id: String) {
        if (id == GUEST_PROFILE_ID) return
        if (_session.value.activeId == id) choose(GUEST_PROFILE_ID)
        save { repository.delete(id) }
    }

    fun setTheme(id: String, theme: ThemeId) = save { repository.setTheme(id, theme) }

    fun setAccent(theme: ThemeId, key: String) = save { settingsRepository.setAccent(theme, key) }

    fun setOwnKeyboard(on: Boolean) = save { settingsRepository.setOwnKeyboard(on) }

    fun setBlurredGlass(on: Boolean) = save { settingsRepository.setBlurredGlass(on) }

    fun setInHub(profileId: String, hub: AppHub, packageName: String, shown: Boolean) =
        save { repository.setInHub(profileId, hub, packageName, shown) }

    /** A phone used for neither calls nor music no longer belongs to the profile. */
    fun setPhoneUse(profileId: String, phone: Phone, calls: Boolean, music: Boolean) = save {
        if (calls || music) {
            repository.linkPhone(profileId, LinkedPhone(phone, calls, music))
        } else {
            repository.unlinkPhone(profileId, phone.id)
        }
    }

    fun setSimulatedDelay(phoneId: String, seconds: Int?) = save { simulator?.setDelay(phoneId, seconds) }

    private fun use(id: String) {
        _session.value = ProfileSession(StartupPhase.DONE, id)
    }

    private fun remember(id: String) = save { settingsRepository.setLastProfile(id) }

    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Saving profiles failed", e)
                failures.trySend(Unit)
            }
        }
    }

    private companion object {
        const val TAG = "ProfileViewModel"
    }
}
