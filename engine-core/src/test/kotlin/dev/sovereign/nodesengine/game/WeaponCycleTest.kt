package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * R72 device bug: the touch WEAPON chip derived the next slot from
 * InputState.weaponSlot, which ticCmd() resets to 0 every tic, so
 * every tap requested slot 1 (fist) and the button looked dead.
 * WeaponCycle is the pure owned-slot/weapon cycle the chip now uses
 * through EngineHost.nextWeaponSlotRequest().
 */
class WeaponCycleTest {

    @Test
    fun `nextSlot advances through owned slots and wraps`() {
        val owned = listOf(1, 2, 3)
        assertEquals(2, WeaponCycle.nextSlot(owned, 1))
        assertEquals(3, WeaponCycle.nextSlot(owned, 2))
        assertEquals(1, WeaponCycle.nextSlot(owned, 3), "wraps to first owned")
    }

    @Test
    fun `nextSlot never requests an unowned slot`() {
        // Pistol + chaingun only: no dead taps on 3/5/6/7.
        val owned = listOf(2, 4)
        assertEquals(4, WeaponCycle.nextSlot(owned, 2))
        assertEquals(2, WeaponCycle.nextSlot(owned, 4))
        // Current slot unowned (e.g. 0 = none yet) still advances.
        assertEquals(2, WeaponCycle.nextSlot(owned, 0))
        assertEquals(4, WeaponCycle.nextSlot(owned, 3))
    }

    @Test
    fun `nextSlot with one owned slot requests it again for same-slot toggle`() {
        // Shotgun+super only: same-slot request is the press edge the
        // simulator toggles within the slot on.
        assertEquals(3, WeaponCycle.nextSlot(listOf(3), 3))
        assertEquals(1, WeaponCycle.nextSlot(listOf(1), 1))
    }

    @Test
    fun `nextSlot with nothing owned requests no switch`() {
        assertEquals(0, WeaponCycle.nextSlot(emptyList(), 0))
        assertEquals(2, WeaponCycle.nextSlot(emptyList(), 2))
    }

    @Test
    fun `ownedSlots derives from owned weapons`() {
        assertEquals(
            listOf(1, 2),
            WeaponCycle.ownedSlots(setOf("fist", "pistol")),
        )
        assertEquals(
            listOf(1, 3, 7),
            WeaponCycle.ownedSlots(
                setOf("chainsaw", "shotgun", "super-shotgun", "bfg9000")),
        )
        assertEquals(emptyList<Int>(), WeaponCycle.ownedSlots(emptySet()))
        assertEquals(
            listOf(8, 9),
            WeaponCycle.ownedSlots(setOf("flamethrower", "calamity-blade")),
        )
    }

    @Test
    fun `nextWeapon stops on both members of same-slot pairs`() {
        val owned = setOf("fist", "chainsaw", "pistol", "shotgun", "super-shotgun")
        assertEquals("chainsaw", WeaponCycle.nextWeapon(owned, "fist"))
        assertEquals("pistol", WeaponCycle.nextWeapon(owned, "chainsaw"))
        assertEquals("shotgun", WeaponCycle.nextWeapon(owned, "pistol"))
        assertEquals("super-shotgun", WeaponCycle.nextWeapon(owned, "shotgun"))
        assertEquals("fist", WeaponCycle.nextWeapon(owned, "super-shotgun"),
            "wraps past unowned chaingun/rocket/plasma/bfg")
        // The slot requested for the super is 3 again: same-slot edge.
        assertEquals(3, WeaponCycle.slotOf("super-shotgun"))
        assertEquals(1, WeaponCycle.slotOf("chainsaw"))
    }

    @Test
    fun `nextWeapon skips unowned and handles unknown current`() {
        val owned = setOf("fist", "pistol")
        assertEquals("pistol", WeaponCycle.nextWeapon(owned, "fist"))
        assertEquals("fist", WeaponCycle.nextWeapon(owned, "pistol"))
        assertEquals("fist", WeaponCycle.nextWeapon(owned, "bfg9000"),
            "current not owned: start at first owned")
        assertNull(WeaponCycle.nextWeapon(emptySet(), "pistol"))
    }

    @Test
    fun `slotOf matches documented assignments`() {
        assertEquals(1, WeaponCycle.slotOf("fist"))
        assertEquals(2, WeaponCycle.slotOf("pistol"))
        assertEquals(3, WeaponCycle.slotOf("shotgun"))
        assertEquals(4, WeaponCycle.slotOf("chaingun"))
        assertEquals(5, WeaponCycle.slotOf("rocket-launcher"))
        assertEquals(6, WeaponCycle.slotOf("plasma-rifle"))
        assertEquals(7, WeaponCycle.slotOf("bfg9000"))
        assertEquals(8, WeaponCycle.slotOf("flamethrower"))
        assertEquals(9, WeaponCycle.slotOf("calamity-blade"))
        assertEquals(0, WeaponCycle.slotOf("unknown-weapon"))
        // Hud reads the same table.
        assertEquals(3, Hud.weaponSlotOf("super-shotgun"))
    }
}
