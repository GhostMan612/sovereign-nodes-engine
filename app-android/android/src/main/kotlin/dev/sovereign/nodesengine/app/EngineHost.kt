package dev.sovereign.nodesengine.app

import android.util.Log
import dev.sovereign.nodesengine.audio.AudioEngine
import dev.sovereign.nodesengine.audio.AudioSettings
import dev.sovereign.nodesengine.audio.BakedMusicCatalog
import dev.sovereign.nodesengine.audio.SovereignOggDeckPlayer
import dev.sovereign.nodesengine.audio.MusicCatalog
import dev.sovereign.nodesengine.audio.MusInfo
import dev.sovereign.nodesengine.audio.MusInfoResult
import dev.sovereign.nodesengine.audio.MusicChanger
import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.DirectorMath
import dev.sovereign.nodesengine.core.MapBaselineThreat
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.DehResult
import dev.sovereign.nodesengine.core.DehackedParser
import dev.sovereign.nodesengine.core.BoomLumps
import dev.sovereign.nodesengine.core.Id24Lumps
import dev.sovereign.nodesengine.core.ArenaPadInstall
import dev.sovereign.nodesengine.core.ArenaTrial
import dev.sovereign.nodesengine.core.BuildKind
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.installArenaPads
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
import dev.sovereign.nodesengine.game.ViewWeapon
import dev.sovereign.nodesengine.game.WeaponChip
import dev.sovereign.nodesengine.game.SbarRenderer
import dev.sovereign.nodesengine.game.MenuAction
import dev.sovereign.nodesengine.game.PaletteShift
import dev.sovereign.nodesengine.game.AdvanceResult
import dev.sovereign.nodesengine.game.CampaignPosition
import dev.sovereign.nodesengine.game.PlayerCarryover
import dev.sovereign.nodesengine.game.ProductionSaveLoad
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveGame
import dev.sovereign.nodesengine.game.SeamCaller
import dev.sovereign.nodesengine.game.SeamHost
import dev.sovereign.nodesengine.game.SeamHostEvent
import dev.sovereign.nodesengine.game.SeamHostMode
import dev.sovereign.nodesengine.game.SeamHostPrepareResult
import dev.sovereign.nodesengine.game.SeamHostSession
import dev.sovereign.nodesengine.game.Op1MergedHost
import dev.sovereign.nodesengine.game.MergedOperationHost
import dev.sovereign.nodesengine.game.NestedSecretRouting
import dev.sovereign.nodesengine.game.NestedSecretSnapshotChain
import dev.sovereign.nodesengine.math.Angles
import dev.sovereign.nodesengine.game.SeamPhase
import dev.sovereign.nodesengine.game.SeamReadoutScroll
import dev.sovereign.nodesengine.game.StitchBake
import dev.sovereign.nodesengine.game.StitchClusterSpec
import dev.sovereign.nodesengine.game.VirtualSeamTransit
import dev.sovereign.nodesengine.game.SaveSlots
import dev.sovereign.nodesengine.game.Screens
import dev.sovereign.nodesengine.game.AttractPlayback
import dev.sovereign.nodesengine.game.DemoSettings
import dev.sovereign.nodesengine.game.PackLoader
import dev.sovereign.nodesengine.game.PackManifest
import dev.sovereign.nodesengine.game.BakedPack
import dev.sovereign.nodesengine.game.MegaDooMCatalog
import dev.sovereign.nodesengine.game.MegaDooMScreen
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
    /** Virtual-seam transit between missions (SOVEREIGN_EXTENDED
     *  only; VANILLA_STRICT never constructs one). Begun at level
     *  exit, ridden during INTERMISSION/FINALE, entered exactly
     *  once into the next map, and persisted in saves taken inside
     *  the chamber via the SNSV "seam" extension blob. */
    var seam: VirtualSeamTransit? = null
        private set
    /** Seam-host sessions by cluster spec name (Round 17 opening
     *  cluster; Round 19 adds the E1M4+E1M5 rejoin; Round 21 the
     *  E1M6+E1M7 graft; Round 23 the E2M1-E2M4 graft; Round 25
     *  the E2M6+E2M7 Op3 graft; Round 26 the E3M1+E3M2 Op3
     *  final graft -- E1M8/E2M8/E3M8 boss, E1M9/E2M9/E3M9
     *  secret, E2M5 secret-host, and unplanned E3M3 singletons
     *  never get a session): each prepared fail-closed at pack
     *  install (grafted corridors, or host-driven fallback with
     *  denial reasons kept), each independently -- a pack
     *  missing E1M5, E1M7, or an E2/E3 origin still prepares
     *  the others. A session's automap
     *  binding attaches only while its own cluster lump is
     *  running (merged-lump line indices). */
    var seamHosts: Map<String, SeamHostSession> = emptyMap()
        private set

    /** The session whose lump is running, else the opening
     *  cluster's (boot status), else any prepared session. */
    val seamHost: SeamHostSession?
        get() = sim?.map?.name?.let { seamHostForLump(it) }
            ?: seamHosts[StitchBake.op1OpeningSpec().name]
            ?: seamHosts.values.firstOrNull()

    private fun seamHostForLump(lumpName: String): SeamHostSession? =
        seamHosts.values.firstOrNull { it.baked.map.name == lumpName }

    /** R22 lane02 status surface: one honest line per prepared
     *  cluster (GRAFTED corridors=N / HOST-DRIVEN FALLBACK /
     *  no cluster prepared), campaign order. Rendered on the
     *  main/pause menus and the debug HUD readout; the full
     *  denial reasons go to the log via [logSeamStatus]. */
    val seamStatusLines: List<String>
        get() = SeamHost.statusLines(seamHosts.values)

    /** R27 lane B: summary + actual graft denial reason strings
     *  per cluster (wrapped, strip-safe), campaign order. This
     *  is what the menu/pause strips and the debug readout
     *  render -- counts alone (REASONS=2) are not actionable. */
    val seamDetailLines: List<String>
        get() = SeamHost.detailLines(seamHosts.values)

    /** R37 lane02: shared scroll offset over [seamDetailLines]
     *  (Glenn, 21 Dec 2026: readout covered title/pause --
     *  "fine as it is, just needs to be scrollable"; every
     *  line is preserved verbatim, surfaces render bounded
     *  windows). Touch drag on the overlay, keyboard
     *  PgUp/PgDn, and gamepad L1/R1 all move this one offset,
     *  so the overlay and the menu/pause strips stay in step.
     *  Cosmetic only: no playsim/save state. */
    val seamReadout = SeamReadoutScroll()

    /** Scroll the readout by [deltaLines] (touch drag),
     *  clamped to the current detail lines; returns the new
     *  offset for immediate overlay feedback. */
    fun scrollSeamReadout(deltaLines: Int): Int =
        seamReadout.scrollBy(deltaLines, seamDetailLines.size)

    /** Page the readout by whole viewports (keyboard
     *  PgUp/PgDn, gamepad L1/R1), clamped like
     *  [scrollSeamReadout]. */
    fun pageSeamReadout(pages: Int): Int =
        seamReadout.pageBy(pages, seamDetailLines.size)

    /** Log every prepared cluster's mode + evidence (corridor
     *  seam ids / graft denial reasons verbatim). Logging must
     *  never crash or block the host: fail-closed to silence. */
    private fun logSeamStatus(where: String) {
        runCatching {
            for (line in SeamHost.logLines(seamHosts.values)) {
                Log.i(LOG_TAG, "seam-status [$where] $line")
            }
        }
    }

    /** Prepared session routing exactly at [position], if any:
     *  stitch only when its origins are the consecutive campaign
     *  maps starting there ([SeamCaller.routeStartPrepared]). */
    private fun seamHostForPosition(
        position: CampaignPosition,
    ): SeamHostSession? {
        val route = SeamCaller.routeStartPrepared(
            position, seamHosts.values.map { it.baked.spec.origins },
        )
        if (route !is SeamCaller.StartRoute.Stitch) return null
        return seamHosts.values.firstOrNull {
            it.baked.spec.origins == route.origins
        }
    }
    /** Last seam checkpoint origin surfaced by the seam host;
     *  checkpoint saving itself stays an explicit host action. */
    var seamCheckpointOrigin: String? = null
        private set
    /** Merged Op1 lump host state: per-origin first-entry tracker
     *  (key-clear by merged sector range) + snapshot held across
     *  the E1M9 secret detour. Inert unless the merged cluster
     *  (E1M1..E1M5) is the active cluster. */
    private val op1Tracker = Op1MergedHost.Tracker()
    private val op1SnapshotVault =
        Op1MergedHost.SnapshotVault<Simulator.Snapshot>()

    /** Drop merged-Op1 host state (pack install, direct map
     *  start, save load): a stale tracker would suppress key-clear
     *  on a fresh run or wipe a loaded save's keys, a stale vault
     *  would hijack a later E1M4 boundary into an old restore. */
    private fun resetOp1MergedHost() {
        op1Tracker.reset()
        op1SnapshotVault.clear()
        mergedTracker = null
        mergedSecretChain.clear()
    }

    /** Merged-lump snapshot chain held across a secret detour
     *  beyond Op1 (E9M4 across E2M9; Op13 across MAP31 and
     *  the nested MAP32), with the origins entered at the
     *  secret exit so return seeding/key-clear stays exact.
     *  Root frame only carries a snapshot; a nested secret
     *  leg pushes a marker frame so the root survives the
     *  crossing untouched, and either return (depth 1 or 2)
     *  unwinds it exactly once. Cleared wherever the Op1
     *  vault is. */
    private val mergedSecretChain =
        NestedSecretSnapshotChain<Simulator.Snapshot>(maxDepth = 2)

    /** Validated OPSEAMS registration of the installed pack's
     *  merged lump, parsed once per pack install. Null = no
     *  merged lump (or OPSEAMS disagrees): merged host routing
     *  stays inert and E9M1, if present, is a plain map. */
    private var op1Spec: Op1MergedHost.Spec? = null
    private var op1SpecParsedFor: WadFile? = null

    private fun op1MergedSpec(): Op1MergedHost.Spec? {
        val currentWad = wad ?: return null
        if (op1SpecParsedFor !== currentWad) {
            op1SpecParsedFor = currentWad
            op1Spec = currentWad.lump("OPSEAMS")?.data
                ?.let { Op1MergedHost.parseOpseams(it) }
        }
        return op1Spec
    }

    /** True when [mapName] is the OPSEAMS-registered merged lump. */
    private fun isOp1MergedMap(mapName: String): Boolean =
        mapName.equals(Op1MergedHost.MERGED_MAP_NAME, ignoreCase = true) &&
            op1MergedSpec() != null

    /**
     * Bind the running merged lump as the active cluster and
     * attach its automap masking. Campaign position must be
     * E1M1 (fresh entry) or E1M4 (secret return / mid-lump
     * save); [GameShell.beginCluster] refuses anything else and
     * the lump then plays unbound. [enteredOrigins] seeds the
     * automap reveal for origins already entered.
     */
    private fun bindOp1MergedMap(
        simulator: Simulator,
        enteredOrigins: Collection<String> = emptyList(),
    ): Boolean {
        val spec = op1MergedSpec() ?: return false
        if (!shell.beginCluster(
                Op1MergedHost.origins, Op1MergedHost.MERGED_MAP_NAME)) {
            return false
        }
        automap.stitch = Op1MergedHost.automapBinding(
            simulator.map, spec, enteredOrigins)
        return true
    }
    /** Merged Op2 lumps (E9M2/E9M3): validated OPSEAM2/OPSEAM3
     *  registrations parsed once per pack install, plus the
     *  active lump's first-entry tracker. Null spec = lump not
     *  registered in this pack: it plays as a plain single map
     *  and campaign boundaries enter the single origins. */
    private var mergedSpecs: Map<String, MergedOperationHost.Spec?> =
        emptyMap()
    private var mergedSpecsParsedFor: WadFile? = null
    private var mergedTracker: MergedOperationHost.Tracker? = null

    private fun mergedSpec(
        definition: MergedOperationHost.Definition,
    ): MergedOperationHost.Spec? {
        val currentWad = wad ?: return null
        if (mergedSpecsParsedFor !== currentWad) {
            mergedSpecsParsedFor = currentWad
            mergedSpecs = MergedOperationHost.definitions.associate {
                it.mapName to currentWad.lump(it.infoLump)?.data
                    ?.let { bytes ->
                        MergedOperationHost.parseFacts(bytes, it)
                    }
            }
        }
        return mergedSpecs[definition.mapName]
    }

    /** Registered merged lump for [mapName] (E9M2/E9M3), or null. */
    private fun mergedDefinitionForMap(
        mapName: String,
    ): MergedOperationHost.Definition? =
        MergedOperationHost.definitionForMap(mapName)
            ?.takeIf { mergedSpec(it) != null }

    /** Registered merged lump starting at origin [mapName]
     *  (E1M6 -> E9M2, E2M1 -> E9M3), or null. */
    private fun mergedDefinitionForFirstOrigin(
        mapName: String,
    ): MergedOperationHost.Definition? =
        MergedOperationHost.definitionForFirstOrigin(mapName)
            ?.takeIf { mergedSpec(it) != null }

    /** First origin whose music plays through a merged lump
     *  (E9M1 -> E1M1, E9M2 -> E1M6, E9M3 -> E2M1), or null when
     *  [mapName] is not a registered merged lump. */
    private fun mergedMusicOrigin(mapName: String): String? = when {
        isOp1MergedMap(mapName) -> Op1MergedHost.origins.first()
        else -> mergedDefinitionForMap(mapName)?.origins?.first()
    }

    /**
     * Bind a running merged Op2 lump as the active cluster and
     * attach its automap masking; campaign position must be the
     * lump's first origin ([GameShell.beginCluster] refuses
     * anything else and the lump then plays unbound).
     * [enteredOrigins] seeds tracker + automap reveal.
     */
    private fun bindMergedMap(
        simulator: Simulator,
        definition: MergedOperationHost.Definition,
        enteredOrigins: Collection<String> = emptyList(),
    ): Boolean {
        val spec = mergedSpec(definition) ?: return false
        if (!shell.beginCluster(definition.origins, definition.mapName)) {
            return false
        }
        mergedTracker = MergedOperationHost.Tracker(definition).also {
            it.markEntered(*enteredOrigins.toTypedArray())
        }
        automap.stitch = MergedOperationHost.automapBinding(
            simulator.map, spec, enteredOrigins)
        return true
    }

    private var lastRegistries: EngineRegistries? = null
    /** ArenaPad trials by padId (Round3 production caller). Owned
     *  here, not by registries: registries rebuild per map, trial
     *  progress must survive map builds. Empty until a pack
     *  declares a pad AND the permission gate passes. */
    var arenaTrials: Map<String, ArenaTrial> = emptyMap()
        private set
    /** Last ArenaPad gate denial; buildSimulator fails closed on it. */
    private var arenaPadDenial: String? = null
    /** Trials from the candidate build, adopted on commit only. */
    private var pendingArenaTrials: Map<String, ArenaTrial> = emptyMap()
    private var musicChanger: MusicChanger? = null
    var status: String = "No WAD loaded"
        private set
    /** UltraDooM demo (WO-D1..D5): baked pack + attract + callbacks. */
    var packManifest: PackManifest? = null
        private set
    /** MegaDooM baked catalog (Round 4) + host asset supplier.
     *  The supplier is given a catalog entry and returns exactly
     *  that entry's baked assets (name -> bytes); it is the only
     *  asset source MegaDooM selection can reach. No picker/SAF. */
    var megaCatalog: MegaDooMCatalog? = null
        private set
    private var megaAssets: ((BakedPack) -> Map<String, ByteArray>)? = null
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
        set(value) {
            field = value; audio?.settings = value
            // Focus-loss / lifecycle pause must reach Deck A
            // immediately, not on next render (advance() does not
            // run while the activity is paused).
            syncDeckOutput()
        }

    /** Push mute/pause/volume to the stream deck. Audible only in
     *  play/attract phases: pause menu, intermission, finale and
     *  title freeze Deck A exactly as the classic deck freezes
     *  (it is not rendered outside play), never blaring over them. */
    fun syncDeckOutput() {
        val audible = shell.phase == GamePhase.PLAYING ||
            shell.phase == GamePhase.AUTOMAP ||
            shell.phase == GamePhase.ATTRACT
        audio?.deckRouter?.setOutput(
            audioSettings.muted,
            paused || audioSettings.paused || !audible,
            audioSettings.musicVolume,
        )
    }

    /** Activity destroy: stop both decks. */
    fun shutdownMusic() {
        audio?.stopDecks()
        streamDeck?.stop(); streamDeck = null
        musicCatalog = null
    }

    /** Dual deck: baked Hodges catalog + sovereign OGG pull deck
     *  (round 5, on-bus; replaces the MediaPlayer route).
     *  Null catalog = legacy classic-only music (no router). */
    private var musicCatalog: BakedMusicCatalog? = null
    private var streamDeck: SovereignOggDeckPlayer? = null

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
    /** R72 WEAPON chip, R74: state lives in engine-core WeaponChip.
     *  renderFrame (sim thread) publishes an immutable snapshot;
     *  the UI-thread tap below reads only that snapshot, never the
     *  simulator's live mutable ownedWeapons set. */
    private val weaponChip = WeaponChip()

    /**
     * Slot the touch WEAPON chip should request next: the next
     * OWNED weapon in cycle order (WeaponCycle), wrapping, never an
     * unowned slot — the old chip derived the slot from the input
     * field ticCmd() resets every tic, so every tap asked for slot 1
     * (fist) and the button looked dead. Same-slot pairs are
     * separate stops; requesting the current slot toggles within it
     * via the simulator's press-edge detection. 0 = no sim / nothing
     * owned, request no switch.
     */
    fun nextWeaponSlotRequest(): Int = weaponChip.requestSlot()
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

    fun registries(): EngineRegistries = registries(
        shell.config.profile, shell.config.effectiveMode, commitShell = true)

    /** [commitShell]=false builds candidate registries for a load
     *  without mutating the live shell until the load succeeds. */
    private fun registries(
        profile: EngineProfile,
        mode: CampaignMode,
        commitShell: Boolean,
    ): EngineRegistries {
        val r = EngineRegistries()
        VanillaContent.registerInto(r)
        BoomContent.registerInto(r)
        if (profile == EngineProfile.SOVEREIGN_EXTENDED) {
            SovereignContent.registerInto(r)
            // M9: ID24 JSON/UMAPINFO lumps into registries; shell
            // attract/campaign overrides follow DEMOLOOP/UMAPINFO.
            wad?.let { currentWad ->
                Id24Lumps.loadInto(currentWad, r)
                // Boom ANIMATED/SWITCHES (lane06): parsed here,
                // consumed only when Boom features are active.
                BoomLumps.loadInto(currentWad, r)
                if (commitShell) {
                    shell.demoLoop = r.id24.demoLoop
                    shell.umapInfo = r.id24.umapInfo
                }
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
                        r, profile, CompatLevel.ID24)
                }
            }
        }
        // ArenaPad production caller (Round3): LAST, so the 3110-3112
        // preflight sees Vanilla/Boom/Sovereign/ID24/DEHACKED claims.
        // Gate first, register last; denial registers nothing and
        // buildSimulator fails the map build closed. No pads declared
        // today = NoPads/Inert, registries unchanged. Personal baked
        // build; a distributable flavor must pass DISTRIBUTABLE here.
        when (val install = installArenaPads(
            r, profile, mode, build = BuildKind.PERSONAL)) {
            is ArenaPadInstall.Denied -> {
                arenaPadDenial = install.reasons.joinToString("; ")
                pendingArenaTrials = emptyMap()
            }
            is ArenaPadInstall.Installed -> {
                arenaPadDenial = null
                pendingArenaTrials = install.trials
            }
            ArenaPadInstall.Inert, ArenaPadInstall.NoPads -> {
                arenaPadDenial = null
                pendingArenaTrials = emptyMap()
            }
        }
        return r
    }

    private fun installWad(merged: WadFile) {
        // Old deck belongs to the old pack/engine: never let it
        // outlive its catalog.
        streamDeck?.stop(); streamDeck = null
        musicCatalog = null
        wad = merged
        graphics = Graphics(merged)
        audio = AudioEngine(merged, audioSettings)
        sim = null
        seam = null
        seamHosts = emptyMap()
        seamCheckpointOrigin = null
        resetOp1MergedHost()
        shell.endCluster()
        automap.stitch = null
        lastRegistries = null
        arenaTrials = emptyMap()
        arenaPadDenial = null
        pendingArenaTrials = emptyMap()
    }

    /** WO-D1 + Op1 fail-closed baked pack: manifest roles/order +
     *  hashes verified, every WAD parsed and merged, start map
     *  proven loadable — all before any content is installed.
     *  Failure is fatal, never a picker. Asset names come from
     *  the manifest; nothing here hardcodes demo.wad. */
    fun loadBakedPack(manifestJson: String, assets: Map<String, ByteArray>): Boolean {
        val loaded = when (val r = PackLoader.load(manifestJson, assets)) {
            is PackLoader.Result.Err -> {
                status = "Pack error: ${r.message}"; return false
            }
            is PackLoader.Result.Ok -> r.loaded
        }
        installLoadedPack(loaded)
        return true
    }

    /** Install a hash-verified baked pack (single-pack boot and
     *  MegaDooM selection share this exact path). */
    private fun installLoadedPack(loaded: PackLoader.Loaded) {
        installWad(loaded.wad)
        // Dual deck attaches only with a usable baked Hodges
        // catalog; otherwise legacy classic-full music stands.
        val catalog = BakedMusicCatalog(loaded.musicAssets)
        if (catalog.availableLumps.isNotEmpty()) {
            musicCatalog = catalog
            // Sovereign decoder on the engine bus, fail-closed:
            // a refused track (unsupported/rate/decode) slews to
            // classic-full via the router; no off-bus fallback.
            // Expected rate = engine rate (no resampler).
            val deck = SovereignOggDeckPlayer(
                catalog,
                expectedSampleRate = audio?.sampleRate
                    ?: AudioEngine.DEFAULT_SAMPLE_RATE,
            )
            streamDeck = deck
            audio?.attachStreamDeck(deck, streamLumpAvailable = catalog::isAvailable)
        }
        attractBytes = loaded.attractBytes
        packManifest = loaded.manifest
        // Seam-host prepare (Round 17 opening, Round 19 rejoin,
        // Round 21 E1M6+E1M7, Round 23 E2M1-E2M4):
        // graft fail-closed over the baked pack's own maps; a pack
        // without a cluster's maps simply has no session for it.
        // Never blocks pack install.
        prepareCampaignClusters()
        shell.config = shell.config.copy(skill = loaded.manifest.skill)
        refreshSlotLabels()
        status = "UltraDooM ${UltraDooM.VERSION} pack ${loaded.manifest.pack}: " +
            loaded.lumpCounts.joinToString("+") { "${it.first}=${it.second}" } +
            " lumps, ${loaded.overriddenLumps} overridden" +
            seamHosts.values.joinToString("") { session ->
                when (session.mode) {
                    SeamHostMode.GRAFTED ->
                        "; ${session.baked.spec.name} corridors " +
                            "grafted (${session.corridors.size})"
                    SeamHostMode.VOID_AIRLOCK ->
                        "; ${session.baked.spec.name} seam void " +
                            "airlock (host-assisted, not grafted)"
                    SeamHostMode.MIXED ->
                        "; ${session.baked.spec.name} seam mixed " +
                            "grafted/airlock/fallback (see status)"
                    SeamHostMode.HOST_DRIVEN_FALLBACK ->
                        "; ${session.baked.spec.name} seam " +
                            "host-driven fallback (graft denied)"
                }
            }
        logSeamStatus("pack-install")
    }

    /** MegaDooM (Round 4): install the baked catalog + screen.
     *  [activeId] is the pack already installed at boot (catalog
     *  default, or the legacy single pack wrapped as one entry). */
    fun installMegaDooMCatalog(
        catalog: MegaDooMCatalog,
        activeId: String,
        assetsFor: (BakedPack) -> Map<String, ByteArray>,
    ) {
        megaCatalog = catalog
        megaAssets = assetsFor
        shell.megaDooMScreen = MegaDooMScreen(catalog, activeId)
    }

    /** MegaDooM selection: resolve [id] in the baked catalog,
     *  read exactly that entry's baked assets via the host
     *  supplier, hash-verify through PackLoader, install only on
     *  success. Any failure keeps the current pack and reports
     *  back to the catalog screen — never a picker fallback. */
    fun selectBakedPack(id: String): Boolean {
        val catalog = megaCatalog
        val supplier = megaAssets
        if (catalog == null || supplier == null) {
            status = "MegaDooM: no baked catalog"
            shell.onBakedPackFailed(status)
            return false
        }
        val pack = when (val r = catalog.select(id)) {
            is MegaDooMCatalog.SelectResult.Err -> {
                status = "MegaDooM: ${r.message}"
                shell.onBakedPackFailed(status)
                return false
            }
            is MegaDooMCatalog.SelectResult.Ok -> r.pack
        }
        val assets = try {
            supplier(pack)
        } catch (e: Exception) {
            status = "MegaDooM: baked assets unreadable for '${pack.id}': ${e.message}"
            shell.onBakedPackFailed(status)
            return false
        }
        return when (val r = catalog.load(id, assets)) {
            is PackLoader.Result.Err -> {
                status = "MegaDooM: ${r.message}"
                shell.onBakedPackFailed(status)
                false
            }
            is PackLoader.Result.Ok -> {
                installLoadedPack(r.loaded)
                shell.onBakedPackLoaded(id)
                true
            }
        }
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
            .write(slot, ProductionSaveLoad.capture(simulator, shell, seam))
        refreshSlotLabels()
        return error?.toString() ?: "Saved ${UltraDooM.slotName(slot)}"
    }

    fun loadFromSlot(slot: Int): String {
        val slots = SaveSlots(File(filesDir, "saves"))
        return when (val result = slots.read(slot)) {
            is dev.sovereign.nodesengine.game.SaveResult.Err ->
                "Load error: ${result.error}"
            is dev.sovereign.nodesengine.game.SaveResult.Ok ->
                loadSave(result.save)
        }
    }

    /**
     * Atomic production load: validate (incl. seam blob), build a
     * candidate simulator from the save's own config/position/
     * carryover, apply the snapshot into the candidate — and only
     * then commit shell, simulator, seam, and music. Any failure
     * leaves the running game exactly as it was.
     */
    private fun loadSave(save: SaveGame): String {
        val prepared = when (val r = ProductionSaveLoad.prepare(save)) {
            is ProductionSaveLoad.Result.Err -> return "Load error: ${r.error}"
            is ProductionSaveLoad.Result.Ok -> r.prepared
        }
        // Cluster save (Round 18): the save's map is the merged
        // lump name, which no WAD directory carries; rebuild from
        // the prepared seam-host lump instead. SNSV format is
        // untouched (v15): mapName + first-origin position are
        // already the routing key. No prepared cluster (different
        // pack) fails closed through the single-map path below.
        val clusterSession = seamHostForLump(save.mapName) ?: run {
            // Cluster save whose cluster was not prepared at pack
            // install (denied then, or pack swapped): prepare that
            // exact spec on demand; denial falls through to the
            // single-map path, which fails closed on the lump name.
            SeamCaller.campaignClusterSpecs()
                .firstOrNull { it.name == save.mapName }
                ?.let { spec ->
                    if (prepareStitchCluster(spec)) {
                        seamHostForLump(save.mapName)
                    } else {
                        null
                    }
                }
        }
        val candidate = if (clusterSession != null) {
            buildSimulatorForMap(
                clusterSession.baked.map,
                clusterSession.baked.spec.origins.first(),
                save.seed,
                save.config.copy(demo = shell.config.demo),
                save.position,
                prepared.carryover,
                sectorExitSuppressed =
                    clusterSession.sectorExitSuppressed,
            )
        } else {
            buildSimulator(
                save.mapName, save.seed,
                config = save.config.copy(demo = shell.config.demo),
                position = save.position,
                carryover = prepared.carryover,
            )
        } ?: return status
        SaveCodec.apply(save, candidate.simulator)?.let {
            return "Load error: $it"
        }
        ProductionSaveLoad.commit(shell, prepared)
        commitSimulator(candidate)
        resetOp1MergedHost()
        // Mid-lump save: seed entered origins up to the player's
        // origin so load does not key-clear the save's held keys;
        // later first entries still clear.
        if (clusterSession != null &&
            Op1MergedHost.isMergedCluster(
                clusterSession.baked.spec.origins)) {
            val here = Op1MergedHost.originForSector(
                candidate.simulator.playerSector)
            if (here != null) {
                op1Tracker.markEntered(
                    *Op1MergedHost.origins
                        .take(Op1MergedHost.origins.indexOf(here) + 1)
                        .toTypedArray())
            }
        }
        // Mid-merged-lump save (E9M1 in the pack directory, no
        // seam session): rebind the merged cluster and seed
        // entered origins up to the player's origin, same
        // no-key-clear-on-load rule as the session path above.
        var mergedBound = false
        // Mid-merged-lump save (E9M2/E9M3 in the pack directory):
        // same rebind + seed-entered rule as E9M1 below.
        val mergedSaveDef = if (clusterSession == null) {
            mergedDefinitionForMap(save.mapName)
        } else {
            null
        }
        if (mergedSaveDef != null) {
            val here = mergedSaveDef.originForSector(
                candidate.simulator.playerSector)
            val entered = if (here != null) {
                mergedSaveDef.origins.take(
                    mergedSaveDef.origins.indexOf(here) + 1)
            } else {
                emptyList()
            }
            mergedBound = bindMergedMap(
                candidate.simulator, mergedSaveDef, entered)
        }
        if (!mergedBound && clusterSession == null &&
            isOp1MergedMap(save.mapName)) {
            val here = Op1MergedHost.originForSector(
                candidate.simulator.playerSector)
            val entered = if (here != null) {
                Op1MergedHost.origins.take(
                    Op1MergedHost.origins.indexOf(here) + 1)
            } else {
                emptyList()
            }
            mergedBound = bindOp1MergedMap(candidate.simulator, entered)
            if (mergedBound) {
                op1Tracker.markEntered(*entered.toTypedArray())
            }
        }
        // Rebind the cluster only if the restored position is its
        // first origin (mid-cluster save); an intermission save
        // taken after the cluster exit stays unbound, its boundary
        // already consumed and carried by the seam transit.
        if (!mergedBound && (clusterSession == null ||
            !shell.beginCluster(
                clusterSession.baked.spec.origins,
                clusterSession.baked.map.name,
            ))
        ) {
            shell.endCluster()
        }
        seam = prepared.seam
        refreshSlotLabels()
        status = prepared.seam?.let { "Loaded seam ${it.fromMap} -> ${it.toMap}" }
            ?: "Loaded ${save.mapName}"
        return status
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
            is ShellEvent.SelectBakedPack -> selectBakedPack(event.id)
            ShellEvent.StartAttract -> startAttract()
            ShellEvent.QuitApp -> onQuit?.invoke()
        }
        shell.hasGame = sim != null
    }

    /** Touch tap normalized 0..1 over the presented frame. */
    fun onTouchTap(nx: Float, ny: Float): Boolean {
        if (shell.phase == GamePhase.INTERMISSION ||
            shell.phase == GamePhase.FINALE) {
            onMenuAction(MenuAction.CONFIRM)
            return true
        }
        val beforeTap = shell.phase
        val handled = shell.onTouchTap((nx * 320).toInt(), (ny * 200).toInt())
        drainShellEvents()
        if (shell.phase == GamePhase.PLAYING &&
            (sim == null || beforeTap == GamePhase.SKILL_SELECT)) {
            startCampaignEntry()
        }
        return handled
    }

    /** Candidate simulator + its music/registries, built without
     *  mutating shell/sim/music so loads can fail atomically. */
    private class BuiltMap(
        val simulator: Simulator,
        val regs: EngineRegistries,
        val changer: MusicChanger,
        val mapName: String,
        val profile: EngineProfile,
        val arenaTrials: Map<String, ArenaTrial> = emptyMap(),
    )

    private fun buildSimulator(
        mapName: String,
        seed: Int,
        config: FrontDoorConfig,
        position: CampaignPosition,
        carryover: PlayerCarryover,
        directorCarryIn: Int = 0,
    ): BuiltMap? {
        val currentWad = wad ?: run { status = "No WAD loaded"; return null }
        return when (val result = MapLoader.load(currentWad, mapName)) {
            is MapResult.Ok -> buildSimulatorForMap(
                result.map, mapName, seed, config, position, carryover,
                directorCarryIn)
            is MapResult.Err -> {
                status = "Map error: ${result.error}"
                null
            }
        }
    }

    /** Build a simulator over an already-loaded [map] (single map
     *  or stitched cluster lump). [mapName] keys music/UMAPINFO. */
    private fun buildSimulatorForMap(
        map: dev.sovereign.nodesengine.wad.MapData,
        mapName: String,
        seed: Int,
        config: FrontDoorConfig,
        position: CampaignPosition,
        carryover: PlayerCarryover,
        directorCarryIn: Int = 0,
        sectorExitSuppressed: Set<Int> = emptySet(),
    ): BuiltMap? {
        val currentWad = wad ?: run { status = "No WAD loaded"; return null }
        return run {
                val regs = registries(
                    config.profile, config.effectiveMode, commitShell = false)
                // ArenaPad gate denial fails the build closed: no
                // simulator, no partial registry, status says why.
                arenaPadDenial?.let { denial ->
                    status = "ArenaPad denied: $denial"
                    return null
                }
                val simulator = Simulator(
                    map, regs, seed,
                    skill = config.skill,
                    profile = config.profile,
                    settings = config.settings,
                    chapterIndex = position.chapterIndex,
                    compatLevel = CompatLevel.ID24,
                    umapInfo = regs.id24.umapInfo?.mapNamed(mapName),
                    // Merged lump music keys on E1M1 (see
                    // commitSimulator); MUSINFO return-to-default
                    // must land on the same existing lump.
                    defaultMusicLump = MusicCatalog.lumpForMap(
                        mergedMusicOrigin(map.name) ?: mapName),
                    musicLumpExists = { name -> currentWad.has(name) },
                    genealogyState = genealogyState,
                    // DirectorZones production path: brutal-but-fair
                    // auto zones in Simulator; finale/branch named
                    // elite named by campaign position. Inert unless
                    // profile+mode enable the director.
                    directorNamedEliteName = position.namedElite(),
                    directorNgPlusTier =
                        if (position.newGamePlus) 1 else 0,
                    // Carry consumption (lane07): recorded previous-
                    // map exit carry; inert unless director-active.
                    directorCarryIn = directorCarryIn,
                    // R35: sector-special-11 seam triggers are
                    // host-owned in a stitched lump; empty for
                    // single maps (authored exit fires).
                    sectorExitSuppressed = sectorExitSuppressed,
                    // Boss levels inside a merged lump: whose
                    // rooms, which numbers (E9M7 bars are 5666).
                    bossRegions = MergedOperationHost
                        .definitionForMap(map.name)
                        ?.let { mergedSpec(it) }?.bossRegions
                        ?: emptyList(),
                    // Boss-death advance gate (MAP30 shape): from
                    // the definition alone, NOT gated on mergedSpec
                    // registration -- a bare lump whose facts are
                    // absent/malformed plays as a plain single map
                    // but must still complete on the boss's death
                    // (generic advance; the registered lump rebases
                    // from the boss origin). Singleton MAP30 needs
                    // no gate here; the simulator arms it by name.
                    bossDeathGate = MergedOperationHost
                        .definitionForMap(map.name)
                        ?.bossDeathGate(),
                )
                simulator.applyCarryover(
                    carryover.health, carryover.armor, carryover.armorType,
                    carryover.backpack, carryover.ammo, carryover.weapons,
                    carryover.currentWeapon,
                )
                // M5/M7: map music from catalog; MUSINFO changers
                // (14100+) switch after the documented 30-tic delay.
                val defaultLump = MusicCatalog.lumpForMap(
                    mergedMusicOrigin(map.name) ?: mapName)
                val musInfo = (MusInfo.fromWad(currentWad) as? MusInfoResult.Ok)?.info
                BuiltMap(simulator, regs, MusicChanger(
                    musInfo, mapName, defaultLump, simulator.musicChangersBySector,
                ), mapName, config.profile, pendingArenaTrials)
        }
    }

    /**
     * Prepare every campaign cluster (Round 19: opening
     * E1M1+E1M2+E1M3 and rejoin E1M4+E1M5; Round 21 adds
     * E1M6+E1M7; Round 23 adds E2M1-E2M4; Round 25 adds
     * E2M6+E2M7; Round 26 adds E3M1+E3M2) from the installed
     * baked pack, each
     * independently fail-closed. Returns how many clusters are
     * prepared; a denied/missing cluster never unprepares the
     * others and never blocks pack install or play
     * (its maps start single-map instead).
     */
    fun prepareCampaignClusters(): Int {
        for (spec in SeamCaller.campaignClusterSpecs()) {
            prepareStitchCluster(spec)
        }
        return seamHosts.size
    }

    /**
     * Prepare the seam host over [spec] from the installed baked
     * pack's maps (Round 17; per-spec since Round 19). Missing
     * maps clear only this spec's session (pack has no such
     * cluster); bake denial keeps this spec's previous session
     * and reports in [status]. Other clusters are untouched
     * either way. Graft denial is not a failure -- the session
     * carries the host-driven fallback.
     */
    fun prepareStitchCluster(
        spec: StitchClusterSpec = StitchBake.op1OpeningSpec(),
    ): Boolean {
        val currentWad = wad ?: run { status = "No WAD loaded"; return false }
        val maps = mutableMapOf<String, dev.sovereign.nodesengine.wad.MapData>()
        for (origin in spec.origins) {
            val loaded = MapLoader.load(currentWad, origin)
            if (loaded !is MapResult.Ok) {
                // Pack without this cluster (e.g. MegaDooM entry):
                // no session for it, no status pollution at boot,
                // and no clobbering the other prepared cluster.
                seamHosts = seamHosts - spec.name
                return false
            }
            maps[origin] = loaded.map
        }
        return when (val result = SeamHost.prepareBaked(spec, maps)) {
            is SeamHostPrepareResult.Denied -> {
                status = "Seam host denied (${spec.name}): " +
                    result.reasons.firstOrNull().orEmpty()
                runCatching {
                    Log.i(LOG_TAG, "seam-status [prepare] " +
                        "SEAM ${spec.name}: DENIED - " +
                        result.reasons.joinToString("; "))
                }
                false
            }
            is SeamHostPrepareResult.Ready -> {
                seamHosts = seamHosts + (spec.name to result.session)
                runCatching {
                    Log.i(LOG_TAG, "seam-status [prepare] " +
                        result.session.logLine())
                }
                true
            }
        }
    }

    /**
     * The prepared session routing at [position], preparing its
     * cluster on demand when pack-install preparation did not
     * (pack swapped, earlier denial). Null -- fail closed to
     * single-map -- when no cluster starts at [position] or its
     * preparation denies.
     */
    private fun preparedClusterFor(
        position: CampaignPosition,
    ): SeamHostSession? {
        seamHostForPosition(position)?.let { return it }
        val spec = SeamCaller.specForPosition(position) ?: return null
        if (!prepareStitchCluster(spec)) return null
        return seamHostForPosition(position)
    }

    /**
     * Start playing the prepared stitched cluster lump itself.
     * Campaign/menu entry routes here via [startCampaignEntry]
     * when the position is the cluster's first origin (Round 18);
     * explicit host entry remains. Attaches the seam automap
     * binding, drops any virtual seam transit, binds the shell
     * cluster (exit advance rebases to the final origin), and
     * observes the spawn position. Real-pack / device acceptance
     * of this path is UNTESTED.
     */
    fun startStitchCluster(
        seed: Int = 1,
        session: SeamHostSession? = null,
    ): Boolean {
        // Explicit session (campaign routing) wins; otherwise the
        // cluster starting at the campaign position (prepared on
        // demand), else the legacy explicit-entry session.
        val session = session ?: preparedClusterFor(shell.position)
            ?: seamHost ?: run {
                if (!prepareStitchCluster()) return false
                seamHost ?: return false
            }
        val built = buildSimulatorForMap(
            session.baked.map, session.baked.spec.origins.first(), seed,
            shell.config, shell.position, shell.carryover,
            directorCarryIn = shell.directorCarryIn,
            sectorExitSuppressed = session.sectorExitSuppressed,
        ) ?: return false
        commitSimulator(built)
        seam = null
        // Bind for cluster-exit advance; refuses (legacy
        // single-step exit) when the campaign position is not the
        // cluster's first origin -- explicit entry outside the
        // campaign never silently rewrites the position. Refusal
        // must clear any stale binding/latch (e.g. explicit call
        // during intermission after this lump's cluster exit):
        // ignoring the Boolean would let the previous boundary's
        // latch swallow this run's exit as AlreadyAdvanced.
        if (!shell.beginCluster(
                session.baked.spec.origins, session.baked.map.name,
            )
        ) {
            shell.endCluster()
        } else if (Op1MergedHost.isMergedCluster(
                session.baked.spec.origins) &&
            shell.position.mapIndex == 0) {
            // Fresh merged run: first-entry duties start over.
            resetOp1MergedHost()
        }
        applySeamHostEvents(
            built.simulator,
            session.onPlayerAt(
                built.simulator.xUnits.toInt(),
                built.simulator.yUnits.toInt(),
                built.simulator.health),
        )
        status = when (session.mode) {
            SeamHostMode.GRAFTED ->
                "Playing ${session.baked.spec.name} (seam corridors grafted)"
            SeamHostMode.VOID_AIRLOCK ->
                "Playing ${session.baked.spec.name} (seam void " +
                    "airlock, host-assisted, not grafted)"
            SeamHostMode.MIXED ->
                "Playing ${session.baked.spec.name} (seam mixed " +
                    "grafted/airlock/fallback)"
            SeamHostMode.HOST_DRIVEN_FALLBACK ->
                "Playing ${session.baked.spec.name} (seam host-driven fallback)"
        }
        logSeamStatus("cluster-start")
        return true
    }

    /** Apply seam-host duties to the running simulator: fallback
     *  teleport, key reset, checkpoint surfacing. No-op unless
     *  the simulator is running the session's lump. */
    private fun applySeamHostEvents(
        simulator: Simulator,
        events: List<SeamHostEvent>,
    ) {
        val session = seamHostForLump(simulator.map.name) ?: return
        for (event in events) {
            when (event.kind) {
                SeamHostEvent.Kind.HOST_DRIVEN_CROSSING,
                SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED,
                SeamHostEvent.Kind.VOID_AIRLOCK_EXITED -> {
                    val lx = event.landingX ?: continue
                    val ly = event.landingY ?: continue
                    simulator.xRaw = lx shl 16
                    simulator.yRaw = ly shl 16
                    simulator.momXRaw = 0
                    simulator.momYRaw = 0
                    // Virtual crossings set facing too (secret
                    // exit/return landings carry landingAngle).
                    event.landingAngle?.let {
                        simulator.angle = Angles.fromDegrees(it.toDouble())
                    }
                    applySeamHostEvents(
                        simulator,
                        session.onPlayerAt(lx, ly, simulator.health))
                }
                SeamHostEvent.Kind.ORIGIN_ENTERED -> {
                    if (event.keyReset) {
                        simulator.keysHeld.clear()
                        simulator.keyKindsHeld.clear()
                    }
                    if (event.checkpoint) {
                        seamCheckpointOrigin = event.origin
                        status = "Seam checkpoint: ${event.origin}"
                    }
                }
                SeamHostEvent.Kind.SEAM_APPROACHED,
                SeamHostEvent.Kind.CORRIDOR_ENTERED -> Unit
            }
        }
    }

    /** Merged Op1 first-entry duties by merged sector range:
     *  key-clear + checkpoint + automap reveal exactly once per
     *  origin; hall sectors belong to no origin (tracker keeps
     *  previous). Music is not changed here: one track (E1M1's)
     *  plays through the whole merged lump. */
    private fun applyOp1MergedSector(simulator: Simulator) {
        // Merged Op2 lump: same first-entry duties by its own
        // sector ranges (key-clear + checkpoint + automap
        // reveal once per origin; join sectors keep origin).
        // Map-name check too: stitch clusters share these origin
        // lists, and their duties belong to the seam host.
        val mergedDef = MergedOperationHost.definitionForOrigins(
            shell.activeClusterOrigins)?.takeIf {
            simulator.map.name.equals(it.mapName, ignoreCase = true)
        }
        if (mergedDef != null) {
            val tracker = mergedTracker?.takeIf {
                it.definition == mergedDef
            } ?: return
            val event = tracker.onSector(simulator.playerSector)
                ?: return
            if (event.keyClear) {
                simulator.keysHeld.clear()
                simulator.keyKindsHeld.clear()
            }
            automap.stitch?.state?.let { mask ->
                mask.enterOrigin(event.origin)
                val joins = mergedSpec(mergedDef)?.joins.orEmpty()
                for (join in joins.take(
                    mergedDef.origins.indexOf(event.origin))) {
                    mask.seamsApproached += join.seamId
                }
            }
            if (event.checkpoint) {
                seamCheckpointOrigin = event.origin
                status = "Seam checkpoint: ${event.origin}"
            }
            return
        }
        if (!Op1MergedHost.isMergedCluster(shell.activeClusterOrigins)) return
        val event = op1Tracker.onSector(simulator.playerSector) ?: return
        if (event.keyClear) {
            simulator.keysHeld.clear()
            simulator.keyKindsHeld.clear()
        }
        // Reveal this origin on the automap; joins before it
        // count as approached (their connector lines may draw).
        automap.stitch?.state?.let { mask ->
            mask.enterOrigin(event.origin)
            val joins = op1MergedSpec()?.joins.orEmpty()
            for (join in joins.take(
                Op1MergedHost.origins.indexOf(event.origin))) {
                mask.seamsApproached += join.seamId
            }
        }
        if (event.checkpoint) {
            seamCheckpointOrigin = event.origin
            status = "Seam checkpoint: ${event.origin}"
        }
    }

    private fun commitSimulator(built: BuiltMap) {
        lastRegistries = built.regs
        // Adopt candidate trials only on commit; an existing trial
        // for a pad keeps its progress across map builds.
        if (built.arenaTrials.isNotEmpty()) {
            arenaTrials = built.arenaTrials.mapValues { (padId, fresh) ->
                arenaTrials[padId] ?: fresh
            }
        }
        // Strict registries carry no ID24 lumps; assigning their
        // nulls would clear the shell's demo loop / UMAPINFO that
        // a strict map start previously left untouched.
        if (built.profile == EngineProfile.SOVEREIGN_EXTENDED) {
            shell.demoLoop = built.regs.id24.demoLoop
            shell.umapInfo = built.regs.id24.umapInfo
        }
        sim = built.simulator
        musicChanger = built.changer
        // Seam automap binding only over its own merged lump.
        automap.stitch = seamHostForLump(built.simulator.map.name)?.binding
        val currentWad = wad
        if (currentWad != null) {
            // Merged lump: D_E9M1/D_E9M2/D_E9M3 do not exist;
            // the first origin's track plays through the lump.
            val defaultLump = MusicCatalog.lumpForMap(
                mergedMusicOrigin(built.simulator.map.name)
                    ?: built.mapName)
            val catalog = musicCatalog
            if (catalog != null && audio?.deckRouter != null) {
                audio?.startDeckMap(
                    catalog.assignmentFor(built.mapName, defaultLump),
                    hodgesAvailable = true,
                    classicAvailable =
                        defaultLump != null && currentWad.has(defaultLump),
                )
            } else {
                defaultLump?.let { lump -> audio?.startMusic(currentWad, lump) }
            }
        }
        status = "Playing ${built.mapName}"
    }

    /**
     * Campaign/menu entry (Round 18 seam caller; Round 19 routes
     * every prepared cluster; Round 21 adds E1M6; Round 23 adds
     * E2M1): when a stitch cluster is prepared -- or prepares on
     * demand -- and the campaign position is its first origin
     * (E1M1 opening, E1M4 rejoin, E1M6, E2M1), start that
     * cluster lump; otherwise -- not prepared, wrong position,
     * preparation/build denied -- fall closed to the single-map
     * start at the position's own map. The seam layer never
     * blocks play and never drags a continuation back to the
     * manifest entry map.
     */
    fun startCampaignEntry(): Boolean {
        val seed = packManifest?.seed ?: 1
        // Merged Op2 lump at this position (E1M6 -> E9M2,
        // E2M1 -> E9M3) wins over the stitch cluster/single
        // map when the pack carries it registered. Continuation
        // positions are authoritative; a fresh entry still
        // honours the manifest (E9M2/E9M3 never start a game).
        val mergedDef = mergedDefinitionForFirstOrigin(
            shell.position.mapLumpName())
        if (mergedDef != null &&
            shell.position.chapterIndex ==
                mergedDef.entryChapterIndex &&
            shell.position.mapIndex == mergedDef.entryMapIndex &&
            startMap(mergedDef.mapName, seed)
        ) {
            return true
        }
        val session = preparedClusterFor(shell.position)
        if (session != null &&
            SeamCaller.mayStitchEntry(
                shell.position,
                session.baked.spec.origins,
                packManifest?.map,
            ) &&
            startStitchCluster(seed, session)
        ) {
            return true
        }
        return startMap(
            SeamCaller.entrySingleMap(shell.position, packManifest?.map),
            seed,
        )
    }

    fun startMap(mapName: String, seed: Int = 1): Boolean {
        val built = buildSimulator(
            mapName, seed, shell.config, shell.position, shell.carryover,
            directorCarryIn = shell.directorCarryIn)
            ?: return false
        commitSimulator(built)
        shell.endCluster()
        resetOp1MergedHost()
        // Merged Op1 lump (E9M1 pack entry): bind the merged
        // cluster so first-entry duties, secret/normal exit
        // advance and the E1M9 snapshot return activate. Only
        // at the campaign start position; a direct E9M1 start
        // elsewhere plays unbound (beginCluster refuses).
        if (isOp1MergedMap(mapName) &&
            shell.position.chapterIndex == 0 &&
            shell.position.mapIndex == 0 &&
            bindOp1MergedMap(built.simulator)) {
            applyOp1MergedSector(built.simulator)
            status = "Playing ${Op1MergedHost.MERGED_MAP_NAME} " +
                "(merged E1M1-E1M5)"
        }
        // Merged Op2 lump (E9M2/E9M3 pack entry): bind at its
        // first-origin campaign position (E1M6 / E2M1) so
        // first-entry duties and final-origin exit advance
        // activate; a direct start elsewhere plays unbound.
        val mergedDef = mergedDefinitionForMap(mapName)
        if (mergedDef != null &&
            shell.position.chapterIndex ==
                mergedDef.entryChapterIndex &&
            shell.position.mapIndex == mergedDef.entryMapIndex &&
            bindMergedMap(built.simulator, mergedDef)) {
            applyOp1MergedSector(built.simulator)
            status = "Playing ${mergedDef.mapName} (merged " +
                mergedDef.origins.joinToString("-") + ")"
        }
        // A direct map start is not a seam entry: any pending
        // transit belongs to the previous boundary and is dropped
        // only once the new map is actually running.
        seam = null
        return true
    }

    /** Director baseline for the seam's next mission: authored
     *  placed-monster director costs, quartered (DirectorMath). */
    private fun baselineFor(mapName: String): MapBaselineThreat {
        val currentWad = wad ?: return MapBaselineThreat(0)
        val map = (MapLoader.load(currentWad, mapName) as? MapResult.Ok)?.map
            ?: return MapBaselineThreat(0)
        val regs = registries(
            shell.config.profile, shell.config.effectiveMode, commitShell = false)
        val costs = map.things.mapNotNull { thing ->
            regs.things[ThingId(thing.type)]
                ?.takeIf { it.monster }?.directorCost
        }
        return DirectorMath.baselineThreat(costs)
    }

    /**
     * Level exit: shell advances the campaign; for a real next map
     * under SOVEREIGN_EXTENDED the seam captures the boundary
     * (toll + director budget exactly once, from the pre-toll
     * finished carryover) and its checkpoint carryover replaces
     * the shell's, so intermission/save/next-map all read one
     * record. Branch/finale-complete/strict keep the plain
     * shell carryover path.
     */
    private fun onLevelComplete(simulator: Simulator) {
        val finished = if (simulator.resetInventoryOnExit)
            PlayerCarryover.PISTOL_START else PlayerCarryover.from(simulator)
        val fromMap = simulator.map.name
        val exitHash = simulator.stateHash()
        // Merged secret exits hold the lump snapshot across the
        // detour (Op1: E1M9, return restores E1M1..E1M3 state;
        // Op3: E2M5 inside E9M4 across E2M9, entered origins
        // ride along). Decide before the shell unbinds the
        // cluster, but store only after the AlreadyAdvanced
        // check: a repeated exit event must not clobber the
        // vault with a later snapshot. Safe to snapshot after
        // shell.onLevelComplete -- it reads the simulator and
        // mutates only shell position/carryover/latch.
        val op1SecretHold = simulator.secretExit &&
            Op1MergedHost.isMergedCluster(shell.activeClusterOrigins)
        val secretDef = MergedOperationHost.definitionForOrigins(
            shell.activeClusterOrigins)
        val mergedSecretHold = simulator.secretExit &&
            secretDef?.secretExitOrigin != null &&
            secretDef.returnOrigin != null &&
            simulator.map.name.equals(
                secretDef.mapName, ignoreCase = true)
        // Nested secret leg (Op13: MAP31 secret -> MAP32 while
        // the lump snapshot is held at depth 1): decide from
        // the pre-advance position, descend only after the
        // AlreadyAdvanced check. The nested crossing must not
        // take, clear, or overwrite the root snapshot -- it
        // pushes a marker frame guarding its lifetime until
        // the shared return landing unwinds the chain. Null
        // when no snapshot is held (direct MAP31 start: the
        // return enters the lump fresh), at max depth, or
        // when this secret exit takes a branch overlay.
        val nestedReturnMap = if (simulator.secretExit &&
            !mergedSecretHold && !op1SecretHold) {
            NestedSecretRouting.nestedReturnMap(
                shell.position,
                mergedSecretChain.depth,
                mergedSecretChain.maxDepth,
            )
        } else {
            null
        }
        // A merged lump's normal exit with a live chain is an
        // inconsistency (the return unwinds it, the skip route
        // never pushes): fail closed by dropping the chain
        // rather than carrying a stale snapshot into the next
        // lump, where it could hijack a later return boundary.
        val staleChainOnNormalExit = !simulator.secretExit &&
            secretDef != null && mergedSecretChain.depth > 0
        val result = shell.onLevelComplete(simulator)
        // Repeated cluster-exit event: boundary already advanced
        // and tolled exactly once; leave seam/carryover and the
        // snapshot vaults untouched.
        if (result is AdvanceResult.AlreadyAdvanced) return
        if (op1SecretHold) {
            op1SnapshotVault.store(simulator.snapshot())
        }
        if (mergedSecretHold) {
            // Push-root refuses on a live chain: a re-armed
            // secret exit never clobbers the held snapshot.
            mergedSecretChain.pushRoot(
                simulator.snapshot(),
                secretDef!!.returnOrigin!!,
                mergedTracker?.enteredOrigins().orEmpty(),
            )
        }
        if (nestedReturnMap != null) {
            // Descend refuses on overflow or a return origin
            // differing from the root's, without mutation; the
            // root still unwinds at its own return landing.
            mergedSecretChain.descend(nestedReturnMap)
        }
        if (staleChainOnNormalExit) {
            mergedSecretChain.clear()
        }
        seam = null
        // Simulator construction truth, not possibly-reconfigured
        // shell config: capture() normalizes the save to sim
        // profile/settings, so a seam built from drifted shell
        // mode would make its own save reject on decode.
        if (result is AdvanceResult.NextMap &&
            simulator.profile != EngineProfile.VANILLA_STRICT) {
            val toMap = shell.position.mapLumpName()
            val transit = VirtualSeamTransit(
                fromMap, toMap, simulator.settings.mode,
                chapterBoundary = result.chapterBoundary,
                seed = simulator.seed.toLong(),
            )
            val cp = transit.begin(
                finished, exitHash, baselineFor(toMap),
                settings = simulator.settings,
                newGamePlus = shell.position.newGamePlus,
                directorCarryIn = shell.directorCarryIn)
            shell.adoptCarryover(cp.carryover, cp.directorCarryIn)
            seam = transit
        }
    }

    /** Enter the next mission through the seam exactly once.
     *  Failure to load the next map restores a READY seam so the
     *  boundary can be retried, never re-tolled. Round 19: when
     *  the boundary lands on a cluster's first origin (E1M4, via
     *  the opening cluster's normal exit or the E1M9 secret
     *  return; Round 21: E1M6 via the rejoin exit; Round 23: E2M1
     *  via the E1M8 bridge exit; Round 25: E2M6 via the E2M5
     *  secret-host normal exit; Round 26: E3M1 via the E2M8
     *  bridge exit) the prepared cluster lump is entered instead
     *  of the single map; preparation/build denial falls closed
     *  to the single map, still exactly once. A boundary landing
     *  on E1M8/E2M8/E3M8 (boss singletons), E1M9/E2M9/E3M9
     *  (secret singletons), E2M5 (secret host), or E3M3
     *  (unplanned) matches no cluster spec, so it always enters
     *  as the single map. */
    private fun enterSeamNext(): Boolean {
        val transit = seam ?: return startCampaignEntry()
        if (transit.phase != SeamPhase.READY) {
            status = "Streaming ${transit.toMap} " +
                "${(transit.streamProgress * 100).toInt()}%"
            return false
        }
        val cp = transit.enterNext()
        shell.adoptCarryover(cp.carryover, cp.directorCarryIn)
        // Merged Op1 secret return: boundary lands on E1M4 but the
        // lump to re-enter is the merged E1M1..E1M5 session (its
        // snapshot is in the vault); otherwise cluster-at-position.
        val mergedReturn = if (cp.toMap == "E1M4" &&
            op1SnapshotVault.hasSnapshot) {
            seamHosts.values.firstOrNull {
                Op1MergedHost.isMergedCluster(it.baked.spec.origins)
            }
        } else null
        // E9M1 pack: the merged lump is a pack map, not a seam
        // session; the secret return rebuilds it directly and
        // must not fall through to the E1M4+E1M5 rejoin session.
        val mergedMapReturn = mergedReturn == null &&
            cp.toMap == "E1M4" && op1SnapshotVault.hasSnapshot &&
            isOp1MergedMap(Op1MergedHost.MERGED_MAP_NAME)
        // Boundary lands on a merged Op2 lump's first origin
        // (E1M5 exit -> E1M6/E9M2, E1M8 bridge -> E2M1/E9M3):
        // enter the merged lump, not the stitch cluster or
        // single map, when the pack carries it registered.
        val mergedNextDef = if (mergedReturn == null &&
            !mergedMapReturn) {
            mergedDefinitionForFirstOrigin(cp.toMap)
        } else {
            null
        }
        // Secret return beyond Op1: boundary lands on the return
        // origin (E2M9 exit -> E2M6) but the lump to re-enter
        // is the merged E9M4. With the vault held its snapshot
        // restores; without one (direct E2M9 start, intermission
        // save) the lump enters fresh at the return landing,
        // origins up to the return origin seeded entered.
        val mergedReturnDef = if (mergedReturn == null &&
            !mergedMapReturn && mergedNextDef == null) {
            MergedOperationHost.definitionForReturnOrigin(cp.toMap)
                ?.takeIf { mergedSpec(it) != null }
        } else {
            null
        }
        val session = if (mergedMapReturn || mergedNextDef != null ||
            mergedReturnDef != null) {
            null
        } else {
            mergedReturn ?: preparedClusterFor(shell.position)
                ?.takeIf { it.baked.spec.origins.first() == cp.toMap }
        }
        val clusterBuilt = session?.let {
            buildSimulatorForMap(
                it.baked.map, it.baked.spec.origins.first(),
                cp.seed.toInt(), shell.config, shell.position,
                cp.carryover, directorCarryIn = cp.directorCarryIn,
                sectorExitSuppressed = it.sectorExitSuppressed,
            )
        }
        val built = clusterBuilt ?: buildSimulator(
            when {
                mergedMapReturn -> Op1MergedHost.MERGED_MAP_NAME
                mergedNextDef != null -> mergedNextDef.mapName
                mergedReturnDef != null -> mergedReturnDef.mapName
                else -> cp.toMap
            },
            cp.seed.toInt(), shell.config, shell.position,
            cp.carryover, directorCarryIn = cp.directorCarryIn)
        if (built == null) {
            if (mergedReturn != null) resetOp1MergedHost()
            seam = VirtualSeamTransit.restored(
                cp, rideTics = transit.rideTics,
                streamedTics = transit.rideTics)
            shell.restoreSave(shell.position, shell.config,
                carryover = cp.carryover, phase = GamePhase.INTERMISSION,
                directorCarryIn = cp.directorCarryIn)
            return false
        }
        commitSimulator(built)
        seam = null
        val bound = when {
            session != null && clusterBuilt != null ->
                shell.beginCluster(
                    session.baked.spec.origins, session.baked.map.name)
            mergedMapReturn -> bindOp1MergedMap(
                built.simulator, listOf("E1M1", "E1M2", "E1M3"))
            mergedNextDef != null -> bindMergedMap(
                built.simulator, mergedNextDef)
            mergedReturnDef != null -> bindMergedMap(
                built.simulator, mergedReturnDef,
                // Peek, never consume, for seeding: only the
                // bound re-entry below unwinds the chain, so a
                // failed build/binding cannot eat the snapshot.
                // A chain held for a different return origin is
                // stale here and seeds fresh.
                if (mergedSecretChain.hasSnapshotForReturn(
                        mergedReturnDef.returnOrigin!!)) {
                    mergedSecretChain.enteredOriginsForReturn(
                        mergedReturnDef.returnOrigin!!)
                } else {
                    mergedReturnDef.origins.take(
                        mergedReturnDef.origins.indexOf(
                            mergedReturnDef.returnOrigin) + 1)
                })
            else -> false
        }
        if (bound) {
            if (mergedReturn != null || mergedMapReturn) {
                // Restore merged-lump state, then land at the E1M4
                // start (2256, 4512) facing 0; key-clear for E1M4
                // fires through the sector tracker below.
                val snap = op1SnapshotVault.take()
                val restored = snap != null &&
                    built.simulator.restore(snap)
                if (restored) {
                    built.simulator.clearLevelComplete()
                    // World state is the snapshot's; player state
                    // is the E1M9 exit carryover (loot/damage from
                    // the secret level must not be erased).
                    built.simulator.applyCarryover(
                        cp.carryover.health, cp.carryover.armor,
                        cp.carryover.armorType, cp.carryover.backpack,
                        cp.carryover.ammo, cp.carryover.weapons,
                        cp.carryover.currentWeapon,
                    )
                } else {
                    // Fail closed visibly: fresh lump at E1M4 start,
                    // no stale entered-marking beyond E1M4 itself.
                    status = "Merged return snapshot restore failed; " +
                        "fresh lump at E1M4"
                }
                built.simulator.xRaw = Op1MergedHost.RETURN_LANDING_X shl 16
                built.simulator.yRaw = Op1MergedHost.RETURN_LANDING_Y shl 16
                built.simulator.momXRaw = 0
                built.simulator.momYRaw = 0
                built.simulator.momZRaw = 0
                built.simulator.sectors.getOrNull(
                    built.simulator.playerSector)?.let {
                    built.simulator.zRaw = it.floorRaw
                }
                built.simulator.angle = Angles.fromDegrees(
                    Op1MergedHost.RETURN_LANDING_ANGLE.toDouble())
                if (restored) {
                    op1Tracker.markEntered("E1M1", "E1M2", "E1M3")
                }
                applyOp1MergedSector(built.simulator)
            }
            if (mergedReturnDef != null) {
                // Restore merged-lump state, then land at the
                // return origin's start (E2M6: 592, 400 facing
                // 90; Op13 MAP16 from either MAP31 or the
                // nested MAP32); key-clear fires through the
                // sector tracker iff that origin was never
                // entered. Unwind hands the root snapshot back
                // exactly once at either depth; a chain held
                // for a different return is stale and dropped
                // rather than restored into the wrong lump.
                val frame = mergedSecretChain.unwindForReturn(
                    mergedReturnDef.returnOrigin!!)
                if (frame == null && mergedSecretChain.depth > 0) {
                    mergedSecretChain.clear()
                }
                val snap = frame?.snapshot
                val restored = snap != null &&
                    built.simulator.restore(snap)
                if (restored) {
                    built.simulator.clearLevelComplete()
                    built.simulator.applyCarryover(
                        cp.carryover.health, cp.carryover.armor,
                        cp.carryover.armorType, cp.carryover.backpack,
                        cp.carryover.ammo, cp.carryover.weapons,
                        cp.carryover.currentWeapon,
                    )
                } else if (snap != null) {
                    status = "Merged return snapshot restore failed; " +
                        "fresh lump at ${mergedReturnDef.returnOrigin}"
                }
                val landing = mergedReturnDef.returnLanding!!
                built.simulator.xRaw = landing.first shl 16
                built.simulator.yRaw = landing.second shl 16
                built.simulator.momXRaw = 0
                built.simulator.momYRaw = 0
                built.simulator.momZRaw = 0
                built.simulator.sectors.getOrNull(
                    built.simulator.playerSector)?.let {
                    built.simulator.zRaw = it.floorRaw
                }
                built.simulator.angle = Angles.fromDegrees(
                    landing.third.toDouble())
                applyOp1MergedSector(built.simulator)
                if (snap == null || restored) {
                    status = "Playing ${mergedReturnDef.mapName} " +
                        "(merged " +
                        mergedReturnDef.origins.joinToString("-") +
                        ", secret return)"
                }
            }
            if (session != null) {
                applySeamHostEvents(
                    built.simulator,
                    session.onPlayerAt(
                        built.simulator.xUnits.toInt(),
                        built.simulator.yUnits.toInt(),
                        built.simulator.health),
                )
                status = "Playing ${session.baked.spec.name} " +
                    when (session.mode) {
                        SeamHostMode.GRAFTED -> "(seam corridors grafted)"
                        SeamHostMode.VOID_AIRLOCK ->
                            "(seam void airlock, host-assisted, not grafted)"
                        SeamHostMode.MIXED ->
                            "(seam mixed grafted/airlock/fallback)"
                        SeamHostMode.HOST_DRIVEN_FALLBACK ->
                            "(seam host-driven fallback)"
                    }
                logSeamStatus("seam-enter-next")
            } else if (mergedNextDef != null) {
                applyOp1MergedSector(built.simulator)
                status = "Playing ${mergedNextDef.mapName} (merged " +
                    mergedNextDef.origins.joinToString("-") + ")"
            } else if (mergedReturnDef != null) {
                // Status set by the secret-return block above.
            } else {
                status = "Playing ${Op1MergedHost.MERGED_MAP_NAME} " +
                    "(merged E1M1-E1M5, secret return)"
            }
        } else {
            shell.endCluster()
            // A merged lump was built but could not bind: the
            // boundary is consumed and the snapshot can no
            // longer restore into it, so drop the chain rather
            // than let it hijack a later return boundary.
            // Plain singleton entry (MAP31/MAP32 mid-chain)
            // matches no definition and must keep the chain.
            if (mergedReturnDef != null || mergedNextDef != null) {
                mergedSecretChain.clear()
            }
        }
        return true
    }

    /**
     * Advance simulation by wall time. Returns tics run. Lifecycle
     * pause zeroes the accumulator so resume has no sim drift/jump.
     */
    fun advance(nowNanos: Long, input: () -> TicCmd): Int {
        syncDeckOutput()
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
                        ?.let { lump -> audio?.routeMusicLump(lump) }
                    // M5 cosmetic drain + one tic of audio to the sink
                    // (queue drops rather than stalling pacing).
                    audio?.let { engine ->
                        engine.settings = audioSettings.copy(
                            paused = audioSettings.paused ||
                                shell.phase == GamePhase.PAUSED)
                        engine.consumeSimEvents(simulator)
                        // Boss/heavy feed derived read-only in
                        // AudioEngine (awake + BOSS-role + elite latch).
                        engine.deckOnTic(simulator)
                        engine.renderToSink(
                            engine.sampleRate / Simulator.TICS_PER_SECOND, audioSink)
                    }
                    applyOp1MergedSector(simulator)
                    seamHostForLump(simulator.map.name)?.let { session ->
                        applySeamHostEvents(
                            simulator,
                            session.onPlayerAt(
                                simulator.xUnits.toInt(),
                                simulator.yUnits.toInt(),
                                simulator.health,
                            ),
                        )
                    }
                    if (simulator.levelComplete) {
                        onLevelComplete(simulator)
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
                            engine.settings = audioSettings
                            engine.consumeSimEvents(simulator)
                            engine.deckOnTic(simulator)
                            engine.renderToSink(
                                engine.sampleRate / Simulator.TICS_PER_SECOND, audioSink)
                        }
                        if (simulator.levelComplete || playback.finished) {
                            attract = null; sim = null
                            shell.onAction(MenuAction.ANY_KEY)
                        }
                    }
                }
                GamePhase.INTERMISSION, GamePhase.FINALE -> {
                    // Seam ride: one streamed tic per sim tic,
                    // deterministic count, never wall-clock.
                    val transit = seam
                    if (transit != null &&
                        (transit.phase == SeamPhase.CHAMBER ||
                            transit.phase == SeamPhase.STREAMING)) {
                        transit.tickRide()
                    }
                }
                else -> Unit
            }
        }
        if (tics == MAX_CATCH_UP_TICS) accumulatorNanos = 0 // drop backlog, never spiral
        return tics
    }

    fun onMenuAction(action: MenuAction) {
        // Seam gate: intermission/finale confirm waits for the
        // ride; the shell must not advance past an unstreamed map.
        val transit = seam
        if (transit != null &&
            (shell.phase == GamePhase.INTERMISSION ||
                shell.phase == GamePhase.FINALE) &&
            (action == MenuAction.CONFIRM || action == MenuAction.ANY_KEY) &&
            transit.phase != SeamPhase.READY) {
            status = "Streaming ${transit.toMap} " +
                "${(transit.streamProgress * 100).toInt()}%"
            return
        }
        val before = shell.phase
        if (before == GamePhase.ATTRACT) { attract = null; sim = null }
        shell.onAction(action)
        drainShellEvents()
        if (before != GamePhase.PLAYING && shell.phase == GamePhase.PLAYING &&
            (sim == null || before == GamePhase.SKILL_SELECT)) {
            startCampaignEntry()
        }
        if (shell.phase == GamePhase.PLAYING &&
            (before == GamePhase.INTERMISSION || before == GamePhase.FINALE)) {
            enterSeamNext()
        }
    }

    /** Render current phase into an indexed framebuffer + palette
     *  index. M11: modern viewport for play; menu/trophy screens
     *  authored 320x200 are overlay-scaled into the viewport. */
    fun renderFrame(): Pair<FrameBuffer, Int> {
        val gfx = graphics
        val simulator = sim
        // R74: publish chip snapshot on this (sim) thread; the UI
        // thread tap never iterates live ownedWeapons.
        if (simulator != null) {
            weaponChip.publish(
                simulator.ownedWeapons, simulator.currentWeapon, simulator.tic)
        } else {
            weaponChip.clear()
        }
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
                    // R72: view weapon over the 3D view, under HUD.
                    ViewWeapon.drawUnderHud(frame, simulator, gfx) {
                        Hud.drawStatusBarAnchored(it, simulator, gfx)
                    }
                    Hud.drawText(frame, 8, 8, "DEMO", Hud.YELLOW, scale = 2)
                }
            }
            GamePhase.MAIN_MENU -> screen {
                Screens.drawMenu(it, if (isDemo) "ULTRADOOM" else "SOVEREIGN NODES", shell.mainMenuItems, shell.menuCursor)
                val seamLines = seamDetailLines
                Screens.drawSeamStatus(
                    it, seamLines,
                    scrollOffset = seamReadout.clamp(seamLines.size))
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
            GamePhase.MEGADOOM_SELECT -> screen {
                val mega = shell.megaDooMScreen
                Screens.drawMenu(
                    it, "MEGADOOM",
                    mega?.visibleRows() ?: listOf("NO BAKED CATALOG"),
                    mega?.cursorInWindow ?: 0,
                )
                if (shell.toast.isNotEmpty()) {
                    Hud.drawText(it, 16, 188, shell.toast.take(48), Hud.RED)
                }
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
                        // R72: view weapon over the 3D view, under HUD.
                        ViewWeapon.drawUnderHud(frame, simulator, gfx) { hudFrame ->
                            // SBARDEF HUD when the WAD provides one (M9),
                            // anchored into modern viewports (M11).
                            val sbarDef = lastRegistries?.id24?.sbarDef
                            if (sbarDef != null && simulator.id24Active) {
                                if (vp == Viewport.RETRO) {
                                    SbarRenderer.draw(hudFrame, simulator, gfx, sbarDef)
                                } else {
                                    val overlay = FrameBuffer()
                                    SbarRenderer.draw(overlay, simulator, gfx, sbarDef)
                                    OverlayScaler.anchorStatusBar(overlay, hudFrame)
                                }
                            } else {
                                Hud.drawStatusBarAnchored(hudFrame, simulator, gfx)
                            }
                        }
                        if (shell.phase == GamePhase.PAUSED) {
                            if (isDemo) {
                                val overlay = FrameBuffer()
                                Screens.drawMenu(overlay, "PAUSED",
                                    shell.pauseMenuItems, shell.menuCursor)
                                // Pause menu is 4 rows (ends
                                // y=112): taller strip, actual
                                // denial reasons, not counts.
                                val seamLines = seamDetailLines
                                Screens.drawSeamStatus(
                                    overlay, seamLines,
                                    maxLines = 9, topY = 134,
                                    scrollOffset = seamReadout.clamp(
                                        seamLines.size))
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

    fun quickSave(): String {
        val simulator = sim ?: return "Nothing to save"
        val slots = SaveSlots(File(filesDir, "saves"))
        val error = slots.write(-1,
            ProductionSaveLoad.capture(simulator, shell, seam))
        return error?.toString() ?: "Quicksaved"
    }

    fun quickLoad(): String {
        val slots = SaveSlots(File(filesDir, "saves"))
        return when (val result = slots.read(-1)) {
            is dev.sovereign.nodesengine.game.SaveResult.Err -> "Load error: ${result.error}"
            is dev.sovereign.nodesengine.game.SaveResult.Ok ->
                loadSave(result.save)
        }
    }

    companion object {
        const val LOG_TAG = "SovereignNodes"
        const val MAX_CATCH_UP_TICS = 4
        val SKILLS = listOf(
            "I'M TOO YOUNG TO DIE", "HEY, NOT TOO ROUGH", "HURT ME PLENTY",
            "ULTRA-VIOLENCE", "NIGHTMARE!",
        )
        val DEFAULT_SETTINGS = CampaignSettings()
    }
}
