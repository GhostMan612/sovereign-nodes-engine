package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * E3M1+E3M2 Op3-final cluster plan tests (Round 26 lane 01).
 * All inputs are aggregate census counts from the stitch plan
 * (plan_op1_op3.json); no authored geometry, no WAD payload.
 * What is new versus E2M6+E2M7 and therefore tested here: the
 * plan roster ends at E3M2 (E3M3 is unplanned and must never
 * join the lump), entry reuses the E2M8 boss singleton's bridge
 * exit seam object, the exit is a pattern-inferred chapter
 * break (no E3M2 seam in the plan JSON), and the hard-break
 * guards extend to E3M9/E3M8 (the verified E3 secret host is
 * E3M6, R61, declared in the continuation plan -- never this
 * cluster). Prepare / route / exit-advance wiring is
 * in [ClusterPreparationTest].
 */
class StitchMaskE3M1E3M2Test {

    @Test
    fun `census constants match stitch plan and unknowns stay null`() {
        assertEquals(listOf("E3M1", "E3M2"), E3M1E3M2Cluster.origins)
        assertEquals(702, E3M1E3M2Cluster.LINEDEFS)
        assertEquals(107, E3M1E3M2Cluster.SECTORS)
        assertEquals(
            mapOf("E3M1" to 208, "E3M2" to 494),
            E3M1E3M2Cluster.linedefsByOrigin,
        )
        assertEquals(
            mapOf("E3M1" to 39, "E3M2" to 68),
            E3M1E3M2Cluster.sectorsByOrigin,
        )
        // Not in available metadata: null = UNVERIFIED, never a
        // zero/none assertion back-derived from another episode.
        assertNull(E3M1E3M2Cluster.secretSectorsByOrigin)
        assertNull(E3M1E3M2Cluster.computerMapOrigins)
        assertEquals(0, E3M1E3M2Cluster.SHELF_SPAN_X)
        assertEquals(0, E3M1E3M2Cluster.SHELF_SPAN_Y)
        // The plan roster ends at E3M2: E3M3 has no census in
        // the plan and is not an origin, whatever the campaign
        // order does next.
        assertFalse("E3M3" in E3M1E3M2Cluster.origins)
        assertFalse("E3M3" in E3M1E3M2Cluster.linedefsByOrigin)
    }

    @Test
    fun `plan seams are stitch-plan kinds and shared object cannot drift`() {
        val entry = E3M1E3M2Cluster.entrySeam
        assertEquals("bridge", entry.kind)
        assertEquals("E2M8", entry.src)
        assertEquals("E3M1", entry.dst)
        assertFalse(entry.physical); assertTrue(entry.vista)
        // One definition: the E2M8 boss singleton exits through
        // this exact object into this cluster.
        assertSame(E2M5E2M8E2M9Plan.E2M8Boss.exitSeam, entry)
        assertEquals("mainline", E3M1E3M2Cluster.internalSeam.kind)
        assertTrue(E3M1E3M2Cluster.internalSeam.physical)
        assertTrue(E3M1E3M2Cluster.internalSeam.vista)
        // Exit: chapter break, virtual, sky-landmark vista only.
        // Pattern-inferred (no E3M2 seam in plan JSON), never a
        // graft into unplanned E3M3.
        val exit = E3M1E3M2Cluster.exitSeam
        assertEquals("chapter", exit.kind)
        assertEquals("E3M2", exit.src)
        assertEquals("E3M3", exit.dst)
        assertFalse(exit.physical); assertTrue(exit.vista)
        assertEquals("sky-landmark", exit.vistaTarget)
        // No secret leg touches this cluster: the verified E3
        // host is E3M6 (R61), declared in the continuation
        // plan, and E3M2 still has no secret-exit target.
        assertTrue(E3M1E3M2Cluster.seams.none { it.kind == "secret" })
        assertTrue(
            E3M1E3M2Cluster.seams.none { it.src == "E3M9" || it.dst == "E3M9" },
        )
        assertTrue(
            E3M1E3M2Cluster.seams.all { it.keyReset && it.checkpoint },
        )
        assertTrue(E3M1E3M2Cluster.seams.none { it.spawnInSeam })
    }

    @Test
    fun `plan validates clean as planned`() {
        assertEquals(emptyList<String>(), E3M1E3M2Cluster.validate())
    }

