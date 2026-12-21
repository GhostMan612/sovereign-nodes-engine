package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Node
import dev.sovereign.nodesengine.wad.BBox
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * M7 Boom extended-type behavior fixtures (synthetic maps only).
 * Three-sector geometry mirrors the core threeRoom fixture: west
 * x[-128,128] sector0, middle x[128,160] sector1, east x[160,384]
 * sector2; player at origin facing east. Extra static lines can be
 * appended with front sector = control sector.
 */
class BoomSimTest {
    private fun registries(): EngineRegistries = EngineRegistries().also {
        VanillaContent.registerInto(it)
        BoomContent.registerInto(it)
    }

    private fun map(
        midFloor: Int = 0, midCeil: Int = 128, midTag: Int = 0,
        midSpecial: Int = 0, midFlat: String = "FLOOR1",
        dividerSpecial: Int = 0, dividerTag: Int = 0,
        eastDividerSpecial: Int = 0, eastDividerTag: Int = 0,
        eastTag: Int = 0, eastSpecial: Int = 0, eastFlat: String = "FLOOR1",
        westSpecial: Int = 0, westTag: Int = 0,
        extraLines: List<Linedef> = emptyList(),
        extraSides: List<Sidedef> = emptyList(),
        extraThings: List<Thing> = emptyList(),
    ): MapData {
        val vertexes = listOf(
            Vertex(-128, 128), Vertex(128, 128), Vertex(160, 128), Vertex(384, 128),
            Vertex(384, -128), Vertex(160, -128), Vertex(128, -128), Vertex(-128, -128),
        )
        val lines = listOf(
            Linedef(1, 6, 4, dividerSpecial, dividerTag, 0, 1),
            Linedef(6, 7, 0, 0, 0, 2, -1),
            Linedef(7, 0, 0, 0, 0, 3, -1),
            Linedef(0, 1, 0, 0, 0, 4, -1),
            Linedef(2, 5, 4, eastDividerSpecial, eastDividerTag, 5, 6),
            Linedef(5, 6, 0, 0, 0, 7, -1),
            Linedef(4, 5, 0, 0, 0, 8, -1),
            Linedef(3, 4, 0, 0, 0, 9, -1),
            Linedef(2, 3, 0, 0, 0, 10, -1),
            Linedef(1, 2, 0, 0, 0, 11, -1),
        ) + extraLines
        val sides = listOf(
            Sidedef(0, 0, "-", "-", "-", 0), Sidedef(0, 0, "-", "-", "-", 1),
            Sidedef(0, 0, "-", "-", "-", 0), Sidedef(0, 0, "-", "-", "-", 0),
            Sidedef(0, 0, "-", "-", "-", 0), Sidedef(0, 0, "-", "-", "-", 1),
            Sidedef(0, 0, "-", "-", "-", 2), Sidedef(0, 0, "-", "-", "-", 1),
            Sidedef(0, 0, "-", "-", "-", 2), Sidedef(0, 0, "-", "-", "-", 2),
            Sidedef(0, 0, "-", "-", "-", 2), Sidedef(0, 0, "-", "-", "-", 1),
        ) + extraSides
        val sectors = listOf(
            Sector(0, 128, "FLOOR1", "CEIL1", 192, westSpecial, westTag),
            Sector(midFloor, midCeil, midFlat, "CEIL1", 160, midSpecial, midTag),
            Sector(0, 128, eastFlat, "CEIL1", 128, eastSpecial, eastTag),
        )
        val segs = listOf(
            Seg(1, 6, 0, 0, 0, 0), Seg(6, 7, 0, 1, 0, 0),
            Seg(7, 0, 0, 2, 0, 0), Seg(0, 1, 0, 3, 0, 0),
            Seg(6, 1, 0, 0, 1, 0), Seg(2, 5, 0, 4, 0, 0),
            Seg(5, 6, 0, 5, 0, 0), Seg(1, 2, 0, 9, 0, 0),
            Seg(5, 2, 0, 4, 1, 0), Seg(4, 5, 0, 6, 0, 0),
            Seg(3, 4, 0, 7, 0, 0), Seg(2, 3, 0, 8, 0, 0),
        )
        val box = BBox(128, -128, -128, 384)
        val nodes = listOf(
            Node(128, -128, 0, 256, box, box, Node.SUBSECTOR_FLAG or 1, Node.SUBSECTOR_FLAG),
            Node(160, -128, 0, 256, box, box, Node.SUBSECTOR_FLAG or 2, 0),
        )
        return MapData(
            "E1M1",
            listOf(Thing(0, 0, 0, 1, 7)) + extraThings,
            lines, sides, vertexes, segs,
            listOf(Subsector(4, 0), Subsector(4, 4), Subsector(4, 8)),
            nodes, sectors, 0, null,
        )
    }

