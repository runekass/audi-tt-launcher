@file:OptIn(UnstableApi::class)

package no.kasseth.ttlauncher.feature.radio

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import no.kasseth.ttlauncher.app.MainActivity
import no.kasseth.ttlauncher.core.model.RadioStation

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
            .build()
        // A dropped connection restarts the same station instead of moving on to the next.
        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
        reconnector = Reconnector(exoPlayer, Handler(Looper.getMainLooper())).also(exoPlayer::addListener)

        val openLauncher = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, LiveRadioPlayer(exoPlayer))
            .setCallback(CatalogOnly)
            .setSessionActivity(openLauncher)
            .build()
    }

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
    .setUri(streamUrl)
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

/** Other apps can only start the built-in stations, chosen by id; addresses they send are ignored. */
private object CatalogOnly : MediaSession.Callback {
    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> =
        Futures.immediateFuture(mediaItems.mapNotNull { StationCatalog.find(it.mediaId)?.toMediaItem() }.toMutableList())
}

/**
 * Live radio cannot be paused: resuming later would play old audio. Pause therefore stops, and Play
 * connects again at the live point. Next and Previous always change station, wrapping around at the ends.
 */
private class LiveRadioPlayer(private val exoPlayer: ExoPlayer) : ForwardingPlayer(exoPlayer) {
    override fun pause() {
        exoPlayer.playWhenReady = false
        exoPlayer.stop()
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
        if (count > 1) exoPlayer.seekToDefaultPosition(Math.floorMod(currentMediaItemIndex + offset, count))
    }

    override fun isCommandAvailable(command: Int): Boolean =
        command in StepCommands && mediaItemCount > 1 || super.isCommandAvailable(command)

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        return if (mediaItemCount > 1) commands.buildUpon().addAll(*StepCommands.toIntArray()).build() else commands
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
        if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            now - since > CatchUpAfterMs && player.playWhenReady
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
