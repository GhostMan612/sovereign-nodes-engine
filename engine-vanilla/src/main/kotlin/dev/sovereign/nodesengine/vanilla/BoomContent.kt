package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.*

/**
 * Boom extended linedef types 142-269 (+ MBF sky transfer 271/272,
 * labeled) and Doom II types 138-141 as registry data (M7).
 *
 * Clean-room source log: docs/clean-room/SOURCE-LOG.md. Type numbers,
 * triggers, and described effects follow the documented linedef type
 * table (DoomWiki "Linedef type", Boom extended section, based on the
 * Boom reference document). Speeds use the same documented
 * approximations as the vanilla table. Registration is inert data:
 * the simulator only activates Boom specials when profile+compat
 * gates pass, so VANILLA_STRICT is unaffected.
 */
object BoomContent {
    fun registerInto(r: EngineRegistries) {
        val door = 2 shl 16
        val floor = 1 shl 16
        val fast = 4 shl 16
        val use = SpecialTrigger.USE
        val walk = SpecialTrigger.WALK
        val shoot = SpecialTrigger.SHOOT

        fun reg(
            number: Int, name: String, trigger: SpecialTrigger, kind: SpecialKind,
            repeatable: Boolean, speedRaw: Int = floor, waitTics: Int = -1,
            target: MoveTarget = MoveTarget.LOWEST_NEIGHBOR_FLOOR,
            amount: Int = 0, boom: BoomParams = BoomParams(),
        ) {
            if (r.linedefSpecials[number] != null) return
            // Doom II / vanilla completion types stay vanilla-gated.
            val effectiveBoom = if (number < 142) boom.copy(boom = false) else boom
            r.linedefSpecials.register(
                LinedefSpecial(number, name, false, trigger, kind, repeatable, null,
                    speedRaw, waitTics, target, amount, true, false, effectiveBoom)
            )
        }
        fun floorMove(n: Int, name: String, t: SpecialTrigger, rep: Boolean,
                      target: MoveTarget, amount: Int = 0, speed: Int = floor,
                      boom: BoomParams = BoomParams()) =
            reg(n, name, t, SpecialKind.FLOOR_MOVE, rep, speed, -1, target, amount, boom)
        fun ceilMove(n: Int, name: String, t: SpecialTrigger, rep: Boolean,
                     target: MoveTarget, amount: Int = 0, speed: Int = floor,
                     boom: BoomParams = BoomParams()) =
            reg(n, name, t, SpecialKind.CEILING_MOVE, rep, speed, -1, target, amount, boom)
        fun light(n: Int, name: String, t: SpecialTrigger, rep: Boolean, amount: Int) =
            reg(n, name, t, SpecialKind.LIGHT_SET, rep, floor, -1,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR, amount)
        fun crusher(n: Int, name: String, t: SpecialTrigger, rep: Boolean,
                    speed: Int, silent: Boolean = false) =
            reg(n, name, t, SpecialKind.CRUSHER, rep, speed, 0,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
                BoomParams(silent = silent, crush = true))
        fun stopCrusher(n: Int, name: String, t: SpecialTrigger, rep: Boolean) =
            reg(n, name, t, SpecialKind.CRUSHER, rep, floor, -1,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR, -9998)
        fun teleport(n: Int, name: String, t: SpecialTrigger, rep: Boolean,
                     kind: SpecialKind = SpecialKind.TELEPORT,
                     boom: BoomParams = BoomParams()) =
            reg(n, name, t, kind, rep, floor, -1,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, boom)
        fun staticLine(n: Int, name: String, kind: SpecialKind, staticKind: String) =
            reg(n, name, walk, kind, true, floor, -1,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
                BoomParams(staticKind = staticKind))

        // Doom II types 138-141 (vanilla completion, labeled).
        light(138, "SR light 255", use, true, 255)
        light(139, "SR light 35", use, true, 35)
        floorMove(140, "S1 floor up 512", use, false, MoveTarget.FLOOR_PLUS, 512)
        crusher(141, "W1 crusher silent", walk, false, floor, silent = true)
        // Vanilla 49 was missing from the M2 table.
        crusher(49, "S1 crusher slow", use, false, floor)

        // Floors / lifts / donuts / texture change.
        floorMove(142, "W1 floor up 512", walk, false, MoveTarget.FLOOR_PLUS, 512)
        floorMove(143, "W1 lift up 24 change texture", walk, false,
            MoveTarget.FLOOR_PLUS, 24, boom = BoomParams(changeMode = 2))
        floorMove(144, "W1 lift up 24 remove type", walk, false,
            MoveTarget.FLOOR_PLUS, 24, boom = BoomParams(changeMode = 1))
        ceilMove(145, "W1 ceiling down to floor fast", walk, false,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, speed = fast,
            boom = BoomParams(staticKind = "ceilingToOwnFloor"))
        reg(146, "W1 donut raise", walk, SpecialKind.DONUT, false)
        floorMove(147, "WR floor up 512", walk, true, MoveTarget.FLOOR_PLUS, 512)
        floorMove(148, "WR lift up 24 change texture", walk, true,
            MoveTarget.FLOOR_PLUS, 24, boom = BoomParams(changeMode = 2))
        floorMove(149, "WR lift up 24 remove type", walk, true,
            MoveTarget.FLOOR_PLUS, 24, boom = BoomParams(changeMode = 1))
        crusher(150, "WR crusher silent", walk, true, floor, silent = true)
        ceilMove(151, "WR ceiling up to highest", walk, true,
            MoveTarget.HIGHEST_NEIGHBOR_CEILING)
        ceilMove(152, "WR ceiling down to floor fast", walk, true,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, speed = fast,
            boom = BoomParams(staticKind = "ceilingToOwnFloor"))
        reg(153, "W1 change floor texture/type trigger model", walk,
            SpecialKind.TEXTURE_CHANGE, false,
            boom = BoomParams(changeMode = 3, numericModel = false))
        reg(154, "WR change floor texture/type trigger model", walk,
            SpecialKind.TEXTURE_CHANGE, true,
            boom = BoomParams(changeMode = 3, numericModel = false))
        reg(155, "WR donut raise", walk, SpecialKind.DONUT, true)
        light(156, "WR light blink start", walk, true, -3)
        light(157, "WR light lowest neighbor", walk, true, -2)
        floorMove(158, "S1 floor up shortest lower texture", use, false,
            MoveTarget.SHORTEST_LOWER_TEXTURE)
        floorMove(159, "S1 floor to lowest adjacent", use, false,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        floorMove(160, "S1 floor up 24 change texture/type", use, false,
            MoveTarget.FLOOR_PLUS, 24, boom = BoomParams(changeMode = 3))
        floorMove(161, "S1 floor up 24", use, false, MoveTarget.FLOOR_PLUS, 24)
        reg(162, "S1 lift perpetual", use, SpecialKind.LIFT, false, fast, 105,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
            BoomParams(staticKind = "liftPerpetual"))
        reg(163, "S1 lift stop", use, SpecialKind.LIFT_STOP, false)
        crusher(164, "S1 crusher fast", use, false, fast)
        crusher(165, "S1 crusher silent", use, false, floor, silent = true)
        ceilMove(166, "S1 ceiling up to highest", use, false,
            MoveTarget.HIGHEST_NEIGHBOR_CEILING)
        ceilMove(167, "S1 ceiling down to 8 above floor", use, false,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8,
            boom = BoomParams(staticKind = "ceilingAboveOwnFloor"))
        stopCrusher(168, "S1 stop crusher", use, false)
        light(169, "S1 light highest neighbor", use, false, -1)
        light(170, "S1 light 35", use, false, 35)
        light(171, "S1 light 255", use, false, 255)
        light(172, "S1 light blink start", use, false, -3)
        light(173, "S1 light lowest neighbor", use, false, -2)
        teleport(174, "S1 teleport", use, false)
        reg(175, "S1 door close and open", use, SpecialKind.DOOR, false,
            door, 150, boom = BoomParams(doorKind = 2))
        floorMove(176, "SR floor up shortest lower texture", use, true,
            MoveTarget.SHORTEST_LOWER_TEXTURE)
        floorMove(177, "SR floor to lowest adjacent", use, true,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        floorMove(178, "SR floor up 512", use, true, MoveTarget.FLOOR_PLUS, 512)
        floorMove(179, "SR floor up 24 change texture/type", use, true,
            MoveTarget.FLOOR_PLUS, 24, boom = BoomParams(changeMode = 3))
        floorMove(180, "SR floor up 24", use, true, MoveTarget.FLOOR_PLUS, 24)
        reg(181, "SR lift perpetual", use, SpecialKind.LIFT, true, fast, 105,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
            BoomParams(staticKind = "liftPerpetual"))
        reg(182, "SR lift stop", use, SpecialKind.LIFT_STOP, true)
        crusher(183, "SR crusher fast", use, true, fast)
        crusher(184, "SR crusher", use, true, floor)
        crusher(185, "SR crusher silent", use, true, floor, silent = true)
        ceilMove(186, "SR ceiling up to highest", use, true,
            MoveTarget.HIGHEST_NEIGHBOR_CEILING)
        ceilMove(187, "SR ceiling down to 8 above floor", use, true,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8,
            boom = BoomParams(staticKind = "ceilingAboveOwnFloor"))
        stopCrusher(188, "SR stop crusher", use, true)
        reg(189, "S1 change floor texture/type trigger model", use,
            SpecialKind.TEXTURE_CHANGE, false,
            boom = BoomParams(changeMode = 3, numericModel = false))
        reg(190, "SR change floor texture/type trigger model", use,
            SpecialKind.TEXTURE_CHANGE, true,
            boom = BoomParams(changeMode = 3, numericModel = false))
        reg(191, "SR donut raise", use, SpecialKind.DONUT, true)
        light(192, "SR light highest neighbor", use, true, -1)
        light(193, "SR light blink start", use, true, -3)
        light(194, "SR light lowest neighbor", use, true, -2)
        teleport(195, "SR teleport", use, true)
        reg(196, "SR door close then open", use, SpecialKind.DOOR, true,
            door, 150, boom = BoomParams(doorKind = 2))
        reg(197, "G1 exit", shoot, SpecialKind.EXIT_NORMAL, false)
        reg(198, "G1 secret exit", shoot, SpecialKind.EXIT_SECRET, false)
        ceilMove(199, "W1 ceiling down to lowest ceiling", walk, false,
            MoveTarget.LOWEST_NEIGHBOR_CEILING)
        ceilMove(200, "W1 ceiling down to highest floor", walk, false,
            MoveTarget.HIGHEST_NEIGHBOR_FLOOR)
        ceilMove(201, "WR ceiling down to lowest ceiling", walk, true,
            MoveTarget.LOWEST_NEIGHBOR_CEILING)
        ceilMove(202, "WR ceiling down to highest floor", walk, true,
            MoveTarget.HIGHEST_NEIGHBOR_FLOOR)
        ceilMove(203, "S1 ceiling down to lowest ceiling", use, false,
            MoveTarget.LOWEST_NEIGHBOR_CEILING)
        ceilMove(204, "S1 ceiling down to highest floor", use, false,
            MoveTarget.HIGHEST_NEIGHBOR_FLOOR)
        ceilMove(205, "SR ceiling down to lowest ceiling", use, true,
            MoveTarget.LOWEST_NEIGHBOR_CEILING)
        ceilMove(206, "SR ceiling down to highest floor", use, true,
            MoveTarget.HIGHEST_NEIGHBOR_FLOOR)
        // Silent preserve-direction teleports.
        for ((n, t, rep) in listOf(
            Triple(207, walk, false), Triple(208, walk, true),
            Triple(209, use, false), Triple(210, use, true),
        )) teleport(n, "teleport silent preserve", t, rep,
            SpecialKind.TELEPORT_SILENT,
            BoomParams(silent = true, preserve = true))
        reg(211, "SR toggle floor to ceiling instant", use,
            SpecialKind.TOGGLE_FLOOR, true)
        reg(212, "WR toggle floor to ceiling instant", walk,
            SpecialKind.TOGGLE_FLOOR, true)

        // Static property transfers / accelerative scrollers.
        staticLine(213, "transfer floor light", SpecialKind.STATIC_TRANSFER, "transferFloorLight")
        staticLine(214, "accelerate ceiling wrt sector", SpecialKind.STATIC_SCROLL, "accelCeiling")
        staticLine(215, "accelerate floor wrt sector", SpecialKind.STATIC_SCROLL, "accelFloor")
        staticLine(216, "accelerate objects wrt sector", SpecialKind.STATIC_SCROLL, "accelObjects")
        staticLine(217, "accelerate objects+floor wrt sector", SpecialKind.STATIC_SCROLL, "accelObjectsFloor")
        staticLine(218, "accelerate wall wrt sector", SpecialKind.STATIC_SCROLL, "accelWall")
        // Floor down to adjacent (next lower).
        for ((n, t, rep) in listOf(
            Triple(219, walk, false), Triple(220, walk, true),
            Triple(221, use, false), Triple(222, use, true),
        )) floorMove(n, "floor down to adjacent", t, rep,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR,
            boom = BoomParams(staticKind = "floorNextLower"))
        staticLine(223, "set friction", SpecialKind.STATIC_PUSHER, "friction")
        staticLine(224, "set wind", SpecialKind.STATIC_PUSHER, "wind")
        staticLine(225, "set current", SpecialKind.STATIC_PUSHER, "current")
        staticLine(226, "point pusher", SpecialKind.STATIC_PUSHER, "pointPusher")
        // Elevators: floor+ceiling move together.
        for ((base, target) in listOf(227 to 0, 231 to 1, 235 to 2)) {
            for ((offset, t, rep) in listOf(
                Triple(0, walk, false), Triple(1, walk, true),
                Triple(2, use, false), Triple(3, use, true),
            )) reg(base + offset, "elevator", t, SpecialKind.ELEVATOR, rep,
                fast, -1, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
                BoomParams(elevatorTarget = target))
        }
        reg(239, "W1 change floor texture/type numeric model", walk,
            SpecialKind.TEXTURE_CHANGE, false,
            boom = BoomParams(changeMode = 3, numericModel = true))
        reg(240, "WR change floor texture/type numeric model", walk,
            SpecialKind.TEXTURE_CHANGE, true,
            boom = BoomParams(changeMode = 3, numericModel = true))
        reg(241, "S1 change floor texture/type numeric model", use,
            SpecialKind.TEXTURE_CHANGE, false,
            boom = BoomParams(changeMode = 3, numericModel = true))
        staticLine(242, "transfer heights", SpecialKind.STATIC_TRANSFER, "transferHeights")
        teleport(243, "W1 teleport line", walk, false, SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true))
        teleport(244, "WR teleport line", walk, true, SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true))
        // Static scrollers / conveyors.
        staticLine(245, "scroll ceiling wrt sector", SpecialKind.STATIC_SCROLL, "scrollCeilingWrt")
        staticLine(246, "scroll floor wrt sector", SpecialKind.STATIC_SCROLL, "scrollFloorWrt")
        staticLine(247, "push objects wrt sector", SpecialKind.STATIC_SCROLL, "pushObjectsWrt")
        staticLine(248, "push objects+floor wrt sector", SpecialKind.STATIC_SCROLL, "pushFloorWrt")
        staticLine(249, "scroll wall wrt sector", SpecialKind.STATIC_SCROLL, "scrollWallWrt")
        staticLine(250, "scroll ceiling", SpecialKind.STATIC_SCROLL, "scrollCeiling")
        staticLine(251, "scroll floor", SpecialKind.STATIC_SCROLL, "scrollFloor")
        staticLine(252, "carry objects on floor", SpecialKind.STATIC_SCROLL, "carryObjects")
        staticLine(253, "scroll floor carry objects", SpecialKind.STATIC_SCROLL, "scrollFloorCarry")
        staticLine(254, "scroll wall same as floor/ceiling", SpecialKind.STATIC_SCROLL, "scrollWallSame")
        staticLine(255, "scroll wall by offsets", SpecialKind.STATIC_SCROLL, "scrollWallOffsets")
        reg(256, "WR stairs 8", walk, SpecialKind.STAIRS, true, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, 8)
        reg(257, "WR stairs 16 crush", walk, SpecialKind.STAIRS, true, fast, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, 16, BoomParams(crush = true))
        reg(258, "SR stairs 8", use, SpecialKind.STAIRS, true, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, 8)
        reg(259, "SR stairs 16 crush", use, SpecialKind.STAIRS, true, fast, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR, 16, BoomParams(crush = true))
        staticLine(260, "translucent line", SpecialKind.TRANSLUCENT, "translucent")
        staticLine(261, "transfer ceiling light", SpecialKind.STATIC_TRANSFER, "transferCeilingLight")
        teleport(262, "W1 teleport line reversed", walk, false,
            SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true, reversed = true))
        teleport(263, "WR teleport line reversed", walk, true,
            SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true, reversed = true))
        teleport(264, "W1 teleport line monsters reversed", walk, false,
            SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true, reversed = true,
                monsterActivate = true, staticKind = "monstersOnly"))
        teleport(265, "WR teleport line monsters reversed", walk, true,
            SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true, reversed = true,
                monsterActivate = true, staticKind = "monstersOnly"))
        teleport(266, "W1 teleport line monsters", walk, false,
            SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true, monsterActivate = true, staticKind = "monstersOnly"))
        teleport(267, "WR teleport line monsters", walk, true,
            SpecialKind.TELEPORT_LINE,
            BoomParams(silent = true, preserve = true, monsterActivate = true, staticKind = "monstersOnly"))
        // Monsters-only silent teleports: player crossing is inert in
        // sim (monstersOnly); monster activation is approximated.
        reg(268, "W1 teleport monsters silent", walk, SpecialKind.TELEPORT_SILENT,
            false, floor, -1, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
            BoomParams(silent = true, preserve = true, monsterActivate = true, staticKind = "monstersOnly"))
        reg(269, "WR teleport monsters silent", walk, SpecialKind.TELEPORT_SILENT,
            true, floor, -1, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0,
            BoomParams(silent = true, preserve = true, monsterActivate = true, staticKind = "monstersOnly"))
        // MBF sky transfer (labeled; included per M7 task).
        staticLine(271, "transfer sky texture", SpecialKind.SKY_TRANSFER, "sky")
        staticLine(272, "transfer sky texture flipped", SpecialKind.SKY_TRANSFER, "skyFlipped")

        // MBF21 scrollers 1024-1026 (M8): static scroll by linedef
        // vector, gated to MBF21 compat via BoomParams.mbf21.
        // 1024 floor, 1025 ceiling, 1026 floor + carry objects
        // (documented shapes; vector scaling as Boom scrollers).
        reg(1024, "scroll floor (MBF21)", walk, SpecialKind.STATIC_SCROLL, true,
            boom = BoomParams(staticKind = "scrollFloor", mbf21 = true))
        reg(1025, "scroll ceiling (MBF21)", walk, SpecialKind.STATIC_SCROLL, true,
            boom = BoomParams(staticKind = "scrollCeiling", mbf21 = true))
        reg(1026, "scroll floor carry (MBF21)", walk, SpecialKind.STATIC_SCROLL, true,
            boom = BoomParams(staticKind = "scrollFloorCarry", mbf21 = true))

        // Generalized sector specials as data (decode in core).
        for (n in listOf(32, 64, 96, 128, 256, 512)) {
            if (r.sectorSpecials[n] == null) {
                r.sectorSpecials.register(SectorSpecial(n, "boom generalized sector $n"))
            }
        }
    }
}
