package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.*

/**
 * Vanilla + ID24 thing/weapon definitions as data, registered through the
 * same API Sovereign content uses. Stats are documented gameplay values
 * (DoomWiki monster/weapon tables); see docs/clean-room/SOURCE-LOG.md.
 * M0 seeds a representative subset; full tables land with playsim (M3),
 * script-generated and verified, never hand-typed wholesale.
 */
object VanillaContent {
    fun registerInto(r: EngineRegistries) {
        // Doom I roster (documented editor numbers / hit points)
        r.things.register(ThingDefinition(ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER, CombatRole.GUNNER), directorCost = 10))
        r.things.register(ThingDefinition(ThingId(9), "Shotgun Guy", 30, 8, 20, setOf(CombatRole.FODDER, CombatRole.GUNNER), directorCost = 15))
        r.things.register(ThingDefinition(ThingId(3001), "Imp", 60, 8, 20, setOf(CombatRole.SKIRMISHER), directorCost = 25))
        r.things.register(ThingDefinition(ThingId(3002), "Demon", 150, 10, 30, setOf(CombatRole.RUSHER), directorCost = 40))
        r.things.register(ThingDefinition(ThingId(3006), "Lost Soul", 100, 8, 16, setOf(CombatRole.RUSHER), directorCost = 30))
        r.things.register(ThingDefinition(ThingId(3005), "Cacodemon", 400, 8, 31, setOf(CombatRole.SKIRMISHER, CombatRole.TANK), directorCost = 90))
        r.things.register(ThingDefinition(ThingId(3003), "Baron of Hell", 1000, 8, 24, setOf(CombatRole.TANK, CombatRole.BOSS), directorCost = 200))
        // Doom II additions (director from Doom II chapter, index 6)
        r.things.register(ThingDefinition(ThingId(65), "Chaingunner", 70, 8, 20, setOf(CombatRole.GUNNER), directorCost = 45, directorFromChapter = 6))
        r.things.register(ThingDefinition(ThingId(64), "Arch-vile", 700, 15, 20, setOf(CombatRole.SUMMONER, CombatRole.TANK), directorCost = 220, directorFromChapter = 6))
        r.things.register(ThingDefinition(ThingId(66), "Revenant", 300, 10, 20, setOf(CombatRole.SKIRMISHER), directorCost = 80, directorFromChapter = 6))
        // ID24 / Legacy of Rust roster (documented editor numbers 3007-3014;
        // canonical in Rust chapter index 10, Hell Escalates pools earlier)
        r.things.register(ThingDefinition(ThingId(3007), "Ghoul", 50, 10, 16, setOf(CombatRole.SKIRMISHER), directorCost = 35, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3008), "Banshee", 100, 10, 20, setOf(CombatRole.AREA_DENIAL, CombatRole.RUSHER), directorCost = 40, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3009), "Mindweaver", 500, 8, 40, setOf(CombatRole.ARTILLERY, CombatRole.TANK), directorCost = 150, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3010), "Shocktrooper", 100, 8, 20, setOf(CombatRole.GUNNER), directorCost = 55, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3011), "Vassago", 1000, 8, 32, setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS), directorCost = 240, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3012), "Tyrant", 1000, 8, 32, setOf(CombatRole.TANK, CombatRole.BOSS), directorCost = 240, directorFromChapter = 10))

        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3))
        r.weapons.register(WeaponDefinition(WeaponId("super-shotgun"), "Super Shotgun", 3))
        r.weapons.register(WeaponDefinition(WeaponId("chaingun"), "Chaingun", 4))
        r.weapons.register(WeaponDefinition(WeaponId("rocket-launcher"), "Rocket Launcher", 5))
        r.weapons.register(WeaponDefinition(WeaponId("plasma-gun"), "Plasma Gun", 6))
        r.weapons.register(WeaponDefinition(WeaponId("bfg9000"), "BFG9000", 7))
        r.weapons.register(WeaponDefinition(WeaponId("chainsaw"), "Chainsaw", 1))
        // Legacy of Rust weapons; NG+ carry-back decided 14 Dec 2026.
        r.weapons.register(WeaponDefinition(WeaponId("flamethrower"), "Flamethrower", 6))
        r.weapons.register(WeaponDefinition(WeaponId("calamity-blade"), "Calamity Blade", 1))

        registerLineSpecials(r)
    }

    /**
     * Vanilla linedef specials 1-137 as registry data (M2-4). Numbers,
     * triggers (W/S/D/G + once/repeatable), and described effects follow
     * the documented linedef-type tables (DoomWiki / Unofficial Doom
     * Specs). Speeds: door 2 u/tic, blaze door 4, lift 4, floor 1
     * (fast 4) — documented approximations, see source log. Reserved
     * Sovereign/ID24 ranges are untouched.
     */
    private fun registerLineSpecials(r: EngineRegistries) {
        val door = 2 shl 16; val blaze = 4 shl 16
        val lift = 4 shl 16; val floor = 1 shl 16; val fastFloor = 4 shl 16
        fun reg(
            number: Int, name: String, trigger: SpecialTrigger, kind: SpecialKind,
            repeatable: Boolean, speedRaw: Int = door, waitTics: Int = -1,
            target: MoveTarget = MoveTarget.LOWEST_NEIGHBOR_FLOOR,
            amount: Int = 0, tagged: Boolean = true,
            key: KeyColor? = null, monstersOnly: Boolean = false,
        ) = r.linedefSpecials.register(
            LinedefSpecial(number, name, false, trigger, kind, repeatable, key,
                speedRaw, waitTics, target, amount, tagged, monstersOnly)
        )
        val use = SpecialTrigger.USE; val walk = SpecialTrigger.WALK; val shoot = SpecialTrigger.SHOOT
        // Manual doors (sector behind the line).
        reg(1, "DR door open wait close", use, SpecialKind.DOOR, true, door, 150, tagged = false)
        reg(26, "DR blue door", use, SpecialKind.DOOR, true, door, 150, tagged = false, key = KeyColor.BLUE)
        reg(27, "DR yellow door", use, SpecialKind.DOOR, true, door, 150, tagged = false, key = KeyColor.YELLOW)
        reg(28, "DR red door", use, SpecialKind.DOOR, true, door, 150, tagged = false, key = KeyColor.RED)
        reg(31, "D1 door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false)
        reg(32, "D1 blue door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false, key = KeyColor.BLUE)
        reg(33, "D1 red door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false, key = KeyColor.RED)
        reg(34, "D1 yellow door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false, key = KeyColor.YELLOW)
        reg(46, "GR door open stay", shoot, SpecialKind.DOOR, true, door, -1, tagged = false)
        reg(117, "DR blaze door open wait close", use, SpecialKind.DOOR, true, blaze, 150, tagged = false)
        reg(118, "D1 blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, tagged = false)
        // Tagged doors.
        for ((n, trig, rep, wait) in listOf(
            DoorSpec(2, walk, false, -1), DoorSpec(3, walk, false, -2),
            DoorSpec(4, walk, false, 150), DoorSpec(16, walk, false, -2),
            DoorSpec(29, use, false, 150), DoorSpec(42, use, true, -2),
            DoorSpec(50, use, false, -2), DoorSpec(61, use, true, -1),
            DoorSpec(63, use, true, 150), DoorSpec(75, walk, true, -2),
            DoorSpec(76, walk, true, -2), DoorSpec(86, walk, true, -1),
            DoorSpec(90, walk, true, 150), DoorSpec(103, use, false, -1),
        )) {
            // wait -2 encodes close-stay: ceiling to floor, no return.
            if (wait == -2) reg(n, "door close stay", trig, SpecialKind.CEILING_MOVE, rep, door, -1,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR)
            else reg(n, "door", trig, SpecialKind.DOOR, rep, door, wait)
        }
        for ((n, trig, rep, wait) in listOf(
            DoorSpec(105, walk, true, 150), DoorSpec(106, walk, true, -1),
            DoorSpec(108, walk, false, 150), DoorSpec(109, walk, false, -1),
            DoorSpec(111, use, false, 150), DoorSpec(112, use, false, -1),
            DoorSpec(114, use, true, 150), DoorSpec(115, use, true, -1),
        )) reg(n, "blaze door", trig, SpecialKind.DOOR, rep, blaze, wait)
        for ((n, trig, rep) in listOf(
            DoorSpec(107, walk, true, -2), DoorSpec(110, walk, false, -2),
            DoorSpec(113, use, false, -2), DoorSpec(116, use, true, -2),
        )) reg(n, "blaze door close stay", trig, SpecialKind.CEILING_MOVE, rep, blaze, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        // Key doors, tagged, blaze variants.
        reg(99, "SR blue blaze door open stay", use, SpecialKind.DOOR, true, blaze, -1, key = KeyColor.BLUE)
        reg(133, "S1 blue blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, key = KeyColor.BLUE)
        reg(134, "SR red blaze door open stay", use, SpecialKind.DOOR, true, blaze, -1, key = KeyColor.RED)
        reg(135, "S1 red blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, key = KeyColor.RED)
        reg(136, "SR yellow blaze door open stay", use, SpecialKind.DOOR, true, blaze, -1, key = KeyColor.YELLOW)
        reg(137, "S1 yellow blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, key = KeyColor.YELLOW)
        // Lifts.
        reg(10, "W1 lift", walk, SpecialKind.LIFT, false, lift, 105)
        reg(21, "S1 lift", use, SpecialKind.LIFT, false, lift, 105)
        reg(62, "SR lift", use, SpecialKind.LIFT, true, lift, 105)
        reg(88, "WR lift", walk, SpecialKind.LIFT, true, lift, 105)
        reg(120, "WR fast lift", walk, SpecialKind.LIFT, true, lift, 105)
        reg(121, "W1 fast lift", walk, SpecialKind.LIFT, false, lift, 105)
        reg(122, "S1 fast lift", use, SpecialKind.LIFT, false, lift, 105)
        reg(123, "SR fast lift", use, SpecialKind.LIFT, true, lift, 105)
        // Exits / teleports / scroll.
        reg(11, "S exit", use, SpecialKind.EXIT_NORMAL, false)
        reg(51, "S secret exit", use, SpecialKind.EXIT_SECRET, false)
        reg(52, "W exit", walk, SpecialKind.EXIT_NORMAL, false)
        reg(102, "S1 exit", use, SpecialKind.EXIT_NORMAL, false)
        reg(124, "W1 secret exit", walk, SpecialKind.EXIT_SECRET, false)
        reg(39, "W1 teleport", walk, SpecialKind.TELEPORT, false)
        reg(97, "WR teleport", walk, SpecialKind.TELEPORT, true)
        reg(125, "W1 teleport monsters only", walk, SpecialKind.TELEPORT, false, monstersOnly = true)
        reg(126, "WR teleport monsters only", walk, SpecialKind.TELEPORT, true, monstersOnly = true)
        reg(48, "scroll wall left", walk, SpecialKind.SCROLL, true)
        // Lights.
        reg(12, "W1 light max neighbor", walk, SpecialKind.LIGHT_SET, false, amount = -1)
        reg(13, "W1 light 255", walk, SpecialKind.LIGHT_SET, false, amount = 255)
        reg(17, "W1 light blink start", walk, SpecialKind.LIGHT_SET, false, amount = 128)
        reg(35, "W1 light 35", walk, SpecialKind.LIGHT_SET, false, amount = 35)
        reg(78, "SR light 35", use, SpecialKind.LIGHT_SET, true, amount = 35)
        reg(79, "WR light 35", walk, SpecialKind.LIGHT_SET, true, amount = 35)
        reg(80, "WR light max neighbor", walk, SpecialKind.LIGHT_SET, true, amount = -1)
        reg(81, "WR light 255", walk, SpecialKind.LIGHT_SET, true, amount = 255)
        reg(104, "W1 light min neighbor", walk, SpecialKind.LIGHT_SET, false, amount = -2)
        // Stairs.
        reg(7, "S1 stairs raise 8", use, SpecialKind.STAIRS, false, floor, amount = 8)
        reg(8, "W1 stairs raise 8", walk, SpecialKind.STAIRS, false, floor, amount = 8)
        reg(100, "W1 stairs raise 16 fast", walk, SpecialKind.STAIRS, false, fastFloor, amount = 16)
        reg(127, "S1 stairs raise 16 fast", use, SpecialKind.STAIRS, false, fastFloor, amount = 16)
        // Crushers.
        reg(6, "W1 crusher start fast", walk, SpecialKind.CRUSHER, false, blaze)
        reg(25, "W1 crusher start slow", walk, SpecialKind.CRUSHER, false, floor)
        reg(57, "W1 crusher stop", walk, SpecialKind.CRUSHER, false, floor, amount = -9998)
        reg(73, "WR crusher start slow", walk, SpecialKind.CRUSHER, true, floor)
        reg(74, "WR crusher stop", walk, SpecialKind.CRUSHER, true, floor, amount = -9998)
        reg(77, "WR crusher start fast", walk, SpecialKind.CRUSHER, true, blaze)
        // Floor movers: (number, trigger, repeatable, target, amount, speed)
        val floorMoves = listOf(
            FloorSpec(5, walk, false, MoveTarget.LOWEST_NEIGHBOR_CEILING, -8, floor),
            FloorSpec(14, use, false, MoveTarget.FLOOR_PLUS, 32, floor),
            FloorSpec(15, use, false, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(18, use, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(19, walk, false, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(20, use, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(22, walk, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(23, use, false, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(24, shoot, false, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(30, walk, false, MoveTarget.SHORTEST_LOWER_TEXTURE, 0, floor),
            FloorSpec(36, walk, false, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(37, walk, false, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(38, walk, false, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(45, use, true, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(47, shoot, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(53, walk, false, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(55, use, false, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(56, walk, false, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(58, walk, false, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(59, walk, false, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(60, use, true, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(64, use, true, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(65, use, true, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(66, use, true, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(67, use, true, MoveTarget.FLOOR_PLUS, 32, floor),
            FloorSpec(68, use, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(69, use, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(70, use, true, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(71, use, false, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(82, walk, true, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(83, walk, true, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(84, walk, true, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(87, walk, true, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(91, walk, true, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(92, walk, true, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(93, walk, true, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(94, walk, true, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(95, walk, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(96, walk, true, MoveTarget.SHORTEST_LOWER_TEXTURE, 0, floor),
            FloorSpec(98, walk, true, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(101, use, false, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(119, walk, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
            FloorSpec(128, walk, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
            FloorSpec(129, walk, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(130, walk, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(131, use, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
            FloorSpec(132, use, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
        )
        for (spec in floorMoves) {
            val perpetual = spec.number == 53 || spec.number == 87
            reg(spec.number, "floor move", spec.trigger, SpecialKind.FLOOR_MOVE,
                spec.repeatable, spec.speed, if (perpetual) 0 else -1, spec.target,
                if (perpetual) -9999 else spec.amount)
        }
        reg(54, "W1 floor stop", walk, SpecialKind.NONE, false)
        reg(89, "WR floor stop", walk, SpecialKind.NONE, true)
        reg(9, "S1 donut", use, SpecialKind.FLOOR_MOVE, false, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        // Ceiling movers.
        reg(40, "W1 ceiling raise to highest", walk, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.HIGHEST_NEIGHBOR_CEILING)
        reg(41, "S1 ceiling lower to floor", use, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        reg(43, "SR ceiling lower to floor", use, SpecialKind.CEILING_MOVE, true, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        reg(44, "W1 ceiling lower to 8 above floor", walk, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8)
        reg(49, "S1 ceiling lower to 8 above floor", use, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8)
        reg(72, "WR ceiling lower to 8 above floor", walk, SpecialKind.CEILING_MOVE, true, floor, -1,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8)
    }

    private data class DoorSpec(
        val number: Int, val trigger: SpecialTrigger,
        val repeatable: Boolean, val wait: Int,
    )

    private data class FloorSpec(
        val number: Int, val trigger: SpecialTrigger, val repeatable: Boolean,
        val target: MoveTarget, val amount: Int, val speed: Int,
    )
}
