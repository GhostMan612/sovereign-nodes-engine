package dev.sovereign.nodesengine.game

/**
 * Scrollable seam readout state (Round 37, lane 02).
 *
 * Glenn device screenshots, 21 Dec 2026: the VOID AIRLOCK /
 * NOT GRAFTED readout ([SeamHost.detailLines] -- summary plus
 * every graft denial reason) rendered unbounded over the title
 * and pause screens. Glenn verbatim: "Readout should be
 * scrollable. But it's fine as it is, just needs to be
 * scrollable" -- so no line is shortened, summarised, or
 * dropped here. This class only owns the scroll offset over
 * the full, verbatim line list; each surface renders a bounded
 * window of it:
 *
 *  - the Android debug-HUD overlay shows [VIEWPORT_LINES]
 *    lines (the canonical viewport this offset clamps against)
 *    and scrolls by touch drag;
 *  - the framebuffer menu/pause strips
 *    ([Screens.drawSeamStatus]) show their own smaller/taller
 *    windows starting at the same offset, clamped so the
 *    window never runs past the last line;
 *  - keyboard PgUp/PgDn and gamepad L1/R1 page this offset
 *    through the host.
 *
 * Invariants: [offset] is always in
 * `0..maxOffset(totalLines)` after any call that knows the
 * total; scrolling past either end clamps, never wraps, and
 * never loses a line -- every line is in some window, and the
 * union of windows stepped one line at a time from top to
 * bottom is the input list verbatim, in order. Content
 * shrinking under a scrolled offset re-clamps on the next
 * [clamp]/[window] call instead of stranding the view past
 * the end. Pure integer state: no clock, no RNG, no playsim
 * or save state read or written.
 */
class SeamReadoutScroll(
    /** Lines visible in the canonical (overlay) viewport. */
    val viewportLines: Int = VIEWPORT_LINES,
) {
    init {
        require(viewportLines > 0) { "viewportLines must be > 0" }
    }

    /** First visible line index. Written on the input thread,
     *  read on the render thread, hence volatile. */
    @Volatile
    var offset: Int = 0
        private set

    /** Largest legal [offset] for [totalLines] lines: the last
     *  full window, or 0 when everything fits (or is empty). */
    fun maxOffset(totalLines: Int): Int =
        maxOf(0, totalLines - viewportLines)

    /** Re-clamp [offset] against a (possibly shrunk) total and
     *  return it. Renderers call this so a stale offset can
     *  never point past the end of the current readout. */
    fun clamp(totalLines: Int): Int {
        offset = offset.coerceIn(0, maxOffset(totalLines))
        return offset
    }

    /**
     * Scroll by [deltaLines] (positive reveals later lines),
     * clamped at both ends; returns the new [offset]. Extreme
     * deltas clamp instead of overflowing.
     */
    fun scrollBy(deltaLines: Int, totalLines: Int): Int {
        val target = offset.toLong() + deltaLines.toLong()
        offset = target.coerceIn(0L, maxOffset(totalLines).toLong())
            .toInt()
        return offset
    }

    /** Scroll by whole viewports (PgUp/PgDn, gamepad bumpers),
     *  clamped like [scrollBy]. */
    fun pageBy(pages: Int, totalLines: Int): Int =
        scrollBy(
            (pages.toLong() * viewportLines)
                .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                .toInt(),
            totalLines,
        )

    fun reset() {
        offset = 0
    }

    fun canScrollUp(): Boolean = offset > 0

    fun canScrollDown(totalLines: Int): Boolean =
        offset < maxOffset(totalLines)

    /** True when [totalLines] overflows the viewport at all. */
    fun isScrollable(totalLines: Int): Boolean =
        totalLines > viewportLines

    /**
     * The bounded window of [lines] at the current offset:
     * at most [viewportLines] lines, verbatim and in order.
     * Re-clamps first, so the window is never empty while
     * [lines] is non-empty.
     */
    fun window(lines: List<String>): List<String> {
        clamp(lines.size)
        return lines.drop(offset).take(viewportLines)
    }

    /**
     * Position indicator for [totalLines], e.g. "6-10/23"
     * (1-based first-last visible / total), or null when the
     * whole readout fits and no indicator is needed. Digits,
     * '-' and '/' only, so it renders in the TinyFont charset
     * as well as in the Compose overlay.
     */
    fun indicator(totalLines: Int): String? {
        clamp(totalLines)
        return indicatorText(offset, totalLines, viewportLines)
    }

    companion object {
        /**
         * Canonical readout viewport: five detail lines. The
         * pre-R37 overlay drew every line from the top of the
         * screen (covering title/pause on device); five lines
         * at the overlay's small debug type is a bounded strip
         * that leaves the title and pause menu readable, and
         * the rest is one drag/page away, never removed.
         */
        const val VIEWPORT_LINES = 5

        /** Pure form of [SeamReadoutScroll.indicator] for
         *  surfaces holding a mirrored offset (the Compose
         *  overlay polls the host offset into snapshot state);
         *  [offset] is clamped here, never trusted. */
        fun indicatorText(
            offset: Int,
            totalLines: Int,
            viewportLines: Int = VIEWPORT_LINES,
        ): String? {
            if (totalLines <= viewportLines) return null
            val start = offset.coerceIn(
                0, maxOf(0, totalLines - viewportLines),
            )
            val last = minOf(start + viewportLines, totalLines)
            return "${start + 1}-$last/$totalLines"
        }
    }
}

/**
 * Touch-drag accumulator for the readout overlay: converts a
 * stream of vertical drag deltas (pixels, Android convention:
 * negative is dragging up) into whole-line scroll steps,
 * carrying the sub-line remainder across events so slow drags
 * still move and direction reversals do not jump. Dragging up
 * reveals later lines (positive step), dragging down reveals
 * earlier lines, matching native scrollable text. Pure math;
 * the caller supplies the line height in pixels.
 */
class SeamReadoutDrag(private val lineHeightPx: Float) {
    init {
        require(lineHeightPx > 0f) { "lineHeightPx must be > 0" }
    }

    private var remainderPx: Float = 0f

    /**
     * Feed one drag delta; returns the whole lines to scroll
     * by (0 while the accumulated drag is under one line).
     */
    fun onDrag(deltaYPx: Float): Int {
        remainderPx += -deltaYPx
        val lines = (remainderPx / lineHeightPx).toInt()
        if (lines != 0) {
            remainderPx -= lines * lineHeightPx
        }
        return lines
    }

    /** Drop the carried remainder (drag end/cancel), so the
     *  next drag starts from a clean threshold. */
    fun reset() {
        remainderPx = 0f
    }
}
