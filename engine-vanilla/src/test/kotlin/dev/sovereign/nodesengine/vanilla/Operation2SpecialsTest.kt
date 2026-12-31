package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.BBox
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Node
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Behaviours that E1M6, E2M1, E2M2 and E2M4 depend on, from
 * Operation 3 on E2M7, from Operation 5 on the boss levels, and from
 * Operation 7 on E5M1 to E5M5, shown on a made-up row of rooms: 128 units
 * each, west to east, the player in the first one facing east. No map
 * data from any game is used.
 */
class Operation2SpecialsTest {
    private class Room(
        val tag: Int = 0, val ceil: Int = 128, val flat: String = "FLOOR1", val floor: Int = 0,
        /** Special and tag of the line on this room's west edge. */
        val line: Int = 0, val lineTag: Int = 0,
        /** False: the line's front side looks east instead of west. */
        val frontWest: Boolean = true,
        /** Flags of that line; 5 is a railing: two-sided and impassable. */
        val flags: Int = 4,
    )

    private fun row(rooms: List<Room>, things: List<Thing> = emptyList(), name: String = "E1M1"): MapData {
        val n = rooms.size
        val vertexes = (0..n).flatMap { listOf(Vertex(128 * it, 64), Vertex(128 * it, -64)) }
        fun top(i: Int) = 2 * i
        fun low(i: Int) = 2 * i + 1
        val lines = ArrayList<Linedef>(); val sides = ArrayList<Sidedef>()
        fun side(sector: Int): Int { sides += Sidedef(0, 0, "-", "-", "-", sector); return sides.size - 1 }
        val edge = IntArray(n + 1); val roof = IntArray(n); val foot = IntArray(n)
        for (i in 0..n) {
            edge[i] = lines.size
            lines += when {
                i == 0 -> Linedef(low(0), top(0), 1, 0, 0, side(0), -1)
                i == n -> Linedef(top(n), low(n), 1, 0, 0, side(n - 1), -1)
                rooms[i].frontWest -> Linedef(top(i), low(i), rooms[i].flags, rooms[i].line, rooms[i].lineTag, side(i - 1), side(i))
                else -> Linedef(low(i), top(i), rooms[i].flags, rooms[i].line, rooms[i].lineTag, side(i), side(i - 1))
            }
        }
        for (i in 0 until n) {
            roof[i] = lines.size; lines += Linedef(top(i), top(i + 1), 1, 0, 0, side(i), -1)
            foot[i] = lines.size; lines += Linedef(low(i + 1), low(i), 1, 0, 0, side(i), -1)
        }
        val segs = ArrayList<Seg>(); val leaves = ArrayList<Subsector>()
        for (i in 0 until n) {
            leaves += Subsector(4, segs.size)
            segs += Seg(low(i), top(i), 0, edge[i], if (i == 0 || !rooms[i].frontWest) 0 else 1, 0)
            segs += Seg(top(i), top(i + 1), 0, roof[i], 0, 0)
            segs += Seg(top(i + 1), low(i + 1), 0, edge[i + 1],
                if (i + 1 == n || rooms[i + 1].frontWest) 0 else 1, 0)
            segs += Seg(low(i + 1), low(i), 0, foot[i], 0, 0)
        }
        val box = BBox(64, -64, 0, 128 * n)
        val nodes = ArrayList<Node>()
        for (i in n - 1 downTo 1) nodes += Node(128 * i, -64, 0, 128, box, box,
            if (i == n - 1) Node.SUBSECTOR_FLAG or i else nodes.size - 1,
            Node.SUBSECTOR_FLAG or (i - 1))
        return MapData(name, listOf(Thing(64, 0, 0, 1, 7)) + things, lines, sides, vertexes,
            segs, leaves, nodes, rooms.map { Sector(it.floor, it.ceil, it.flat, "CEIL1", 160, 0, it.tag) },
            0, null)
    }

