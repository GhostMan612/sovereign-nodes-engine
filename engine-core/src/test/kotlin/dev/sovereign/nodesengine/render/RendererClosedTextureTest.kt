package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/**
 * Closed two-sided line texture choice. When the floor behind the
 * line is at/above the front ceiling (raised lift), the visible
 * face is the lower texture; picking middle/upper ("-" there)
 * showed the missing-texture checkerboard. Synthetic only.
 */
class RendererClosedTextureTest {
    private fun load(wadBytes: ByteArray): Pair<MapData, Graphics> {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return map to Graphics(wad)
    }

    private fun rebuild(
        map: MapData,
        sectors: List<Sector> = map.sectors,
        sidedefs: List<Sidedef> = map.sidedefs,
    ) = MapData(
        map.name, map.things, map.linedefs, sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, sectors, map.rejectSize, map.blockmap, map.reject,
    )

    /** Divider sidedefs (0=west/front, 1=east) with given textures. */
    private fun dividerSides(map: MapData, upper: String, lower: String, middle: String) =
        map.sidedefs.mapIndexed { i, s ->
            if (i < 2) s.copy(upperTexture = upper, lowerTexture = lower, middleTexture = middle) else s
        }

    @Test
    fun `raised floor behind closed line shows lower texture not checkerboard`() {
        // step(): west floor0/ceil128, divider lower WALLTEX.
        // Raise east floor to exactly the front ceiling (128), then
        // above it (160): both are the closed-by-floor case.
        // Middle/upper are "-" so the old middle/upper pick drew
        // the missing-texture checker; WALLTEX gradient at the
        // center column (160,100) is a fixed palette index.
        val (map, gfx) = load(SyntheticMapWad.step(middleTexture = "-", upperTexture = "-"))
        for (eastFloor in listOf(128, 160)) {
            val raised = rebuild(map, sectors = listOf(
                map.sectors[0],
                map.sectors[1].copy(floorHeight = eastFloor, ceilingHeight = eastFloor + 64),
            ))
            val fb = Renderer.render(raised, gfx, Camera(0.0, 0.0, 0.0))
            // The texture hangs from the higher floor, so a floor 32
            // above the front ceiling shows a row 32 further down
            // (WALLTEX: two colour steps per row).
            assertEquals(EXPECTED_WALLTEX_CENTER + 2 * (eastFloor - 128), fb[160, 100],
                "east floor $eastFloor: closed face must use lower WALLTEX")
        }
    }

    @Test
    fun `raised floor prefers lower over authored middle and upper`() {
        val (map, gfx) = load(SyntheticMapWad.step())
        val raised = rebuild(
            map,
            sectors = listOf(
                map.sectors[0],
                map.sectors[1].copy(floorHeight = 128, ceilingHeight = 192),
            ),
            sidedefs = dividerSides(map, upper = "MASKTEX", lower = "WALLTEX", middle = "MASKTEX"),
        )
        val fb = Renderer.render(raised, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(EXPECTED_WALLTEX_CENTER, fb[160, 100],
            "lower texture wins over middle/upper when floor behind >= front ceiling")
        assertNotEquals(120, fb[160, 100], "MASKTEX band color must not show")
    }

    @Test
    fun `raised floor with no lower texture falls back instead of checkerboard`() {
        val (map, gfx) = load(SyntheticMapWad.step())
        val raised = rebuild(
            map,
            sectors = listOf(
                map.sectors[0],
                map.sectors[1].copy(floorHeight = 128, ceilingHeight = 192),
            ),
            sidedefs = dividerSides(map, upper = "-", lower = "-", middle = "WALLTEX"),
        )
        val fb = Renderer.render(raised, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(EXPECTED_WALLTEX_CENTER, fb[160, 100],
            "missing lower falls back to middle, never the checker")
    }

    @Test
    fun `door closed by ceiling still shows upper texture`() {
        // Back ceiling at front floor (closed door): face is upper,
        // lower must not be picked by the raised-floor rule.
        val (map, gfx) = load(SyntheticMapWad.step())
        val shut = rebuild(
            map,
            sectors = listOf(
                map.sectors[0],
                map.sectors[1].copy(floorHeight = -128, ceilingHeight = 0),
            ),
            sidedefs = dividerSides(map, upper = "WALLTEX", lower = "MASKTEX", middle = "-"),
        )
        val fb = Renderer.render(shut, gfx, Camera(0.0, 0.0, 0.0))
        assertEquals(EXPECTED_WALLTEX_CENTER, fb[160, 100],
            "ceiling-closed door face remains the upper texture")
    }

    private companion object {
        // WALLTEX vertical gradient (pixel = row*2) sampled at the
        // divider center column; pinned by the render geometry in
        // SyntheticMapWad.step (divider depth 128, camera at origin).
        const val EXPECTED_WALLTEX_CENTER = 46
    }
}
