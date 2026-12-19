package dev.sovereign.nodesengine.app

import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import dev.sovereign.nodesengine.audio.StreamDeckPlayer

/**
 * Deck A stream player, round-2 route (Glenn default): Hodges
 * psxtcmus OGG through Android MediaPlayer first; sovereign
 * pure-Kotlin Vorbis decoder later behind [StreamDeckPlayer].
 *
 * Bytes come only from the hash-verified personal baked pack
 * (manifest role "music") via [bytesFor]; there is no file picker,
 * SAF, or BYO path. MediaDataSource over the in-memory bytes
 * avoids asset-compression and cache-file questions entirely
 * (minSdk 26; MediaDataSource is API 23+).
 *
 * NOT compiled on the build VM (no Android SDK) — laptop/device
 * leg. Logic is fail-soft: any MediaPlayer error releases the
 * player and reports through [onError] so the router falls back
 * to classic-full instead of bleeding into silence.
 *
 * Bus note: MediaPlayer renders on Android's mixer, outside the
 * engine limiter; DeckRouter caps gain by the -1.5 dB factor as
 * an approximation until the sovereign decoder lands on-bus.
 */
class MediaPlayerDeck(
    private val bytesFor: (String) -> ByteArray?,
    private val onError: (String) -> Unit = {},
) : StreamDeckPlayer {

    private var player: MediaPlayer? = null
    private var prepared = false
    private var wantPlaying = false
    private var wantPaused = false
    private var gain = 0.0

    override var lumpName: String? = null; private set
    override val playing: Boolean get() = wantPlaying && !wantPaused

    override fun start(lump: String, loop: Boolean): Boolean {
        val bytes = bytesFor(lump) ?: return false
        releasePlayer()
        lumpName = lump
        wantPlaying = true
        prepared = false
        val mp = MediaPlayer()
        player = mp
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build())
            mp.setDataSource(ByteArrayMediaDataSource(bytes))
            mp.isLooping = loop
            mp.setVolume(gain.toFloat(), gain.toFloat())
            mp.setOnPreparedListener {
                if (player !== mp) return@setOnPreparedListener
                prepared = true
                applyPauseState()
            }
            mp.setOnCompletionListener {
                if (player === mp && !loop) wantPlaying = false
            }
            mp.setOnErrorListener { _, _, _ ->
                if (player !== mp) return@setOnErrorListener true
                val failed = lumpName
                releasePlayer()
                lumpName = null
                wantPlaying = false
                if (failed != null) onError(failed)
                true // handled: never surface a system error dialog
            }
            mp.prepareAsync()
            true
        } catch (e: Exception) {
            releasePlayer()
            lumpName = null
            wantPlaying = false
            false
        }
    }

    override fun stop() {
        releasePlayer()
        lumpName = null
        wantPlaying = false
    }

    override fun setGain(gain: Double) {
        this.gain = gain.coerceIn(0.0, 1.0)
        try {
            player?.setVolume(this.gain.toFloat(), this.gain.toFloat())
        } catch (e: IllegalStateException) {
            // Player raced to error/released; onError path owns it.
        }
    }

    override fun setPaused(paused: Boolean) {
        wantPaused = paused
        applyPauseState()
    }

    private fun applyPauseState() {
        val mp = player ?: return
        if (!prepared) return
        try {
            if (wantPaused) {
                if (mp.isPlaying) mp.pause()
            } else if (wantPlaying && !mp.isPlaying) {
                mp.start()
            }
        } catch (e: IllegalStateException) {
            // See setGain: error listener owns recovery.
        }
    }

    private fun releasePlayer() {
        val mp = player ?: return
        player = null
        prepared = false
        try { mp.stop() } catch (e: IllegalStateException) { }
        mp.release()
    }
}

/** Random-access view over baked bytes; MediaPlayer seeks for loop. */
private class ByteArrayMediaDataSource(
    private val bytes: ByteArray,
) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= bytes.size) return -1
        val n = minOf(size.toLong(), bytes.size - position).toInt()
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + n)
        return n
    }

    override fun getSize(): Long = bytes.size.toLong()
    override fun close() { }
}
