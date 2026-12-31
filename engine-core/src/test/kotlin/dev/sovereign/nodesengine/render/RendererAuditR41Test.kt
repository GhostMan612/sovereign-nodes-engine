package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.core.SkyDef
import dev.sovereign.nodesengine.core.SkyDefs
import dev.sovereign.nodesengine.core.SkyFlatMapping
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * R41 renderer audit: spectre fuzz, fake contrast, fire-sky cache
 * hardening. Synthetic only, no payload. SARGA0 stand-in is solid
 * palette 96 (SyntheticMapWad); identity colormaps unless shadeShift.
 */
class RendererAuditR41Test {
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
    fun `spectre fuzzes background, demon draws solid`() {
        val (map, gfx) = load(SyntheticMapWad.room())
        val empty = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        val demon = Renderer.render(
            withThings(map, map.things + Thing(64, 0, 180, 3002, 7)),
            gfx, Camera(0.0, 0.0, 0.0),
        )
        val spectreMap = withThings(map, map.things + Thing(64, 0, 180, 58, 7))
        val spectre = Renderer.render(spectreMap, gfx, Camera(0.0, 0.0, 0.0), tic = 0)
        // Demon: solid sprite color appears well beyond background.
        assertTrue(count(demon, 96) > count(empty, 96) + 500,
            "demon solid: ${count(demon, 96)} vs bg ${count(empty, 96)}")
        // Spectre: no sprite texels at all — 96 count is background-only
        // (fuzz displaces background; identity colormap keeps values,
        // displacement over the wall gradient still changes the frame).
        // Displacement can duplicate a few background 96s; a solid
        // sprite would add hundreds. Bound it near background.
        assertTrue(count(spectre, 96) < count(empty, 96) + 50,
            "spectre must not draw sprite texels: ${count(spectre, 96)} vs bg ${count(empty, 96)}")
        assertNotEquals(empty.sha256(), spectre.sha256(), "fuzz shimmer visible")
        assertNotEquals(demon.sha256(), spectre.sha256(), "spectre is not a demon")
        // Deterministic per tic; shimmer animates across tics.
        val again = Renderer.render(spectreMap, gfx, Camera(0.0, 0.0, 0.0), tic = 0)
        assertEquals(spectre.sha256(), again.sha256(), "same tic, same fuzz")
        val later = Renderer.render(spectreMap, gfx, Camera(0.0, 0.0, 0.0), tic = 7)
        assertNotEquals(spectre.sha256(), later.sha256(), "fuzz animates with tic")
    }

    @Test
    fun `fake contrast darkens north-south walls, brightens east-west`() {
        // shadeShift colormaps: shade s adds s to the palette index,
        // so center-pixel difference == shade-step difference. Room
        // is square, wall texture is a pure row gradient, camera at
        // center: east view (vertical linedef, constant x) and north
        // view (horizontal linedef, constant y) hit the same texel
        // at the same depth — only fake contrast can differ.
        val (map, gfx) = load(SyntheticMapWad.room(light = 160, shadeShift = true))
        val east = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        val north = Renderer.render(map, gfx, Camera(0.0, 0.0, 90.0))
        // Light 160: base shade 5; vertical 144 -> 6 (darker),
        // horizontal 176 -> 4 (brighter). Difference exactly 2.
        assertEquals(2, east[160, 100] - north[160, 100],
            "east ${east[160, 100]} vs north ${north[160, 100]}")
    }

    private fun fireDefs(name: String, palette: List<Int>, updateTics: Int = 1) = SkyDefs(
        skies = listOf(SkyDef(type = 1, name = name, firePalette = palette, fireUpdateTics = updateTics)),
        flatMappings = listOf(SkyFlatMapping("F_SKY1", name)),
    )

    @Test
    fun `fire sky cache - palette hash collision does not share a fire`() {
        val (map, gfx) = load(SyntheticMapWad.step())
        // [10,41] and [11,10] have identical List.hashCode (1312):
        // the old hashCode key served palette A's fire for B.
        assertEquals(listOf(10, 41).hashCode(), listOf(11, 10).hashCode())
        Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41COLLIDE", listOf(10, 41)), tic = 0)
        val afterA = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41COLLIDE", listOf(11, 10)), tic = 0)
        val freshB = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41COLLIDE-FRESH", listOf(11, 10)), tic = 0)
        assertEquals(freshB.sha256(), afterA.sha256(), "palette B gets its own fire")
    }

    @Test
    fun `fire sky cache - backwards tic re-primes, zero update tics cannot crash`() {
        val (map, gfx) = load(SyntheticMapWad.step())
        val palette = listOf(20, 30, 40, 50)
        Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41RESET", palette), tic = 500)
        val reset = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41RESET", palette), tic = 0)
        val fresh = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41RESET-FRESH", palette), tic = 0)
        assertEquals(fresh.sha256(), reset.sha256(), "tic reset re-primes the fire")
        // Directly-constructed SkyDef bypassing the parser guard.
        val zero = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41ZERO", palette, updateTics = 0), tic = 10)
        assertTrue(zero.pixels.any { it.toInt() != 0 }, "zero update tics renders, no crash")
        // Out-of-range palette indices coerced, never reach framebuffer raw.
        val wild = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41WILD", listOf(-5, 300, 999)), tic = 0)
        assertTrue(wild.pixels.isNotEmpty(), "wild palette renders coerced")
    }

    @Test
    fun `fire sky cache is bounded`() {
        val (map, gfx) = load(SyntheticMapWad.step())
        repeat(20) { i ->
            Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), fireDefs("R41BOUND$i", listOf(60, 70, 80)), tic = 0)
        }
        assertTrue(Renderer.fireSkyCacheSize() <= 8,
            "cache bounded: ${Renderer.fireSkyCacheSize()}")
    }
}
