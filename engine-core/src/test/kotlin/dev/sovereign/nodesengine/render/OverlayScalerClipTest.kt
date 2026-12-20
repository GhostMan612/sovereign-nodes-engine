package dev.sovereign.nodesengine.render

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/**
 * R28 lane03 renderer audit: OverlayScaler must clip to the
 * destination instead of writing out of bounds. Reachable in the
 * host: NATIVE widescreen on a surface narrower than 8:5 (4:3
 * tablet, split-screen, portrait) makes the height-scaled status
 * bar wider than the frame, so `left` goes negative — the message
 * strip then indexes before the pixel array (crash) and the bar
 * wraps into the row above (corruption). Clipping must preserve
 * the exact sampling of the unclipped path where it was in bounds.
 */
class OverlayScalerClipTest {

    private fun patternedSrc(): FrameBuffer {
        val src = FrameBuffer(320, 200)
        for (y in 0 until 200) for (x in 0 until 320) {
            src.pixels[y * 320 + x] = ((x * 7 + y * 13) % 251 + 1).toByte()
        }
        return src
    }

    @Test fun anchorStatusBarClipsWhenBarWiderThanFrame() {
        val src = patternedSrc()
        // 4:3-ish frame: scale = 768/200 = 3.84, barW = 1229 > 1024.
        val dst = FrameBuffer(1024, 768)
        OverlayScaler.anchorStatusBar(src, dst) // must not throw
        // Bar bottom row is written across the full frame width.
        val bottomRow = (768 - 1) * 1024
        assertTrue((0 until 1024).any { dst.pixels[bottomRow + it].toInt() != 0 })
        // Rows above the message strip and bar stay untouched:
        // bar top = 768 - round(32*3.84)=645, message strip < 62.
        for (y in 62 until 645) {
            assertTrue(
                (0 until 1024).all { dst.pixels[y * 1024 + it].toInt() == 0 },
                "row $y corrupted by wrapped bar write")
        }
    }

    @Test fun anchorStatusBarClipsPortraitFrame() {
        val src = patternedSrc()
        val dst = FrameBuffer(680, 1512) // NATIVE-capped portrait surface
        OverlayScaler.anchorStatusBar(src, dst) // must not throw
        assertTrue(dst.pixels.any { it.toInt() != 0 })
    }

    @Test fun anchorStatusBarInBoundsSamplingUnchanged() {
        // 960x600: barW == frame width exactly (the common path).
        // Expected values recomputed from the documented mapping.
        val src = patternedSrc()
        val dst = FrameBuffer(960, 600)
        OverlayScaler.anchorStatusBar(src, dst)
        val scale = 600.0 / 200
        val barH = ((200 - 168) * scale).toInt() // 96, exact
        val barW = (320 * scale).toInt() // 960, exact
        for (dy in listOf(0, 1, barH / 2, barH - 1)) {
            val sy = 168 + dy * (200 - 168) / barH
            for (dx in listOf(0, 1, barW / 2, barW - 1)) {
                val sx = dx * 320 / barW
                assertEquals(
                    src.pixels[sy * 320 + sx], dst.pixels[(600 - barH + dy) * 960 + dx],
                    "bar pixel dx=$dx dy=$dy")
            }
        }
    }

    @Test fun scaleIntoClipsPartiallyOffscreenRect() {
        val src = patternedSrc()
        val dst = FrameBuffer(100, 80)
        // Rect hangs off every edge.
        OverlayScaler.scaleInto(src, dst, PresentationRect(-20, -10, 140, 100))
        assertTrue(dst.pixels.any { it.toInt() != 0 })
        // Fully offscreen rect is a no-op, not a crash.
        val dst2 = FrameBuffer(100, 80)
        OverlayScaler.scaleInto(src, dst2, PresentationRect(500, 500, 140, 100))
        assertTrue(dst2.pixels.all { it.toInt() == 0 })
        OverlayScaler.scaleInto(src, dst2, PresentationRect(-500, -500, 140, 100))
        assertTrue(dst2.pixels.all { it.toInt() == 0 })
    }

    @Test fun scaleIntoInBoundsSamplingUnchanged() {
        val src = patternedSrc()
        val dst = FrameBuffer(640, 400)
        OverlayScaler.scaleInto(src, dst, PresentationRect(0, 0, 640, 400))
        for (dy in listOf(0, 1, 199, 399)) for (dx in listOf(0, 1, 319, 639)) {
            assertEquals(
                src.pixels[(dy * 200 / 400) * 320 + dx * 320 / 640],
                dst.pixels[dy * 640 + dx], "dx=$dx dy=$dy")
        }
    }
}
