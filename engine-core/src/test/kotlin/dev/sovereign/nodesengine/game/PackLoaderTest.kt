package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Op1 multi-WAD pack: manifest v2 roles/order, merged load,
 *  later-wins semantics, fail-closed validation. Synthetic only. */
class PackLoaderTest {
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

    /** PWAD: own PNAMES/TEXTURE1, sprite+flat overrides, E1M1 group
     *  copied from the synthetic room with sector 0 floor := 99. */
    private fun pwad(kind: String = "PWAD"): ByteArray {
        val room = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        val marker = room.lumps.indexOfFirst { it.name == "E1M1" }
        val mapLumps = setOf("THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES",
            "SEGS", "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP")
        val group = room.lumps.drop(marker + 1)
            .takeWhile { it.name in mapLumps }
            .map { l ->
                val data = l.data.copyOf()
                if (l.name == "SECTORS") { data[0] = 99; data[1] = 0 }
                l.name to data
            }
        val pnames = lump { le32(this, 1); name8(this, "NEWP") }
        fun texture(name: String) = lump {
            name8(this, name); le32(this, 0); le16(this, 64); le16(this, 64)
            le32(this, 0); le16(this, 1)
            le16(this, 0); le16(this, 0); le16(this, 0); le16(this, 0); le16(this, 0)
        }
        val textures = listOf(texture("NEWTEX"), texture("WALLTEX"))
        val texture1 = lump {
            le32(this, textures.size)
            var offset = 4 + textures.size * 4
            for (t in textures) { le32(this, offset); offset += t.size }
            textures.forEach { write(it) }
        }
        return SyntheticWad.build(kind, listOf(
            "PNAMES" to pnames,
            "TEXTURE1" to texture1,
            "NEWP" to SyntheticMapWad.picture(64, 64, 0, 0) { _, _ -> 77 },
            // Sprite override (IWAD TROOA0 block is value 90).
            "S_START" to ByteArray(0),
            "TROOA0" to SyntheticMapWad.picture(32, 56, 16, 56) { _, _ -> 33 },
            "S_END" to ByteArray(0),
            // Flat override OUTSIDE F_START/F_END (IWAD FLOOR1 is 40/50).
            "FLOOR1" to ByteArray(4096) { 55 },
            "D_E1M1" to byteArrayOf(1, 2, 3),
            "E1M1" to ByteArray(0),
        ) + group)
    }

    private fun attract(): ByteArray =
        TicStream.encode(42, listOf(TicCmd.EMPTY), skill = 2)

    private fun manifestJson(
        files: List<Triple<String, String?, ByteArray>>,
        map: String = "E1M1", attractTics: Int = 1,
    ): String {
        val entries = files.joinToString(",") { (name, role, bytes) ->
            val roleJson = role?.let { "\"role\":\"$it\"," } ?: ""
            "{\"name\":\"$name\",$roleJson\"sha256\":\"${PackManifest.sha256Hex(bytes)}\"}"
        }
        return "{\"pack\":\"test-op1\",\"map\":\"$map\",\"skill\":2,\"seed\":42," +
            "\"attractTics\":$attractTics,\"attractFinalHash\":\"x\",\"files\":[$entries]}"
    }

    private fun ok(result: PackLoader.Result): PackLoader.Loaded {
        assertTrue(result is PackLoader.Result.Ok, "expected Ok, got $result")
        return (result as PackLoader.Result.Ok).loaded
    }
    private fun err(result: PackLoader.Result): String {
        assertTrue(result is PackLoader.Result.Err, "expected Err, got $result")
        return (result as PackLoader.Result.Err).message
    }

