package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * E2M6+E2M7 Op3 cluster plan + E2M5/E2M9/E2M8 hard-break plan
 * tests (Round 25 lane 01). All inputs are aggregate census counts
 * from the stitch plan (plan_op1_op3.json); no authored geometry,
 * no WAD payload. What is new versus E2M1-E2M4 and therefore
 * tested here: a double-rejoin entry whose two legs come from two
 * different singletons (E2M5 skip, E2M9 secret-return), a secret
 * host that must never join the lump (its secret exit would go
 * inert), and a boss-exit break mirroring E1M7->E1M8. Prepare /
 * route / exit-advance wiring is in [ClusterPreparationTest].
 */
class StitchMaskE2M6E2M7Test {

    @Test
    fun `census constants match stitch plan and unknowns stay null`() {
        assertEquals(listOf("E2M6", "E2M7"), E2M6E2M7Cluster.origins)
        assertEquals(2858, E2M6E2M7Cluster.LINEDEFS)
        assertEquals(504, E2M6E2M7Cluster.SECTORS)
        assertEquals(
            mapOf("E2M6" to 1094, "E2M7" to 1764),
            E2M6E2M7Cluster.linedefsByOrigin,
        )
        assertEquals(
            mapOf("E2M6" to 181, "E2M7" to 323),
            E2M6E2M7Cluster.sectorsByOrigin,
        )
        // Not in available metadata: null = UNVERIFIED, never a
        // zero/none assertion back-derived from another episode.
        assertNull(E2M6E2M7Cluster.secretSectorsByOrigin)
        assertNull(E2M6E2M7Cluster.computerMapOrigins)
        assertEquals(0, E2M6E2M7Cluster.SHELF_SPAN_X)
        assertEquals(0, E2M6E2M7Cluster.SHELF_SPAN_Y)

        assertEquals(
            listOf("E2M5", "E2M9", "E2M8"),
            E2M5E2M8E2M9Plan.singletonOrigins,
        )
        assertEquals(1353, E2M5E2M8E2M9Plan.E2M5Host.LINEDEFS)
        assertEquals(241, E2M5E2M8E2M9Plan.E2M5Host.SECTORS)
        assertEquals(166, E2M5E2M8E2M9Plan.E2M9Secret.LINEDEFS)
        assertEquals(19, E2M5E2M8E2M9Plan.E2M9Secret.SECTORS)
        assertEquals(218, E2M5E2M8E2M9Plan.E2M8Boss.LINEDEFS)
        assertEquals(27, E2M5E2M8E2M9Plan.E2M8Boss.SECTORS)
        assertNull(E2M5E2M8E2M9Plan.E2M5Host.secretSectors)
        assertNull(E2M5E2M8E2M9Plan.E2M9Secret.secretSectors)
        assertNull(E2M5E2M8E2M9Plan.E2M8Boss.secretSectors)
    }

    @Test
    fun `plan seams are stitch-plan kinds and shared objects cannot drift`() {
        val skip = E2M6E2M7Cluster.entrySeams[0]
        val secretReturn = E2M6E2M7Cluster.entrySeams[1]
        assertEquals("skip", skip.kind)
        assertFalse(skip.physical); assertTrue(skip.vista)
        assertEquals("secret-return", secretReturn.kind)
        assertFalse(secretReturn.physical); assertFalse(secretReturn.vista)
        assertTrue(E2M6E2M7Cluster.internalSeam.physical)
        assertEquals("boss-exit", E2M6E2M7Cluster.exitSeam.kind)
        assertFalse(E2M6E2M7Cluster.exitSeam.physical)
        assertFalse(E2M6E2M7Cluster.exitSeam.vista)

        // One definition per shared seam, asserted by identity.
        assertSame(
            E2M1E2M4Cluster.exitSeam,
            E2M5E2M8E2M9Plan.E2M5Host.entrySeam,
        )
        assertSame(skip, E2M5E2M8E2M9Plan.E2M5Host.skipExitSeam)
        assertSame(
            E2M5E2M8E2M9Plan.E2M9Secret.entrySeam,
            E2M5E2M8E2M9Plan.E2M5Host.secretExitSeam,
        )
        assertSame(secretReturn, E2M5E2M8E2M9Plan.E2M9Secret.exitSeam)
        assertSame(
            E2M6E2M7Cluster.exitSeam,
            E2M5E2M8E2M9Plan.E2M8Boss.entrySeam,
        )
        // Secret leg and bridge leg shapes.
        val secret = E2M5E2M8E2M9Plan.E2M9Secret.entrySeam
        assertEquals("secret", secret.kind)
        assertFalse(secret.physical); assertFalse(secret.vista)
        val bridge = E2M5E2M8E2M9Plan.E2M8Boss.exitSeam
        assertEquals("bridge", bridge.kind)
        assertEquals("E3M1", bridge.dst)
        assertFalse(bridge.physical); assertTrue(bridge.vista)
        // Every seam resets keys and checkpoints (bake gates).
        val all = E2M6E2M7Cluster.seams +
            E2M5E2M8E2M9Plan.E2M5Host.seams +
            E2M5E2M8E2M9Plan.E2M9Secret.seams +
            E2M5E2M8E2M9Plan.E2M8Boss.seams
        assertTrue(all.all { it.keyReset && it.checkpoint })
        assertTrue(all.none { it.spawnInSeam })
    }

