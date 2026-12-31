package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Campaign
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.DemoLoop
import dev.sovereign.nodesengine.core.DemoLoopEntry
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.UmapInfo
import dev.sovereign.nodesengine.sim.Simulator

/**
 * M4-1 game state machine + M4-4 intermission/finale + M4-7 dual-mode
 * front doors. Pure data/transitions, headless-testable; hosts (desktop
 * viewer, Android shell) render phases and feed MenuActions/ticcmds.
 * Deterministic: no wall clock anywhere in this file.
 */

enum class FrontDoor { CAMPAIGN, ENGINE }

/** Build flavor: PERSONAL is the only build (Glenn locked 15 Dec
 *  2026: personal baked build, no BYO/import/SAF ever; the former
 *  public flavor and its import wizard are removed). The enum and
 *  its SNSV save field stay so personal saves keep parsing; legacy
 *  PUBLIC saves migrate to PERSONAL in SaveCodec, any other unknown
 *  flavor fails closed. */
enum class BuildFlavor { PERSONAL }

data class FrontDoorConfig(
    val door: FrontDoor = FrontDoor.CAMPAIGN,
    val flavor: BuildFlavor = BuildFlavor.PERSONAL,
    val profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
    val settings: CampaignSettings = CampaignSettings(),
    val skill: Int = 3,
    /** UltraDooM demo APK front door (WO-D1..D5): splash, baked
     *  demo menu, attract, settings. No BYO/SAF in this mode. */
    val demo: Boolean = false,
) {
    /** VANILLA_STRICT forces Classic/no-director semantics in Engine mode. */
    val effectiveMode: CampaignMode
        get() = if (profile == EngineProfile.VANILLA_STRICT) CampaignMode.CLASSIC else settings.mode
}

enum class GamePhase {
    SPLASH, TITLE, MAIN_MENU, CHAPTER_SELECT, SKILL_SELECT, PLAYING, PAUSED,
    AUTOMAP, INTERMISSION, FINALE, CAST, QUIT_CONFIRM, ATTRACT, TROPHIES,
    LOAD_MENU, SAVE_MENU, SETTINGS, MEGADOOM_SELECT,
}

enum class MenuAction {
    CONFIRM, BACK, UP, DOWN, LEFT, RIGHT, PAUSE, AUTOMAP_TOGGLE,
    QUIT_REQUEST, ANY_KEY,
}

data class IntermissionStats(
    val mapName: String,
    val kills: Int, val totalMonsters: Int,
    val items: Int, val totalItems: Int,
    val secrets: Int, val totalSecrets: Int,
    val tics: Int, val parTics: Int,
) {
    fun percent(part: Int, total: Int): Int =
        if (total <= 0) 100 else (part * 100 / total).coerceIn(0, 100)
    val killPercent: Int get() = percent(kills, totalMonsters)
    val itemPercent: Int get() = percent(items, totalItems)
    val secretPercent: Int get() = percent(secrets, totalSecrets)
    val seconds: Int get() = tics / Simulator.TICS_PER_SECOND
    val parSeconds: Int get() = parTics / Simulator.TICS_PER_SECOND

    companion object {
        fun from(sim: Simulator, mapName: String): IntermissionStats = IntermissionStats(
            mapName, sim.killCount, sim.totalMonsters, sim.itemCount, sim.totalItems,
            sim.secretCount, sim.totalSecrets, sim.tic,
            // M7: DEHACKED [PARS] override when Boom active.
            if (sim.boomActive) {
                sim.dehackedParSeconds(mapName)?.let { it * Simulator.TICS_PER_SECOND }
                    ?: ParTimes.parTics(mapName)
            } else ParTimes.parTics(mapName),
        )
    }
}

