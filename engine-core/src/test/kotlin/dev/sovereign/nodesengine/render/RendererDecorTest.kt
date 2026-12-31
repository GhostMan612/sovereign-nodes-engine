package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Lane B5 (Freedoom eyes audit, all 68 maps): vanilla corpse/gore/
 * lamp/hanging-decor editor numbers had no sprite prefix in the
 * renderer table, so 2,000 placed things in freedoom1+2 drew
 * nothing. Synthetic stand-ins (SyntheticMapWad): COLU=91,
 * PLAYN=97, PLAYA=103, GOR2=99, TLMPA=101, TLMPB=105 (renumbered
 * at R6 integration: 92-95 are R5 BON1A-D stand-ins). No payload.
 */
class RendererDecorTest {
    private fun load(): Pair<MapData, Graphics> {
        val wad = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return map to Graphics(wad)
    }

    private fun withThings(map: MapData, things: List<Thing>) = MapData(
        map.name, things, map.linedefs, map.sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, map.sectors, map.rejectSize, map.blockmap, map.reject,
    )

    private fun count(fb: FrameBuffer, value: Int): Int =
        fb.pixels.count { (it.toInt() and 0xFF) == value }

    private fun render(map: MapData, gfx: Graphics, type: Int, tic: Int = 0): FrameBuffer =
        Renderer.render(
            withThings(map, map.things + Thing(64, 0, 180, type, 7)),
            gfx, Camera(0.0, 0.0, 0.0), tic = tic,
        )

    @Test
    fun `floor lamp and tech lamp draw, tech lamp animates`() {
        val (map, gfx) = load()
        assertTrue(count(render(map, gfx, 2028), 91) > 50, "floor lamp COLU drawn")
        assertTrue(count(render(map, gfx, 85), 101) > 50, "tech lamp frame A drawn")
        val tic8 = render(map, gfx, 85, tic = 8)
        assertTrue(count(tic8, 105) > 50, "tech lamp frame B at tic 8")
        assertEquals(0, count(tic8, 101), "frame A replaced, not overdrawn")
    }

    @Test
    fun `dead player draws death frame N not standing frame A`() {
        val (map, gfx) = load()
        val fb = render(map, gfx, 15)
        assertTrue(count(fb, 97) > 50, "PLAYN corpse drawn")
        assertEquals(0, count(fb, 103), "PLAYA standing frame must not draw")
    }

    @Test
    fun `hanging victim anchors to ceiling not floor`() {
        val (map, gfx) = load()
        // Room ceiling 128, floor 0, eye 41, sprite 56 tall at
        // depth 64 (scale 2.5): ceiling-anchored bottom edge is
        // y=23; floor-anchored would span y=62..199. Even with a
        // sim spriteZ at the floor, the hang must win.
        val hung = withThings(
            map, map.things + Thing(64, 0, 180, 50, 7, spriteZ = 0.0),
        )
        val fb = Renderer.render(hung, gfx, Camera(0.0, 0.0, 0.0))
        // Diff vs no-thing frame: wall gradient also contains 99.
        val plain = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        val rows = (0 until 200).filter { y ->
            (0 until 320).any { x -> fb[x, y] == 99 && plain[x, y] != 99 }
        }
        assertTrue(rows.isNotEmpty(), "hanging victim drawn")
        assertTrue(rows.max() < 40, "sprite hangs from ceiling, rows=$rows")
    }

    @Test
    fun `spawn spot stays invisible`() {
        val (map, gfx) = load()
        val plain = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(plain.sha256(), render(map, gfx, 87).sha256(),
            "type 87 spawn spot has no sprite")
        assertEquals(plain.sha256(), render(map, gfx, 89).sha256(),
            "type 89 monster spawner has no sprite")
    }
}
