package dev.sovereign.nodesengine.core

/**
 * Boom generalized linedef decoding (M7) as registry data.
 *
 * Clean-room source log: docs/clean-room/SOURCE-LOG.md. Ranges and
 * bitfields are the documented generalized linedef specification
 * (DoomWiki "Linedef type", detailed generalized specification,
 * based on the Boom reference document boomref.txt): crushers
 * 0x2F80+128, stairs 0x3000+1024, lifts 0x3400+1024, locked doors
 * 0x3800+1024, doors 0x3C00+1024, ceilings 0x4000+8192, floors
 * 0x6000+8192. Trigger field order W1/WR/S1/SR/G1/GR/P1/PR; speeds
 * and delays per documented tables. No Boom/PrBoom/GZDoom source was
 * consulted; the decode below is original code over documented bits.
 */
object BoomGeneralized {
    const val CRUSHER_BASE = 0x2F80
    const val STAIRS_BASE = 0x3000
    const val LIFT_BASE = 0x3400
    const val LOCKED_BASE = 0x3800
    const val DOOR_BASE = 0x3C00
    const val CEILING_BASE = 0x4000
    const val FLOOR_BASE = 0x6000

    fun isGeneralized(special: Int): Boolean = special in CRUSHER_BASE..0x7FFF

    private fun triggerOf(bits: Int): Pair<SpecialTrigger, Boolean> = when (bits and 0x7) {
        0 -> SpecialTrigger.WALK to false
        1 -> SpecialTrigger.WALK to true
        2 -> SpecialTrigger.USE to false
        3 -> SpecialTrigger.USE to true
        4 -> SpecialTrigger.SHOOT to false
        5 -> SpecialTrigger.SHOOT to true
        6 -> SpecialTrigger.PUSH to false
        else -> SpecialTrigger.PUSH to true
    }

    /** Floor/ceiling/lift speed field: 1/2/4/8 units per tic. */
    private fun moverSpeed(bits: Int): Int = (1 shl ((bits shr 3) and 0x3)) shl 16
    /** Door speed field: 2/4/8/16 units per tic. */
    private fun doorSpeed(bits: Int): Int = (2 shl ((bits shr 3) and 0x3)) shl 16
    /** Stairs speed field: 0.25/0.5/2/4 units per tic (raw). */
    private fun stairsSpeed(bits: Int): Int =
        intArrayOf(1 shl 14, 1 shl 15, 2 shl 16, 4 shl 16)[(bits shr 3) and 0x3]

    /**
     * Decode a generalized special number into a [LinedefSpecial], or
     * null when [special] is outside the generalized range. Push
     * (P1/PR) triggers target the sector behind the line like manual
     * doors; all other triggers are tagged.
     */
    fun decode(special: Int): LinedefSpecial? {
        if (!isGeneralized(special)) return null
        return when {
            special >= FLOOR_BASE -> floorCeiling(special, special - FLOOR_BASE, ceiling = false)
            special >= CEILING_BASE -> floorCeiling(special, special - CEILING_BASE, ceiling = true)
            special >= DOOR_BASE -> door(special, special - DOOR_BASE, locked = false)
            special >= LOCKED_BASE -> door(special, special - LOCKED_BASE, locked = true)
            special >= LIFT_BASE -> lift(special, special - LIFT_BASE)
            special >= STAIRS_BASE -> stairs(special, special - STAIRS_BASE)
            else -> crusher(special, special - CRUSHER_BASE)
        }
    }

    private fun floorCeiling(number: Int, bits: Int, ceiling: Boolean): LinedefSpecial {
        val (trigger, repeatable) = triggerOf(bits)
        val change = (bits shr 10) and 0x3
        val modelBit = bits and 0x20 != 0
        val directionUp = bits and 0x40 != 0
        val targetField = (bits shr 7) and 0x7
        // Documented targets: floor HnF/LnF/NnF/LnC/C/sT/24/32,
        // ceiling HnC/LnC/NnC/HnF/F/sT/24/32.
        val (target, amount) = if (!ceiling) when (targetField) {
            0 -> MoveTarget.HIGHEST_NEIGHBOR_FLOOR to 0
            1 -> MoveTarget.LOWEST_NEIGHBOR_FLOOR to 0
            2 -> MoveTarget.NEXT_HIGHER_FLOOR to 0
            3 -> MoveTarget.LOWEST_NEIGHBOR_CEILING to 0
            4 -> MoveTarget.LOWEST_NEIGHBOR_CEILING to 0 // C = own ceiling, approx via LnC fallback in sim
            5 -> MoveTarget.SHORTEST_LOWER_TEXTURE to 0
            6 -> MoveTarget.FLOOR_PLUS to if (directionUp) 24 else -24
            else -> MoveTarget.FLOOR_PLUS to if (directionUp) 32 else -32
        } else when (targetField) {
            0 -> MoveTarget.HIGHEST_NEIGHBOR_CEILING to 0
            1 -> MoveTarget.LOWEST_NEIGHBOR_CEILING to 0
            2 -> MoveTarget.NEXT_HIGHER_FLOOR to 0 // NnC approximated in sim
            3 -> MoveTarget.HIGHEST_NEIGHBOR_FLOOR to 0
            4 -> MoveTarget.LOWEST_NEIGHBOR_FLOOR to 0 // F = own floor, sim-adjusted
            5 -> MoveTarget.SHORTEST_LOWER_TEXTURE to 0
            6 -> MoveTarget.CEILING_MINUS to if (directionUp) -24 else 24
            else -> MoveTarget.CEILING_MINUS to if (directionUp) -32 else 32
        }
        return LinedefSpecial(
            number = number,
            name = if (ceiling) "generalized ceiling" else "generalized floor",
            trigger = trigger,
            kind = if (ceiling) SpecialKind.CEILING_MOVE else SpecialKind.FLOOR_MOVE,
            repeatable = repeatable,
            speedRaw = moverSpeed(bits),
            waitTics = -1,
            target = target,
            amount = amount,
            tagged = trigger != SpecialTrigger.PUSH,
            boom = BoomParams(
                monsterActivate = change == 0 && modelBit,
                crush = bits and 0x1000 != 0,
                changeMode = change,
                numericModel = change != 0 && modelBit,
                instantIfOpposite = true,
                directionUp = directionUp,
                // Encode exact own-ceiling/own-floor targets for the sim.
                staticKind = when {
                    !ceiling && targetField == 4 -> "floorToOwnCeiling"
                    ceiling && targetField == 4 -> "ceilingToOwnFloor"
                    ceiling && targetField == 2 -> "ceilingNextNeighbor"
                    !ceiling && targetField == 2 && !directionUp -> "floorNextLower"
                    else -> ""
                },
            ),
        )
    }

