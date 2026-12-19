package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane03 Round2 tests: ArenaPad wiring. Deterministic, no Simulator, no
 *  WAD/payload, no wall clock. Mirrors the lane's isolated Python suite
 *  (26 tests, run green in-lane); this file is uncompiled until integration
 *  (no JVM on the lane VM) — parent runs it in the full suite. */
class ArenaPadTest {

    private val ext = EngineProfile.SOVEREIGN_EXTENDED
    private val strict = EngineProfile.VANILLA_STRICT
    private val cont = CampaignMode.CONTINUOUS
    private val hash = "a".repeat(64)

    private fun hashed(pad: PadDef = DWANGO5_PAD) =
        pad.copy(plaque = pad.plaque.copy(txtSha256 = hash))

    private fun toArena(t: ArenaTrial, waves: Int = 3): ArenaTrial {
        t.fire(PadEvent.SECRET_ENTERED); t.fire(PadEvent.PAD_SEEN)
        t.fire(PadEvent.STEP_ENTRY, planWaves = { waves }, seed = 42)
        t.fire(PadEvent.ARRIVED_ARENA)
        return t
    }

    @Test fun activeMatrixAndInertness() {
        assertTrue(arenaPadActive(ext, cont))
        assertFalse(arenaPadActive(ext, CampaignMode.CLASSIC))
        assertFalse(arenaPadActive(strict, cont))
        for ((profile, mode) in listOf(strict to cont, ext to CampaignMode.CLASSIC)) {
            val t = ArenaTrial(DWANGO5_PAD, profile, mode)
            for (ev in PadEvent.values()) assertEquals(PadState.INERT, t.fire(ev))
            assertFalse(t.discovered)
            assertEquals(0, t.secretDenominatorDelta)
        }
    }

    @Test fun thingNumbersFreeInSovereignRangeAndRegisterInert() {
        val used = (3101..3109).toSet() // demons + record pickup
        for (n in listOf(PadThings.ENTRY, PadThings.EXIT, PadThings.PLAQUE)) {
            assertTrue(n in 3100..3199); assertFalse(n in used)
        }
        val r = EngineRegistries()
        registerArenaPadThings(r)
        for (n in listOf(PadThings.ENTRY, PadThings.EXIT, PadThings.PLAQUE)) {
            val def = r.things[ThingId(n)]!!
            assertEquals(0, def.directorCost); assertFalse(def.monster)
            assertFalse(def.solid); assertEquals(PickupKind.NONE, def.pickupKind)
        }
        assertThrows(IllegalArgumentException::class.java) { registerArenaPadThings(r) }
    }

