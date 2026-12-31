package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RendererTest {
    private fun render(wadBytes: ByteArray, camera: Camera = Camera(0.0, 0.0, 0.0)): FrameBuffer {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Renderer.render(map, Graphics(wad), camera)
    }

    @Test
    fun `room renders wall floor ceiling at known pixels`() {
        val fb = render(SyntheticMapWad.room())
        // East wall center: gradient texture row 23 (v=87 mod 64) -> pixel 46.
        assertEquals(46, fb[160, 100], "east wall center")
        // Floor bottom-center: checker flat value 40, unshaded at light 255.
        assertEquals(40, fb[160, 199], "floor")
        // East wall fills top-center (its top edge is offscreen); the
        // gradient row there is 14. Ceiling flat 60 appears in corridor.
        assertEquals(14, fb[160, 0], "wall top")
        val corridor = render(SyntheticMapWad.corridor())
        assertTrue((0 until 320).any { x -> (0 until 60).any { y -> corridor[x, y] == 60 } },
            "ceiling flat present in corridor")
    }

    @Test
    fun `reused framebuffer is cleared and identical`() {
        val wad = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val gfx = Graphics(wad)
        val first = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        val hash = first.sha256()
        first.pixels.fill(0x7F) // stale garbage must not survive reuse
        val second = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0), reuse = first)
        assertTrue(second === first)
        assertEquals(hash, second.sha256())
        // Wrong-size reuse falls back to a fresh buffer.
        val other = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0),
            viewport = Viewport(640, 400), reuse = first)
        assertEquals(640, other.width)
    }

    @Test
    fun `room golden frame hash`() {
        assertEquals(GOLDEN_ROOM, render(SyntheticMapWad.room()).sha256())
    }

    @Test
    fun `corridor golden frame hash`() {
        assertEquals(GOLDEN_CORRIDOR, render(SyntheticMapWad.corridor()).sha256())
    }

    @Test
    fun `step masked sky sprite golden frame hash`() {
        val fb = render(SyntheticMapWad.step())
        assertEquals(GOLDEN_STEP, fb.sha256())
        // Imp sprite (solid 90) visible through divider opening at center.
        assertTrue(
            (140..180).any { x -> (70..130).any { y -> fb[x, y] == 90 } },
            "sprite pixels present",
        )
        // Masked mid-texture band value 120 present somewhere near divider.
        assertTrue(
            (0 until 320).any { x -> (0 until 200).any { y -> fb[x, y] == 120 } },
            "masked texture pixels present",
        )
    }

    @Test
    fun `doorway opening with no middle texture is see-through`() {
        // Regression (UD01 start doorway, Glenn 16 Dec): a two-sided
        // opening authored middle="-" must show the room beyond, not a
        // wall. East ceiling lower than west also exercises the upper
        // strip: upper="-" draws nothing (no checker), sprite visible.
        val fb = render(
            SyntheticMapWad.step(middleTexture = "-", eastCeiling = 96, eastCeilFlat = "CEIL1")
        )
        assertTrue(
            (140..180).any { x -> (70..130).any { y -> fb[x, y] == 90 } },
            "sprite visible through doorway opening",
        )
        assertTrue(
            (0 until 320).none { x -> (0 until 200).any { y -> fb[x, y] == 0xF8 } },
            "no missing-texture checker for '-' upper strip",
        )
    }

    @Test
    fun `lower unpegged changes wall texture anchoring`() {
        val pegged = render(SyntheticMapWad.room(ceiling = 96))
        val unpegged = render(SyntheticMapWad.room(ceiling = 96, eastFlags = 0x0010))
        assertNotEquals(pegged[160, 100], unpegged[160, 100])
        assertNotEquals(pegged.sha256(), unpegged.sha256())
    }

    @Test
    fun `rendering is deterministic`() {
        assertEquals(
            render(SyntheticMapWad.step()).sha256(),
            render(SyntheticMapWad.step()).sha256(),
        )
    }

    @Test
    fun `camera facing west sees west wall`() {
        val fb = render(SyntheticMapWad.room(), Camera(0.0, 0.0, 180.0))
        assertEquals(46, fb[160, 100])
    }

    companion object {
        // Golden hashes recorded from the first verified run; pixel-level
        // assertions above pin the semantics the hashes summarize.
        const val GOLDEN_ROOM = "8115ebec963aca20943c81b4cd9d95280e0f2720e1ad0aa0f4680e039c22c4b5"
        const val GOLDEN_CORRIDOR = "b1badde55a9706735ddb918db4778004cb6a4c59b3bb13998f97d54906ec29af"
        // Lane07: re-recorded. Old hash pinned a checker sky: sky selection
        // checked lump presence, but SKY1 is a TEXTURE1 definition, so
        // the default sky never resolved. Now the real SKY1 renders.
        // Lane05 r7: re-recorded again. Old hash pinned masked
        // midtexture vertical tiling (64u MASKTEX repeated in the
        // 96u opening); masked now draws once, remainder see-through
        // (RendererMaskedMidtextureTest pins the pixels).
        // Re-recorded: the step's lower texture now hangs from the
        // higher floor (RendererPeggingTest pins the rows).
        // Re-recorded 28 Dec 2026: sky angle sign corrected (world-locked,
        // was mirrored) + horizon anchor v=100
        // (RendererSkyDirectionTest pins the columns/rows).
        const val GOLDEN_STEP = "98b6f725f64e7ab37afbbb13edf3ae77fecdba4c52bddd2387b314fe78cc8863"
    }
}