    private fun sim(map: MapData, profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        compat: CompatLevel = CompatLevel.BOOM, regions: List<Simulator.BossRegion> = emptyList(),
    ) = Simulator(
        map, EngineRegistries().also { VanillaContent.registerInto(it); BoomContent.registerInto(it) },
        42, 4, profile, compatLevel = compat, bossRegions = regions)

    private fun Simulator.walkTo(x: Int) {
        var guard = 0
        while (xUnits < x && guard++ < 400) tick(TicCmd(forward = 25))
        assertTrue(xUnits >= x, "never got to $x, stands at $xUnits")
        momXRaw = 0
    }
    private fun Simulator.wait(tics: Int) = repeat(tics) { tick(TicCmd()) }
    private fun Simulator.ceil(sector: Int) = sectors[sector].ceilRaw shr 16
    private fun Simulator.floor(sector: Int) = sectors[sector].floorRaw shr 16

    @Test
    fun `specials 16 and 76 shut a door for 30 seconds and open it again`() {
        for (special in listOf(16, 76)) {
            val s = sim(row(listOf(Room(), Room(line = special, lineTag = 5), Room(tag = 5), Room())))
            s.walkTo(150)
            s.wait(100)
            assertEquals(0, s.ceil(2), "special $special shuts it")
            s.wait(900)
            assertEquals(0, s.ceil(2), "special $special keeps it shut for 30 seconds")
            s.wait(250)
            assertEquals(124, s.ceil(2), "special $special opens it again to lowest-neighbor-ceiling - 4")
            s.wait(1200)
            assertEquals(124, s.ceil(2), "and it stays open")
        }
    }

    @Test
    fun `a door of that kind that comes down on the player opens and stays open`() {
        val s = sim(row(listOf(Room(), Room(line = 16, lineTag = 5, tag = 5), Room())))
        s.walkTo(180)
        s.wait(300)
        assertEquals(124, s.ceil(1))
        s.wait(1500)
        assertEquals(124, s.ceil(1), "the player is never shut in")
    }

    @Test
    fun `a teleporter works from its front side only`() {
        val pad = listOf(Thing(448, 0, 0, 14, 7))
        val there = sim(row(listOf(Room(), Room(line = 97, lineTag = 7), Room(), Room(tag = 7)), pad))
        there.walkTo(300)
        assertTrue(there.xUnits > 440, "front side: sent to the pad, stands at ${there.xUnits}")
        val off = sim(row(listOf(Room(), Room(line = 97, lineTag = 7, frontWest = false), Room(), Room(tag = 7)), pad))
        off.walkTo(170)
        off.wait(5)
        assertTrue(off.xUnits < 250, "back side: walks off the pad, stands at ${off.xUnits}")
    }

    @Test
    fun `a second start line leaves a running crusher its own top`() {
        val s = sim(row(listOf(Room(), Room(line = 73, lineTag = 9), Room(line = 73, lineTag = 9), Room(tag = 9), Room())))
        s.walkTo(150)
        while (s.ceil(3) > 20) s.wait(1)
        s.walkTo(270)
        var top = 0
        repeat(600) { s.wait(1); top = maxOf(top, s.ceil(3)) }
        assertEquals(128, top)
    }

    @Test
    fun `a crusher that was stopped halfway goes back up to its own top`() {
        val s = sim(row(listOf(Room(), Room(line = 73, lineTag = 9), Room(line = 74, lineTag = 9),
            Room(line = 73, lineTag = 9), Room(tag = 9), Room())))
        s.walkTo(150)
        while (s.ceil(4) > 20) s.wait(1)
        s.walkTo(270)
        val held = s.ceil(4)
        s.wait(60)
        assertEquals(held, s.ceil(4), "the stop line stops it")
        s.walkTo(400)
        var top = 0
        repeat(600) { s.wait(1); top = maxOf(top, s.ceil(4)) }
        assertEquals(128, top)
    }

