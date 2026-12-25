package no.kasseth.ttlauncher.feature.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val SampleRate = 22_050
private const val NoteMillis = 180
private const val GapMillis = 40

/** Soft, well below full scale: a hint, not an alarm. */
private const val Loudness = 0.3

/** G5 then E5: falling, so it reads as "ease off". */
private val Notes = listOf(784.0, 659.3)

/** Speech that has not ended by then is stopped, so the radio never stays lowered. */
private const val SpeechTimeoutMillis = 12_000L

/** Whether alerts can be spoken in the chosen language; without a voice they chime. */
enum class VoiceStatus { STARTING, READY, NO_LANGUAGE, NO_ENGINE }

/**
 * Plays one alert sound at a time: a short chime, or speech from Android's own text-to-speech. Both ask
 * for audio focus with ducking, so the radio drops while it plays instead of stopping, and play as
 * navigation guidance, which the head unit is expected to mix over music. Focus is always given back:
 * when the sound ends, fails, is stopped, or at the latest after [SpeechTimeoutMillis]. Without focus,
 * such as during a call, nothing plays. Use on the main thread.
 */
class AlertPlayer(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val chimeAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val chimeFocus = focusFor(chimeAttributes)
    private val speechFocus = focusFor(speechAttributes)
    private val samples = chimeSamples()
    private val main = Handler(Looper.getMainLooper())
    private val finishLater = Runnable { finish() }

    private var track: AudioTrack? = null
    private var focus: AudioFocusRequest? = null
    private var onDone: (() -> Unit)? = null
    private var utterance = 0
    private var language = SpeechLanguage.NORWEGIAN

    private val voiceState = MutableStateFlow(VoiceStatus.STARTING)
    val voice: StateFlow<VoiceStatus> = voiceState.asStateFlow()

    /** The priority of the sound playing, or null when quiet. */
    var playing: AlertPriority? = null
        private set

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = try {
            TextToSpeech(app) { status -> main.post { onSpeechReady(status) } }
        } catch (_: Exception) {
            voiceState.value = VoiceStatus.NO_ENGINE
            null
        }
    }

    fun setLanguage(chosen: SpeechLanguage) {
        if (chosen == language && voiceState.value != VoiceStatus.STARTING) return
        language = chosen
        if (ttsReady) applyLanguage()
    }

    /**
     * Plays [level] for an alert of [priority]: speech saying [text], or the chime when speech is not
     * possible or fails. [done] runs on the main thread when the sound is over, also after a failure, but not when
     * it is cut off by [stop].
     */
    fun play(level: AlertLevel, text: String, priority: AlertPriority, done: () -> Unit) {
        stop()
        playing = priority
        onDone = done
        try {
            if (level == AlertLevel.SPEECH && voiceState.value == VoiceStatus.READY) speak(text) else chime()
        } catch (_: Exception) {
            // No sound is better than a crash; the banner still shows.
            finish()
        }
    }

    /** Cuts off the sound playing, without calling its done. */
    fun stop() {
        onDone = null
        release()
    }

    private fun chime() {
        if (!takeFocus(chimeFocus)) return finish()
        startChime()
    }

    /** The chime itself, with the focus already taken. */
    private fun startChime() {
        val next = AudioTrack.Builder()
            .setAudioAttributes(chimeAttributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        track = next
        next.write(samples, 0, samples.size)
        next.play()
        main.postDelayed(finishLater, chimeMillis() + 150L)
    }

    private fun speak(text: String) {
        val engine = tts ?: return chime()
        if (!takeFocus(speechFocus)) return finish()
        utterance += 1
        val id = "alert-$utterance"
        if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return chimeInstead()
        main.postDelayed(finishLater, SpeechTimeoutMillis)
    }

    /** Speech failed, so the alert chimes rather than passing in silence. The focus taken for the speech is kept. */
    private fun chimeInstead() {
        main.removeCallbacks(finishLater)
        // The failed utterance may report in again; it must not end the chime.
        utterance += 1
        try {
            startChime()
        } catch (_: Exception) {
            finish()
        }
    }

    private fun onSpeechReady(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            voiceState.value = VoiceStatus.NO_ENGINE
            return
        }
        ttsReady = true
        engine.setAudioAttributes(speechAttributes)
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) = ended(utteranceId)

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = failed(utteranceId)

                override fun onError(utteranceId: String?, errorCode: Int) = failed(utteranceId)

                override fun onStop(utteranceId: String?, interrupted: Boolean) = ended(utteranceId)
            },
        )
        applyLanguage()
    }

    /** Only the utterance playing now ends the sound; one cut off earlier may report in late. */
    private fun ended(utteranceId: String?) {
        main.post { if (utteranceId == "alert-$utterance" && playing != null) finish() }
    }

    private fun failed(utteranceId: String?) {
        main.post { if (utteranceId == "alert-$utterance" && playing != null) chimeInstead() }
    }

    private fun applyLanguage() {
        val engine = tts ?: return
        val locale = try {
            language.locales.firstOrNull { engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
        } catch (_: Exception) {
            null
        }
        voiceState.value = if (locale != null && engine.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE) {
            VoiceStatus.READY
        } else {
            VoiceStatus.NO_LANGUAGE
        }
    }

    private fun takeFocus(request: AudioFocusRequest): Boolean {
        focus = request
        return audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun finish() {
        val done = onDone
        onDone = null
        release()
        done?.invoke()
    }

    private fun release() {
        main.removeCallbacks(finishLater)
        // Any utterance under way is now an old one, whose late end must not end the next sound.
        utterance += 1
        if (playing != null) {
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
        }
        track?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        track = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        playing = null
    }

    private fun focusFor(attributes: AudioAttributes) =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .build()
}

private fun chimeMillis() = Notes.size * NoteMillis + (Notes.size - 1) * GapMillis

/** Each note starts softly and fades out, so there is no click and nothing harsh. */
internal fun chimeSamples(): ShortArray {
    val noteLength = SampleRate * NoteMillis / 1000
    val gapLength = SampleRate * GapMillis / 1000
    val out = ShortArray(Notes.size * noteLength + (Notes.size - 1) * gapLength)
    Notes.forEachIndexed { index, frequency ->
        val start = index * (noteLength + gapLength)
        for (i in 0 until noteLength) {
            val t = i.toDouble() / SampleRate
            val attack = min(1.0, i / (SampleRate * 0.01))
            val decay = exp(-t * 9)
            val value = sin(2 * PI * frequency * t) * attack * decay * Loudness
            out[start + i] = (value * Short.MAX_VALUE).toInt().toShort()
        }
    }
    return out
}
