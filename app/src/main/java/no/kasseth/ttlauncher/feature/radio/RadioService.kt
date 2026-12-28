@file:OptIn(UnstableApi::class)

package no.kasseth.ttlauncher.feature.radio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.IOException
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.app.MainActivity
import no.kasseth.ttlauncher.core.model.isHttps
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.RadioStation
import no.kasseth.ttlauncher.core.model.episodeMediaId
import no.kasseth.ttlauncher.core.model.parseEpisodeMediaId
import no.kasseth.ttlauncher.feature.podcast.isNrkAudio

/**
 * Plays internet radio, also while another app is in front. Its media session is what the notification,
 * the steering wheel buttons and other apps' media controls talk to.
 */
class RadioService : MediaSessionService() {
    private var session: MediaSession? = null
    private var reconnector: Reconnector? = null

    override fun onCreate() {
        super.onCreate()
        val exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                // Lowers the volume for navigation prompts and pauses for calls, if those apps ask for it.
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SkipBackMs)
            .setSeekForwardIncrementMs(SkipForwardMs)
            .setMediaSourceFactory(DefaultMediaSourceFactory(stationDataSource(this, launcher.streamResolver)))
            .build()
        exoPlayer.addListener(RepeatStationsOnly(exoPlayer))
        exoPlayer.addListener(SpeechForEpisodes(exoPlayer))
        reconnector = Reconnector(exoPlayer, Handler(Looper.getMainLooper())).also(exoPlayer::addListener)

        val openLauncher = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, LiveRadioPlayer(exoPlayer))
            .setCallback(CatalogOnly { launcher.stations.lists.value.all })
            .setSessionActivity(openLauncher)
            .build()
    }

    private val launcher: LauncherApplication get() = application as LauncherApplication

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        reconnector?.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

/**
 * The title is left empty on purpose: a title set here would hide the one the station sends with its audio.
 * The station name goes in Station and Artist, which the notification and car controls show instead.
 */
fun RadioStation.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    // Read again when played, so an address that expires is fresh each time; see [stationDataSource].
    .setUri(if (resolveOnPlay) "$streamUrl#$ResolveOnPlay" else streamUrl)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setStation(name)
            .setArtist(name)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
            .build(),
    )
    .build()

/** Marks a station address that is read again, with [StreamResolver], each time it is played. */
private const val ResolveOnPlay = "ttl-resolve"

/**
 * Where the player reads streams: as usual, except addresses marked [ResolveOnPlay], which are first followed
 * to the stream itself, HTTPS only, when the player opens them, also when it connects again after a drop.
 */
fun stationDataSource(context: Context, resolver: StreamResolver): DataSource.Factory =
    ResolvingDataSource.Factory(DefaultDataSource.Factory(context)) { spec ->
        val uri = spec.uri
        if (uri.fragment != ResolveOnPlay) return@Factory spec
        when (val resolved = resolver.resolve(uri.buildUpon().fragment(null).build().toString())) {
            is Resolved.Stream -> spec.withUri(resolved.url.toUri())
            // The player shows a connection error and tries again, as for any stream that does not answer.
            is Resolved.Refused -> throw IOException("Stream not reached: ${resolved.problem}")
        }
    }

/** How far the steering wheel's and the screen's skip buttons move in an episode. */
const val SkipBackMs = 15_000L
const val SkipForwardMs = 30_000L

/**
 * The address goes in the request metadata as well, which is what reaches [CatalogOnly] from the launcher.
 * Show and episode are the artist and title, which the notification and car controls show.
 */
fun PodcastEpisode.toMediaItem(audioUrl: String): MediaItem = MediaItem.Builder()
    .setMediaId(episodeMediaId(showId, id))
    .setUri(audioUrl)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(audioUrl.toUri()).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(showTitle)
            .setAlbumTitle(showTitle)
            .setArtworkUri(imageUrl?.toUri())
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .build(),
    )
    .build()

private val MediaItem?.isEpisode: Boolean
    get() = this?.mediaMetadata?.mediaType == MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE

/**
 * Other apps can only start the car's stations ([stations]: the built-in ones and those Rune added), chosen
 * by id, and only over HTTPS, and NRK podcast episodes from NRK's own file server. Any other address is ignored.
 */
private class CatalogOnly(private val stations: () -> List<RadioStation>) : MediaSession.Callback {
    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> =
        Futures.immediateFuture(mediaItems.mapNotNull(::allowed).toMutableList())