    @Test fun dwango5FailsClosedUntilTxtHashed() {
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(DWANGO5_PAD, build)
            assertFalse(ok); assertTrue(why.contains("txt"))
        }
        assertEquals(1, bakeGate(listOf(DWANGO5_PAD), BuildKind.PERSONAL).size)
        assertTrue(permissionGate(hashed(), BuildKind.PERSONAL).first)
        assertTrue(bakeGate(listOf(hashed()), BuildKind.PERSONAL).isEmpty())
        assertTrue(bakeGate(emptyList(), BuildKind.DISTRIBUTABLE).isEmpty())
    }

    @Test fun distributableExtractionTable() {
        val cases = mapOf(
            PadPermission.UNKNOWN to false, PadPermission.PERSONAL_ONLY to false,
            PadPermission.DISTRIBUTE_UNMODIFIED_WITH_TXT to false,
            PadPermission.CC_BY_NC_ND to false, PadPermission.REUSE_WITH_CREDIT to true,
        )
        for ((perm, expected) in cases) {
            val pad = hashed().copy(permission = perm)
            assertEquals(expected,
                permissionGate(pad, BuildKind.DISTRIBUTABLE, extractsMap = true).first, "$perm")
        }
        for (perm in listOf(PadPermission.DISTRIBUTE_UNMODIFIED_WITH_TXT, PadPermission.CC_BY_NC_ND)) {
            val pad = hashed().copy(permission = perm)
            assertTrue(permissionGate(pad, BuildKind.DISTRIBUTABLE, extractsMap = false).first)
        }
        // Bad hash format / incomplete plaque deny even personal.
        assertFalse(permissionGate(
            DWANGO5_PAD.copy(plaque = DWANGO5_PAD.plaque.copy(txtSha256 = "xyz")),
            BuildKind.PERSONAL).first)
        assertFalse(permissionGate(
            hashed().copy(plaque = hashed().plaque.copy(author = "  ")),
            BuildKind.PERSONAL).first)
    }

    @Test fun fullTrialReliefFlareRewardOnce() {
        val t = toArena(ArenaTrial(DWANGO5_PAD, ext, cont), waves = 3)
        assertFalse(t.exitPadLit)
        assertThrows(IllegalStateException::class.java) { t.fire(PadEvent.STEP_EXIT) }
        t.fire(PadEvent.WAVE_CLEARED); assertEquals(PadState.ARENA, t.state)
        t.fire(PadEvent.WAVE_CLEARED); assertEquals(PadState.RELIEF, t.state)
        t.fire(PadEvent.RELIEF_DONE); t.fire(PadEvent.WAVE_CLEARED)
        assertEquals(PadState.EXIT_FLARED, t.state); assertTrue(t.exitPadLit)
        t.fire(PadEvent.STEP_EXIT); t.fire(PadEvent.ARRIVED_HOST)
        assertEquals(PadState.COMPLETED, t.state)
        assertTrue(t.scar && t.trophy && t.rewardPaid)
    }

    @Test fun ladderRetreatDeathForfeit() {
        val t = ArenaTrial(DWANGO5_PAD, ext, cont)
        assertThrows(IllegalStateException::class.java) { t.fire(PadEvent.STEP_ENTRY) }
        t.fire(PadEvent.SECRET_ENTERED); assertTrue(t.discovered)
        assertThrows(IllegalStateException::class.java) { t.fire(PadEvent.STEP_ENTRY) }
        t.fire(PadEvent.PAD_SEEN)
        t.fire(PadEvent.STEP_ENTRY, planWaves = { 3 }, seed = 1)
        t.fire(PadEvent.ARRIVED_ARENA)
        t.fire(PadEvent.WAVE_CLEARED); t.fire(PadEvent.WAVE_CLEARED) // RELIEF
        t.fire(PadEvent.STEP_RETREAT); t.fire(PadEvent.ARRIVED_HOST)
        assertEquals(PadState.RETREATED, t.state)
        assertFalse(t.rewardPaid || t.scar || t.trophy)
        // Death -> corpse -> re-enter -> death -> Op-end forfeit.
        t.fire(PadEvent.STEP_ENTRY, planWaves = { 3 }, seed = 1)
        t.fire(PadEvent.ARRIVED_ARENA); t.fire(PadEvent.PLAYER_DIED)
        assertEquals(PadState.DEAD_CORPSE, t.state)
        assertTrue(t.corpseInArena && t.segmentTimerDormant)
        t.fire(PadEvent.REENTER_PAD, planWaves = { 3 }, seed = 1)
        t.fire(PadEvent.ARRIVED_ARENA); t.fire(PadEvent.PLAYER_DIED)
        t.fire(PadEvent.OP_ENDED)
        assertEquals(PadState.RETREATED, t.state)
        assertFalse(t.corpseInArena || t.rewardPaid)
    }

    @Test fun wavePlannerCapsPoolDeterminism() {
        assertFalse("chaingunner" in DWANGO5_PAD.eraPool)
        assertFalse("revenant" in DWANGO5_PAD.eraPool)
        assertEquals(2, planArenaWaves(DWANGO5_PAD, 55, 1).waveCount)
        assertEquals(2, planArenaWaves(DWANGO5_PAD, 0, 1).waveCount)
        assertEquals(3, planArenaWaves(DWANGO5_PAD, 115, 1).waveCount)
        assertEquals(5, planArenaWaves(DWANGO5_PAD, 100000, 1).waveCount)
        for (seed in 0L..19L) {
            for (wave in planArenaWaves(DWANGO5_PAD, 400, seed, coop = true).waves) {
                assertTrue(wave.size <= DWANGO5_PAD.aliveCap)
                assertTrue(wave.count { it == "zombieman" || it == "shotgunner" }
                    <= DWANGO5_PAD.hitscanCap)
                assertTrue(wave.all { it in DWANGO5_PAD.eraPool })
            }
        }
        assertEquals(planArenaWaves(DWANGO5_PAD, 200, 99),
                     planArenaWaves(DWANGO5_PAD, 200, 99))
        assertThrows(IllegalArgumentException::class.java) {
            planArenaWaves(DWANGO5_PAD.copy(namedEliteAllowed = true), 55, 1) }
        assertThrows(IllegalArgumentException::class.java) {
            planArenaWaves(DWANGO5_PAD.copy(eraPool = listOf("cyberdemon")), 55, 1) }
    }

    @Test fun exitSelection() {
        val nodes = (0..5).associateWith { SectorNode(it) }.toMutableMap()
        nodes[4] = SectorNode(4, damaging = true)
        nodes[5] = SectorNode(5, keyDependent = true)
        val edges = mapOf(0 to listOf(1), 1 to listOf(0, 2, 5), 2 to listOf(1, 3, 4),
                          3 to listOf(2), 4 to listOf(2), 5 to listOf(1))
        assertEquals(3, chooseExitSector(0, nodes, edges))
        assertEquals(2, chooseExitSector(0, nodes, edges, authoredExit = 2))
        assertEquals(3, chooseExitSector(0, nodes, edges, authoredExit = 99))
        assertEquals(3, chooseExitSector(0, nodes, edges, authoredExit = 4))
        assertNull(chooseExitSector(0,
            mapOf(0 to SectorNode(0), 1 to SectorNode(1, damaging = true)),
            mapOf(0 to listOf(1), 1 to listOf(0))))
    }

    @Test fun coopHoldAndSaveCodec() {
        val hold = CoopPadHold(setOf(1, 2))
        hold.arrive(1); assertFalse(hold.tick())
        hold.arrive(2); assertTrue(hold.tick())
        val hold2 = CoopPadHold(setOf(1, 2)); hold2.arrive(1)
        repeat(PadThings.COOP_HOLD_TICS - 1) { assertFalse(hold2.tick()) }
        assertTrue(hold2.tick())

        val t = toArena(ArenaTrial(DWANGO5_PAD, ext, cont), waves = 3)
        t.fire(PadEvent.WAVE_CLEARED); t.fire(PadEvent.WAVE_CLEARED) // RELIEF
        val restored = ArenaTrial.decodeSave(t.encodeSave(), DWANGO5_PAD, ext, cont)!!
        assertEquals(PadState.RELIEF, restored.state)
        assertTrue(restored.discovered); assertEquals(42L, restored.waveSeed)
        assertNull(ArenaTrial.decodeSave(t.encodeSave().dropLast(1) + "0",
                                          DWANGO5_PAD, ext, cont))
        assertNull(ArenaTrial.decodeSave("garbage", DWANGO5_PAD, ext, cont))
        val inert = ArenaTrial.decodeSave(t.encodeSave(), DWANGO5_PAD, strict, cont)!!
        assertEquals(PadState.INERT, inert.state); assertFalse(inert.discovered)
    }
}