    @Test
    fun `both plans validate clean as planned`() {
        assertEquals(emptyList<String>(), E2M6E2M7Cluster.validate())
        assertEquals(emptyList<String>(), E2M5E2M8E2M9Plan.validate())
    }

    @Test
    fun `double rejoin entry is idempotent from either singleton`() {
        for (via in E2M6E2M7Cluster.entrySeams) {
            val state = MaskState()
            val first = E2M6E2M7Cluster.enterCluster(
                state, via, checkpointAlreadyArmed = false,
            )
            assertNotNull(first, via.id)
            assertTrue(first!!.firstEntry)
            assertTrue(first.keyReset)
            assertTrue(first.checkpointArmed)
            assertEquals("E2M6", state.currentOrigin)
            assertFalse(state.entered("E2M7"))
            // Repeat entry (death-restore): reveal preserved,
            // checkpoint not re-armed/clobbered, keys still reset.
            val again = E2M6E2M7Cluster.enterCluster(
                state, via, checkpointAlreadyArmed = true,
            )
            assertNotNull(again, via.id)
            assertFalse(again!!.firstEntry)
            assertTrue(again.keyReset)
            assertFalse(again.checkpointArmed)
        }
        // Illegal entries mutate nothing: internal seam, boss
        // exit, secret seam into E2M9, chapter seam into E2M5.
        for (via in listOf(
            E2M6E2M7Cluster.internalSeam,
            E2M6E2M7Cluster.exitSeam,
            E2M5E2M8E2M9Plan.E2M9Secret.entrySeam,
            E2M5E2M8E2M9Plan.E2M5Host.entrySeam,
        )) {
            val state = MaskState()
            assertNull(
                E2M6E2M7Cluster.enterCluster(
                    state, via, checkpointAlreadyArmed = false,
                ),
                via.id,
            )
            assertEquals("", state.currentOrigin)
            assertFalse(state.entered("E2M6"))
        }
    }

