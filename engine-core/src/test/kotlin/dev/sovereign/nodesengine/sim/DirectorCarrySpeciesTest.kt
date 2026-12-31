package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.game.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.zip.CRC32

/**
 * Round7 lane07: carry consumption wiring + Sovereign species wave
 * pool call (Q32). Carry: MAP_EXIT ledger -> shell/seam recorded
 * input -> next map arm budget. Species: 3100-3199 genealogy-only,
 * never campaign wave filler (E1 included).
 */
class DirectorCarrySpeciesTest {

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
        // Sovereign-range trap in the same registry the host builds.
        monster(3101, "Graver", 150, 50)
        monster(3106, "Hollow Archivist", 500, 150)
        r.things.register(
            ThingDefinition(
                ThingId(5), "Blue Keycard", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.KEY, pickupKey = KeyColor.BLUE,
            )
        )
        r.weapons.register(
            WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20,
                refireTics = 16, meleeRange = 64))
        r.weapons.register(
            WeaponDefinition(WeaponId("pistol"), "Pistol", 2,
                AmmoType.BULLETS, 1, 1, 15, 0, 14))
        return r
    }

    private fun sim(
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        mode: CampaignMode = CampaignMode.CONTINUOUS,
        carryIn: Int = 0,
        overlay: ZoneDirectorOverlay? = authoredOverlay(),
    ): Simulator {
        val wadBytes = SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0, eastTag = 7,
            extraThings = listOf(
                intArrayOf(0, 0, 0, 5, 7),
                intArrayOf(256, 0, 180, 3001, 7),
                intArrayOf(320, 0, 180, 3002, 7),
            ),
        )
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(
            map, registries(), seed = 42, profile = profile,
            settings = CampaignSettings(mode = mode),
            zoneDirectorOverlay = overlay,
            directorCarryIn = carryIn,
        )
    }

    private fun authoredOverlay(budget: Int = 400) = ZoneDirectorOverlay(
        zones = listOf(
            DormantZone(
                id = "key", weightPermille = 1000,
                activation = ZoneActivation.KEY_ACQUIRED,
                anchors = listOf(ZoneAnchor(
                    SpawnAnchor("E1M1", 256, 0, 7), telegraphed = true)),
                maxConcurrent = DirectorFairness.ZONE_MAX_CONCURRENT,
                waveFractionPermille =
                    DirectorFairness.WAVE_FRACTION_PERMILLE,
                cooldownTics = DirectorFairness.COOLDOWN_TICS,
            )
        ),
        totalBudgetPoints = budget, seed = 99L,
    )

    // ---- Sovereign species pool call ----

    private fun poolMonster(
        id: Int, cost: Int, chapter: Int = 0,
        roles: Set<CombatRole> = setOf(CombatRole.RUSHER),
    ) = ThingDefinition(
        ThingId(id), "m$id", 100, 8, 20, roles,
        directorCost = cost, directorFromChapter = chapter, monster = true,
    )

    @Test fun sovereignSpeciesNeverInCampaignWavePool() {
        val roster = listOf(
            poolMonster(3004, 10), poolMonster(3001, 25),
            poolMonster(3002, 40), poolMonster(69, 130),
            poolMonster(3101, 50), poolMonster(3102, 70),
            poolMonster(3103, 120), poolMonster(3104, 60),
            poolMonster(3105, 80), poolMonster(3106, 150),
            poolMonster(3108, 240,
                roles = setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS)),
        )
        val anchors = (0 until 10).map { SpawnAnchor("E1M1", it * 128, 0, 1) }
        // E1 (chapter 0) is the named gap; the call holds all chapters.
        for (chapter in listOf(0, 1, 6, 10)) {
            for (seed in 0L until 200L) {
                val plan = PrototypeDirector(hellEscalates = true)
                    .plan(seed, DirectorBudget(4000), chapter, roster, anchors)
                assertTrue(plan.isNotEmpty(), "empty plan ch$chapter seed$seed")
                assertTrue(
                    plan.none { it.thing.editorNumber in 3100..3199 },
                    "Sovereign species in wave ch$chapter seed$seed: $plan")
            }
        }
        assertFalse(directorWaveEligible(poolMonster(3101, 50), 0, true))
        assertTrue(directorWaveEligible(poolMonster(3001, 25), 0, false))
    }

    @Test fun sovereignOnlyRosterZoneDefersNoEligible() {
        val zone = DormantZone(
            id = "key", weightPermille = 1000,
            activation = ZoneActivation.KEY_ACQUIRED,
            anchors = listOf(ZoneAnchor(SpawnAnchor("E1M1", 0, 0, 0))),
        )
        val d = DormantZoneDirector(ZoneDirectorConfig(
            profile = EngineProfile.SOVEREIGN_EXTENDED,
            mode = CampaignMode.CONTINUOUS, seed = 1L, chapterIndex = 0,
            totalBudget = DirectorBudget(1000), zones = listOf(zone),
            roster = listOf(poolMonster(3101, 50), poolMonster(3106, 150))))
        val events = d.onInput(ZoneInput(10, ZoneInput.Kind.KEY_ACQUIRED))
        assertTrue(events.any {
            it is ZoneEvent.WaveDeferred && it.reason == "no-eligible-roster"
        }, events.toString())
        assertEquals(1000, d.ledger().remaining) // budget retained
    }

    @Test fun genealogyDirectorStillFieldsSovereignSpecies() {
        // The pool call must not break genealogy spawning: gap demons
        // are explicit decisions, not wave filler.
        val roster = listOf(
            poolMonster(3101, 50), poolMonster(3102, 70),
            poolMonster(3103, 120), poolMonster(3104, 60),
            poolMonster(3105, 80), poolMonster(3106, 150),
            poolMonster(3108, 240),
        )
        val plan = GenealogyDirector.plan(
            7L, SovereignChapterFixture.syntheticState(),
            listOf(SpawnAnchor("SOV01", 0, 0, 0)), roster)
        assertTrue(plan.isNotEmpty())
        assertTrue(plan.all { it.thing.editorNumber in 3100..3199 })
    }

    // ---- Carry consumption ----

    @Test fun carryConsumedOnceAtArmOnTopOfAuthoredBudget() {
        val plain = sim(carryIn = 0)
        val carried = sim(carryIn = 37)
        repeat(10) { plain.tick(TicCmd.EMPTY); carried.tick(TicCmd.EMPTY) }
        assertEquals(400, plain.zoneLedger()!!.total)
        assertEquals(437, carried.zoneLedger()!!.total)
        assertEquals(37, carried.directorCarryInPoints)
        // Deterministic: same recorded carry, same everything.
        val again = sim(carryIn = 37)
        repeat(10) { again.tick(TicCmd.EMPTY) }
        assertEquals(carried.stateHash(), again.stateHash())
        assertEquals(carried.directorDecisions, again.directorDecisions)
    }

    @Test fun carryClampedAndSentinelZero() {
        val over = sim(carryIn = 999)
        val negative = sim(carryIn = -1)
        repeat(10) { over.tick(TicCmd.EMPTY); negative.tick(TicCmd.EMPTY) }
        assertEquals(400 + DirectorFairness.CARRY_CAP,
            over.zoneLedger()!!.total)
        assertEquals(400, negative.zoneLedger()!!.total)
        assertEquals(0, negative.directorCarryInPoints)
    }

    @Test fun carryInertStrictClassicPowerFantasy() {
        // Q5 isolation: no Director state in inert saves/hash.
        val strictCarry = sim(
            profile = EngineProfile.VANILLA_STRICT, carryIn = 80)
        val strictPlain = sim(profile = EngineProfile.VANILLA_STRICT)
        repeat(50) {
            strictCarry.tick(TicCmd.EMPTY); strictPlain.tick(TicCmd.EMPTY)
        }
        assertEquals(0, strictCarry.directorCarryInPoints)
        assertEquals(strictPlain.stateHash(), strictCarry.stateHash())
        assertEquals("", strictCarry.snapshot().zoneDirectorState)
        assertTrue(strictCarry.directorDecisions.isEmpty())
        for (mode in listOf(CampaignMode.CLASSIC, CampaignMode.POWER_FANTASY)) {
            val s = sim(mode = mode, carryIn = 80)
            repeat(50) { s.tick(TicCmd.EMPTY) }
            assertEquals(0, s.directorCarryInPoints, "$mode")
            assertEquals("", s.snapshot().zoneDirectorState, "$mode")
            assertTrue(s.directorDecisions.isEmpty(), "$mode")
        }
    }

    @Test fun preArmCarrySurvivesSnapshotRestore() {
        val a = sim(carryIn = 55)
        // No ticks: director not armed yet, carry is dzs0-recorded.
        val snap = a.snapshot()
        assertEquals("dzs0\n55", snap.zoneDirectorState)
        val b = sim(carryIn = 0)
        assertTrue(b.restore(snap))
        assertEquals(55, b.directorCarryInPoints)
        assertEquals(a.stateHash(), b.stateHash())
        repeat(10) { a.tick(TicCmd.EMPTY); b.tick(TicCmd.EMPTY) }
        assertEquals(455, b.zoneLedger()!!.total)
        assertEquals(a.stateHash(), b.stateHash())
        // Crafted dzs0 into an inert sim fails closed (Q5).
        val strict = sim(profile = EngineProfile.VANILLA_STRICT)
        assertFalse(strict.restore(snap))
        // Crafted over-cap dzs0 fails closed.
        val c = sim(carryIn = 0)
        assertFalse(c.restore(snap.copy(zoneDirectorState = "dzs0\n101")))
    }

    @Test fun armedCarrySaveRestoreNoDoubleConsume() {
        val a = sim(carryIn = 37)
        repeat(10) { a.tick(TicCmd.EMPTY) }
        val save = SaveCodec.capture(a, GameStateMachine())
        val decoded = (SaveCodec.decode(SaveCodec.encode(save))
            as SaveResult.Ok).save
        assertEquals(37, Simulator.recordedDirectorCarryIn(
            decoded.snapshot.zoneDirectorState))
        // Load candidate built without carry (host load path): the
        // recorded budget already includes it, exactly once.
        val b = sim(carryIn = 0)
        assertNull(SaveCodec.apply(decoded, b))
        assertEquals(437, b.zoneLedger()!!.total)
        assertEquals(37, b.directorCarryInPoints)
        assertEquals(a.stateHash(), b.stateHash())
        // Prepared carry feeds shell death-restart re-consumption.
        val prepared = (ProductionSaveLoad.prepare(decoded)
            as ProductionSaveLoad.Result.Ok).prepared
        assertEquals(37, prepared.directorCarryIn)
    }

    @Test fun exitCarryFlowsShellToNextMap() {
        val finished = sim(carryIn = 0)
        repeat(10) { finished.tick(TicCmd.EMPTY) }
        val exited = sim(carryIn = 0)
        assertTrue(exited.restore(
            finished.snapshot().copy(levelComplete = true)))
        exited.tick(TicCmd.EMPTY)
        assertTrue(exited.directorExitCarry > 0,
            "authored 400 unspent-ish must carry, got ${exited.directorExitCarry}")
        val shell = GameStateMachine()
        shell.onLevelComplete(exited)
        assertEquals(exited.directorExitCarry, shell.directorCarryIn)
        val next = sim(carryIn = shell.directorCarryIn)
        repeat(10) { next.tick(TicCmd.EMPTY) }
        assertEquals(400 + shell.directorCarryIn, next.zoneLedger()!!.total)
    }

    @Test fun seamCheckpointCarriesAndCodecRoundTrips() {
        val seam = VirtualSeamTransit(
            "E1M1", "E1M2", CampaignMode.CONTINUOUS, chapterBoundary = false)
        val cp = seam.begin(
            PlayerCarryover.PISTOL_START, "hash", MapBaselineThreat(0),
            directorCarryIn = 42)
        assertEquals(42, cp.directorCarryIn)
        assertTrue(cp.directorBudget.points >= 42,
            "checkpoint budget must fold carry: ${cp.directorBudget}")
        val decoded = SeamCheckpointCodec.decodeState(
            SeamCheckpointCodec.encodeState(seam.snapshotState()!!)!!)!!
        // Codec expands ammo to all types (pre-existing shape);
        // boundary fields must round-trip exactly.
        assertEquals(cp.directorCarryIn, decoded.checkpoint.directorCarryIn)
        assertEquals(cp.directorBudget, decoded.checkpoint.directorBudget)
        assertEquals(cp.carryover.health, decoded.checkpoint.carryover.health)
        assertEquals(cp.carryover.weapons, decoded.checkpoint.carryover.weapons)
        assertEquals(50, decoded.checkpoint.carryover.ammo[AmmoType.BULLETS])
        // Director-disabled mode zeroes carry at the boundary.
        val classic = VirtualSeamTransit(
            "E1M1", "E1M2", CampaignMode.CLASSIC, chapterBoundary = true)
        val cpClassic = classic.begin(
            PlayerCarryover.PISTOL_START, "hash", MapBaselineThreat(0),
            directorCarryIn = 42)
        assertEquals(0, cpClassic.directorCarryIn)
        assertEquals(0, cpClassic.directorBudget.points)
        // Over-cap input clamps, never injects.
        val over = VirtualSeamTransit(
            "E1M1", "E1M2", CampaignMode.CONTINUOUS, chapterBoundary = false)
        assertEquals(DirectorFairness.CARRY_CAP, over.begin(
            PlayerCarryover.PISTOL_START, "hash", MapBaselineThreat(0),
            directorCarryIn = 999).directorCarryIn)
    }

    @Test fun legacySeamBlobDecodesCarryZero() {
        // v1 blob = v3 body minus trailing carry i32, version byte 1,
        // CRC recomputed. Pre-lane checkpoints recorded no carry.
        val seam = VirtualSeamTransit(
            "E1M1", "E1M2", CampaignMode.CONTINUOUS, chapterBoundary = false)
        val cp = seam.begin(
            PlayerCarryover.PISTOL_START, "hash", MapBaselineThreat(0),
            directorCarryIn = 42)
        val v3 = SeamCheckpointCodec.encode(cp)
        val body = v3.copyOfRange(0, v3.size - 4 - 4) // drop CRC + carry
        body[4] = 1
        val crc = CRC32().apply { update(body) }.value.toInt()
        val legacy = body + ByteArray(4) { i ->
            ((crc shr (8 * i)) and 0xFF).toByte()
        }
        val decoded = SeamCheckpointCodec.decode(legacy)!!
        assertEquals(0, decoded.directorCarryIn)
        assertEquals(cp.carryover.health, decoded.carryover.health)
        assertEquals(cp.carryover.weapons, decoded.carryover.weapons)
        assertEquals(50, decoded.carryover.ammo[AmmoType.BULLETS])
        assertEquals(cp.directorBudget, decoded.directorBudget)
    }
}
