package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.core.CombatRole
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.Lump
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.WadFile
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Lane07: sprite state animation + sky per episode. Synthetic only. */
class RendererSpriteSkyTest {
    private fun baseWad(): WadFile =
        (WadParser.parse(SyntheticMapWad.step()) as WadResult.Ok).wad

    private fun withLumps(wad: WadFile, vararg extra: Pair<String, ByteArray>): WadFile =
        WadFile(wad.kind, wad.lumps + extra.mapIndexed { i, (name, data) ->
            Lump(name, data, wad.lumps.size + i, null)
        })

    private fun renamed(map: MapData, name: String, things: List<Thing> = map.things) =
        MapData(name, things, map.linedefs, map.sidedefs, map.vertexes, map.segs,
            map.subsectors, map.nodes, map.sectors, map.rejectSize, map.blockmap, map.reject)

    private fun count(fb: FrameBuffer, value: Int): Int =
        fb.pixels.count { (it.toInt() and 0xFF) == value }

    @Test
    fun `sky texture per episode and doom2 chapter`() {
        assertEquals("SKY1", Renderer.skyTextureForMap("E1M1"))
        assertEquals("SKY2", Renderer.skyTextureForMap("E2M8"))
        assertEquals("SKY3", Renderer.skyTextureForMap("e3m9"))
        assertEquals("SKY4", Renderer.skyTextureForMap("E4M1"))
        assertEquals("SKY1", Renderer.skyTextureForMap("MAP01"))
        assertEquals("SKY1", Renderer.skyTextureForMap("MAP11"))
        assertEquals("SKY2", Renderer.skyTextureForMap("MAP12"))
        assertEquals("SKY2", Renderer.skyTextureForMap("MAP20"))
        assertEquals("SKY3", Renderer.skyTextureForMap("MAP21"))
        assertEquals("SKY3", Renderer.skyTextureForMap("MAP32"))
        assertEquals(null, Renderer.skyTextureForMap("UD01"))
        assertEquals(null, Renderer.skyTextureForMap("MAP99")) // reserved, never assigned (R84); MAP33 is Op20b
    }

    @Test
    fun `merged campaign lump skies mirror declared umapinfo`() {
        // R75: plans op1-op9 cumulative skytexture per lump; the
        // no-UMAPINFO fallback must agree, or headless frames show
        // the episode-1 sky on every operation.
        assertEquals("SKY1", Renderer.skyTextureForMap("E9M1"))
        assertEquals("SKY1", Renderer.skyTextureForMap("E9M2"))
        assertEquals("SKY2", Renderer.skyTextureForMap("E9M3"))
        assertEquals("SKY2", Renderer.skyTextureForMap("E9M4"))
        assertEquals("SKY3", Renderer.skyTextureForMap("E9M5"))
        assertEquals("SKY3", Renderer.skyTextureForMap("E9M6"))
        assertEquals("SKY4", Renderer.skyTextureForMap("E9M7"))
        assertEquals("SKY4", Renderer.skyTextureForMap("E9M8"))
        assertEquals("SKY5", Renderer.skyTextureForMap("E9M9"))
        assertEquals("SKY5", Renderer.skyTextureForMap("e8m1"))
        assertEquals("SKY6", Renderer.skyTextureForMap("E8M2"))
        // Negative controls: neighbours outside the merged set
        // keep the first-present chain (null), never a guessed sky.
        assertEquals(null, Renderer.skyTextureForMap("E8M3"))
        assertEquals(null, Renderer.skyTextureForMap("E9M0"))
        assertEquals(null, Renderer.skyTextureForMap("E5M1"))
    }

    @Test
    fun `episode sky renders instead of first present sky1`() {
        // SKY3 as a solid 4096B flat lump (texture/flat interchange);
        // value 77 appears only if the E3 sky is chosen over SKY1.
        val wad = withLumps(baseWad(), "SKY3" to ByteArray(4096) { 77 })
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val e1 = Renderer.render(map, Graphics(wad), Camera(0.0, 0.0, 0.0))
        val e3 = Renderer.render(renamed(map, "E3M1"), Graphics(wad), Camera(0.0, 0.0, 0.0))
        // SKY1 gradient contains some 77 naturally; solid SKY3 must
        // cover the whole sky area, far more than the gradient band.
        assertTrue(count(e3, 77) > count(e1, 77) + 1000,
            "E3 renders SKY3: e3=${count(e3, 77)} e1=${count(e1, 77)}")
        assertTrue(e3.sha256() != e1.sha256(), "episode sky changes frame")
        // Preferred lump absent -> chain fallback, sky still drawn.
        val bare = baseWad()
        val e3bare = Renderer.render(renamed(map, "E3M1"), Graphics(bare), Camera(0.0, 0.0, 0.0))
        assertEquals(e1.sha256(), e3bare.sha256(), "missing SKY3 falls back to SKY1 frame")
    }

