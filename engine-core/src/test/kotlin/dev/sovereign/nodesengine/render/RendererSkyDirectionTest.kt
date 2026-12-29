package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.math.atan

/**
 * R72 device bug: the sky rotated the wrong way. drawSky computed
 * viewAngle = facing + atan((x-center)/focal), but the camera right
 * vector (sin,-cos) makes screen-right a DECREASING world angle, so
 * the sky was mirrored and panned with the turn. Fixture: step map
 * with both ceilings sky (strip y<70 at the divider), sky texture
 * pixel = (u/4 + v/2) % 256 with u = viewAngle*1024/360 mod 256 and
 * v anchored 100 at the horizon (v=y at 320x200).
 */
class RendererSkyDirectionTest {
    private fun bothSky(): Pair<MapData, Graphics> {
        val wad = (WadParser.parse(
            SyntheticMapWad.step(upperTexture = "WALLTEX", eastCeiling = 64),
        ) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val sectors: List<Sector> = listOf(
            map.sectors[0].copy(ceilingFlat = "F_SKY1"),
            map.sectors[1].copy(ceilingFlat = "F_SKY1"),
        )
        return MapData(
            map.name, map.things, map.linedefs, map.sidedefs, map.vertexes,
            map.segs, map.subsectors, map.nodes, sectors, map.rejectSize,
            map.blockmap, map.reject,
        ) to Graphics(wad)
    }

    @Test
    fun `screen right is decreasing world angle`() {
        val (map, gfx) = bothSky()
        val fb = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        // Center: viewAngle 0, u 0, v 20 -> (0 + 10) = 10.
        assertEquals(10, fb[160, 20], "center sky")
        // Left x=80: viewAngle +26.565, u 75 -> (18 + 10) = 28.
        assertEquals(28, fb[80, 20], "left of center is higher world angle")
        // Right x=240: viewAngle -26.565, u wraps to 180 -> (45 + 10) = 55.
        // The old plus sign swapped the left/right values (mirrored sky).
        assertEquals(55, fb[240, 20], "right of center is lower world angle")
    }

    @Test
    fun `sky stays world-locked when turning`() {
        val (map, gfx) = bothSky()
        val east = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        // Turn left (CCW) by exactly the angle x=80 sat at: that sky
        // feature must move to screen center, and what was centered
        // must move right to x=240. Old sign panned both the other way.
        val turn = Math.toDegrees(atan(80.0 / 160.0))
        val turned = Renderer.render(map, gfx, Camera(0.0, 0.0, turn))
        assertEquals(east[80, 20], turned[160, 20],
            "feature at world angle +26.565 centers after turning to it")
        assertEquals(east[160, 20], turned[240, 20],
            "feature at world angle 0 shifts right after turning left")
    }

    @Test
    fun `sky v anchors midpoint 100 at the horizon`() {
        val (map, gfx) = bothSky()
        val fb = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        // y=35: v = 100 + (35-100) = 35 -> (0 + 17) = 17.
        // Old y*128/200 stretch gave v=22 -> 11.
        assertEquals(17, fb[160, 35], "v follows horizon-anchored midpoint")
        // y=0 top of screen: v=0 exactly.
        assertEquals(0, fb[160, 0], "sky top row at screen top")
    }
}
