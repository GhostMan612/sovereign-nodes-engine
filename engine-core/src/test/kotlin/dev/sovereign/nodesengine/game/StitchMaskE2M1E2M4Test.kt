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
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * E2M1+E2M2+E2M3+E2M4 cluster masking tests (Round 5 lane 05: next
 * Op2 cluster, Ops01-08 cluster B). All geometry is synthetic; the
 * only authored-data inputs are aggregate census counts asserted
 * as constants. What is new versus the E1 pairs and therefore
 * tested here: four origins with three internal graft seams,
 * sequential internal crossings that cannot skip an origin, entry
 * reusing the E1M8 boss singleton's bridge exit seam, a chapter
 * exit to the E2M5 secret host (virtual, sky vista only), and
 * census honesty -- computer-map placement and shelf extents are
 * UNVERIFIED in the available metadata and asserted as such, never
 * as "none"/measured.
 */
class StitchMaskE2M1E2M4Test {

    private fun inE2M1(): MaskState {
        val st = MaskState()
        val r = E2M1E2M4Cluster.enterCluster(
            st, E2M1E2M4Cluster.entrySeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        return st
    }

    private fun cross(st: MaskState, index: Int): E2M1E2M4Cluster.EntryResult {
        val r = E2M1E2M4Cluster.crossInternalSeam(
            st, E2M1E2M4Cluster.internalSeams[index],
            checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        return r!!
    }

    // ---- Census + seam shape ----

    @Test
    fun `census constants sum across the four origins`() {
        assertEquals(listOf("E2M1", "E2M2", "E2M3", "E2M4"), E2M1E2M4Cluster.origins)
        assertEquals(4095, E2M1E2M4Cluster.LINEDEFS)
        assertEquals(4095, E2M1E2M4Cluster.linedefsByOrigin.values.sum())
        assertEquals(670, E2M1E2M4Cluster.SECTORS)
        assertEquals(670, E2M1E2M4Cluster.sectorsByOrigin.values.sum())
        assertEquals(32, E2M1E2M4Cluster.SECRET_SECTORS)
        assertEquals(32, E2M1E2M4Cluster.secretSectorsByOrigin.values.sum())
        // Op2 denominator /41 = E1M6+E1M7+E1M8 (4+4+1) + this cluster.
        assertEquals(41, 4 + 4 + 1 + E2M1E2M4Cluster.SECRET_SECTORS)
        assertEquals(E2M1E2M4Cluster.origins.toSet(), E2M1E2M4Cluster.linedefsByOrigin.keys)
        // Unverified metadata stays unverified, not asserted as fact.
        assertNull(E2M1E2M4Cluster.computerMapOrigins)
        assertEquals(0, E2M1E2M4Cluster.SHELF_SPAN_X)
        assertEquals(0, E2M1E2M4Cluster.SHELF_SPAN_Y)
    }

    @Test
    fun `seam shape - bridge in, three grafts, chapter out, no secret or boss origin`() {
        // Entry is the E1M8 boss plan's exit seam, object for object.
        assertSame(E1M8E1M9Plan.E1M8Boss.exitSeam, E2M1E2M4Cluster.entrySeam)
        assertEquals("bridge", E2M1E2M4Cluster.entrySeam.kind)
        assertFalse(E2M1E2M4Cluster.entrySeam.physical)
        assertTrue(E2M1E2M4Cluster.entrySeam.vista)
        assertEquals("sky-landmark", E2M1E2M4Cluster.entrySeam.vistaTarget)
        assertEquals(
            listOf("E2M1" to "E2M2", "E2M2" to "E2M3", "E2M3" to "E2M4"),
            E2M1E2M4Cluster.internalSeams.map { it.src to it.dst },
        )
        assertTrue(E2M1E2M4Cluster.internalSeams.all {
            it.physical && it.kind == "mainline" && it.vista &&
                it.vistaTarget == "sky-landmark" && it.keyReset && it.checkpoint
        })
        // Chapter exit to the secret host: virtual, sky vista only.
        assertEquals("E2M4" to "E2M5", E2M1E2M4Cluster.exitSeam.let { it.src to it.dst })
        assertEquals("chapter", E2M1E2M4Cluster.exitSeam.kind)
        assertFalse(E2M1E2M4Cluster.exitSeam.physical)
        assertEquals("sky-landmark", E2M1E2M4Cluster.exitSeam.vistaTarget)
        assertFalse("E2M5" in E2M1E2M4Cluster.origins)
        assertFalse("E2M9" in E2M1E2M4Cluster.origins)
        assertFalse("E2M8" in E2M1E2M4Cluster.origins)
        assertEquals(emptyList<String>(), E2M1E2M4Cluster.validate())
    }

    // ---- R1 at cluster spawn, all three unentered origins ----

    @Test
    fun `at E2M1 spawn zero lines draw from E2M2 E2M3 or E2M4`() {
        val st = inE2M1()
        val far = listOf("E2M2", "E2M3", "E2M4").flatMapIndexed { i, origin ->
            listOf(
                TaggedLine(1000 * (i + 1), origin),
                TaggedLine(1000 * (i + 1) + 1, origin, flags = TaggedLine.ML_MAPPED),
                TaggedLine(
                    1000 * (i + 1) + 2, origin,
                    boundsSecrets = setOf("$origin:S1"),
                ),
            )
        }
        far.forEach { st.markSeen(it, Sighting.VISTA) }
        st.seenLines += far.map { it.index } // even a bogus seen feed
        assertTrue(far.none { StitchMask.visible(it, st).draw })
        assertTrue(far.all { StitchMask.visible(it, st).reason == "origin-unentered" })
    }

    @Test
    fun `bridge entry starts from fresh state, nothing carries from E1M8`() {
        val prior = MaskState()
        E1M8E1M9Plan.enterSingleton(
            prior, E1M8E1M9Plan.E1M8Boss.entrySeam, checkpointAlreadyArmed = false,
        )
        assertTrue(prior.pickupComputerMap())
        prior.enterSecret("E1M8:S1")

        val st = MaskState()
        val r = E2M1E2M4Cluster.enterCluster(
            st, E2M1E2M4Cluster.entrySeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        assertTrue(r!!.firstEntry)
        assertTrue(r.keyReset)
        assertTrue(r.checkpointArmed)
        assertTrue(st.computerMapOrigins.isEmpty())
        assertTrue(st.secretsCredited.isEmpty())
        assertFalse(st.entered("E1M8"))
        assertFalse(st.entered("E2M2"))
        assertFalse(StitchMask.visible(TaggedLine(10, "E2M1"), st).draw)
    }

    @Test
    fun `only the bridge seam can enter the cluster`() {
        val illegal = E2M1E2M4Cluster.internalSeams + listOf(
            E2M1E2M4Cluster.exitSeam,
            ClusterSeam("E1M8", "E2M1", kind = "bridge", physical = true, vista = true),
            ClusterSeam("E2M9", "E2M1", kind = "secret-return", physical = false),
        )
        for (seam in illegal) {
            val st = MaskState()
            assertNull(
                E2M1E2M4Cluster.enterCluster(st, seam, checkpointAlreadyArmed = false),
                "$seam",
            )
            assertFalse(st.entered("E2M1"), "$seam")
        }
    }

    // ---- Sequential internal crossings ----

    @Test
    fun `internal crossings are sequential and cannot skip an origin`() {
        val st = inE2M1()
        // E2M2->E2M3 and E2M3->E2M4 are illegal before their sources.
        for (index in listOf(1, 2)) {
            assertNull(
                E2M1E2M4Cluster.crossInternalSeam(
                    st, E2M1E2M4Cluster.internalSeams[index],
                    checkpointAlreadyArmed = false,
                ),
            )
        }
        assertFalse(st.entered("E2M3"))
        assertFalse(st.entered("E2M4"))
        // Entry/exit seams are not internal crossings either.
        assertNull(
            E2M1E2M4Cluster.crossInternalSeam(
                st, E2M1E2M4Cluster.exitSeam, checkpointAlreadyArmed = false,
            ),
        )
        val r1 = cross(st, 0)
        assertTrue(r1.firstEntry && r1.keyReset && r1.checkpointArmed)
        assertEquals("E2M2", st.currentOrigin)
        // Still cannot skip E2M3.
        assertNull(
            E2M1E2M4Cluster.crossInternalSeam(
                st, E2M1E2M4Cluster.internalSeams[2],
                checkpointAlreadyArmed = false,
            ),
        )
        assertTrue(cross(st, 1).checkpointArmed)
        assertTrue(cross(st, 2).checkpointArmed)
        assertEquals("E2M4", st.currentOrigin)
        assertTrue(E2M1E2M4Cluster.origins.all { st.entered(it) })
    }

    @Test
    fun `repeat entry and repeat crossing reset keys but never clobber`() {
        val st = inE2M1()
        assertTrue(st.pickupComputerMap())
        val again = E2M1E2M4Cluster.enterCluster(
            st, E2M1E2M4Cluster.entrySeam, checkpointAlreadyArmed = true,
        )
        assertNotNull(again)
        assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset)
        assertFalse(again.checkpointArmed)
        assertEquals(setOf("E2M1"), st.computerMapOrigins)

        assertTrue(cross(st, 0).firstEntry)
        // Backtrack (host enterOrigin, no key reset), then cross again.
        st.enterOrigin("E2M1")
        val recross = E2M1E2M4Cluster.crossInternalSeam(
            st, E2M1E2M4Cluster.internalSeams[0], checkpointAlreadyArmed = true,
        )
        assertNotNull(recross)
        assertFalse(recross!!.firstEntry)
        assertTrue(recross.keyReset)
        assertFalse(recross.checkpointArmed)
        assertEquals(setOf("E2M1"), st.computerMapOrigins) // reveal kept
    }

    // ---- R7 computer-map scoping across four origins ----
    // Placement is UNVERIFIED; these exercise scope logic for a
    // pickup in whichever origin, synthetic events only.

    @Test
    fun `computer map reveals only its pickup origin across all four`() {
        val st = inE2M1()
        cross(st, 0) // E2M1 computer map deliberately skipped
        assertTrue(st.pickupComputerMap()) // picked up in E2M2
        assertEquals(
            DrawStyle.GREY, StitchMask.visible(TaggedLine(2000, "E2M2"), st).style,
        )
        // Not the E2M1 remainder, not unentered E2M3/E2M4.
        assertFalse(StitchMask.visible(TaggedLine(10, "E2M1"), st).draw)
        assertFalse(StitchMask.visible(TaggedLine(3000, "E2M3"), st).draw)
        // Crossing on does not retroactively grey-reveal E2M3.
        cross(st, 1)
        assertFalse(StitchMask.visible(TaggedLine(3000, "E2M3"), st).draw)
        // A later pickup accumulates its own scope independently.
        cross(st, 2)
        assertTrue(st.pickupComputerMap()) // E2M4
        assertEquals(setOf("E2M2", "E2M4"), st.computerMapOrigins)
        assertEquals(
            DrawStyle.GREY, StitchMask.visible(TaggedLine(4000, "E2M4"), st).style,
        )
        assertFalse(StitchMask.visible(TaggedLine(3000, "E2M3"), st).draw)
    }

    @Test
    fun `computer map cannot reveal secret interiors, boundary stays disguised`() {
        val st = inE2M1()
        cross(st, 0)
        assertTrue(st.pickupComputerMap())
        val interior = TaggedLine(2001, "E2M2", secretInteriors = setOf("E2M2:S1"))
        assertFalse(StitchMask.visible(interior, st).draw)
        val boundary = TaggedLine(
            2002, "E2M2",
            flags = TaggedLine.ML_TWOSIDED, boundsSecrets = setOf("E2M2:S1"),
        )
        assertEquals(
            DrawStyle.SECRET_DISGUISED, StitchMask.visible(boundary, st).style,
        )
        // Dontdraw and ml-secret disguise hold in-cluster (rule-level;
        // flag census for E2 is unverified, counts not asserted).
        val dont = TaggedLine(2003, "E2M2", flags = TaggedLine.ML_DONTDRAW)
        st.markSeen(dont, Sighting.WALK)
        assertFalse(StitchMask.visible(dont, st).draw)
        val disguised = TaggedLine(
            2004, "E2M2",
            flags = TaggedLine.ML_TWOSIDED or TaggedLine.ML_SECRET,
        )
        assertEquals(
            DrawStyle.SECRET_DISGUISED, StitchMask.visible(disguised, st).style,
        )
    }

    // ---- Secret namespacing + denominator ----

    @Test
    fun `same sector index in four origins is four different secrets`() {
        val st = inE2M1()
        assertTrue(st.enterSecret("E2M1:S1"))
        cross(st, 0); cross(st, 1); cross(st, 2)
        for (origin in listOf("E2M2", "E2M3", "E2M4")) {
            val interior = TaggedLine(
                5000, origin, secretInteriors = setOf("$origin:S1"),
            )
            assertFalse(StitchMask.visible(interior, st).draw, origin)
            assertTrue(st.enterSecret("$origin:S1"), origin)
            assertFalse(st.enterSecret("$origin:S1"), origin) // credit once
        }
        assertEquals(4, st.secretsCredited.size)
    }

    @Test
    fun `secret denominator is the census 32 and survives merge`() {
        val st = inE2M1()
        val ids = E2M1E2M4Cluster.secretSectorsByOrigin.flatMap { (origin, n) ->
            (1..n).map { "$origin:S$it" }
        }
        assertEquals(32, ids.size)
        ids.forEach { assertTrue(st.enterSecret(it)) }
        val merged = MaskState().merge(st)
        ids.forEach { assertFalse(merged.enterSecret(it)) }
        assertEquals(32, merged.secretsCredited.size)
        // Merge cannot invent an unentered origin.
        val fresh = MaskState().merge(inE2M1())
        assertFalse(fresh.entered("E2M2"))
    }

    // ---- Seam connectors, vista, bounds ----

    @Test
    fun `each seam connector draws only after its own threshold`() {
        val st = inE2M1()
        val connectors = E2M1E2M4Cluster.internalSeams.mapIndexed { i, seam ->
            TaggedLine(9000 + i, seam.id, seam = true)
        }
        assertTrue(connectors.none { StitchMask.visible(it, st).draw })
        cross(st, 0) // approaches seam 0 only
        assertEquals(DrawStyle.CONNECTOR, StitchMask.visible(connectors[0], st).style)
        assertFalse(StitchMask.visible(connectors[1], st).draw)
        assertFalse(StitchMask.visible(connectors[2], st).draw)
    }

    @Test
    fun `vista through a graft aperture maps nothing, even after entry`() {
        val st = inE2M1()
        val far = TaggedLine(2000, "E2M2")
        st.markSeen(far, Sighting.VISTA)
        assertFalse(StitchMask.visible(far, st).draw)
        cross(st, 0)
        assertFalse(StitchMask.visible(far, st).draw) // glimpse != knowledge
        st.markSeen(far, Sighting.SIGHT)
        assertTrue(StitchMask.visible(far, st).draw)
    }

    @Test
    fun `automap bounds exclude unentered origin extents`() {
        // Synthetic extents only: shelf measurement is unverified.
        val st = inE2M1()
        val own = TaggedLine(10, "E2M1")
        val far = TaggedLine(4000, "E2M4", flags = TaggedLine.ML_MAPPED)
        st.markSeen(own, Sighting.WALK)
        val bounds = StitchMask.automapBounds(
            listOf(own, far),
            mapOf(
                10 to StitchMask.Extent(0, 0, 512, 512),
                4000 to StitchMask.Extent(9000, 0, 12000, 4000),
            ),
            st,
        )
        assertNotNull(bounds)
        assertTrue(bounds!!.x2 <= 512 + 256, "$bounds")
        assertTrue(bounds.y2 <= 512 + 256, "$bounds")
    }

    // ---- Automap binding factory ----

    private fun synthMap(): MapData {
        fun sector(special: Int) = Sector(0, 128, "F", "F", 192, special, 0)
        fun side(sec: Int) = Sidedef(0, 0, "-", "-", "-", sec)
        return MapData(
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
    }

    @Test
    fun `binding offsets four origins and namespaces their secrets`() {
        val seamLine = TaggedLine(
            8, E2M1E2M4Cluster.internalSeams[0].id, seam = true,
        )
        val b = StitchAutomapBinding.forE2M1E2M4(
            synthMap(), synthMap(), synthMap(), synthMap(),
            seamLines = listOf(seamLine),
        )
        assertEquals(9, b.lines.size) // 4 origins x 2 lines + 1 seam
        assertEquals(
            listOf("E2M1", "E2M1", "E2M2", "E2M2", "E2M3", "E2M3", "E2M4", "E2M4"),
            (0..7).map { b.tagged(it)!!.origin },
        )
        // Sector 1 is secret in every synthetic origin; ids differ.
        assertEquals(setOf("E2M1:S1"), b.tagged(0)!!.boundsSecrets)
        assertEquals(setOf("E2M4:S1"), b.tagged(6)!!.boundsSecrets)
        assertEquals(setOf("E2M4:S1"), b.tagged(7)!!.secretInteriors)
        assertEquals(
            mapOf(1 to "E2M1:S1", 3 to "E2M2:S1", 5 to "E2M3:S1", 7 to "E2M4:S1"),
            b.secretSectors,
        )
        assertEquals("E2M3", b.sectorOrigins[4])
        // Untagged lines fail closed; unentered origins stay hidden.
        assertFalse(b.decision(99).draw)
        E2M1E2M4Cluster.enterCluster(
            b.state, E2M1E2M4Cluster.entrySeam, checkpointAlreadyArmed = false,
        )
        assertFalse(b.decision(6).draw) // E2M4 line, R1
        assertFalse(b.decision(8).draw) // seam not approached yet
    }

    @Test
    fun `binding refuses seam lines naming entry exit or foreign seams`() {
        for (bad in listOf(
            TaggedLine(8, E2M1E2M4Cluster.entrySeam.id, seam = true),
            TaggedLine(8, E2M1E2M4Cluster.exitSeam.id, seam = true),
            TaggedLine(8, "SEAM:E2M5>E2M9", seam = true),
            TaggedLine(8, E2M1E2M4Cluster.internalSeams[0].id, seam = false),
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                StitchAutomapBinding.forE2M1E2M4(
                    synthMap(), synthMap(), synthMap(), synthMap(),
                    seamLines = listOf(bad),
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            StitchAutomapBinding.forOrigins(
                listOf("E2M1" to synthMap(), "E2M1" to synthMap()),
                emptySet(),
            )
        }
    }

    // ---- Validator negatives ----

    @Test
    fun `validator rejects grafting the chapter exit or secret and boss maps`() {
        val chapterGraft = ClusterPlan.validate(
            origins = E2M1E2M4Cluster.origins + "E2M5",
            linedefs = E2M1E2M4Cluster.LINEDEFS + 1353,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam("E2M4", "E2M5", kind = "chapter", physical = true),
            ),
        )
        assertTrue(chapterGraft.any { it.contains("hard break") }, "$chapterGraft")

        val secretGraft = ClusterPlan.validate(
            origins = E2M1E2M4Cluster.origins + "E2M9",
            linedefs = E2M1E2M4Cluster.LINEDEFS + 166,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam(
                    "E2M5", "E2M9", kind = "secret",
                    physical = true, vista = true,
                ),
            ),
            secretMaps = setOf("E2M9"),
        )
        assertTrue(
            secretGraft.any { it.contains("secret map E2M9") }, "$secretGraft",
        )
        assertTrue(
            secretGraft.any { it.contains("vista on secret") }, "$secretGraft",
        )

        val bossGraft = ClusterPlan.validate(
            origins = listOf("E2M7", "E2M8"), linedefs = 1764 + 218,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam("E2M7", "E2M8", kind = "boss-exit", physical = true),
            ),
            bossExitMaps = setOf("E2M8"),
        )
        assertTrue(
            bossGraft.any { it.contains("boss-exit map E2M8") }, "$bossGraft",
        )
    }

    @Test
    fun `validator rejects physical bridge and unguarded internal graft`() {
        val physicalBridge = ClusterPlan.validate(
            origins = listOf("E1M8") + E2M1E2M4Cluster.origins,
            linedefs = 333 + E2M1E2M4Cluster.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam(
                    "E1M8", "E2M1", kind = "bridge",
                    physical = true, vista = true,
                ),
            ),
            bossExitMaps = setOf("E1M8"),
        )
        assertTrue(physicalBridge.any { it.contains("hard break") }, "$physicalBridge")
        assertTrue(
            physicalBridge.any { it.contains("boss-exit map E1M8") },
            "$physicalBridge",
        )

        val unguarded = ClusterPlan.validate(
            origins = E2M1E2M4Cluster.origins,
            linedefs = E2M1E2M4Cluster.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                E2M1E2M4Cluster.internalSeams[1].copy(
                    soundBlocked = false, keyReset = false,
                    checkpoint = false, spawnInSeam = true,
                ),
            ),
        )
        assertTrue(unguarded.any { it.contains("sound-block") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("keys not reset") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("no destination checkpoint") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("director spawn in seam") }, "$unguarded")
    }
}
