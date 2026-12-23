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
 * E1M1+E1M2+E1M3 cluster + whole-Op1 plan tests (Round 7 lane 04).
 * All geometry is synthetic; the only authored-data inputs are
 * aggregate census counts asserted as constants. What is new versus
 * the later clusters and therefore tested here: spawn entry with no
 * inbound seam (and refusal of a foreign-polluted MaskState), two
 * virtual exits out of one origin (skip with vista, secret without)
 * gated on actually being in E1M3, shared seam objects with the
 * E1M9 singleton and the E1M4+E1M5 double rejoin, and the Op1
 * aggregate gate (roster exactness, route continuity, secret
 * denominator left open where the census is unverified).
 */
class StitchMaskE1M1E1M3Test {

    private fun atSpawn(): MaskState {
        val st = MaskState()
        val r = E1M1E1M3Cluster.enterCluster(st, checkpointAlreadyArmed = false)
        assertNotNull(r)
        return st
    }

    private fun cross(st: MaskState, index: Int): E1M1E1M3Cluster.EntryResult {
        val r = E1M1E1M3Cluster.crossInternalSeam(
            st, E1M1E1M3Cluster.internalSeams[index],
            checkpointAlreadyArmed = false,
        )
        assertNotNull(r)
        return r!!
    }

    private fun inE1M3(): MaskState {
        val st = atSpawn(); cross(st, 0); cross(st, 1); return st
    }

    // ---- Census + seam shape ----

    @Test
    fun `census constants sum, unverified metadata stays unverified`() {
        assertEquals(listOf("E1M1", "E1M2", "E1M3"), E1M1E1M3Cluster.origins)
        assertEquals(2545, E1M1E1M3Cluster.LINEDEFS)
        assertEquals(2545, E1M1E1M3Cluster.linedefsByOrigin.values.sum())
        assertEquals(465, E1M1E1M3Cluster.SECTORS)
        assertEquals(465, E1M1E1M3Cluster.sectorsByOrigin.values.sum())
        assertEquals(E1M1E1M3Cluster.origins.toSet(), E1M1E1M3Cluster.linedefsByOrigin.keys)
        // Not in available metadata: null/0, never asserted as fact.
        assertNull(E1M1E1M3Cluster.secretSectorsByOrigin)
        assertNull(E1M1E1M3Cluster.computerMapOrigins)
        assertEquals(0, E1M1E1M3Cluster.SHELF_SPAN_X)
        assertEquals(0, E1M1E1M3Cluster.SHELF_SPAN_Y)
        assertEquals(emptyList<String>(), E1M1E1M3Cluster.validate())
    }

    @Test
    fun `seam shape - two grafts, skip and secret exits shared with neighbours`() {
        assertEquals(
            listOf("E1M1" to "E1M2", "E1M2" to "E1M3"),
            E1M1E1M3Cluster.internalSeams.map { it.src to it.dst },
        )
        assertTrue(E1M1E1M3Cluster.internalSeams.all {
            it.physical && it.kind == "mainline" && it.vista &&
                it.vistaTarget == "sky-landmark" && it.keyReset && it.checkpoint
        })
        // Skip exit IS the E1M4+E1M5 double-rejoin entry seam object.
        assertSame(
            E1M4E1M5Cluster.entrySeams.first { it.kind == "skip" },
            E1M1E1M3Cluster.skipExitSeam,
        )
        assertFalse(E1M1E1M3Cluster.skipExitSeam.physical)
        assertTrue(E1M1E1M3Cluster.skipExitSeam.vista)
        // Secret exit IS the E1M9 singleton entry seam object.
        assertSame(E1M8E1M9Plan.E1M9Secret.entrySeam, E1M1E1M3Cluster.secretExitSeam)
        assertEquals("secret", E1M1E1M3Cluster.secretExitSeam.kind)
        assertFalse(E1M1E1M3Cluster.secretExitSeam.physical)
        assertFalse(E1M1E1M3Cluster.secretExitSeam.vista)
        assertFalse("E1M9" in E1M1E1M3Cluster.origins)
        assertFalse("E1M4" in E1M1E1M3Cluster.origins)
    }

    // ---- Spawn entry, fail-closed on foreign state ----

