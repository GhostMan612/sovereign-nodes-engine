package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/**
 * Lane B6 Director balance tests. Drop into
 * engine-core/src/test/kotlin/dev/sovereign/nodesengine/core/
 * alongside director-balance.patch. Metrics: swarm-b/lane06-director/
 * REPORT.md (14,000-run sim, current vs tuned).
 */
class DirectorBalanceTest {

    private fun monster(
        id: Int, name: String, cost: Int, chapter: Int = 0,
        roles: Set<CombatRole> = setOf(CombatRole.RUSHER),
    ) = ThingDefinition(
        ThingId(id), name, 100, 8, 20, roles,
        directorCost = cost, directorFromChapter = chapter, monster = true,
    )

    // Vanilla-scale roster incl. boss/summoner/sovereign traps.
    private val roster = listOf(
        monster(3004, "Zombieman", 10, roles = setOf(CombatRole.FODDER, CombatRole.GUNNER)),
        monster(3001, "Imp", 25, roles = setOf(CombatRole.SKIRMISHER)),
        monster(3002, "Demon", 40),
        monster(3005, "Cacodemon", 90, roles = setOf(CombatRole.SKIRMISHER, CombatRole.TANK)),
        monster(69, "Hell Knight", 130, roles = setOf(CombatRole.TANK)),
        monster(3003, "Baron", 200, roles = setOf(CombatRole.TANK, CombatRole.BOSS)),
        monster(16, "Cyberdemon", 600, roles = setOf(CombatRole.BOSS, CombatRole.ARTILLERY)),
        monster(64, "Arch-vile", 220, chapter = 6, roles = setOf(CombatRole.SUMMONER, CombatRole.TANK)),
        monster(3108, "Trustbound", 240, roles = setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS)),
    )

    private fun anchors(n: Int, tags: Int = 1) = (0 until n).map {
        SpawnAnchor("E1M1", it * 128, 0, sectorTag = 1 + it % tags)
    }

    @Test fun budgetNeverExceedsTwoThirdsPlaced() {
        // Was 2*placed+100: 2.77x placed on a tiny map with a stacked player.
        val tiny = listOf(25, 25, 40, 40) // placed 130
        assertEquals(86, DirectorFairness.budgetPoints(PlayerPowerScore(464), tiny, null))
        assertTrue(DirectorFairness.budgetPoints(PlayerPowerScore(10_000), tiny, null) <= 86)
    }

    @Test fun pistolPowerFloorIsHalved() {
        val placed = List(59) { 24 } // ~E1-medium placed 1416
        val pistol = DirectorFairness.budgetPoints(PlayerPowerScore(60), placed, null)
        val mid = DirectorFairness.budgetPoints(PlayerPowerScore(195), placed, null)
        assertEquals(placed.sum() / 16, pistol)
        assertEquals(placed.sum() / 8, mid)
    }

    @Test fun budgetScalesWithSkillAndNgPlus() {
        val placed = List(40) { 50 } // 2000, floor 250 binds at power 195
        val bySkill = (1..5).map {
            DirectorFairness.budgetPoints(PlayerPowerScore(195), placed, null, skill = it)
        }
        assertEquals(listOf(125, 175, 212, 250, 287), bySkill)
        assertEquals(287, DirectorFairness.budgetPoints(
            PlayerPowerScore(195), placed, null, ngPlusTier = 1))
        assertEquals(362, DirectorFairness.budgetPoints(
            PlayerPowerScore(195), placed, null, ngPlusTier = 9)) // capped at tier 3
    }

    @Test fun namedEliteCapTable() {
        // E1 medium: Hell Knight tier, never Cyberdemon.
        assertEquals(130, DirectorFairness.namedEliteCap(0, 1430, skill = 4))
        // Tiny map / skill 1: no named elite at all.
        assertEquals(0, DirectorFairness.namedEliteCap(6, 130, skill = 4))
        assertEquals(0, DirectorFairness.namedEliteCap(0, 1430, skill = 1))
        // Skill 2 halves the cap.
        assertEquals(65, DirectorFairness.namedEliteCap(0, 1430, skill = 2))
        // Doom II / Plutonia chapters.
        assertEquals(220, DirectorFairness.namedEliteCap(6, 2185, skill = 4))
        assertEquals(240, DirectorFairness.namedEliteCap(8, 3835, skill = 4))
        // Slaughter-scale placed cost is the only Cyberdemon route.
        assertEquals(600, DirectorFairness.namedEliteCap(8, 8530, skill = 4))
        // Shadow bound: cap <= placed*6/25 on small maps.
        assertEquals(100, DirectorFairness.namedEliteCap(0, 420, skill = 4))
    }

    @Test fun autoOverlayNamedEliteIsCappedSpecies() {
        val overlay = autoZoneOverlay(
            anchors(59, tags = 4), roster, chapterIndex = 0, seed = 7L,
            namedEliteName = "Champion", placedCost = 1430, skill = 4)
        assertEquals(1, overlay.namedElites.size)
        assertEquals(ThingId(69), overlay.namedElites.single().baseThing) // Hell Knight
        // Tiny map: no invented champion.
        val tiny = autoZoneOverlay(
            anchors(6), roster, chapterIndex = 6, seed = 7L,
            namedEliteName = "Champion", placedCost = 130, skill = 4)
        assertTrue(tiny.namedElites.isEmpty())
        // Skill 1: no champion even on a big map.
        val easy = autoZoneOverlay(
            anchors(59, tags = 4), roster, chapterIndex = 0, seed = 7L,
            namedEliteName = "Champion", placedCost = 1430, skill = 1)
        assertTrue(easy.namedElites.isEmpty())
    }

    @Test fun autoOverlayCapsAreaZones() {
        val overlay = autoZoneOverlay(
            anchors(80, tags = 16), roster, chapterIndex = 0, seed = 7L,
            placedCost = 3000, skill = 4)
        val area = overlay.zones.filter { it.activation == ZoneActivation.AREA_ENTERED }
        assertTrue(area.size <= DirectorFairness.MAX_AREA_ZONES, "area zones: ${area.size}")
        // Every tagged sector still activates some area zone.
        val covered = area.flatMap { it.sectorTags }.toSet()
        assertEquals((1..16).toSet(), covered)
    }

    @Test fun wavesNeverFieldBosses() {
        val director = PrototypeDirector()
        for (seed in 0L until 200L) {
            val plan = director.plan(seed, DirectorBudget(2000), 8, roster, anchors(10))
            assertTrue(plan.none { it.thing == ThingId(16) || it.thing == ThingId(3003) },
                "boss in wave, seed $seed")
            assertTrue(plan.isNotEmpty())
        }
    }

    @Test fun dustAllocationsFoldIntoLargestZone() {
        val zones = (0 until 6).map {
            DormantZone(
                id = "area-$it", weightPermille = 50,
                activation = ZoneActivation.AREA_ENTERED,
                anchors = listOf(ZoneAnchor(SpawnAnchor("E1M1", it, 0, it + 1))),
                sectorTags = setOf(it + 1),
            )
        } + DormantZone(
            id = "key", weightPermille = 700, activation = ZoneActivation.KEY_ACQUIRED,
            anchors = listOf(ZoneAnchor(SpawnAnchor("E1M1", 0, 0, 0))),
        )
        val d = DormantZoneDirector(ZoneDirectorConfig(
            profile = EngineProfile.SOVEREIGN_EXTENDED, mode = CampaignMode.CONTINUOUS,
            seed = 1L, chapterIndex = 0, totalBudget = DirectorBudget(178),
            zones = zones, roster = roster))
        // Raw area allocation would be ~9 each (dust); folded to key.
        for (it in 0 until 6) assertEquals(0, d.zoneAllocation("area-$it"))
        assertEquals(178, d.zoneAllocation("key"))
        assertEquals(178, d.ledger().allocated)
    }

    @Test fun globalCapHoldsAcrossZonesOnOneInput() {
        // Four KEY zones activating on one input with a stale live=0
        // snapshot: committed spawns must count against the global cap.
        val zones = (0 until 4).map {
            DormantZone(
                id = "key-$it", weightPermille = 250,
                activation = ZoneActivation.KEY_ACQUIRED,
                anchors = listOf(ZoneAnchor(SpawnAnchor("E1M1", it * 64, 0, 0))),
                maxConcurrent = DirectorFairness.ZONE_MAX_CONCURRENT,
                waveFractionPermille = 1000,
            )
        }
        val d = DormantZoneDirector(ZoneDirectorConfig(
            profile = EngineProfile.SOVEREIGN_EXTENDED, mode = CampaignMode.CONTINUOUS,
            seed = 3L, chapterIndex = 0, totalBudget = DirectorBudget(4000),
            zones = zones, roster = roster))
        val events = d.onInput(ZoneInput(10, ZoneInput.Kind.KEY_ACQUIRED))
        val spawned = events.filterIsInstance<ZoneEvent.WaveSpawned>()
            .sumOf { it.decisions.size }
        assertTrue(spawned <= DirectorFairness.GLOBAL_MAX_CONCURRENT,
            "spawned $spawned on one input, cap ${DirectorFairness.GLOBAL_MAX_CONCURRENT}")
    }

    @Test fun mercyBurnsHalfTheDiscount() {
        fun run(hp: Int): Pair<DormantZoneDirector, ZoneEvent.WaveSpawned> {
            val zone = DormantZone(
                id = "key", weightPermille = 1000,
                activation = ZoneActivation.KEY_ACQUIRED,
                anchors = listOf(ZoneAnchor(SpawnAnchor("E1M1", 0, 0, 0))),
                waveFractionPermille = 700,
            )
            val d = DormantZoneDirector(ZoneDirectorConfig(
                profile = EngineProfile.SOVEREIGN_EXTENDED, mode = CampaignMode.CONTINUOUS,
                seed = 5L, chapterIndex = 0, totalBudget = DirectorBudget(1000),
                zones = listOf(zone), roster = roster))
            val wave = d.onInput(ZoneInput(10, ZoneInput.Kind.KEY_ACQUIRED, playerHp = hp))
                .filterIsInstance<ZoneEvent.WaveSpawned>().single()
            return d to wave
        }
        val (healthy, healthyWave) = run(100)
        val (mercy, mercyWave) = run(20)
        // Mercy wave is half tranche, and half the discount is forgiven:
        // remaining must be well below the old defer-everything ledger.
        assertTrue(mercy.zoneRemaining("key") < 1000 - 175,
            "mercy remaining ${mercy.zoneRemaining("key")}")
        assertTrue(mercy.ledger().spent > 175)
        assertEquals(1000, mercy.ledger().spent + mercy.ledger().remaining)
        // Spawned cost drops under mercy (320 vs 415 at seed 5); the
        // ledger additionally carries the 175 burn, so ledger spent
        // (495) intentionally exceeds the healthy ledger.
        assertTrue(mercyWave.spent < healthyWave.spent,
            "mercy wave ${mercyWave.spent} vs healthy ${healthyWave.spent}")
        assertEquals(mercyWave.spent + 175, mercy.ledger().spent)
    }

    @Test fun carryIsCapped() {
        val zone = DormantZone(
            id = "key", weightPermille = 1000,
            activation = ZoneActivation.KEY_ACQUIRED,
            anchors = listOf(ZoneAnchor(SpawnAnchor("E1M1", 0, 0, 0))),
        )
        val d = DormantZoneDirector(ZoneDirectorConfig(
            profile = EngineProfile.SOVEREIGN_EXTENDED, mode = CampaignMode.CONTINUOUS,
            seed = 5L, chapterIndex = 0, totalBudget = DirectorBudget(4000),
            zones = listOf(zone), roster = roster))
        val ledger = d.onInput(ZoneInput(10, ZoneInput.Kind.MAP_EXIT))
            .filterIsInstance<ZoneEvent.MapExitLedger>().single()
        assertEquals(DirectorFairness.CARRY_CAP, ledger.carryToNextMap)
    }
}
