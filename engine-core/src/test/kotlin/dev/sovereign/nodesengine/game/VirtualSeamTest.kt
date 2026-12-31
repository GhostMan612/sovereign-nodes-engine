package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.MapBaselineThreat
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class VirtualSeamTest {
    private val armed = PlayerCarryover(
        health = 140, armor = 80, armorType = 1, backpack = true,
        ammo = mapOf(AmmoType.BULLETS to 200, AmmoType.SHELLS to 40, AmmoType.CELLS to 90),
        weapons = setOf("fist", "pistol", "shotgun", "plasma"),
        currentWeapon = "shotgun",
    )

    @Test
    fun `within-chapter seam carries fully, no toll, director priced`() {
        val seam = VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS, chapterBoundary = false)
        val cp = seam.begin(armed, "hash-e1m1", MapBaselineThreat(20))
        assertFalse(cp.tollApplied)
        assertEquals(armed, cp.carryover)
        assertTrue(cp.directorBudget.points > 0, "carried arsenal must price a director budget")
        assertEquals(SeamPhase.CHAMBER, seam.phase)
    }

    @Test
    fun `chapter seam tolls exactly once and ride gates entry`() {
        val seam = VirtualSeamTransit("E1M8", "E2M1", CampaignMode.CONTINUOUS, chapterBoundary = true, rideTics = 3)
        val cp = seam.begin(armed, "hash", MapBaselineThreat(20))
        assertTrue(cp.tollApplied)
        assertEquals(100, cp.carryover.ammo[AmmoType.BULLETS]) // 1/2
        assertEquals(30, cp.carryover.ammo[AmmoType.CELLS])    // 1/3
        assertThrows(IllegalStateException::class.java) { seam.enterNext() }
        repeat(3) { seam.tickRide() }
        assertEquals(SeamPhase.READY, seam.phase)
        assertEquals(1.0, seam.streamProgress)
        assertEquals(cp, seam.enterNext())
        assertEquals(SeamPhase.ENTERED, seam.phase)
    }

    @Test
    fun `classic seam has no director budget and pistol-starts chapters`() {
        val seam = VirtualSeamTransit("E1M8", "E2M1", CampaignMode.CLASSIC, chapterBoundary = true)
        val cp = seam.begin(armed, "hash", MapBaselineThreat(0))
        assertEquals(0, cp.directorBudget.points)
        assertEquals(PlayerCarryover.PISTOL_START, cp.carryover)
    }
}
