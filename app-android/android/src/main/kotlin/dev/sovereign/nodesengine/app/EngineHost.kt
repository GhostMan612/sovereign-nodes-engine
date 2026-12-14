package dev.sovereign.nodesengine.app

import dev.sovereign.nodesengine.audio.AudioEngine
import dev.sovereign.nodesengine.audio.AudioSettings
import dev.sovereign.nodesengine.audio.MusicCatalog
import dev.sovereign.nodesengine.audio.MusInfo
import dev.sovereign.nodesengine.audio.MusInfoResult
import dev.sovereign.nodesengine.audio.MusicChanger
import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.DehResult
import dev.sovereign.nodesengine.core.DehackedParser
import dev.sovereign.nodesengine.core.Id24Lumps
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.GenealogyState
import dev.sovereign.nodesengine.ext.SovereignContent
import dev.sovereign.nodesengine.game.Automap
import dev.sovereign.nodesengine.game.AutomapState
import dev.sovereign.nodesengine.game.FrontDoorConfig
import dev.sovereign.nodesengine.game.GamePhase
import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.Hud
import dev.sovereign.nodesengine.game.SbarRenderer
import dev.sovereign.nodesengine.game.MenuAction
import dev.sovereign.nodesengine.game.PaletteShift
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveSlots
import dev.sovereign.nodesengine.game.Screens
import dev.sovereign.nodesengine.game.ImportResult
import dev.sovereign.nodesengine.game.ImportWizard
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.CameraInterpolation
import dev.sovereign.nodesengine.render.DisplaySettings
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.OverlayScaler
import dev.sovereign.nodesengine.render.Presentation
import dev.sovereign.nodesengine.render.PresentationRect
import dev.sovereign.nodesengine.render.Viewport
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.vanilla.BoomContent
import dev.sovereign.nodesengine.vanilla.VanillaContent
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadFile
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.File

/**
 * Android host glue (M4-8): owns WAD bytes, registries, simulator and
 * shell state machine; fixed 35 Hz accumulator clamped to 4 catch-up
 * tics (Codex Brain deterministic-playsim trap: uncapped catch-up
 * after pause freezes UI). Input arrives already normalized to
 * TicCmd/MenuAction by touch/gamepad/keyboard layers — director and
 * sim decisions happen only at tic boundaries, never from UI threads.
 */
