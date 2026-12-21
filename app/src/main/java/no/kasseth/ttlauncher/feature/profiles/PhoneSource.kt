package no.kasseth.ttlauncher.feature.profiles

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import no.kasseth.ttlauncher.core.model.Phone

/** Tells which phones are connected. Whether the head unit can do this is unknown until Milestone 5. */
interface PhoneSource {
    /** Phones that can be linked to a profile. */
    val knownPhones: List<Phone>

    /** Ids of the phones connected now. Each collection starts a new search. */
    val connected: Flow<Set<String>>

    /** False if phones cannot be detected; automatic startup is then not offered. */
    val isAvailable: Boolean
}

object UnavailablePhoneSource : PhoneSource {
    override val knownPhones = emptyList<Phone>()
    override val connected = flowOf(emptySet<String>())
    override val isAvailable = false
}

/** Pretend phones for debug builds. Each connects a chosen number of seconds after startup, or never. */
class SimulatedPhoneSource(private val store: DataStore<Preferences>) : PhoneSource {
    override val isAvailable = true

    override val knownPhones = listOf("A", "B", "C").map { Phone("simulated-$it", "Phone $it") }

    /** Seconds until each phone connects, by phone id. Phones that never connect are left out. */
    val delays: Flow<Map<String, Int>> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { saved -> knownPhones.mapNotNull { phone -> saved[key(phone.id)]?.let { phone.id to it } }.toMap() }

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