    @Test
    fun `a crusher that kills a monster with something to drop goes on`() {
        // room 3 is 384..512: a shotgun guy stands in it and dies under the ceiling
        val s = sim(row(listOf(Room(), Room(line = 73, lineTag = 9), Room(), Room(tag = 9), Room()),
            listOf(Thing(448, 0, 0, 9, 7))))
        s.walkTo(150)
        s.wait(900)
        assertTrue(s.things.none { it.isMonster && it.alive }, "crushed")
        assertTrue(s.things.any { it.type == 2001 }, "its shotgun lies there")
    }

    @Test
    fun `a flight whose every second step carries the number climbs one way`() {
        val step = "STEP"
        val s = sim(row(listOf(Room(), Room(line = 8, lineTag = 2, tag = 2, flat = step), Room(flat = step),
            Room(tag = 2, flat = step), Room(flat = step), Room())))
        s.walkTo(140)
        s.wait(300)
        assertEquals(listOf(0, 8, 16, 24, 32, 0), (0..5).map { s.floor(it) })
    }

    private fun Simulator.key(type: Int) = things.first { it.type == type }

    @Test
    fun `a key on a pedestal comes down with it and can be picked up`() {
        val red = 13
        val s = sim(row(listOf(Room(), Room(line = 38, lineTag = 5), Room(), Room(tag = 5, floor = 96), Room()),
            listOf(Thing(448, 0, 0, red, 7), Thing(320, 40, 0, red, 7))))
        assertEquals(96, s.key(red).zRaw shr 16, "it starts on the pedestal")
        s.walkTo(150)
        s.wait(60)
        val floor = s.floor(3)
        assertTrue(floor in 1..95, "on its way down, at $floor")
        assertEquals(floor, s.key(red).zRaw shr 16, "the key is on the floor all the way")
        assertEquals(0, s.things.last { it.type == red }.zRaw, "the key in the next room stays where it is")
        s.wait(300)
        assertEquals(0, s.floor(3))
        assertTrue(s.keysHeld.isEmpty())
        s.walkTo(440)
        s.wait(5)
        assertTrue(s.keysHeld.isNotEmpty(), "and the player can take it")
    }

    @Test
    fun `a pickup on a lift goes up and down with it`() {
        val clip = 2007
        val s = sim(row(listOf(Room(), Room(line = 88, lineTag = 5), Room(), Room(tag = 5, floor = 96), Room()),
            listOf(Thing(448, 0, 0, clip, 7))))
        s.walkTo(150)
        s.wait(60)
        assertEquals(0, s.floor(3), "the lift is down")
        assertEquals(0, s.key(clip).zRaw)
        s.wait(300)
        assertEquals(96, s.floor(3), "and up again")
        assertEquals(96, s.key(clip).zRaw shr 16)
    }

    /** Every profile a player can pick: normal play and Classic. */
    private val bothWays = listOf(
        EngineProfile.SOVEREIGN_EXTENDED to CompatLevel.ID24,
        EngineProfile.VANILLA_STRICT to CompatLevel.ID24)
    private val baron = 3003
    private val cyberdemon = 16
    private val spider = 7
    private fun at(room: Int, type: Int) = Thing(128 * room + 64, 0, 0, type, 7)
    private fun Simulator.kill(which: Int, type: Int) {
        damageThing(things.filter { it.type == type }[which], 100_000, -2)
        wait(150)
    }

    @Test
    fun `the last Cyberdemon of E4M6 opens the bars, in Classic too`() {
        for ((profile, compat) in bothWays) {
            val s = sim(row(listOf(Room(), Room(), Room(), Room(tag = 666, ceil = 0), Room(), Room(), Room()),
                listOf(at(2, cyberdemon), at(5, cyberdemon)), "E4M6"), profile, compat)
            s.kill(0, cyberdemon)
            assertEquals(0, s.ceil(3), "$profile: one is still alive")
            s.kill(1, cyberdemon)
            assertEquals(124, s.ceil(3), "$profile: the bars go up like a door")
            assertEquals(0, s.floor(3))
            assertTrue(!s.levelComplete, "$profile: the level goes on to its exit switch")
            s.wait(1200)
            assertEquals(124, s.ceil(3), "$profile: and stay up")
        }
    }

