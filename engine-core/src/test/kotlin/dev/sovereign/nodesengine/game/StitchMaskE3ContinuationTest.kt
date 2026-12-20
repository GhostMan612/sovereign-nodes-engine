package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * E3 continuation plan tests (Round 28 lane 01: E3M3 onward,
 * plan-shape only). The stitch plan roster ends at E3M2, so
 * there is no E3M3+ census/seam/cluster assignment to test
 * against -- what is tested is the honest shape: E3M3-E3M7
 * unassigned singletons no prepared cluster may start at,
 * E3M8 boss / E3M9 secret guarded, entry reusing the shared
 * E3M1+E3M2 exit seam object, and NO secret host/leg asserted
 * anywhere. No authored geometry, no WAD payload.
 */
class StitchMaskE3ContinuationTest {

    @Test
    fun `roster is unassigned singletons plus guarded boss and secret`() {
        assertEquals(
            listOf("E3M3", "E3M4", "E3M5", "E3M6", "E3M7"),
            E3ContinuationPlan.unassignedOrigins,
        )
        assertEquals("E3M8", E3ContinuationPlan.BOSS_ORIGIN)
        assertEquals("E3M9", E3ContinuationPlan.SECRET_ORIGIN)
        assertEquals(
            listOf(
                "E3M3", "E3M4", "E3M5", "E3M6", "E3M7", "E3M8", "E3M9",
            ),
            E3ContinuationPlan.singletonOrigins,
        )
        // No census in available metadata: null = UNVERIFIED,
        // never zero/empty back-derived from E1/E2.
        assertNull(E3ContinuationPlan.linedefsByOrigin)
        assertNull(E3ContinuationPlan.sectorsByOrigin)
        assertNull(E3ContinuationPlan.secretSectorsByOrigin)
        assertNull(E3ContinuationPlan.computerMapOrigins)
        // Secret host unverified in-repo: no leg asserted.
        assertNull(E3ContinuationPlan.secretHost)
        assertNull(E3ContinuationPlan.secretEntrySeam)
        assertNull(E3ContinuationPlan.secretReturnSeam)
        for (origin in E3ContinuationPlan.unassignedOrigins) {
            assertTrue(E3ContinuationPlan.isUnassigned(origin), origin)
        }
        for (origin in listOf("E3M1", "E3M2", "E3M8", "E3M9", "E4M1")) {
            assertFalse(E3ContinuationPlan.isUnassigned(origin), origin)
        }
    }

    @Test
    fun `declared seams are hard breaks only and shared object cannot drift`() {
        // Entry: the exact object the E3M1+E3M2 cluster exits
        // through (chapter break, virtual, sky-landmark vista).
        assertSame(E3M1E3M2Cluster.exitSeam, E3ContinuationPlan.entrySeam)
        assertEquals("chapter", E3ContinuationPlan.entrySeam.kind)
        assertFalse(E3ContinuationPlan.entrySeam.physical)
        // Boss entry: boss-exit break, virtual, NO vista --
        // the finale arena is never previewed.
        val bossIn = E3ContinuationPlan.bossEntrySeam
        assertEquals("E3M7", bossIn.src); assertEquals("E3M8", bossIn.dst)
        assertEquals("boss-exit", bossIn.kind)
        assertFalse(bossIn.physical); assertFalse(bossIn.vista)
        // Boss exit: bridge airlock to E4, virtual, vista to
        // next-world sky-landmark only.
        val bossOut = E3ContinuationPlan.bossExitSeam
        assertEquals("E3M8", bossOut.src); assertEquals("E4M1", bossOut.dst)
        assertEquals("bridge", bossOut.kind)
        assertFalse(bossOut.physical); assertTrue(bossOut.vista)
        assertEquals("sky-landmark", bossOut.vistaTarget)
        // Exactly three declared seams, none physical, none
        // touching the secret map, no secret/secret-return leg,
        // and no invented sequential seam between the
        // unassigned singletons.
        assertEquals(
            listOf(
                E3ContinuationPlan.entrySeam,
                E3ContinuationPlan.bossEntrySeam,
                E3ContinuationPlan.bossExitSeam,
            ),
            E3ContinuationPlan.declaredSeams,
        )
        assertTrue(E3ContinuationPlan.declaredSeams.none { it.physical })
        assertTrue(
            E3ContinuationPlan.declaredSeams.none {
                it.src == "E3M9" || it.dst == "E3M9"
            },
        )
        assertTrue(
            E3ContinuationPlan.declaredSeams.none {
                it.kind == "secret" || it.kind == "secret-return"
            },
        )
        assertTrue(
            E3ContinuationPlan.declaredSeams.all {
                it.keyReset && it.checkpoint && !it.spawnInSeam
            },
        )
    }

