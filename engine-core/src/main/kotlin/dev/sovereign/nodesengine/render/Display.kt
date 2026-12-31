package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.EngineProfile
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * M11 modern display modes (Glenn spec 14 Dec 2026): 320x200 is the
 * vanilla verification reference, not a display law. VANILLA_STRICT
 * stays 320x200 so golden hashes keep meaning; modern modes are
 * SOVEREIGN_EXTENDED display options. Everything here is cosmetic:
 * playsim/determinism never read display state (hash-proven in tests).
 */

/** Internal render resolution modes. NATIVE is capped by pixel budget. */
enum class DisplayMode(val width: Int, val height: Int) {
    RETRO(320, 200),
    HD640(640, 400),
    HD960(960, 600),
    NATIVE(1280, 800),
}

/** A concrete render viewport. Focal length scales with height so the
 *  vertical FOV matches the 320x200 reference (focal 160 at h=200);
 *  extra width is Hor+ widescreen, never vert- cropping. */
data class Viewport(val width: Int, val height: Int) {
    val focal: Double get() = 0.8 * height
    val horizon: Double get() = height / 2.0
    val horizontalFovDegrees: Double
        get() = Math.toDegrees(2.0 * atan((width / 2.0) / focal))
    val pixels: Int get() = width * height

    companion object {
        val RETRO = Viewport(320, 200)
        /** Software-raster pixel cap for NATIVE (device budget decides
         *  lower via [FrameBudget]; measured on Moto G/BLU, laptop leg). */
        const val MAX_NATIVE_PIXELS = 1280 * 800
    }
}

data class DisplaySettings(
    val mode: DisplayMode = DisplayMode.HD960,
    /** True when the user explicitly picked a mode; Classic's retro
     *  default yields only to an explicit override. */
    val userOverride: Boolean = false,
    val integerScale: Boolean = true,
    val aspectCorrection: Boolean = true,
    val smoothing: Boolean = false,
    val widescreen: Boolean = true,
    val interpolation: Boolean = true,
) {
    /** Effective settings under profile + campaign mode gates. */
    fun effective(profile: EngineProfile, campaign: CampaignMode): DisplaySettings = when {
        profile == EngineProfile.VANILLA_STRICT -> copy(
            mode = DisplayMode.RETRO, widescreen = false, interpolation = false,
        )
        campaign == CampaignMode.CLASSIC && !userOverride -> copy(
            mode = DisplayMode.RETRO, widescreen = false, interpolation = false,
        )
        else -> this
    }

    /** Viewport for a surface of [surfaceW]x[surfaceH]. Widescreen
     *  widens Hor+ to the surface aspect at the mode's height. */
    fun viewportFor(
        surfaceW: Int, surfaceH: Int,
        profile: EngineProfile, campaign: CampaignMode,
    ): Viewport {
        val eff = effective(profile, campaign)
        if (eff.mode == DisplayMode.NATIVE) {
            return nativeViewport(surfaceW, surfaceH, eff.widescreen)
        }
        var w = eff.mode.width
        val h = eff.mode.height
        if (eff.widescreen && surfaceW > 0 && surfaceH > 0) {
            val aspect = surfaceW.toDouble() / surfaceH
            if (aspect > w.toDouble() / h) {
                w = (h * aspect).roundToInt()
                // Pixel cap still applies to widened modes.
                if (w * h > Viewport.MAX_NATIVE_PIXELS) {
                    w = Viewport.MAX_NATIVE_PIXELS / h
                }
            }
        }
        return Viewport(w, h)
    }

    private fun nativeViewport(surfaceW: Int, surfaceH: Int, wide: Boolean): Viewport {
        if (surfaceW <= 0 || surfaceH <= 0) return Viewport(1280, 800)
        var w = surfaceW
        var h = surfaceH
        if (!wide) {
            // 8:5 letterbox inside the surface, capped.
            h = minOf(h, (w / 1.6).roundToInt())
            w = (h * 1.6).roundToInt()
        }
        val pixels = w.toLong() * h
        if (pixels > Viewport.MAX_NATIVE_PIXELS) {
            val scale = sqrt(Viewport.MAX_NATIVE_PIXELS.toDouble() / pixels)
            w = (w * scale).roundToInt().coerceAtLeast(320)
            h = (h * scale).roundToInt().coerceAtLeast(200)
        }
        return Viewport(w, h)
    }

    companion object {
        /** Mode defaults (spec layer 5): Classic retro, Continuous /
         *  Power Fantasy modern. All user-overridable. */
        fun defaultFor(campaign: CampaignMode): DisplaySettings =
            if (campaign == CampaignMode.CLASSIC) {
                DisplaySettings(mode = DisplayMode.RETRO, widescreen = false, interpolation = false)
            } else DisplaySettings()
    }
}

