package no.kasseth.ttlauncher.feature.radio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import no.kasseth.ttlauncher.core.model.PodcastEpisode
import no.kasseth.ttlauncher.core.model.RadioStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StationTesterTest {
    private class Controls(status: RadioStatus) : RadioControls {
        override val state = MutableStateFlow(RadioState("nrk-p1", status))
        var stops = 0
        var resumes = 0
        override fun play(station: RadioStation, queue: List<RadioStation>) = Unit
        override fun setQueue(queue: List<RadioStation>) = Unit
        override fun playEpisode(episode: PodcastEpisode, audioUrl: String, startMs: Long) = Unit
        override fun resume() {
            resumes++
            state.update { it.copy(status = RadioStatus.PLAYING) }
        }
        override fun stop() {
            stops++
            state.update { it.copy(status = RadioStatus.STOPPED) }
        }
        override fun next() = Unit
        override fun previous() = Unit
    }

    private class Trial : TrialPlayer {
        var played: String? = null
        var released = false
        var onPlaying: () -> Unit = {}
        var onFailed: () -> Unit = {}
        override fun play(url: String, onPlaying: () -> Unit, onFailed: () -> Unit) {
            played = url
            this.onPlaying = onPlaying
            this.onFailed = onFailed
        }
        override fun release() {
            released = true
        }
    }

    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val trials = mutableListOf<Trial>()

    private fun tester(controls: RadioControls, resolved: Resolved = Resolved.Stream("https://cdn.example/s.mp3")) =
        StationTester(controls, { resolved }, { Trial().also { trials += it } }, scope, io = dispatcher, timeoutMs = 1_000)

    @Test
    fun `a test pauses the radio, plays the resolved stream and gives the radio back when it ends`() {
        val controls = Controls(RadioStatus.PLAYING)
        val tester = tester(controls)
        tester.start("https://radio.example/listen")
        assertEquals(1, controls.stops)
        assertEquals(TestState.Trying, tester.state.value)
        scope.runCurrent()
        assertEquals("https://cdn.example/s.mp3", trials.single().played)
        trials.single().onPlaying()
        assertEquals(TestState.Plays, tester.state.value)
        scope.advanceTimeBy(5_000)
        assertEquals(TestState.Plays, tester.state.value)
        tester.finish()
        assertTrue(trials.single().released)
        assertEquals(TestState.Idle, tester.state.value)
        assertEquals(1, controls.resumes)
        tester.finish()
        assertEquals(1, controls.resumes)
    }

    @Test
    fun `a refused stream fails and gives the radio back`() {
        val controls = Controls(RadioStatus.PLAYING)
        val tester = tester(controls, Resolved.Refused(StreamProblem.NOT_HTTPS))
        tester.start("https://radio.example/listen")
        scope.runCurrent()
        assertEquals(TestState.Failed(StreamProblem.NOT_HTTPS), tester.state.value)
        assertTrue(trials.isEmpty())
        assertEquals(1, controls.resumes)
    }

    @Test
    fun `a stream the player cannot play fails and gives the radio back`() {
        val controls = Controls(RadioStatus.PLAYING)
        val tester = tester(controls)
        tester.start("https://radio.example/listen")
        scope.runCurrent()
        trials.single().onFailed()
        assertEquals(TestState.Failed(StreamProblem.NOT_AUDIO), tester.state.value)
        assertTrue(trials.single().released)
        assertEquals(1, controls.resumes)
    }

    @Test
    fun `a stream that does not start in time fails`() {
        val controls = Controls(RadioStatus.CONNECTING)
        val tester = tester(controls)
        tester.start("https://radio.example/listen")
        scope.advanceTimeBy(1_001)
        assertEquals(TestState.Failed(StreamProblem.NO_ANSWER), tester.state.value)
        assertEquals(1, controls.resumes)
    }

    @Test
    fun `testing again remembers what played before the first test`() {
        val controls = Controls(RadioStatus.PLAYING)
        val tester = tester(controls)
        tester.start("https://a.example/1")
        scope.runCurrent()
        tester.start("https://a.example/2")
        scope.runCurrent()
        assertEquals(1, controls.stops)
        assertTrue(trials[0].released)
        assertEquals(0, controls.resumes)
        tester.finish()
        assertEquals(1, controls.resumes)
    }

    @Test
    fun `nothing is started afterwards when nothing played`() {
        val controls = Controls(RadioStatus.STOPPED)
        val tester = tester(controls)
        tester.start("https://a.example/1")
        scope.runCurrent()
        tester.finish()
        assertEquals(0, controls.stops)
        assertEquals(0, controls.resumes)
    }
}
