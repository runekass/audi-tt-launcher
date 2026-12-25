package no.kasseth.ttlauncher.feature.alerts

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val HourMillis = 60 * 60_000L
private const val TickMillis = 1_000L

/** A test alert counts down over this many seconds, from [TestMeters]. */
private const val TestSeconds = 20
private const val TestMeters = 300

/**
 * Where every alert goes. Features [post] alerts and say when an object is [passed]; the centre picks what
 * the banner shows and plays one sound at a time, the most important first. It lives as long as the app,
 * so alerts carry on while other screens are shown. Addresses and positions are never logged.
 *
 * [googleSpeaks] is true while a route runs with Google's spoken directions on; then only critical alerts
 * speak and the rest chime.
 */
class AlertCentre(
    app: Application,
    val settings: AlertSettings,
    googleSpeaks: Flow<Boolean>,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = AlertQueue(clock)
    private val player = AlertPlayer(app)

    private var prefs = AlertPrefs()
    private var speaks = false
    private var tripMuted = false
    private var mutedUntil = 0L

    private val shownState = MutableStateFlow(ShownAlerts())
    val shown: StateFlow<ShownAlerts> = shownState.asStateFlow()

    private val mutedState = MutableStateFlow(false)

    /** Whether alert sounds are muted now; the banner still shows. */
    val muted: StateFlow<Boolean> = mutedState.asStateFlow()

    /** Whether the chosen language can be spoken on this unit. */
    val voice: StateFlow<VoiceStatus> get() = player.voice

    init {
        scope.launch {
            settings.prefs.collect {
                prefs = it
                player.setLanguage(it.language)
                refresh()
            }
        }
        scope.launch { googleSpeaks.collect { speaks = it } }
        // Expiry and the hour's mute run out with time, not only when something is posted.
        scope.launch {
            while (true) {
                delay(TickMillis)
                refresh()
            }
        }
        // The screen goes dark when the ignition goes off: the trip is over, and so is its mute.
        ContextCompat.registerReceiver(
            app,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    tripMuted = false
                    refresh()
                }
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /** Adds or updates an alert. Safe from any thread. */
    fun post(alert: Alert) = onMain { if (queue.post(alert)) refresh() }

    /** The car has passed the object: its alert goes at once. Safe from any thread. */
    fun passed(key: String) = onMain {
        queue.passed(key)
        refresh()
    }

    /** Mutes alert sounds for as long as Settings > Alerts > Mute lasts says, and stops any sound playing. */
    fun mute() = onMain {
        when (prefs.muteMode) {
            MuteMode.TRIP -> tripMuted = true
            MuteMode.HOUR -> mutedUntil = clock() + HourMillis
            MuteMode.UNTIL_ON -> {
                prefs = prefs.copy(mutedUntilOn = true)
                save { settings.setMutedUntilOn(true) }
            }
        }
        player.stop()
        refresh()
    }

    fun unmute() = onMain {
        tripMuted = false
        mutedUntil = 0L
        if (prefs.mutedUntilOn) {
            prefs = prefs.copy(mutedUntilOn = false)
            save { settings.setMutedUntilOn(false) }
        }
        refresh()
    }

    /** A test alert of [type] that counts down as if driving towards it, for Settings > Alerts. */
    fun sendTest(type: AlertType) {
        val key = "test-${type.name}-${clock()}"
        scope.launch {
            for (second in 0 until TestSeconds) {
                post(
                    Alert(
                        key = key,
                        type = type,
                        expiresAt = clock() + 3 * TickMillis,
                        metersAway = TestMeters - TestMeters * second / TestSeconds,
                        secondsAway = TestSeconds - second,
                        limitKmh = 80.takeIf { type == AlertType.SPEED_CAMERA || type == AlertType.NEW_LIMIT },
                        speedKmh = 78.takeIf { type == AlertType.SPEED_CAMERA },
                    ),
                )
                delay(TickMillis)
            }
            passed(key)
        }
    }

    /** Whether alerts of [type] are given at all, as set in Settings > Alerts. */
    fun isOn(type: AlertType): Boolean = prefs.enabled && prefs.levelFor(type) != AlertLevel.OFF

    private fun isMuted() = tripMuted || clock() < mutedUntil || prefs.mutedUntilOn

    private fun level(alert: Alert): AlertLevel =
        effectiveLevel(alert, prefs.enabled, prefs.levelFor(alert), isMuted(), speaks)

    private fun refresh() {
        mutedState.value = isMuted()
        shownState.value = queue.shown(::level)
        sound()
    }

    /** Never two sounds at once: the next waits for the one playing, unless it is critical and that is not. */
    private fun sound() {
        val playing = player.playing
        if (playing != null) {
            if (!interrupts(queue.waitingPriority(::level), playing)) return
            player.stop()
        }
        val (alert, level) = queue.nextSound(::level) ?: return
        player.play(level, spokenText(alert, prefs.language), alert.priority) { refresh() }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else scope.launch { block() }
    }

    private fun save(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (_: IOException) {
                // Kept for now; only a restart would forget it.
            }
        }
    }
}
