package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CampaignTest {
    @Test fun lockedChapterOrder() {
        assertEquals(
            listOf("E1","E2","E3","E4","E5","E6","DOOM2","NRFTL","PLUTONIA","TNT","RUST"),
            Campaign.chapters.map { it.id })
    }
    @Test fun twentyOneBranchesAllHosted() {
        assertEquals(21, Campaign.secretBranches.size)
        val chapterIds = Campaign.chapters.map { it.id }.toSet()
        assertTrue(Campaign.secretBranches.all { it.hostChapter in chapterIds })
        assertEquals(1, Campaign.secretBranches.count { it.nestedIn != null })
        assertEquals("Bad Dream", Campaign.secretBranches.single { it.nestedIn != null }.masterLevel)
    }
    @Test fun modeDefaults() {
        assertTrue(CampaignSettings(CampaignMode.CONTINUOUS).hellEscalates)
        assertFalse(CampaignSettings(CampaignMode.CLASSIC).hellEscalates)
        assertFalse(CampaignMode.POWER_FANTASY.directorEnabled)
        assertTrue(CampaignMode.POWER_FANTASY.carryover)
    }
    @Test fun directorBudgetMath() {
        assertEquals(0, DirectorBudget.compute(PlayerPowerScore(100), MapBaselineThreat(100)).points)
        assertEquals(0, DirectorBudget.compute(PlayerPowerScore(50), MapBaselineThreat(100)).points)
        assertEquals(150, DirectorBudget.compute(PlayerPowerScore(250), MapBaselineThreat(100)).points)
    }
    @Test fun registryRejectsDuplicates() {
        val r = Registry<ThingDefinition, ThingId> { it.id }
        val def = ThingDefinition(ThingId(1), "X", 10, 8, 20, setOf(CombatRole.FODDER))
        r.register(def)
        assertThrows(IllegalArgumentException::class.java) { r.register(def) }
    }
}
