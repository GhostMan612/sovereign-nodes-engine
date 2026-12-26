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
 * Operation 3 on E2M7, and from Operation 5 on the boss levels,
 * shown on a made-up row of rooms: 128 units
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
                rooms[i].frontWest -> Linedef(top(i), low(i), 4, rooms[i].line, rooms[i].lineTag, side(i - 1), side(i))
                else -> Linedef(low(i), top(i), 4, rooms[i].line, rooms[i].lineTag, side(i), side(i - 1))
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
}
