package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/**
 * R72 device bug: the touch WEAPON chip derived the next slot from
 * InputState.weaponSlot, which ticCmd() resets to 0 every tic, so
 * every tap requested slot 1 (fist) and the button looked dead.
 * WeaponCycle is the pure owned-weapon cycle; WeaponChip is the
 * host call-site state EngineHost.nextWeaponSlotRequest() delegates
 * to (R74: extracted so the wiring itself is pinned here, not just
 * the table).
 */
class WeaponCycleTest {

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

    // ---- WeaponChip: the host call site (R74 reviewer medium) ----

    @Test
    fun `chip taps cycle owned slots with same-slot shotgun super and wrap`() {
        val chip = WeaponChip()
        // No snapshot yet (title screen): request nothing.
        assertEquals(0, chip.requestSlot())
        chip.publish(
            setOf("fist", "pistol", "shotgun", "super-shotgun"),
            currentWeapon = "pistol", tic = 5,
        )
        // Rapid taps inside one tic advance from the pending target:
        // shotgun, super (same slot 3 again = toggle edge), fist,
        // pistol, then wrap to shotgun. Unowned 4/5/6/7 never asked.
        assertEquals(
            listOf(3, 3, 1, 2, 3),
            List(5) { chip.requestSlot() },
        )
    }

    @Test
    fun `chip follows simulator truth once a newer tic is published`() {
        val chip = WeaponChip()
        val owned = setOf("fist", "pistol", "shotgun", "super-shotgun")
        chip.publish(owned, currentWeapon = "pistol", tic = 5)
        assertEquals(3, chip.requestSlot(), "aims at shotgun")
        // Sim applied it and a tic ran: next is the super, same slot.
        chip.publish(owned, currentWeapon = "shotgun", tic = 6)
        assertEquals(3, chip.requestSlot(), "shotgun -> super same-slot edge")
        // Keyboard switch to fist meanwhile: chip must not fight it.
        chip.publish(owned, currentWeapon = "fist", tic = 7)
        assertEquals(2, chip.requestSlot(), "fist -> pistol, pending forgotten")
        // Pending target picked up / lost: owned set shrinks so the
        // pending weapon is gone; fall back to simulator current.
        chip.publish(setOf("fist", "pistol"), currentWeapon = "pistol", tic = 7)
        assertEquals(1, chip.requestSlot())
    }

    @Test
    fun `chip with nothing owned or cleared requests no switch`() {
        val chip = WeaponChip()
        chip.publish(emptySet(), currentWeapon = "pistol", tic = 1)
        assertEquals(0, chip.requestSlot())
        chip.publish(setOf("fist", "pistol"), currentWeapon = "pistol", tic = 2)
        assertEquals(1, chip.requestSlot())
        chip.clear()
        assertEquals(0, chip.requestSlot(), "no live sim: no request")
        // New sim, tic counter restarted at the same value the
        // stale pending used: must advance from current, not from
        // the dead sim's pending target.
        chip.publish(setOf("fist", "pistol"), currentWeapon = "pistol", tic = 2)
        assertEquals(1, chip.requestSlot(), "pending does not survive clear")
    }

    @Test
    fun `chip snapshot is isolated from live owned set mutation`() {
        // R74 low: the UI thread must never iterate the simulator's
        // live mutable ownedWeapons. Publish copies; mutating the
        // source afterwards (a pickup on the sim thread) must not
        // change what taps cycle through until the next publish.
        val chip = WeaponChip()
        val live = mutableSetOf("fist", "pistol")
        chip.publish(live, currentWeapon = "pistol", tic = 3)
        live += "bfg9000"
        live -= "fist"
        assertEquals(1, chip.requestSlot(), "snapshot still fist/pistol")
        assertEquals(2, chip.requestSlot())
        chip.publish(live, currentWeapon = "pistol", tic = 4)
        assertEquals(7, chip.requestSlot(), "next publish sees the pickup")
    }

    @Test
    fun `chip concurrent publish and taps never tear or request unowned`() {
        val chip = WeaponChip()
        val owned = setOf("fist", "pistol", "shotgun", "super-shotgun")
        chip.publish(owned, currentWeapon = "pistol", tic = 0)
        val results = ConcurrentLinkedQueue<Int>()
        val publisher = thread {
            for (tic in 1..2_000) {
                chip.publish(owned, currentWeapon = "pistol", tic = tic)
            }
        }
        val tappers = List(4) {
            thread { repeat(2_000) { results += chip.requestSlot() } }
        }
        publisher.join(); tappers.forEach { it.join() }
        assertEquals(8_000, results.size)
        assertTrue(results.all { it in setOf(1, 2, 3) },
            "every request an owned slot, none torn: ${results.toSet()}")
    }
}
