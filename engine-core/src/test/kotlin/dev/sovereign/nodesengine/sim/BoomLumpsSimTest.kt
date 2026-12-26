package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.BoomLumps
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveResult
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Round7 lane06: ANIMATED/SWITCHES wiring in the simulator +
 * in-engine render proof. The fixture WAD is authored here from
 * scratch (solid-color original patches/flats, hand-designed room);
 * no commercial or Freedoom data.
 *
 * Room 256x256, player at (80,0) facing east. East wall carries
 * the SWOFF switch texture + a USE special; north wall carries
 * ANM1 (ANIMATED texture sequence ANM1..ANM3 @ 8 tics); floor is
 * FL1 (ANIMATED flat sequence FL1..FL3 @ 4 tics).
 */
class BoomLumpsSimTest {
    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }
    private fun le32(out: ByteArrayOutputStream, v: Int) {
        repeat(4) { out.write((v shr (it * 8)) and 0xFF) }
    }
    private fun name8(out: ByteArrayOutputStream, name: String) {
        val b = ByteArray(8)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        out.write(b)
    }
    private fun name9(name: String): ByteArray {
        val b = ByteArray(9)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        return b
    }
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }

    /** Texture name -> solid palette index (distinct per frame/state). */
    private val textureColors = linkedMapOf(
        "WALL" to 40, "ANM1" to 100, "ANM2" to 110, "ANM3" to 120,
        "SWOFF" to 130, "SWON" to 140,
    )

    private fun fixtureWad(eastSpecial: Int): ByteArray {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val colormap = ByteArray(34 * 256) { (it % 256).toByte() }
        val patchNames = textureColors.keys.map { it + "P" }
        val pnames = lump {
            le32(this, patchNames.size)
            patchNames.forEach { name8(this, it) }
        }
        val textureDefs = textureColors.keys.mapIndexed { i, name ->
            lump {
                name8(this, name); le32(this, 0); le16(this, 64); le16(this, 64)
                le32(this, 0); le16(this, 1)
                le16(this, 0); le16(this, 0); le16(this, i); le16(this, 0); le16(this, 0)
            }
        }
        val texture1 = lump {
            le32(this, textureDefs.size)
            var offset = 4 + textureDefs.size * 4
            for (t in textureDefs) { le32(this, offset); offset += t.size }
            textureDefs.forEach { write(it) }
        }
        val animated = lump {
            // type=1 texture, last, first, speed 8
            write(1); write(name9("ANM3")); write(name9("ANM1")); le32(this, 8)
            // type=0 flat, last, first, speed 4
            write(0); write(name9("FL3")); write(name9("FL1")); le32(this, 4)
            write(0xFF)
        }
        val switches = lump {
            write(name9("SWOFF")); write(name9("SWON")); le16(this, 1)
            write(ByteArray(20))
        }
        fun flat(color: Int) = ByteArray(4096) { color.toByte() }

        // v0 NW(-128,128) v1 NE(128,128) v2 SE(128,-128) v3 SW(-128,-128)
        val vertexes = listOf(-128 to 128, 128 to 128, 128 to -128, -128 to -128)
        // v1, v2, special, side index; side0 faces the interior.
        val lines = listOf(
            intArrayOf(1, 2, eastSpecial, 0), // east: switch wall
            intArrayOf(2, 3, 0, 1),           // south
            intArrayOf(3, 0, 0, 2),           // west
            intArrayOf(0, 1, 0, 3),           // north: animated wall
        )
        val sideTextures = listOf("SWOFF", "WALL", "WALL", "ANM1")
        val lumps = mutableListOf(
            "PLAYPAL" to playpal, "COLORMAP" to colormap,
            "PNAMES" to pnames, "TEXTURE1" to texture1,
            "ANIMATED" to animated, "SWITCHES" to switches,
        )
        for ((name, color) in textureColors) {
            lumps += (name + "P") to SyntheticMapWad.picture(64, 64, 0, 0) { _, _ -> color }
        }
        lumps += listOf(
            "F_START" to ByteArray(0),
            "FL1" to flat(50), "FL2" to flat(55), "FL3" to flat(60),
            "CEIL" to flat(70),
            "F_END" to ByteArray(0),
            "E1M1" to ByteArray(0),
            "THINGS" to lump { listOf(80, 0, 0, 1, 7).forEach { le16(this, it) } },
            "LINEDEFS" to lump {
                lines.forEach { l ->
                    le16(this, l[0]); le16(this, l[1]); le16(this, 0)
                    le16(this, l[2]); le16(this, 0); le16(this, l[3])
                    le16(this, 0xFFFF)
                }
            },
            "SIDEDEFS" to lump {
                sideTextures.forEach { tex ->
                    le16(this, 0); le16(this, 0)
                    name8(this, "-"); name8(this, "-"); name8(this, tex)
                    le16(this, 0)
                }
            },
            "VERTEXES" to lump { vertexes.forEach { le16(this, it.first); le16(this, it.second) } },
            "SEGS" to lump {
                lines.forEachIndexed { i, l ->
                    listOf(l[0], l[1], 0, i, 0, 0).forEach { le16(this, it) }
                }
            },
            "SSECTORS" to lump { le16(this, 4); le16(this, 0) },
            "NODES" to ByteArray(0),
            "SECTORS" to lump {
                le16(this, 0); le16(this, 128)
                name8(this, "FL1"); name8(this, "CEIL")
                le16(this, 255); le16(this, 0); le16(this, 0)
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump {
                le16(this, -128); le16(this, -128); le16(this, 2); le16(this, 2)
            },
        )
        return SyntheticWad.build(lumps = lumps)
    }

    private fun registries(wadBytes: ByteArray): EngineRegistries {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val r = EngineRegistries()
        // 901 = once USE, 902 = repeatable USE; TEXTURE_CHANGE with
        // no Boom params is a no-op sector effect that still counts
        // as acted, isolating the switch-texture behavior.
        r.linedefSpecials.register(LinedefSpecial(
            901, "test-once", trigger = SpecialTrigger.USE,
            kind = SpecialKind.TEXTURE_CHANGE, repeatable = false, tagged = false))
        r.linedefSpecials.register(LinedefSpecial(
            902, "test-repeat", trigger = SpecialTrigger.USE,
            kind = SpecialKind.TEXTURE_CHANGE, repeatable = true, tagged = false))
        BoomLumps.loadInto(wad, r)
        return r
    }

    private fun sim(
        wadBytes: ByteArray,
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        compat: CompatLevel = CompatLevel.BOOM,
    ): Simulator {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(
            map, registries(wadBytes), seed = 42, skill = 4,
            profile = profile,
            settings = CampaignSettings(mode = CampaignMode.CLASSIC),
            compatLevel = compat,
        )
    }

    private fun use(sim: Simulator) {
        sim.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        sim.tick(TicCmd()) // release: prevUse edge resets
    }

    @Test
    fun `animated texture and flat cycle at lump cadence`() {
        val s = sim(fixtureWad(eastSpecial = 0))
        assertEquals("ANM1", s.sides[3].middle)
        assertEquals("FL1", s.sectors[0].floorFlat)
        repeat(4) { s.tick(TicCmd()) } // tic 4: flat advances, texture not yet
        assertEquals("ANM1", s.sides[3].middle)
        assertEquals("FL2", s.sectors[0].floorFlat)
        repeat(4) { s.tick(TicCmd()) } // tic 8
        assertEquals("ANM2", s.sides[3].middle)
        assertEquals("FL3", s.sectors[0].floorFlat)
        repeat(8) { s.tick(TicCmd()) } // tic 16
        assertEquals("ANM3", s.sides[3].middle)
        assertEquals("FL2", s.sectors[0].floorFlat) // (16/4)%3 = 1
        repeat(8) { s.tick(TicCmd()) } // tic 24: texture wraps
        assertEquals("ANM1", s.sides[3].middle)
        // Non-animated surfaces never move; ceiling flat untouched.
        assertEquals("WALL", s.sides[1].middle)
        assertEquals("CEIL", s.sectors[0].ceilFlat)
    }

    @Test
    fun `once switch flips texture and stays on`() {
        val s = sim(fixtureWad(eastSpecial = 901))
        assertEquals("SWOFF", s.sides[0].middle)
        use(s)
        assertEquals("SWON", s.sides[0].middle)
        repeat(70) { s.tick(TicCmd()) }
        assertEquals("SWON", s.sides[0].middle, "once switch must not revert")
    }

    @Test
    fun `repeatable switch flips, reverts after 35 tics, re-arms on press`() {
        val s = sim(fixtureWad(eastSpecial = 902))
        use(s) // pressed during tic 1; revert due tic 36
        assertEquals("SWON", s.sides[0].middle)
        repeat(33) { s.tick(TicCmd()) } // tic 35
        assertEquals("SWON", s.sides[0].middle)
        s.tick(TicCmd()) // tic 36
        assertEquals("SWOFF", s.sides[0].middle, "revert at press+35")
        // Press again, then press while on: revert re-arms from the
        // second press instead of firing on the first schedule.
        use(s) // press tic 37, release 38; revert due 72
        assertEquals("SWON", s.sides[0].middle)
        repeat(10) { s.tick(TicCmd()) } // tic 48
        use(s) // press tic 49 re-arms; revert due 84
        repeat(30) { s.tick(TicCmd()) } // tic 80, past first schedule
        assertEquals("SWON", s.sides[0].middle, "re-armed revert must not fire early")
        repeat(4) { s.tick(TicCmd()) } // tic 84
        assertEquals("SWOFF", s.sides[0].middle)
    }

    @Test
    fun `pending revert survives snapshot restore`() {
        val wad = fixtureWad(eastSpecial = 902)
        val s = sim(wad)
        use(s) // press tic 1, revert due 36
        repeat(10) { s.tick(TicCmd()) }
        val snap = s.snapshot()
        val restored = sim(wad)
        assertEquals(true, restored.restore(snap))
        assertEquals("SWON", restored.sides[0].middle)
        repeat(24) { restored.tick(TicCmd()) } // tic 36
        assertEquals("SWOFF", restored.sides[0].middle)
        // Crafted revert triples fail restore closed.
        val bad = snap.copy(switchReverts = listOf(999, 2, 40))
        assertEquals(false, sim(wad).restore(bad))
        val badSlot = snap.copy(switchReverts = listOf(0, 7, 40))
        assertEquals(false, sim(wad).restore(badSlot))
    }

    @Test
    fun `strict and vanilla compat are inert, hash identical`() {
        val wad = fixtureWad(eastSpecial = 902)
        val strict = sim(wad, EngineProfile.VANILLA_STRICT, CompatLevel.BOOM)
        val vanillaCompat = sim(wad, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.VANILLA)
        for (s in listOf(strict, vanillaCompat)) {
            use(s)
            repeat(24) { s.tick(TicCmd()) }
            assertEquals("SWOFF", s.sides[0].middle, "no switch swap when gated off")
            assertEquals("ANM1", s.sides[3].middle, "no lump animation when gated off")
            assertEquals("FL1", s.sectors[0].floorFlat)
        }
        assertEquals(strict.stateHash(), vanillaCompat.stateHash())
    }

    @Test
    fun `render proof - animated wall and switch wall change pixels in-engine`() {
        val wadBytes = fixtureWad(eastSpecial = 902)
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val gfx = Graphics(wad)
        val s = sim(wadBytes)

        fun dominantIndex(angle: Double): Int {
            val fb = Renderer.render(s.toMapData(), gfx, Camera(0.0, 0.0, angle), tic = s.tic)
            return fb.pixels.map { it.toInt() and 0xFF }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
        }
        fun countIndex(angle: Double, index: Int): Int {
            val fb = Renderer.render(s.toMapData(), gfx, Camera(0.0, 0.0, angle), tic = s.tic)
            return fb.pixels.count { (it.toInt() and 0xFF) == index }
        }

        // North wall (angle 90) is the animated texture: its solid
        // frame color must dominate and advance with the lump cadence.
        // Colormap is identity in this fixture, light 255.
        assertEquals(100, dominantIndex(90.0), "ANM1 frame at tic 0")
        repeat(8) { s.tick(TicCmd()) }
        assertEquals(110, dominantIndex(90.0), "ANM2 frame at tic 8")
        repeat(8) { s.tick(TicCmd()) }
        assertEquals(120, dominantIndex(90.0), "ANM3 frame at tic 16")

        // East wall (angle 0) is the switch: off color present, on
        // color absent until use, then swapped, then reverted.
        assertEquals(0, countIndex(0.0, 140), "SWON absent before use")
        val offBefore = countIndex(0.0, 130)
        assertNotEquals(0, offBefore, "SWOFF drawn before use")
        use(s)
        assertEquals(0, countIndex(0.0, 130), "SWOFF gone after use")
        assertEquals(offBefore, countIndex(0.0, 140), "SWON covers same pixels")
        repeat(35) { s.tick(TicCmd()) }
        assertEquals(offBefore, countIndex(0.0, 130), "SWOFF back after revert")
        assertEquals(0, countIndex(0.0, 140))
    }

    @Test
    fun `pending revert survives SNSV v15 save round trip, strict bytes rejected`() {
        // Integrator fold (Round7): lane06 switchReverts persisted
        // in lane01's SNSV v15, not left as a benign drop.
        val wad = fixtureWad(eastSpecial = 902)
        val s = sim(wad)
        use(s) // press tic 1, revert due 36
        repeat(10) { s.tick(TicCmd()) }
        val save = SaveCodec.capture(s, GameStateMachine())
        assertTrue(save.snapshot.switchReverts.isNotEmpty())
        val decoded = (SaveCodec.decode(SaveCodec.encode(save))
            as SaveResult.Ok).save
        assertEquals(save.snapshot.switchReverts,
            decoded.snapshot.switchReverts)
        val restored = sim(wad)
        assertNull(SaveCodec.apply(decoded, restored))
        assertEquals("SWON", restored.sides[0].middle)
        repeat(24) { restored.tick(TicCmd()) } // tic 36
        assertEquals("SWOFF", restored.sides[0].middle)
        // Crafted boom-inert bytes carrying reverts fail decode;
        // a boom-inert simulator rejects them on restore too.
        val strictSave = save.copy(
            profile = EngineProfile.VANILLA_STRICT,
            config = save.config.copy(
                profile = EngineProfile.VANILLA_STRICT))
        assertTrue(SaveCodec.decode(SaveCodec.encode(strictSave))
            is SaveResult.Err)
        val strict = sim(wad, EngineProfile.VANILLA_STRICT, CompatLevel.BOOM)
        assertEquals(false, strict.restore(save.snapshot))
        assertTrue(strict.snapshot().switchReverts.isEmpty())
    }
}