    @Test
    fun `the last Spider Mastermind of E4M8 lowers the wall and does not end the level`() {
        for ((profile, compat) in bothWays) {
            val s = sim(row(listOf(Room(), Room(), Room(tag = 666, floor = 96), Room(), Room(), Room()),
                listOf(at(4, spider)), "E4M8"), profile, compat)
            s.kill(0, spider)
            assertEquals(0, s.floor(2), "$profile")
            assertTrue(!s.levelComplete, "$profile")
        }
    }

    @Test
    fun `the boss levels of the first three episodes work in Classic too`() {
        for ((profile, compat) in bothWays) {
            val one = sim(row(listOf(Room(), Room(), Room(tag = 666, floor = 96), Room(), Room()),
                listOf(at(3, baron), at(4, baron)), "E1M8"), profile, compat)
            one.kill(0, baron)
            assertEquals(96, one.floor(2), "$profile: one baron is still alive")
            one.kill(1, baron)
            assertEquals(0, one.floor(2), "$profile")
            for ((name, boss) in listOf("E2M8" to cyberdemon, "E3M8" to spider)) {
                val s = sim(row(List(6) { Room() }, listOf(at(4, boss)), name), profile, compat)
                s.kill(0, boss)
                assertTrue(s.levelComplete, "$profile: $name ends")
            }
        }
    }

    @Test
    fun `in a joined map only the bosses of the boss level count`() {
        val rooms = listOf(Room(), Room(), Room(tag = 1666, ceil = 0), Room(), Room(), Room(), Room(tag = 5666, ceil = 0), Room())
        val regions = listOf(Simulator.BossRegion("E4M2", 0..3, 1000), Simulator.BossRegion("E4M6", 4..7, 5000))
        for ((profile, compat) in bothWays) {
            fun made() = sim(row(rooms, listOf(at(3, cyberdemon), at(5, cyberdemon)), "E9M7"), profile, compat, regions)
            val first = made()
            first.kill(0, cyberdemon)
            assertEquals(listOf(0, 0), listOf(first.ceil(2), first.ceil(6)), "$profile: the one in E4M2 opens nothing")
            val second = made()
            second.kill(1, cyberdemon)
            assertEquals(listOf(0, 124), listOf(second.ceil(2), second.ceil(6)),
                "$profile: the one in E4M6 is enough, whatever lives in E4M2")
        }
    }

    @Test
    fun `a floor that rises out of the slime takes the picture beside its switch and stops hurting`() {
        // E4M7: the bridge to the way out is two rooms of slime that a
        // switch raises (20). E4M8 has a slab of lava like it.
        for (compat in listOf(CompatLevel.BOOM, CompatLevel.VANILLA)) for (special in listOf(22, 95, 59, 93)) {
            val s = sim(row(listOf(Room(flat = "STEP1"), Room(line = special, lineTag = 5),
                Room(tag = 5, flat = "SLIME"), Room(floor = 16))),
                if (compat == CompatLevel.VANILLA) EngineProfile.VANILLA_STRICT else EngineProfile.SOVEREIGN_EXTENDED,
                compat)
            s.sectors[0].special = 1
            s.sectors[2].special = 7
            s.walkTo(150)
            s.wait(100)
            val byAmount = special == 59 || special == 93
            assertEquals(if (byAmount) 24 else 16, s.floor(2), "special $special raises it")
            assertEquals("STEP1", s.sectors[2].floorFlat, "special $special changes the picture ($compat)")
            assertEquals(if (byAmount) 1 else 0, s.sectors[2].special, "special $special changes the type ($compat)")
        }
        // The same rise with no change named (119) leaves both alone.
        val s = sim(row(listOf(Room(flat = "STEP1"), Room(line = 119, lineTag = 5),
            Room(tag = 5, flat = "SLIME"), Room(floor = 16))))
        s.sectors[2].special = 7
        s.walkTo(150)
        s.wait(100)
        assertEquals(16, s.floor(2)); assertEquals("SLIME", s.sectors[2].floorFlat); assertEquals(7, s.sectors[2].special)
    }

