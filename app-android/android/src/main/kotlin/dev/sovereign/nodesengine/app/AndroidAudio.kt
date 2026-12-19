package dev.sovereign.nodesengine.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import dev.sovereign.nodesengine.audio.AudioEngine
import dev.sovereign.nodesengine.audio.AudioSink
import java.util.concurrent.ArrayBlockingQueue
import kotlin.concurrent.thread

/**
 * M5-1/M5-6 Android audio sink (code-complete, NOT compiled on the
 * build VM — no Android SDK; laptop/device leg in
 * docs/phase01/ANDROID-LAPTOP-LEG.md).
 *
 * Codex Brain game-audio trap honored: AudioTrack.write() never runs
 * on the sim/UI thread. The engine renders blocks into a bounded
 * queue; a dedicated high-priority thread converts float -> PCM16
 * and writes. A full queue drops blocks (audio glitch) rather than
 * stalling 35 Hz pacing. Limiter already applied engine-side
 * (-1.5 dBTP ceiling) before blocks reach this sink.
 */
class AudioTrackSink(
    override val sampleRate: Int = AudioEngine.DEFAULT_SAMPLE_RATE,
) : AudioSink {
    private val queue = ArrayBlockingQueue<FloatArray>(16)
    @Volatile private var running = false
    private var track: AudioTrack? = null
    private var writer: Thread? = null
    var droppedBlocks: Int = 0; private set

    fun start() {
        if (running) return
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build())
            .setBufferSizeInBytes(maxOf(minBuffer, sampleRate / 5 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        running = true
        track?.play()
        writer = thread(name = "engine-audio", priority = Thread.MAX_PRIORITY) {
            android.os.Process.setThreadPriority(
                android.os.Process.THREAD_PRIORITY_AUDIO)
            val pcm = ShortArray(1260 * 2)
            while (running) {
                val block = queue.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS)
                    ?: continue
                val buffer = if (block.size <= pcm.size) pcm else ShortArray(block.size)
                for (i in block.indices) {
                    buffer[i] = (block[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                track?.write(buffer, 0, block.size)
            }
        }
    }

    override fun write(interleaved: FloatArray) {
        if (!running) return
        if (!queue.offer(interleaved)) droppedBlocks++
    }

    fun stop() {
        running = false
        writer?.join(500)
        writer = null
        // stop() throws if the track never initialized / already
        // stopped; destroy must not crash on the way out.
        try { track?.stop() } catch (e: IllegalStateException) { }
        track?.release()
        track = null
        queue.clear()
    }
}

/** Audio focus: duck/pause on loss, resume on gain (M5-6). */
class AudioFocusHandler(context: Context, private val onFocusChange: (Boolean) -> Unit) {
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        onFocusChange(change == AudioManager.AUDIOFOCUS_GAIN)
    }
    private val request: AudioFocusRequest = AudioFocusRequest.Builder(
        AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build())
        .setOnAudioFocusChangeListener(listener)
        .build()

    fun request(): Boolean =
        manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    fun abandon() { manager.abandonAudioFocusRequest(request) }
}
