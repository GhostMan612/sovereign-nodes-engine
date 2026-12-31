package dev.sovereign.nodesengine.audio

import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lane08 (swarm-r5) audio polish: muted is not paused. Paused
 * freezes music position (documented, focus-loss); muted must
 * advance music + SFX voices silently, or unmuting bursts stale
 * sounds queued during the mute and the score resumes where it
 * was muted instead of where it would have played to. The stream
 * deck already behaves this way (DeckRoute setOutput muted).
 */
class MutedAdvanceTest {
    private fun dmx(rate: Int = 22050, seconds: Double = 0.25): ByteArray {
        val n = (rate * seconds).toInt()
        val out = ByteArrayOutputStream()
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        fun le32(v: Int) { for (i in 0..3) out.write((v shr (8 * i)) and 0xFF) }
        le16(3); le16(rate); le32(n)
        for (i in 0 until n) out.write((128 + 100 * sin(2 * PI * 440.0 * i / rate)).toInt())
        return out.toByteArray()
    }

    private fun midi(): ByteArray {
        val track = byteArrayOf(
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20,
            0x00, 0xC0.toByte(), 0x00,
            0x00, 0x90.toByte(), 69, 110,
            0x60, 0x80.toByte(), 69, 0,
            0x00, 0xFF.toByte(), 0x2F, 0x00,
        )
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray())
        fun be32(v: Int) { for (i in 3 downTo 0) out.write((v shr (8 * i)) and 0xFF) }
        fun be16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
        be32(6); be16(0); be16(1); be16(96)
        out.write("MTrk".toByteArray()); be32(track.size); out.write(track)
        return out.toByteArray()
    }

    @Test
    fun `muted render advances sfx voices and music silently, paused freezes`() {
        val wad = (WadParser.parse(SyntheticWad.build(lumps = listOf(
            "DSPISTOL" to dmx(), "D_E1M1" to midi(),
        ))) as WadResult.Ok).wad
        val engine = AudioEngine(wad)
        assertTrue(engine.play("weapon.pistol", tic = 1))
        assertTrue(engine.startMusic(wad, "D_E1M1"))
        engine.settings = AudioSettings(muted = true)
        val silent = engine.render(13230) // 0.3s > 0.25s sample, < 0.5s score loop
        assertTrue(silent.all { it == 0f }, "muted output is silence")
        assertEquals(0, engine.mixer.activeVoices,
            "SFX voice must expire during mute, not burst on unmute")
        assertTrue(engine.music.positionSeconds > 0.2,
            "music position advances during mute: ${engine.music.positionSeconds}")
        // Control: paused still freezes (documented focus-loss).
        engine.settings = AudioSettings(paused = true)
        val pos = engine.music.positionSeconds
        assertTrue(engine.render(13230).all { it == 0f })
        assertEquals(pos, engine.music.positionSeconds, 1e-9,
            "paused freezes music position")
    }
}