    private fun allowed(item: MediaItem): MediaItem? {
        stations().find { it.id == item.mediaId }?.let { return if (isHttps(it.streamUrl)) it.toMediaItem() else null }
        if (parseEpisodeMediaId(item.mediaId) == null || !item.isEpisode) return null
        val url = (item.requestMetadata.mediaUri ?: item.localConfiguration?.uri)?.toString() ?: return null
        return if (isNrkAudio(url)) item.buildUpon().setUri(url).build() else null
    }
}

/** A dropped connection restarts the same station instead of moving on; an episode stops at its end. */
private class RepeatStationsOnly(private val player: ExoPlayer) : Player.Listener {
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        player.repeatMode = if (mediaItem.isEpisode) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
    }
}

/**
 * An episode is marked as speech and the radio as music. Media3 then pauses an episode while an alert or
 * a navigation prompt speaks, and carries on after it, instead of talking under it; the radio only drops
 * in volume.
 */
@OptIn(UnstableApi::class)
private class SpeechForEpisodes(private val player: ExoPlayer) : Player.Listener {
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val content = if (mediaItem.isEpisode) C.AUDIO_CONTENT_TYPE_SPEECH else C.AUDIO_CONTENT_TYPE_MUSIC
        if (player.audioAttributes.contentType == content) return
        player.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(content).build(),
            /* handleAudioFocus = */ true,
        )
    }
}

/**
 * Live radio cannot be paused: resuming later would play old audio. Pause therefore stops, and Play
 * connects again at the live point. Next and Previous always change station, wrapping around at the ends.
 * A podcast episode pauses as usual, and Next and Previous skip forward and back within it, so a press
 * on the steering wheel never loses the place in the episode.
 */
private class LiveRadioPlayer(private val exoPlayer: ExoPlayer) : ForwardingPlayer(exoPlayer) {
    private val episode: Boolean get() = exoPlayer.currentMediaItem.isEpisode

    override fun pause() {
        exoPlayer.playWhenReady = false
        if (!episode) exoPlayer.stop()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) super.setPlayWhenReady(true) else pause()
    }

    override fun seekToNext() = step(1)
    override fun seekToNextMediaItem() = step(1)
    override fun seekToPrevious() = step(-1)
    override fun seekToPreviousMediaItem() = step(-1)

    private fun step(offset: Int) {
        val count = mediaItemCount
        when {
            episode -> if (offset > 0) exoPlayer.seekForward() else exoPlayer.seekBack()
            count > 1 -> exoPlayer.seekToDefaultPosition(Math.floorMod(currentMediaItemIndex + offset, count))
        }
    }

    private val canStep: Boolean get() = mediaItemCount > 1 || episode

    override fun isCommandAvailable(command: Int): Boolean =
        command in StepCommands && canStep || super.isCommandAvailable(command)

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        return if (canStep) commands.buildUpon().addAll(*StepCommands.toIntArray()).build() else commands
    }

    companion object {
        val StepCommands = listOf(
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )
    }
}

/**
 * Keeps trying while the user wants to listen, with growing pauses, so a tunnel or a dead zone does not
 * end playback. After a call or other long interruption, playback starts again at the live point.
 */
private class Reconnector(private val player: ExoPlayer, private val handler: Handler) : Player.Listener {
    private var attempt = 0
    private var interruptedAt: Long? = null
    private val retry = Runnable { if (player.playWhenReady && player.playerError != null) player.prepare() }

    override fun onPlayerError(error: PlaybackException) {
        if (!player.playWhenReady) return
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, RetryDelaysMs[minOf(attempt, RetryDelaysMs.lastIndex)])
        attempt++
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) attempt = 0
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) {
            handler.removeCallbacks(retry)
            attempt = 0
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        attempt = 0
        // Changing station after a failure tries the new one at once.
        if (player.playWhenReady && player.playerError != null) {
            handler.removeCallbacks(retry)
            player.prepare()
        }
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        val now = SystemClock.elapsedRealtime()
        if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
            interruptedAt = now
            return
        }
        val since = interruptedAt ?: return
        interruptedAt = null
        // Only live radio needs to catch up; an episode goes on where it was.
        if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            now - since > CatchUpAfterMs && player.playWhenReady && !player.currentMediaItem.isEpisode
        ) {
            player.stop()
            player.prepare()
        }
    }

    fun release() = handler.removeCallbacksAndMessages(null)

    companion object {
        val RetryDelaysMs = longArrayOf(1_000, 2_000, 5_000, 10_000, 20_000, 30_000)
        const val CatchUpAfterMs = 5_000L
    }
}