    @Test
    fun `spawn entry arms checkpoint, repeat entry resets keys without clobber`() {
        val st = MaskState()
        val r = E1M1E1M3Cluster.enterCluster(st, checkpointAlreadyArmed = false)
        assertNotNull(r)
        assertTrue(r!!.firstEntry && r.keyReset && r.checkpointArmed)
        assertEquals("E1M1", st.currentOrigin)
        assertFalse(st.entered("E1M2"))
        assertTrue(st.pickupComputerMap())
        val again = E1M1E1M3Cluster.enterCluster(st, checkpointAlreadyArmed = true)
        assertNotNull(again)
        assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset)
        assertFalse(again.checkpointArmed)
        assertEquals(setOf("E1M1"), st.computerMapOrigins) // reveal kept
    }

    @Test
    fun `spawn entry refuses a foreign-polluted state and mutates nothing`() {
        val polluted = listOf(
            MaskState().apply { enterOrigin("E1M9") },
            MaskState().apply { enterOrigin("E1M4") },
            MaskState().apply { computerMapOrigins += "E1M5" },
            MaskState().apply { enterSecret("E1M9:S1") },
            MaskState().apply { secretsCredited += "E2M1:S1" },
        )
        for (st in polluted) {
            val before = st.originState.toMap()
            assertNull(E1M1E1M3Cluster.enterCluster(st, checkpointAlreadyArmed = false))
            assertEquals(before, st.originState.toMap())
            assertFalse(st.entered("E1M1"))
        }
    }

    // ---- Sequential crossings + R1 at spawn ----

    @Test
    fun `at spawn zero lines draw from E1M2 or E1M3`() {
        val st = atSpawn()
        val far = listOf("E1M2", "E1M3").flatMapIndexed { i, origin ->
            listOf(
                TaggedLine(1000 * (i + 1), origin),
                TaggedLine(1000 * (i + 1) + 1, origin, flags = TaggedLine.ML_MAPPED),
                TaggedLine(1000 * (i + 1) + 2, origin, boundsSecrets = setOf("$origin:S1")),
            )
        }
        far.forEach { st.markSeen(it, Sighting.VISTA) }
        st.seenLines += far.map { it.index } // even a bogus seen feed
        assertTrue(far.none { StitchMask.visible(it, st).draw })
        assertTrue(far.all { StitchMask.visible(it, st).reason == "origin-unentered" })
    }

    @Test
    fun `internal crossings are sequential and cannot skip E1M2`() {
        val st = atSpawn()
        assertNull(
            E1M1E1M3Cluster.crossInternalSeam(
                st, E1M1E1M3Cluster.internalSeams[1], checkpointAlreadyArmed = false,
            ),
        )
        assertFalse(st.entered("E1M3"))
        // Exits are not internal crossings.
        for (exit in E1M1E1M3Cluster.exitSeams) {
            assertNull(
                E1M1E1M3Cluster.crossInternalSeam(
                    st, exit, checkpointAlreadyArmed = false,
                ),
            )
        }
        assertTrue(cross(st, 0).checkpointArmed)
        assertEquals("E1M2", st.currentOrigin)
        assertTrue(cross(st, 1).checkpointArmed)
        assertEquals("E1M3", st.currentOrigin)
        // Repeat crossing after backtrack: keys reset, no clobber.
        st.enterOrigin("E1M2")
        val recross = E1M1E1M3Cluster.crossInternalSeam(
            st, E1M1E1M3Cluster.internalSeams[1], checkpointAlreadyArmed = true,
        )
        assertNotNull(recross)
        assertFalse(recross!!.firstEntry)
        assertTrue(recross.keyReset)
        assertFalse(recross.checkpointArmed)
    }

    // ---- Exit gating: both exits live in E1M3 only ----

    @Test
    fun `neither exit is eligible before reaching E1M3`() {
        val st = atSpawn()
        for (exit in E1M1E1M3Cluster.exitSeams) {
            assertFalse(E1M1E1M3Cluster.exitEligible(st, exit))
        }
        cross(st, 0) // in E1M2
        for (exit in E1M1E1M3Cluster.exitSeams) {
            assertFalse(E1M1E1M3Cluster.exitEligible(st, exit))
        }
        cross(st, 1) // in E1M3
        for (exit in E1M1E1M3Cluster.exitSeams) {
            assertTrue(E1M1E1M3Cluster.exitEligible(st, exit))
        }
        // Backtracking out of E1M3 disarms both exits again.
        st.enterOrigin("E1M2")
        for (exit in E1M1E1M3Cluster.exitSeams) {
            assertFalse(E1M1E1M3Cluster.exitEligible(st, exit))
        }
    }

    @Test
    fun `no other seam is ever an eligible exit, grafted variants included`() {
        val st = inE1M3()
        val illegal = E1M1E1M3Cluster.internalSeams + listOf(
            E1M4E1M5Cluster.internalSeam,
            E1M4E1M5Cluster.exitSeam,
            ClusterSeam("E1M3", "E1M9", kind = "secret", physical = true),
            ClusterSeam("E1M3", "E1M4", kind = "skip", physical = true, vista = true),
            ClusterSeam("E1M3", "E1M6", kind = "chapter", physical = false, vista = true),
        )
        for (seam in illegal) {
            assertFalse(E1M1E1M3Cluster.exitEligible(st, seam), "$seam")
        }
        // Eligibility is a pure query: destination not entered here.
        assertTrue(E1M1E1M3Cluster.exitEligible(st, E1M1E1M3Cluster.secretExitSeam))
        assertFalse(st.entered("E1M9"))
        assertFalse(st.entered("E1M4"))
    }

    @Test
    fun `secret branch and skip both land through the neighbour plans`() {
        // Secret: fresh singleton state, nothing from this cluster.
        val st = inE1M3()
        assertTrue(st.pickupComputerMap())
        val secretState = MaskState()
        val rs = E1M8E1M9Plan.enterSingleton(
            secretState, E1M1E1M3Cluster.secretExitSeam, checkpointAlreadyArmed = false,
        )
        assertNotNull(rs)
        assertTrue(rs!!.keyReset)
        assertTrue(secretState.computerMapOrigins.isEmpty())
        assertFalse(secretState.entered("E1M3"))
        // Return rejoins E1M4+E1M5; skip path enters the same cluster
        // through its other entry seam, identically.
        val viaReturn = MaskState()
        assertNotNull(
            E1M4E1M5Cluster.enterCluster(
                viaReturn, E1M8E1M9Plan.E1M9Secret.exitSeam,
                checkpointAlreadyArmed = false,
            ),
        )
        val viaSkip = MaskState()
        assertNotNull(
            E1M4E1M5Cluster.enterCluster(
                viaSkip, E1M1E1M3Cluster.skipExitSeam, checkpointAlreadyArmed = false,
            ),
        )
        assertEquals(viaReturn.currentOrigin, viaSkip.currentOrigin)
        assertEquals("E1M4", viaSkip.currentOrigin)
        assertFalse(viaSkip.entered("E1M5"))
    }

    // ---- Masking inside the cluster ----

    @Test
    fun `computer map reveals only its pickup origin, secrets stay masked`() {
        val st = atSpawn()
        cross(st, 0)
        assertTrue(st.pickupComputerMap()) // picked up in E1M2
        assertEquals(DrawStyle.GREY, StitchMask.visible(TaggedLine(2000, "E1M2"), st).style)
        assertFalse(StitchMask.visible(TaggedLine(10, "E1M1"), st).draw)
        assertFalse(StitchMask.visible(TaggedLine(3000, "E1M3"), st).draw)
        val interior = TaggedLine(2001, "E1M2", secretInteriors = setOf("E1M2:S1"))
        assertFalse(StitchMask.visible(interior, st).draw)
        val boundary = TaggedLine(
            2002, "E1M2",
            flags = TaggedLine.ML_TWOSIDED, boundsSecrets = setOf("E1M2:S1"),
        )
        assertEquals(DrawStyle.SECRET_DISGUISED, StitchMask.visible(boundary, st).style)
        // Crossing on does not retroactively grey-reveal E1M3.
        cross(st, 1)
        assertFalse(StitchMask.visible(TaggedLine(3000, "E1M3"), st).draw)
    }

    @Test
    fun `vista through a graft aperture maps nothing, even after entry`() {
        val st = atSpawn()
        val far = TaggedLine(2000, "E1M2")
        st.markSeen(far, Sighting.VISTA)
        assertFalse(StitchMask.visible(far, st).draw)
        cross(st, 0)
        assertFalse(StitchMask.visible(far, st).draw)
        st.markSeen(far, Sighting.SIGHT)
        assertTrue(StitchMask.visible(far, st).draw)
    }

    @Test
    fun `same sector index in three origins is three different secrets`() {
        val st = inE1M3()
        for (origin in E1M1E1M3Cluster.origins) {
            val interior = TaggedLine(5000, origin, secretInteriors = setOf("$origin:S1"))
            assertFalse(StitchMask.visible(interior, st).draw, origin)
            assertTrue(st.enterSecret("$origin:S1"), origin)
            assertFalse(st.enterSecret("$origin:S1"), origin) // credit once
        }
        assertEquals(3, st.secretsCredited.size)
    }

    @Test
    fun `automap bounds exclude unentered origin extents`() {
        val st = atSpawn()
        val own = TaggedLine(10, "E1M1")
        val far = TaggedLine(3000, "E1M3", flags = TaggedLine.ML_MAPPED)
        st.markSeen(own, Sighting.WALK)
        val bounds = StitchMask.automapBounds(
            listOf(own, far),
            mapOf(
                10 to StitchMask.Extent(0, 0, 512, 512),
                3000 to StitchMask.Extent(9000, 0, 12000, 4000),
            ),
            st,
        )
        assertNotNull(bounds)
        assertTrue(bounds!!.x2 <= 512 + 256, "$bounds")
        assertTrue(bounds.y2 <= 512 + 256, "$bounds")
    }

    @Test
    fun `each seam connector draws only after its own threshold`() {
        val st = atSpawn()
        val connectors = E1M1E1M3Cluster.internalSeams.mapIndexed { i, seam ->
            TaggedLine(9000 + i, seam.id, seam = true)
        }
        assertTrue(connectors.none { StitchMask.visible(it, st).draw })
        cross(st, 0)
        assertEquals(DrawStyle.CONNECTOR, StitchMask.visible(connectors[0], st).style)
        assertFalse(StitchMask.visible(connectors[1], st).draw)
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
    fun `binding offsets three origins and namespaces their secrets`() {
        val seamLine = TaggedLine(6, E1M1E1M3Cluster.internalSeams[0].id, seam = true)
        val b = StitchAutomapBinding.forE1M1E1M3(
            synthMap(), synthMap(), synthMap(), seamLines = listOf(seamLine),
        )
        assertEquals(7, b.lines.size) // 3 origins x 2 lines + 1 seam
        assertEquals(
            listOf("E1M1", "E1M1", "E1M2", "E1M2", "E1M3", "E1M3"),
            (0..5).map { b.tagged(it)!!.origin },
        )
        assertEquals(setOf("E1M1:S1"), b.tagged(0)!!.boundsSecrets)
        assertEquals(setOf("E1M3:S1"), b.tagged(4)!!.boundsSecrets)
        assertEquals(setOf("E1M3:S1"), b.tagged(5)!!.secretInteriors)
        assertEquals(
            mapOf(1 to "E1M1:S1", 3 to "E1M2:S1", 5 to "E1M3:S1"),
            b.secretSectors,
        )
        assertFalse(b.decision(99).draw) // untagged fails closed
        E1M1E1M3Cluster.enterCluster(b.state, checkpointAlreadyArmed = false)
        assertFalse(b.decision(4).draw) // E1M3 line, R1
        assertFalse(b.decision(6).draw) // seam not approached yet
    }

    @Test
    fun `binding refuses seam lines naming exits or foreign seams`() {
        for (bad in listOf(
            TaggedLine(6, E1M1E1M3Cluster.skipExitSeam.id, seam = true),
            TaggedLine(6, E1M1E1M3Cluster.secretExitSeam.id, seam = true),
            TaggedLine(6, "SEAM:E1M5>E1M6", seam = true),
            TaggedLine(6, E1M1E1M3Cluster.internalSeams[0].id, seam = false),
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                StitchAutomapBinding.forE1M1E1M3(
                    synthMap(), synthMap(), synthMap(), seamLines = listOf(bad),
                )
            }
        }
    }

    // ---- Whole-Op1 aggregate gate ----

    @Test
    fun `op1 plan validates, roster exact, route continuous`() {
        assertEquals(emptyList<String>(), Op1StitchPlan.validate())
        assertEquals(
            listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5"),
            Op1StitchPlan.roster,
        )
        assertEquals(
            Op1StitchPlan.roster.toSet(), Op1StitchPlan.units.flatten().toSet(),
        )
        assertEquals(6, Op1StitchPlan.units.flatten().size) // no duplicates
        // R49 merged mainline: internal seams first (incl.
        // the physical skip hallway), then the virtual
        // secret leg, secret return and chapter exit.
        assertEquals(
            listOf(
                "E1M1" to "E1M2", "E1M2" to "E1M3",
                "E1M3" to "E1M4", "E1M4" to "E1M5",
                "E1M3" to "E1M9", "E1M9" to "E1M4",
                "E1M5" to "E1M6",
            ),
            Op1StitchPlan.routeSeams.map { it.src to it.dst },
        )
        assertEquals(
            listOf(
                listOf("E1M1", "E1M2", "E1M3", "E1M4", "E1M5"),
                listOf("E1M9"),
            ),
            Op1StitchPlan.units,
        )
        // Maximal physical stitch, hard breaks virtual: the
        // four internal seams are physical; secret, return
        // and chapter stay virtual.
        assertEquals(4, Op1StitchPlan.routeSeams.count { it.physical })
        assertTrue(Op1StitchPlan.routeSeams.filter { it.physical }.all { it.vista })
        // E1M6/E1M8 belong to Op2 and are not Op1 roster maps.
        assertFalse("E1M6" in Op1StitchPlan.roster)
        assertFalse("E1M8" in Op1StitchPlan.roster)
    }

    @Test
    fun `op1 secret denominator stays open until E1M1-E1M3 is censused`() {
        assertEquals(14, Op1StitchPlan.KNOWN_SECRET_SECTORS) // 12 + 2 census
        assertEquals(
            E1M4E1M5Cluster.SECRET_SECTORS + E1M8E1M9Plan.E1M9Secret.SECRET_SECTORS,
            Op1StitchPlan.KNOWN_SECRET_SECTORS,
        )
        assertEquals(listOf("E1M1", "E1M2", "E1M3"), Op1StitchPlan.unverifiedSecretOrigins)
        assertNull(Op1StitchPlan.secretDenominator)
    }

    // ---- Validator negatives ----

    @Test
    fun `validator rejects grafting E1M9, allows skip hallway graft`() {
        val secretGraft = ClusterPlan.validate(
            origins = E1M1E1M3Cluster.origins + "E1M9",
            linedefs = E1M1E1M3Cluster.LINEDEFS + 653,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam("E1M3", "E1M9", kind = "secret", physical = true, vista = true),
            ),
            secretMaps = setOf("E1M9"),
        )
        assertTrue(secretGraft.any { it.contains("secret map E1M9") }, "$secretGraft")
        assertTrue(secretGraft.any { it.contains("vista on secret") }, "$secretGraft")

        // R49 H-SKIP lifted: a physical skip seam inside its
        // cluster is plan-valid (bake geometry still gates).
        val skipGraft = ClusterPlan.validate(
            origins = E1M1E1M3Cluster.origins + "E1M4",
            linedefs = E1M1E1M3Cluster.LINEDEFS + 830,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam("E1M3", "E1M4", kind = "skip", physical = true, vista = true),
            ),
        )
        assertEquals(emptyList<String>(), skipGraft)
        // Secret-return graft stays a hard break.
        val returnGraft = ClusterPlan.validate(
            origins = listOf("E1M9", "E1M4"),
            linedefs = 653 + 830,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                ClusterSeam("E1M9", "E1M4", kind = "secret-return", physical = true),
            ),
            secretMaps = setOf("E1M9"),
        )
        assertTrue(returnGraft.any { it.contains("hard break") }, "$returnGraft")
    }

    @Test
    fun `validator rejects unguarded internal graft`() {
        val unguarded = ClusterPlan.validate(
            origins = E1M1E1M3Cluster.origins,
            linedefs = E1M1E1M3Cluster.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = listOf(
                E1M1E1M3Cluster.internalSeams[0].copy(
                    soundBlocked = false, rejectHonest = false,
                    keyReset = false, checkpoint = false, spawnInSeam = true,
                ),
            ),
        )
        assertTrue(unguarded.any { it.contains("sound-block") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("REJECT") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("keys not reset") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("no destination checkpoint") }, "$unguarded")
        assertTrue(unguarded.any { it.contains("director spawn in seam") }, "$unguarded")
    }

    // ---- R49 merged E1M1-E1M5 mainline cluster ----

    @Test
    fun `merged cluster shape validates, secret singleton separate`() {
        assertEquals(
            listOf("E1M1", "E1M2", "E1M3", "E1M4", "E1M5"),
            E1M1E1M5Cluster.origins,
        )
        assertEquals(4200, E1M1E1M5Cluster.LINEDEFS)
        assertEquals(747, E1M1E1M5Cluster.SECTORS)
        assertEquals(emptyList<String>(), E1M1E1M5Cluster.validate())
        assertTrue(E1M1E1M5Cluster.skipSeam.physical)
        assertEquals("skip", E1M1E1M5Cluster.skipSeam.kind)
        assertFalse(E1M1E1M5Cluster.secretExitSeam.physical)
        assertFalse(E1M1E1M5Cluster.secretExitSeam.vista)
        assertFalse(E1M1E1M5Cluster.secretReturnSeam.physical)
        assertFalse("E1M9" in E1M1E1M5Cluster.origins)
    }

    @Test
    fun `merged crossings sequential incl skip, exits gated by origin`() {
        val state = MaskState()
        val entry = E1M1E1M5Cluster.enterCluster(state, false)
        assertTrue(entry!!.firstEntry)
        assertFalse(E1M1E1M5Cluster.secretExitEligible(state))
        // Cannot cross the skip hallway before entering E1M3.
        assertNull(
            E1M1E1M5Cluster.crossInternalSeam(
                state, E1M1E1M5Cluster.skipSeam, false,
            ),
        )
        for (seam in E1M1E1M5Cluster.internalSeams) {
            val crossed = E1M1E1M5Cluster.crossInternalSeam(
                state, seam, false,
            )
            assertTrue(crossed!!.firstEntry, seam.id)
            assertTrue(crossed.keyReset, seam.id)
            if (seam.dst == "E1M3") {
                assertTrue(E1M1E1M5Cluster.secretExitEligible(state))
            }
            if (seam.dst == "E1M4") {
                // Past the host: secret exit no longer arms.
                assertFalse(E1M1E1M5Cluster.secretExitEligible(state))
            }
        }
        assertEquals("E1M5", state.currentOrigin)
        assertTrue(E1M1E1M5Cluster.chapterExitEligible(state))
    }

    @Test
    fun `secret return arrival idempotent, no double checkpoint`() {
        // Path A: hallway first, then backtrack + secret +
        // return -- E1M4 checkpoint must not re-arm.
        val state = MaskState()
        E1M1E1M5Cluster.enterCluster(state, false)
        for (seam in E1M1E1M5Cluster.internalSeams.take(3)) {
            E1M1E1M5Cluster.crossInternalSeam(state, seam, false)
        }
        assertEquals("E1M4", state.currentOrigin)
        val again = E1M1E1M5Cluster.enterViaSecretReturn(
            state, E1M1E1M5Cluster.secretReturnSeam, false,
        )
        assertFalse(again!!.firstEntry)
        assertFalse(again.checkpointArmed)
        assertTrue(again.keyReset)
        // Path B: secret first -- return is the first E1M4
        // entry and arms exactly once; a repeat does not.
        val fresh = MaskState()
        E1M1E1M5Cluster.enterCluster(fresh, false)
        for (seam in E1M1E1M5Cluster.internalSeams.take(2)) {
            E1M1E1M5Cluster.crossInternalSeam(fresh, seam, false)
        }
        assertTrue(E1M1E1M5Cluster.secretExitEligible(fresh))
        val first = E1M1E1M5Cluster.enterViaSecretReturn(
            fresh, E1M1E1M5Cluster.secretReturnSeam, false,
        )
        assertTrue(first!!.firstEntry)
        assertTrue(first.checkpointArmed)
        val repeat = E1M1E1M5Cluster.enterViaSecretReturn(
            fresh, E1M1E1M5Cluster.secretReturnSeam, true,
        )
        assertFalse(repeat!!.firstEntry)
        assertFalse(repeat.checkpointArmed)
        // Wrong seam and foreign (E1M9) state refused whole.
        assertNull(
            E1M1E1M5Cluster.enterViaSecretReturn(
                fresh, E1M1E1M5Cluster.skipSeam, false,
            ),
        )
        val foreign = MaskState()
        foreign.enterOrigin("E1M9")
        assertNull(E1M1E1M5Cluster.enterCluster(foreign, false))
        assertNull(
            E1M1E1M5Cluster.enterViaSecretReturn(
                foreign, E1M1E1M5Cluster.secretReturnSeam, false,
            ),
        )
    }
}
