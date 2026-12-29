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

    /** Slots holding at least one owned weapon, ascending. */
    fun ownedSlots(ownedWeapons: Set<String>): List<Int> =
        SLOT_WEAPONS.entries
            .filter { (_, weapons) -> weapons.any { it in ownedWeapons } }
            .map { it.key }
            .sorted()

    /**
     * Next owned slot after [currentSlot], wrapping to the first
     * owned slot. Returns [currentSlot] when nothing is owned (the
     * caller then requests no switch). A current slot that is not
     * owned (0 = none yet) advances to the next owned slot above it.
     * When the only owned slot is the current one this returns it
     * again — a same-slot request, which the simulator reads as a
     * press edge and toggles fist/chainsaw or shotgun/super.
     */
    fun nextSlot(ownedSlots: Collection<Int>, currentSlot: Int): Int {
        val owned = ownedSlots.distinct().sorted()
        if (owned.isEmpty()) return currentSlot
        return owned.firstOrNull { it > currentSlot } ?: owned.first()
    }

    /**
     * Next owned WEAPON after [currentWeapon] in cycle order,
     * wrapping; null when nothing owned is in the table. Unlike
     * [nextSlot] this stops on both members of a same-slot pair, so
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
