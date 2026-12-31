package dev.sovereign.nodesengine.game

/**
 * Weapon slot table + owned-slot cycling (R72 device-bug fix).
 *
 * The touch WEAPON chip used to compute `(input.weaponSlot % 7) + 1`,
 * but InputState.ticCmd() resets weaponSlot to 0 every tic, so every
 * tap requested slot 1 (fist) and the button looked dead. The chip
 * now asks the host for the next OWNED weapon via this pure table:
 * unowned slots are never requested, so no tap is wasted, and the
 * cycle wraps. Same-slot pairs (fist/chainsaw, shotgun/super) are
 * distinct stops in the cycle; requesting the current slot again is
 * how the simulator's press-edge detection toggles within the slot
 * (the intervening tics carry slot 0, so each request is a fresh
 * edge). Slot assignments are the documented ones; 8/9 are the ID24
 * weapons. This table is the single source Hud reads too.
 */
object WeaponCycle {
    /** Slot -> weapons in cycle order (documented assignments). */
    val SLOT_WEAPONS: Map<Int, List<String>> = mapOf(
        1 to listOf("fist", "chainsaw"),
        2 to listOf("pistol"),
        3 to listOf("shotgun", "super-shotgun"),
        4 to listOf("chaingun"),
        5 to listOf("rocket-launcher"),
        6 to listOf("plasma-rifle", "plasma-gun"),
        7 to listOf("bfg9000"),
        // ID24 weapons (M9).
        8 to listOf("flamethrower"),
        9 to listOf("calamity-blade"),
    )

    /** Every weapon in cycle order (slot ascending, table order). */
    val CYCLE_ORDER: List<String> =
        SLOT_WEAPONS.entries.sortedBy { it.key }.flatMap { it.value }

    fun weaponsInSlot(slot: Int): List<String> = SLOT_WEAPONS[slot].orEmpty()

    fun slotOf(weapon: String): Int =
        SLOT_WEAPONS.entries.firstOrNull { weapon in it.value }?.key ?: 0

    /**
     * Next owned WEAPON after [currentWeapon] in cycle order,
     * wrapping; null when nothing owned is in the table. This stops
     * on both members of a same-slot pair, so
     * repeated chip taps walk fist -> chainsaw -> pistol -> shotgun
     * -> super-shotgun -> ... and the host requests [slotOf] the
     * result (a same-slot request toggles within the slot in the
     * simulator). A current weapon outside the table starts the
     * cycle at the first owned weapon.
     */
    fun nextWeapon(ownedWeapons: Set<String>, currentWeapon: String): String? {
        val owned = CYCLE_ORDER.filter { it in ownedWeapons }
        if (owned.isEmpty()) return null
        val index = owned.indexOf(currentWeapon)
        if (index < 0) return owned.first()
        return owned[(index + 1) % owned.size]
    }
}

/**
 * Touch WEAPON chip state (host wiring, extracted from EngineHost
 * so the call site is JVM-testable). Threading: the sim/render
 * thread [publish]es an immutable snapshot (owned set copied there,
 * where the simulator's live mutable set is safe to iterate); the
 * UI thread only ever reads that snapshot in [requestSlot], so a
 * pickup mutating ownedWeapons mid-tap can never throw or tear.
 * Rapid taps inside one tic keep advancing from the pending target
 * (the sim has not applied it yet); once a newer tic is published
 * the simulator's current weapon is the truth again, so keyboard /
 * gamepad switches are never fought. 0 = no snapshot / nothing
 * owned, request no switch.
 */
class WeaponChip {
    private data class Snapshot(
        val owned: Set<String>, val current: String, val tic: Int,
    )

    @Volatile private var snapshot: Snapshot? = null
    private var pending: String? = null
    private var pendingTic: Int = -1

    /** Sim/render thread: publish the latest weapon state. */
    fun publish(ownedWeapons: Collection<String>, currentWeapon: String, tic: Int) {
        snapshot = Snapshot(ownedWeapons.toSet(), currentWeapon, tic)
    }

    /** No live sim (title / pack install): taps request nothing,
     *  and no pending target survives into the next sim (its tic
     *  counter restarts and could collide with the stale one). */
    @Synchronized
    fun clear() {
        snapshot = null
        pending = null
        pendingTic = -1
    }

    /** UI thread: slot to request next, 0 for no switch. */
    @Synchronized
    fun requestSlot(): Int {
        val snap = snapshot ?: return 0
        val pendingWeapon = pending
        val effectiveCurrent =
            if (pendingWeapon != null && snap.tic == pendingTic &&
                pendingWeapon in snap.owned
            ) pendingWeapon else snap.current
        val next = WeaponCycle.nextWeapon(snap.owned, effectiveCurrent)
            ?: return 0
        pending = next
        pendingTic = snap.tic
        return WeaponCycle.slotOf(next)
    }
}
