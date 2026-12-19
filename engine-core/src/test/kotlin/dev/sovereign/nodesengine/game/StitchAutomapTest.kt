package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/**
 * Round 3 lane 02: StitchMask wired into the automap rendering path.
 * Synthetic three-room fixture only (west sector 0, mid 1, east 2;
 * lines 0-3 west, 4 east divider, 5/9 mid, 6-8 east) tagged as a
 * miniature E1M4 (west+mid) / E1M5 (east) stitched lump. No payload.
 */
class StitchAutomapTest {

    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        r.linedefSpecials.register(
            LinedefSpecial(11, "Exit", trigger = SpecialTrigger.USE, kind = SpecialKind.EXIT_NORMAL, repeatable = false, tagged = false),
        )
        return r
    }

    private fun sim(eastDividerSpecial: Int = 0): Simulator {
        val wad = (WadParser.parse(
            SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0, eastDividerSpecial = eastDividerSpecial),
        ) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), 42, skill = 3)
    }

    /** Default tags: west+mid = E1M4, east = E1M5, east sector secret. */
    private fun binding(
        overrides: Map<Int, TaggedLine> = emptyMap(),
        omit: Set<Int> = emptySet(),
        seamApproachSectors: Map<Int, Set<String>> = emptyMap(),
    ): StitchAutomapBinding {
        val defaults = listOf(
            TaggedLine(0, "E1M4", flags = TaggedLine.ML_TWOSIDED),
            TaggedLine(1, "E1M4"), TaggedLine(2, "E1M4"), TaggedLine(3, "E1M4"),
            TaggedLine(4, "E1M5", flags = TaggedLine.ML_TWOSIDED, boundsSecrets = setOf("E1M5:S2")),
            TaggedLine(5, "E1M4"),
            TaggedLine(6, "E1M5"),
            TaggedLine(7, "E1M5", secretInteriors = setOf("E1M5:S2")),
            TaggedLine(8, "E1M5", secretInteriors = setOf("E1M5:S2")),
            TaggedLine(9, "E1M4"),
        )
        return StitchAutomapBinding(
            lines = defaults.filter { it.index !in omit }
                .map { overrides[it.index] ?: it },
            sectorOrigins = mapOf(0 to "E1M4", 1 to "E1M4", 2 to "E1M5"),
            secretSectors = mapOf(2 to "E1M5:S2"),
            seamApproachSectors = seamApproachSectors,
        )
    }

    private fun enteredE1M4(b: StitchAutomapBinding): StitchAutomapBinding {
        assertNotNull(
            E1M4E1M5Cluster.enterCluster(
                b.state, E1M4E1M5Cluster.entrySeams[0], checkpointAlreadyArmed = false,
            ),
        )
        return b
    }

    @Test
    fun `legacy path unchanged when no binding attached`() {
        val s = sim()
        s.exploredSectors += 0
        val state = AutomapState()
        assertNull(state.stitch)
        val fb = FrameBuffer(); Automap.draw(fb, s, state)
        s.automapRevealAll = true
        val revealed = FrameBuffer(); Automap.draw(revealed, s, state)
        assertNotEquals(fb.sha256(), revealed.sha256())
    }

    @Test
    fun `unentered E1M5 hidden in draw and legacy reveal inputs do not bypass`() {
        val s = sim()
        s.exploredSectors += 0
        val b = enteredE1M4(binding())
        val state = AutomapState(stitch = b)
        val fb = FrameBuffer(); Automap.draw(fb, s, state)
        // West wall seen via explored sector; every E1M5 line hidden.
        assertTrue(b.decision(1).draw)
        for (i in listOf(4, 6, 7, 8)) {
            assertFalse(b.decision(i).draw, "line $i leaked: ${b.decision(i)}")
            assertEquals("origin-unentered", b.decision(i).reason)
        }
        // Debug reveal + computer-map powerup must not bypass masking,
        // and must not re-scope a computer reveal to current origin.
        s.automapRevealAll = true
        s.powerupTics["automap"] = Int.MAX_VALUE / 2
        val fb2 = FrameBuffer(); Automap.draw(fb2, s, state)
        assertEquals(fb.sha256(), fb2.sha256())
        assertTrue(b.state.computerMapOrigins.isEmpty())
    }

    @Test
    fun `computer map scoped to E1M5 grey-reveals E1M5 only and secrets stay masked`() {
        val s = sim()
        s.exploredSectors += 0
        val b = enteredE1M4(binding())
        b.state.enterOrigin("E1M5")
        assertTrue(b.onComputerMapPickup())
        val state = AutomapState(stitch = b)
        val fb = FrameBuffer(); Automap.draw(fb, s, state)
        assertEquals(DrawStyle.GREY, b.decision(6).style) // plain E1M5 line
        assertEquals(Hud.BAR_BG, b.colorFor(b.decision(6), s.map.linedefs[6]))
        assertFalse(b.decision(5).draw) // unseen E1M4 remainder: no spill back
        assertFalse(b.decision(7).draw) // secret interior beats computer map (R4)
        assertEquals(DrawStyle.SECRET_DISGUISED, b.decision(4).style) // R5, not grey
    }

    @Test
    fun `secret boundary disguised as plain wall and interior hidden until entered`() {
        val s = sim(eastDividerSpecial = 26) // special must not announce the door
        val b = enteredE1M4(binding())
        b.state.enterOrigin("E1M5")
        s.exploredSectors += 1 // walked up to the secret boundary
        b.syncFromSim(s)
        val boundary = b.decision(4)
        assertEquals(DrawStyle.SECRET_DISGUISED, boundary.style)
        assertEquals(Hud.RED, b.colorFor(boundary, s.map.linedefs[4]))
        assertFalse(b.decision(7).draw) // interior still hidden
        s.exploredSectors += 2 // entered the secret sector itself
        b.syncFromSim(s)
        assertTrue("E1M5:S2" in b.state.secretsEntered)
        assertTrue(b.decision(7).draw)
        assertEquals(DrawStyle.WALL, b.decision(7).style)
    }

    @Test
    fun `explored unentered origin records nothing retroactively`() {
        val s = sim()
        val b = enteredE1M4(binding())
        s.exploredSectors += 2 // leaked/glimpsed east sector before entry
        b.syncFromSim(s)
        assertFalse(6 in b.state.seenLines)
        assertTrue(b.state.secretsEntered.isEmpty())
        b.state.enterOrigin("E1M5")
        assertFalse(b.decision(6).draw) // not retroactively seen (R9)
        assertFalse(b.decision(7).draw)
    }

    @Test
    fun `untagged line fail-closed and duplicate tags rejected`() {
        val s = sim()
        s.exploredSectors += 0
        val b = enteredE1M4(binding(omit = setOf(1)))
        b.syncFromSim(s)
        assertEquals("untagged-line", b.decision(1).reason)
        assertFalse(b.decision(1).draw)
        val full = enteredE1M4(binding())
        val fbFull = FrameBuffer(); Automap.draw(fbFull, s, AutomapState(stitch = full))
        val fbOmit = FrameBuffer(); Automap.draw(fbOmit, s, AutomapState(stitch = b))
        assertNotEquals(fbFull.sha256(), fbOmit.sha256())
        assertThrows(IllegalArgumentException::class.java) {
            StitchAutomapBinding(listOf(TaggedLine(0, "E1M4"), TaggedLine(0, "E1M5")))
        }
    }

    @Test
    fun `seam connector hidden until approach sector occupied`() {
        val s = sim()
        val seamId = E1M4E1M5Cluster.internalSeam.id
        val b = enteredE1M4(
            binding(
                overrides = mapOf(9 to TaggedLine(9, seamId, seam = true)),
                seamApproachSectors = mapOf(0 to setOf(seamId)),
            ),
        )
        assertFalse(b.decision(9).draw) // player starts in sector 0, not yet synced
        b.syncFromSim(s)
        assertEquals(DrawStyle.CONNECTOR, b.decision(9).style)
        assertEquals(Hud.GREEN, b.colorFor(b.decision(9), s.map.linedefs[9]))
    }

    @Test
    fun `dontdraw and always-draw honoured only inside entered origin`() {
        val s = sim()
        s.exploredSectors += 0
        val b = enteredE1M4(
            binding(
                overrides = mapOf(
                    1 to TaggedLine(1, "E1M4", flags = TaggedLine.ML_DONTDRAW),
                    5 to TaggedLine(5, "E1M4", flags = TaggedLine.ML_MAPPED),
                    6 to TaggedLine(6, "E1M5", flags = TaggedLine.ML_MAPPED),
                ),
            ),
        )
        b.syncFromSim(s)
        assertFalse(b.decision(1).draw) // R3, seen but never-draw
        assertTrue(b.decision(5).draw) // R8 inside entered E1M4, unseen
        assertFalse(b.decision(6).draw) // R1 beats ML_MAPPED in E1M5
    }

    @Test
    fun `bounds exclude unentered E1M5 extent`() {
        val s = sim()
        s.exploredSectors += 0
        val b = enteredE1M4(binding())
        b.syncFromSim(s)
        val before = b.bounds(s.map, margin = 0)
        assertNotNull(before)
        assertTrue(before!!.x2 <= 128, "E1M5 extent leaked into bounds: $before")
        b.state.enterOrigin("E1M5")
        assertTrue(b.onComputerMapPickup())
        val after = b.bounds(s.map, margin = 0)
        assertEquals(384, after!!.x2) // grey-revealed plain E1M5 line now counts
    }

    @Test
    fun `E1M4E1M5 factory offsets lines sectors and secrets`() {
        fun roomMap(secret: Boolean) = (MapLoader.load(
            (WadParser.parse(
                SyntheticMapWad.room(sectorSpecial = if (secret) 9 else 0),
            ) as WadResult.Ok).wad, "E1M1",
        ) as MapResult.Ok).map
        val b = StitchAutomapBinding.forE1M4E1M5(roomMap(false), roomMap(true))
        assertEquals(8, b.lines.size)
        assertEquals("E1M4", b.tagged(0)!!.origin)
        assertEquals("E1M5", b.tagged(4)!!.origin)
        assertEquals(setOf("E1M5:S0"), b.tagged(4)!!.secretInteriors)
        assertEquals("E1M5", b.sectorOrigins[1])
        assertEquals("E1M5:S0", b.secretSectors[1])
        assertThrows(IllegalArgumentException::class.java) {
            StitchAutomapBinding.forE1M4E1M5(
                roomMap(false), roomMap(true),
                seamLines = listOf(TaggedLine(8, "E1M4", seam = true)),
            )
        }
    }

    @Test
    fun `E1M6E1M7 factory offsets and namespaces secrets per origin`() {
        fun roomMap(secret: Boolean) = (MapLoader.load(
            (WadParser.parse(
                SyntheticMapWad.room(sectorSpecial = if (secret) 9 else 0),
            ) as WadResult.Ok).wad, "E1M1",
        ) as MapResult.Ok).map
        // Both origins secret at colliding sector index 0 (lane04 census
        // shape): ids must namespace, never cross-credit.
        val b = StitchAutomapBinding.forE1M6E1M7(roomMap(true), roomMap(true))
        assertEquals("E1M6", b.tagged(0)!!.origin)
        assertEquals("E1M7", b.tagged(4)!!.origin)
        assertEquals("E1M6:S0", b.secretSectors[0])
        assertEquals("E1M7:S0", b.secretSectors[1])
        assertEquals("E1M7", b.sectorOrigins[1])
        assertThrows(IllegalArgumentException::class.java) {
            StitchAutomapBinding.forE1M6E1M7(
                roomMap(false), roomMap(false),
                seamLines = listOf(TaggedLine(8, "E1M4", seam = true)),
            )
        }
    }
}