    @Test
    fun `plan validates clean as seven singleton lumps`() {
        assertEquals(emptyList<String>(), E3ContinuationPlan.validate())
    }

    @Test
    fun `singleton entry only via chapter and boss-exit breaks`() {
        val state = MaskState()
        val first = E3ContinuationPlan.enterSingleton(
            state, E3ContinuationPlan.entrySeam,
            checkpointAlreadyArmed = false,
        )
        assertNotNull(first)
        assertTrue(first!!.firstEntry)
        assertTrue(first.keyReset)
        assertTrue(first.checkpointArmed)
        assertEquals("E3M3", state.currentOrigin)
        // Repeat entry: reveal preserved, checkpoint not
        // re-armed, keys still reset.
        val again = E3ContinuationPlan.enterSingleton(
            state, E3ContinuationPlan.entrySeam,
            checkpointAlreadyArmed = true,
        )
        assertNotNull(again)
        assertFalse(again!!.firstEntry)
        assertTrue(again.keyReset)
        assertFalse(again.checkpointArmed)
        // Boss entry on fresh state (finale reveal isolation).
        val bossState = MaskState()
        val boss = E3ContinuationPlan.enterSingleton(
            bossState, E3ContinuationPlan.bossEntrySeam,
            checkpointAlreadyArmed = false,
        )
        assertNotNull(boss)
        assertTrue(boss!!.firstEntry)
        assertEquals("E3M8", bossState.currentOrigin)
        // Illegal entries mutate nothing: the bridge exit, a
        // grafted chapter break, an invented secret leg into
        // E3M9 (any host), an invented sequential seam, and
        // the E3M1+E3M2 internal graft.
        for (via in listOf(
            E3ContinuationPlan.bossExitSeam,
            E3ContinuationPlan.entrySeam.copy(physical = true),
            ClusterSeam(
                "E3M6", "E3M9", kind = "secret",
                physical = false, vista = false,
            ),
            ClusterSeam(
                "E3M3", "E3M4", kind = "mainline",
                physical = true, vista = true,
            ),
            E3M1E3M2Cluster.internalSeam,
        )) {
            val fresh = MaskState()
            assertNull(
                E3ContinuationPlan.enterSingleton(
                    fresh, via, checkpointAlreadyArmed = false,
                ),
                via.id,
            )
            assertEquals("", fresh.currentOrigin)
            assertFalse(fresh.entered("E3M9"))
        }
    }

    @Test
    fun `boss bridge exit eligible only while current in E3M8`() {
        val state = MaskState()
        assertFalse(
            E3ContinuationPlan.bossExitEligible(
                state, E3ContinuationPlan.bossExitSeam,
            ),
        )
        E3ContinuationPlan.enterSingleton(
            state, E3ContinuationPlan.bossEntrySeam,
            checkpointAlreadyArmed = false,
        )
        assertTrue(
            E3ContinuationPlan.bossExitEligible(
                state, E3ContinuationPlan.bossExitSeam,
            ),
        )
        // Backtrack disarms it; a grafted bridge variant and
        // the entry/boss-entry seams are never eligible.
        state.enterOrigin("E3M7")
        assertFalse(
            E3ContinuationPlan.bossExitEligible(
                state, E3ContinuationPlan.bossExitSeam,
            ),
        )
        state.enterOrigin("E3M8")
        for (variant in listOf(
            E3ContinuationPlan.bossExitSeam.copy(physical = true),
            E3ContinuationPlan.entrySeam,
            E3ContinuationPlan.bossEntrySeam,
        )) {
            assertFalse(
                E3ContinuationPlan.bossExitEligible(state, variant),
                variant.id,
            )
        }
    }

