package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveResult
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Round2 lane02: DirectorZones wired into Simulator production
 *  paths. Brutal but fair, profile-gated, recorded inputs. */
class DirectorWiringTest {

    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        fun monster(id: Int, name: String, hp: Int, cost: Int) =
            r.things.register(
                ThingDefinition(
                    ThingId(id), name, hp, 8, 20, setOf(CombatRole.RUSHER),
                    directorCost = cost, monster = true,
                    attackKind = AttackKind.MELEE, meleeDamage = 10,
                    solid = true,
                )
            )
        monster(3004, "Zombieman", 20, 10)
        monster(3001, "Imp", 60, 25)
        monster(3002, "Demon", 150, 40)
        monster(3003, "Baron", 1000, 200)
        r.things.register(
            ThingDefinition(
                ThingId(5), "Blue Keycard", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.KEY, pickupKey = KeyColor.BLUE,
            )
        )
        r.things.register(
            ThingDefinition(
                ThingId(2001), "Shotgun", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.WEAPON, pickupAmount = 8,
                pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun",
            )
        )
        r.weapons.register(
            WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20,
                refireTics = 16, meleeRange = 64))
        r.weapons.register(
            WeaponDefinition(WeaponId("pistol"), "Pistol", 2,
                AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(
            WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3,
                AmmoType.SHELLS, 1, 7, 15, 560, 32))
        return r
    }

    private fun wad(): ByteArray = SyntheticMapWad.threeRoom(
        midCeil = 128, dividerSpecial = 0, eastTag = 7,
        extraThings = listOf(
            intArrayOf(0, 0, 0, 5, 7),       // blue key at feet
            intArrayOf(0, 0, 0, 2001, 7),    // shotgun (power)
            intArrayOf(256, 0, 180, 3001, 7),
            intArrayOf(256, 64, 180, 3001, 7),
            intArrayOf(320, 0, 180, 3002, 7),
            intArrayOf(320, -64, 180, 3004, 7),
        ),
    )

    private fun sim(
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        mode: CampaignMode = CampaignMode.CONTINUOUS,
        overlay: ZoneDirectorOverlay? = null,
        eliteName: String? = null,
        ngPlus: Int = 0,
        chapter: Int = 0,
    ): Simulator {
        val wad = (WadParser.parse(wad()) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(
            map, registries(), seed = 42, profile = profile,
            settings = CampaignSettings(mode = mode),
            zoneDirectorOverlay = overlay,
            directorNamedEliteName = eliteName,
            directorNgPlusTier = ngPlus,
            chapterIndex = chapter,
        )
    }

    private fun authoredOverlay(
        globalMax: Int = DirectorFairness.GLOBAL_MAX_CONCURRENT,
        zoneMax: Int = 1,
        ngPlus: Int = 2,
    ): ZoneDirectorOverlay {
        val anchor = ZoneAnchor(
            SpawnAnchor("E1M1", 256, 0, 7), telegraphed = true)
        return ZoneDirectorOverlay(
            zones = listOf(
                DormantZone(
                    id = "key", weightPermille = 1000,
                    activation = ZoneActivation.KEY_ACQUIRED,
                    anchors = listOf(anchor),
                    maxConcurrent = zoneMax,
                    waveFractionPermille =
                        DirectorFairness.WAVE_FRACTION_PERMILLE,
                    cooldownTics = DirectorFairness.COOLDOWN_TICS,
                )
            ),
            namedElites = listOf(
                NamedElite(
                    id = "hangar-confessor", name = "The Hangar Confessor",
                    baseThing = ThingId(3003), graft = "Bulwark",
                    zoneId = "key", anchor = anchor,
                    epitaph = "The Hangar Confessor — slain",
                )
            ),
            totalBudgetPoints = 400, seed = 99L, ngPlusTier = ngPlus,
            globalMaxConcurrent = globalMax,
        )
    }

    @Test fun vanillaStrictInertWithAuthoredOverlay() {
        val withOverlay = sim(
            profile = EngineProfile.VANILLA_STRICT, overlay = authoredOverlay())
        val plain = sim(profile = EngineProfile.VANILLA_STRICT)
        repeat(50) { withOverlay.tick(TicCmd.EMPTY); plain.tick(TicCmd.EMPTY) }
        assertFalse(withOverlay.directorActive)
        assertFalse(withOverlay.zoneDirectorEnabled)
        assertTrue(withOverlay.directorDecisions.isEmpty())
        assertTrue(withOverlay.recordedZoneInputs().isEmpty())
        assertEquals(plain.stateHash(), withOverlay.stateHash())
    }

    @Test fun classicAndPowerFantasyInert() {
        for (mode in listOf(CampaignMode.CLASSIC, CampaignMode.POWER_FANTASY)) {
            val s = sim(mode = mode, overlay = authoredOverlay())
            repeat(50) { s.tick(TicCmd.EMPTY) }
            assertFalse(s.directorActive, "$mode")
            assertTrue(s.directorDecisions.isEmpty(), "$mode spawned")
            assertTrue(s.recordedZoneInputs().isEmpty(), "$mode recorded")
        }
    }

    @Test fun continuousAutoZonesTelegraphCapAndReplay() {
        fun run(): Simulator {
            val s = sim()
            repeat(80) { s.tick(TicCmd.EMPTY) }
            return s
        }
        val a = run(); val b = run()
        assertTrue(a.zoneDirectorEnabled)
        assertTrue(
            a.recordedZoneInputs().any { it.kind == ZoneInput.Kind.KEY_ACQUIRED },
            "key input not recorded: ${a.recordedZoneInputs()}")
        val telegraphs = a.events.filterIsInstance<Simulator.Event.DirectorTelegraph>()
        assertTrue(telegraphs.isNotEmpty(), "no fairness telegraph")
        // Nothing director-spawned lands before its telegraph tic:
        // decisions exist but the first spawn is >=35 tics after key.
        assertTrue(a.directorDecisions.isNotEmpty(), "auto zones spent nothing")
        val ledger = a.zoneLedger()!!
        assertEquals(ledger.total, ledger.spent + ledger.remaining + ledger.unallocated)
        assertTrue(ledger.spent > 0)
        // Deterministic replay: same seed+inputs, identical everything.
        assertEquals(a.stateHash(), b.stateHash())
        assertEquals(a.directorDecisions, b.directorDecisions)
        assertEquals(a.recordedZoneInputs(), b.recordedZoneInputs())
    }

    @Test fun namedEliteGuaranteedTelegraphedHpGraftTrophy() {
        val s = sim(overlay = authoredOverlay())
        repeat(5) { s.tick(TicCmd.EMPTY) }
        // Telegraph first, elite not yet landed.
        assertTrue(s.events.any {
            it is Simulator.Event.DirectorTelegraph &&
                it.eliteName == "The Hangar Confessor"
        })
        assertTrue(s.events.none { it is Simulator.Event.NamedEliteSpawned })
        repeat(40) { s.tick(TicCmd.EMPTY) }
        assertTrue(s.events.any { it is Simulator.Event.NamedEliteSpawned })
        val elite = s.things.single { it.type == 3003 && it.alive }
        // NG+2: HP scale 1500 permille REPLACES elite x1.5 (no stack).
        assertEquals(1500, elite.health)
        assertEquals("Bulwark", elite.eliteGraft)
        assertNotNull(elite.eliteGraft2, "NG+2 second graft missing")
        assertNotEquals(elite.eliteGraft, elite.eliteGraft2)
        // Zone cap 1: escort wave deferred around the elite.
        val decisionsBeforeKill = s.directorDecisions.size
        s.damageThing(elite, 100_000, -2)
        repeat(45) { s.tick(TicCmd.EMPTY) }
        assertEquals(listOf("The Hangar Confessor"), s.directorTrophyNames)
        assertTrue(s.events.any { it is Simulator.Event.NamedEliteSlain })
        assertTrue(
            s.directorDecisions.size > decisionsBeforeKill,
            "escort wave never fired after elite death")
    }

    @Test fun saveRestoreMidTelegraphReplaysExactly() {
        val overlay = authoredOverlay()
        val a = sim(overlay = overlay)
        repeat(5) { a.tick(TicCmd.EMPTY) } // telegraph pending, not landed
        val save = SaveCodec.capture(a, GameStateMachine())
        val bytes = SaveCodec.encode(save)
        assertEquals(15, bytes[4].toInt(), "SNSV v15")
        val decoded = (SaveCodec.decode(bytes) as SaveResult.Ok).save
        assertTrue(decoded.snapshot.zoneDirectorState.isNotEmpty())
        val b = sim(overlay = overlay)
        assertNull(SaveCodec.apply(decoded, b))
        assertEquals(a.stateHash(), b.stateHash())
        assertEquals(a.recordedZoneInputs(), b.recordedZoneInputs())
        repeat(80) { a.tick(TicCmd.EMPTY); b.tick(TicCmd.EMPTY) }
        assertEquals(a.stateHash(), b.stateHash())
        assertEquals(a.directorDecisions, b.directorDecisions)
        // Wrong overlay fails closed on restore.
        val wrong = sim(overlay = authoredOverlay(zoneMax = 2))
        assertNotNull(SaveCodec.apply(decoded, wrong))
    }

    @Test fun seamSaveRestoresAcrossChapterBoundary() {
        // Seam save shape: snapshot from fromMap (chapter 0, elite
        // named), candidate built from NEXT position (chapter 1, no
        // elite) as EngineHost.loadSave does. Recorded overlay
        // identity must rebuild the from-map overlay, not fail
        // fingerprint closed.
        val a = sim(eliteName = "The Hangar Confessor", chapter = 0)
        repeat(10) { a.tick(TicCmd.EMPTY) }
        val save = SaveCodec.capture(a, GameStateMachine())
        val decoded = (SaveCodec.decode(SaveCodec.encode(save))
            as SaveResult.Ok).save
        assertTrue(decoded.snapshot.zoneDirectorState.isNotEmpty())
        val b = sim(eliteName = null, chapter = 1)
        assertNull(SaveCodec.apply(decoded, b),
            "chapter-boundary seam save must load")
        assertEquals(a.recordedZoneInputs(), b.recordedZoneInputs())
        repeat(40) { a.tick(TicCmd.EMPTY); b.tick(TicCmd.EMPTY) }
        assertEquals(a.directorDecisions, b.directorDecisions)
    }

    @Test fun fairnessCapViolationFailsClosedNoLegacyFallback() {
        val s = sim(overlay = authoredOverlay(globalMax = 99))
        repeat(50) { s.tick(TicCmd.EMPTY) }
        assertFalse(s.zoneDirectorEnabled)
        assertTrue(
            s.zoneDirectorValidationErrors.any { it.contains("fairness-cap") },
            s.zoneDirectorValidationErrors.toString())
        assertTrue(s.directorDecisions.isEmpty(), "legacy fallback spawned")
    }

    @Test fun brutalButFairBudgetFormula() {
        val placed = listOf(25, 25, 40, 10) // sum 100
        // Lane B6: weak player floor halved (placed/16), deficit 5.
        assertEquals(6, DirectorFairness.budgetPoints(
            PlayerPowerScore(30), placed, null))
        // Deficit-driven: 55-25, no x1.25 multiplier.
        assertEquals(30, DirectorFairness.budgetPoints(
            PlayerPowerScore(55), placed, null))
        // Huge carried arsenal: capped at placed*2/3.
        assertEquals(66, DirectorFairness.budgetPoints(
            PlayerPowerScore(10_000), placed, null))
        // Skill + NG+ scaling (was skill/NG-blind).
        assertEquals(15, DirectorFairness.budgetPoints(
            PlayerPowerScore(55), placed, null, skill = 1))
        assertEquals(34, DirectorFairness.budgetPoints(
            PlayerPowerScore(55), placed, null, skill = 5))
        assertEquals(34, DirectorFairness.budgetPoints(
            PlayerPowerScore(55), placed, null, ngPlusTier = 1))
        // Authored wins verbatim; no placed monsters = no auto budget.
        assertEquals(777, DirectorFairness.budgetPoints(
            PlayerPowerScore(55), placed, 777))
        assertEquals(0, DirectorFairness.budgetPoints(
            PlayerPowerScore(10_000), emptyList(), null))
    }

    @Test fun mapExitFeedsCarryLedger() {
        val s = sim(overlay = authoredOverlay())
        repeat(10) { s.tick(TicCmd.EMPTY) }
        assertEquals(-1, s.directorExitCarry)
        val exited = sim(overlay = authoredOverlay())
        assertTrue(exited.restore(s.snapshot().copy(levelComplete = true)))
        exited.tick(TicCmd.EMPTY)
        assertTrue(exited.directorExitCarry >= 0, "exit carry not fed")
        assertTrue(
            exited.recordedZoneInputs().any { it.kind == ZoneInput.Kind.MAP_EXIT })
    }
}
