package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.wad.SyntheticWad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Lane08 (swarm-r5): Walk markFrame rendered at tic=0, freezing
 * animated decor/pickup frames (and sky scroll/fire) in every
 * walk frame PNG — the same freeze Eyes.capture had before r4.
 * BON1 A=92 / C=93 stand-ins: a frame marked at tic 16 must
 * differ from the tic-0 frame (nothing else moves in the room).
 */
class WalkFrameTicTest {
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }
    private fun ByteArrayOutputStream.le16(v: Int) {
        write(v and 0xFF); write((v shr 8) and 0xFF)
    }
    private fun ByteArrayOutputStream.le32(v: Int) {
        for (i in 0..3) write((v shr (8 * i)) and 0xFF)
    }
    private fun ByteArrayOutputStream.name8(name: String) {
        val b = ByteArray(8); name.toByteArray(Charsets.US_ASCII).copyInto(b); write(b)
    }
    private fun picture(w: Int, h: Int, left: Int, top: Int, value: Int) = lump {
        le16(w); le16(h); le16(left); le16(top)
        var offset = 8 + w * 4
        repeat(w) { le32(offset); offset += h + 5 }
        repeat(w) {
            write(0); write(h); write(0); repeat(h) { write(value) }; write(0); write(0xFF)
        }
    }

    private fun roomWad(): ByteArray {
        val graphics = listOf(
            "PLAYPAL" to ByteArray(14 * 768) { (it % 768 / 3).toByte() },
            "COLORMAP" to ByteArray(34 * 256) { (it % 256).toByte() },
            "PNAMES" to lump { le32(1); name8("WALLP") },
            "TEXTURE1" to lump {
                le32(1); le32(8)
                name8("WALLTEX"); le32(0); le16(64); le16(64); le32(0); le16(1)
                le16(0); le16(0); le16(0); le16(0); le16(0)
            },
            "WALLP" to picture(64, 64, 0, 0, 60),
            "F_START" to ByteArray(0),
            "FLOOR1" to ByteArray(4096) { 40 },
            "CEIL1" to ByteArray(4096) { 50 },
            "F_END" to ByteArray(0),
            "S_START" to ByteArray(0),
            "BON1A0" to picture(16, 16, 8, 16, 92),
            "BON1C0" to picture(16, 16, 8, 16, 93),
            "S_END" to ByteArray(0),
        )
        // 256x256 room, player at origin facing east, BON1 at (64,0).
        val vertexes = listOf(-128 to 128, 128 to 128, 128 to -128, -128 to -128)
        val lines = listOf(1 to 2, 2 to 3, 3 to 0, 0 to 1)
        val map = listOf(
            "E1M1" to ByteArray(0),
            "THINGS" to lump {
                listOf(
                    intArrayOf(0, 0, 0, 1, 7),
                    intArrayOf(64, 0, 0, 2014, 7),
                ).forEach { t -> t.forEach { le16(it) } }
            },
            "LINEDEFS" to lump {
                lines.forEachIndexed { i, (v1, v2) ->
                    le16(v1); le16(v2); le16(0); le16(0); le16(0); le16(i); le16(0xFFFF)
                }
            },
            "SIDEDEFS" to lump {
                repeat(4) {
                    le16(0); le16(0); name8("-"); name8("-"); name8("WALLTEX"); le16(0)
                }
            },
            "VERTEXES" to lump { vertexes.forEach { le16(it.first); le16(it.second) } },
            "SEGS" to lump {
                lines.forEachIndexed { i, (v1, v2) ->
                    listOf(v1, v2, 0, i, 0, 0).forEach { le16(it) }
                }
            },
            "SSECTORS" to lump { le16(4); le16(0) },
            "NODES" to ByteArray(0),
            "SECTORS" to lump {
                le16(0); le16(128); name8("FLOOR1"); name8("CEIL1")
                le16(255); le16(0); le16(0)
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump { le16(-128); le16(-128); le16(2); le16(2) },
        )
        return SyntheticWad.build(lumps = graphics + map)
    }

    @Test
    fun `walk frame renders at sim tic so animated sprites advance`() {
        val outcome = Walk.walk(roomWad(), "E1M1", "frame start\nwait 16\nframe later")
        assertTrue(outcome is Walk.Outcome.Ok, "walk ok: $outcome")
        val frames = (outcome as Walk.Outcome.Ok).result.frames
        assertEquals(2, frames.size)
        assertEquals(0, frames[0].tic)
        assertEquals(16, frames[1].tic)
        assertNotEquals(frames[0].frameSha256, frames[1].frameSha256,
            "tic-16 frame must show BON1 frame C, not frozen frame A")
    }
}
