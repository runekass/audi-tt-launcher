package no.kasseth.ttlauncher.feature.radio

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.kasseth.ttlauncher.core.model.RadioStation

enum class RadioStatus { STOPPED, CONNECTING, PLAYING, INTERRUPTED, RECONNECTING }

/**
 * [nowPlaying] is what the station itself says is on, such as a programme or song; null if it says nothing.
 * [stationId] is the station loaded in the player, also when stopped.
 */
data class RadioState(
    val stationId: String? = null,
    val status: RadioStatus = RadioStatus.STOPPED,
    val nowPlaying: String? = null,
)

/** What the launcher's screens use to control the radio. */
interface RadioControls {
    val state: StateFlow<RadioState>

    /** Plays [station]. Next and Previous then step through [queue], which should contain it. */
    fun play(station: RadioStation, queue: List<RadioStation>)
    fun stop()
    fun next()
    fun previous()
}

/**
 * Talks to [RadioService] through its media session, like any other media control. Connects on first use
 * and stays connected while the launcher runs. Commands sent before the connection is ready are kept
 * and carried out once it is.
 */
class RadioPlayer(private val context: Context) : RadioControls {
    private val _state = MutableStateFlow(RadioState())
    override val state: StateFlow<RadioState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = update(player)
    }

    /** Starts connecting, so the widget can show what is already playing. Must be called on the main thread. */
    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, RadioService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val ready = runCatching { future.get() }.getOrNull()
                if (ready == null) {
                    // Try again on the next command.
                    controllerFuture = null
                    return@addListener
                }
                controller = ready
                ready.addListener(listener)
                update(ready)
                pending.forEach { it(ready) }
                pending.clear()
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun send(command: (MediaController) -> Unit) {
        val ready = controller
        if (ready != null && ready.isConnected) {
            command(ready)
        } else {
            pending += command
            connect()
        }
    }

    override fun play(station: RadioStation, queue: List<RadioStation>) = send { player ->
        val items = queue.ifEmpty { listOf(station) }
        val index = items.indexOfFirst { it.id == station.id }.coerceAtLeast(0)
        player.setMediaItems(items.map { it.toMediaItem() }, index, 0L)
        player.prepare()
        player.play()
    }

    override fun stop() = send { it.pause() }

    override fun next() = send { it.seekToNext() }

    override fun previous() = send { it.seekToPrevious() }

    private fun update(player: Player) {
        val stationId = player.currentMediaItem?.mediaId
        val station = StationCatalog.find(stationId)
        _state.value = RadioState(
            stationId = stationId,
            status = statusOf(player),
            nowPlaying = nowPlaying(player.mediaMetadata, station),
        )
    }
}

internal fun statusOf(player: Player): RadioStatus = when {
    !player.playWhenReady -> RadioStatus.STOPPED
    player.playerError != null -> RadioStatus.RECONNECTING
    player.isPlaying -> RadioStatus.PLAYING
    player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE -> RadioStatus.INTERRUPTED
    else -> RadioStatus.CONNECTING
}

/** The station's own title for what is on, unless it only repeats the station name. */
internal fun nowPlaying(metadata: MediaMetadata, station: RadioStation?): String? =
    metadata.title?.toString()?.trim()?.takeIf { it.isNotEmpty() && !it.equals(station?.name, ignoreCase = true) }
