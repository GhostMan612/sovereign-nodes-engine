package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.LookPad
import dev.sovereign.nodesengine.core.PadButton
import dev.sovereign.nodesengine.core.VirtualStick
import dev.sovereign.nodesengine.game.ImportResult
import dev.sovereign.nodesengine.game.ImportWizard
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** M11 modern display modes + gesture pads + import wizard. */
class DisplayTest {
    private fun renderAt(viewport: Viewport): FrameBuffer {
        val wad = (WadParser.parse(SyntheticMapWad.step()) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Renderer.render(map, Graphics(wad), Camera(0.0, 0.0, 0.0), viewport = viewport)
    }

    @Test fun retroGoldenUnchangedByParameterization() {
        val wad = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val fb = Renderer.render(map, Graphics(wad), Camera(0.0, 0.0, 0.0), viewport = Viewport.RETRO)
        assertEquals(320, fb.width); assertEquals(200, fb.height)
        assertEquals(RendererTest.GOLDEN_ROOM, fb.sha256())
        assertEquals(160.0, Viewport.RETRO.focal)
        assertEquals(100.0, Viewport.RETRO.horizon)
    }

    @Test fun modernModesRenderDeterministicHashes() {
        for (mode in DisplayMode.entries) {
            val vp = Viewport(mode.width, mode.height)
            val a = renderAt(vp)
            val b = renderAt(vp)
            assertEquals(mode.width, a.width, mode.name)
            assertEquals(mode.height, a.height, mode.name)
            assertEquals(a.sha256(), b.sha256(), mode.name)
            assertTrue(a.pixels.any { it.toInt() != 0 }, mode.name)
            println("M11 mode ${mode.name} ${vp.width}x${vp.height} sha256=${a.sha256()}")
        }
        // Center pixel is the same world point at every resolution.
        val centers = DisplayMode.entries.map { mode ->
            renderAt(Viewport(mode.width, mode.height))[mode.width / 2, mode.height / 2]
        }
        assertTrue(centers.all { it == centers.first() }, "centers $centers")
    }

    @Test fun strictAndClassicForceRetroModernDefaults() {
        val modern = DisplaySettings()
        assertEquals(
            DisplayMode.RETRO,
            modern.effective(EngineProfile.VANILLA_STRICT, CampaignMode.CONTINUOUS).mode)
        assertFalse(modern.effective(EngineProfile.VANILLA_STRICT, CampaignMode.CONTINUOUS).interpolation)
        assertEquals(
            DisplayMode.RETRO,
            modern.effective(EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CLASSIC).mode)
        // Explicit user override beats Classic default, never strict.
        val override = modern.copy(userOverride = true)
        assertEquals(
            DisplayMode.HD960,
            override.effective(EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CLASSIC).mode)
        assertEquals(
            DisplayMode.RETRO,
            override.effective(EngineProfile.VANILLA_STRICT, CampaignMode.CLASSIC).mode)
        assertEquals(DisplayMode.RETRO, DisplaySettings.defaultFor(CampaignMode.CLASSIC).mode)
        assertEquals(DisplayMode.HD960, DisplaySettings.defaultFor(CampaignMode.CONTINUOUS).mode)
        assertEquals(DisplayMode.HD960, DisplaySettings.defaultFor(CampaignMode.POWER_FANTASY).mode)
    }

    @Test fun widescreenHorPlusNoVertCrop() {
        val settings = DisplaySettings(mode = DisplayMode.HD960, widescreen = true)
        val vp = settings.viewportFor(2400, 1080, EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CONTINUOUS)
        assertEquals(600, vp.height) // height kept: Hor+, no vert- crop
        assertTrue(vp.width > 960, "widened ${vp.width}")
        assertTrue(vp.horizontalFovDegrees > Viewport(960, 600).horizontalFovDegrees)
        assertTrue(vp.pixels <= Viewport.MAX_NATIVE_PIXELS)
        val fb = renderAt(vp)
        assertEquals(vp.width, fb.width)
        // Native capped by pixel budget, aspect preserved.
        val native = DisplaySettings(mode = DisplayMode.NATIVE)
            .viewportFor(2400, 1080, EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CONTINUOUS)
        assertTrue(native.pixels <= Viewport.MAX_NATIVE_PIXELS, "$native")
        assertTrue(native.width.toDouble() / native.height > 2.0)
        println("M11 wide ${vp.width}x${vp.height} fov=${vp.horizontalFovDegrees} sha256=${fb.sha256()}")
        println("M11 native ${native.width}x${native.height}")
    }

    @Test fun presentationIntegerScaleAspectCorrection() {
        val settings = DisplaySettings(integerScale = true, aspectCorrection = true)
        // 320x200 authored 4:3: on 1280x960 integer 4x -> 1280x960.
        val rect = Presentation.layout(1280, 960, 320, 200, settings)
        assertEquals(PresentationRect(0, 0, 1280, 960), rect)
        // Phone landscape: integer scale fits height with tall pixels.
        val phone = Presentation.layout(2400, 1080, 320, 200, settings)
        assertEquals(0, phone.width % 320)
        assertTrue(phone.height <= 1080 && phone.width <= 2400)
        // No aspect correction: square pixels.
        val square = Presentation.layout(
            1280, 960, 320, 200, settings.copy(aspectCorrection = false))
        assertEquals(1280, square.width)
        assertEquals(800, square.height)
        // Modern framebuffer: square-pixel integer scale.
        val modern = Presentation.layout(1920, 1200, 960, 600, settings)
        assertEquals(PresentationRect(0, 0, 1920, 1200), modern)
    }

    @Test fun frameBudgetDowngradeStepsDownOnly() {
        assertEquals(DisplayMode.HD960, FrameBudget.downgrade(DisplayMode.HD960, 10.0))
        assertEquals(DisplayMode.HD640, FrameBudget.downgrade(DisplayMode.HD960, 20.0))
        assertEquals(DisplayMode.HD960, FrameBudget.downgrade(DisplayMode.NATIVE, 99.0))
        assertEquals(DisplayMode.RETRO, FrameBudget.downgrade(DisplayMode.RETRO, 99.0))
    }

    @Test fun interpolationCosmeticHashProof() {
        val wad = (WadParser.parse(SyntheticMapWad.room()) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val sim = Simulator(map, EngineRegistries(), seed = 42)
        repeat(35) { sim.tick(TicCmd.EMPTY) }
        val hashBefore = sim.stateHash()
        val prev = Camera(0.0, 0.0, 350.0, 41.0)
        val curr = Camera(10.0, 0.0, 10.0, 43.0)
        val mid = CameraInterpolation.between(prev, curr, 0.5)
        assertEquals(5.0, mid.x)
        assertEquals(360.0, mid.angleDegrees) // shortest path across seam
        assertEquals(42.0, mid.eyeZ)
        // Rendering interpolated/modern frames never touches sim state.
        Renderer.render(map, Graphics(wad), mid, viewport = Viewport(960, 600))
        Renderer.render(map, Graphics(wad), curr, viewport = Viewport.RETRO)
        assertEquals(hashBefore, sim.stateHash())
        assertEquals(0.5, CameraInterpolation.alpha(500, 1000))
        assertEquals(1.0, CameraInterpolation.alpha(5000, 1000))
    }

    @Test fun gesturePadsNormalizeToTicCmdRanges() {
        val stick = VirtualStick(radiusPx = 100f)
        stick.onDown(0f, 0f)
        stick.onMove(0f, -100f) // full up
        assertEquals(50, stick.forwardUnits())
        assertEquals(0, stick.sideUnits())
        stick.onMove(100f, 0f)
        assertEquals(40, stick.sideUnits())
        stick.onMove(5f, 5f) // deadzone
        assertEquals(0, stick.forwardUnits())
        stick.onUp()
        assertEquals(0, stick.sideUnits())
        val look = LookPad(turnPerPixel = 4f)
        look.onDown(0f); look.onMove(25f) // drag right = turn right
        assertEquals(-100, look.consumeTurn())
        assertEquals(0, look.consumeTurn()) // consumed
        val fire = PadButton()
        fire.onDown(); assertTrue(fire.held)
        fire.onUp(); assertFalse(fire.held)
    }

    @Test fun importWizardValidatesClassifiesPlans() {
        val ok = ImportWizard.plan(SyntheticMapWad.room(), "My Maps/E1 Custom.WAD", emptySet())
        assertTrue(ok is ImportResult.Ok)
        ok as ImportResult.Ok
        assertEquals("e1_custom.wad", ok.installName)
        assertEquals(listOf("E1M1"), ok.classification.mapMarkers)
        assertEquals("E1", ok.classification.chapterHint)
        // Duplicate installs rename, never clobber.
        assertEquals(
            "e1_custom-1.wad",
            ImportWizard.installName("E1 Custom.WAD", setOf("e1_custom.wad")))
        assertEquals("imported.wad", ImportWizard.sanitizeName("../../"))
        val bad = ImportWizard.plan(ByteArray(64) { 0x41 }, "junk.wad", emptySet())
        assertTrue(bad is ImportResult.Err)
        val tiny = ImportWizard.plan(ByteArray(4), "tiny.wad", emptySet())
        assertTrue(tiny is ImportResult.Err)
    }

    @Test fun lowEndProfileBluClass() {
        assertEquals(DeviceTier.LOW_END, DeviceProfile.classify(128, 8))
        assertEquals(DeviceTier.LOW_END, DeviceProfile.classify(192, 4))
        assertEquals(DeviceTier.STANDARD, DeviceProfile.classify(192, 8))
        assertEquals(DeviceTier.STANDARD, DeviceProfile.classify(512, 4))
        val low = DeviceProfile.settingsFor(DeviceTier.LOW_END, DisplaySettings())
        assertEquals(DisplayMode.RETRO, low.mode)
        assertFalse(low.interpolation); assertFalse(low.integerScale)
        // Lane09: RETRO must be a true 320x200 on widescreen panels.
        assertFalse(low.widescreen)
        assertEquals(Viewport.RETRO, low.viewportFor(1600, 720,
            dev.sovereign.nodesengine.core.EngineProfile.SOVEREIGN_EXTENDED,
            dev.sovereign.nodesengine.core.CampaignMode.CONTINUOUS))
        assertEquals(16L, DeviceProfile.frameCapMs(DeviceTier.STANDARD))
        assertTrue(low.aspectCorrection)
        // Explicit user choice beats the auto profile.
        val user = DisplaySettings(mode = DisplayMode.HD640, userOverride = true)
        assertEquals(DisplayMode.HD640,
            DeviceProfile.settingsFor(DeviceTier.LOW_END, user).mode)
        assertEquals(28L, DeviceProfile.frameCapMs(DeviceTier.LOW_END))
        // RETRO fill-scale on 1280x720 landscape uses full height.
        val rect = Presentation.layout(1280, 720, 320, 200, low)
        assertEquals(720, rect.height)
        assertTrue(rect.width > 900, "fill width ${rect.width}")
    }

    @Test fun frameGovernorShedsInterpolationThenResolution() {
        val gov = FrameGovernor()
        var settings = DisplaySettings() // HD960 + interpolation
        var changes = 0
        repeat(200) {
            gov.onFrame(45.0, settings)?.let { settings = it; changes++ }
        }
        assertFalse(settings.interpolation)
        assertEquals(DisplayMode.RETRO, settings.mode)
        assertFalse(settings.integerScale)
        // interp -> widescreen -> HD640 -> RETRO -> integerScale
        assertTrue(changes in 4..6, "changes $changes")
        assertFalse(settings.widescreen)
        // EMA resets after a downgrade: one slow burst sheds exactly
        // one step, then fast frames at the cheaper mode hold it.
        val burst = FrameGovernor()
        var burstSettings = DisplaySettings()
        repeat(13) { burst.onFrame(45.0, burstSettings)?.let { burstSettings = it } }
        assertFalse(burstSettings.interpolation)
        assertEquals(DisplayMode.HD960, burstSettings.mode)
        repeat(200) { burst.onFrame(10.0, burstSettings)?.let { burstSettings = it } }
        assertEquals(DisplayMode.HD960, burstSettings.mode)
        // Fast frames never downgrade.
        val fast = FrameGovernor()
        repeat(200) { assertNull(fast.onFrame(10.0, DisplaySettings())) }
    }
}
