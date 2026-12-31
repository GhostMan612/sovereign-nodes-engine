package dev.sovereign.nodesengine.ext

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SovereignContentTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries(); SovereignContent.registerInto(r); return r
    }

    private fun sim(
        state: GenealogyState,
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        seed: Long = 7L,
    ): Simulator = Simulator(
        SovereignChapterFixture.generate(state, seed), registries(),
        seed = 42, profile = profile,
        settings = CampaignSettings(CampaignMode.CLASSIC),
    )

    private fun single(gap: GenealogyGap, sealed: Int = 0) = GenealogyState(
        listOf(GenealogyNode("synthetic", listOf(gap), ProvenanceTier.UNVERIFIED, emptyMap())),
        sealedCount = sealed, refusedCount = 0,
    )

    @Test fun sovereignRosterAndWardenRule() {
        val r = registries()
        assertEquals(9, r.things.size) // 8 demons + record pickup
        val warden = r.things.all().single { it.name == "Warden" }
        assertFalse(warden.killable)
        assertFalse(warden.monster)
        assertEquals(AttackKind.NONE, warden.attackKind)
        assertEquals(SovereignBehavior.WARDEN, warden.sovereignBehavior)
        assertEquals(0, warden.directorCost)
        assertEquals(5, SovereignContent.eliteGrafts.size)
        for (gap in GenealogyGap.entries) {
            assertNotNull(r.things[ThingId(gap.editorNumber)], gap.demon)
        }
    }

    @Test fun graverBurrowedUntilApproached() {
        val s = sim(single(GenealogyGap.MISSING_BIRTH))
        val graver = s.things.single { it.type == 3101 }
        repeat(35) { s.tick(TicCmd.EMPTY) }
        assertEquals(0, graver.sovereignState) // player far west
        assertFalse(graver.solid)
        s.xRaw = graver.xRaw - (96 shl 16); s.yRaw = graver.yRaw
        repeat(5) { s.tick(TicCmd.EMPTY) }
        assertEquals(1, graver.sovereignState)
        assertTrue(s.events.any { it is Simulator.Event.SovereignEmerged })
    }

    @Test fun wailerWailsAndWardenPushesWithoutHarm() {
        val s = sim(single(GenealogyGap.MISSING_DEATH, sealed = 1))
        val wailer = s.things.single { it.type == 3102 }
        val warden = s.things.single { it.type == 3107 }
        // Wake the wailer from wail range.
        s.xRaw = wailer.xRaw - (160 shl 16); s.yRaw = wailer.yRaw
        var guard = 0
        while (s.events.none { it is Simulator.Event.SovereignWail } && guard++ < 400) {
            s.tick(TicCmd.EMPTY)
        }
        assertTrue(s.events.any { it is Simulator.Event.SovereignWail }, "no wail")
        assertTrue(s.health < 100)
        // Warden: damage refused, aura pushes, health untouched by it.
        val hpBefore = s.health
        s.damageThing(warden, 9999, -2)
        assertTrue(warden.alive)
        s.xRaw = warden.xRaw - (64 shl 16); s.yRaw = warden.yRaw
        s.momXRaw = 0; s.momYRaw = 0
        repeat(3) { s.tick(TicCmd.EMPTY) }
        assertTrue(s.momXRaw < 0, "warden aura should push player west")
        assertEquals(hpBefore, s.health)
    }

    @Test fun twinShadeSplitsArchivistDropsRecord() {
        val s = sim(SovereignChapterFixture.syntheticState())
        val shade = s.things.single { it.type == 3104 }
        s.damageThing(shade, 9999, -2)
        assertEquals(2, s.things.count { it.type == 3104 && it.alive })
        assertTrue(s.events.any { it is Simulator.Event.SovereignSplit })
        val archivist = s.things.single { it.type == 3106 }
        val recordsBefore = s.things.count { it.type == 3109 }
        s.damageThing(archivist, 9999, -2)
        assertEquals(recordsBefore + 1, s.things.count { it.type == 3109 })
    }

    @Test fun breacherRotatesTimelinesTrustboundLeashed() {
        val s = sim(SovereignChapterFixture.syntheticState())
        val breacher = s.things.single { it.type == 3103 }
        breacher.phase = Simulator.ThingPhase.CHASE; breacher.targetId = -2
        repeat(180) { s.tick(TicCmd.EMPTY) }
        assertEquals(1, breacher.sovereignState)
        val trust = s.things.single { it.type == 3108 }
        trust.xRaw = trust.spawnXRaw + (400 shl 16)
        s.tick(TicCmd.EMPTY)
        val dx = (trust.xRaw - trust.spawnXRaw) shr 16
        assertTrue(kotlin.math.abs(dx) <= 256, "leash dx=$dx")
    }

    @Test fun strictInertNoSovereignBehavior() {
        val s = sim(
            SovereignChapterFixture.syntheticState(),
            profile = EngineProfile.VANILLA_STRICT,
        )
        val shade = s.things.single { it.type == 3104 }
        s.damageThing(shade, 9999, -2)
        assertEquals(0, s.things.count { it.type == 3104 && it.alive })
        val graver = s.things.single { it.type == 3101 }
        s.xRaw = graver.xRaw - (64 shl 16); s.yRaw = graver.yRaw
        repeat(35) { s.tick(TicCmd.EMPTY) }
        assertEquals(0, graver.sovereignState)
        assertTrue(s.events.none { it is Simulator.Event.SovereignEmerged })
        assertTrue(s.events.none { it is Simulator.Event.SovereignWail })
    }

    @Test fun fixtureReplayDeterministicAndSnapshotRestores() {
        fun run(): Simulator {
            val s = sim(SovereignChapterFixture.syntheticState())
            repeat(350) { s.tick(TicCmd.EMPTY) }
            return s
        }
        val a = run(); val b = run()
        assertEquals(a.stateHash(), b.stateHash())
        val snap = a.snapshot()
        val c = sim(SovereignChapterFixture.syntheticState())
        assertTrue(c.restore(snap))
        assertEquals(a.stateHash(), c.stateHash())
    }

    @Test fun genealogyDirectorWiredIntoTriggers() {
        // M11: genealogy state spends through sim triggers (Continuous).
        fun run(profile: EngineProfile, mode: CampaignMode): Simulator {
            val state = SovereignChapterFixture.syntheticState()
            val s = Simulator(
                SovereignChapterFixture.generate(state, 7L), registries(),
                seed = 42, profile = profile,
                settings = CampaignSettings(mode),
                genealogyState = state,
            )
            repeat(70) { s.tick(TicCmd.EMPTY) }
            return s
        }
        val a = run(EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CONTINUOUS)
        // Chapter-entry area partition spawned genealogy demons + Warden.
        assertTrue(a.directorDecisions.isNotEmpty(), "no genealogy wave")
        assertTrue(a.directorDecisions.all { it.thing.editorNumber in 3101..3108 })
        assertTrue(a.events.any { it is Simulator.Event.DirectorWave })
        // Deterministic: identical run, identical decisions + hash.
        val b = run(EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CONTINUOUS)
        assertEquals(a.directorDecisions, b.directorDecisions)
        assertEquals(a.stateHash(), b.stateHash())
        // Strict and Classic: director inert, no genealogy spawns.
        val strict = run(EngineProfile.VANILLA_STRICT, CampaignMode.CONTINUOUS)
        assertTrue(strict.directorDecisions.isEmpty())
        val classic = run(EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CLASSIC)
        assertTrue(classic.directorDecisions.isEmpty())
        // No genealogy state: bit-identical to M10 behavior (no wave
        // on chapter entry without tagged sectors/kills/keys).
        val plain = sim(SovereignChapterFixture.syntheticState())
        repeat(70) { plain.tick(TicCmd.EMPTY) }
        assertTrue(plain.directorDecisions.isEmpty())
    }
}
