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
import dev.sovereign.nodesengine.game.AttractPlayback
import dev.sovereign.nodesengine.game.DemoSettings
import dev.sovereign.nodesengine.game.PackLoader
import dev.sovereign.nodesengine.game.PackManifest
import dev.sovereign.nodesengine.game.ShellEvent
import dev.sovereign.nodesengine.game.UltraDooM
import dev.sovereign.nodesengine.render.DisplayMode
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.CameraInterpolation
import dev.sovereign.nodesengine.render.DeviceProfile
import dev.sovereign.nodesengine.render.DeviceTier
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
    /** UltraDooM demo (WO-D1..D5): baked pack + attract + callbacks. */
    var packManifest: PackManifest? = null
        private set
    private var attractBytes: ByteArray? = null
    private var attract: AttractPlayback? = null
    var onQuit: (() -> Unit)? = null
    var onSettingsChanged: ((DemoSettings) -> Unit)? = null
    val isDemo: Boolean get() = shell.config.demo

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
    /** BLU-class low-end tier (set by shell from memoryClass/cores):
     *  auto RETRO/no-interpolation until user picks a display mode. */
    var deviceTier: DeviceTier = DeviceTier.STANDARD
    /** M11 genealogy state for Sovereign chapters (synthetic /
     *  operator-supplied; sealed counted, never named). */
    var genealogyState: GenealogyState? = null
    /** Previous-tic camera for render interpolation (cosmetic). */
    private var prevCamera: Camera? = null
    // Lane09 perf: toMapData() rebuilds things/linedefs/sidedefs/
    // sectors lists (thousands of objects on big maps) and was called
    // every presentation frame; world state only changes on a tic.
    private var cachedMapData: dev.sovereign.nodesengine.wad.MapData? = null
    private var cachedMapSim: Simulator? = null
    private var cachedMapTic: Int = -1
    private fun mapDataFor(simulator: Simulator): dev.sovereign.nodesengine.wad.MapData {
        val cached = cachedMapData
        if (cached != null && cachedMapSim === simulator &&
            cachedMapTic == simulator.tic) return cached
        val fresh = simulator.toMapData()
        cachedMapData = fresh; cachedMapSim = simulator
        cachedMapTic = simulator.tic
        return fresh
    }
    /** Reused presentation buffers (single render thread). */
    private var frameReuse: FrameBuffer? = null
    private val overlayReuse = FrameBuffer()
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
            // M7/M8/M9: DEHACKED + ID24HACKED auto-apply at ID24
            // compat (gated inside applyTo; strict never here).
            // Multi-WAD: apply EVERY such lump in merged directory
            // order, so a PWAD patch layers over an earlier one
            // instead of lump() silently dropping all but the last.
            for (lump in wad?.lumps.orEmpty()) {
                if (lump.name != "DEHACKED" && lump.name != "ID24HACKED") continue
                val parsed = DehackedParser.parse(lump.data)
                if (parsed is DehResult.Ok) {
                    parsed.patch.applyTo(
                        r, shell.config.profile, CompatLevel.ID24)
                }
            }
        }
        return r
    }

    /** Load a single WAD (public flavor / SAF import path). */
    fun loadWad(bytes: ByteArray): Boolean = loadWads(listOf(bytes))

    /** Load IWAD + PWADs in order, merged later-lumps-win. This is
     *  the Op1 runtime: one merged [WadFile] feeds map, graphics,
     *  audio, DEHACKED/ID24 and music exactly like a single WAD. */
    fun loadWads(wadBytes: List<ByteArray>): Boolean {
        if (wadBytes.isEmpty()) { status = "WAD error: no files"; return false }
        val parsed = ArrayList<WadFile>()
        for (bytes in wadBytes) {
            when (val result = WadParser.parse(bytes)) {
                is WadResult.Ok -> parsed += result.wad
                is WadResult.Err -> {
                    status = "WAD error: ${result.error}"
                    return false
                }
            }
        }
        installWad(WadParser.merge(parsed))
        status = "WAD loaded: ${wad?.lumps?.size} lumps from ${parsed.size} file(s)"
        return true
    }

    private fun installWad(merged: WadFile) {
        wad = merged
        graphics = Graphics(merged)
        audio = AudioEngine(merged, audioSettings)
        sim = null
        lastRegistries = null
    }

    /** WO-D1 + Op1 fail-closed baked pack: manifest roles/order +
     *  hashes verified, every WAD parsed and merged, start map
     *  proven loadable — all before any content is installed.
     *  Failure is fatal, never SAF/a picker. Asset names come from
     *  the manifest; nothing here hardcodes demo.wad. */
    fun loadBakedPack(manifestJson: String, assets: Map<String, ByteArray>): Boolean {
        val loaded = when (val r = PackLoader.load(manifestJson, assets)) {
            is PackLoader.Result.Err -> {
                status = "Pack error: ${r.message}"; return false
            }
            is PackLoader.Result.Ok -> r.loaded
        }
        installWad(loaded.wad)
        attractBytes = loaded.attractBytes
        packManifest = loaded.manifest
        shell.config = shell.config.copy(skill = loaded.manifest.skill)
        refreshSlotLabels()
        status = "UltraDooM ${UltraDooM.VERSION} pack ${loaded.manifest.pack}: " +
            loaded.lumpCounts.joinToString("+") { "${it.first}=${it.second}" } +
            " lumps, ${loaded.overriddenLumps} overridden"
        return true
    }

    fun refreshSlotLabels() {
        val slots = SaveSlots(File(filesDir, "saves"))
        shell.slotOccupied = UltraDooM.SAVE_SLOTS.map { slots.fileFor(it).exists() }
        shell.slotLabels = UltraDooM.SAVE_SLOTS.map { slot ->
            val f = slots.fileFor(slot)
            if (!f.exists()) UltraDooM.slotName(slot) + "  EMPTY"
            else when (val r = slots.read(slot)) {
                is dev.sovereign.nodesengine.game.SaveResult.Ok ->
                    UltraDooM.slotName(slot) + "  " + r.save.mapName +
                        " SKILL " + r.save.config.skill
                is dev.sovereign.nodesengine.game.SaveResult.Err ->
                    UltraDooM.slotName(slot) + "  CORRUPT"
            }
        }
        shell.hasGame = sim != null
    }

    fun saveToSlot(slot: Int): String {
        val simulator = sim ?: return "Nothing to save"
        val error = SaveSlots(File(filesDir, "saves"))
            .write(slot, SaveCodec.capture(simulator, shell))
        refreshSlotLabels()
        return error?.toString() ?: "Saved ${UltraDooM.slotName(slot)}"
    }

    fun loadFromSlot(slot: Int): String {
        val slots = SaveSlots(File(filesDir, "saves"))
        return when (val result = slots.read(slot)) {
            is dev.sovereign.nodesengine.game.SaveResult.Err ->
                "Load error: ${result.error}"
            is dev.sovereign.nodesengine.game.SaveResult.Ok -> {
                val save = result.save
                shell.restoreSave(save.position, save.config)
                if (!startMap(save.mapName, save.seed)) return status
                val simulator = sim ?: return "No simulator"
                val error = SaveCodec.apply(save, simulator)
                refreshSlotLabels()
                error?.toString() ?: "Loaded ${save.mapName}"
            }
        }
    }

    fun applyDemoSettings(settings: DemoSettings, userChosen: Boolean = false) {
        shell.demoSettings = settings
        audioSettings = audioSettings.copy(
            musicVolume = settings.musicVolume, sfxVolume = settings.sfxVolume)
        val requested = displaySettings.copy(
            mode = runCatching { DisplayMode.valueOf(settings.displayMode) }
                .getOrDefault(DisplayMode.HD960), userOverride = userChosen)
        displaySettings = DeviceProfile.settingsFor(deviceTier, requested)
        shell.config = shell.config.copy(skill = settings.skill)
    }

    private fun startAttract() {
        val bytes = attractBytes ?: return
        val playback = AttractPlayback.fromStream(bytes) ?: return
        attract = playback
        shell.config = shell.config.copy(skill = playback.skill)
        startMap(packManifest?.map ?: UltraDooM.DEMO_MAP, playback.seed)
    }

    private fun drainShellEvents() {
        for (event in shell.pollEvents()) when (event) {
            is ShellEvent.SaveSlot -> status = saveToSlot(event.slot)
            is ShellEvent.LoadSlot -> status = loadFromSlot(event.slot)
            is ShellEvent.SettingsChanged -> {
                applyDemoSettings(event.settings, userChosen = true)
                onSettingsChanged?.invoke(event.settings)
            }
            ShellEvent.StartAttract -> startAttract()
            ShellEvent.QuitApp -> onQuit?.invoke()
        }
        shell.hasGame = sim != null
    }

    /** Touch tap normalized 0..1 over the presented frame. */
    fun onTouchTap(nx: Float, ny: Float): Boolean {
        val handled = shell.onTouchTap((nx * 320).toInt(), (ny * 200).toInt())
        drainShellEvents()
        if (shell.phase == GamePhase.PLAYING && sim == null) {
            startMap(packManifest?.map ?: shell.position.mapLumpName(),
                packManifest?.seed ?: 1)
        }
        return handled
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
                GamePhase.SPLASH, GamePhase.TITLE -> {
                    shell.tickTitle(); drainShellEvents()
                }
                GamePhase.ATTRACT -> {
                    val playback = attract
                    val simulator = sim
                    if (playback == null || simulator == null || playback.finished) {
                        attract = null; sim = null
                        shell.onAction(MenuAction.ANY_KEY) // -> TITLE
                    } else {
                        prevCamera = simulator.camera()
                        simulator.tick(playback.next())
                        audio?.let { engine ->
                            engine.consumeSimEvents(simulator)
                            engine.renderToSink(
                                engine.sampleRate / Simulator.TICS_PER_SECOND, audioSink)
                        }
                        if (simulator.levelComplete || playback.finished) {
                            attract = null; sim = null
                            shell.onAction(MenuAction.ANY_KEY)
                        }
                    }
                }
                else -> Unit
            }
        }
        if (tics == MAX_CATCH_UP_TICS) accumulatorNanos = 0 // drop backlog, never spiral
        return tics
    }

    fun onMenuAction(action: MenuAction) {
        val before = shell.phase
        if (before == GamePhase.ATTRACT) { attract = null; sim = null }
        shell.onAction(action)
        drainShellEvents()
        if (before != GamePhase.PLAYING && shell.phase == GamePhase.PLAYING && sim == null) {
            startMap(packManifest?.map ?: shell.position.mapLumpName(),
                packManifest?.seed ?: 1)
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
            val overlay = overlayReuse.also { it.pixels.fill(0) }
            draw(overlay)
            if (vp == Viewport.RETRO) return overlay
            val dst = (frameReuse?.takeIf {
                it.width == vp.width && it.height == vp.height
            } ?: FrameBuffer(vp.width, vp.height)).also {
                it.pixels.fill(0); frameReuse = it
            }
            val rect = Presentation.layout(
                vp.width, vp.height, 320, 200,
                displaySettings.copy(integerScale = false, aspectCorrection = false))
            OverlayScaler.scaleInto(overlay, dst, rect)
            return dst
        }
        val fb = when (shell.phase) {
            GamePhase.SPLASH -> screen { Screens.drawSplash(it) }
            GamePhase.TITLE -> screen { Screens.drawTitle(it, gfx) }
            GamePhase.ATTRACT -> if (simulator == null || gfx == null) {
                screen { Screens.drawTitle(it, gfx) }
            } else {
                Renderer.render(mapDataFor(simulator), gfx, simulator.camera(),
                    skyDefs = lastRegistries?.id24?.skyDefs,
                    tic = simulator.tic, viewport = vp, reuse = frameReuse)
                    .also { frame -> frameReuse = frame;
                    Hud.drawStatusBarAnchored(frame, simulator, gfx)
                    Hud.drawText(frame, 8, 8, "DEMO", Hud.YELLOW, scale = 2)
                }
            }
            GamePhase.MAIN_MENU -> screen {
                Screens.drawMenu(it, if (isDemo) "ULTRADOOM" else "SOVEREIGN NODES", shell.mainMenuItems, shell.menuCursor)
            }
            GamePhase.LOAD_MENU -> screen {
                Screens.drawMenu(it, "LOAD GAME", shell.slotLabels, shell.menuCursor)
            }
            GamePhase.SAVE_MENU -> screen {
                Screens.drawMenu(it, "SAVE GAME", shell.slotLabels, shell.menuCursor)
            }
            GamePhase.SETTINGS -> screen {
                Screens.drawMenu(it, "SETTINGS", shell.demoSettings.rows(), shell.menuCursor)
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
                Screens.drawMenu(it, "QUIT ULTRADOOM?", listOf("YES", "NO"), shell.menuCursor)
            }
            GamePhase.PLAYING, GamePhase.PAUSED, GamePhase.AUTOMAP -> {
                if (simulator == null || gfx == null) {
                    screen { Screens.drawTitle(it, gfx) }
                } else if (shell.phase == GamePhase.AUTOMAP) {
                    (frameReuse?.takeIf {
                        it.width == vp.width && it.height == vp.height
                    } ?: FrameBuffer(vp.width, vp.height)).also { frame ->
                        frame.pixels.fill(0); frameReuse = frame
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
                        mapDataFor(simulator), gfx, camera,
                        skyDefs = lastRegistries?.id24?.skyDefs,
                        tic = simulator.tic,
                        viewport = vp,
                        reuse = frameReuse,
                    ).also { frame -> frameReuse = frame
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
                            if (isDemo) {
                                val overlay = FrameBuffer()
                                Screens.drawMenu(overlay, "PAUSED",
                                    shell.pauseMenuItems, shell.menuCursor)
                                val rect = Presentation.layout(
                                    frame.width, frame.height, 320, 200,
                                    displaySettings.copy(
                                        integerScale = false, aspectCorrection = false))
                                OverlayScaler.scaleInto(overlay, frame, rect)
                            } else {
                                Hud.drawText(
                                    frame, frame.width / 2 - 24, frame.height / 2 - 10,
                                    "PAUSED", Hud.YELLOW, scale = 2)
                            }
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