    @Test
    fun `bridge entry is idempotent and illegal entries mutate nothing`() {
        val state = MaskState()
        val first = E3M1E3M2Cluster.enterCluster(
            state, E3M1E3M2Cluster.entrySeam,
            checkpointAlreadyArmed = false,
        )
        assertNotNull(first)
        assertTrue(first!!.firstEntry)
        assertTrue(first.keyReset)
        assertTrue(first.checkpointArmed)
        assertEquals("E3M1", state.currentOrigin)
        assertFalse(state.entered("E3M2"))
        // Repeat entry (death-restore): reveal preserved,
        // checkpoint not re-armed/clobbered, keys still reset.
        val again = E3M1E3M2Cluster.enterCluster(
            state, E3M1E3M2Cluster.entrySeam,
            checkpointAlreadyArmed = true,
        )
        assertNotNull(again)
        assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset)
        assertFalse(again.checkpointArmed)
        // Illegal entries mutate nothing: internal seam, chapter
        // exit, a physical bridge graft, the boss-exit seam into
        // E2M8, and the secret seam into E2M9.
        for (via in listOf(
            E3M1E3M2Cluster.internalSeam,
            E3M1E3M2Cluster.exitSeam,
            E3M1E3M2Cluster.entrySeam.copy(physical = true),
            E2M6E2M7Cluster.exitSeam,
            E2M5E2M8E2M9Plan.E2M9Secret.entrySeam,
        )) {
            val fresh = MaskState()
            assertNull(
                E3M1E3M2Cluster.enterCluster(
                    fresh, via, checkpointAlreadyArmed = false,
                ),
                via.id,
            )
            assertEquals("", fresh.currentOrigin)
            assertFalse(fresh.entered("E3M1"))
        }
    }

    @Test
    fun `internal crossing only from entered E3M1`() {
        val state = MaskState()
        // Unentered source: no reveal skipping.
        assertNull(
            E3M1E3M2Cluster.crossInternalSeam(
                state, E3M1E3M2Cluster.internalSeam,
                checkpointAlreadyArmed = false,
            ),
        )
        assertFalse(state.entered("E3M2"))
        E3M1E3M2Cluster.enterCluster(
            state, E3M1E3M2Cluster.entrySeam,
            checkpointAlreadyArmed = false,
        )
        val cross = E3M1E3M2Cluster.crossInternalSeam(
            state, E3M1E3M2Cluster.internalSeam,
            checkpointAlreadyArmed = false,
        )
        assertNotNull(cross)
        assertTrue(cross!!.firstEntry)
        assertTrue(cross.keyReset)
        assertTrue(cross.checkpointArmed)
        assertEquals("E3M2", state.currentOrigin)
        // Repeat crossing: keys reset, checkpoint not re-armed.
        val again = E3M1E3M2Cluster.crossInternalSeam(
            state, E3M1E3M2Cluster.internalSeam,
            checkpointAlreadyArmed = true,
        )
        assertNotNull(again)
        assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset)
        assertFalse(again.checkpointArmed)
        // Non-internal seams never cross.
        for (via in listOf(
            E3M1E3M2Cluster.entrySeam, E3M1E3M2Cluster.exitSeam,
        )) {
            assertNull(
                E3M1E3M2Cluster.crossInternalSeam(
                    state, via, checkpointAlreadyArmed = false,
                ),
                via.id,
            )
        }
    }

    @Test
    fun `chapter exit eligible only while current in E3M2`() {
        val state = MaskState()
        assertFalse(
            E3M1E3M2Cluster.exitEligible(
                state, E3M1E3M2Cluster.exitSeam,
            ),
        )
        E3M1E3M2Cluster.enterCluster(
            state, E3M1E3M2Cluster.entrySeam,
            checkpointAlreadyArmed = false,
        )
        // In E3M1: exit not armed early.
        assertFalse(
            E3M1E3M2Cluster.exitEligible(
                state, E3M1E3M2Cluster.exitSeam,
            ),
        )
        E3M1E3M2Cluster.crossInternalSeam(
            state, E3M1E3M2Cluster.internalSeam,
            checkpointAlreadyArmed = false,
        )
        assertTrue(
            E3M1E3M2Cluster.exitEligible(
                state, E3M1E3M2Cluster.exitSeam,
            ),
        )
        // Backtrack to E3M1 disarms it again.
        state.enterOrigin("E3M1")
        assertFalse(
            E3M1E3M2Cluster.exitEligible(
                state, E3M1E3M2Cluster.exitSeam,
            ),
        )
        // A grafted variant of the chapter break (into unplanned
        // E3M3) is never eligible, even standing in E3M2; neither
        // are the entry/internal seams.
        state.enterOrigin("E3M2")
        for (variant in listOf(
            E3M1E3M2Cluster.exitSeam.copy(physical = true),
            E3M1E3M2Cluster.entrySeam,
            E3M1E3M2Cluster.internalSeam,
        )) {
            assertFalse(E3M1E3M2Cluster.exitEligible(state, variant))
        }
    }

    @Test
    fun `bake gates deny grafted secret boss and unplanned co-residence`() {
        fun validate(
            origins: List<String>,
            seams: List<ClusterSeam>,
        ): List<String> = ClusterPlan.validate(
            origins = origins, linedefs = 702,
            shelfSpanX = 0, shelfSpanY = 0, seams = seams,
            secretMaps = setOf("E1M9", "E2M9", "E3M9"),
            bossExitMaps = setOf("E1M8", "E2M8", "E3M8"),
        )
        // Secret map co-resident with the graft: leakage.
        assertTrue(
            validate(
                listOf("E3M1", "E3M2", "E3M9"),
                E3M1E3M2Cluster.seams,
            ).any { "E3M9" in it },
        )
        // Boss arena co-resident: arena reveal.
        assertTrue(
            validate(
                listOf("E3M1", "E3M2", "E3M8"),
                E3M1E3M2Cluster.seams,
            ).any { "E3M8" in it },
        )
        // Earlier episodes' guards still bite in this cluster.
        assertTrue(
            validate(
                listOf("E3M1", "E2M9"), E3M1E3M2Cluster.seams,
            ).any { "E2M9" in it },
        )
        assertTrue(
            validate(
                listOf("E3M1", "E2M8"), E3M1E3M2Cluster.seams,
            ).any { "E2M8" in it },
        )
        // Grafted bridge/chapter seams are hard breaks even
        // inside a legal origin list -- in particular grafting
        // into unplanned E3M3.
        for (grafted in listOf(
            E3M1E3M2Cluster.entrySeam.copy(physical = true),
            E3M1E3M2Cluster.exitSeam.copy(physical = true),
        )) {
            val origins = listOf(grafted.src, grafted.dst)
            assertTrue(
                validate(origins, listOf(grafted)).isNotEmpty(),
                grafted.id,
            )
        }
    }
}
