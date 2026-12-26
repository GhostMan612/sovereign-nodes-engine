package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/**
 * M8-7 renderer: transfer floor/ceiling light and floor/ceiling
 * scroll offsets (set on the simulator render copy) change the
 * frame; defaults keep the M1 golden hash bit-identical.
 */
class Mbf21RenderTest {
    private fun map(): dev.sovereign.nodesengine.wad.MapData {
        val wad = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        return (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
    }

    private fun graphics(): Graphics {
        val wad = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        // Synthetic COLORMAP is identity; darken rows so light levels
        // are observable in the frame.
        val lumps = wad.lumps.map { lump ->
            if (lump.name == "COLORMAP") lump.copy(data = ByteArray(34 * 256) { i ->
                maxOf(0, (i % 256) - (i / 256) * 4).toByte()
            }) else lump
        }
        return Graphics(dev.sovereign.nodesengine.wad.WadFile(wad.kind, lumps))
    }

    @Test
    fun `transfer light and scroll change frame defaults unchanged`() {
        val base = Renderer.render(map(), graphics(), Camera(0.0, 0.0, 0.0))
        val m = map()
        fun withSectors(f: (dev.sovereign.nodesengine.wad.Sector) ->
            dev.sovereign.nodesengine.wad.Sector) =
            dev.sovereign.nodesengine.wad.MapData(
                m.name, m.things, m.linedefs, m.sidedefs, m.vertexes,
                m.segs, m.subsectors, m.nodes, m.sectors.map(f),
                m.rejectSize, m.blockmap, m.reject)
        val darkFloor = withSectors { it.copy(floorLight = 32) }
        assertNotEquals(base.sha256(),
            Renderer.render(darkFloor, graphics(), Camera(0.0, 0.0, 0.0)).sha256(),
            "transfer floor light darkens floor")
        val scrolled = withSectors {
            it.copy(scrollFloorX = 13.0, scrollCeilY = 7.0)
        }
        assertNotEquals(base.sha256(),
            Renderer.render(scrolled, graphics(), Camera(0.0, 0.0, 0.0)).sha256(),
            "scroll offsets shift flats")
        // Defaults: identical to base (golden hash covered in RendererTest).
        val defaults = withSectors { it.copy() }
        assertEquals(base.sha256(),
            Renderer.render(defaults, graphics(), Camera(0.0, 0.0, 0.0)).sha256())
    }
}
