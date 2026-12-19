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
 * E1M6+E1M7 cluster masking tests (Round 3 lane 04: next physical
 * cluster beyond E1M4+E1M5). All geometry is synthetic; the only
 * authored-data inputs are aggregate census counts asserted as
 * constants. What is new versus E1M4+E1M5 and therefore tested here:
 * a single chapter entry (not a double rejoin), a computer area map
 * in EACH origin (R7 scoping both directions, pickups accumulate),
 * secret-id namespacing across origins with colliding sector
 * indices, and a boss-exit break that must be neither grafted nor
 * vista-previewed.
 */
class StitchMaskE1M6E1M7Test {

    private fun inE1M6(): MaskState {
        val st = MaskState()
        val r = E1M6E1M7Cluster.enterCluster(
            st, E1M6E1M7Cluster.entrySeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        return st
    }

    private fun crossToE1M7(st: MaskState) {
        st.approachSeam(E1M6E1M7Cluster.internalSeam.id)
        st.enterOrigin("E1M7")
    }

    // ---- R1 at cluster spawn ----

    @Test
    fun `at E1M6 spawn zero E1M7 lines draw, whatever their flags or sightings`() {
        val st = inE1M6()
        val far = listOf(
            TaggedLine(2000, "E1M7"),
            TaggedLine(2001, "E1M7", flags = TaggedLine.ML_MAPPED),
            TaggedLine(2002, "E1M7", flags = TaggedLine.ML_TWOSIDED),
            TaggedLine(2003, "E1M7", boundsSecrets = setOf("E1M7:S1")),
        )
        far.forEach { st.markSeen(it, Sighting.VISTA) }
        st.seenLines += far.map { it.index } // even a bogus seen feed
        assertTrue(far.none { StitchMask.visible(it, st).draw })
        assertTrue(far.all { StitchMask.visible(it, st).reason == "origin-unentered" })
    }

    @Test
    fun `chapter entry starts from fresh state, nothing carries from E1M4+E1M5`() {
        // Prior cluster end-state: E1M5 computer map held, secrets credited.
        val prior = MaskState()
        E1M4E1M5Cluster.enterCluster(
            prior, E1M4E1M5Cluster.entrySeams[0], checkpointAlreadyArmed = false,
        )
        prior.enterOrigin("E1M5")
        assertTrue(prior.pickupComputerMap())
        prior.enterSecret("E1M5:S1")

        // Chapter break: fresh state, legal entry only via entrySeam.
        val st = MaskState()
        val r = E1M6E1M7Cluster.enterCluster(
            st, E1M6E1M7Cluster.entrySeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        assertTrue(r!!.firstEntry)
        assertTrue(r.keyReset)
        assertTrue(r.checkpointArmed)
        assertTrue(st.computerMapOrigins.isEmpty())
        assertTrue(st.secretsCredited.isEmpty())
        assertFalse(st.entered("E1M5"))
        assertFalse(st.entered("E1M7"))
        // An unseen E1M6 line is not grey-revealed by the old E1M5 map.
        assertFalse(StitchMask.visible(TaggedLine(10, "E1M6"), st).draw)
    }

    // ---- R7 both directions: a computer map in each origin ----

    @Test
    fun `E1M6 computer map reveals E1M6 only, not unentered E1M7`() {
        val st = inE1M6()
        assertTrue(st.pickupComputerMap())
        val own = TaggedLine(10, "E1M6")
        val far = TaggedLine(2000, "E1M7")
        assertEquals(DrawStyle.GREY, StitchMask.visible(own, st).style)
        assertFalse(StitchMask.visible(far, st).draw)
        // Crossing the seam does not retroactively grey-reveal E1M7.
        crossToE1M7(st)
        assertFalse(StitchMask.visible(far, st).draw)
        assertEquals(DrawStyle.GREY, StitchMask.visible(own, st).style)
    }

    @Test
    fun `E1M7 computer map reveals E1M7 only, not the E1M6 remainder`() {
        val st = inE1M6()
        crossToE1M7(st) // E1M6 computer map deliberately skipped
        assertTrue(st.pickupComputerMap())
        assertEquals(setOf("E1M7"), st.computerMapOrigins)
        assertEquals(
            DrawStyle.GREY,
            StitchMask.visible(TaggedLine(2000, "E1M7"), st).style,
        )
        // Backtracking does not spill the E1M7 reveal into E1M6.
        st.enterOrigin("E1M6")
        assertFalse(StitchMask.visible(TaggedLine(10, "E1M6"), st).draw)
    }

    @Test
    fun `both computer maps accumulate independently, second pickup is not refused`() {
        val st = inE1M6()
        assertTrue(st.pickupComputerMap())
        assertFalse(st.pickupComputerMap()) // same origin again: no-op
        crossToE1M7(st)
        assertTrue(st.pickupComputerMap()) // other origin: new scope
        assertEquals(setOf("E1M6", "E1M7"), st.computerMapOrigins)
        assertEquals(
            DrawStyle.GREY,
            StitchMask.visible(TaggedLine(10, "E1M6"), st).style,
        )
        assertEquals(
            DrawStyle.GREY,
            StitchMask.visible(TaggedLine(2000, "E1M7"), st).style,
        )
    }

    @Test
    fun `computer maps still cannot reveal secret interiors in either origin`() {
        val st = inE1M6()
        assertTrue(st.pickupComputerMap())
        val interior6 = TaggedLine(11, "E1M6", secretInteriors = setOf("E1M6:S1"))
        assertFalse(StitchMask.visible(interior6, st).draw)
        crossToE1M7(st)
        assertTrue(st.pickupComputerMap())
        val interior7 = TaggedLine(2001, "E1M7", secretInteriors = setOf("E1M7:S1"))
        assertFalse(StitchMask.visible(interior7, st).draw)
        // Boundary lines disguise against the computer map, never two-sided.
        val boundary7 = TaggedLine(
            2002, "E1M7",
            flags = TaggedLine.ML_TWOSIDED, boundsSecrets = setOf("E1M7:S1"),
        )
        assertEquals(
            DrawStyle.SECRET_DISGUISED, StitchMask.visible(boundary7, st).style,
        )
    }

    // ---- Secret namespacing + credit denominator ----

    @Test
    fun `same sector index in both origins is two different secrets`() {
        val st = inE1M6()
        assertTrue(st.enterSecret("E1M6:S1"))
        crossToE1M7(st)
        // E1M7:S1 must not be pre-entered by E1M6:S1, and credits apart.
        val interior7 = TaggedLine(2001, "E1M7", secretInteriors = setOf("E1M7:S1"))
        assertFalse(StitchMask.visible(interior7, st).draw)
        assertTrue(st.enterSecret("E1M7:S1"))
        assertFalse(st.enterSecret("E1M7:S1")) // credit exactly once
        st.markSeen(interior7, Sighting.WALK) // entered + seen: now draws
        assertTrue(StitchMask.visible(interior7, st).draw)
        assertEquals(2, st.secretsCredited.size)
    }

    @Test
    fun `secret credit denominator is the census eight and survives merge`() {
        assertEquals(8, E1M6E1M7Cluster.SECRET_SECTORS)
        val st = inE1M6()
        val ids = (1..4).map { "E1M6:S$it" } + (1..4).map { "E1M7:S$it" }
        ids.forEach { assertTrue(st.enterSecret(it)) }
        assertEquals(8, st.secretsCredited.size)
        val merged = MaskState().merge(st)
        ids.forEach { assertFalse(merged.enterSecret(it)) }
        assertEquals(8, merged.secretsCredited.size)
    }

    @Test
    fun `tagging namespaces secret ids by origin at merged-lump offsets`() {
        fun sector(special: Int) = Sector(0, 128, "F", "F", 192, special, 0)
        fun side(sec: Int) = Sidedef(0, 0, "-", "-", "-", sec)
        fun synth() = MapData(
            name = "SYNTH",
            things = emptyList(),
            linedefs = listOf(
                Linedef(0, 1, TaggedLine.ML_TWOSIDED, 0, 0, 0, 1),
                Linedef(0, 1, 0, 0, 0, 1, -1),
            ),
            sidedefs = listOf(side(0), side(1)),
            vertexes = listOf(Vertex(0, 0), Vertex(64, 0)),
            segs = emptyList(), subsectors = emptyList(), nodes = emptyList(),
            sectors = listOf(sector(0), sector(9)),
            rejectSize = 0, blockmap = null,
        )
        // Identical synthetic maps tagged as each origin: sector index 1
        // in both, ids must still differ; E1M7 lines offset past E1M6's
        // census linedef count.
        val a = StitchMask.tagOrigin(synth(), "E1M6")
        val b = StitchMask.tagOrigin(synth(), "E1M7", indexOffset = 1352)
        assertEquals(setOf("E1M6:S1"), a[0].boundsSecrets)
        assertEquals(setOf("E1M7:S1"), b[0].boundsSecrets)
        assertEquals(setOf("E1M7:S1"), b[1].secretInteriors)
        assertEquals(1352, b[0].index)
    }

    // ---- Seam, vista, dontdraw ----

    @Test
    fun `seam connector hidden until threshold approached`() {
        val st = inE1M6()
        val seamLine = TaggedLine(
            3000, E1M6E1M7Cluster.internalSeam.id, seam = true,
        )
        assertFalse(StitchMask.visible(seamLine, st).draw)
        st.approachSeam(E1M6E1M7Cluster.internalSeam.id)
        val d = StitchMask.visible(seamLine, st)
        assertTrue(d.draw)
        assertEquals(DrawStyle.CONNECTOR, d.style)
    }

    @Test
    fun `vista through internal aperture maps nothing in E1M7, even after entry`() {
        val st = inE1M6()
        val far = TaggedLine(2000, "E1M7")
        st.markSeen(far, Sighting.VISTA)
        assertFalse(StitchMask.visible(far, st).draw)
        crossToE1M7(st)
        assertFalse(StitchMask.visible(far, st).draw) // glimpse != knowledge
        st.markSeen(far, Sighting.SIGHT)
        assertTrue(StitchMask.visible(far, st).draw)
    }

    @Test
    fun `dontdraw hidden in both origins even when seen and computer-mapped`() {
        // Census: ML_DONTDRAW in both origins (9 + 11), unlike E1M4.
        val st = inE1M6()
        assertTrue(st.pickupComputerMap())
        val d6 = TaggedLine(12, "E1M6", flags = TaggedLine.ML_DONTDRAW)
        st.markSeen(d6, Sighting.WALK)
        assertFalse(StitchMask.visible(d6, st).draw)
        crossToE1M7(st)
        assertTrue(st.pickupComputerMap())
        val d7 = TaggedLine(2003, "E1M7", flags = TaggedLine.ML_DONTDRAW)
        st.markSeen(d7, Sighting.WALK)
        assertFalse(StitchMask.visible(d7, st).draw)
    }

    @Test
    fun `ml-secret line bounding no secret sector never normalises`() {
        // Census: 45 of 51 ML_SECRET lines bound no secret sector.
        val st = inE1M6()
        assertTrue(st.pickupComputerMap())
        val line = TaggedLine(
            13, "E1M6",
            flags = TaggedLine.ML_TWOSIDED or TaggedLine.ML_SECRET,
        )
        assertEquals(
            DrawStyle.SECRET_DISGUISED, StitchMask.visible(line, st).style,
        )
        st.markSeen(line, Sighting.WALK)
        assertEquals(
            DrawStyle.SECRET_DISGUISED, StitchMask.visible(line, st).style,
        )
    }

    @Test
    fun `automap bounds exclude unentered E1M7 shelf extent`() {
        val st = inE1M6()
        val own = TaggedLine(10, "E1M6")
        val far = TaggedLine(2000, "E1M7", flags = TaggedLine.ML_MAPPED)
        st.markSeen(own, Sighting.WALK)
        val bounds = StitchMask.automapBounds(
            listOf(own, far),
            mapOf(
                10 to StitchMask.Extent(0, 0, 512, 512),
                2000 to StitchMask.Extent(6000, 0, 10320, 4768),
            ),
            st,
        )
        assertNotNull(bounds)
        assertTrue(bounds!!.x2 <= 512 + 256, "$bounds")
        assertTrue(bounds.y2 <= 512 + 256, "$bounds")
    }

    // ---- Entry semantics ----

    @Test
    fun `repeat entry is idempotent, resets keys, never clobbers checkpoint or reveal`() {
        val st = inE1M6()
        assertTrue(st.pickupComputerMap())
        val r = E1M6E1M7Cluster.enterCluster(
            st, E1M6E1M7Cluster.entrySeam, checkpointAlreadyArmed = true,
        )
        assertNotNull(r)
        assertFalse(r!!.firstEntry)
        assertTrue(r.keyReset)
        assertFalse(r.checkpointArmed)
        assertEquals(setOf("E1M6"), st.computerMapOrigins) // reveal kept
        assertFalse(st.entered("E1M7"))
    }

    @Test
    fun `only the chapter seam can enter the cluster`() {
        val illegal = listOf(
            E1M6E1M7Cluster.internalSeam,
            E1M6E1M7Cluster.exitSeam,
            ClusterSeam("E1M9", "E1M6", kind = "secret-return", physical = false),
            ClusterSeam("E1M5", "E1M6", kind = "mainline", physical = true),
        )
        for (seam in illegal) {
            val st = MaskState()
            assertNull(
                E1M6E1M7Cluster.enterCluster(st, seam, checkpointAlreadyArmed = false),
                "$seam",
            )
            assertFalse(st.entered("E1M6"), "$seam")
        }
    }

    @Test
    fun `snapshot merge never un-reveals and never reveals the unentered`() {
        val early = inE1M6()
        assertTrue(early.pickupComputerMap())
        val late = early.copy()
        crossToE1M7(late)
        assertTrue(late.pickupComputerMap())
        val merged = early.merge(late)
        assertEquals(setOf("E1M6", "E1M7"), merged.computerMapOrigins)
        assertEquals("E1M7", merged.currentOrigin)
        // Merging a pre-crossing snapshot over a crossed one keeps E1M7
        // entered (monotone) but cannot invent it from nothing.
        val fresh = MaskState().merge(inE1M6())
        assertFalse(fresh.entered("E1M7"))
        assertTrue(fresh.computerMapOrigins.isEmpty())
    }

    // ---- Cluster plan gates ----

    @Test
    fun `e1m6-e1m7 plan passes bake gates with census constants`() {
        assertEquals(2310, E1M6E1M7Cluster.LINEDEFS)
        assertEquals(420, E1M6E1M7Cluster.SECTORS)
        assertEquals(setOf("E1M6", "E1M7"), E1M6E1M7Cluster.computerMapOrigins)
        assertFalse("E1M8" in E1M6E1M7Cluster.origins)
        val errs = ClusterPlan.validate(
            origins = E1M6E1M7Cluster.origins,
            linedefs = E1M6E1M7Cluster.LINEDEFS,
            shelfSpanX = E1M6E1M7Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M6E1M7Cluster.SHELF_SPAN_Y,
            seams = E1M6E1M7Cluster.seams,
            bossExitMaps = setOf("E1M8"),
        )
        assertEquals(emptyList<String>(), errs)
    }

    @Test
    fun `validator rejects grafting or previewing the boss arena`() {
        val grafted = ClusterPlan.validate(
            origins = listOf("E1M6", "E1M7", "E1M8"), linedefs = 2643,
            shelfSpanX = E1M6E1M7Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M6E1M7Cluster.SHELF_SPAN_Y,
            seams = listOf(
                E1M6E1M7Cluster.internalSeam,
                ClusterSeam("E1M7", "E1M8", kind = "boss-exit", physical = true),
            ),
            bossExitMaps = setOf("E1M8"),
        )
        assertTrue(grafted.any { it.contains("boss-exit map E1M8") }, "$grafted")
        assertTrue(grafted.any { it.contains("hard break") }, "$grafted")

        val previewed = ClusterPlan.validate(
            origins = E1M6E1M7Cluster.origins,
            linedefs = E1M6E1M7Cluster.LINEDEFS,
            shelfSpanX = E1M6E1M7Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M6E1M7Cluster.SHELF_SPAN_Y,
            seams = listOf(E1M6E1M7Cluster.exitSeam.copy(vista = true)),
            bossExitMaps = setOf("E1M8"),
        )
        assertTrue(
            previewed.any { it.contains("vista on boss-exit") }, "$previewed",
        )

        val vistaTargetBoss = ClusterPlan.validate(
            origins = E1M6E1M7Cluster.origins,
            linedefs = E1M6E1M7Cluster.LINEDEFS,
            shelfSpanX = E1M6E1M7Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M6E1M7Cluster.SHELF_SPAN_Y,
            seams = listOf(
                E1M6E1M7Cluster.internalSeam.copy(vistaTarget = "boss"),
            ),
        )
        assertTrue(
            vistaTargetBoss.any { it.contains("vista targets boss") },
            "$vistaTargetBoss",
        )
    }

    @Test
    fun `validator rejects physical chapter entry and unguarded internal graft`() {
        val physicalChapter = ClusterPlan.validate(
            origins = listOf("E1M5", "E1M6", "E1M7"), linedefs = 3135,
            shelfSpanX = E1M6E1M7Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M6E1M7Cluster.SHELF_SPAN_Y,
            seams = listOf(
                ClusterSeam("E1M5", "E1M6", kind = "chapter", physical = true),
                E1M6E1M7Cluster.internalSeam,
            ),
        )
        assertTrue(
            physicalChapter.any { it.contains("hard break") }, "$physicalChapter",
        )

        val unguarded = ClusterPlan.validate(
            origins = E1M6E1M7Cluster.origins,
            linedefs = E1M6E1M7Cluster.LINEDEFS,
            shelfSpanX = E1M6E1M7Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M6E1M7Cluster.SHELF_SPAN_Y,
            seams = listOf(
                E1M6E1M7Cluster.internalSeam.copy(
                    soundBlocked = false, keyReset = false,
                ),
            ),
        )
        assertTrue(unguarded.any { it.contains("sound-block") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("keys not reset") }, "$unguarded")
    }
}
