package no.kasseth.ttlauncher.feature.profiles

import android.bluetooth.BluetoothClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothPhoneSourceTest {
    // Made-up addresses, not of any real phone.
    private val first = "00:11:22:33:44:55"
    private val second = "00:11:22:33:44:56"

    @Test
    fun theIdNeverContainsTheAddress() {
        val id = BluetoothPhoneSource.phoneId(first)
        assertFalse(id.contains("00:11", ignoreCase = true))
        assertFalse(id.contains("001122", ignoreCase = true))
        assertTrue(id.matches(Regex("bt-[0-9a-f]{32}")))
    }

    @Test
    fun theSamePhoneAlwaysGetsTheSameId() {
        assertEquals(BluetoothPhoneSource.phoneId(first), BluetoothPhoneSource.phoneId(first.lowercase()))
        assertNotEquals(BluetoothPhoneSource.phoneId(first), BluetoothPhoneSource.phoneId(second))
    }

    @Test
    fun onlyPhonesAreListed() {
        assertTrue(BluetoothPhoneSource.isPhone(BluetoothClass.Device.Major.PHONE))
        assertFalse(BluetoothPhoneSource.isPhone(BluetoothClass.Device.Major.AUDIO_VIDEO))
        assertFalse(BluetoothPhoneSource.isPhone(BluetoothClass.Device.Major.WEARABLE))
    }

    @Test
    fun aDeviceThatDoesNotSayWhatItIsCountsAsAPhone() {
        assertTrue(BluetoothPhoneSource.isPhone(null))
        assertTrue(BluetoothPhoneSource.isPhone(BluetoothClass.Device.Major.UNCATEGORIZED))
    }
}
