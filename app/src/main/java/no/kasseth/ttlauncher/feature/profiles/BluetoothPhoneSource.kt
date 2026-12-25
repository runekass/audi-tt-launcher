package no.kasseth.ttlauncher.feature.profiles

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.Phone

/**
 * The phones paired with Android's Bluetooth. Pairing itself is done in the system's Bluetooth settings;
 * this only lists the result. Whether the XTRONS pairs phones through Android at all, or through a
 * Bluetooth chip of its own, is not known yet (HARDWARE_TESTS.md).
 *
 * Phone identifiers are private: a phone's Bluetooth address is never stored, shown or logged, only
 * [phoneId] made from it. Nothing about the phones is logged.
 */
class BluetoothPhoneSource(private val context: Context) : PhoneSource {
    private val known = MutableStateFlow(KnownPhones())
    override val knownPhones: StateFlow<KnownPhones> = known.asStateFlow()
    override val canLink = true

    // Telling which phone is connected is the next step, once listing works in the car.
    override val connected = flowOf(emptySet<String>())
    override val isAvailable = false

    init {
        refresh()
    }

    override fun refresh() {
        known.value = read()
    }

    // The permission is checked first; a SecurityException is still caught, as some units differ.
    @SuppressLint("MissingPermission")
    private fun read(): KnownPhones {
        if (!hasPermission(context)) return KnownPhones(problem = PhoneProblem.PERMISSION)
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) return KnownPhones(problem = PhoneProblem.BLUETOOTH_OFF)
        return try {
            val unnamed = context.getString(R.string.phone_unnamed)
            val (phoneDevices, others) = adapter.bondedDevices.orEmpty()
                .partition { isPhone(it.bluetoothClass?.majorDeviceClass, nameOf(it)) }
            val phones = phoneDevices
                .map { Phone(phoneId(it.address), nameOf(it) ?: unnamed) }
                .distinctBy { it.id }
                .sortedBy { it.name.lowercase() }
            KnownPhones(phones, otherDevices = others.size)
        } catch (_: SecurityException) {
            KnownPhones(problem = PhoneProblem.PERMISSION)
        }
    }

    @SuppressLint("MissingPermission")
    private fun nameOf(device: BluetoothDevice): String? {
        // The alias is the name the user gave the phone in Bluetooth settings, if any.
        val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) device.alias else null
        return (alias ?: device.name)?.trim()?.takeIf { it.isNotEmpty() }
    }

    companion object {
        /** The permission needed to list paired devices; null where none has to be asked for. */
        val Permission: String? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

        fun hasPermission(context: Context): Boolean = Permission?.let {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        } ?: true

        /**
         * Only phones: not the car's own units, headsets, watches or OBD2 scanners. A device that does not
         * say what it is counts as a phone, as some Bluetooth stacks report no class for a phone paired from
         * the phone's side; but OBD2 scanners do not say either, and one was listed as a phone in the car
         * (Rune, 2026-12-25), so one named like a scanner is left out. A device that says it is a phone always
         * is one, whatever its name. The name is only compared here, never kept or logged.
         */
        fun isPhone(majorDeviceClass: Int?, name: String? = null): Boolean {
            if (majorDeviceClass == BluetoothClass.Device.Major.PHONE) return true
            val unknown = majorDeviceClass == null || majorDeviceClass == BluetoothClass.Device.Major.UNCATEGORIZED
            return unknown && (name == null || !isObdScanner(name))
        }

        /** The names OBD2 adapters are sold under, as also written "ELM 327" or "V-Gate". */
        private val ObdNames = listOf("elm327", "vgate", "vlink", "veepeak", "konnwei", "carista")

        /**
         * Only from the start of a word, and "obd" only within one: anywhere in the name it is also in
         * "Jakob Dahl" and "Jacob D".
         */
        private fun isObdScanner(name: String): Boolean {
            val words = name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            return words.any { it.startsWith("obd") } || words.indices.any { i ->
                val rest = words.drop(i).joinToString("")
                ObdNames.any { rest.startsWith(it) }
            }
        }

        /**
         * A stable id for a phone that does not reveal its Bluetooth address: a hash of it, the same every
         * time for the same phone, so a link to a profile survives pairing again.
         */
        fun phoneId(address: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("ttlauncher-phone:${address.uppercase()}".toByteArray())
            return "bt-" + digest.take(16).joinToString("") { "%02x".format(it) }
        }
    }
}
