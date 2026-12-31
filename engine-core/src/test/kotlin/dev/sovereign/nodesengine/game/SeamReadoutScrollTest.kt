package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.FrameBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * R37 lane02: scrollable seam readout. Glenn device
 * screenshots, 21 Dec 2026: the VOID AIRLOCK / NOT GRAFTED
 * readout covered title/pause; Glenn verbatim: "Readout
 * should be scrollable. But it's fine as it is, just needs
 * to be scrollable." These tests pin the scroll bounds and
 * clamping, verbatim content preservation (every line
 * reachable, in order, unaltered -- nothing shortened or
 * removed), the drag accumulator, the framebuffer strip
 * window + scrollbar, and the Android wiring (source scan,
 * same pattern as SeamStatusSurfaceTest -- Android compile
 * is CI). Synthetic lines only; no WAD payload.
 */
class SeamReadoutScrollTest {

    /** Detail-line-shaped fixture: summary + DENY reasons. */
    private fun lines(count: Int): List<String> =
        (0 until count).map { i ->
            if (i == 0) {
                "SEAM OP1-E1M1-E1M3: VOID AIRLOCK SEAMS=2 NOT GRAFTED"
            } else {
                "  DENY REASON LINE $i OF THE READOUT"
            }
        }

    @Test
    fun `empty and fitting readouts never scroll`() {
        val scroll = SeamReadoutScroll()
        assertEquals(0, scroll.maxOffset(0))
        assertEquals(0, scroll.scrollBy(10, 0))
        assertEquals(emptyList<String>(), scroll.window(emptyList()))
        assertNull(scroll.indicator(0))
        assertFalse(scroll.canScrollDown(0))

        val fitting = lines(SeamReadoutScroll.VIEWPORT_LINES)
        assertFalse(scroll.isScrollable(fitting.size))
        assertEquals(0, scroll.scrollBy(3, fitting.size))
        assertEquals(0, scroll.pageBy(1, fitting.size))
        assertEquals(fitting, scroll.window(fitting))
        assertNull(scroll.indicator(fitting.size))
        assertFalse(scroll.canScrollUp())
        assertFalse(scroll.canScrollDown(fitting.size))
    }

    @Test
    fun `offset clamps at both ends and never wraps`() {
        val total = 23
        val scroll = SeamReadoutScroll()
        val max = total - SeamReadoutScroll.VIEWPORT_LINES
        assertEquals(max, scroll.maxOffset(total))
        assertEquals(1, scroll.scrollBy(1, total))
        assertEquals(max, scroll.scrollBy(1_000, total))
        assertEquals(max, scroll.scrollBy(1, total))
        assertTrue(scroll.canScrollUp())
        assertFalse(scroll.canScrollDown(total))
        assertEquals(0, scroll.scrollBy(-1_000, total))
        assertEquals(0, scroll.scrollBy(-1, total))
        assertFalse(scroll.canScrollUp())
        assertTrue(scroll.canScrollDown(total))
        // Extreme deltas clamp instead of overflowing.
        assertEquals(max, scroll.scrollBy(Int.MAX_VALUE, total))
        assertEquals(0, scroll.scrollBy(Int.MIN_VALUE, total))
        assertEquals(max, scroll.pageBy(Int.MAX_VALUE, total))
        assertEquals(0, scroll.pageBy(Int.MIN_VALUE, total))
    }

    @Test
    fun `paging moves by whole viewports clamped to last window`() {
        val total = 23
        val scroll = SeamReadoutScroll()
        val vp = SeamReadoutScroll.VIEWPORT_LINES
        assertEquals(vp, scroll.pageBy(1, total))
        assertEquals(2 * vp, scroll.pageBy(1, total))
        assertEquals(3 * vp, scroll.pageBy(1, total))
        // Next page would pass the end: lands on last window.
        assertEquals(total - vp, scroll.pageBy(1, total))
        assertEquals(total - 2 * vp, scroll.pageBy(-1, total))
        scroll.reset()
        assertEquals(0, scroll.offset)
    }