/** Destination rectangle for presenting a framebuffer on a surface. */
data class PresentationRect(val left: Int, val top: Int, val width: Int, val height: Int)

object Presentation {
    /**
     * Layout [fbW]x[fbH] onto [destW]x[destH]. Aspect correction: the
     * 320x200 reference was authored for 4:3 with tall pixels (pixel
     * height factor 1.2); modern framebuffers are square-pixel.
     * Integer scaling keeps pixels sharp when it fits at least 1x.
     */
    fun layout(
        destW: Int, destH: Int, fbW: Int, fbH: Int,
        settings: DisplaySettings,
    ): PresentationRect {
        val pixelHeightFactor =
            if (settings.aspectCorrection && fbW == 320 && fbH == 200) 1.2 else 1.0
        val displayW: Int
        val displayH: Int
        if (settings.integerScale) {
            val kx = destW / fbW
            val ky = (destH / (fbH * pixelHeightFactor)).toInt()
            val k = minOf(kx, ky)
            if (k >= 1) {
                displayW = fbW * k
                displayH = (fbH * pixelHeightFactor * k).roundToInt()
            } else {
                // Surface smaller than framebuffer: fit, no integer.
                val scale = minOf(
                    destW.toDouble() / fbW,
                    destH / (fbH * pixelHeightFactor),
                )
                displayW = (fbW * scale).roundToInt().coerceAtLeast(1)
                displayH = (fbH * pixelHeightFactor * scale).roundToInt().coerceAtLeast(1)
            }
        } else {
            val scale = minOf(
                destW.toDouble() / fbW,
                destH / (fbH * pixelHeightFactor),
            )
            displayW = (fbW * scale).roundToInt().coerceAtLeast(1)
            displayH = (fbH * pixelHeightFactor * scale).roundToInt().coerceAtLeast(1)
        }
        return PresentationRect(
            left = (destW - displayW) / 2,
            top = (destH - displayH) / 2,
            width = displayW, height = displayH,
        )
    }
}

/**
 * Frame-budget auto-fallback: if measured render time busts the
 * budget, step the mode down (never up automatically mid-session).
 * Pure decision function; hosts measure on device (Moto G/BLU leg).
 */
object FrameBudget {
    const val DEFAULT_BUDGET_MS = 16.7 // 60 Hz presentation

    fun downgrade(mode: DisplayMode, measuredMs: Double, budgetMs: Double = DEFAULT_BUDGET_MS): DisplayMode {
        if (measuredMs <= budgetMs) return mode
        return when (mode) {
            DisplayMode.NATIVE -> DisplayMode.HD960
            DisplayMode.HD960 -> DisplayMode.HD640
            DisplayMode.HD640 -> DisplayMode.RETRO
            DisplayMode.RETRO -> DisplayMode.RETRO
        }
    }
}

/**
 * Render interpolation between 35 Hz tics (spec layer 4). Cosmetic
 * only: the sim state and hash are untouched; alpha comes from the
 * host accumulator. Off in VANILLA_STRICT via [DisplaySettings.effective].
 */
object CameraInterpolation {
    fun alpha(accumulatorNanos: Long, ticNanos: Long): Double =
        if (ticNanos <= 0) 0.0
        else (accumulatorNanos.toDouble() / ticNanos).coerceIn(0.0, 1.0)

