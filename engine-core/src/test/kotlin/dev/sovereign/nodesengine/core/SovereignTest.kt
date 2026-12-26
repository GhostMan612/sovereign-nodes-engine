package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.game.CampaignPosition
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SovereignTest {
    private fun bundle(body: String): ByteArray =
        """{"type":"sovereign_nodes/genealogy_state/1","nodes":[$body]}"""
            .toByteArray(Charsets.UTF_8)

    @Test fun ingestionSealedCountedNeverNamed() {
        val result = NodeIngestion.parse(bundle(
            """{"id":"synthetic-a","gaps":["missing_birth"],"tier":"weak",
               "identifiers":{"original_allotment":["O-0001"],"welsa_issue":["F1"]}},
              {"id":"SEALED-NAME-MUST-NOT-APPEAR","sealed":true,"gaps":["sealed_living"]},
              {"id":"synthetic-b","gaps":["bogus_gap"]},
              {"id":"synthetic-c","gaps":["missing_death"],"tier":"verified",
               "identifiers":{"merged_kind":["X"]}}"""
        ))
        val state = (result as SovereignResult.Ok).value
        assertEquals(1, state.nodes.size)
        assertEquals(1, state.sealedCount)
        assertEquals(2, state.refusedCount)
        assertFalse(state.toString().contains("SEALED-NAME"))
        // Identifier kinds never merged.
        val ids = state.nodes.single().identifiers
        assertEquals(listOf("O-0001"), ids["original_allotment"])
        assertEquals(listOf("F1"), ids["welsa_issue"])
        assertEquals(1, state.gapCounts()[GenealogyGap.SEALED_LIVING])
    }

    @Test fun ingestionRefusesUrlsAndBadType() {
        val url = NodeIngestion.parse(
            """{"type":"sovereign_nodes/genealogy_state/1","nodes":[],
               "src":"https://example.invalid/x"}""".toByteArray()
        )
        assertTrue(url is SovereignResult.Err)
        assertTrue((url as SovereignResult.Err).error is SovereignError.Refused)
        val badType = NodeIngestion.parse("""{"type":"other/1","nodes":[]}""".toByteArray())
        assertTrue(badType is SovereignResult.Err)
    }

    @Test fun budgetByTierSealedFree() {
        val state = SovereignChapterFixture.syntheticState()
        // 50+35+50+20+50+35+10 = 250; sealed spends zero.
        assertEquals(250, state.directorBudget().points)
    }

    @Test fun genealogyDirectorDeterministicAndWardenUnbudgeted() {
        val roster = GenealogyGap.entries.map { gap ->
            ThingDefinition(
                ThingId(gap.editorNumber), gap.demon, 100, 8, 24,
                setOf(CombatRole.FODDER),
                directorCost = if (gap == GenealogyGap.SEALED_LIVING) 0 else 40,
                monster = gap != GenealogyGap.SEALED_LIVING,
                killable = gap != GenealogyGap.SEALED_LIVING,
            )
        }
        val anchors = listOf(SpawnAnchor("SOV01", 0, 0), SpawnAnchor("SOV01", 128, 0))
        val state = SovereignChapterFixture.syntheticState()
        val a = GenealogyDirector.plan(42L, state, anchors, roster)
        val b = GenealogyDirector.plan(42L, state, anchors, roster)
        assertEquals(a, b)
        assertEquals(1, a.count { it.thing.editorNumber == 3107 })
        assertTrue(a.filter { it.thing.editorNumber != 3107 }
            .all { it.thing.editorNumber in 3101..3108 })
        // Budget 250 at cost 40 + elite surcharges: at most 6 combatants.
        assertTrue(a.count { it.thing.editorNumber != 3107 } in 1..6)
    }

    @Test fun chapterFixtureDeterministicGapPlacement() {
        val state = SovereignChapterFixture.syntheticState()
        val a = SovereignChapterFixture.generate(state, 7L)
        val b = SovereignChapterFixture.generate(state, 7L)
        assertEquals(a.things, b.things)
        val types = a.things.map { it.type }
        for (gap in GenealogyGap.entries) {
            assertTrue(gap.editorNumber in types, "missing ${gap.demon}")
        }
        assertTrue(3109 in types) // guarded record
        assertEquals(1, types.count { it == 1 }) // player start
    }

    @Test fun trophyCaseFinalesAndBranches() {
        val pos = CampaignPosition()
        val case = pos.trophyCase()
        assertEquals(Campaign.chapters.size + Campaign.secretBranches.size, case.size)
        assertTrue(case.none { it.second })
        // Finale map records its champion; non-finale records nothing.
        val finale = CampaignPosition(chapterIndex = 0, mapIndex = 7)
        assertEquals("Champion of Knee-Deep in the Dead", finale.namedElite())
        val claimed = finale.recordNamedEliteKill()
        assertTrue(claimed.trophyCase().first { it.first.startsWith("Champion of Knee") }.second)
        assertEquals(pos.trophies, CampaignPosition(mapIndex = 0).recordNamedEliteKill().trophies)
    }

    @Test fun ingestionFuzzNeverThrows() {
        val rng = Random(1234)
        val seed = bundle("""{"id":"x","gaps":["missing_birth"],"tier":"weak"}""")
        repeat(500) {
            val mutated = seed.copyOf()
            repeat(rng.nextInt(1, 8)) {
                mutated[rng.nextInt(mutated.size)] = rng.nextInt(256).toByte()
            }
            NodeIngestion.parse(mutated) // typed result, no throw
        }
        repeat(200) {
            NodeIngestion.parse(ByteArray(rng.nextInt(0, 512)) { rng.nextInt(256).toByte() })
        }
    }
}
