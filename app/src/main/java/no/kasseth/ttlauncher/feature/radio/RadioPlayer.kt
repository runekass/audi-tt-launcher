package no.kasseth.ttlauncher.feature.radio

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.kasseth.ttlauncher.core.model.PlayingEpisode
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.parseEpisodeMediaId

enum class RadioStatus { STOPPED, CONNECTING, PLAYING, INTERRUPTED, RECONNECTING }

/**
 * [nowPlaying] is what the station itself says is on, such as a programme or song; null if it says nothing.
 * [stationId] is the station loaded in the player, also when stopped; null while an [episode] is loaded.
 * [positionMs] and [durationMs] are only kept up to date for an episode; [durationMs] is 0 if unknown.
 */
data class RadioState(
    val stationId: String? = null,
    val status: RadioStatus = RadioStatus.STOPPED,
    val nowPlaying: String? = null,
    val episode: PlayingEpisode? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

/** What the launcher's screens use to control the radio. */
interface RadioControls {
    val state: StateFlow<RadioState>

    /** Plays [station]. Next and Previous then step through [queue], which should contain it. */
    fun play(station: RadioStation, queue: List<RadioStation>)

    /** Changes what Next and Previous step through without interrupting the station playing, which [queue] must contain. */
    fun setQueue(queue: List<RadioStation>)

    /** Plays [episode] from [audioUrl], starting [startMs] into it. Replaces whatever was loaded. */
    fun playEpisode(episode: PodcastEpisode, audioUrl: String, startMs: Long)

    /** Plays what is loaded again: a station from its live point, an episode where it was paused. */
    fun resume()

    /** Stops a station; pauses an episode. */
    fun stop()

    /** For a station, the next one; for an episode, a skip forward. [previous] likewise skips back. */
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

    /** The player does not report its position as it moves, so it is read once a second while an episode plays. */
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            controller?.takeIf { it.isConnected }?.let(::update)
        }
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

    override fun setQueue(queue: List<RadioStation>) = send { player ->
        val playing = player.currentMediaItem?.mediaId ?: return@send
        val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        if (ids == queue.map { it.id }) return@send
        val at = queue.indexOfFirst { it.id == playing }
        if (at < 0) return@send
        // Replaces the stations around the one playing, which is left alone so the sound does not stop.
        val index = player.currentMediaItemIndex
        player.removeMediaItems(index + 1, player.mediaItemCount)
        player.removeMediaItems(0, index)
        player.addMediaItems(0, queue.subList(0, at).map { it.toMediaItem() })
        player.addMediaItems(queue.subList(at + 1, queue.size).map { it.toMediaItem() })
    }

    override fun playEpisode(episode: PodcastEpisode, audioUrl: String, startMs: Long) = send { player ->
        player.setMediaItem(episode.toMediaItem(audioUrl), startMs)
        player.prepare()
        player.play()
    }

    override fun resume() = send { player ->
        // An episode heard to the end starts again from the beginning.
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        player.prepare()
        player.play()
    }

    override fun stop() = send { it.pause() }

    override fun next() = send { it.seekToNext() }

    override fun previous() = send { it.seekToPrevious() }

    private fun update(player: Player) {
        val item = player.currentMediaItem
        val episode = item?.let { playingEpisode(it.mediaId, it.mediaMetadata) }
        val station = if (episode == null) StationCatalog.find(item?.mediaId) else null
        _state.value = RadioState(
            stationId = station?.id ?: item?.mediaId?.takeIf { episode == null },
            status = statusOf(player),
            nowPlaying = if (episode == null) nowPlaying(player.mediaMetadata, station) else null,
            episode = episode,
            positionMs = if (episode != null) player.currentPosition.coerceAtLeast(0) else 0,
            durationMs = if (episode != null) player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0 else 0,
        )
        ticker.removeCallbacks(tick)
        if (episode != null && player.isPlaying) ticker.postDelayed(tick, TickMs)
    }

    private companion object {
        const val TickMs = 1_000L
    }
}

/** The episode in the player, from the media id and metadata made by [toMediaItem]; null for a station. */
internal fun playingEpisode(mediaId: String, metadata: MediaMetadata): PlayingEpisode? {
    val (showId, episodeId) = parseEpisodeMediaId(mediaId) ?: return null
    return PlayingEpisode(
        episodeId = episodeId,
        showId = showId,
        showTitle = metadata.artist?.toString().orEmpty(),
        title = metadata.title?.toString().orEmpty(),
        imageUrl = metadata.artworkUri?.toString(),
    )
}

internal fun statusOf(player: Player): RadioStatus = when {
    !player.playWhenReady -> RadioStatus.STOPPED
    // An episode heard to the end.
    player.playbackState == Player.STATE_ENDED -> RadioStatus.STOPPED
    player.playerError != null -> RadioStatus.RECONNECTING
    player.isPlaying -> RadioStatus.PLAYING
    player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE -> RadioStatus.INTERRUPTED
    else -> RadioStatus.CONNECTING
}

/** The station's own title for what is on, unless it only repeats the station name. */
internal fun nowPlaying(metadata: MediaMetadata, station: RadioStation?): String? =
    metadata.title?.toString()?.trim()?.takeIf { it.isNotEmpty() && !it.equals(station?.name, ignoreCase = true) }