    @Test
    fun `every raise and change type says what it changes`() {
        val r = EngineRegistries().also { VanillaContent.registerInto(it) }
        fun mode(number: Int) = r.linedefSpecials[number]?.boom?.changeMode ?: 0
        for (n in listOf(14, 20, 22, 47, 67, 68, 95)) assertEquals(1, mode(n), "$n: picture, and the type to nothing")
        for (n in listOf(15, 66)) assertEquals(2, mode(n), "$n: picture only")
        for (n in listOf(59, 93)) assertEquals(3, mode(n), "$n: picture and type")
        for (n in listOf(5, 18, 58, 69, 92, 119, 128)) assertEquals(0, mode(n), "$n: nothing")
    }

    private fun Simulator.shoot() {
        tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        wait(40)
    }

    @Test
    fun `a moving floor runs up and down for good until it is stopped`() {
        // E5M4, E2M2 and E2M3 have floors that go up and down to ride on.
        for ((start, stop) in listOf(53 to 54, 87 to 89)) {
            val s = sim(row(listOf(Room(), Room(line = start, lineTag = 5), Room(line = stop, lineTag = 5), Room(),
                Room(tag = 5, floor = 32), Room(floor = 64))))
            s.walkTo(150)
            val seen = ArrayList<Int>()
            repeat(1500) { s.wait(1); seen += s.floor(4) }
            assertEquals(0 to 64, seen.min() to seen.max(), "special $start: between the lowest and the highest floor around it")
            for (end in listOf(0, 64)) assertTrue(seen.takeLast(700).count { it == end } in 100..500,
                "special $start: still running, and it rests at $end")
            s.walkTo(280)
            val at = s.floor(4)
            s.wait(700)
            assertEquals(at, s.floor(4), "special $stop stops it where it is")
        }
    }

    @Test
    fun `a stopped moving floor carries on when it is started again`() {
        val s = sim(row(listOf(Room(), Room(line = 87, lineTag = 5), Room(line = 89, lineTag = 5), Room(line = 87, lineTag = 5),
            Room(tag = 5, floor = 32), Room(floor = 64))))
        s.walkTo(150)
        s.walkTo(280)
        val at = s.floor(4)
        s.wait(300)
        assertEquals(at, s.floor(4))
        s.walkTo(400)
        val seen = ArrayList<Int>()
        repeat(900) { s.wait(1); seen += s.floor(4) }
        assertEquals(0 to 64, seen.min() to seen.max())
    }

    @Test
    fun `a sinking floor takes picture and type from the floor it comes level with`() {
        for (special in listOf(37, 84)) {
            val s = sim(row(listOf(Room(), Room(line = special, lineTag = 5, flat = "HIGH"),
                Room(tag = 5, floor = 32, flat = "SLIME"), Room(floor = -16, flat = "LOW"))))
            s.sectors[1].special = 1; s.sectors[2].special = 7; s.sectors[3].special = 9
            s.walkTo(150)
            s.wait(120)
            assertEquals(-16, s.floor(2), "special $special goes down to the lowest floor around it")
            assertEquals("LOW", s.sectors[2].floorFlat, "special $special takes that floor's picture")
            assertEquals(9, s.sectors[2].special, "special $special takes that floor's type")
        }
        val s = sim(row(listOf(Room(), Room(line = 98, lineTag = 5), Room(tag = 5, floor = 64, flat = "SLIME"), Room(floor = -16))))
        s.walkTo(150)
        s.wait(30)
        assertEquals(8, s.floor(2), "98 goes down fast, to 8 over the highest floor around it")
        assertEquals("SLIME", s.sectors[2].floorFlat, "98 changes nothing else")
    }