    @Test fun `iwad plus pwad merges later-wins end to end`() {
        val iwad = SyntheticMapWad.room(); val pw = pwad(); val at = attract()
        val json = manifestJson(listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("01-pwad.wad", "pwad", pw),
            Triple("attract.sntc", "attract", at),
        ))
        val loaded = ok(PackLoader.load(json, mapOf(
            "00-iwad.wad" to iwad, "01-pwad.wad" to pw, "attract.sntc" to at)))
        assertEquals(2, loaded.lumpCounts.size)
        assertTrue(loaded.overriddenLumps > 0)
        assertNotNull(loaded.attractBytes)
        // PWAD map replaces IWAD map (last marker, group contiguous).
        val map = (MapLoader.load(loaded.wad, "E1M1") as MapResult.Ok).map
        assertEquals(99, map.sectors[0].floorHeight)
        val gfx = Graphics(loaded.wad)
        // PWAD texture def wins; PWAD-only texture resolves.
        assertEquals(77, gfx.texture("WALLTEX").pixel(0, 0))
        assertEquals(77, gfx.texture("NEWTEX").pixel(0, 0))
        // IWAD-only texture still resolves via IWAD PNAMES indices
        // (regression: last-TEXTURE1-only checkerboarded these).
        assertEquals(120, gfx.texture("MASKTEX").pixel(0, 0))
        // Flat + sprite overrides win.
        assertEquals(55, gfx.flat("FLOOR1").pixel(0, 0))
        assertEquals(33, gfx.sprite("TROO", 'A', 0)!!.first.pixel(16, 28))
        // PWAD music lump visible to last-wins lookup.
        assertEquals(3, loaded.wad.lump("D_E1M1")!!.size)
    }

    @Test fun `legacy v1 single wad manifest still loads`() {
        val iwad = SyntheticMapWad.room(); val at = attract()
        val json = manifestJson(listOf(
            Triple("demo.wad", null, iwad),
            Triple("attract.sntc", null, at),
        ))
        val loaded = ok(PackLoader.load(json,
            mapOf("demo.wad" to iwad, "attract.sntc" to at)))
        assertEquals(listOf(PackRole.IWAD, PackRole.ATTRACT),
            loaded.manifest.files.map { it.role })
    }

    @Test fun `manifest structure fails closed`() {
        val iwad = SyntheticMapWad.room(); val pw = pwad(); val at = attract()
        fun load(files: List<Triple<String, String?, ByteArray>>,
                 assets: Map<String, ByteArray>, map: String = "E1M1",
                 tics: Int = 1) =
            PackLoader.load(manifestJson(files, map, tics), assets)
        val assets = mapOf("a.wad" to iwad, "b.wad" to pw, "attract.sntc" to at)
        // Two IWADs.
        assertTrue(err(load(listOf(
            Triple("a.wad", "iwad", iwad), Triple("b.wad", "iwad", pw),
            Triple("attract.sntc", "attract", at)), assets)).contains("exactly 1 iwad"))
        // PWAD before IWAD (load order).
        assertTrue(err(load(listOf(
            Triple("b.wad", "pwad", pw), Triple("a.wad", "iwad", iwad),
            Triple("attract.sntc", "attract", at)), assets)).contains("first wad"))
        // Unknown role.
        assertTrue(err(load(listOf(
            Triple("a.wad", "base", iwad),
            Triple("attract.sntc", "attract", at)),
            mapOf("a.wad" to iwad, "attract.sntc" to at))).contains("unknown role"))
        // Duplicate name.
        assertTrue(err(load(listOf(
            Triple("a.wad", "iwad", iwad), Triple("a.wad", "pwad", pw),
            Triple("attract.sntc", "attract", at)), assets)).contains("duplicate"))
        // Path traversal name.
        assertTrue(err(load(listOf(
            Triple("../a.wad", "iwad", iwad),
            Triple("attract.sntc", "attract", at)),
            assets)).contains("bad file name"))
        // Attract tics promised, no attract file.
        assertTrue(err(load(listOf(Triple("a.wad", "iwad", iwad)),
            mapOf("a.wad" to iwad))).contains("no attract"))
        // Bad start map name.
        assertTrue(err(load(listOf(
            Triple("a.wad", "iwad", iwad),
            Triple("attract.sntc", "attract", at)),
            mapOf("a.wad" to iwad, "attract.sntc" to at),
            map = "NOWHERE")).contains("bad map"))
    }

    @Test fun `hash missing and unlisted assets fail closed`() {
        val iwad = SyntheticMapWad.room(); val pw = pwad(); val at = attract()
        val json = manifestJson(listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("01-pwad.wad", "pwad", pw),
            Triple("attract.sntc", "attract", at),
        ))
        val good = mapOf("00-iwad.wad" to iwad, "01-pwad.wad" to pw,
            "attract.sntc" to at)
        assertTrue(err(PackLoader.load(json, good - "01-pwad.wad"))
            .contains("missing"))
        val corrupted = good + ("01-pwad.wad" to byteArrayOf(1))
        assertTrue(err(PackLoader.load(json, corrupted)).contains("hash mismatch"))
        val stale = good + ("02-stale.wad" to pw)
        assertTrue(err(PackLoader.load(json, stale)).contains("unlisted"))
    }

    @Test fun `kind checks and missing start map`() {
        val iwad = SyntheticMapWad.room(); val at = attract()
        // IWAD role on PWAD-magic bytes: hard error.
        val pwMagic = pwad("PWAD")
        var json = manifestJson(listOf(
            Triple("a.wad", "iwad", pwMagic),
            Triple("attract.sntc", "attract", at)))
        assertTrue(err(PackLoader.load(json,
            mapOf("a.wad" to pwMagic, "attract.sntc" to at)))
            .contains("role iwad but magic"))
        // PWAD role on IWAD-magic bytes: warning, order wins, loads.
        val iwMagicPwad = pwad("IWAD")
        json = manifestJson(listOf(
            Triple("a.wad", "iwad", iwad),
            Triple("b.wad", "pwad", iwMagicPwad),
            Triple("attract.sntc", "attract", at)))
        val loaded = ok(PackLoader.load(json, mapOf(
            "a.wad" to iwad, "b.wad" to iwMagicPwad, "attract.sntc" to at)))
        assertEquals(1, loaded.warnings.size)
        // Start map absent from merged pack: error at pack load.
        json = manifestJson(listOf(
            Triple("a.wad", "iwad", iwad),
            Triple("attract.sntc", "attract", at)), map = "E2M1")
        assertTrue(err(PackLoader.load(json,
            mapOf("a.wad" to iwad, "attract.sntc" to at)))
            .contains("does not load"))
    }
}
