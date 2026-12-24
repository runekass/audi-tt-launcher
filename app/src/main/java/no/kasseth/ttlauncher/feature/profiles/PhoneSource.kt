package no.kasseth.ttlauncher.feature.profiles

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import no.kasseth.ttlauncher.core.model.Phone

/** Why no phones can be listed. */
enum class PhoneProblem {
    /** The launcher has not been allowed to see paired Bluetooth devices. */
    PERMISSION,

    /** Bluetooth is off, or Android's Bluetooth cannot be reached. */
    BLUETOOTH_OFF,
}

/**
 * The phones that can be linked to a profile, or why there are none. [otherDevices] counts the other paired
 * devices, such as headsets, only so the screen can tell whether pairing reaches Android's Bluetooth at all.
 */
data class KnownPhones(
    val phones: List<Phone> = emptyList(),
    val problem: PhoneProblem? = null,
    val otherDevices: Int = 0,
)

/** Lists phones and tells which are connected. */
interface PhoneSource {
    /** Phones paired with the head unit, which can be linked to a profile. */
    val knownPhones: StateFlow<KnownPhones>

    /** Reads the paired phones again, such as after pairing one or being given the permission. */
    fun refresh() {}

    /** False if phones cannot be listed at all; the Phones button is then not shown. */
    val canLink: Boolean

    /** Ids of the phones connected now. Each collection starts a new search. */
    val connected: Flow<Set<String>>

    /** False if connected phones cannot be detected; automatic startup is then not offered. */
    val isAvailable: Boolean
}

object UnavailablePhoneSource : PhoneSource {
    override val knownPhones: StateFlow<KnownPhones> = MutableStateFlow(KnownPhones())
    override val canLink = false
    override val connected = flowOf(emptySet<String>())
    override val isAvailable = false
}

/**
 * Pretend phones for debug builds on the emulator. Each connects a chosen number of seconds after startup,
 * or never.
 */
class SimulatedPhoneSource(private val store: DataStore<Preferences>) : PhoneSource {
    override val isAvailable = true
    override val canLink = true

    val phones = listOf("A", "B", "C").map { Phone("simulated-$it", "Phone $it") }

    override val knownPhones: StateFlow<KnownPhones> = MutableStateFlow(KnownPhones(phones)).asStateFlow()

    /** Seconds until each phone connects, by phone id. Phones that never connect are left out. */
    val delays: Flow<Map<String, Int>> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { saved -> phones.mapNotNull { phone -> saved[key(phone.id)]?.let { phone.id to it } }.toMap() }

    override val connected: Flow<Set<String>> = flow {
        var elapsed = 0
        var present = emptySet<String>()
        emit(present)
        val arrivals = delays.first().entries.groupBy({ it.value }, { it.key }).toSortedMap()
        arrivals.forEach { (seconds, phones) ->
            delay((seconds - elapsed) * 1_000L)
            elapsed = seconds
            present = present + phones
            emit(present)
        }
    }

    /** [seconds] is null if the phone should not connect. Applies from the next search. */
    suspend fun setDelay(phoneId: String, seconds: Int?) {
        store.edit { if (seconds == null) it.remove(key(phoneId)) else it[key(phoneId)] = seconds }
    }

    private fun key(phoneId: String) = intPreferencesKey("delay-$phoneId")

    companion object {
        /** The last one is later than the longest waiting time. */
        val DelayChoices = listOf(null, 1, 4, 25)
    }
}
