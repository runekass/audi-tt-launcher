package no.kasseth.ttlauncher.feature.radio

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How a Test play is going. */
sealed interface TestState {
    data object Idle : TestState
    data object Trying : TestState

    /** The stream plays: the station may be saved. */
    data object Plays : TestState

    data class Failed(val problem: StreamProblem) : TestState
}

/** Plays one address for a Test, apart from the radio, so the radio's queue, favourites and last station are left alone. */
interface TrialPlayer {
    fun play(url: String, onPlaying: () -> Unit, onFailed: () -> Unit)
    fun release()
}

/**
 * The Test play of a station found in the directory: it stops what the radio or a podcast is playing,
 * follows the address (HTTPS only, every redirect), plays it, and after [finish], or when the test fails,
 * starts what was playing again: a station at its live point, an episode where it was paused.
 */
class StationTester(
    private val controls: RadioControls,
    private val resolve: (String) -> Resolved,
    private val newPlayer: () -> TrialPlayer,
    private val scope: CoroutineScope,
    private val io: CoroutineContext = Dispatchers.IO,
    private val timeoutMs: Long = 12_000,
) {
    private val _state = MutableStateFlow<TestState>(TestState.Idle)
    val state: StateFlow<TestState> = _state.asStateFlow()

    private var player: TrialPlayer? = null
    private var job: Job? = null
    private var resumeAfter = false

    /** Tests [url]. A test already going is replaced; what was playing before the first one is remembered. */
    fun start(url: String) {
        stopTrial()
        if (!resumeAfter && controls.state.value.status != RadioStatus.STOPPED) {
            resumeAfter = true
            controls.stop()
        }
        _state.value = TestState.Trying
        job = scope.launch {
            when (val resolved = withContext(io) { resolve(url) }) {
                is Resolved.Refused -> fail(resolved.problem)
                is Resolved.Stream -> {
                    val trial = newPlayer().also { player = it }
                    trial.play(
                        resolved.url,
                        onPlaying = { if (_state.value == TestState.Trying) _state.value = TestState.Plays },
                        onFailed = { fail(StreamProblem.NOT_AUDIO) },
                    )
                    delay(timeoutMs)
                    if (_state.value == TestState.Trying) fail(StreamProblem.NO_ANSWER)
                }
            }
        }
    }

    /** Ends the test, also when the screen closes, and starts again what was playing before it. */
    fun finish() {
        stopTrial()
        _state.value = TestState.Idle
        resumeIfPaused()
    }

    private fun fail(problem: StreamProblem) {
        stopTrial()
        _state.value = TestState.Failed(problem)
        resumeIfPaused()
    }

    private fun stopTrial() {
        job?.cancel()
        job = null
        player?.release()
        player = null
    }

    private fun resumeIfPaused() {
        if (resumeAfter) {
            resumeAfter = false
            controls.resume()
        }
    }
}

/** The Test's own player, which takes the sound while it plays and gives it back when released. */
@OptIn(UnstableApi::class)
class ExoTrialPlayer(private val context: Context, private val resolver: StreamResolver) : TrialPlayer {
    private var player: ExoPlayer? = null

    override fun play(url: String, onPlaying: () -> Unit, onFailed: () -> Unit) {
        val exo = ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(stationDataSource(context, resolver)))
            .build()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) onPlaying()
            }

            override fun onPlayerError(error: PlaybackException) = onFailed()
        })
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.play()
        player = exo
    }

    override fun release() {
        player?.release()
        player = null
    }
}
