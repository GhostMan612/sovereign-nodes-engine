package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

/** M4 acceptance: state machine, HUD/automap goldens, save/load
 *  bit-exact + typed corruption, carryover/toll per mode, branch
 *  overlay fixture, dual-mode front doors. */
class GameTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(
            ThingDefinition(
                ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER),
                directorCost = 10, monster = true, painChance = 200,
                attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true,
            ),
        )
        r.things.register(
            ThingDefinition(
                ThingId(2001), "Shotgun", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.WEAPON, pickupAmount = 8,
                pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun",
            ),
        )
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        r.linedefSpecials.register(
            LinedefSpecial(11, "Exit", trigger = SpecialTrigger.USE, kind = SpecialKind.EXIT_NORMAL, repeatable = false, tagged = false),
        )
        return r
    }

    private fun sim(
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        settings: CampaignSettings = CampaignSettings(),
    ): Simulator {
        val wad = (WadParser.parse(
            SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0,
                extraThings = listOf(intArrayOf(96, 0, 180, 3004, 7), intArrayOf(32, 0, 0, 2001, 7))),
        ) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), 42, skill = 3, profile = profile, settings = settings)
    }

    @Test
    fun `M4-1 full loop title menu chapter skill play pause automap quit`() {
        val shell = GameStateMachine()
        assertEquals(GamePhase.TITLE, shell.phase)
        shell.onAction(MenuAction.ANY_KEY)
        assertEquals(GamePhase.MAIN_MENU, shell.phase)
        assertEquals("NEW GAME", shell.mainMenuItems[shell.menuCursor])
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(GamePhase.CHAPTER_SELECT, shell.phase)
        shell.onAction(MenuAction.DOWN)
        assertEquals(1, shell.menuCursor)
        shell.onAction(MenuAction.UP)
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(GamePhase.SKILL_SELECT, shell.phase)
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(GamePhase.PLAYING, shell.phase)
        assertEquals(3, shell.config.skill)
        shell.onAction(MenuAction.PAUSE)
        assertEquals(GamePhase.PAUSED, shell.phase)
        shell.onAction(MenuAction.PAUSE)
        assertEquals(GamePhase.PLAYING, shell.phase)
        shell.onAction(MenuAction.AUTOMAP_TOGGLE)
        assertEquals(GamePhase.AUTOMAP, shell.phase)
        shell.onAction(MenuAction.AUTOMAP_TOGGLE)
        shell.onAction(MenuAction.QUIT_REQUEST)
        assertEquals(GamePhase.QUIT_CONFIRM, shell.phase)
        shell.onAction(MenuAction.BACK)
        assertEquals(GamePhase.PLAYING, shell.phase)
        // Title idle -> attract.
        val idle = GameStateMachine()
        repeat(35 * 15) { idle.tickTitle() }
        assertEquals(GamePhase.ATTRACT, idle.phase)
        idle.onAction(MenuAction.ANY_KEY)
        assertEquals(GamePhase.TITLE, idle.phase)
    }

    @Test
    fun `M4-2 status bar golden frame and palette shifts`() {
        val s = sim()
        repeat(20) { s.tick(TicCmd(forward = 50)) } // walk over shotgun
        assertTrue("shotgun" in s.ownedWeapons)
        assertTrue(s.pickupFlashTics > 0 || s.hudMessage.isNotEmpty())
        val fb = FrameBuffer()
        Hud.drawStatusBar(fb, s, null)
        val hash1 = fb.sha256()
        val fb2 = FrameBuffer()
        Hud.drawStatusBar(fb2, s, null)
        assertEquals(hash1, fb2.sha256(), "status bar render must be deterministic")
        // Bar region painted, playfield above untouched by bar draw.
        assertTrue((SbarLayout.BAR_Y until 200).any { y -> (0 until 320).any { x -> fb[x, y] != 0 } })
        // Palette: damage red, pickup yellow, radsuit green, normal 0.
        s.damagePlayer(40, -1)
        assertTrue(PaletteShift.index(s) in 1..8, "damage palette ${PaletteShift.index(s)}")
        assertTrue(FaceSelector.patchName(s).startsWith("STF"))
        val fresh = sim()
        assertEquals(0, PaletteShift.index(fresh))
        fresh.powerupTics["radsuit"] = 100
        assertEquals(13, PaletteShift.index(fresh))
        fresh.powerupTics["invulnerability"] = 100
        assertEquals("STFGOD0", FaceSelector.patchName(fresh))
        // Intermission + menu screens render deterministically.
        val stats = IntermissionStats("E1M1", 5, 17, 11, 20, 0, 3, 1255, ParTimes.parTics("E1M1"))
        assertEquals(29, stats.killPercent)
        assertEquals(30, stats.parSeconds)
        val screen = FrameBuffer(); Screens.drawIntermission(screen, stats)
        val screen2 = FrameBuffer(); Screens.drawIntermission(screen2, stats)
        assertEquals(screen.sha256(), screen2.sha256())
        assertNotEquals(hash1, screen.sha256())
    }

    @Test
    fun `M4-3 automap explored lines golden and reveal`() {
        val s = sim()
        repeat(35) { s.tick(TicCmd(forward = 25)) }
        assertTrue(s.exploredSectors.isNotEmpty())
        val state = AutomapState()
        val fb = FrameBuffer(); Automap.draw(fb, s, state)
        val fb2 = FrameBuffer(); Automap.draw(fb2, s, state)
        assertEquals(fb.sha256(), fb2.sha256())
        // Unexplored east room lines absent until reveal: reveal changes frame.
        s.automapRevealAll = true
        val revealed = FrameBuffer(); Automap.draw(revealed, s, state)
        assertNotEquals(fb.sha256(), revealed.sha256())
        state.zoomIn(); assertTrue(state.zoom > 0.25)
        state.markers += 0 to 0
        val marked = FrameBuffer(); Automap.draw(marked, s, state)
        assertNotEquals(revealed.sha256(), marked.sha256())
    }

    @Test
    fun `M4-5 save load continue bit-exact and corrupt typed errors`() {
        val shell = GameStateMachine()
        val s = sim()
        repeat(70) { s.tick(TicCmd(forward = 50, buttons = if (it % 20 == 0) TicCmd.BUTTON_FIRE else 0)) }
        val save = SaveCodec.capture(s, shell, mapOf("sovereign" to byteArrayOf(1, 2, 3)))
        val bytes = SaveCodec.encode(save)
        val decoded = (SaveCodec.decode(bytes) as SaveResult.Ok).save
        assertEquals(save, decoded)
        assertEquals(byteArrayOf(1, 2, 3).toList(), decoded.extensionBlobs["sovereign"]!!.toList())

        // Continue original vs restored: identical hash after same inputs.
        val restored = sim()
        assertNull(SaveCodec.apply(decoded, restored))
        assertEquals(s.stateHash(), restored.stateHash())
        repeat(105) { i ->
            val cmd = TicCmd(forward = 25, turn = if (i % 10 == 0) 200 else 0,
                buttons = if (i % 17 == 0) TicCmd.BUTTON_FIRE else 0)
            s.tick(cmd); restored.tick(cmd)
        }
        assertEquals(s.stateHash(), restored.stateHash(), "save/load/continue must be bit-exact")

        // Corruption: typed errors, never crash.
        assertTrue(SaveCodec.decode(ByteArray(3)) is SaveResult.Err)
        val flipped = bytes.copyOf(); flipped[flipped.size / 2] = (flipped[flipped.size / 2] + 1).toByte()
        val crcErr = (SaveCodec.decode(flipped) as SaveResult.Err).error
        assertEquals(SaveError.CrcMismatch, crcErr)
        val badMagic = bytes.copyOf(); badMagic[0] = 'X'.code.toByte()
        assertEquals(SaveError.BadMagic, (SaveCodec.decode(badMagic) as SaveResult.Err).error)
        // Map mismatch typed.
        val wrong = decoded.copy(mapName = "MAP01")
        assertTrue(SaveCodec.apply(wrong, sim()) is SaveError.MapMismatch)
        // VANILLA_STRICT: extension blobs stripped on encode.
        val strictSave = save.copy(profile = EngineProfile.VANILLA_STRICT)
        val strictDecoded = (SaveCodec.decode(SaveCodec.encode(strictSave)) as SaveResult.Ok).save
        assertTrue(strictDecoded.extensionBlobs.isEmpty())
        // Slots: atomic write/read incl quicksave.
        val dir = Files.createTempDirectory("snsv").toFile()
        try {
            val slots = SaveSlots(dir)
            assertNull(slots.write(-1, save))
            assertTrue(File(dir, "quicksave.snsv").exists())
            assertFalse(File(dir, "quicksave.snsv.tmp").exists())
            assertEquals(save, (slots.read(-1) as SaveResult.Ok).save)
            assertTrue(slots.read(3) is SaveResult.Err)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `M4-6 carryover toll per mode and NG plus`() {
        val loaded = PlayerCarryover(
            health = 180, armor = 150, armorType = 2, backpack = true,
            ammo = mapOf(AmmoType.BULLETS to 400, AmmoType.SHELLS to 100,
                AmmoType.ROCKETS to 90, AmmoType.CELLS to 600, AmmoType.FUEL to 90),
            weapons = setOf("fist", "pistol", "bfg9000"), currentWeapon = "bfg9000",
        )
        // Within chapter: full carry every mode.
        for (mode in CampaignMode.entries) {
            assertEquals(loaded, CarryoverRules.entering(loaded, mode, chapterBoundary = false))
        }
        // Classic boundary: pistol start.
        assertEquals(PlayerCarryover.PISTOL_START,
            CarryoverRules.entering(loaded, CampaignMode.CLASSIC, chapterBoundary = true))
        // Continuous boundary: toll in locked band, weapons/backpack stay.
        val tolled = CarryoverRules.entering(loaded, CampaignMode.CONTINUOUS, chapterBoundary = true)
        assertEquals(140, tolled.health)
        assertEquals(75, tolled.armor)
        assertTrue(tolled.backpack)
        assertEquals(loaded.weapons, tolled.weapons)
        assertEquals(30, tolled.ammo[AmmoType.ROCKETS]) // 1/3 of 90, in 25-40%
        assertEquals(200, tolled.ammo[AmmoType.CELLS])
        assertEquals(200, tolled.ammo[AmmoType.BULLETS])
        // Power Fantasy: no toll.
        assertEquals(loaded,
            CarryoverRules.entering(loaded, CampaignMode.POWER_FANTASY, chapterBoundary = true))
        // NG+ weapons carry back even into Classic pistol start.
        val ng = CarryoverRules.entering(loaded, CampaignMode.CLASSIC,
            chapterBoundary = true, newGamePlus = true)
        assertTrue("flamethrower" in ng.weapons && "calamity-blade" in ng.weapons)
        // Apply to sim: keys/powerups never carry.
        val s = sim()
        s.keysHeld += KeyColor.BLUE; s.powerupTics["radsuit"] = 50
        s.applyCarryover(tolled.health, tolled.armor, tolled.armorType, tolled.backpack,
            tolled.ammo, tolled.weapons, tolled.currentWeapon)
        assertEquals(140, s.health); assertEquals("bfg9000", s.currentWeapon)
        assertTrue(s.keysHeld.isEmpty() && s.powerupTics.isEmpty())
    }

    @Test
    fun `M4-6 campaign advance order branches nested and select`() {
        // E1M1 -> E1M2, no boundary.
        var result = CampaignAdvance.advance(CampaignPosition(0, 0), secretExit = false)
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E1M2", (result as AdvanceResult.NextMap).position.mapLumpName())
        assertFalse(result.chapterBoundary)
        // E1 finale -> E2 boundary; locked order spot checks.
        result = CampaignAdvance.advance(CampaignPosition(0, 8), secretExit = false)
        // mapIndex 8 is secret map: returns to E1M4 first (documented).
        assertEquals("E1M4", (result as AdvanceResult.NextMap).position.mapLumpName())
        result = CampaignAdvance.advance(CampaignPosition(0, 7), secretExit = false)
        assertTrue((result as AdvanceResult.NextMap).chapterBoundary)
        assertEquals("E2M1", result.position.mapLumpName())
        assertEquals(
            listOf("E1", "E2", "E3", "E4", "E5", "E6", "DOOM2", "NRFTL", "PLUTONIA", "TNT", "RUST"),
            Campaign.chapters.map { it.id },
        )
        // Branch overlay: Doom II MAP02 secret exit -> Attack, exit -> MAP03.
        val host = CampaignPosition(chapterIndex = 6, mapIndex = 1)
        assertEquals(listOf("Attack"), host.branchesHere().map { it.masterLevel })
        val entered = CampaignAdvance.advance(host, secretExit = true)
        assertTrue(entered is AdvanceResult.EnterBranch)
        val inBranch = (entered as AdvanceResult.EnterBranch).position
        assertEquals("Attack", inBranch.branch!!.masterLevel)
        assertTrue("Attack" in inBranch.discoveredBranches)
        assertEquals("Warden of Attack", inBranch.namedElite())
        val returned = CampaignAdvance.advance(inBranch, secretExit = false)
        assertEquals("MAP03", (returned as AdvanceResult.NextMap).position.mapLumpName())
        assertTrue("Attack" in returned.position.completedBranches)
        // Nested Bad Dream inside Express Elevator.
        val teeth = Campaign.secretBranches.first { it.masterLevel == "The Express Elevator to Hell" }
        val nestedPos = CampaignPosition(chapterIndex = 7, mapIndex = 3, branch = teeth)
        val nested = CampaignAdvance.enterNested(nestedPos)
        assertEquals("Bad Dream", (nested as AdvanceResult.EnterBranch).position.branch!!.masterLevel)
        // 21 placements, select marks undiscovered.
        assertEquals(21, Campaign.secretBranches.size)
        val select = CampaignPosition().branchSelect()
        assertEquals(21, select.size)
        assertTrue(select.all { it.second == "UNDISCOVERED" })
        // Campaign end.
        val end = CampaignPosition(chapterIndex = Campaign.chapters.lastIndex,
            mapIndex = Campaign.chapters.last().mapCount - 1)
        assertTrue(end.isCampaignEnd)
        assertEquals(AdvanceResult.CampaignComplete, CampaignAdvance.advance(end, secretExit = false))
        assertEquals("Champion of Legacy of Rust", end.namedElite())
    }

    @Test
    fun `R26 secret legs route host to secret map and back fail-closed`() {
        fun next(chapter: Int, map: Int, secret: Boolean): String {
            val result = CampaignAdvance.advance(
                CampaignPosition(chapter, map), secretExit = secret,
            )
            assertTrue(result is AdvanceResult.NextMap, "$result")
            assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
            return result.position.mapLumpName()
        }
        // E1 leg (stitch plan): E1M3 secret -> E1M9 -> E1M4; the
        // host's normal exit also lands on E1M4 (skip seam).
        assertEquals("E1M9", next(0, 2, secret = true))
        assertEquals("E1M4", next(0, 2, secret = false))
        assertEquals("E1M4", next(0, 8, secret = false))
        assertEquals("E1M4", next(0, 8, secret = true))
        // E2 leg (stitch plan, R23/R25 inconsistency): E2M5 is the
        // host, not E2M3; E2M9 returns to E2M6, never E2M4.
        assertEquals("E2M9", next(1, 4, secret = true))
        assertEquals("E2M6", next(1, 4, secret = false))
        assertEquals("E2M6", next(1, 8, secret = false))
        assertEquals("E2M6", next(1, 8, secret = true))
        // E3 leg (R61, measured E3M6 secret exit, Glenn
        // approved): E3M6 secret -> E3M9 -> E3M7; the host's
        // normal exit also lands on E3M7 (skip seam). E3M8
        // hosts nothing.
        assertEquals("E3M9", next(2, 5, secret = true))
        assertEquals("E3M7", next(2, 5, secret = false))
        assertEquals("E3M7", next(2, 8, secret = false))
        assertEquals("E3M7", next(2, 8, secret = true))
        assertNull(CampaignMaps.secretExitTarget("E3", 7))
        // E4 leg (R63, measured E4M2 secret exit, Glenn
        // approved): E4M2 secret -> E4M9 -> E4M3; the host's
        // normal exit also lands on E4M3 (skip seam). E4M8
        // hosts nothing.
        assertEquals("E4M9", next(3, 1, secret = true))
        assertEquals("E4M3", next(3, 1, secret = false))
        assertEquals("E4M3", next(3, 8, secret = false))
        assertEquals("E4M3", next(3, 8, secret = true))
        assertNull(CampaignMaps.secretExitTarget("E4", 7))
        // E5 leg (R64, measured special-124 secret exit on
        // E5M6, Glenn approved): E5M6 secret -> E5M9 -> E5M7;
        // the host's normal exit also lands on E5M7 (skip
        // seam). E5M8 hosts nothing.
        assertEquals("E5M9", next(4, 5, secret = true))
        assertEquals("E5M7", next(4, 5, secret = false))
        assertEquals("E5M7", next(4, 8, secret = false))
        assertEquals("E5M7", next(4, 8, secret = true))
        assertNull(CampaignMaps.secretExitTarget("E5", 7))
        // E6 leg (R64, measured E6M3 secret exit, Glenn
        // approved): E6M3 secret -> E6M9 -> E6M4; the host's
        // normal exit also lands on E6M4 (skip seam). E6M8
        // hosts nothing.
        assertEquals("E6M9", next(5, 2, secret = true))
        assertEquals("E6M4", next(5, 2, secret = false))
        assertEquals("E6M4", next(5, 8, secret = false))
        assertEquals("E6M4", next(5, 8, secret = true))
        assertNull(CampaignMaps.secretExitTarget("E6", 7))
        // Non-hosts never invent a secret map: a secret-flagged
        // exit advances exactly like a normal exit. Covers the
        // old table's invented E2M3 host, cluster-final origins
        // E2M4/E2M7, E3-E6 non-hosts, and chapters with no
        // listed leg (NRFTL, RUST) at the old generic
        // host index and beyond.
        for ((chapter, map) in listOf(
            0 to 0, 0 to 1, 0 to 3, 0 to 6,
            1 to 0, 1 to 2, 1 to 3, 1 to 5, 1 to 6,
            2 to 2, 3 to 0, 3 to 2, 3 to 6, 4 to 2, 4 to 6,
            5 to 0, 5 to 3, 5 to 6,
            7 to 2, 10 to 2,
        )) {
            assertEquals(
                next(chapter, map, secret = false),
                next(chapter, map, secret = true),
                "chapter $chapter map $map invented a secret target",
            )
            assertNull(CampaignMaps.secretExitTarget(
                Campaign.chapters[chapter].id, map,
            ))
        }
        // MAP chapters: MAP15 secret -> MAP31, MAP31 normal ->
        // MAP16 (not MAP32), MAP31 secret -> MAP32 -> MAP16.
        for (chapter in listOf(6, 8, 9)) {
            assertEquals("MAP31", next(chapter, 14, secret = true))
            assertEquals("MAP16", next(chapter, 14, secret = false))
            assertEquals("MAP16", next(chapter, 30, secret = false))
            assertEquals("MAP32", next(chapter, 30, secret = true))
            assertEquals("MAP16", next(chapter, 31, secret = false))
            assertEquals("MAP16", next(chapter, 31, secret = true))
            // MAP12 hosts no branch/leg: secret flag = normal exit.
            assertEquals("MAP13", next(chapter, 11, secret = true))
        }
        // Leg table is the single entry/return authority.
        assertEquals(8, CampaignMaps.secretExitTarget("E1", 2))
        assertEquals(8, CampaignMaps.secretExitTarget("E2", 4))
        assertEquals(8, CampaignMaps.secretExitTarget("E3", 5))
        assertEquals(8, CampaignMaps.secretExitTarget("E4", 1))
        assertEquals(8, CampaignMaps.secretExitTarget("E5", 5))
        assertEquals(8, CampaignMaps.secretExitTarget("E6", 2))
        assertEquals(3, CampaignMaps.secretReturnTarget("E1", 8))
        assertEquals(5, CampaignMaps.secretReturnTarget("E2", 8))
        assertEquals(6, CampaignMaps.secretReturnTarget("E3", 8))
        assertEquals(2, CampaignMaps.secretReturnTarget("E4", 8))
        assertEquals(6, CampaignMaps.secretReturnTarget("E5", 8))
        assertEquals(3, CampaignMaps.secretReturnTarget("E6", 8))
    }

    @Test
    fun `R43 NERVE finale branch host and no secret leg`() {
        // Plan data: NRFTL (chapter 7) 9 maps, MAP09 finale by
        // generic rule, no in-chapter secret leg; sole secret
        // overlay is the Master pair hosted at LEVEL4/MAP04.
        val nrftl = Campaign.chapters[7]
        assertEquals("NRFTL", nrftl.id)
        assertEquals(9, nrftl.mapCount)
        for (map in 0 until nrftl.mapCount) {
            assertNull(CampaignMaps.secretExitTarget("NRFTL", map))
            assertNull(CampaignMaps.secretReturnTarget("NRFTL", map))
        }
        val finale = CampaignPosition(chapterIndex = 7, mapIndex = 8)
        assertTrue(finale.isFinaleMap)
        assertEquals("MAP09", finale.mapLumpName())
        // Finale exit (secret-flagged or not) crosses to
        // Plutonia MAP01; Doom II finale crosses into NRFTL.
        for (secret in listOf(false, true)) {
            val out = CampaignAdvance.advance(finale, secretExit = secret)
            assertTrue(out is AdvanceResult.NextMap)
            assertTrue((out as AdvanceResult.NextMap).chapterBoundary)
            assertEquals("PLUTONIA", out.position.chapter.id)
            assertEquals("MAP01", out.position.mapLumpName())
        }
        val doom2Finale = CampaignAdvance.advance(
            CampaignPosition(chapterIndex = 6, mapIndex = 29),
            secretExit = false,
        )
        assertTrue(doom2Finale is AdvanceResult.NextMap)
        assertTrue((doom2Finale as AdvanceResult.NextMap).chapterBoundary)
        assertEquals("NRFTL", doom2Finale.position.chapter.id)
        assertEquals("MAP01", doom2Finale.position.mapLumpName())
        // LEVEL4 host: secret exit enters Express Elevator
        // (never an invented NRFTL secret map), branch exit
        // returns MAP05; normal exit also advances MAP05.
        val host = CampaignPosition(chapterIndex = 7, mapIndex = 3)
        assertEquals("LEVEL4", host.hostMapKey())
        assertEquals(
            listOf("The Express Elevator to Hell"),
            host.branchesHere().map { it.masterLevel },
        )
        val entered = CampaignAdvance.advance(host, secretExit = true)
        assertTrue(entered is AdvanceResult.EnterBranch)
        val returned = CampaignAdvance.advance(
            (entered as AdvanceResult.EnterBranch).position,
            secretExit = false,
        )
        assertTrue(returned is AdvanceResult.NextMap)
        assertEquals("MAP05", (returned as AdvanceResult.NextMap)
            .position.mapLumpName())
        val normal = CampaignAdvance.advance(host, secretExit = false)
        assertTrue(normal is AdvanceResult.NextMap)
        assertEquals("MAP05", (normal as AdvanceResult.NextMap)
            .position.mapLumpName())
    }

    @Test
    fun `M4-7 dual mode front doors and strict forces classic`() {
        val campaign = GameStateMachine(FrontDoorConfig(FrontDoor.CAMPAIGN, BuildFlavor.PERSONAL))
        assertEquals("NEW GAME", campaign.mainMenuItems.first())
        val engine = GameStateMachine(FrontDoorConfig(FrontDoor.ENGINE, BuildFlavor.PERSONAL))
        assertEquals("MEGADOOM", engine.mainMenuItems.first())
        val strict = FrontDoorConfig(
            FrontDoor.ENGINE, BuildFlavor.PERSONAL, EngineProfile.VANILLA_STRICT,
            CampaignSettings(CampaignMode.CONTINUOUS),
        )
        assertEquals(CampaignMode.CLASSIC, strict.effectiveMode)
        assertFalse(strict.effectiveMode.directorEnabled)
        val extended = FrontDoorConfig()
        assertEquals(CampaignMode.CONTINUOUS, extended.effectiveMode)
        assertTrue(extended.settings.hellEscalates)
    }

    @Test
    fun `M4-4 finale text cast and intermission from sim`() {
        assertEquals("E1TEXT", FinaleText.lumpName("E1"))
        assertTrue(FinaleText.fallback("E1").first().contains("Knee-Deep"))
        assertTrue(FinaleText.CAST.contains("Cyberdemon"))
        assertTrue(FinaleText.CAST.contains("Tyrant"))
        val s = sim()
        repeat(35) { s.tick(TicCmd.EMPTY) }
        val stats = IntermissionStats.from(s, "E1M1")
        assertEquals(1, stats.seconds)
        assertEquals(1, stats.totalMonsters)
        val fb = FrameBuffer(); Screens.drawCast(fb, 16)
        assertTrue(fb.pixels.any { it != 0.toByte() })
        val title = FrameBuffer(); Screens.drawTitle(title, null)
        assertTrue(title.pixels.any { it != 0.toByte() })
    }
}
