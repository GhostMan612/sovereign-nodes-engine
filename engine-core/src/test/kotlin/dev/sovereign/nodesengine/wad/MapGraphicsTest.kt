package dev.sovereign.nodesengine.wad

import dev.sovereign.nodesengine.render.SyntheticMapWad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class MapGraphicsTest {
    private fun wad(bytes: ByteArray) = (WadParser.parse(bytes) as WadResult.Ok).wad

    @Test
    fun `synthetic map loads with typed structures`() {
        val map = (MapLoader.load(wad(SyntheticMapWad.step()), "E1M1") as MapResult.Ok).map
        assertEquals(2, map.sectors.size)
        assertEquals(32, map.sectors[1].floorHeight)
        assertTrue(map.sectors[1].isSkyCeiling)
        assertEquals(2, map.things.size)
        assertEquals(3001, map.things[1].type)
        assertEquals(1, map.nodes.size)
        assertEquals(0, map.sectorAt(0, 0)?.floorHeight)
        assertEquals(32, map.sectorAt(256, 0)?.floorHeight)
    }

    @Test
    fun `missing map and missing lump are typed errors`() {
        val w = wad(SyntheticMapWad.room())
        assertTrue(MapLoader.load(w, "E2M1") is MapResult.Err)
        val truncated = SyntheticWad.build(
            lumps = listOf("E1M1" to ByteArray(0), "THINGS" to ByteArray(10))
        )
        val result = MapLoader.load(wad(truncated), "E1M1")
        assertTrue(result is MapResult.Err)
        assertTrue((result as MapResult.Err).error is MapError.MissingLump)
    }

    @Test
    fun `bad record size is typed error`() {
        val bytes = SyntheticWad.build(
            lumps = listOf(
                "E1M1" to ByteArray(0),
                "THINGS" to ByteArray(11), // not multiple of 10
                "LINEDEFS" to ByteArray(0), "SIDEDEFS" to ByteArray(0),
                "VERTEXES" to ByteArray(0), "SEGS" to ByteArray(0),
                "SSECTORS" to ByteArray(0), "SECTORS" to ByteArray(0),
            )
        )
        val result = MapLoader.load(wad(bytes), "E1M1")
        assertTrue((result as MapResult.Err).error is MapError.BadRecordSize)
    }

    @Test
    fun `map lump mutation fuzz never throws`() {
        val base = SyntheticMapWad.step()
        val random = Random(1234)
        repeat(2000) {
            val mutated = base.copyOf()
            repeat(random.nextInt(1, 16)) {
                mutated[random.nextInt(mutated.size)] = random.nextInt(256).toByte()
            }
            // Must return a typed result, never throw.
            when (val parsed = WadParser.parse(mutated)) {
                is WadResult.Ok -> MapLoader.load(parsed.wad, "E1M1")
                is WadResult.Err -> Unit
            }
        }
    }

    @Test
    fun `graphics decode palette colormap texture flat picture`() {
        val gfx = Graphics(wad(SyntheticMapWad.room()))
        assertEquals(14, gfx.palettes.size)
        assertEquals(34, gfx.colormaps.size)
        assertEquals(200, gfx.shade(200, 0))
        val wall = gfx.texture("WALLTEX")
        assertEquals(64, wall.width); assertEquals(64, wall.height)
        assertEquals(46, wall.pixel(0, 23)) // gradient row*2
        val floor = gfx.flat("FLOOR1")
        assertEquals(40, floor.pixel(0, 0))
        assertEquals(50, floor.pixel(8, 0))
        val sprite = gfx.picture("TROOA0")
        assertNotNull(sprite)
        assertEquals(90, sprite!!.pixel(16, 28))
        assertTrue(sprite.isTransparent(0, 0))
        // ID24 interchange: flat resolves as texture and vice versa.
        assertEquals(64, gfx.texture("FLOOR1").width)
        assertEquals(64, gfx.flat("WALLTEX").width)
    }

    @Test
    fun `missing texture is checker not crash`() {
        val gfx = Graphics(wad(SyntheticMapWad.room()))
        val missing = gfx.texture("NOSUCH")
        assertEquals(64, missing.width)
        assertNull(gfx.picture("NOSUCH"))
    }

    /**
     * R76: a PWAD whose TEXTURE2 precedes its PNAMES (the real
     * SIGIL layout) and appends a patch past the IWAD PNAMES length
     * must still composite that patch. Position-based PNAMES
     * pairing resolved the appended index against the IWAD list,
     * dropped it out of range, and rendered the texture blank
     * black (SIGIL SKY5 over E9M9).
     */
    @Test
    fun `pwad texture before its pnames resolves appended patch index`() {
        fun lump(build: java.io.ByteArrayOutputStream.() -> Unit): ByteArray {
            val out = java.io.ByteArrayOutputStream(); out.build(); return out.toByteArray()
        }
        fun java.io.ByteArrayOutputStream.le16(v: Int) {
            write(v and 0xFF); write((v shr 8) and 0xFF)
        }
        fun java.io.ByteArrayOutputStream.le32(v: Int) {
            for (i in 0..3) write((v shr (8 * i)) and 0xFF)
        }
        fun java.io.ByteArrayOutputStream.name8(name: String) {
            val b = ByteArray(8); name.toByteArray(Charsets.US_ASCII).copyInto(b); write(b)
        }
        fun picture(value: Int) = lump {
            le16(4); le16(4); le16(0); le16(0)
            var offset = 8 + 4 * 4
            repeat(4) { le32(offset); offset += 9 }
            repeat(4) { write(0); write(4); write(0); repeat(4) { write(value) }; write(0); write(0xFF) }
        }
        fun texture(name: String, patchIndex: Int) = lump {
            le32(1); le32(8)
            name8(name); le32(0); le16(4); le16(4); le32(0); le16(1)
            le16(0); le16(0); le16(patchIndex); le16(0); le16(0)
        }
        fun pnames(vararg names: String) = lump {
            le32(names.size); names.forEach { name8(it) }
        }
        // IWAD: one patch. PWAD: TEXTURE2 first, PNAMES after,
        // SKYNEW patch appended at index 1 (past IWAD length 1).
        val iwad = wad(SyntheticWad.build(lumps = listOf(
            "PNAMES" to pnames("BASEP"),
            "TEXTURE1" to texture("BASETEX", 0),
            "BASEP" to picture(50),
        )))
        val pwad = wad(SyntheticWad.build(kind = "PWAD", lumps = listOf(
            "TEXTURE2" to texture("SKYNEW", 1),
            "PNAMES" to pnames("BASEP", "SKYP"),
            "SKYP" to picture(201),
        )))
        val gfx = Graphics(WadParser.merge(listOf(iwad, pwad)))
        assertEquals(201, gfx.texture("SKYNEW").pixel(0, 0),
            "appended PWAD patch must composite, not blank black")
        assertEquals(50, gfx.texture("BASETEX").pixel(0, 0),
            "IWAD texture still resolves against IWAD PNAMES")
    }

    @Test
    fun `nested merge and duplicate pnames keep pairing`() {
        // R77 reviewer LOWs: merge(merge(iwad, pwad), extra)
        // must not collapse source grouping, and a duplicate
        // PNAMES in one file must not re-pair its textures.
        fun lump(build: java.io.ByteArrayOutputStream.() -> Unit): ByteArray {
            val out = java.io.ByteArrayOutputStream(); out.build(); return out.toByteArray()
        }
        fun java.io.ByteArrayOutputStream.le16(v: Int) {
            write(v and 0xFF); write((v shr 8) and 0xFF)
        }
        fun java.io.ByteArrayOutputStream.le32(v: Int) {
            for (i in 0..3) write((v shr (8 * i)) and 0xFF)
        }
        fun java.io.ByteArrayOutputStream.name8(name: String) {
            val b = ByteArray(8); name.toByteArray(Charsets.US_ASCII).copyInto(b); write(b)
        }
        fun picture(value: Int) = lump {
            le16(4); le16(4); le16(0); le16(0)
            var offset = 8 + 4 * 4
            repeat(4) { le32(offset); offset += 9 }
            repeat(4) { write(0); write(4); write(0); repeat(4) { write(value) }; write(0); write(0xFF) }
        }
        fun texture(name: String, patchIndex: Int) = lump {
            le32(1); le32(8)
            name8(name); le32(0); le16(4); le16(4); le32(0); le16(1)
            le16(0); le16(0); le16(patchIndex); le16(0); le16(0)
        }
        fun pnames(vararg names: String) = lump {
            le32(names.size); names.forEach { name8(it) }
        }
        val iwad = wad(SyntheticWad.build(lumps = listOf(
            "PNAMES" to pnames("BASEP"),
            "TEXTURE1" to texture("BASETEX", 0),
            "BASEP" to picture(50),
        )))
        val pwad = wad(SyntheticWad.build(kind = "PWAD", lumps = listOf(
            "TEXTURE2" to texture("SKYNEW", 1),
            "PNAMES" to pnames("BASEP", "SKYP"),
            // Duplicate PNAMES would renumber SKYNEW's patch
            // to BASEP if it won; first PNAMES wins.
            "PNAMES" to pnames("BASEP", "BASEP"),
            "SKYP" to picture(201),
        )))
        val extra = wad(SyntheticWad.build(kind = "PWAD", lumps = listOf(
            "TITLEPIC" to picture(7),
        )))
        val gfx = Graphics(
            WadParser.merge(listOf(WadParser.merge(listOf(iwad, pwad)), extra)),
        )
        assertEquals(201, gfx.texture("SKYNEW").pixel(0, 0))
        assertEquals(50, gfx.texture("BASETEX").pixel(0, 0))
    }

    @Test
    fun `sprite rotation resolution`() {
        val gfx = Graphics(wad(SyntheticMapWad.step()))
        assertNotNull(gfx.sprite("TROO", 'A', 1))
        assertNotNull(gfx.sprite("TROO", 'A', 5)) // rotation 0 fallback lump
        assertNull(gfx.sprite("XXXX", 'A', 1))
    }
}