    @Test
    fun `bake gates deny secret boss and earlier-episode co-residence`() {
        fun validate(origins: List<String>): List<String> =
            ClusterPlan.validate(
                origins = origins, linedefs = 0,
                shelfSpanX = 0, shelfSpanY = 0,
                seams = E3ContinuationPlan.declaredSeams,
                secretMaps = setOf("E1M9", "E2M9", "E3M9"),
                bossExitMaps = setOf("E1M8", "E2M8", "E3M8"),
            )
        // Secret map co-resident with an unassigned singleton:
        // leakage. Boss arena co-resident: arena reveal.
        assertTrue(validate(listOf("E3M6", "E3M9")).any { "E3M9" in it })
        assertTrue(validate(listOf("E3M7", "E3M8")).any { "E3M8" in it })
        assertTrue(
            validate(E3ContinuationPlan.singletonOrigins).isNotEmpty(),
        )
        // Earlier episodes' guards still bite here.
        assertTrue(validate(listOf("E3M3", "E2M9")).any { "E2M9" in it })
        assertTrue(validate(listOf("E3M3", "E1M8")).any { "E1M8" in it })
        // Grafted hard breaks deny even inside a legal origin
        // list -- in particular grafting the boss-exit break
        // or the bridge into E4.
        for (grafted in listOf(
            E3ContinuationPlan.bossEntrySeam.copy(physical = true),
            E3ContinuationPlan.bossExitSeam.copy(physical = true),
        )) {
            val errs = ClusterPlan.validate(
                origins = listOf(grafted.src, grafted.dst),
                linedefs = 0, shelfSpanX = 0, shelfSpanY = 0,
                seams = listOf(grafted),
                secretMaps = setOf("E1M9", "E2M9", "E3M9"),
                bossExitMaps = setOf("E1M8", "E2M8", "E3M8"),
            )
            assertTrue(errs.isNotEmpty(), grafted.id)
        }
    }

    @Test
    fun `no prepared cluster starts at an unassigned E3 origin`() {
        // E3 is chapter index 2; E3M3-E3M7 are map indices 2-6.
        for (mapIndex in 2..6) {
            val position = CampaignPosition(
                chapterIndex = 2, mapIndex = mapIndex,
            )
            val here = position.mapLumpName()
            val next = CampaignMaps.mapName("E3", mapIndex + 1)
            // Even a perfectly consecutive prepared pair (or a
            // one-origin "cluster") is refused: unassigned
            // means single-map until a plan round assigns it.
            assertFalse(
                SeamCaller.isConsecutiveCluster(
                    position, listOf(here, next),
                ),
                here,
            )
            assertFalse(
                SeamCaller.isConsecutiveCluster(position, listOf(here)),
                here,
            )
            assertNull(
                SeamCaller.specForPosition(position),
                here,
            )
            val route = SeamCaller.routeStartPrepared(
                position, listOf(listOf(here, next)),
            )
            assertTrue(route is SeamCaller.StartRoute.SingleMap, here)
            assertEquals(
                here,
                (route as SeamCaller.StartRoute.SingleMap).mapName,
            )
            assertNull(
                SeamCaller.clusterExitPosition(
                    position, listOf(here, next),
                ),
                here,
            )
        }
    }

    @Test
    fun `boss secret and E3 opening routing unchanged`() {
        // E3M8 (2,7) and E3M9 (2,8) never start a cluster.
        for (mapIndex in listOf(7, 8)) {
            val position = CampaignPosition(
                chapterIndex = 2, mapIndex = mapIndex,
            )
            assertNull(SeamCaller.specForPosition(position))
            assertFalse(
                SeamCaller.isConsecutiveCluster(
                    position, listOf(position.mapLumpName()),
                ),
            )
        }
        // The guard does not reach back into the assigned
        // cluster: E3M1+E3M2 still routes, and the campaign
        // spec list is still exactly the six assigned clusters
        // (no seventh spec invented for the continuation).
        val e3m1 = CampaignPosition(chapterIndex = 2, mapIndex = 0)
        assertTrue(
            SeamCaller.isConsecutiveCluster(
                e3m1, listOf("E3M1", "E3M2"),
            ),
        )
        assertEquals(
            "OP3-E3M1-E3M2",
            SeamCaller.specForPosition(e3m1)?.name,
        )
        val specs = SeamCaller.campaignClusterSpecs()
        assertEquals(6, specs.size)
        assertTrue(
            specs.none { spec ->
                spec.origins.any {
                    it in E3ContinuationPlan.singletonOrigins
                }
            },
        )
    }
}
