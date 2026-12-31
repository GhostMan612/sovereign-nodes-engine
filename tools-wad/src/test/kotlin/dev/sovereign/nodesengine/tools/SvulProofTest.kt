package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.wad.SyntheticWad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * SVUL in-engine proof harness. The real asset set is generated
 * (lane05 generator, payload git-ignored) and hash-gated in
 * [SvulProof.proof]; these tests author a synthetic SVUL-shaped
 * set in code (same lump names/dimensions, simple patterns) so
 * the suite proves the wiring without committing any payload.
 * The generated set itself is proven by scripts/svul-in-engine-proof.sh.
 */
class SvulProofTest {
    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }
    private fun le32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
    }
    private fun name8(out: ByteArrayOutputStream, name: String) {
        val b = ByteArray(8)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        out.write(b)
    }
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }

    private fun picture(
        width: Int, height: Int, left: Int, top: Int, pixel: (Int, Int) -> Int?,
    ): ByteArray {
        val columns = (0 until width).map { x ->
            val out = ByteArrayOutputStream()
            var y = 0
            while (y < height) {
                if (pixel(x, y) == null) { y++; continue }
                val start = y
                val run = mutableListOf<Int>()
                while (y < height && pixel(x, y) != null && run.size < 254) {
                    run += pixel(x, y)!!; y++
                }
                out.write(start); out.write(run.size); out.write(0)
                run.forEach { out.write(it) }
                out.write(0)
            }
            out.write(0xFF)
            out.toByteArray()
        }
        return lump {
            le16(this, width); le16(this, height); le16(this, left); le16(this, top)
            var offset = 8 + width * 4
            for (col in columns) { le32(this, offset); offset += col.size }
            columns.forEach { write(it) }
        }
    }

    /** Synthetic SVUL-shaped PWAD: same names/dims as the generated
     *  set, gradient/checker patterns, reserved magenta at 248. */
    private fun syntheticSvul(drop: String? = null): ByteArray {
        val playpal = ByteArray(14 * 768) { i ->
            val index = (i % 768) / 3
            if (index == 248) {
                when (i % 3) { 0 -> 255; 1 -> 0; else -> 255 }.toByte()
            } else index.toByte()
        }
        val colormap = ByteArray(34 * 256) { (it % 256).toByte() }
        val pnames = lump {
            le32(this, 3)
            name8(this, "SVULP001"); name8(this, "SVULP002"); name8(this, "SVULP003")
        }
        fun texture(name: String, w: Int, h: Int, refs: List<Triple<Int, Int, Int>>) = lump {
            name8(this, name); le32(this, 0); le16(this, w); le16(this, h)
            le32(this, 0); le16(this, refs.size)
            refs.forEach { (ox, oy, patch) ->
                le16(this, ox); le16(this, oy); le16(this, patch)
                le16(this, 0); le16(this, 0)
            }
        }
        val textures = listOf(
            texture("SVULWALL", 128, 128,
                listOf(Triple(0, 0, 0), Triple(64, 0, 0),
                    Triple(0, 112, 1), Triple(64, 112, 1))),
            texture("SVULGRT1", 64, 128, listOf(Triple(0, 0, 2))),
            texture("SVULSW01", 64, 128,
                listOf(Triple(0, 0, 0), Triple(0, 48, 1))),
        )
        val texture1 = lump {
            le32(this, textures.size)
            var offset = 4 + textures.size * 4
            for (t in textures) { le32(this, offset); offset += t.size }
            textures.forEach { write(it) }
        }
        val lumps = listOf(
            "PLAYPAL" to playpal,
            "COLORMAP" to colormap,
            "PNAMES" to pnames,
            "TEXTURE1" to texture1,
            "P_START" to ByteArray(0),
            "SVULP001" to picture(64, 128, 0, 0) { x, y -> 16 + ((x / 8 + y / 8) % 24) },
            "SVULP002" to picture(64, 16, 0, 0) { x, _ -> 200 + (x % 16) },
            "SVULP003" to picture(64, 128, 0, 0) { x, y ->
                if (x % 16 < 4 || y % 32 < 4) 90 + (x % 8) else null
            },
            "P_END" to ByteArray(0),
            "F_START" to ByteArray(0),
            "SVULFL01" to ByteArray(4096) { i ->
                (40 + ((i % 64) / 8 + (i / 64) / 8) % 20).toByte()
            },
            "F_END" to ByteArray(0),
            "S_START" to ByteArray(0),
            "SVULA0" to picture(48, 72, 24, 72) { x, y ->
                if (x in 14..33 && y in 6..71) 150 + (y % 20) else null
            },
            "SVULB0" to picture(48, 72, 24, 72) { x, y ->
                if (x in 12..35 && y in 4..71) 170 + (y % 20) else null
            },
            "S_END" to ByteArray(0),
        ).filter { it.first != drop }
        return SyntheticWad.build("PWAD", lumps)
    }

    @Test
    fun `synthetic SVUL set renders in-engine through pack merge`() {
        val result = SvulProof.proof(syntheticSvul(), requireKnownHash = false)
        assertTrue(result is SvulProof.Result.Ok,
            "expected Ok, got ${(result as? SvulProof.Result.Err)?.message}")
        val report = (result as SvulProof.Result.Ok).report
        assertEquals(0, report.checkerPixels)
        assertTrue(report.spriteDiffPixels > 0, "sprite diff ${report.spriteDiffPixels}")
        assertTrue(report.grateDiffPixels > 0, "grate diff ${report.grateDiffPixels}")
        assertTrue(report.eastDistinctIndices >= 12)
        assertTrue(result.eastPng.isNotEmpty())
    }

    @Test
    fun `known-hash gate rejects anything but the generated original set`() {
        val result = SvulProof.proof(syntheticSvul(), requireKnownHash = true)
        assertTrue(result is SvulProof.Result.Err)
        assertTrue((result as SvulProof.Result.Err).message.contains("sha256"))
    }

    @Test
    fun `missing SVUL lump fails closed`() {
        val result = SvulProof.proof(
            syntheticSvul(drop = "SVULB0"), requireKnownHash = false)
        assertTrue(result is SvulProof.Result.Err)
        assertTrue((result as SvulProof.Result.Err).message.contains("SVULB0"))
    }

    @Test
    fun `stub iwad is a loadable proof room`() {
        // PackLoader inside proof() already loads E1M1 from the merge;
        // here the stub alone must at least parse as an IWAD.
        val stub = SvulProof.stubIwad()
        assertEquals("IWAD", String(stub, 0, 4, Charsets.US_ASCII))
    }
}
