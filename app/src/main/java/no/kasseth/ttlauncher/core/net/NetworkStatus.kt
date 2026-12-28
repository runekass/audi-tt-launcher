package no.kasseth.ttlauncher.core.net

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** How the unit reaches the internet: [transport] is null with no network at all. */
data class NetworkState(val online: Boolean, val transport: Transport?)

enum class Transport { WIFI, CELLULAR, OTHER }

/**
 * The one place the app watches the network, for the speed sign, the map and the status row. Android's
 * callbacks are registered only while something collects [state] or [signalLevel], and removed when nothing
 * does: the speed sign collects [state] for as long as the app runs, the map and the status row only while
 * they are shown.
 */
class NetworkStatus(context: Context, scope: CoroutineScope) {
    private val app = context.applicationContext
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)

    /** Whether a network that reaches the internet is there, and which kind it is. */
    val state: StateFlow<NetworkState> = callbackFlow {
        val manager = connectivity
        if (manager == null) {
            trySend(NetworkState(online = false, transport = null))
            awaitClose {}
            return@callbackFlow
        }
        trySend(stateOf(manager.getNetworkCapabilities(manager.activeNetwork)))
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(stateOf(capabilities))
            }

            override fun onLost(network: Network) {
                trySend(NetworkState(online = false, transport = null))
            }
        }
        try {
            manager.registerDefaultNetworkCallback(callback)
        } catch (_: RuntimeException) {
            // Without the callback the first answer stays.
        }
        awaitClose {
            try {
                manager.unregisterNetworkCallback(callback)
            } catch (_: RuntimeException) {
                // Was never registered.
            }
        }
    }.distinctUntilChanged().stateIn(scope, SharingStarted.WhileSubscribed(), currentState())

    private fun currentState(): NetworkState = try {
        stateOf(connectivity?.getNetworkCapabilities(connectivity.activeNetwork))
    } catch (_: RuntimeException) {
        NetworkState(online = false, transport = null)
    }

    /**
     * The mobile signal's level from 0 to 4 as Android gives it ([SignalStrength.getLevel]), or null when
     * it cannot be had: no mobile radio, no SIM, or no answer yet. It needs no permission (checked in the
     * Android 37 sources, 2026-12-28).
     */
    val signalLevel: Flow<Int?> = signalFlow().distinctUntilChanged()

    private fun signalFlow(): Flow<Int?> {
        // getSignalStrength needs the radio feature (Android 13 named it apart from telephony as a whole).
        val radio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS
        } else {
            PackageManager.FEATURE_TELEPHONY
        }
        if (!app.packageManager.hasSystemFeature(radio)) return flowOf(null)
        val telephony = app.getSystemService(TelephonyManager::class.java) ?: return flowOf(null)
        return callbackFlow {
            trySend(levelOf(runCatching { telephony.signalStrength }.getOrNull()))
            var stop: () -> Unit = {}
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val callback = object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
                        override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                            trySend(levelOf(signalStrength))
                        }
                    }
                    telephony.registerTelephonyCallback(app.mainExecutor, callback)
                    stop = { telephony.unregisterTelephonyCallback(callback) }
                } else {
                    @Suppress("DEPRECATION")
                    val listener = object : PhoneStateListener() {
                        @Deprecated("Android 12 has TelephonyCallback")
                        override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                            trySend(levelOf(signalStrength))
                        }
                    }
                    @Suppress("DEPRECATION")
                    telephony.listen(listener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS)
                    @Suppress("DEPRECATION")
                    stop = { telephony.listen(listener, PhoneStateListener.LISTEN_NONE) }
                }
            } catch (_: RuntimeException) {
                // A unit that refuses: the level stays as first read, or unknown.
            }
            awaitClose { runCatching { stop() } }
        }
    }
}

/** No mobile signal reading gives null rather than a guess. */
private fun levelOf(strength: SignalStrength?): Int? = strength?.level?.takeIf { it in 0..4 }

internal fun stateOf(capabilities: NetworkCapabilities?): NetworkState {
    if (capabilities == null) return NetworkState(online = false, transport = null)
    val transport = when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Transport.WIFI
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Transport.CELLULAR
        else -> Transport.OTHER
    }
    return NetworkState(capabilities.reachesInternet(), transport)
}

/** Validated: Android has checked that the internet is really reached, not only a network joined. */
fun NetworkCapabilities.reachesInternet() =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
