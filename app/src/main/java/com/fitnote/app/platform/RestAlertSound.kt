package com.fitnote.app.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.fitnote.app.domain.TimerSound
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * 休息结束提示音：按媒体音量播放程序合成的短提示音（不申请音频焦点、不暂停正在播放的音乐），
 * 戴耳机听歌时也能听见。只保留一个实例，试听新音效或重新到点时自动停掉上一段。
 */
object RestAlertSoundPlayer {
    private const val SAMPLE_RATE = 44_100
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentTrack: AudioTrack? = null
    private var pendingRelease: Runnable? = null

    fun stop() {
        pendingRelease?.let { mainHandler.removeCallbacks(it) }
        pendingRelease = null
        currentTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.release() }
        }
        currentTrack = null
    }

    fun play(context: Context, sound: TimerSound) {
        if (sound == TimerSound.VIBRATE_ONLY) return
        stop()
        val pcm = runCatching { synthesize(sound) }.getOrNull() ?: return
        if (pcm.isEmpty()) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return
        runCatching {
            track.write(pcm, 0, pcm.size)
            track.play()
        }.onFailure {
            runCatching { track.release() }
            return
        }
        currentTrack = track
        val durationMs = (pcm.size * 1000L / SAMPLE_RATE) + 120L
        val release = Runnable {
            if (currentTrack === track) {
                runCatching { track.stop() }
                runCatching { track.release() }
                currentTrack = null
            }
            pendingRelease = null
        }
        pendingRelease = release
        mainHandler.postDelayed(release, durationMs)
    }

    internal fun synthesize(sound: TimerSound): ShortArray = when (sound) {
        TimerSound.CHIME -> build(1.05) { buffer ->
            addTone(buffer, start = 0.00, duration = 0.20, freq = 1046.5, gain = 0.55, harmonics = 2, decay = 10.0)
            addTone(buffer, start = 0.18, duration = 0.20, freq = 1318.5, gain = 0.55, harmonics = 2, decay = 10.0)
            addTone(buffer, start = 0.36, duration = 0.48, freq = 1568.0, gain = 0.62, harmonics = 3, decay = 6.0)
        }
        TimerSound.BELL -> build(1.7) { buffer ->
            addTone(buffer, start = 0.00, duration = 1.25, freq = 659.3, gain = 0.55, harmonics = 3, decay = 3.4)
            addTone(buffer, start = 0.28, duration = 1.30, freq = 523.3, gain = 0.50, harmonics = 3, decay = 3.0)
        }
        TimerSound.PULSE -> build(0.98) { buffer ->
            repeat(6) { index ->
                addTone(buffer, start = index * 0.15, duration = 0.075, freq = 880.0, gain = 0.5, harmonics = 3, decay = 16.0)
            }
        }
        TimerSound.BUZZ -> build(1.55) { buffer ->
            val total = buffer.size
            val rise = 1.05
            for (i in 0 until min(total, (rise * SAMPLE_RATE).toInt())) {
                val t = i.toDouble() / SAMPLE_RATE
                val ramp = (t / rise).coerceIn(0.0, 1.0)
                val pulse = if (((t * 14.0).toInt() % 2) == 0) 1.0 else 0.72
                val sample = sin(2.0 * PI * 466.2 * t) * 0.8 + sin(2.0 * PI * 932.3 * t) * 0.2
                val fade = if (t > rise - 0.08) ((rise - t) / 0.08).coerceIn(0.0, 1.0) else 1.0
                writeSample(buffer, i, sample * (0.12 + 0.65 * ramp) * pulse * fade)
            }
        }
        TimerSound.VIBRATE_ONLY -> ShortArray(0)
    }

    private fun build(durationSeconds: Double, fill: (ShortArray) -> Unit): ShortArray {
        val buffer = ShortArray((durationSeconds * SAMPLE_RATE).toInt())
        fill(buffer)
        return buffer
    }

    private fun addTone(
        buffer: ShortArray,
        start: Double,
        duration: Double,
        freq: Double,
        gain: Double,
        harmonics: Int,
        decay: Double
    ) {
        val from = (start * SAMPLE_RATE).toInt().coerceIn(0, buffer.size)
        val count = (duration * SAMPLE_RATE).toInt().coerceAtMost(buffer.size - from)
        if (count <= 0) return
        val attackSamples = (0.008 * SAMPLE_RATE).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = (i.toDouble() / attackSamples).coerceIn(0.0, 1.0)
            val tail = ((count - i).toDouble() / (0.02 * SAMPLE_RATE).toInt().coerceAtLeast(1)).coerceIn(0.0, 1.0)
            val envelope = attack * tail * exp(-decay * t)
            var sample = 0.0
            for (h in 1..harmonics) {
                sample += sin(2.0 * PI * freq * h * t) / h
            }
            val norm = sample / harmonics
            addSample(buffer, from + i, norm * gain * envelope)
        }
    }

    private fun addSample(buffer: ShortArray, index: Int, value: Double) {
        if (index !in buffer.indices) return
        val mixed = buffer[index] / 32767.0 + value
        buffer[index] = (mixed.coerceIn(-0.98, 0.98) * 32767.0).toInt().toShort()
    }

    private fun writeSample(buffer: ShortArray, index: Int, value: Double) {
        if (index !in buffer.indices) return
        buffer[index] = (value.coerceIn(-0.98, 0.98) * 32767.0).toInt().toShort()
    }
}