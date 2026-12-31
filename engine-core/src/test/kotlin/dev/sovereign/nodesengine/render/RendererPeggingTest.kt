package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Where a wall picture hangs (documented texture alignment rules):
 * a one-sided wall hangs from the ceiling, or stands on the floor when
 * lower-unpegged; an upper texture stands on the lower ceiling, or
 * hangs from the higher one when upper-unpegged; a lower texture hangs
 * from the higher floor, or runs on from the ceiling when
 * lower-unpegged. WALLTEX is 64 rows high and row n has colour 2 * n,
 * so a pixel tells which row was drawn.
 */
class RendererPeggingTest {
    private val upperUnpegged = 0x0008
    private val lowerUnpegged = 0x0010

    private fun load(bytes: ByteArray): Pair<Graphics, MapData> {
        val wad = (WadParser.parse(bytes) as WadResult.Ok).wad
        return Graphics(wad) to (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
    }

    /** The wall at x = 128 seen from the origin: 160 / 128 pixels a unit, eye at 41. */
    private fun row(scene: Pair<Graphics, MapData>, z: Int): Int {
        val y = Math.round(100 - (z - 41) * 1.25).toInt()
        return Renderer.render(scene.second, scene.first, Camera(0.0, 0.0, 0.0))[160, y] / 2
    }

    private fun check(expected: Int, scene: Pair<Graphics, MapData>, z: Int, what: String) {
        val got = row(scene, z)
        val off = Math.floorMod(got - expected + 32, 64) - 32
        assertTrue(off in -1..1, "$what: row $got at height $z, expected $expected")
    }

    /** Line 0 is the divider; its west side is sidedef 0. */
    private fun divider(
        bytes: ByteArray, flags: Int = 0, upper: String = "-", lower: String = "-",
        behind: Int = 1, floor: Int = 0, ceiling: Int = 128,
    ): Pair<Graphics, MapData> {
        val (gfx, map) = load(bytes)
        return gfx to MapData(
            name = map.name, things = map.things, vertexes = map.vertexes, segs = map.segs,
            subsectors = map.subsectors, nodes = map.nodes, rejectSize = map.rejectSize,
            blockmap = map.blockmap, reject = map.reject,
            linedefs = map.linedefs.mapIndexed { i, l -> if (i == 0) l.copy(flags = l.flags or flags) else l },
            sidedefs = map.sidedefs.mapIndexed { i, s ->
                if (i == 0) s.copy(upperTexture = upper, lowerTexture = lower, middleTexture = "-") else s
            },
            sectors = map.sectors.mapIndexed { i, s ->
                if (i == behind) s.copy(floorHeight = floor, ceilingHeight = ceiling, ceilingFlat = "CEIL1") else s
            },
        )
    }

    @Test
    fun `one-sided wall hangs from the ceiling or stands on the floor`() {
        check(96 - 90, load(SyntheticMapWad.room(ceiling = 96)), 90, "pegged")
        check(64 - 10, load(SyntheticMapWad.room(ceiling = 96, eastFlags = lowerUnpegged)), 10, "lower unpegged")
        check(64 - 40, load(SyntheticMapWad.room(ceiling = 112, eastFlags = lowerUnpegged)), 40, "lower unpegged, 112 high")
    }

    @Test
    fun `upper texture stands on the lower ceiling unless unpegged`() {
        val step = SyntheticMapWad.step()
        check(64 - (100 - 80), divider(step, upper = "WALLTEX", ceiling = 80), 100, "pegged")
        check(128 - 100, divider(step, upperUnpegged, upper = "WALLTEX", ceiling = 80), 100, "upper unpegged")
    }

    @Test
    fun `lower texture hangs from the higher floor unless unpegged`() {
        val step = SyntheticMapWad.step()
        check(48 - 20, divider(step, lower = "WALLTEX", floor = 48), 20, "pegged")
        check((128 - 20) % 64, divider(step, lowerUnpegged, lower = "WALLTEX", floor = 48), 20, "lower unpegged")
    }

    @Test
    fun `a door carries its picture up`() {
        val rooms = SyntheticMapWad.threeRoom()
        check(Math.floorMod(64 - 100, 64), divider(rooms, upper = "WALLTEX", ceiling = 0), 100, "shut")
        check(64 - (100 - 40), divider(rooms, upper = "WALLTEX", ceiling = 40), 100, "open by 40")
    }

    @Test
    fun `a floor raised to the ceiling shows its lower texture`() {
        val rooms = SyntheticMapWad.threeRoom()
        check(128 - 100, divider(rooms, lower = "WALLTEX", floor = 128, ceiling = 128), 100, "raised lift")
    }
}
