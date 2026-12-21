package io.github.ezn24.droidcar.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import io.github.ezn24.droidcar.util.ErrorShield
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin

/**
 * Interactive audio A/B test tone generator for the Developer screen.
 * Plays real synthesized PCM waveforms through [AudioTrack] at selectable sample rates,
 * buffer frame sizes, and signal patterns so the user can compare A vs B directly.
 */
object AudioTestPlayer {
    enum class Signal(
        val label: String,
    ) {
        TONE_440("440 Hz (A4)"),
        TONE_1000("1 kHz Ref"),
        SWEEP("200→4 kHz Sweep"),
        STEREO_LR("L/R Stereo Check"),
    }

    data class Config(
        val sampleRateHz: Int = 48_000,
        val bufferFrames: Int = 352,
        val signal: Signal = Signal.TONE_440,
        val durationMs: Int = 1200,
    ) {
        val summary: String get() = "${sampleRateHz / 1000.0} kHz • ${bufferFrames}f • ${signal.label}"
    }

    private val playing = AtomicBoolean(false)

    @Volatile
    private var activeTrack: AudioTrack? = null

    val isPlaying: Boolean get() = playing.get()

    fun stop() {
        playing.set(false)
        val t = activeTrack
        activeTrack = null
        runCatching { t?.pause() }
        runCatching { t?.flush() }
        runCatching { t?.release() }
    }

    fun playAsync(
        config: Config,
        onComplete: () -> Unit = {},
    ) {
        stop()
        playing.set(true)
        Thread({
            var track: AudioTrack? = null
            try {
                val sampleRate = config.sampleRateHz.coerceIn(16_000, 96_000)
                val minBuf =
                    AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(1024)
                val frameBytes = 4 // stereo 16-bit
                val targetBuf = maxOf(minBuf, config.bufferFrames.coerceAtLeast(256) * frameBytes * 4)
                track =
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setSampleRate(sampleRate)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build(),
                        )
                        .setBufferSizeInBytes(targetBuf)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                activeTrack = track
                track.play()

                val totalFrames = (sampleRate * (config.durationMs / 1000.0)).toInt().coerceAtLeast(sampleRate / 4)
                val chunkFrames = config.bufferFrames.coerceIn(128, 4096)
                val chunk = ShortArray(chunkFrames * 2)
                var frame = 0
                var phase = 0.0
                val amp = 0.30 * Short.MAX_VALUE
                while (playing.get() && frame < totalFrames) {
                    val count = minOf(chunkFrames, totalFrames - frame)
                    for (i in 0 until count) {
                        val globalFrame = frame + i
                        val progress = globalFrame.toFloat() / totalFrames.toFloat()
                        val fadeIn = (globalFrame / (sampleRate * 0.02f)).coerceIn(0f, 1f)
                        val fadeOut = ((totalFrames - globalFrame) / (sampleRate * 0.03f)).coerceIn(0f, 1f)
                        val env = fadeIn * fadeOut

                        val freq =
                            when (config.signal) {
                                Signal.TONE_440 -> 440.0
                                Signal.TONE_1000 -> 1000.0
                                Signal.SWEEP -> 200.0 + (3800.0 * progress * progress)
                                Signal.STEREO_LR -> if (progress < 0.5f) 523.25 else 659.25
                            }
                        phase += 2.0 * PI * freq / sampleRate
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                        val s = (sin(phase) * amp * env).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        when (config.signal) {
                            Signal.STEREO_LR -> {
                                chunk[i * 2] = if (progress < 0.5f) s else 0
                                chunk[i * 2 + 1] = if (progress >= 0.5f) s else 0
                            }
                            else -> {
                                chunk[i * 2] = s
                                chunk[i * 2 + 1] = s
                            }
                        }
                    }
                    val written = track.write(chunk, 0, count * 2)
                    if (written < 0) break
                    frame += count
                }
            } catch (error: Throwable) {
                ErrorShield.capture("AudioTestPlayer", error, fatal = false, showDialog = true)
            } finally {
                playing.set(false)
                activeTrack = null
                runCatching { track?.stop() }
                runCatching { track?.release() }
                onComplete()
            }
        }, "audio-ab-test").apply {
            isDaemon = true
            start()
        }
    }
}
