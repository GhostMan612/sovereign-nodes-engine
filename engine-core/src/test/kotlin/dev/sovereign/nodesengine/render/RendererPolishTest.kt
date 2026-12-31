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
 * Lane08 (swarm-r4) renderer polish: sprite occlusion by solid segs,
 * F_SKY1 floor sky, near-sprite cull. Synthetic only, no payload.
 * Imp sprite stand-in is solid palette 90 (SyntheticMapWad).
 */
class RendererPolishTest {
    private fun load(wadBytes: ByteArray): Pair<MapData, Graphics> {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return map to Graphics(wad)
    }

    private fun withThings(map: MapData, things: List<Thing>) = MapData(
        map.name, things, map.linedefs, map.sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, map.sectors, map.rejectSize, map.blockmap, map.reject,
    )

    private fun count(fb: FrameBuffer, value: Int): Int =
        fb.pixels.count { (it.toInt() and 0xFF) == value }

    @Test
    fun `sprite behind one-sided wall is hidden, in front still drawn`() {
        val (map, gfx) = load(SyntheticMapWad.room())
        // East wall at x=128; imp at x=256 is behind solid wall.
        val behind = withThings(map, map.things + Thing(256, 0, 180, 3001, 7))
        val fbBehind = Renderer.render(behind, gfx, Camera(0.0, 0.0, 0.0))
        // Wall gradient itself contains palette 90; exact frame
        // equality with the no-imp render is the honest assertion.
        val fbNoImp = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(fbNoImp.sha256(), fbBehind.sha256(),
            "sprite must not draw over the solid east wall")
        // Control: same imp inside the room, in front of the wall.
        val front = withThings(map, map.things + Thing(64, 0, 180, 3001, 7))
        val fbFront = Renderer.render(front, gfx, Camera(0.0, 0.0, 0.0))
        assertTrue(count(fbFront, 90) > 50, "in-front sprite still drawn")
    }

    @Test
    fun `sprite behind closed door is hidden, through opening still drawn`() {
        // threeRoom door(): middle sector ceiling 0 = closed door at
        // x=128; imp in the east room must not show through it.
        val (doorMap, doorGfx) = load(SyntheticMapWad.door())
        val behindDoor = withThings(doorMap, doorMap.things + Thing(256, 0, 180, 3001, 7))
        val fbDoor = Renderer.render(behindDoor, doorGfx, Camera(0.0, 0.0, 0.0))
        val fbNoImp = Renderer.render(doorMap, doorGfx, Camera(0.0, 0.0, 0.0))
        assertEquals(fbNoImp.sha256(), fbDoor.sha256(),
            "sprite must not draw through closed door")
        // Control: step() opening (masked mid-texture) still shows imp.
        val (stepMap, stepGfx) = load(SyntheticMapWad.step())
        val fbStep = Renderer.render(stepMap, stepGfx, Camera(0.0, 0.0, 0.0))
        assertTrue(count(fbStep, 90) > 50, "sprite visible through opening")
    }

    @Test
    fun `f-sky1 floor renders sky not flat`() {
        val (map, gfx) = load(SyntheticMapWad.room(floorFlat = "F_SKY1"))
        val fb = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        // Flat F_SKY1 lump is solid 0; sky texture is a gradient, so the
        // bottom band must carry many non-zero, varied palette indices.
        val bottom = (180 until 200).flatMap { y -> (0 until 320).map { x -> fb[x, y] } }
        assertTrue(bottom.count { it != 0 } > 1000,
            "sky floor non-black: ${bottom.count { it != 0 }}")
        assertTrue(bottom.distinct().size > 8,
            "sky floor gradient varied: ${bottom.distinct().size} values")
        // Control: normal floor keeps its checker values.
        val (roomMap, roomGfx) = load(SyntheticMapWad.room())
        val fbRoom = Renderer.render(roomMap, roomGfx, Camera(0.0, 0.0, 0.0))
        assertEquals(40, fbRoom[160, 199], "normal floor unchanged")
    }

    @Test
    fun `near sprite at melee range is not culled`() {
        val (map, gfx) = load(SyntheticMapWad.room())
        // Depth 4 from camera: old depth<8 cull made point-blank
        // monsters/pickups vanish. Sprite must fill the center.
        val near = withThings(map, map.things + Thing(4, 0, 180, 3001, 7))
        val fb = Renderer.render(near, gfx, Camera(0.0, 0.0, 0.0))
        // Wall gradient also contains palette 90 (~640px); a drawn
        // point-blank sprite covers most of the frame.
        assertTrue(count(fb, 90) > 5000, "near sprite drawn: ${count(fb, 90)}")
        assertEquals(90, fb[160, 100], "near sprite center")
    }
}
