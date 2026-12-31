package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.wad.SyntheticWad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * SVUL expansion in-engine proof harness (R11 lane03). The real
 * generated sets are hash-gated in [SvulExpansionProof.proof] and
 * proven by the svul-expansion-proof CLI; these tests author
 * synthetic SVUL-shaped sets in code (same lump names/dimensions,
 * distinct patterns per frame/rotation) so the suite proves the
 * wiring — including the SVULSKY1 F_SKY1 fallback — without
 * committing any payload.
 */
class SvulExpansionProofTest {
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

    private fun playpal() = ByteArray(14 * 768) { i ->
        val index = (i % 768) / 3
        if (index == 248) {
            when (i % 3) { 0 -> 255; 1 -> 0; else -> 255 }.toByte()
        } else index.toByte()
    }
    private fun colormap() = ByteArray(34 * 256) { (it % 256).toByte() }

    private fun textureLump(
        textures: List<Triple<String, Pair<Int, Int>, List<Triple<Int, Int, Int>>>>,
    ): ByteArray {
        val defs = textures.map { (name, dims, refs) -> lump {
            name8(this, name); le32(this, 0); le16(this, dims.first); le16(this, dims.second)
            le32(this, 0); le16(this, refs.size)
            refs.forEach { (ox, oy, patch) ->
                le16(this, ox); le16(this, oy); le16(this, patch)
                le16(this, 0); le16(this, 0)
            }
        } }
        return lump {
            le32(this, defs.size)
            var offset = 4 + defs.size * 4
            for (d in defs) { le32(this, offset); offset += d.size }
            defs.forEach { write(it) }
        }
    }

    private fun pnames(names: List<String>) = lump {
        le32(this, names.size)
        names.forEach { name8(this, it) }
    }

    /** Obelisk-shaped sprite: body colour by frame, lit stripe x by rotation. */
    private fun obelisk(frame: Int, rotation: Int) =
        picture(48, 72, 24, 72) { x, y ->
            when {
                x !in 14..33 || y !in 6..71 -> null
                x == 14 + rotation * 2 -> 220 + frame
                else -> 100 + frame * 20 + (y % 10)
            }
        }

    private fun syntheticLane05(): ByteArray {
        val lumps = listOf(
            "PLAYPAL" to playpal(),
            "COLORMAP" to colormap(),
            "PNAMES" to pnames(listOf("SVULP001")),
            "TEXTURE1" to textureLump(listOf(
                Triple("SVULWALL", 128 to 128,
                    listOf(Triple(0, 0, 0), Triple(64, 0, 0))),
            )),
            "P_START" to ByteArray(0),
            "SVULP001" to picture(64, 128, 0, 0) { x, y ->
                16 + ((x / 8 + y / 8) % 24)
            },
            "P_END" to ByteArray(0),
            "F_START" to ByteArray(0),
            "SVULFL01" to ByteArray(4096) { i -> (40 + (i % 64) / 8).toByte() },
            "F_END" to ByteArray(0),
            "S_START" to ByteArray(0),
            "SVULA0" to obelisk(0, 0),
            "SVULB0" to obelisk(1, 0),
            "S_END" to ByteArray(0),
        )
        return SyntheticWad.build("PWAD", lumps)
    }

    private fun syntheticExpansion(drop: String? = null): ByteArray {
        val lumps = mutableListOf(
            "PLAYPAL" to playpal(),
            "COLORMAP" to colormap(),
            "PNAMES" to pnames(listOf("SVULP004", "SVULP010", "SVULP011", "SVULP013")),
            "TEXTURE1" to textureLump(listOf(
                Triple("SVULDOOR", 64 to 128, listOf(Triple(0, 0, 0))),
                Triple("SVULSKY1", 256 to 128,
                    listOf(Triple(0, 0, 1), Triple(128, 0, 2))),
                Triple("SVULHUD1", 64 to 32, listOf(Triple(0, 0, 3))),
            )),
            "P_START" to ByteArray(0),
            "SVULP004" to picture(64, 128, 0, 0) { x, y ->
                60 + ((x / 4 + y / 16) % 20)
            },
            "SVULP010" to picture(128, 128, 0, 0) { x, y ->
                if (y < 64) 180 + (x % 16) else 30 + (y % 16)
            },
            "SVULP011" to picture(128, 128, 0, 0) { x, y ->
                if (y < 64) 190 + (x % 16) else 35 + (y % 16)
            },
            "SVULP013" to picture(64, 32, 0, 0) { x, _ -> 200 + (x % 16) },
            "P_END" to ByteArray(0),
            "F_START" to ByteArray(0),
            "SVULFL02" to ByteArray(4096) { i -> (80 + (i / 64) / 8).toByte() },
            "SVULFL03" to ByteArray(4096) { i ->
                (120 + ((i % 64) / 8 + (i / 64) / 8) % 16).toByte()
            },
            "F_END" to ByteArray(0),
            "S_START" to ByteArray(0),
            "SVULC0" to obelisk(2, 0),
            "SVULD0" to obelisk(3, 0),
        )
        for (rot in 1..8) lumps += "SVULA$rot" to obelisk(0, rot)
        lumps += "S_END" to ByteArray(0)
        return SyntheticWad.build("PWAD", lumps.filter { it.first != drop })
    }

    @Test
    fun `synthetic SVUL expansion renders in-engine through pack merge`() {
        val result = SvulExpansionProof.proof(
            syntheticLane05(), syntheticExpansion(), requireKnownHash = false)
        assertTrue(result is SvulExpansionProof.Result.Ok,
            "expected Ok, got ${(result as? SvulExpansionProof.Result.Err)?.message}")
        val report = (result as SvulExpansionProof.Result.Ok).report
        assertEquals(0, report.checkerPixels)
        assertTrue(report.doorDiffPixels > 0)
        assertTrue(report.skyDiffPixels > 0)
        assertTrue(report.hudDiffPixels > 0)
        assertTrue(report.floorDiffPixels > 0)
        assertTrue(report.frameCycleDiffs.all { it > 0 })
        assertEquals(8, report.rotationDistinctHashes)
        assertTrue(result.eastPng.isNotEmpty())
    }

    @Test
    fun `known-hash gate rejects anything but the generated original sets`() {
        val result = SvulExpansionProof.proof(
            syntheticLane05(), syntheticExpansion(), requireKnownHash = true)
        assertTrue(result is SvulExpansionProof.Result.Err)
        assertTrue((result as SvulExpansionProof.Result.Err).message.contains("sha256"))
    }

    @Test
    fun `missing rotation lump fails closed`() {
        // Dropping SVULA5: sprite() falls back to another rotation,
        // so the pairwise-distinct rotation gate must catch it.
        val result = SvulExpansionProof.proof(
            syntheticLane05(), syntheticExpansion(drop = "SVULA5"),
            requireKnownHash = false)
        assertTrue(result is SvulExpansionProof.Result.Err,
            "expected Err, got Ok")
    }

    @Test
    fun `stub iwad is a loadable proof room`() {
        val stub = SvulExpansionProof.stubIwad()
        assertEquals("IWAD", String(stub, 0, 4, Charsets.US_ASCII))
    }
}
