package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * E1M8 + E1M9 hard-break plan tests (Round 4 lane 06). These two maps
 * are NOT a physical cluster: E1M9 is the secret map (virtual-only)
 * and E1M8 the boss singleton (boss-death exit, arena never grafted
 * or previewed). What is new versus E1M4+E1M5 / E1M6+E1M7 and tested
 * here: singleton entry legality (incl. no E1M8<->E1M9 seam at all),
 * fresh-state isolation across virtual seams in both directions,
 * R1-R9 masking inside a singleton lump, and validator rejection of
 * every co-residence variant. All geometry synthetic; authored-data
 * inputs are aggregate census counts only (Ops01-08 / plan_op1_op3).
 */
class StitchMaskE1M8E1M9Test {

    /** Two sectors: 0 ordinary, 1 secret (special 9). Lines: 0 plain
     *  wall of sector 0, 1 boundary 0|1, 2 interior wall of sector 1. */
    private fun syntheticSingleton(name: String): MapData {
        fun sector(special: Int) =
            Sector(0, 128, "FLOOR", "CEIL", 192, special, 0)
        fun side(sector: Int) = Sidedef(0, 0, "-", "-", "WALL", sector)
        return MapData(
            name = name,
            things = emptyList(),
            linedefs = listOf(
                Linedef(0, 1, 0, 0, 0, side0 = 0, side1 = -1),
                Linedef(1, 2, TaggedLine.ML_TWOSIDED, 0, 0, side0 = 1, side1 = 2),
                Linedef(2, 3, 0, 0, 0, side0 = 3, side1 = -1),
            ),
            sidedefs = listOf(side(0), side(0), side(1), side(1)),
            vertexes = listOf(Vertex(0, 0), Vertex(128, 0), Vertex(256, 0), Vertex(256, 128)),
            segs = emptyList(), subsectors = emptyList(), nodes = emptyList(),
            sectors = listOf(sector(0), sector(9)),
            rejectSize = 0, blockmap = null,
        )
    }

    // ---- Census / plan shape ----

    @Test
    fun `census constants and seam shapes match the hard-break plan`() {
        assertEquals(653, E1M8E1M9Plan.E1M9Secret.LINEDEFS)
        assertEquals(147, E1M8E1M9Plan.E1M9Secret.SECTORS)
        assertEquals(2, E1M8E1M9Plan.E1M9Secret.SECRET_SECTORS)
        assertEquals(333, E1M8E1M9Plan.E1M8Boss.LINEDEFS)
        assertEquals(74, E1M8E1M9Plan.E1M8Boss.SECTORS)
        assertEquals(1, E1M8E1M9Plan.E1M8Boss.SECRET_SECTORS)
        // Never co-resident: each origin list is a singleton.
        assertEquals(listOf("E1M9"), E1M8E1M9Plan.E1M9Secret.origins)
        assertEquals(listOf("E1M8"), E1M8E1M9Plan.E1M8Boss.origins)
        // Secret seams: virtual, never previewed.
        for (s in E1M8E1M9Plan.E1M9Secret.seams) {
            assertFalse(s.physical, "$s"); assertFalse(s.vista, "$s")
            assertTrue(s.keyReset, "$s"); assertTrue(s.checkpoint, "$s")
        }
        // Boss entry is the very seam E1M6+E1M7 exits through.
        assertEquals(E1M6E1M7Cluster.exitSeam, E1M8E1M9Plan.E1M8Boss.entrySeam)
        assertFalse(E1M8E1M9Plan.E1M8Boss.entrySeam.vista)
        // Bridge out may preview next-world sky only.
        val bridge = E1M8E1M9Plan.E1M8Boss.exitSeam
        assertEquals("bridge", bridge.kind); assertFalse(bridge.physical)
        assertTrue(bridge.vista); assertEquals("sky-landmark", bridge.vistaTarget)
        assertEquals(emptyList<String>(), E1M8E1M9Plan.validate())
    }

    // ---- Entry legality / fresh-state isolation ----