    @Test
    fun `internal crossing only from entered E2M6`() {
        val state = MaskState()
        // Unentered source: no reveal skipping.
        assertNull(
            E2M6E2M7Cluster.crossInternalSeam(
                state, E2M6E2M7Cluster.internalSeam,
                checkpointAlreadyArmed = false,
            ),
        )
        assertFalse(state.entered("E2M7"))
        E2M6E2M7Cluster.enterCluster(
            state, E2M6E2M7Cluster.entrySeams[0],
            checkpointAlreadyArmed = false,
        )
        val cross = E2M6E2M7Cluster.crossInternalSeam(
            state, E2M6E2M7Cluster.internalSeam,
            checkpointAlreadyArmed = false,
        )
        assertNotNull(cross)
        assertTrue(cross!!.firstEntry)
        assertTrue(cross.keyReset)
        assertTrue(cross.checkpointArmed)
        assertEquals("E2M7", state.currentOrigin)
        // Repeat crossing: keys reset, checkpoint not re-armed.
        val again = E2M6E2M7Cluster.crossInternalSeam(
            state, E2M6E2M7Cluster.internalSeam,
            checkpointAlreadyArmed = true,
        )
        assertNotNull(again)
        assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset)
        assertFalse(again.checkpointArmed)
        // Non-internal seams never cross.
        for (via in E2M6E2M7Cluster.entrySeams + E2M6E2M7Cluster.exitSeam) {
            assertNull(
                E2M6E2M7Cluster.crossInternalSeam(
                    state, via, checkpointAlreadyArmed = false,
                ),
                via.id,
            )
        }
    }

    @Test
    fun `boss exit eligible only while current in E2M7`() {
        val state = MaskState()
        assertFalse(
            E2M6E2M7Cluster.exitEligible(
                state, E2M6E2M7Cluster.exitSeam,
            ),
        )
        E2M6E2M7Cluster.enterCluster(
            state, E2M6E2M7Cluster.entrySeams[1],
            checkpointAlreadyArmed = false,
        )
        // In E2M6: exit not armed early.
        assertFalse(
            E2M6E2M7Cluster.exitEligible(
                state, E2M6E2M7Cluster.exitSeam,
            ),
        )
        E2M6E2M7Cluster.crossInternalSeam(
            state, E2M6E2M7Cluster.internalSeam,
            checkpointAlreadyArmed = false,
        )
        assertTrue(
            E2M6E2M7Cluster.exitEligible(
                state, E2M6E2M7Cluster.exitSeam,
            ),
        )
        // Backtrack to E2M6 disarms it again.
        state.enterOrigin("E2M6")
        assertFalse(
            E2M6E2M7Cluster.exitEligible(
                state, E2M6E2M7Cluster.exitSeam,
            ),
        )
        // A grafted or vista variant of the boss exit is never
        // eligible, even standing in E2M7.
        state.enterOrigin("E2M7")
        for (variant in listOf(
            E2M6E2M7Cluster.exitSeam.copy(physical = true),
            E2M6E2M7Cluster.exitSeam.copy(vista = true),
            E2M6E2M7Cluster.internalSeam,
        )) {
            assertFalse(E2M6E2M7Cluster.exitEligible(state, variant))
        }
    }

    @Test
    fun `singleton entry only via each legal seam`() {
        val legal = listOf(
            E2M5E2M8E2M9Plan.E2M5Host.entrySeam to "E2M5",
            E2M5E2M8E2M9Plan.E2M9Secret.entrySeam to "E2M9",
            E2M5E2M8E2M9Plan.E2M8Boss.entrySeam to "E2M8",
        )
        for ((via, origin) in legal) {
            val state = MaskState()
            val result = E2M5E2M8E2M9Plan.enterSingleton(
                state, via, checkpointAlreadyArmed = false,
            )
            assertNotNull(result, via.id)
            assertTrue(result!!.firstEntry)
            assertTrue(result.keyReset)
            assertTrue(result.checkpointArmed)
            assertEquals(origin, state.currentOrigin)
            val again = E2M5E2M8E2M9Plan.enterSingleton(
                state, via, checkpointAlreadyArmed = true,
            )
            assertNotNull(again, via.id)
            assertFalse(again!!.firstEntry)
            assertFalse(again.checkpointArmed)
        }
        // Exit seams, entry seams of the graft, and the internal
        // graft are not singleton entries; nothing mutates.
        for (via in listOf(
            E2M5E2M8E2M9Plan.E2M5Host.skipExitSeam,
            E2M5E2M8E2M9Plan.E2M9Secret.exitSeam,
            E2M5E2M8E2M9Plan.E2M8Boss.exitSeam,
            E2M6E2M7Cluster.internalSeam,
        )) {
            val state = MaskState()
            assertNull(
                E2M5E2M8E2M9Plan.enterSingleton(
                    state, via, checkpointAlreadyArmed = false,
                ),
                via.id,
            )
            assertEquals("", state.currentOrigin)
        }
    }

    @Test
    fun `bake gates deny grafted secret boss and host co-residence`() {
        val guards = setOf("E1M9", "E2M9") to setOf("E1M8", "E2M8")
        fun validate(
            origins: List<String>,
            seams: List<ClusterSeam>,
        ): List<String> = ClusterPlan.validate(
            origins = origins, linedefs = 2858,
            shelfSpanX = 0, shelfSpanY = 0, seams = seams,
            secretMaps = guards.first, bossExitMaps = guards.second,
        )
        // Secret map co-resident with the graft: leakage.
        assertTrue(
            validate(
                listOf("E2M6", "E2M7", "E2M9"),
                E2M6E2M7Cluster.seams,
            ).any { "E2M9" in it },
        )
        // Boss arena co-resident: arena reveal.
        assertTrue(
            validate(
                listOf("E2M6", "E2M7", "E2M8"),
                E2M6E2M7Cluster.seams,
            ).any { "E2M8" in it },
        )
        // Grafted boss-exit / secret / secret-return seams are
        // hard breaks even inside a legal origin list. R49:
        // the skip entry seam (entrySeams[0], E2M5->E2M6) is
        // mainline now -- grafting it is plan-valid.
        assertEquals(
            emptyList<String>(),
            validate(
                listOf("E2M5", "E2M6"),
                listOf(E2M6E2M7Cluster.entrySeams[0].copy(physical = true)),
            ),
        )
        for (grafted in listOf(
            E2M6E2M7Cluster.exitSeam.copy(physical = true),
            E2M5E2M8E2M9Plan.E2M9Secret.entrySeam.copy(physical = true),
            E2M6E2M7Cluster.entrySeams[1].copy(physical = true),
        )) {
            val origins = listOf(grafted.src, grafted.dst)
            assertTrue(
                validate(origins, listOf(grafted)).isNotEmpty(),
                grafted.id,
            )
        }
        // Vista on secret/boss seams previews what must stay
        // hidden, even when the seam stays virtual.
        for (previewed in listOf(
            E2M6E2M7Cluster.exitSeam.copy(vista = true),
            E2M5E2M8E2M9Plan.E2M9Secret.entrySeam.copy(vista = true),
            E2M6E2M7Cluster.entrySeams[1].copy(vista = true),
        )) {
            assertTrue(
                validate(
                    E2M6E2M7Cluster.origins, listOf(previewed),
                ).any { "vista" in it },
                previewed.id,
            )
        }
    }
}