    @Test
    fun `5 raises a floor all the way and 119 to 130 keep their own speeds`() {
        val s = sim(row(listOf(Room(), Room(line = 5, lineTag = 5), Room(tag = 5), Room(ceil = 72))))
        s.walkTo(150)
        s.wait(120)
        assertEquals(72, s.floor(2), "up to the lowest ceiling around it, not 8 short of it")
        val r = EngineRegistries().also { VanillaContent.registerInto(it) }
        fun speed(number: Int) = r.linedefSpecials[number]!!.speedRaw
        for (n in listOf(119, 128)) assertEquals(speed(18), speed(n), "$n is slow")
        for (n in listOf(129, 130)) assertEquals(speed(131), speed(n), "$n is fast")
        assertTrue(speed(131) > speed(18))
    }

    @Test
    fun `a door that opens to a shot is the one with the number on the line`() {
        val s = sim(row(listOf(Room(), Room(), Room(line = 46, lineTag = 5), Room(), Room(tag = 5, ceil = 0), Room())))
        s.shoot(); s.wait(60)
        assertEquals(124, s.ceil(4), "the door with the number opens")
        assertEquals(128, s.ceil(2), "the room behind the line stays as it is")
    }

    @Test
    fun `one shot sets off every gun line it passes and none behind a wall`() {
        // Every eye in SIGIL: one line shuts the eye, the next one opens the way.
        val s = sim(row(listOf(Room(), Room(), Room(line = 46, lineTag = 5), Room(line = 24, lineTag = 6),
            Room(tag = 5, ceil = 0), Room(line = 46, lineTag = 7), Room(tag = 7, ceil = 0), Room(),
            Room(tag = 6), Room(ceil = 40))))
        s.shoot(); s.wait(120)
        assertEquals(124, s.ceil(4), "the first line opens its door")
        assertEquals(40, s.floor(8), "the second line raises its floor")
        assertEquals(0, s.ceil(6), "the line behind the shut door was never reached")
    }

    @Test
    fun `a railing stops the player and lets shots by`() {
        // E5M3's cages: the switches behind the bars are there to be shot.
        for ((weapon, slot) in listOf("pistol" to 2, "rocket-launcher" to 5)) {
            val s = sim(row(listOf(Room(), Room(flags = 5), Room(), Room()), listOf(Thing(320, 0, 180, 3004, 7))))
            s.ownedWeapons += weapon
            for (a in s.ammo.keys.toList()) s.ammo[a] = 50
            s.tick(TicCmd(buttons = TicCmd.weaponButton(slot))); s.wait(40)
            assertEquals(weapon, s.currentWeapon)
            val target = s.things.first { it.type == 3004 }
            repeat(12) { if (target.alive) s.shoot() }
            assertTrue(!target.alive, "$weapon: the one behind the railing is hit")
            repeat(60) { s.tick(TicCmd(forward = 25)) }
            assertTrue(s.xUnits <= 112, "$weapon: the player does not get through, stands at ${s.xUnits}")
        }
    }

    @Test
    fun `a landing pad on the line between two rooms counts for both`() {
        // E5M2 has its pad exactly on such a line, and the number on one side only.
        for (east in listOf(false, true)) for (special in listOf(97, 39)) {
            val s = sim(row(listOf(Room(), Room(line = special, lineTag = 7), Room(), Room(tag = if (east) 0 else 7),
                Room(tag = if (east) 7 else 0)), listOf(Thing(512, 0, 0, 14, 7))))
            s.walkTo(300)
            assertTrue(s.xUnits >= 512, "special $special, number on the ${if (east) "east" else "west"}: stands at ${s.xUnits}")
        }
    }

    @Test
    fun `a flyer in a room that is lower than itself does not stop the game`() {
        // E5M8: four flyers wait behind a ceiling that goes up slowly, and wake while it is still lower than they are.
        val s = sim(row(listOf(Room(), Room(line = 40, lineTag = 5), Room(), Room(tag = 5, ceil = 0), Room()),
            listOf(Thing(424, -28, 180, 3005, 7), Thing(488, 40, 180, 3006, 7))))
        val flyers = s.things.filter { it.type == 3005 || it.type == 3006 }
        s.walkTo(150)
        s.wait(4); s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        var low = 0
        repeat(200) {
            s.tick(TicCmd())
            if (s.ceil(3) in 1..55 && flyers.any { it.phase == Simulator.ThingPhase.CHASE }) low++
        }
        assertTrue(low > 0, "they were awake while the room was too low for them")
        assertEquals(128, s.ceil(3))
        assertTrue(flyers.any { it.xRaw shr 16 < 384 }, "they come out once there is room")
    }

