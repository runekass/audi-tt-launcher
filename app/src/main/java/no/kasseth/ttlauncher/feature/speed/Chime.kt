package no.kasseth.ttlauncher.feature.speed

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private const val SampleRate = 22_050
private const val NoteMillis = 180
private const val GapMillis = 40

/** Soft, well below full scale: a hint, not an alarm. */
private const val Loudness = 0.3

/** G5 then E5: falling, so it reads as "ease off". */
private val Notes = listOf(784.0, 659.3)

/**
 * A short two-note chime for going over the limit. It asks for audio focus with ducking, so the radio
 * drops for half a second instead of stopping, and plays as navigation guidance, which the head unit is
 * expected to mix over music. Nothing on the screen.
 */
class Chime(context: Context) {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()
    private val samples = chimeSamples()
    private val main = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null

    fun play() {
        try {
            release()
            audio.requestAudioFocus(focus)
            val next = AudioTrack.Builder()
                .setAudioAttributes(attributes)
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
            next.write(samples, 0, samples.size)
            next.play()
            track = next
            main.postDelayed(::release, durationMillis() + 150L)
        } catch (_: Exception) {
            // No sound is better than a crash; the red sign still shows.
            release()
        }
    }

    fun release() {
        main.removeCallbacksAndMessages(null)
        track?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        track = null
        audio.abandonAudioFocusRequest(focus)
    }
}

private fun durationMillis() = Notes.size * NoteMillis + (Notes.size - 1) * GapMillis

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