    fun between(prev: Camera, curr: Camera, alpha: Double): Camera {
        val a = alpha.coerceIn(0.0, 1.0)
        // Shortest-path angle interpolation across the 0/360 seam.
        var delta = (curr.angleDegrees - prev.angleDegrees) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        val eyeZ = if (prev.eyeZ != null && curr.eyeZ != null) {
            prev.eyeZ + (curr.eyeZ - prev.eyeZ) * a
        } else curr.eyeZ
        return Camera(
            x = prev.x + (curr.x - prev.x) * a,
            y = prev.y + (curr.y - prev.y) * a,
            angleDegrees = prev.angleDegrees + delta * a,
            eyeZ = eyeZ,
        )
    }
}

/** Nearest-neighbor overlay scaling for HUD/menus/automap surfaces
 *  authored at 320x200 into a modern viewport (anchored, HUD-aware). */
object OverlayScaler {
    /** Scale whole [src] into [dst] rect (letterboxed by caller). */
    fun scaleInto(src: FrameBuffer, dst: FrameBuffer, rect: PresentationRect) {
        // Lane09 perf: source-x LUT + direct row writes; mapping is
        // byte-identical to the per-pixel division form.
        // R28 lane03 audit: clip the rect to dst. An offscreen or
        // partially offscreen rect previously indexed outside the
        // pixel array (crash) or wrapped into adjacent rows. The
        // dx/dy ranges keep the original sampling phase, so in-bounds
        // output is unchanged.
        if (rect.width <= 0 || rect.height <= 0) return
        val dxFrom = maxOf(0, -rect.left)
        val dxTo = minOf(rect.width, dst.width - rect.left)
        val dyFrom = maxOf(0, -rect.top)
        val dyTo = minOf(rect.height, dst.height - rect.top)
        if (dxFrom >= dxTo || dyFrom >= dyTo) return
        val sxLut = IntArray(rect.width) { dx -> dx * src.width / rect.width }
        val sp = src.pixels; val dp = dst.pixels
        for (dy in dyFrom until dyTo) {
            val sy = dy * src.height / rect.height
            val srcRow = sy * src.width
            var dstIdx = (rect.top + dy) * dst.width + rect.left + dxFrom
            for (dx in dxFrom until dxTo) {
                dp[dstIdx++] = sp[srcRow + sxLut[dx]]
            }
        }
    }

    /**
     * Anchor a 320x200-authored status bar to the bottom of a modern
     * viewport: bar strip scales with viewport height, centered
     * horizontally (SBARDEF-aware anchoring; side areas keep the
     * 3D view — widescreen HUD, no vert- crop).
     */
    fun anchorStatusBar(src: FrameBuffer, dst: FrameBuffer, barY: Int = 168) {
        if (dst.width == src.width && dst.height == src.height) {
            src.pixels.copyInto(dst.pixels)
            return
        }
        if (barY !in 0 until src.height) return
        val scale = dst.height.toDouble() / src.height
        val barH = ((src.height - barY) * scale).roundToInt()
        val barW = (src.width * scale).roundToInt()
        if (barH <= 0 || barW <= 0) return
        val left = (dst.width - barW) / 2
        val top = dst.height - barH
        // R28 lane03 audit: clip horizontally (and the bar top) to
        // dst. On a surface narrower than 8:5 (NATIVE widescreen on
        // 4:3 / split-screen / portrait) the height-scaled bar is
        // wider than the frame, left goes negative, and the old code
        // crashed in the message strip / wrapped bar rows into the
        // row above. dx keeps its original phase, so the visible
        // center crop samples exactly as the unclipped mapping did;
        // at aspect >= 8:5 output is byte-identical to before.
        val dxFrom = maxOf(0, -left)
        val dxTo = minOf(barW, dst.width - left)
        if (dxFrom >= dxTo) return
        val sxLut = IntArray(barW) { dx -> dx * src.width / barW }
        val sp = src.pixels; val dp = dst.pixels
        for (dy in maxOf(0, -top) until barH) {
            val sy = barY + dy * (src.height - barY) / barH
            val srcRow = sy * src.width
            var dstIdx = (top + dy) * dst.width + left + dxFrom
            for (dx in dxFrom until dxTo) dp[dstIdx++] = sp[srcRow + sxLut[dx]]
        }
        // Message line (top strip) anchored top-left at same scale.
        val msgH = (16 * scale).roundToInt()
        for (dy in 0 until minOf(msgH, dst.height)) {
            val sy = dy * 16 / msgH
            val srcRow = sy * src.width
            var dstIdx = dy * dst.width + left + dxFrom
            for (dx in dxFrom until dxTo) {
                val px = sp[srcRow + sxLut[dx]]
                if (px.toInt() != 0) dp[dstIdx] = px
                dstIdx++
            }
        }
    }
}