    private fun door(number: Int, bits: Int, locked: Boolean): LinedefSpecial {
        val (trigger, repeatable) = triggerOf(bits)
        val kind: Int
        val wait: Int
        val lockKind: Int
        val monster: Boolean
        val skullEquals: Boolean
        if (locked) {
            // kind odc/o, delay constant 150 tics, lock field, sk=ck bit.
            kind = if (bits and 0x20 != 0) 1 else 0
            wait = 150
            lockKind = (bits shr 6) and 0x7
            skullEquals = bits and 0x200 != 0
            monster = false
        } else {
            kind = (bits shr 5) and 0x3
            wait = intArrayOf(35, 150, 300, 1050)[(bits shr 8) and 0x3]
            lockKind = -1
            skullEquals = true
            monster = bits and 0x80 != 0
        }
        return LinedefSpecial(
            number = number,
            name = if (locked) "generalized locked door" else "generalized door",
            trigger = trigger,
            kind = SpecialKind.DOOR,
            repeatable = repeatable,
            speedRaw = doorSpeed(bits),
            waitTics = wait,
            tagged = trigger != SpecialTrigger.PUSH,
            boom = BoomParams(
                monsterActivate = monster,
                doorKind = kind,
                lockKind = lockKind,
                skullEqualsCard = skullEquals,
            ),
        )
    }

    private fun lift(number: Int, bits: Int): LinedefSpecial {
        val (trigger, repeatable) = triggerOf(bits)
        val delay = intArrayOf(35, 105, 165, 350)[(bits shr 6) and 0x3]
        val targetField = (bits shr 8) and 0x3
        // Targets: LnF / NnF(next lowest) / LnC / perpetual LnF<->HnF.
        return LinedefSpecial(
            number = number,
            name = "generalized lift",
            trigger = trigger,
            kind = SpecialKind.LIFT,
            repeatable = repeatable,
            speedRaw = moverSpeed(bits),
            waitTics = delay,
            target = when (targetField) {
                0 -> MoveTarget.LOWEST_NEIGHBOR_FLOOR
                1 -> MoveTarget.NEXT_HIGHER_FLOOR
                2 -> MoveTarget.LOWEST_NEIGHBOR_CEILING
                else -> MoveTarget.LOWEST_NEIGHBOR_FLOOR
            },
            tagged = trigger != SpecialTrigger.PUSH,
            boom = BoomParams(
                monsterActivate = bits and 0x20 != 0,
                staticKind = when (targetField) {
                    1 -> "liftNextLower"
                    2 -> "liftToCeiling"
                    3 -> "liftPerpetual"
                    else -> ""
                },
            ),
        )
    }

    private fun stairs(number: Int, bits: Int): LinedefSpecial {
        val (trigger, repeatable) = triggerOf(bits)
        val step = intArrayOf(4, 8, 16, 24)[(bits shr 6) and 0x3]
        val up = bits and 0x100 != 0
        return LinedefSpecial(
            number = number,
            name = "generalized stairs",
            trigger = trigger,
            kind = SpecialKind.STAIRS,
            repeatable = repeatable,
            speedRaw = stairsSpeed(bits),
            waitTics = -1,
            amount = if (up) step else -step,
            tagged = trigger != SpecialTrigger.PUSH,
            boom = BoomParams(
                monsterActivate = bits and 0x20 != 0,
                directionUp = up,
                ignoreTexture = bits and 0x200 != 0,
            ),
        )
    }

    private fun crusher(number: Int, bits: Int): LinedefSpecial {
        val (trigger, repeatable) = triggerOf(bits)
        return LinedefSpecial(
            number = number,
            name = "generalized crusher",
            trigger = trigger,
            kind = SpecialKind.CRUSHER,
            repeatable = repeatable,
            // Documented crusher speeds 1/2/4/8 (units/sec in the spec
            // text; mapped to our mover units/tic scale, labeled).
            speedRaw = moverSpeed(bits),
            waitTics = 0,
            tagged = trigger != SpecialTrigger.PUSH,
            boom = BoomParams(
                monsterActivate = bits and 0x20 != 0,
                silent = bits and 0x40 != 0,
                crush = true,
            ),
        )
    }
}