object ParTimes {
    /** Documented par times (seconds) for classic maps, subset +
     *  default. Values are gameplay-table data; unlisted maps use a
     *  labeled default rather than an invented exact par. */
    private val PAR_SECONDS = mapOf(
        "E1M1" to 30, "E1M2" to 75, "E1M3" to 120, "E1M4" to 90, "E1M5" to 165,
        "E1M6" to 180, "E1M7" to 180, "E1M8" to 30, "E1M9" to 165,
        "MAP01" to 30, "MAP02" to 90, "MAP03" to 120, "MAP04" to 120,
        "MAP05" to 90, "MAP06" to 150, "MAP07" to 120, "MAP08" to 120,
    )
    const val DEFAULT_PAR_SECONDS = 180
    fun parTics(mapName: String): Int =
        (PAR_SECONDS[mapName.uppercase()] ?: DEFAULT_PAR_SECONDS) * Simulator.TICS_PER_SECOND
}

object FinaleText {
    /** Episode-end text: WAD lump names documented (E1TEXT etc.);
     *  fallback lines are ours, never copied game text. */
    fun lumpName(chapterId: String): String? = when (chapterId) {
        "E1" -> "E1TEXT"; "E2" -> "E2TEXT"; "E3" -> "E3TEXT"; "E4" -> "E4TEXT"
        "DOOM2" -> "C1TEXT"; "PLUTONIA" -> "P1TEXT"; "TNT" -> "T1TEXT"
        else -> null
    }

    fun fallback(chapterId: String): List<String> = listOf(
        "CHAPTER COMPLETE: ${Campaign.chapters.firstOrNull { it.id == chapterId }?.title ?: chapterId}",
        "THE WAR CONTINUES.",
    )

    /** Cast call roster as data (documented monster order shape). */
    val CAST: List<String> = listOf(
        "Zombieman", "Shotgun Guy", "Chaingunner", "Imp", "Demon", "Spectre",
        "Lost Soul", "Cacodemon", "Hell Knight", "Baron of Hell", "Arachnotron",
        "Pain Elemental", "Revenant", "Mancubus", "Arch-vile", "Spider Mastermind",
        "Cyberdemon", "Ghoul", "Banshee", "Shocktrooper", "Mindweaver", "Vassago", "Tyrant",
    )
}

/**
 * Headless game flow. The host owns Simulator instances; this machine
 * owns phase, menu cursor, campaign position, and carryover handoff.
 */
