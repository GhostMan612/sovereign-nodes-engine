package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FrameExportTest {
    private fun graphics(): Graphics {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val wadBytes = SyntheticWad.build(lumps = listOf("PLAYPAL" to playpal))
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        return Graphics(wad)
    }

    @Test
    fun `png and ppm export are deterministic`() {
        val frame = FrameBuffer()
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            frame[x, y] = (x + y) % 256
        }
        val gfx = graphics()
        assertArrayEquals(FrameExport.toPng(frame, gfx), FrameExport.toPng(frame, gfx))
        assertArrayEquals(FrameExport.toPpm(frame, gfx), FrameExport.toPpm(frame, gfx))
        assertTrue(FrameExport.toPpm(frame, gfx).size > frame.width * frame.height * 3)
    }

    @Test
    fun `render of missing map is typed error`() {
        val wadBytes = SyntheticWad.build(lumps = listOf("PLAYPAL" to ByteArray(768)))
        val result = FrameExport.render(wadBytes, "E1M1", Camera(0.0, 0.0, 0.0), "png")
        assertTrue(result is FrameExport.Result.Err)
    }
}