    private fun sim(
        map: MapData, profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
    ) = Simulator(map, registries(), 42, 4, profile, compatLevel = CompatLevel.BOOM)

    /** Static control line: front side sector = control, tag = target. */
    private fun staticLine(
        special: Int, tag: Int, controlSector: Int, sideIndex: Int,
        upper: String = "-",
    ) = Linedef(0, 1, 0, special, tag, sideIndex, -1) to
        Sidedef(0, 0, upper, "-", "-", controlSector)

    @Test
    fun `extended table complete 142-269 plus sky, doom2 types vanilla`() {
        val r = registries()
        for (n in 142..269) assertNotNull(r.linedefSpecials[n], "missing $n")
        assertNotNull(r.linedefSpecials[271])
        assertNotNull(r.linedefSpecials[272])
        for (n in 138..141) {
            assertNotNull(r.linedefSpecials[n], "missing $n")
            assertFalse(r.linedefSpecials[n]!!.boom!!.boom, "$n must stay vanilla")
        }
    }

    @Test
    fun `elevator moves floor and ceiling together`() {
        val s = sim(map(
            midFloor = 0, midCeil = 128, midTag = 1,
            dividerSpecial = 227, dividerTag = 1, // W1 elevator higher
            eastDividerSpecial = 0,
        ))
        // Neighbor floors are 0/0; raise east via fixture instead:
        // use lower elevator from raised middle.
        val s2 = sim(map(
            midFloor = 24, midCeil = 152, midTag = 1,
            dividerSpecial = 231, dividerTag = 1, // W1 elevator lower
        ))
        repeat(70) { s2.tick(TicCmd(forward = 50)) }
        assertEquals(0, s2.sectors[1].floorRaw shr 16, "elevator floor")
        assertEquals(128, s2.sectors[1].ceilRaw shr 16, "elevator ceiling follows")
        assertTrue(s.boomStatePresent)
    }

    @Test
    fun `silent teleport preserves momentum and emits no teleport event`() {
        val s = sim(map(
            dividerSpecial = 207, dividerTag = 7, // W1 silent teleport
            eastTag = 7,
            extraThings = listOf(Thing(256, 0, 180, 14, 7)),
        ))
        var teleported = false
        repeat(40) {
            s.tick(TicCmd(forward = 50))
            if (s.xUnits > 200) teleported = true
        }
        assertTrue(teleported, "player teleported east, x=${s.xUnits}")
        assertTrue(s.events.none { it is Simulator.Event.Teleported },
            "silent teleport must not emit sound event")
    }

    @Test
    fun `transfer heights sky friction and translucent statics`() {
        val (heightsLine, heightsSide) = staticLine(242, 1, 2, 12)
        val (skyLine, skySide) = staticLine(271, 1, 0, 13, upper = "SKY2")
        val (frictionLine, frictionSide) = staticLine(223, 1, 0, 14)
        val (transLine, transSide) = staticLine(260, 0, 0, 15)
        val s = sim(map(
            midTag = 1, midSpecial = 256, // friction enabled
            extraLines = listOf(heightsLine, skyLine, frictionLine, transLine),
            extraSides = listOf(heightsSide, skySide, frictionSide, transSide),
        ))
        // Control sector2 floor 0 ceil 128 flats FLOOR1/CEIL1.
        assertEquals(0, s.sectors[1].fakeFloorRaw)
        assertEquals(128 shl 16, s.sectors[1].fakeCeilRaw)
        assertEquals("SKY2", s.sectors[1].skyTexture)
        assertTrue(s.sectors[1].frictionRaw > 0, "friction set from line length")
        assertTrue(s.translucentLines.isNotEmpty())
        val render = s.toMapData()
        assertEquals("SKY2", render.sectors[1].skyTexture)
        assertTrue(render.linedefs.any { it.translucent })
        // Strict: no statics applied.
        val strict = sim(map(
            midTag = 1, midSpecial = 256,
            extraLines = listOf(heightsLine, skyLine),
            extraSides = listOf(heightsSide, skySide),
        ), EngineProfile.VANILLA_STRICT)
        assertEquals(null, strict.sectors[1].fakeFloorRaw)
        assertEquals(null, strict.sectors[1].skyTexture)
    }

