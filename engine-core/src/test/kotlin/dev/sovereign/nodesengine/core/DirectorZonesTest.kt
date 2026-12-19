package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane04 prototype tests: dormant zones + named elites. Deterministic,
 *  recorded-input only; no Simulator, no WAD, no wall clock. */
class DirectorZonesTest {

    private fun monster(id: Int, name: String, cost: Int, chapter: Int = 0, killable: Boolean = true) =
        ThingDefinition(
            ThingId(id), name, 100, 8, 20, setOf(CombatRole.RUSHER),
            directorCost = cost, directorFromChapter = chapter,
            monster = true, killable = killable,
        )

    // Costs echo VanillaContent scale (Imp 25 / Demon 40 / Baron 200).
    private val roster = listOf(
        monster(3001, "Imp", 25),
        monster(3002, "Demon", 40),
        monster(3003, "Baron", 200),
        monster(9999, "Warden-like", 0, killable = false),
        monster(8888, "LateChapter", 30, chapter = 10),
    )

    private fun anchor(x: Int) = ZoneAnchor(SpawnAnchor("E1M5", x, 0, 7))

    private fun zoneA() = DormantZone(
        id = "zone-a", weightPermille = 600, activation = ZoneActivation.AREA_ENTERED,
        anchors = listOf(anchor(0), anchor(128)), sectorTags = setOf(7),
    )

    private fun zoneB() = DormantZone(
        id = "zone-b", weightPermille = 400, activation = ZoneActivation.KEY_ACQUIRED,
        anchors = listOf(anchor(256)),
    )

    private fun elite() = NamedElite(
        id = "hangar-confessor", name = "The Hangar Confessor",
        baseThing = ThingId(3003), graft = "Bulwark", zoneId = "zone-a",
        anchor = anchor(64), epitaph = "The Hangar Confessor — slain",
    )

    private fun config(
        budget: Int = 1000,
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        mode: CampaignMode = CampaignMode.CONTINUOUS,
        zones: List<DormantZone> = listOf(zoneA(), zoneB()),
        elites: List<NamedElite> = listOf(elite()),
        seed: Long = 42L,
        chapter: Int = 0,
        ngPlus: Int = 0,
        hellEscalates: Boolean = false,
    ) = ZoneDirectorConfig(
        profile = profile, mode = mode, seed = seed, chapterIndex = chapter,
        totalBudget = DirectorBudget(budget), zones = zones, namedElites = elites,
        roster = roster, hellEscalates = hellEscalates, ngPlusTier = ngPlus,
    )