class GameStateMachine(
    var config: FrontDoorConfig = FrontDoorConfig(),
    var position: CampaignPosition = CampaignPosition(),
) {
    var phase: GamePhase = if (config.demo) GamePhase.SPLASH else GamePhase.TITLE
        private set
    var menuCursor: Int = 0
        private set
    var lastIntermission: IntermissionStats? = null
        private set
    var carryover: PlayerCarryover = PlayerCarryover.PISTOL_START
        private set
    /** Director carry for the next map start (lane07): previous
     *  map's capped MAP_EXIT carry, consumed by the next Simulator
     *  at zone-director arm. Zero unless the finished map ran
     *  director-active (extended + Continuous); reset on new game
     *  and campaign completion. Death-restart re-consumes the same
     *  recorded value, exactly like [carryover]. */
    var directorCarryIn: Int = 0
        private set
    /** Stitched cluster currently being played (Round 18 seam
     *  caller): origins in shelf order, bound by the host via
     *  [beginCluster] only after the cluster lump is actually
     *  running. While set, [position] still names the FIRST origin
     *  (save headers, chapter select, and the seam checkpoint all
     *  keep reading one record); the exit advance rebases to the
     *  final origin exactly once. Null = single-map play. */
    var activeClusterOrigins: List<String>? = null
        private set
    /** Merged lump name of the active/last cluster; the identity a
     *  repeated exit event is recognised by. */
    private var clusterLumpName: String? = null
    /** Cluster-exit latch: set when the cluster boundary advanced,
     *  so a repeated exit event from the same lump returns
     *  [AdvanceResult.AlreadyAdvanced] instead of advancing the
     *  campaign a second time. Cleared by [beginCluster],
     *  [endCluster], new game, and save restore. */
    private var clusterExitConsumed: Boolean = false
    private var phaseBeforePause: GamePhase = GamePhase.PLAYING
    private var attractTics: Int = 0
    /** DEMOLOOP attract sequence (M9); null = placeholder attract. */
    var demoLoop: DemoLoop? = null
    /** UMAPINFO map definitions (M9): next/nextsecret/par overrides. */
    var umapInfo: UmapInfo? = null
    var attractIndex: Int = 0
        private set
    private var attractEntryTics: Int = 0
    private var splashTics: Int = 0
    private var quitReturn: GamePhase = GamePhase.MAIN_MENU
    private var settingsReturn: GamePhase = GamePhase.MAIN_MENU
    private var saveReturn: GamePhase = GamePhase.MAIN_MENU
    /** Demo settings (host persists/applies on SettingsChanged). */
    var demoSettings: DemoSettings = DemoSettings()
    /** MegaDooM baked-pack screen (Round 4); host installs it when
     *  a baked catalog is present. Null = no catalog baked: the
     *  MEGADOOM row fails closed with a toast, never a picker. */
    var megaDooMScreen: MegaDooMScreen? = null
    /** Host-supplied save slot labels/occupancy (UltraDooM.SAVE_SLOTS). */
    var slotLabels: List<String> = UltraDooM.SAVE_SLOTS.map { UltraDooM.slotName(it) + "  EMPTY" }
    var slotOccupied: List<Boolean> = List(UltraDooM.SAVE_SLOTS.size) { false }
    /** True when a sim exists (SAVE GAME enabled from title). */
    var hasGame: Boolean = false
    var toast: String = ""
    private val events = mutableListOf<ShellEvent>()
    fun pollEvents(): List<ShellEvent> = events.toList().also { events.clear() }
    val pauseMenuItems: List<String>
        get() = listOf("RESUME", "SAVE GAME", "SETTINGS", "QUIT TO TITLE")
    val currentAttractEntry: DemoLoopEntry?
        get() = demoLoop?.entries?.getOrNull(attractIndex)

    val mainMenuItems: List<String>
        get() = if (config.demo) listOf(
            "NEW GAME", "MEGADOOM", "LOAD GAME", "SAVE GAME", "SETTINGS", "DEMO", "QUIT")
        else when (config.door) {
            FrontDoor.CAMPAIGN -> listOf("NEW GAME", "CHAPTER SELECT", "TROPHIES", "LOAD GAME", "OPTIONS", "QUIT")
            FrontDoor.ENGINE -> listOf("MEGADOOM", "PROFILE", "LOAD GAME", "OPTIONS", "QUIT")
        }

    fun onAction(action: MenuAction) {
        when (phase) {
            GamePhase.SPLASH -> if (action == MenuAction.ANY_KEY || action == MenuAction.CONFIRM) {
                phase = GamePhase.TITLE; attractTics = 0
            }
            GamePhase.TITLE -> if (action == MenuAction.ANY_KEY || action == MenuAction.CONFIRM) {
                phase = GamePhase.MAIN_MENU; menuCursor = 0
            }
            GamePhase.ATTRACT -> { phase = GamePhase.TITLE; attractTics = 0 }
            GamePhase.MAIN_MENU -> menuNav(mainMenuItems.size, action) {
                when (mainMenuItems[menuCursor]) {
                    "NEW GAME" -> if (config.demo) {
                        phase = GamePhase.SKILL_SELECT; menuCursor = config.skill - 1
                    } else { phase = GamePhase.CHAPTER_SELECT; menuCursor = position.chapterIndex }
                    // MegaDooM = baked-pack selection only
                    // (MegaDooMCatalog/MegaDooMScreen); never a
                    // picker/import. No catalog baked = toast,
                    // fail closed on the main menu.
                    "MEGADOOM" -> {
                        val screen = megaDooMScreen
                        if (screen == null) toast = "NO BAKED CATALOG"
                        else {
                            phase = GamePhase.MEGADOOM_SELECT
                            menuCursor = screen.cursorInWindow
                        }
                    }
                    "LOAD GAME" -> if (config.demo) { phase = GamePhase.LOAD_MENU; menuCursor = 0 }
                    "SAVE GAME" -> if (config.demo) {
                        if (hasGame) { saveReturn = GamePhase.MAIN_MENU; phase = GamePhase.SAVE_MENU; menuCursor = 0 }
                        else toast = "NO GAME IN PROGRESS"
                    }
                    "SETTINGS" -> if (config.demo) {
                        settingsReturn = GamePhase.MAIN_MENU
                        phase = GamePhase.SETTINGS; menuCursor = 0
                    }
                    "DEMO" -> if (config.demo) {
                        phase = GamePhase.ATTRACT; events += ShellEvent.StartAttract
                    }
                    "CHAPTER SELECT" -> { phase = GamePhase.CHAPTER_SELECT; menuCursor = position.chapterIndex }
                    "TROPHIES" -> phase = GamePhase.TROPHIES
                    "QUIT" -> { quitReturn = GamePhase.MAIN_MENU; phase = GamePhase.QUIT_CONFIRM; menuCursor = 0 }
                    else -> Unit // LOAD GAME / OPTIONS / PROFILE: host panels
                }
            }
            GamePhase.LOAD_MENU -> menuNav(UltraDooM.SAVE_SLOTS.size, action) {
                if (slotOccupied.getOrElse(menuCursor) { false }) {
                    events += ShellEvent.LoadSlot(UltraDooM.SAVE_SLOTS[menuCursor])
                } else toast = "EMPTY SLOT"
            }
            GamePhase.SAVE_MENU -> menuNav(UltraDooM.SAVE_SLOTS.size, action) {
                events += ShellEvent.SaveSlot(UltraDooM.SAVE_SLOTS[menuCursor])
                phase = saveReturn
                menuCursor = 0
            }
            GamePhase.SETTINGS -> when (action) {
                MenuAction.UP -> menuCursor =
                    (menuCursor + demoSettings.rows().size - 1) % demoSettings.rows().size
                MenuAction.DOWN -> menuCursor =
                    (menuCursor + 1) % demoSettings.rows().size
                MenuAction.LEFT, MenuAction.RIGHT -> {
                    demoSettings = demoSettings.adjust(
                        menuCursor, if (action == MenuAction.RIGHT) 1 else -1)
                    events += ShellEvent.SettingsChanged(demoSettings)
                }
                MenuAction.CONFIRM -> if (menuCursor == demoSettings.rows().lastIndex) {
                    phase = settingsReturn; menuCursor = 0
                } else {
                    demoSettings = demoSettings.adjust(menuCursor, 1)
                    events += ShellEvent.SettingsChanged(demoSettings)
                }
                MenuAction.BACK -> { phase = settingsReturn; menuCursor = 0 }
                else -> Unit
            }
            GamePhase.MEGADOOM_SELECT -> {
                val screen = megaDooMScreen
                if (screen == null) {
                    phase = GamePhase.MAIN_MENU; menuCursor = 0
                } else when (val event = screen.onAction(action)) {
                    is MegaDooMScreen.Event.Select ->
                        events += ShellEvent.SelectBakedPack(event.id)
                    is MegaDooMScreen.Event.AlreadyActive -> {
                        phase = GamePhase.SKILL_SELECT
                        menuCursor = config.skill - 1
                    }
                    MegaDooMScreen.Event.Close -> {
                        phase = GamePhase.MAIN_MENU; menuCursor = 0
                    }
                    MegaDooMScreen.Event.None ->
                        menuCursor = screen.cursorInWindow
                }
            }
            GamePhase.CHAPTER_SELECT -> menuNav(Campaign.chapters.size, action) {
                position = position.copy(chapterIndex = menuCursor, mapIndex = 0, branch = null)
                phase = GamePhase.SKILL_SELECT; menuCursor = config.skill - 1
            }
            GamePhase.SKILL_SELECT -> menuNav(5, action) {
                config = config.copy(skill = menuCursor + 1)
                carryover = CarryoverRules.entering(
                    PlayerCarryover.PISTOL_START, config.effectiveMode,
                    chapterBoundary = true, newGamePlus = position.newGamePlus,
                    settings = config.settings,
                )
                directorCarryIn = 0 // new game: Hell does not remember
                endCluster() // host rebinds if the entry routes stitch
                phase = GamePhase.PLAYING
            }
            GamePhase.PLAYING -> when (action) {
                MenuAction.PAUSE -> { phaseBeforePause = phase; phase = GamePhase.PAUSED; menuCursor = 0 }
                MenuAction.AUTOMAP_TOGGLE -> phase = GamePhase.AUTOMAP
                MenuAction.QUIT_REQUEST -> phase = GamePhase.QUIT_CONFIRM
                else -> Unit
            }
            GamePhase.AUTOMAP -> when (action) {
                MenuAction.AUTOMAP_TOGGLE, MenuAction.BACK -> phase = GamePhase.PLAYING
                MenuAction.PAUSE -> { phaseBeforePause = phase; phase = GamePhase.PAUSED }
                else -> Unit
            }
            GamePhase.PAUSED -> if (config.demo) {
                when (action) {
                    MenuAction.PAUSE, MenuAction.BACK -> phase = phaseBeforePause
                    MenuAction.UP -> menuCursor =
                        (menuCursor + pauseMenuItems.size - 1) % pauseMenuItems.size
                    MenuAction.DOWN -> menuCursor = (menuCursor + 1) % pauseMenuItems.size
                    MenuAction.CONFIRM -> when (pauseMenuItems[menuCursor]) {
                        "RESUME" -> phase = phaseBeforePause
                        "SAVE GAME" -> { saveReturn = GamePhase.PAUSED; phase = GamePhase.SAVE_MENU; menuCursor = 0 }
                        "SETTINGS" -> {
                            settingsReturn = GamePhase.PAUSED
                            phase = GamePhase.SETTINGS; menuCursor = 0
                        }
                        "QUIT TO TITLE" -> {
                            phase = GamePhase.TITLE; attractTics = 0; menuCursor = 0
                        }
                    }
                    else -> Unit
                }
            } else when (action) {
                MenuAction.PAUSE, MenuAction.BACK, MenuAction.CONFIRM -> phase = phaseBeforePause
                MenuAction.QUIT_REQUEST -> phase = GamePhase.QUIT_CONFIRM
                else -> Unit
            }
            GamePhase.INTERMISSION -> if (action == MenuAction.CONFIRM || action == MenuAction.ANY_KEY) {
                phase = if (position.isFinaleMap || position.branch != null) GamePhase.FINALE
                    else GamePhase.PLAYING
            }
            GamePhase.FINALE -> if (action == MenuAction.CONFIRM || action == MenuAction.ANY_KEY) {
                phase = if (position.isCampaignEnd) GamePhase.CAST else GamePhase.PLAYING
            }
            GamePhase.CAST -> if (action == MenuAction.CONFIRM || action == MenuAction.BACK) {
                phase = GamePhase.TITLE
            }
            GamePhase.TROPHIES -> if (action == MenuAction.CONFIRM || action == MenuAction.BACK) {
                phase = GamePhase.MAIN_MENU
            }
            GamePhase.QUIT_CONFIRM -> when (action) {
                MenuAction.UP, MenuAction.DOWN, MenuAction.LEFT, MenuAction.RIGHT ->
                    menuCursor = 1 - menuCursor.coerceIn(0, 1)
                MenuAction.CONFIRM -> if (config.demo && menuCursor == 0) {
                    events += ShellEvent.QuitApp
                } else if (config.demo) {
                    phase = quitReturn; menuCursor = 0
                } else phase = GamePhase.TITLE
                MenuAction.BACK -> phase =
                    if (config.demo) quitReturn else GamePhase.PLAYING
                else -> Unit
            }
        }
    }

    private fun menuNav(count: Int, action: MenuAction, confirm: () -> Unit) {
        when (action) {
            MenuAction.UP -> menuCursor = (menuCursor + count - 1) % count
            MenuAction.DOWN -> menuCursor = (menuCursor + 1) % count
            MenuAction.CONFIRM -> confirm()
            MenuAction.BACK -> {
                phase = if (config.demo && phase == GamePhase.SAVE_MENU)
                    saveReturn else GamePhase.MAIN_MENU
                menuCursor = 0
            }
            else -> Unit
        }
    }

    /** Title idle -> attract. With a DEMOLOOP (M9) the attract
     *  phase cycles its entries: art entries hold for their duration
     *  (secondary lump = music, host-side), demo entries hold for a
     *  host-reported playback length via [attractDemoFinished]. */
    fun tickTitle() {
        if (phase == GamePhase.SPLASH) {
            if (++splashTics >= UltraDooM.SPLASH_TICS) {
                phase = GamePhase.TITLE; attractTics = 0
            }
        } else if (phase == GamePhase.TITLE && ++attractTics >= 35 * 15) {
            phase = GamePhase.ATTRACT; attractTics = 0
            if (config.demo) events += ShellEvent.StartAttract
            attractIndex = 0; attractEntryTics = 0
        } else if (phase == GamePhase.ATTRACT) {
            val entry = currentAttractEntry ?: return
            attractEntryTics++
            if (!entry.isDemo) {
                val holdTics = maxOf(1, (entry.durationSeconds * 35).toInt())
                if (attractEntryTics >= holdTics) advanceAttract()
            }
        }
    }

    /** Host reports attract demo playback finished; next entry. */
    fun attractDemoFinished() {
        if (phase == GamePhase.ATTRACT) advanceAttract()
    }

    private fun advanceAttract() {
        val loop = demoLoop ?: return
        attractIndex = (attractIndex + 1) % loop.entries.size
        attractEntryTics = 0
    }

    /**
     * Bind the running simulator's lump as the active stitched
     * cluster (host calls after a successful stitch start or a
     * cluster-save load). Refuses unless [origins] are the
     * consecutive campaign maps starting at [position]
     * ([SeamCaller.isConsecutiveCluster]); an explicit stitch
     * start outside the campaign position therefore plays the
     * lump but exits with the legacy single-step advance.
     * Refusal is fail-closed: it also drops any stale cluster
     * binding and exit latch, so an explicit re-start of the
     * same lump during intermission (position already past the
     * cluster, latch set) cannot have its exit swallowed as
     * [AdvanceResult.AlreadyAdvanced] by the previous boundary.
     */
    fun beginCluster(origins: List<String>, lumpName: String): Boolean {
        // Merged Op1 secret return re-enters the lump at campaign
        // position E1M4 (origins start E1M1): bind it too, exit
        // advance rebases by exit origin (Op1MergedHost).
        // A registered merged lump (Op2..Op4) binds at its entry
        // position and, with a secret return, at the return
        // origin's position too (E9M4 at E2M6, E9M6 at E3M7).
        // MergedOperationHost.isConsecutive, not the stitch
        // guard: the stitch plan leaves E3M3..E3M7 unassigned,
        // which must not refuse the registered E9M6 lump.
        val mergedDef = MergedOperationHost.definitionForOrigins(origins)
        val mergedBind = (Op1MergedHost.isMergedCluster(origins) &&
            position.mapIndex == Op1MergedHost.origins.indexOf("E1M4") &&
            SeamCaller.isConsecutiveCluster(
                position.copy(mapIndex = 0), origins)) ||
            (mergedDef != null &&
                position.chapterIndex == mergedDef.entryChapterIndex &&
                (position.mapIndex == mergedDef.entryMapIndex ||
                    (mergedDef.returnOrigin != null &&
                        position.mapIndex == mergedDef.entryMapIndex +
                            mergedDef.origins.indexOf(
                                mergedDef.returnOrigin))) &&
                MergedOperationHost.isConsecutive(mergedDef, position))
        if (!mergedBind &&
            !SeamCaller.isConsecutiveCluster(position, origins)) {
            endCluster()
            return false
        }
        activeClusterOrigins = origins
        clusterLumpName = lumpName
        clusterExitConsumed = false
        return true
    }

    /** Single-map play resumes (host map start / load / attract):
     *  drop any cluster binding and its exit latch. */
    fun endCluster() {
        activeClusterOrigins = null
        clusterLumpName = null
        clusterExitConsumed = false
    }

    /**
     * Level exited in the simulator: record intermission, advance the
     * campaign, compute carryover for the next map. Returns the advance
     * result; host loads position.mapLumpName() and applies [carryover].
     *
     * Cluster exit (Round 18): while a stitched cluster is active the
     * advance runs from the cluster's final origin, so the campaign
     * lands on the map AFTER the cluster (secret exit: the final
     * origin's secret target) instead of replaying origin two. The
     * boundary advances exactly once: a repeated exit event from the
     * same lump returns [AdvanceResult.AlreadyAdvanced] and changes
     * nothing -- no second advance, toll, or carry recompute.
     */
    fun onLevelComplete(sim: Simulator): AdvanceResult {
        if (clusterExitConsumed && sim.map.name == clusterLumpName) {
            return AdvanceResult.AlreadyAdvanced
        }
        val cluster = activeClusterOrigins
        // Merged Op1 lump: the live secret exit is internal (E1M3)
        // and the live normal exit is E1M5's, while position still
        // names E1M1 -- advance from the exit's origin, not the
        // cluster-final origin for both (that sent secret exits
        // past E1M9 and normal exits to E1M2's successor logic).
        val exitPosition = Op1MergedHost.exitAdvancePosition(
            position, cluster, sim.secretExit,
        ) ?: MergedOperationHost.exitAdvancePosition(
            position, cluster, sim.secretExit,
        ) ?: cluster?.let {
            SeamCaller.clusterExitPosition(position, it)
        } ?: position
        lastIntermission = IntermissionStats.from(sim, exitPosition.mapLumpName())
        // UMAPINFO partime overrides the par table (M9).
        umapInfo?.mapNamed(exitPosition.mapLumpName())?.parTimeSeconds?.let { par ->
            lastIntermission = lastIntermission?.copy(
                parTics = par * Simulator.TICS_PER_SECOND)
        }
        // ID24 reset exits (2069-2074): inventory resets regardless
        // of campaign mode (M9).
        val finished = if (sim.resetInventoryOnExit) {
            PlayerCarryover.PISTOL_START
        } else PlayerCarryover.from(sim)
        // Named-elite trophies slain this map join the trophy case
        // before advancing (DirectorZones wiring).
        if (sim.directorTrophyNames.isNotEmpty()) {
            position = position.copy(
                trophies = position.trophies + sim.directorTrophyNames)
        }
        // Re-derive from the trophy-merged position so the rebase
        // carries trophies/branch state into the advance.
        val advanceFrom = Op1MergedHost.exitAdvancePosition(
            position, cluster, sim.secretExit,
        ) ?: MergedOperationHost.exitAdvancePosition(
            position, cluster, sim.secretExit,
        ) ?: cluster?.let {
            SeamCaller.clusterExitPosition(position, it)
        } ?: position
        val result = CampaignAdvance.advance(advanceFrom, sim.secretExit)
        // Carry consumption wiring (lane07): the exit ledger's
        // capped carry becomes the next map's recorded carry-in.
        // Inert maps fed no MAP_EXIT, so this is zero for them.
        directorCarryIn = if (sim.directorActive) {
            dev.sovereign.nodesengine.core.DirectorFairness
                .carryInPoints(sim.directorExitCarry)
        } else 0
        when (result) {
            is AdvanceResult.NextMap -> {
                position = result.position
                carryover = CarryoverRules.entering(
                    finished, config.effectiveMode, result.chapterBoundary,
                    settings = config.settings,
                )
                phase = GamePhase.INTERMISSION
            }
            is AdvanceResult.EnterBranch -> {
                position = result.position
                carryover = finished // branch entry: full carry, no toll
                phase = GamePhase.INTERMISSION
            }
            is AdvanceResult.ReturnFromBranch -> {
                position = result.position
                carryover = finished
                phase = GamePhase.INTERMISSION
            }
            AdvanceResult.CampaignComplete -> {
                carryover = finished
                directorCarryIn = 0 // no next map; NG+ starts clean
                phase = GamePhase.INTERMISSION
            }
            // Unreachable: CampaignAdvance never returns this; the
            // latch above is its only producer.
            AdvanceResult.AlreadyAdvanced -> Unit
        }
        if (cluster != null) {
            // Boundary consumed: unbind the cluster, keep the lump
            // identity + latch so a repeated exit event from the
            // same lump is recognised until the next map binds.
            activeClusterOrigins = null
            clusterExitConsumed = true
        }
        return result
    }

    /** Touch tap in 320x200 menu coords (WO-D3): row = select+confirm,
     *  title/splash/attract tap advances. Returns true if consumed. */
    fun onTouchTap(x: Int, y: Int): Boolean {
        val items = when (phase) {
            GamePhase.MAIN_MENU -> mainMenuItems
            GamePhase.MEGADOOM_SELECT ->
                megaDooMScreen?.visibleRows() ?: return false
            GamePhase.SKILL_SELECT -> List(5) { "" }
            GamePhase.LOAD_MENU, GamePhase.SAVE_MENU -> slotLabels
            GamePhase.SETTINGS -> demoSettings.rows()
            GamePhase.PAUSED -> if (config.demo) pauseMenuItems else return false
            GamePhase.QUIT_CONFIRM -> listOf("YES", "NO")
            GamePhase.SPLASH, GamePhase.TITLE, GamePhase.ATTRACT -> {
                onAction(MenuAction.ANY_KEY); return true
            }
            else -> return false
        }
        val row = MenuGeometry.hitRow(x, y, items.size)
        if (row < 0) return false
        if (phase == GamePhase.MEGADOOM_SELECT) {
            // Row is window-relative; the screen model owns cursor.
            val screen = megaDooMScreen ?: return false
            when (val event = screen.onTouchRow(row)) {
                is MegaDooMScreen.Event.Select ->
                    events += ShellEvent.SelectBakedPack(event.id)
                is MegaDooMScreen.Event.AlreadyActive -> {
                    phase = GamePhase.SKILL_SELECT
                    menuCursor = config.skill - 1
                }
                else -> menuCursor = screen.cursorInWindow
            }
            return true
        }
        menuCursor = row
        onAction(MenuAction.CONFIRM)
        return true
    }

    /** Host: baked pack [id] loaded hash-exact and installed.
     *  Proceed to skill select for that pack's start map. */
    fun onBakedPackLoaded(id: String) {
        megaDooMScreen?.markActive(id)
        if (phase == GamePhase.MEGADOOM_SELECT) {
            phase = GamePhase.SKILL_SELECT
            menuCursor = config.skill - 1
        }
    }

    /** Host: baked pack load failed closed; stay on the catalog
     *  screen with the previously installed pack still active. */
    fun onBakedPackFailed(message: String) {
        toast = message.take(48).uppercase()
        if (phase == GamePhase.MEGADOOM_SELECT) {
            menuCursor = megaDooMScreen?.cursorInWindow ?: 0
        }
    }

    fun restoreSave(
        position: CampaignPosition,
        config: FrontDoorConfig,
        carryover: PlayerCarryover? = null,
        phase: GamePhase = GamePhase.PLAYING,
        directorCarryIn: Int = 0,
    ) {
        this.position = position
        this.config = config
        if (carryover != null) this.carryover = carryover
        this.directorCarryIn =
            dev.sovereign.nodesengine.core.DirectorFairness
                .carryInPoints(directorCarryIn)
        // A restored save is single-map until the host proves the
        // save's lump is the prepared cluster and rebinds it.
        endCluster()
        this.phase = phase
    }

    /** Host seam wiring: the seam checkpoint's post-toll carryover
     *  becomes the shell carryover exactly once at chamber entry,
     *  so intermission, save, and next-map start all read the same
     *  boundary record (no second toll at map load). */
    fun adoptCarryover(
        carryover: PlayerCarryover, directorCarryIn: Int = 0,
    ) {
        this.carryover = carryover
        this.directorCarryIn =
            dev.sovereign.nodesengine.core.DirectorFairness
                .carryInPoints(directorCarryIn)
    }
}


/** Host-side effects the shell requests (WO-D3/D4/D5). */
sealed interface ShellEvent {
    data class SaveSlot(val slot: Int) : ShellEvent
    data class LoadSlot(val slot: Int) : ShellEvent
    data class SettingsChanged(val settings: DemoSettings) : ShellEvent
    /** MegaDooM: load baked catalog pack [id] (slug id only; the
     *  host supplies that entry's baked assets, PackLoader
     *  hash-verifies). Report via onBakedPackLoaded/Failed. */
    data class SelectBakedPack(val id: String) : ShellEvent
    data object StartAttract : ShellEvent
    data object QuitApp : ShellEvent
}