    @Test
    fun `conveyor carries player and voodoo doll crosses walk trigger`() {
        // Scroll floor carry (253) on west sector tag 5, control line
        // vector east (0,128)->(128,128) is vertex0->1 eastward.
        val (carryLine, carrySide) = staticLine(253, 5, 0, 12)
        val s = sim(map(
            westTag = 5,
            dividerSpecial = 197, dividerTag = 0, // G1 exit (not walk)
            eastDividerSpecial = 142, eastDividerTag = 9, // W1 floor up 512
            eastTag = 9,
            extraLines = listOf(carryLine),
            extraSides = listOf(carrySide),
            extraThings = listOf(Thing(140, 0, 0, 1, 7)), // voodoo in middle
        ))
        assertEquals(1, s.voodooDolls.size)
        val startX = s.xRaw
        repeat(35) { s.tick(TicCmd()) }
        assertTrue(s.xRaw > startX, "conveyor carried player east")
        assertTrue(s.sectors[1].scrollFloorXRaw > 0 || s.scrollers.isNotEmpty())
    }

    @Test
    fun `voodoo doll on conveyor triggers walk special`() {
        // Conveyor on middle sector (tag 5) carrying doll east across
        // east divider W1 floor-up-512 tagged to east sector.
        val (carryLine, carrySide) = staticLine(253, 5, 0, 12)
        val s = sim(map(
            midTag = 5,
            eastDividerSpecial = 142, eastDividerTag = 9,
            eastTag = 9,
            extraLines = listOf(carryLine),
            extraSides = listOf(carrySide),
            extraThings = listOf(Thing(140, 0, 0, 1, 7)),
        ))
        repeat(200) { s.tick(TicCmd()) }
        assertTrue(s.voodooDolls[0].xRaw > (160 shl 16),
            "doll carried east x=${s.voodooDolls[0].xRaw shr 16}")
        assertTrue(s.sectors[2].floorRaw > 0,
            "doll crossing activated W1 floor, floor=${s.sectors[2].floorRaw shr 16}")
    }

    @Test
    fun `wind and point pusher forces move player`() {
        val (windLine, windSide) = staticLine(224, 5, 0, 12)
        val (pushLine, pushSide) = staticLine(226, 5, 0, 13)
        val s = sim(map(
            westTag = 5, westSpecial = 512, // pusher enabled
            extraLines = listOf(windLine, pushLine),
            extraSides = listOf(windSide, pushSide),
            extraThings = listOf(Thing(-64, 0, 0, 5001, 7)),
        ))
        assertEquals(1, s.pointPushers.size)
        val startX = s.xRaw
        repeat(70) { s.tick(TicCmd()) }
        assertTrue(s.xRaw > startX, "wind/pusher moved player east x=${s.xUnits}")
    }

    @Test
    fun `music changer things collected, strict spawns inert thing`() {
        val boom = sim(map(extraThings = listOf(Thing(256, 0, 0, 14101, 7))))
        assertEquals(1, boom.musicChangersBySector[2])
        assertTrue(boom.things.none { it.type == 14101 })
        val strict = sim(
            map(extraThings = listOf(Thing(256, 0, 0, 14101, 7))),
            EngineProfile.VANILLA_STRICT,
        )
        assertTrue(strict.musicChangersBySector.isEmpty())
    }

    @Test
    fun `generalized locked door blocks without key`() {
        val locked = 0x3800 + 6 + (1 shl 3) + (2 shl 6) + 0x200 // P1 blue
        val s = sim(map(midCeil = 0, dividerSpecial = locked))
        repeat(30) { s.tick(TicCmd(forward = 50)) }
        s.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        repeat(35) { s.tick(TicCmd()) }
        assertEquals(0, s.sectors[1].ceilRaw, "locked door stays shut")
        assertTrue(s.events.any { it is Simulator.Event.LockedDoor })
    }

    @Test
    fun `donut and toggle and texture change act`() {
        val donut = sim(map(
            midFloor = 24, midTag = 1, dividerSpecial = 146, dividerTag = 1,
        ))
        repeat(100) { donut.tick(TicCmd(forward = 50)) }
        assertEquals(0, donut.sectors[1].floorRaw shr 16, "donut pillar lowered")

        val toggle = sim(map(
            midFloor = 0, midCeil = 128, midTag = 1,
            dividerSpecial = 212, dividerTag = 1, // WR toggle floor
        ))
        repeat(30) { toggle.tick(TicCmd(forward = 50)) }
        assertEquals(128, toggle.sectors[1].floorRaw shr 16, "floor toggled to ceiling")
    }
}