    @Test
    fun `shrinking content re-clamps a scrolled offset`() {
        val scroll = SeamReadoutScroll()
        scroll.scrollBy(100, 23)
        assertEquals(18, scroll.offset)
        // Content shrinks (cluster prepared grafted): the view
        // re-clamps instead of stranding past the end.
        assertEquals(2, scroll.clamp(7))
        assertEquals(lines(7).drop(2), scroll.window(lines(7)))
        assertEquals(0, scroll.clamp(1))
        assertEquals(lines(1), scroll.window(lines(1)))
    }

    @Test
    fun `every line preserved verbatim in order across windows`() {
        val input = lines(23)
        val scroll = SeamReadoutScroll()
        // Stepping one line at a time from top to bottom, the
        // union of windows is the input verbatim, in order:
        // nothing shortened, summarised, reordered, or dropped.
        val seen = mutableListOf<String>()
        while (true) {
            val window = scroll.window(input)
            assertTrue(window.size <= SeamReadoutScroll.VIEWPORT_LINES)
            assertEquals(
                input.subList(
                    scroll.offset, scroll.offset + window.size,
                ),
                window,
            )
            for (line in window) {
                if (line !in seen) seen += line
            }
            if (!scroll.canScrollDown(input.size)) break
            scroll.scrollBy(1, input.size)
        }
        assertEquals(input, seen)
        // Last window ends exactly at the last line.
        assertEquals(input.last(), scroll.window(input).last())
        // And scrolling back to the top restores the summary.
        scroll.scrollBy(-100, input.size)
        assertEquals(input.first(), scroll.window(input).first())
    }

    @Test
    fun `indicator names visible range only when scrollable`() {
        val scroll = SeamReadoutScroll()
        assertEquals("1-5/23", scroll.indicator(23))
        scroll.scrollBy(5, 23)
        assertEquals("6-10/23", scroll.indicator(23))
        scroll.scrollBy(100, 23)
        assertEquals("19-23/23", scroll.indicator(23))
        // Pure form clamps a mirrored offset, never trusts it.
        assertEquals(
            "19-23/23",
            SeamReadoutScroll.indicatorText(999, 23),
        )
        assertEquals(
            "1-5/23",
            SeamReadoutScroll.indicatorText(-4, 23),
        )
        assertNull(SeamReadoutScroll.indicatorText(0, 5))
        assertNull(SeamReadoutScroll.indicatorText(0, 0))
    }

    @Test
    fun `drag accumulator carries remainder and reverses cleanly`() {
        val drag = SeamReadoutDrag(lineHeightPx = 40f)
        // Sub-line drags accumulate instead of being lost.
        assertEquals(0, drag.onDrag(-15f))
        assertEquals(0, drag.onDrag(-15f))
        assertEquals(1, drag.onDrag(-15f)) // 45px up = 1 line
        // Remainder carries: 5px left, 35px more completes one.
        assertEquals(1, drag.onDrag(-35f))
        // Dragging down reveals earlier lines.
        assertEquals(-1, drag.onDrag(40f))
        assertEquals(-2, drag.onDrag(85f))
        // Reversal does not jump: 5px remainder was carried.
        assertEquals(0, drag.onDrag(-30f))
        assertEquals(1, drag.onDrag(-20f))
        // Reset drops the remainder at drag end.
        drag.reset()
        assertEquals(0, drag.onDrag(-39f))
        assertEquals(1, drag.onDrag(-1f))
    }

