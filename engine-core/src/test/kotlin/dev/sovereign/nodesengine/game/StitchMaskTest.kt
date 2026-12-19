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
 * E1M4+E1M5 cluster masking tests (Round 2 lane 06). All geometry is
 * synthetic; the only authored-data inputs are aggregate census counts
 * asserted as constants. Scenario: player enters E1M4 via a virtual
 * rejoin seam, crosses the physical seam into E1M5, and picks up the
 * cluster's only computer area map there (census: E1M5, not E1M4).
 */
class StitchMaskTest {

    private fun inE1M4(): MaskState {
        val st = MaskState()
        val r = E1M4E1M5Cluster.enterCluster(
            st, E1M4E1M5Cluster.entrySeams[0], checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        return st
    }

    private fun inE1M5WithComputerMap(): MaskState {
        val st = inE1M4()
        st.approachSeam(E1M4E1M5Cluster.internalSeam.id)
        st.enterOrigin("E1M5")
        assertTrue(st.pickupComputerMap())
        return st
    }

    // ---- R1: the load-bearing rule, at cluster spawn ----

    @Test
    fun `at E1M4 spawn zero E1M5 lines draw, whatever their flags or sightings`() {
        val st = inE1M4()
        val e1m5 = listOf(
            TaggedLine(900, "E1M5"),
            TaggedLine(901, "E1M5", flags = TaggedLine.ML_MAPPED),
            TaggedLine(902, "E1M5", flags = TaggedLine.ML_TWOSIDED),
            TaggedLine(903, "E1M5", boundsSecrets = setOf("E1M5:S1")),
        )
        st.seenLines += e1m5.map { it.index } // even if somehow marked seen
        for (line in e1m5) {
            val d = StitchMask.visible(line, st)
            assertFalse(d.draw, "line ${line.index} leaked: $d")
            assertEquals("origin-unentered", d.reason)
        }
    }

    @Test
    fun `computer map hypothetically in E1M4 still reveals nothing of E1M5`() {
        val st = inE1M4()
        assertTrue(st.pickupComputerMap()) // scoped to E1M4
        assertEquals(DrawStyle.GREY, StitchMask.visible(TaggedLine(1, "E1M4"), st).style)
        assertFalse(StitchMask.visible(TaggedLine(900, "E1M5"), st).draw)
    }

    // ---- R7 + census: the real computer map is in E1M5 ----

    @Test
    fun `computer map in E1M5 grey-reveals E1M5 only, not the E1M4 remainder`() {
        val st = inE1M5WithComputerMap()
        assertEquals(setOf("E1M5"), st.computerMapOrigins)
        assertEquals(DrawStyle.GREY, StitchMask.visible(TaggedLine(900, "E1M5"), st).style)
        // E1M4 is VISITED but its unseen lines stay unseen: no spill back.
        assertFalse(StitchMask.visible(TaggedLine(1, "E1M4"), st).draw)
        // Seen E1M4 lines still draw normally.
        st.seenLines += 2
        assertEquals(DrawStyle.WALL, StitchMask.visible(TaggedLine(2, "E1M4"), st).style)
    }

    @Test
    fun `computer map cannot be picked up outside an entered origin`() {
        val st = MaskState() // nowhere yet
        assertFalse(st.pickupComputerMap())
        assertTrue(st.computerMapOrigins.isEmpty())
    }

    // ---- Secrets: 3 in E1M4, 9 in E1M5, credit once ----

    @Test
    fun `secret boundary disguised against computer map until entered, then normalises`() {
        val st = inE1M5WithComputerMap()
        val boundary = TaggedLine(
            950, "E1M5", flags = TaggedLine.ML_TWOSIDED,
            boundsSecrets = setOf("E1M5:S7"),
        )
        val before = StitchMask.visible(boundary, st)
        assertTrue(before.draw)
        assertEquals(DrawStyle.SECRET_DISGUISED, before.style) // never two-sided
        assertTrue(st.enterSecret("E1M5:S7")) // credit fires
        assertFalse(st.enterSecret("E1M5:S7")) // exactly once
        assertEquals(DrawStyle.TWO_SIDED, StitchMask.visible(
            boundary.copy(), st.also { it.seenLines += 950 }).style)
    }

    @Test
    fun `unseen secret boundary with no computer map stays hidden`() {
        val st = inE1M4()
        val boundary = TaggedLine(
            10, "E1M4", flags = TaggedLine.ML_TWOSIDED,
            boundsSecrets = setOf("E1M4:S3"),
        )
        assertFalse(StitchMask.visible(boundary, st).draw)
        st.seenLines += 10
        assertEquals(DrawStyle.SECRET_DISGUISED, StitchMask.visible(boundary, st).style)
    }

    @Test
    fun `secret interior hidden even from computer map and sighting until entered`() {
        // 41 interior lines in this cluster's census (15 E1M4 + 26 E1M5).
        val st = inE1M5WithComputerMap()
        val interior = TaggedLine(960, "E1M5", secretInteriors = setOf("E1M5:S7"))
        st.seenLines += 960
        assertFalse(StitchMask.visible(interior, st).draw)
        st.enterSecret("E1M5:S7")
        assertTrue(StitchMask.visible(interior, st).draw)
    }

    @Test
    fun `line bounding two secrets stays disguised until both are entered`() {
        val st = inE1M5WithComputerMap()
        val line = TaggedLine(
            961, "E1M5", flags = TaggedLine.ML_TWOSIDED,
            boundsSecrets = setOf("E1M5:S7", "E1M5:S8"),
        )
        st.enterSecret("E1M5:S7")
        assertEquals(DrawStyle.SECRET_DISGUISED, StitchMask.visible(line, st).style)
        st.enterSecret("E1M5:S8")
        assertEquals(DrawStyle.GREY, StitchMask.visible(line, st).style)
    }

    @Test
    fun `ml-secret line bounding no secret sector never normalises`() {
        // The common case here: 50 of 60 ML_SECRET lines bound no
        // secret sector (disguised doors). Seen + computer map: still
        // a plain wall, never two-sided.
        val st = inE1M5WithComputerMap()
        val door = TaggedLine(
            962, "E1M5",
            flags = TaggedLine.ML_TWOSIDED or TaggedLine.ML_SECRET,
        )
        st.seenLines += 962
        assertEquals(DrawStyle.SECRET_DISGUISED, StitchMask.visible(door, st).style)
        val unseenDoor = door.copy(index = 963)
        assertEquals(
            DrawStyle.SECRET_DISGUISED, StitchMask.visible(unseenDoor, st).style,
        )
    }

    @Test
    fun `secret credit denominator is the census twelve and survives merge`() {
        val st = inE1M5WithComputerMap()
        val secrets = (1..3).map { "E1M4:S$it" } + (1..9).map { "E1M5:S$it" }
        assertEquals(E1M4E1M5Cluster.SECRET_SECTORS, secrets.size)
        val snapshot = st.copy()
        for (s in secrets) assertTrue(st.enterSecret(s))
        val restored = snapshot.merge(st)
        assertEquals(12, restored.secretsCredited.size)
        for (s in secrets) assertFalse(restored.enterSecret(s)) // no double credit
    }

    // ---- R2/R9: seam connector and vista ----

    @Test
    fun `seam connector hidden until threshold approached`() {
        val st = inE1M4()
        val seamLine = TaggedLine(
            5000, E1M4E1M5Cluster.internalSeam.id, seam = true,
        )
        assertFalse(StitchMask.visible(seamLine, st).draw)
        st.approachSeam(E1M4E1M5Cluster.internalSeam.id)
        val d = StitchMask.visible(seamLine, st)
        assertTrue(d.draw)
        assertEquals(DrawStyle.CONNECTOR, d.style)
        // Authored never-draw still wins inside the seam.
        val hidden = seamLine.copy(index = 5001, flags = TaggedLine.ML_DONTDRAW)
        assertFalse(StitchMask.visible(hidden, st).draw)
    }

    @Test
    fun `vista through seam aperture maps nothing in E1M5, even after entry`() {
        val st = inE1M4()
        val far = TaggedLine(900, "E1M5", flags = TaggedLine.ML_TWOSIDED)
        st.markSeen(far, Sighting.VISTA)
        assertFalse(900 in st.seenLines)
        assertTrue(900 in st.vistaSeenLines)
        st.enterOrigin("E1M5")
        val d = StitchMask.visible(far, st)
        assertFalse(d.draw)
        assertEquals("vista-only", d.reason)
        // A real sighting after entry maps it normally.
        st.markSeen(far, Sighting.SIGHT)
        assertEquals(DrawStyle.TWO_SIDED, StitchMask.visible(far, st).style)
    }

    @Test
    fun `vista sighting of own-origin non-secret line still maps`() {
        val st = inE1M4()
        val near = TaggedLine(5, "E1M4")
        st.markSeen(near, Sighting.VISTA)
        assertTrue(5 in st.seenLines)
    }

    // ---- R3/R8 flags ----

    @Test
    fun `dontdraw hidden inside entered origin even when seen and computer-mapped`() {
        // 17 ML_DONTDRAW lines, all in E1M5 per census.
        val st = inE1M5WithComputerMap()
        val line = TaggedLine(970, "E1M5", flags = TaggedLine.ML_DONTDRAW)
        st.seenLines += 970
        assertFalse(StitchMask.visible(line, st).draw)
    }

    @Test
    fun `always-draw draws only inside an entered origin`() {
        // 0 ML_MAPPED lines in this cluster; rule guards other clusters.
        val st = inE1M4()
        val here = TaggedLine(6, "E1M4", flags = TaggedLine.ML_MAPPED)
        assertTrue(StitchMask.visible(here, st).draw)
        val there = TaggedLine(971, "E1M5", flags = TaggedLine.ML_MAPPED)
        assertFalse(StitchMask.visible(there, st).draw)
    }

    // ---- Bounds: no extent leak ----

    @Test
    fun `automap bounds exclude unentered E1M5 shelf extent`() {
        val st = inE1M4()
        // Synthetic shelf pack: E1M4 at origin, E1M5 offset past the
        // 512 void (census widths 3720 + 512 + 3968 = 8200 span).
        val lines = listOf(TaggedLine(1, "E1M4"), TaggedLine(900, "E1M5"))
        val extents = mapOf(
            1 to StitchMask.Extent(0, 0, 3720, 2784),
            900 to StitchMask.Extent(4232, 0, 8200, 3232),
        )
        st.seenLines += 1
        val bounds = StitchMask.automapBounds(lines, extents, st, margin = 0)
        assertNotNull(bounds)
        assertEquals(3720, bounds!!.x2) // E1M5 extent does not leak
        assertEquals(2784, bounds.y2)
        // Nothing revealed -> null, caller keeps follow scale.
        assertNull(StitchMask.automapBounds(lines, extents, MaskState()))
    }

    // ---- Double rejoin: skip and secret-return entries ----

    @Test
    fun `both rejoin entries produce identical starting mask state`() {
        val viaSkip = MaskState()
        val viaSecret = MaskState()
        val a = E1M4E1M5Cluster.enterCluster(
            viaSkip, E1M4E1M5Cluster.entrySeams[0], checkpointAlreadyArmed = false,
        )!!
        val b = E1M4E1M5Cluster.enterCluster(
            viaSecret, E1M4E1M5Cluster.entrySeams[1], checkpointAlreadyArmed = false,
        )!!
        assertTrue(a.firstEntry && b.firstEntry)
        assertTrue(a.keyReset && b.keyReset) // keys reset on both paths
        assertTrue(a.checkpointArmed && b.checkpointArmed)
        assertEquals(viaSkip.currentOrigin, viaSecret.currentOrigin)
        assertEquals(viaSkip.originState, viaSecret.originState)
        // Secret return carries no vista; skip vista is sky-landmark only.
        assertFalse(E1M4E1M5Cluster.entrySeams[1].vista)
        assertTrue(E1M4E1M5Cluster.entrySeams[0].vista)
        assertEquals("sky-landmark", E1M4E1M5Cluster.entrySeams[0].vistaTarget)
    }

    @Test
    fun `repeat entry is idempotent, resets keys, never clobbers checkpoint or reveal`() {
        val st = inE1M5WithComputerMap()
        st.seenLines += 42
        st.enterSecret("E1M5:S1")
        val r = E1M4E1M5Cluster.enterCluster(
            st, E1M4E1M5Cluster.entrySeams[1], checkpointAlreadyArmed = true,
        )!!
        assertFalse(r.firstEntry)
        assertTrue(r.keyReset) // reset fires on every entry
        assertFalse(r.checkpointArmed) // original snapshot kept
        assertTrue(42 in st.seenLines)
        assertTrue("E1M5:S1" in st.secretsCredited)
        assertEquals(setOf("E1M5"), st.computerMapOrigins)
        assertTrue(st.entered("E1M5")) // reveal knowledge only grows
    }

    @Test
    fun `non-entry seam cannot enter the cluster`() {
        val st = MaskState()
        assertNull(
            E1M4E1M5Cluster.enterCluster(
                st, E1M4E1M5Cluster.internalSeam, checkpointAlreadyArmed = false,
            ),
        )
        assertNull(
            E1M4E1M5Cluster.enterCluster(
                st, E1M4E1M5Cluster.exitSeam, checkpointAlreadyArmed = false,
            ),
        )
    }

    // ---- Monotone merge / backtrack ----

    @Test
    fun `snapshot merge never un-reveals and never reveals the unentered`() {
        val early = inE1M4()
        early.seenLines += 1
        val late = inE1M5WithComputerMap()
        late.seenLines += 900
        val merged = early.merge(late)
        assertTrue(1 in merged.seenLines && 900 in merged.seenLines)
        assertEquals(OriginState.VISITED, merged.originState["E1M4"])
        assertEquals(OriginState.ACTIVE, merged.originState["E1M5"])
        assertEquals("E1M5", merged.currentOrigin)
        // Merging two pre-E1M5 snapshots cannot reveal E1M5.
        val preOnly = inE1M4().merge(inE1M4())
        assertFalse(preOnly.entered("E1M5"))
        assertFalse(StitchMask.visible(TaggedLine(900, "E1M5"), preOnly).draw)
    }

    // ---- IDDT / things ----

    @Test
    fun `iddt bypasses for dev but things stay origin and secret masked`() {
        val st = inE1M4()
        st.iddt = 1
        assertEquals(DrawStyle.DEV, StitchMask.visible(TaggedLine(900, "E1M5"), st).style)
        assertFalse(StitchMask.thingVisible("E1M4", null, st)) // needs IDDT-2
        st.iddt = 2
        assertTrue(StitchMask.thingVisible("E1M4", null, st))
        assertFalse(StitchMask.thingVisible("E1M5", null, st)) // unentered origin
        assertFalse(StitchMask.thingVisible("E1M4", "E1M4:S1", st)) // secret unentered
        st.enterSecret("E1M4:S1")
        assertTrue(StitchMask.thingVisible("E1M4", "E1M4:S1", st))
    }

    // ---- Bake-time tagging derivation (synthetic map) ----

    @Test
    fun `tagging derives boundary and interior from sector specials, not the flag`() {
        // Sectors: 0 normal, 1 secret (special 9), 2 secret (special 9).
        fun sector(special: Int) =
            Sector(0, 128, "F", "F", 192, special, 0)
        fun side(sec: Int) = Sidedef(0, 0, "-", "-", "-", sec)
        val map = MapData(
            name = "SYNTH",
            things = emptyList(),
            linedefs = listOf(
                // 0: normal|secret -> boundary, unflagged (15 of 25 boundary lines are)
                Linedef(0, 1, TaggedLine.ML_TWOSIDED, 0, 0, 0, 1),
                // 1: secret|secret same -> interior
                Linedef(0, 1, TaggedLine.ML_TWOSIDED, 0, 0, 1, 2),
                // 2: secret A | secret B -> bounds both
                Linedef(0, 1, TaggedLine.ML_TWOSIDED, 0, 0, 1, 3),
                // 3: one-sided on secret sector -> interior
                Linedef(0, 1, 0, 0, 0, 1, -1),
                // 4: ML_SECRET flag, no secret sector -> no tags
                Linedef(0, 1, TaggedLine.ML_SECRET, 0, 0, 0, -1),
            ),
            sidedefs = listOf(side(0), side(1), side(1), side(2)),
            vertexes = listOf(Vertex(0, 0), Vertex(64, 0)),
            segs = emptyList(), subsectors = emptyList(), nodes = emptyList(),
            sectors = listOf(sector(0), sector(9), sector(9)),
            rejectSize = 0, blockmap = null,
        )
        val tagged = StitchMask.tagOrigin(map, "E1M5", indexOffset = 830)
        assertEquals(830, tagged[0].index) // merged-lump offset applied
        assertEquals(setOf("E1M5:S1"), tagged[0].boundsSecrets)
        assertTrue(tagged[0].secretInteriors.isEmpty())
        assertEquals(setOf("E1M5:S1"), tagged[1].secretInteriors)
        assertEquals(setOf("E1M5:S1", "E1M5:S2"), tagged[2].boundsSecrets)
        assertEquals(setOf("E1M5:S1"), tagged[3].secretInteriors)
        assertTrue(tagged[4].boundsSecrets.isEmpty())
        assertTrue(tagged[4].secretInteriors.isEmpty())
        assertTrue(tagged[4].secretFlag)
    }

    // ---- Cluster plan gates ----

    @Test
    fun `e1m4-e1m5 plan passes bake gates with census constants`() {
        assertEquals(1655, E1M4E1M5Cluster.LINEDEFS)
        assertEquals(282, E1M4E1M5Cluster.SECTORS)
        assertEquals(setOf("E1M5"), E1M4E1M5Cluster.computerMapOrigins)
        val errs = ClusterPlan.validate(
            origins = E1M4E1M5Cluster.origins,
            linedefs = E1M4E1M5Cluster.LINEDEFS,
            shelfSpanX = E1M4E1M5Cluster.SHELF_SPAN_X,
            shelfSpanY = E1M4E1M5Cluster.SHELF_SPAN_Y,
            seams = E1M4E1M5Cluster.seams,
        )
        assertEquals(emptyList<String>(), errs)
    }

    @Test
    fun `validator rejects grafting the secret map, vista on secret return, missing key reset`() {
        val graftSecret = ClusterPlan.validate(
            origins = listOf("E1M4", "E1M9"), linedefs = 1483,
            shelfSpanX = 8200, shelfSpanY = 3232,
            seams = listOf(
                ClusterSeam("E1M4", "E1M9", kind = "secret", physical = true),
            ),
            secretMaps = setOf("E1M9"),
        )
        assertTrue(graftSecret.any { it.contains("secret map E1M9") }, "$graftSecret")
        assertTrue(graftSecret.any { it.contains("hard break") }, "$graftSecret")

        val vistaSecret = ClusterPlan.validate(
            origins = E1M4E1M5Cluster.origins, linedefs = 1655,
            shelfSpanX = 8200, shelfSpanY = 3232,
            seams = listOf(
                ClusterSeam(
                    "E1M9", "E1M4", kind = "secret-return",
                    physical = false, vista = true,
                ),
            ),
        )
        assertTrue(vistaSecret.any { it.contains("vista on secret-return") })

        val noReset = ClusterPlan.validate(
            origins = E1M4E1M5Cluster.origins, linedefs = 1655,
            shelfSpanX = 8200, shelfSpanY = 3232,
            seams = listOf(
                E1M4E1M5Cluster.internalSeam.copy(keyReset = false),
            ),
        )
        assertTrue(noReset.any { it.contains("keys not reset") })

        val unsound = ClusterPlan.validate(
            origins = E1M4E1M5Cluster.origins, linedefs = 1655,
            shelfSpanX = 8200, shelfSpanY = 3232,
            seams = listOf(
                E1M4E1M5Cluster.internalSeam.copy(soundBlocked = false),
            ),
        )
        assertTrue(unsound.any { it.contains("sound-block") })
    }

    @Test
    fun `validator rejects over-budget, over-span, and iddt in release`() {
        val errs = ClusterPlan.validate(
            origins = E1M4E1M5Cluster.origins, linedefs = 10_001,
            shelfSpanX = 65_537, shelfSpanY = 3232,
            seams = E1M4E1M5Cluster.seams, iddtInRelease = true,
        )
        assertEquals(3, errs.size, "$errs")
    }
}
