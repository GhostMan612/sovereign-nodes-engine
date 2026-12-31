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

/**
 * Lane05 (Round7 renderer audit): masked midtexture on a two-sided
 * opening draws ONCE, never tiles vertically. step() fixture:
 * opening floor 32 / ceiling 128 (96u), MASKTEX 64u opaque bands
 * (value 120), imp (value 90) east of the divider. Camera origin
 * facing east; divider depth 128, scale 1.25, eye 41, horizon 100.
 * Center column x=160 hits an opaque masked band (u=128, texX=0).
 *
 * Pegged (default): band top-anchored to ceiling (z128..64,
 * screen y -9..70); z64..32 remainder is see-through, so the imp
 * shows at y=90 where vertical tiling used to repeat the band.
 * Lower-unpegged (0x0010): band bottom-anchored to opening floor
 * (z32..96, screen y 31..110); z96..128 above it is see-through
 * (sky), so y=10 is not masked and y=90 is.
 */
class RendererMaskedMidtextureTest {
    private fun render(dividerFlags: Int): FrameBuffer {
        val wad = (WadParser.parse(
            SyntheticMapWad.step(dividerFlags = dividerFlags)) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Renderer.render(map, Graphics(wad), Camera(0.0, 0.0, 0.0))
    }

    @Test
    fun `pegged masked midtexture draws once and remainder is see-through`() {
        val fb = render(0)
        assertEquals(120, fb[160, 50], "masked band inside its 64u span")
        assertEquals(90, fb[160, 90],
            "below the band the imp shows through; tiling repeated 120 here")
    }

    @Test
    fun `lower unpegged masked midtexture sits on opening floor`() {
        val fb = render(0x0010)
        assertEquals(120, fb[160, 50], "masked band inside its 64u span")
        assertEquals(120, fb[160, 90],
            "band bottom-anchored to floor covers y=90")
        assertNotEquals(120, fb[160, 10],
            "above the floor-anchored band is see-through sky, not masked")
    }

    @Test
    fun `pegged and lower unpegged frames differ`() {
        val pegged = render(0)
        val unpegged = render(0x0010)
        assertNotEquals(pegged.sha256(), unpegged.sha256())
        // Both bands are 64u; pegged top is clipped offscreen
        // (span y -9..70) so fewer masked pixels are visible than
        // the fully on-screen floor-anchored band (y 31..110).
        fun masked(fb: FrameBuffer) = fb.pixels.count { (it.toInt() and 0xFF) == 120 }
        assertTrue(masked(unpegged) > masked(pegged),
            "unpegged=${masked(unpegged)} pegged=${masked(pegged)}")
    }
}