    @Test
    fun `a monster sets off only the walk lines made for monsters too`() {
        // E5M7: a monster that crosses a door line (86) ahead of the player shuts the player in for good.
        for (special in listOf(2, 4, 10, 86, 88, 90, 105, 106, 108, 109, 120, 121)) {
            val lift = special in listOf(10, 88, 120, 121)
            val s = sim(row(listOf(Room(), Room(), Room(line = special, lineTag = 5), Room(), Room(),
                Room(tag = 5, ceil = if (lift) 128 else 0, floor = if (lift) 64 else 0), Room()),
                listOf(Thing(448, 0, 180, 3002, 7))))
            val demon = s.things.first { it.type == 3002 }
            var moved = false
            s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
            repeat(300) { s.powerupTics["invulnerability"] = 999; s.tick(TicCmd()); moved = moved || s.ceil(5) != (if (lift) 128 else 0) || s.floor(5) != (if (lift) 64 else 0) }
            assertTrue(demon.xRaw shr 16 < 256, "$special: the demon crossed the line, stands at ${demon.xRaw shr 16}")
            assertEquals(special in listOf(4, 10, 88), moved, "special $special")
        }
    }

    @Test
    fun `a shot that leans towards a monster behind a wall still passes every gun line of an eye`() {
        // E5M9: the shot set off the line that shuts the eye and not the one behind it that opens the way.
        val s = sim(row(listOf(Room(), Room(), Room(line = 24, lineTag = 6), Room(line = 46, lineTag = 5), Room(floor = -200, ceil = -140),
            Room(), Room(tag = 5, ceil = 0), Room(), Room(tag = 6), Room(ceil = 40)), listOf(Thing(576, 0, 180, 3002, 7))))
        s.shoot(); s.wait(120)
        assertEquals(40, s.floor(8), "the first line raises its floor")
        assertEquals(124, s.ceil(6), "the second line opens its door")
    }

    @Test
    fun `scenery neither draws a shot nor stops it, a barrel does both`() {
        // E6M1: a torch behind the rock pulled every shot at the last eye up into the rock, and the level could not be finished.
        for ((type, name) in listOf(46 to "torch", 41 to "evil eye", 48 to "tall pillar")) {
            val s = sim(row(listOf(Room(), Room(ceil = 44), Room(line = 46, lineTag = 6), Room(floor = 40, ceil = 200), Room(), Room(),
                Room(tag = 6, ceil = 0), Room()), listOf(Thing(448, 0, 180, type, 7))))
            s.shoot(); s.wait(120)
            assertEquals(124, s.ceil(6), "$name behind the eye: the shot stays level and opens the door")
        }
        for ((type, name) in listOf(46 to "torch", 48 to "tall pillar", 2012 to "medikit")) {
            val s = sim(row(listOf(Room(), Room(), Room(), Room()), listOf(Thing(192, 0, 180, type, 7), Thing(448, 0, 180, 3004, 7))))
            val lamp = s.things.first { it.type == type }; val target = s.things.first { it.type == 3004 }
            repeat(12) { if (target.alive) s.shoot() }
            assertTrue(!target.alive, "the shot goes past the $name")
            assertTrue(lamp.alive, "the $name is still there")
        }
        val s = sim(row(listOf(Room(), Room(), Room(), Room()), listOf(Thing(192, 0, 180, 2035, 7), Thing(448, 0, 180, 3004, 7))))
        val barrel = s.things.first { it.type == 2035 }; val target = s.things.first { it.type == 3004 }; val full = target.health; val whole = barrel.health
        s.shoot()
        assertTrue(barrel.health < whole, "a barrel takes the shot")
        assertEquals(full, target.health)
    }
}