class EngineHost(
    private val filesDir: File,
    config: FrontDoorConfig = FrontDoorConfig(),
) {
    val shell = GameStateMachine(config)
    val automap = AutomapState()
    var wad: WadFile? = null
        private set
    var graphics: Graphics? = null
        private set
    var sim: Simulator? = null
        private set
    private var lastRegistries: EngineRegistries? = null
    private var musicChanger: MusicChanger? = null
    var status: String = "No WAD loaded"
        private set

    /** M5 audio: cosmetic, drained per tic, rendered to sink blocks. */
    var audio: AudioEngine? = null
        private set
    val audioSink = AudioTrackSink()
    var audioSettings: AudioSettings = AudioSettings()
        set(value) { field = value; audio?.settings = value }

    private var accumulatorNanos: Long = 0
    private var lastFrameNanos: Long = 0

    /** M11 display settings (DataStore-persisted by the shell).
     *  Effective mode resolves profile/Classic gates in core. */
    var displaySettings: DisplaySettings = DisplaySettings()
    /** M11 genealogy state for Sovereign chapters (synthetic /
     *  operator-supplied; sealed counted, never named). */
    var genealogyState: GenealogyState? = null
    /** Previous-tic camera for render interpolation (cosmetic). */
    private var prevCamera: Camera? = null
    /** Surface size reported by the shell for viewport selection. */
    @Volatile var surfaceWidth: Int = 0
    @Volatile var surfaceHeight: Int = 0

    fun viewport(): Viewport = displaySettings.viewportFor(
        surfaceWidth, surfaceHeight, shell.config.profile, shell.config.effectiveMode)

    fun presentationRect(destW: Int, destH: Int, fb: FrameBuffer): PresentationRect =
        Presentation.layout(destW, destH, fb.width, fb.height,
            displaySettings.effective(shell.config.profile, shell.config.effectiveMode))
    @Volatile var paused: Boolean = false

    fun registries(): EngineRegistries {
        val r = EngineRegistries()
        VanillaContent.registerInto(r)
        BoomContent.registerInto(r)
        if (shell.config.profile == EngineProfile.SOVEREIGN_EXTENDED) {
            SovereignContent.registerInto(r)
            // M9: ID24 JSON/UMAPINFO lumps into registries; shell
            // attract/campaign overrides follow DEMOLOOP/UMAPINFO.
            wad?.let { currentWad ->
                Id24Lumps.loadInto(currentWad, r)
                shell.demoLoop = r.id24.demoLoop
                shell.umapInfo = r.id24.umapInfo
            }
            // M7/M8/M9: DEHACKED + ID24HACKED lump auto-apply at
            // ID24 compat (gated inside applyTo; strict never here).
            for (lumpName in listOf("DEHACKED", "ID24HACKED")) {
                wad?.lump(lumpName)?.let { lump ->
                    val parsed = DehackedParser.parse(lump.data)
                    if (parsed is DehResult.Ok) {
                        parsed.patch.applyTo(
                            r, shell.config.profile, CompatLevel.ID24)
                    }
                }
            }
        }
        return r
    }

    /** Load IWAD (+ optional PWADs merged later-wins by parser order). */
    fun loadWad(bytes: ByteArray): Boolean {
        return when (val result = WadParser.parse(bytes)) {
            is WadResult.Ok -> {
                wad = result.wad
                graphics = Graphics(result.wad)
                audio = AudioEngine(result.wad, audioSettings)
                status = "WAD loaded: ${result.wad.lumps.size} lumps"
                true
            }
            is WadResult.Err -> {
                status = "WAD error: ${result.error}"
                false
            }
        }
    }

    fun startMap(mapName: String, seed: Int = 1): Boolean {
        val currentWad = wad ?: run { status = "No WAD loaded"; return false }
        return when (val result = MapLoader.load(currentWad, mapName)) {
            is MapResult.Ok -> {
                val regs = registries()
                lastRegistries = regs
                val simulator = Simulator(
                    result.map, regs, seed,
                    skill = shell.config.skill,
                    profile = shell.config.profile,
                    settings = shell.config.settings,
                    chapterIndex = shell.position.chapterIndex,
                    compatLevel = CompatLevel.ID24,
                    umapInfo = regs.id24.umapInfo?.mapNamed(mapName),
                    defaultMusicLump = MusicCatalog.lumpForMap(mapName),
                    musicLumpExists = { name -> currentWad.has(name) },
                    genealogyState = genealogyState,
                )
                val carry = shell.carryover
                simulator.applyCarryover(
                    carry.health, carry.armor, carry.armorType, carry.backpack,
                    carry.ammo, carry.weapons, carry.currentWeapon,
                )
                sim = simulator
                // M5/M7: map music from catalog; MUSINFO changers
                // (14100+) switch after the documented 30-tic delay.
                val defaultLump = MusicCatalog.lumpForMap(mapName)
                val musInfo = (MusInfo.fromWad(currentWad) as? MusInfoResult.Ok)?.info
                musicChanger = MusicChanger(
                    musInfo, mapName, defaultLump, simulator.musicChangersBySector,
                )
                defaultLump?.let { lump -> audio?.startMusic(currentWad, lump) }
                status = "Playing $mapName"
                true
            }
            is MapResult.Err -> {
                status = "Map error: ${result.error}"
                false
            }
        }
    }

    /**
     * Advance simulation by wall time. Returns tics run. Lifecycle
     * pause zeroes the accumulator so resume has no sim drift/jump.
     */
    fun advance(nowNanos: Long, input: () -> TicCmd): Int {
        if (paused) {
            lastFrameNanos = nowNanos
            accumulatorNanos = 0
            return 0
        }
        if (lastFrameNanos == 0L) lastFrameNanos = nowNanos
        accumulatorNanos += nowNanos - lastFrameNanos
        lastFrameNanos = nowNanos
        val ticNanos = 1_000_000_000L / Simulator.TICS_PER_SECOND
        var tics = 0
        while (accumulatorNanos >= ticNanos && tics < MAX_CATCH_UP_TICS) {
            accumulatorNanos -= ticNanos
            tics++
            when (shell.phase) {
                GamePhase.PLAYING, GamePhase.AUTOMAP -> {
                    val simulator = sim ?: break
                    prevCamera = simulator.camera()
                    simulator.tick(input())
                    musicChanger?.onTic(simulator.tic, simulator.playerSector)
                        ?.let { lump -> wad?.let { w -> audio?.startMusic(w, lump) } }
                    // M5 cosmetic drain + one tic of audio to the sink
                    // (queue drops rather than stalling pacing).
                    audio?.let { engine ->
                        engine.settings = audioSettings.copy(
                            paused = shell.phase == GamePhase.PAUSED)
                        engine.consumeSimEvents(simulator)
                        engine.renderToSink(
                            engine.sampleRate / Simulator.TICS_PER_SECOND, audioSink)
                    }
                    if (simulator.levelComplete) {
                        shell.onLevelComplete(simulator)
                    }
                }
                GamePhase.TITLE -> shell.tickTitle()
                else -> Unit
            }
        }
        if (tics == MAX_CATCH_UP_TICS) accumulatorNanos = 0 // drop backlog, never spiral
        return tics
    }

    fun onMenuAction(action: MenuAction) {
        val before = shell.phase
        shell.onAction(action)
        if (before != GamePhase.PLAYING && shell.phase == GamePhase.PLAYING && sim == null) {
            startMap(shell.position.mapLumpName())
        }
        if (shell.phase == GamePhase.PLAYING && before == GamePhase.INTERMISSION) {
            startMap(shell.position.mapLumpName())
        }
    }

    /** Render current phase into an indexed framebuffer + palette
     *  index. M11: modern viewport for play; menu/trophy screens
     *  authored 320x200 are overlay-scaled into the viewport. */
    fun renderFrame(): Pair<FrameBuffer, Int> {
        val gfx = graphics
        val simulator = sim
        val vp = viewport()
        fun screen(draw: (FrameBuffer) -> Unit): FrameBuffer {
            val overlay = FrameBuffer()
            draw(overlay)
            if (vp == Viewport.RETRO) return overlay
            val dst = FrameBuffer(vp.width, vp.height)
            val rect = Presentation.layout(
                vp.width, vp.height, 320, 200,
                displaySettings.copy(integerScale = false, aspectCorrection = false))
            OverlayScaler.scaleInto(overlay, dst, rect)
            return dst
        }
        val fb = when (shell.phase) {
            GamePhase.TITLE, GamePhase.ATTRACT -> screen { Screens.drawTitle(it, gfx) }
            GamePhase.MAIN_MENU -> screen {
                Screens.drawMenu(it, "SOVEREIGN NODES", shell.mainMenuItems, shell.menuCursor)
            }
            GamePhase.TROPHIES -> screen { Screens.drawTrophyCase(it, shell.position) }
            GamePhase.CHAPTER_SELECT -> screen {
                Screens.drawMenu(
                    it, "CHAPTER",
                    dev.sovereign.nodesengine.core.Campaign.chapters.map { c -> c.title.uppercase() },
                    shell.menuCursor,
                )
            }
            GamePhase.SKILL_SELECT -> screen {
                Screens.drawMenu(it, "SKILL", SKILLS, shell.menuCursor)
            }
            GamePhase.INTERMISSION -> screen { frame ->
                shell.lastIntermission?.let { Screens.drawIntermission(frame, it) }
            }
            GamePhase.FINALE -> screen {
                Screens.drawFinale(
                    it,
                    dev.sovereign.nodesengine.game.FinaleText.fallback(shell.position.chapter.id),
                )
            }
            GamePhase.CAST -> screen { Screens.drawCast(it, 0) }
            GamePhase.QUIT_CONFIRM -> screen {
                Screens.drawMenu(it, "QUIT?", listOf("YES", "NO"), 0)
            }
            GamePhase.PLAYING, GamePhase.PAUSED, GamePhase.AUTOMAP -> {
                if (simulator == null || gfx == null) {
                    screen { Screens.drawTitle(it, gfx) }
                } else if (shell.phase == GamePhase.AUTOMAP) {
                    FrameBuffer(vp.width, vp.height).also { frame ->
                        Automap.drawScaled(frame, simulator, automap)
                        Hud.drawStatusBarAnchored(frame, simulator, gfx)
                    }
                } else {
                    // M11 interpolation: cosmetic camera between tics;
                    // sim state/hash untouched. Off in strict/Classic
                    // via effective settings.
                    val eff = displaySettings.effective(
                        shell.config.profile, shell.config.effectiveMode)
                    val ticNanos = 1_000_000_000L / Simulator.TICS_PER_SECOND
                    val camera = if (eff.interpolation && prevCamera != null) {
                        CameraInterpolation.between(
                            prevCamera!!, simulator.camera(),
                            CameraInterpolation.alpha(accumulatorNanos, ticNanos))
                    } else simulator.camera()
                    Renderer.render(
                        simulator.toMapData(), gfx, camera,
                        skyDefs = lastRegistries?.id24?.skyDefs,
                        tic = simulator.tic,
                        viewport = vp,
                    ).also { frame ->
                        // SBARDEF HUD when the WAD provides one (M9),
                        // anchored into modern viewports (M11).
                        val sbarDef = lastRegistries?.id24?.sbarDef
                        if (sbarDef != null && simulator.id24Active) {
                            if (vp == Viewport.RETRO) {
                                SbarRenderer.draw(frame, simulator, gfx, sbarDef)
                            } else {
                                val overlay = FrameBuffer()
                                SbarRenderer.draw(overlay, simulator, gfx, sbarDef)
                                OverlayScaler.anchorStatusBar(overlay, frame)
                            }
                        } else {
                            Hud.drawStatusBarAnchored(frame, simulator, gfx)
                        }
                        if (shell.phase == GamePhase.PAUSED) {
                            Hud.drawText(
                                frame, frame.width / 2 - 24, frame.height / 2 - 10,
                                "PAUSED", Hud.YELLOW, scale = 2)
                        }
                    }
                }
            }
        }
        val paletteIndex = if (simulator != null &&
            (shell.phase == GamePhase.PLAYING || shell.phase == GamePhase.AUTOMAP)
        ) PaletteShift.index(simulator) else 0
        return fb to paletteIndex
    }

    /** M11 SAF import wizard: validate/classify/plan in core, then
     *  install into filesDir/wads/ under the planned name. */
    fun importWadWizard(bytes: ByteArray, rawName: String?): String {
        val dir = File(filesDir, "wads").apply { mkdirs() }
        val existing = dir.list()?.toSet() ?: emptySet()
        return when (val plan = ImportWizard.plan(bytes, rawName, existing)) {
            is ImportResult.Err -> "Import ${plan.step}: ${plan.message}"
            is ImportResult.Ok -> {
                File(dir, plan.installName).writeBytes(bytes)
                val c = plan.classification
                if (loadWad(bytes)) {
                    "Imported ${plan.installName}: ${c.kind} ${c.gameMode} " +
                        "${c.mapMarkers.size} maps" +
                        (c.chapterHint?.let { " (chapter $it)" } ?: "")
                } else status
            }
        }
    }

    fun quickSave(): String {
        val simulator = sim ?: return "Nothing to save"
        val slots = SaveSlots(File(filesDir, "saves"))
        val error = slots.write(-1, SaveCodec.capture(simulator, shell))
        return error?.toString() ?: "Quicksaved"
    }

    fun quickLoad(): String {
        val slots = SaveSlots(File(filesDir, "saves"))
        return when (val result = slots.read(-1)) {
            is dev.sovereign.nodesengine.game.SaveResult.Err -> "Load error: ${result.error}"
            is dev.sovereign.nodesengine.game.SaveResult.Ok -> {
                val save = result.save
                shell.restoreSave(save.position, save.config)
                if (!startMap(save.mapName, save.seed)) return status
                val simulator = sim ?: return "No simulator"
                // startMap applied carryover; restore exact snapshot over it.
                val error = SaveCodec.apply(save, simulator)
                error?.toString() ?: "Quickloaded ${save.mapName}"
            }
        }
    }

    companion object {
        const val MAX_CATCH_UP_TICS = 4
        val SKILLS = listOf(
            "I'M TOO YOUNG TO DIE", "HEY, NOT TOO ROUGH", "HURT ME PLENTY",
            "ULTRA-VIOLENCE", "NIGHTMARE!",
        )
        val DEFAULT_SETTINGS = CampaignSettings()
    }
}