    @Test
    fun `only the legal entry seam enters each singleton, idempotently`() {
        val st9 = MaskState()
        val r9 = E1M8E1M9Plan.enterSingleton(
            st9, E1M8E1M9Plan.E1M9Secret.entrySeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(r9); assertTrue(r9!!.firstEntry)
        assertTrue(r9.keyReset); assertTrue(r9.checkpointArmed)
        assertTrue(st9.entered("E1M9")); assertFalse(st9.entered("E1M3"))
        val again = E1M8E1M9Plan.enterSingleton(
            st9, E1M8E1M9Plan.E1M9Secret.entrySeam, checkpointAlreadyArmed = true,
        )
        assertNotNull(again); assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset); assertFalse(again.checkpointArmed)

        val st8 = MaskState()
        val r8 = E1M8E1M9Plan.enterSingleton(
            st8, E1M8E1M9Plan.E1M8Boss.entrySeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(r8); assertTrue(st8.entered("E1M8"))
        assertFalse(st8.entered("E1M7"))
    }

    @Test
    fun `no e1m8-e1m9 seam and no exit seam can enter a singleton`() {
        val illegal = listOf(
            ClusterSeam("E1M8", "E1M9", kind = "mainline", physical = true),
            ClusterSeam("E1M9", "E1M8", kind = "mainline", physical = true),
            ClusterSeam("E1M8", "E1M9", kind = "bridge", physical = false, vista = true),
            E1M8E1M9Plan.E1M9Secret.exitSeam,
            E1M8E1M9Plan.E1M8Boss.exitSeam,
            ClusterSeam("E1M3", "E1M9", kind = "secret", physical = true),
            ClusterSeam("E1M7", "E1M8", kind = "boss-exit", physical = true),
        )
        for (seam in illegal) {
            val st = MaskState()
            assertNull(
                E1M8E1M9Plan.enterSingleton(st, seam, checkpointAlreadyArmed = false),
                "$seam",
            )
            assertFalse(st.entered("E1M8"), "$seam")
            assertFalse(st.entered("E1M9"), "$seam")
        }
    }

    @Test
    fun `host cluster reveal state does not carry into a singleton`() {
        // E1M6+E1M7 end-state: computer map held, secret credited.
        val host = MaskState()
        E1M6E1M7Cluster.enterCluster(
            host, E1M6E1M7Cluster.entrySeam, checkpointAlreadyArmed = false,
        )
        host.enterOrigin("E1M7")
        assertTrue(host.pickupComputerMap())
        host.enterSecret("E1M7:S1")

        // Boss break: fresh state, arena lines hidden until walked (R1/R9).
        val st = MaskState()
        E1M8E1M9Plan.enterSingleton(
            st, E1M8E1M9Plan.E1M8Boss.entrySeam, checkpointAlreadyArmed = false,
        )
        assertTrue(st.computerMapOrigins.isEmpty())
        assertTrue(st.secretsCredited.isEmpty())
        assertFalse(StitchMask.visible(TaggedLine(0, "E1M8"), st).draw)
        // Even a bogus carried-over computer-map scope cannot grey the
        // arena before entry: R1 beats R7 for an unentered origin.
        val leaked = MaskState(computerMapOrigins = mutableSetOf("E1M8"))
        assertFalse(StitchMask.visible(TaggedLine(0, "E1M8"), leaked).draw)
        assertEquals(
            "origin-unentered",
            StitchMask.visible(TaggedLine(0, "E1M8"), leaked).reason,
        )
    }

    @Test
    fun `e1m9 return re-enters e1m4-e1m5 through the double rejoin`() {
        // The exit seam object must be the E1M4+E1M5 secret-return entry.
        assertTrue(
            E1M8E1M9Plan.E1M9Secret.exitSeam in E1M4E1M5Cluster.entrySeams,
        )
        val cluster = MaskState()
        val r = E1M4E1M5Cluster.enterCluster(
            cluster, E1M8E1M9Plan.E1M9Secret.exitSeam,
            checkpointAlreadyArmed = false,
        )
        assertNotNull(r); assertTrue(r!!.firstEntry); assertTrue(r.keyReset)
        // Nothing from inside E1M9 is in the cluster state.
        assertFalse(cluster.entered("E1M9"))
        assertTrue(cluster.secretsCredited.isEmpty())
    }

    // ---- R1-R9 inside a singleton lump (binding path) ----

    @Test
    fun `singleton binding masks secret interior and boundary until entered`() {
        val b = StitchAutomapBinding.forE1M9(syntheticSingleton("E1M9"))
        assertEquals(mapOf(1 to "E1M9:S1"), b.secretSectors)
        assertEquals(setOf("E1M9"), b.sectorOrigins.values.toSet())
        // Before entry everything hides (R1), incl. always-draw shape.
        assertFalse(b.decision(0).draw); assertFalse(b.decision(1).draw)
        assertFalse(b.decision(2).draw)

        E1M8E1M9Plan.enterSingleton(
            b.state, E1M8E1M9Plan.E1M9Secret.entrySeam,
            checkpointAlreadyArmed = false,
        )
        // Unseen plain wall hides; secret interior hides (R4);
        // boundary unseen+unmapped hides (R5 unseen branch).
        assertFalse(b.decision(0).draw)
        assertEquals("secret-interior-unentered", b.decision(2).reason)
        assertFalse(b.decision(1).draw)
        // Computer map (if present) greys ordinary lines, disguises
        // the boundary, and still cannot reveal the interior (R4>R7).
        assertTrue(b.onComputerMapPickup())
        assertEquals(DrawStyle.GREY, b.decision(0).style)
        assertEquals(DrawStyle.SECRET_DISGUISED, b.decision(1).style)
        assertFalse(b.decision(2).draw)
        // Entering the secret normalises boundary + interior, credit once.
        assertTrue(b.state.enterSecret("E1M9:S1"))
        assertFalse(b.state.enterSecret("E1M9:S1"))
        assertEquals(DrawStyle.GREY, b.decision(1).style) // normalised: no longer disguised
        assertTrue(b.decision(2).draw)
    }

    @Test
    fun `boss singleton binding keeps arena secret masked and bounds revealed-only`() {
        val b = StitchAutomapBinding.forE1M8(syntheticSingleton("E1M8"))
        assertNull(b.bounds(syntheticSingleton("E1M8")))
        E1M8E1M9Plan.enterSingleton(
            b.state, E1M8E1M9Plan.E1M8Boss.entrySeam,
            checkpointAlreadyArmed = false,
        )
        b.state.markSeen(b.tagged(0)!!, Sighting.WALK)
        assertEquals(DrawStyle.WALL, b.decision(0).style)
        assertFalse(b.decision(2).draw) // secret interior, R4
        val bounds = b.bounds(syntheticSingleton("E1M8"))
        assertNotNull(bounds)
        // Only line 0 (x 0..128) revealed: extent must not reach x=256.
        assertTrue(bounds!!.x2 < 256 + 256, "$bounds")
        assertEquals(128 + 256, bounds.x2)
    }

    @Test
    fun `vista sighting of singleton geometry never maps it`() {
        val st = MaskState()
        val far = TaggedLine(7, "E1M8", flags = TaggedLine.ML_MAPPED)
        st.markSeen(far, Sighting.VISTA) // glimpsed before entry
        E1M8E1M9Plan.enterSingleton(
            st, E1M8E1M9Plan.E1M8Boss.entrySeam, checkpointAlreadyArmed = false,
        )
        // ML_MAPPED draws once entered (R8) -- but a plain vista-seen
        // line stays hidden (R9): the glimpse mapped nothing.
        val plain = TaggedLine(8, "E1M8")
        val st2 = MaskState()
        st2.markSeen(plain, Sighting.VISTA)
        E1M8E1M9Plan.enterSingleton(
            st2, E1M8E1M9Plan.E1M8Boss.entrySeam, checkpointAlreadyArmed = false,
        )
        assertFalse(StitchMask.visible(plain, st2).draw)
        assertEquals("vista-only", StitchMask.visible(plain, st2).reason)
    }

    // ---- Validator: co-residence is the leakage ----

    @Test
    fun `validator rejects every co-residence variant for e1m8 and e1m9`() {
        val variants = listOf(
            listOf("E1M8", "E1M9") to 986,
            listOf("E1M3", "E1M9") to 1679,
            listOf("E1M7", "E1M8") to 1291,
            listOf("E1M6", "E1M7", "E1M8") to 2643,
        )
        for ((origins, lines) in variants) {
            val errs = ClusterPlan.validate(
                origins = origins, linedefs = lines,
                shelfSpanX = 0, shelfSpanY = 0, seams = emptyList(),
                secretMaps = setOf("E1M9"), bossExitMaps = setOf("E1M8"),
            )
            assertTrue(errs.isNotEmpty(), "$origins must not validate")
            assertTrue(
                errs.any { it.contains("E1M9") || it.contains("E1M8") },
                "$origins: $errs",
            )
        }
        // Physical secret/boss seams and preview vistas also fail.
        val grafted = ClusterPlan.validate(
            origins = listOf("E1M8", "E1M9"), linedefs = 986,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam("E1M8", "E1M9", kind = "secret", physical = true, vista = true),
            ),
            secretMaps = setOf("E1M9"), bossExitMaps = setOf("E1M8"),
        )
        assertTrue(grafted.any { it.contains("secret map E1M9") }, "$grafted")
        assertTrue(grafted.any { it.contains("boss-exit map E1M8") }, "$grafted")
        assertTrue(grafted.any { it.contains("hard break") }, "$grafted")
        assertTrue(grafted.any { it.contains("vista on secret") }, "$grafted")
    }
}
