package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Lane08 (swarm-r5) renderer polish: sky-to-sky upper/lower strip
 * suppression and per-prefix animated-sprite frame counts.
 * Synthetic only, no payload.
 *
 * Documented sky rule: when both sectors across a two-sided line
 * have an F_SKY1 ceiling, the upper texture is not drawn — sky
 * shows through the height difference (same for F_SKY1 floors and
 * the lower texture). Without it every outdoor ceiling/floor step
 * hangs a wall-texture strip in the sky / over the sky pit.
 */
class RendererSkyStripTest {
    private fun load(wadBytes: ByteArray): Pair<MapData, Graphics> {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return map to Graphics(wad)
    }

    private fun withSectors(map: MapData, sectors: List<Sector>) = MapData(
        map.name, map.things, map.linedefs, map.sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, sectors, map.rejectSize, map.blockmap, map.reject,
    )

    private fun withThings(map: MapData, things: List<Thing>) = MapData(
        map.name, things, map.linedefs, map.sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, map.sectors, map.rejectSize, map.blockmap, map.reject,
    )

    @Test
    fun `upper strip between two sky ceilings shows sky not wall texture`() {
        // step(): west ceil 128, east ceil 64, divider upper WALLTEX.
        // Divider at depth 128 (scale 1.25): strip spans y 0..70 at
        // center column. WALLTEX gradient at y=35 is palette 70;
        // sky texture at (160,35) is palette 17 (R72 horizon-anchored
        // v: v=35, pixel (0 + 35/2); was 11 under the y*128/200 stretch).
        val (map, gfx) = load(
            SyntheticMapWad.step(upperTexture = "WALLTEX", eastCeiling = 64))
        val bothSky = withSectors(map, listOf(
            map.sectors[0].copy(ceilingFlat = "F_SKY1"),
            map.sectors[1].copy(ceilingFlat = "F_SKY1"),
        ))
        val fb = Renderer.render(bothSky, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(17, fb[160, 35],
            "sky-to-sky upper strip must show sky, not the upper texture")
        // Control: west ceiling solid -> upper texture still drawn.
        val fbControl = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(70, fbControl[160, 35],
            "upper texture still drawn under a solid ceiling")
    }

    @Test
    fun `lower strip between two sky floors shows sky not wall texture`() {
        // step(): west floor 0, east floor 32, divider lower WALLTEX,
        // no masked middle. Lower strip spans y 111..150 at center.
        // WALLTEX at y=130 is palette 30: height 17, 15 rows below the
        // higher floor the texture hangs from. Sky at (160,130) is 1
        // (R72 horizon-anchored v wraps: v=130 mod 128=2, pixel
        // (0 + 2/2); was 41 under the y*128/200 stretch).
        val (map, gfx) = load(SyntheticMapWad.step(
            middleTexture = "-", eastCeiling = 128, eastCeilFlat = "CEIL1"))
        val bothSky = withSectors(map, listOf(
            map.sectors[0].copy(floorFlat = "F_SKY1"),
            map.sectors[1].copy(floorFlat = "F_SKY1"),
        ))
        val fb = Renderer.render(bothSky, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(1, fb[160, 130],
            "sky-to-sky lower strip must show sky, not the lower texture")
        // Control: solid floors -> lower texture still drawn.
        val fbControl = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(30, fbControl[160, 130],
            "lower texture still drawn over solid floors")
    }

    @Test
    fun `idle barrel cycles A-B only, never explosion frames C-D`() {
        // BAR1 idle is A-B; C/D are the explosion sequence. The old
        // uniform A-D decor cycle flashed explosion frames on every
        // idle barrel for half of each 32-tic cycle. Fixture colors:
        // A=80 B=81 C=82 D=83, barrel center pixel (160,160).
        val (map, gfx) = load(SyntheticMapWad.room())
        val barrel = withThings(map, map.things + Thing(64, 0, 0, 2035, 7))
        assertEquals(80, Renderer.render(barrel, gfx, Camera(0.0, 0.0, 0.0), tic = 0)[160, 160])
        assertEquals(81, Renderer.render(barrel, gfx, Camera(0.0, 0.0, 0.0), tic = 8)[160, 160])
        assertEquals(80, Renderer.render(barrel, gfx, Camera(0.0, 0.0, 0.0), tic = 16)[160, 160],
            "tic 16 must wrap to idle A, not explosion C")
        assertEquals(81, Renderer.render(barrel, gfx, Camera(0.0, 0.0, 0.0), tic = 24)[160, 160],
            "tic 24 must show idle B, not explosion D")
        // Control: BON1 really is a 4-frame cycle (A=92..D=95).
        val bonus = withThings(map, map.things + Thing(64, 0, 0, 2014, 7))
        assertEquals(94, Renderer.render(bonus, gfx, Camera(0.0, 0.0, 0.0), tic = 16)[160, 180],
            "BON1 frame C at tic 16 (4-frame cycle unchanged)")
        assertEquals(95, Renderer.render(bonus, gfx, Camera(0.0, 0.0, 0.0), tic = 24)[160, 180],
            "BON1 frame D at tic 24 (4-frame cycle unchanged)")
    }
}