    @Test
    fun `sprite frame letter and missing frame fallback`() {
        val wad = withLumps(baseWad(),
            "TROOK0" to SyntheticMapWad.picture(32, 56, 16, 56) { _, _ -> 91 })
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        fun frameFb(frame: Char): FrameBuffer {
            val things = map.things.map {
                if (it.type == 3001) it.copy(spriteFrame = frame) else it
            }
            return Renderer.render(renamed(map, "E1M1", things), Graphics(wad), Camera(0.0, 0.0, 0.0))
        }
        assertTrue(count(frameFb('A'), 90) > 50, "frame A sprite")
        assertTrue(count(frameFb('K'), 91) > 50, "dead frame K sprite")
        assertTrue(frameFb('K').sha256() != frameFb('A').sha256(), "K replaces A")
        // No TROOZ0 lump: falls back to A instead of vanishing.
        assertTrue(count(frameFb('Z'), 90) > 50, "missing frame falls back to A")
    }

    @Test
    fun `sprite z lifts sprite off sector floor`() {
        val wad = baseWad()
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        fun topRow(z: Double?): Int {
            val things = map.things.map {
                if (it.type == 3001) it.copy(spriteZ = z) else it
            }
            val fb = Renderer.render(renamed(map, "E1M1", things), Graphics(wad), Camera(0.0, 0.0, 0.0))
            return (0 until 200).firstOrNull { y -> (140..180).any { x -> fb[x, y] == 90 } } ?: -1
        }
        val floorTop = topRow(null)
        val liftedTop = topRow(96.0)
        assertTrue(floorTop > 0 && liftedTop in 0 until floorTop,
            "lifted sprite higher on screen: floor=$floorTop lifted=$liftedTop")
    }

    @Test
    fun `animated pickup cycles frames with tic and holds a at tic0`() {
        val wad = withLumps(baseWad(),
            "BON1A0" to SyntheticMapWad.picture(16, 16, 8, 16) { _, _ -> 92 },
            "BON1C0" to SyntheticMapWad.picture(16, 16, 8, 16) { _, _ -> 93 })
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val things = map.things.map { if (it.type == 3001) it.copy(type = 2014) else it }
        val m = renamed(map, "E1M1", things)
        val t0 = Renderer.render(m, Graphics(wad), Camera(0.0, 0.0, 0.0), tic = 0)
        assertTrue(count(t0, 92) > 10 && count(t0, 93) == 0, "tic0 frame A")
        val t16 = Renderer.render(m, Graphics(wad), Camera(0.0, 0.0, 0.0), tic = 16)
        assertTrue(count(t16, 93) > 10, "tic16 frame C")
    }

    @Test
    fun `simulator render copy carries phase frame z and hash untouched`() {
        val wad = baseWad()
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val regs = EngineRegistries()
        regs.things.register(ThingDefinition(
            ThingId(3001), "Imp", 60, 8, 20, setOf(CombatRole.SKIRMISHER),
            monster = true, chaseFrameTics = 3, idleFrameTics = 10,
        ))
        val sim = Simulator(map, regs, seed = 42)
        val imp = sim.things.first { it.type == 3001 }
        fun rendered() = sim.toMapData().things.first { it.type == 3001 }
        assertTrue(rendered().spriteFrame in 'A'..'B', "idle A/B")
        assertEquals(imp.zRaw / 65536.0, rendered().spriteZ)
        imp.phase = Simulator.ThingPhase.DEAD
        assertEquals('M', rendered().spriteFrame,
            "dead imp draws final corpse frame M, not mid-death K")
        imp.phase = Simulator.ThingPhase.PAIN
        assertEquals('G', rendered().spriteFrame, "pain frame")
        imp.phase = Simulator.ThingPhase.CHASE
        imp.pendingAttackTics = 3
        val atk = rendered()
        assertEquals('E', atk.spriteFrame, "attack frame")
        assertTrue(atk.fullBright, "attack full-bright")
        val hash = sim.stateHash()
        sim.toMapData(); sim.toMapData()
        assertEquals(hash, sim.stateHash(), "render copy never touches sim hash")
    }
}