/** Low-end device profile (BLU B160V report 16 Dec 2026: loads but
 *  slow/choppy at HD960+interpolation). Pure decision logic; the
 *  Android shell feeds ActivityManager.memoryClass + core count.
 *  Cosmetic only — playsim never reads this. */
enum class DeviceTier { LOW_END, STANDARD }

object DeviceProfile {
    /** memoryClass is the per-app heap budget in MB (BLU-class
     *  devices report <=192); <=4 cores alone is not low-end on
     *  modern SoCs, so both signals must agree unless heap is tiny. */
    fun classify(memoryClassMb: Int, cores: Int): DeviceTier = when {
        memoryClassMb in 1..128 -> DeviceTier.LOW_END
        memoryClassMb in 129..192 && cores in 1..4 -> DeviceTier.LOW_END
        else -> DeviceTier.STANDARD
    }

    /** Settings a tier starts from. Low-end: 320x200, no
     *  interpolation, non-integer fill (integer scale on a 720p
     *  landscape panel leaves the game in half the screen),
     *  aspect correction kept so 320x200 fills 4:3 correctly. */
    fun settingsFor(tier: DeviceTier, requested: DisplaySettings): DisplaySettings =
        if (tier == DeviceTier.LOW_END && !requested.userOverride) {
            requested.copy(
                // widescreen=false: Hor+ widening made "RETRO" 444x200
                // on a 2.22-aspect panel (+39% pixels) and defeated
                // every vp==RETRO fast path in the host.
                mode = DisplayMode.RETRO, interpolation = false,
                integerScale = false, smoothing = false, widescreen = false,
            )
        } else requested

    /** Presentation cap: low-end renders at tic rate (35 Hz) —
     *  interpolation is off there anyway, extra frames only heat. */
    fun frameCapMs(tier: DeviceTier): Long =
        // STANDARD was 8 ms (~125 fps of full software renders for a
        // 35 Hz sim); 16 ms caps presentation at ~60 Hz.
        if (tier == DeviceTier.LOW_END) 28L else 16L
}

/** Frame governor: EMA of frame time; downgrade one mode step when
 *  sustained over budget. Faster than the old 60-frame counter so a
 *  choppy device settles in ~0.5 s, and interpolation is shed first
 *  (cheapest win) before resolution drops. */
class FrameGovernor(
    private val budgetMs: Double = 28.0,
    private val strikesToDowngrade: Int = 12,
) {
    var emaMs: Double = 0.0
        private set
    private var strikes = 0

    /** Feed one frame; returns settings to apply, or null. */
    fun onFrame(frameMs: Double, current: DisplaySettings): DisplaySettings? {
        emaMs = if (emaMs == 0.0) frameMs else emaMs * 0.8 + frameMs * 0.2
        if (emaMs <= budgetMs) { strikes = 0; return null }
        if (++strikes < strikesToDowngrade) return null
        strikes = 0
        // Re-measure at the new settings: without this the stale EMA
        // cascades another downgrade 12 frames later even if the
        // cheaper mode is already inside budget.
        emaMs = 0.0
        return when {
            current.interpolation -> current.copy(interpolation = false)
            current.widescreen -> current.copy(widescreen = false)
            current.mode != DisplayMode.RETRO ->
                current.copy(mode = FrameBudget.downgrade(current.mode, budgetMs + 1, budgetMs))
            current.integerScale -> current.copy(integerScale = false)
            else -> null // already floor: RETRO, no interp, fill scale
        }
    }
}