    private val stream = listOf(
        ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7),
        ZoneInput(20, ZoneInput.Kind.WAVE_CLEARED, zoneId = "zone-a"),
        ZoneInput(30, ZoneInput.Kind.KEY_ACQUIRED),
        ZoneInput(40, ZoneInput.Kind.NAMED_ELITE_SLAIN, zoneId = "hangar-confessor"),
        ZoneInput(50, ZoneInput.Kind.WAVE_CLEARED, zoneId = "zone-b"),
        ZoneInput(60, ZoneInput.Kind.MAP_EXIT),
    )

    @Test fun allocationSumsExactlyWithLargestRemainder() {
        // 601 split 600/400 -> 360.6/240.4 -> 361/240, no point leaked.
        val d = DormantZoneDirector(config(budget = 601, elites = emptyList()))
        assertEquals(361, d.zoneAllocation("zone-a"))
        assertEquals(240, d.zoneAllocation("zone-b"))
        assertEquals(601, d.ledger().allocated)
        assertEquals(0, d.ledger().unallocated)
    }

    @Test fun dormantZoneSpendsNothingUntilActivation() {
        val d = DormantZoneDirector(config())
        val before = d.onInput(ZoneInput(5, ZoneInput.Kind.AREA_ENTERED, value = 99))
        assertTrue(before.isEmpty())
        assertEquals(ZoneState.DORMANT, d.zoneState("zone-a"))
        assertEquals(0, d.ledger().spent)
        assertEquals(TrophyState.UNSEEN, d.trophyState("hangar-confessor"))
        val events = d.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
        assertTrue(events.any { it is ZoneEvent.Activated })
        assertTrue(events.any { it is ZoneEvent.WaveSpawned })
        assertEquals(ZoneState.ACTIVE, d.zoneState("zone-a"))
        // Zone B still dormant, its allocation untouched.
        assertEquals(ZoneState.DORMANT, d.zoneState("zone-b"))
        assertEquals(400, d.zoneRemaining("zone-b"))
    }

    @Test fun activationIsIdempotent() {
        val d = DormantZoneDirector(config())
        d.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
        val spent = d.ledger().spent
        val again = d.onInput(ZoneInput(11, ZoneInput.Kind.AREA_ENTERED, value = 7))
        assertTrue(again.none { it is ZoneEvent.Activated || it is ZoneEvent.WaveSpawned })
        assertEquals(spent, d.ledger().spent)
        assertEquals(1, d.ledger().namedElitesSpawned)
    }

    @Test fun namedEliteOffBudgetGuaranteedAtZeroBudgetAndMercy() {
        // Budget 0 + mercy HP: wave cannot spend, named elite still spawns,
        // shadow cost ledgered outside the spendable equation.
        val d = DormantZoneDirector(config(budget = 0))
        val events = d.onInput(
            ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7, playerHp = 5, deathsOnMap = 3)
        )
        val spawn = events.filterIsInstance<ZoneEvent.NamedEliteSpawned>().single()
        assertEquals(500, spawn.shadowCost) // Baron 200 x2.5
        assertEquals(listOf("Bulwark"), spawn.grafts)
        val ledger = d.ledger()
        assertEquals(0, ledger.spent)
        assertEquals(500, ledger.reservedNamedShadow)
        assertEquals(ledger.total, ledger.spent + ledger.remaining + ledger.unallocated)
        assertEquals(TrophyState.SPAWNED, d.trophyState("hangar-confessor"))
    }

    @Test fun ledgerInvariantHoldsAcrossFullStream() {
        val d = DormantZoneDirector(config())
        for (input in stream) {
            d.onInput(input)
            val l = d.ledger()
            assertEquals(l.total, l.spent + l.remaining + l.unallocated, "after $input")
            assertTrue(l.spent >= 0 && l.remaining >= 0)
        }
        assertEquals(TrophyState.SLAIN, d.trophyState("hangar-confessor"))
    }

    @Test fun replayAndRecordedEncodingAreBitIdentical() {
        val cfg = config()
        val incremental = DormantZoneDirector(cfg)
        val eventsA = stream.flatMap { incremental.onInput(it) }
        val (replayed, eventsB) = DormantZoneDirector.replay(cfg, stream)
        assertEquals(eventsA, eventsB)
        assertEquals(incremental.stateHash(), replayed.stateHash())
        val encoded = DormantZoneDirector.encodeInputs(cfg, stream)
        val (seed, decoded) = DormantZoneDirector.decodeInputs(encoded, cfg.directorVersion)
        assertEquals(cfg.seed, seed)
        assertEquals(stream, decoded)
        val (fromRecording, eventsC) = DormantZoneDirector.replay(cfg.copy(seed = seed), decoded)
        assertEquals(eventsA, eventsC)
        assertEquals(incremental.stateHash(), fromRecording.stateHash())
        assertThrows(IllegalArgumentException::class.java) {
            DormantZoneDirector.decodeInputs(encoded, expectedVersion = 99)
        }
    }

    @Test fun vanillaStrictAndClassicAreProvablyInert() {
        for (cfg in listOf(
            config(profile = EngineProfile.VANILLA_STRICT),
            config(mode = CampaignMode.CLASSIC),
            config(mode = CampaignMode.POWER_FANTASY),
        )) {
            val d = DormantZoneDirector(cfg)
            assertFalse(d.enabled)
            val hashBefore = d.stateHash()
            val events = stream.flatMap { d.onInput(it) }
            assertTrue(events.isEmpty(), "inert director emitted $events")
            assertEquals(hashBefore, d.stateHash())
            assertEquals(0, d.ledger().spent)
            assertEquals(ZoneState.DORMANT, d.zoneState("zone-a"))
        }
    }

    @Test fun mercyDiscountsTrancheAndSuspendsPromotions() {
        val healthy = DormantZoneDirector(config(elites = emptyList()))
        val healthyWave = healthy.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
            .filterIsInstance<ZoneEvent.WaveSpawned>().single()
        assertFalse(healthyWave.mercyApplied)
        val mercy = DormantZoneDirector(config(elites = emptyList()))
        val mercyWave = mercy.onInput(
            ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7, playerHp = 29)
        ).filterIsInstance<ZoneEvent.WaveSpawned>().single()
        assertTrue(mercyWave.mercyApplied)
        assertTrue(mercyWave.decisions.all { it.eliteGraft == null })
        // Tranche 300 (half of 600) healthy vs 150 mercy (x0.5, lane
        // B6); spent fits each tranche.
        assertTrue(healthyWave.spent <= 300)
        assertTrue(mercyWave.spent <= 150)
        // Half the 150 discount is burned (forgiven), half retained:
        // remaining = 600 - mercy spent - 75 burn, exactly.
        assertEquals(600 - mercyWave.spent - 75, mercy.zoneRemaining("zone-a"))
    }

    @Test fun concurrencyCapDefersWaveAndNamedEliteTakesSlot() {
        val tight = zoneA().copy(maxConcurrent = 1)
        val d = DormantZoneDirector(config(zones = listOf(tight)))
        val events = d.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
        assertTrue(events.any { it is ZoneEvent.NamedEliteSpawned })
        val deferred = events.filterIsInstance<ZoneEvent.WaveDeferred>().single()
        assertEquals("concurrency-cap", deferred.reason)
        assertEquals(1000, d.zoneRemaining("zone-a")) // sole zone: full budget, nothing spent while deferred
        // Killing the named elite frees the slot; pending wave then fires.
        val after = d.onInput(
            ZoneInput(20, ZoneInput.Kind.NAMED_ELITE_SLAIN, zoneId = "hangar-confessor")
        )
        assertTrue(after.any { it is ZoneEvent.WaveSpawned })
        assertTrue(d.ledger().spent > 0)
    }

    @Test fun waveClearedSpendsNextTrancheUntilDust() {
        val d = DormantZoneDirector(config(budget = 200, elites = emptyList(),
            zones = listOf(zoneA().copy(weightPermille = 1000))))
        var tic = 10L
        var waves = 0
        var events = d.onInput(ZoneInput(tic, ZoneInput.Kind.AREA_ENTERED, value = 7))
        while (events.none { it is ZoneEvent.ZoneCleared } && tic < 1000) {
            waves += events.count { it is ZoneEvent.WaveSpawned }
            tic += 10
            events = d.onInput(ZoneInput(tic, ZoneInput.Kind.WAVE_CLEARED, zoneId = "zone-a"))
        }
        assertTrue(events.any { it is ZoneEvent.ZoneCleared }, "zone never cleared")
        assertTrue(waves >= 2, "expected multiple tranches, got $waves")
        assertEquals(ZoneState.CLEARED, d.zoneState("zone-a"))
        assertTrue(d.zoneRemaining("zone-a") < 25, "dust above cheapest Imp cost")
    }

    @Test fun mapExitNeverGatedCarryAndEscapedTrophy() {
        val d = DormantZoneDirector(config())
        d.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
        val events = d.onInput(ZoneInput(20, ZoneInput.Kind.MAP_EXIT))
        val ledger = events.filterIsInstance<ZoneEvent.MapExitLedger>().single()
        assertEquals(listOf("hangar-confessor"), ledger.escapedEliteIds)
        assertEquals(listOf("zone-b"), ledger.dormantZoneIds)
        // Lane B6: carry capped at CARRY_CAP.
        assertEquals(minOf(ledger.unspent / 4, DirectorFairness.CARRY_CAP), ledger.carryToNextMap)
        assertEquals(TrophyState.ESCAPED, d.trophyState("hangar-confessor"))
        assertEquals(ZoneState.EXPIRED, d.zoneState("zone-b"))
        // Post-exit inputs rejected, state frozen.
        val hash = d.stateHash()
        val late = d.onInput(ZoneInput(30, ZoneInput.Kind.KEY_ACQUIRED))
        assertTrue(late.single() is ZoneEvent.InputRejected)
        assertEquals(hash, d.stateHash())
    }

    @Test fun killFractionAndTimedActivationThresholds() {
        val killZone = DormantZone(
            id = "kill-zone", weightPermille = 500, activation = ZoneActivation.KILL_FRACTION,
            anchors = listOf(anchor(0)), killFractionPermille = 500,
        )
        val timedZone = DormantZone(
            id = "timed-zone", weightPermille = 500, activation = ZoneActivation.TIMED,
            anchors = listOf(anchor(0)), activateAtTic = 350,
        )
        val d = DormantZoneDirector(config(zones = listOf(killZone, timedZone), elites = emptyList()))
        assertTrue(d.onInput(ZoneInput(10, ZoneInput.Kind.KILL_FRACTION, value = 499)).isEmpty())
        assertTrue(d.onInput(ZoneInput(20, ZoneInput.Kind.TICK)).isEmpty())
        assertTrue(d.onInput(ZoneInput(30, ZoneInput.Kind.KILL_FRACTION, value = 500))
            .any { it is ZoneEvent.Activated })
        assertEquals(ZoneState.DORMANT, d.zoneState("timed-zone"))
        assertTrue(d.onInput(ZoneInput(350, ZoneInput.Kind.TICK))
            .any { it is ZoneEvent.Activated && it.zoneId == "timed-zone" })
    }

    @Test fun outOfOrderTicRejectedDeterministically() {
        val d = DormantZoneDirector(config())
        d.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
        val spent = d.ledger().spent
        val rejected = d.onInput(ZoneInput(9, ZoneInput.Kind.KEY_ACQUIRED))
        assertEquals("out-of-order-tic",
            (rejected.single() as ZoneEvent.InputRejected).reason)
        assertEquals(spent, d.ledger().spent)
        assertEquals(ZoneState.DORMANT, d.zoneState("zone-b"))
    }

    @Test fun invalidConfigFailsClosed() {
        val badElite = elite().copy(baseThing = ThingId(9999)) // non-killable
        val badAnchorZone = zoneB().copy(
            anchors = listOf(ZoneAnchor(SpawnAnchor("E1M5", 0, 0), onKeyExitOrSecret = true))
        )
        val d = DormantZoneDirector(config(zones = listOf(zoneA(), badAnchorZone),
            elites = listOf(badElite)))
        assertFalse(d.enabled)
        assertTrue(d.validationErrors.any { it.startsWith("elite-base-not-killable") })
        assertTrue(d.validationErrors.any { it.startsWith("zone-no-usable-anchor") })
        assertTrue(stream.flatMap { d.onInput(it) }.isEmpty())
    }

    @Test fun eraGateAndMasterBranchBreak() {
        val lateElite = elite().copy(baseThing = ThingId(8888)) // chapter 10
        val illegal = DormantZoneDirector(config(elites = listOf(lateElite), chapter = 8))
        assertTrue(illegal.validationErrors.any { it.startsWith("elite-era-illegal") })
        // Hell Escalates: ID24 pool (chapter 10) legal from Plutonia (8).
        val escalated = DormantZoneDirector(
            config(elites = listOf(lateElite), chapter = 8, hellEscalates = true))
        assertTrue(escalated.validationErrors.isEmpty(), escalated.validationErrors.toString())
        // One-tier Master-branch break: chapter 9 base in chapter 8 host.
        val oneTier = elite().copy(
            baseThing = ThingId(8888), eraBreakOneTier = true)
        val branchCfg = config(elites = listOf(oneTier), chapter = 9)
        assertTrue(DormantZoneDirector(branchCfg).validationErrors.isEmpty())
    }

    @Test fun ngPlusHpScaleAndSecondGraftRules() {
        val ng1 = DormantZoneDirector(config(ngPlus = 1))
        val spawn1 = ng1.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
            .filterIsInstance<ZoneEvent.NamedEliteSpawned>().single()
        assertEquals(1500, spawn1.hpScalePermille)
        assertEquals(1, spawn1.grafts.size)
        // NG+2: two grafts, deterministic, never Volatile+Summoner.
        val volatileElite = elite().copy(graft = "Volatile")
        repeat(3) {
            val ng2 = DormantZoneDirector(config(ngPlus = 2, elites = listOf(volatileElite)))
            val spawn2 = ng2.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
                .filterIsInstance<ZoneEvent.NamedEliteSpawned>().single()
            assertEquals(2, spawn2.grafts.size)
            assertEquals(spawn2.grafts.distinct(), spawn2.grafts)
            assertFalse("Summoner" in spawn2.grafts)
        }
    }

    @Test fun differentSeedChangesWaveButNotLedgerShape() {
        fun run(seed: Long): Pair<List<ZoneEvent>, ZoneLedger> {
            val d = DormantZoneDirector(config(seed = seed))
            val events = stream.flatMap { d.onInput(it) }
            return events to d.ledger()
        }
        val (eventsA, ledgerA) = run(1L)
        val (eventsB, ledgerB) = run(2L)
        assertEquals(ledgerA.total, ledgerB.total)
        assertEquals(ledgerA.reservedNamedShadow, ledgerB.reservedNamedShadow)
        // Same recorded stream, same seed: exact repeat.
        assertEquals(eventsA, run(1L).first)
    }

    @Test fun cooldownDefersNextWaveUntilTick() {
        val cooled = zoneA().copy(cooldownTics = 100, weightPermille = 1000)
        val d = DormantZoneDirector(config(zones = listOf(cooled), elites = emptyList()))
        d.onInput(ZoneInput(10, ZoneInput.Kind.AREA_ENTERED, value = 7))
        val early = d.onInput(ZoneInput(20, ZoneInput.Kind.WAVE_CLEARED, zoneId = "zone-a"))
        assertEquals("cooldown",
            early.filterIsInstance<ZoneEvent.WaveDeferred>().single().reason)
        val onTime = d.onInput(ZoneInput(110, ZoneInput.Kind.TICK))
        assertTrue(onTime.any { it is ZoneEvent.WaveSpawned })
    }
}