    @Test
    fun `strip renders scrolled window verbatim with scrollbar`() {
        val input = lines(12)
        fun strip(offset: Int, maxLines: Int = 3, topY: Int = 178) =
            FrameBuffer().also {
                Screens.drawSeamStatus(
                    it, input,
                    maxLines = maxLines, topY = topY,
                    scrollOffset = offset,
                )
            }
        // Different offsets render different windows.
        assertFalse(strip(0).sha256() == strip(1).sha256())
        // Out-of-range offsets clamp to the end windows.
        assertEquals(strip(0).sha256(), strip(-50).sha256())
        assertEquals(strip(9).sha256(), strip(999).sha256())
        // Window text (x < 313, clear of the scrollbar) is the
        // verbatim sublist starting at the offset.
        val scrolled = strip(4)
        val expected = FrameBuffer().also {
            Screens.drawSeamStatus(it, input.drop(4), maxLines = 3)
        }
        for (y in 0 until 200) for (x in 0 until 313) {
            assertEquals(
                expected[x, y], scrolled[x, y],
                "window pixel mismatch at $x,$y",
            )
        }
        // Scrollbar lives inside the strip band at x=315..316
        // and its thumb moves down as the offset grows.
        fun thumbTop(fb: FrameBuffer): Int {
            var top = Int.MAX_VALUE
            for (y in 0 until fb.height) {
                for (x in 315..316) {
                    if (fb[x, y] == Hud.YELLOW && y < top) top = y
                }
            }
            return top
        }
        assertTrue(thumbTop(strip(0)) in 178 until 200)
        assertTrue(thumbTop(strip(9)) > thumbTop(strip(0)))
        // Nothing drawn above the strip band at any offset.
        for (offset in listOf(0, 4, 9)) {
            val fb = strip(offset)
            for (y in 0 until 178) for (x in 0 until fb.width) {
                assertEquals(0, fb[x, y], "pixel above strip $x,$y")
            }
        }
        // Pause geometry: taller window, same offset contract.
        assertFalse(
            strip(0, maxLines = 9, topY = 134).sha256() ==
                strip(3, maxLines = 9, topY = 134).sha256(),
        )
        assertEquals(
            strip(3, maxLines = 9, topY = 134).sha256(),
            strip(999, maxLines = 9, topY = 134).sha256(),
        )
    }

    @Test
    fun `no scrollbar when readout fits the strip`() {
        val fb = FrameBuffer().also {
            Screens.drawSeamStatus(it, lines(3), maxLines = 3)
        }
        for (y in 0 until fb.height) for (x in 313 until fb.width) {
            assertEquals(0, fb[x, y], "scrollbar pixel at $x,$y")
        }
    }

    @Test
    fun `android wiring scrolls one shared offset by touch keys pad`() {
        val root = repoRoot()
        val host = File(
            root,
            "app-android/android/src/main/kotlin/" +
                "dev/sovereign/nodesengine/app/EngineHost.kt",
        ).readText()
        val main = File(
            root,
            "app-android/android/src/main/kotlin/" +
                "dev/sovereign/nodesengine/app/MainActivity.kt",
        ).readText()
        // One shared offset on the host; menu + pause strips
        // render it, clamped against the current lines.
        assertTrue("val seamReadout = SeamReadoutScroll()" in host)
        assertTrue("fun scrollSeamReadout" in host)
        assertTrue("fun pageSeamReadout" in host)
        assertEquals(
            2,
            host.split("scrollOffset = seamReadout.clamp(").size - 1,
        )
        // Bounded overlay window + indicator + touch drag;
        // the old unbounded joined-text overlay is gone.
        assertTrue("host.seamDetailLines" in main)
        assertTrue("SeamReadoutScroll.VIEWPORT_LINES" in main)
        assertTrue("SeamReadoutScroll.indicatorText(" in main)
        assertTrue("detectVerticalDragGestures" in main)
        assertTrue("host.scrollSeamReadout(delta)" in main)
        assertTrue("widthIn(max = 680.dp)" in main)
        assertFalse("seamDetailLines.joinToString" in main)
        // Keyboard PgUp/PgDn + gamepad L1/R1 page the readout.
        assertTrue("KEYCODE_PAGE_UP" in main)
        assertTrue("KEYCODE_PAGE_DOWN" in main)
        assertTrue("KEYCODE_BUTTON_L1" in main)
        assertTrue("KEYCODE_BUTTON_R1" in main)
        assertTrue("host.pageSeamReadout(-1)" in main)
        assertTrue("host.pageSeamReadout(1)" in main)
    }

    private fun repoRoot(): File {
        val starts = mutableListOf<File>()
        System.getProperty("sne.repoRoot")?.let { starts += File(it) }
        starts += File(System.getProperty("user.dir"))
        runCatching {
            starts += File(
                javaClass.protectionDomain.codeSource.location.toURI(),
            )
        }
        for (start in starts) {
            var dir: File? = if (start.isDirectory) start else start.parentFile
            while (dir != null) {
                if (File(dir, "engine-core").isDirectory &&
                    File(dir, "app-android").isDirectory
                ) return dir
                dir = dir.parentFile
            }
        }
        error("repo root not found from $starts")
    }
}
