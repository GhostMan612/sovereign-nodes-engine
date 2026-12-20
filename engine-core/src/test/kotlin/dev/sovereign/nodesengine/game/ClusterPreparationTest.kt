package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CombatRole
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.PickupKind
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.WeaponId
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Cluster preparation/routing (Round 19 lane 01 E1M4+E1M5; Round 21
 * lane 01 adds E1M6+E1M7 with E1M8 kept a boss singleton): every
 * campaign cluster prepares independently fail-closed, routing
 * stitches only exact consecutive origins from the current
 * position, the E1M3 -> E1M9 -> E1M4 secret advance lands on the
 * rejoin cluster, the rejoin exit advances exactly once to the
 * E1M6+E1M7 cluster, and that cluster's exit advances exactly
 * once to single-map E1M8 (never co-resident, never bound).
 * Synthetic fixtures only; no authored data, no WAD payload.
 */
class ClusterPreparationTest {

    private val opening = listOf("E1M1", "E1M2", "E1M3")
    private val rejoin = listOf("E1M4", "E1M5")
    private val e1m6e1m7 = listOf("E1M6", "E1M7")

    /** Synthetic room, same shape as SeamHostTest's fixture. */
    private fun room(name: String): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128),
        )
        val sectors = listOf(
            Sector(0, 128, "FLOOR", "CEIL", 192, 0, 7),
            Sector(0, 128, "FLOOR", "CEIL", 160, 9, 0),
        )
        val sidedefs = (0..4).map { Sidedef(0, 0, "-", "-", "WALL", 0) } +
            listOf(
                Sidedef(0, 0, "-", "-", "WALL", 1),
                Sidedef(0, 0, "-", "-", "WALL", 1),
            )
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            Linedef(1, 2, 1, 11, 0, 1, -1),
            Linedef(2, 3, 1, 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1),
            Linedef(4, 5, 4, 0, 0, 4, 5),
            Linedef(5, 4, 1, 0, 0, 6, -1),
        )
        val segs = linedefs.indices.map { i ->
            Seg(linedefs[i].v1, linedefs[i].v2, 0, i, 0, 0)
        }
        return MapData(
            name = name,
            things = listOf(Thing(64, 64, 0, 1, 7)),
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = vertexes,
            segs = segs,
            subsectors = listOf(Subsector(segs.size, 0)),
            nodes = emptyList(),
            sectors = sectors,
            rejectSize = 1,
            blockmap = null,
            reject = byteArrayOf(0b0000_0010),
        )
    }

    private fun maps(vararg names: String): Map<String, MapData> =
        names.associateWith { room(it) }

    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(
            ThingDefinition(
                ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER),
                directorCost = 10, monster = true, painChance = 200,
                attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true,
            ),
        )
        r.things.register(
            ThingDefinition(
                ThingId(2001), "Shotgun", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.WEAPON, pickupAmount = 8,
                pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun",
            ),
        )
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        r.linedefSpecials.register(
            LinedefSpecial(11, "Exit", trigger = SpecialTrigger.USE, kind = SpecialKind.EXIT_NORMAL, repeatable = false, tagged = false),
        )
        return r
    }

    /** Simulator over the synthetic room; the shell binds it as the
     *  cluster lump by name, as in SeamCallerTest. */
    private fun sim(secretExit: Boolean = false): Simulator {
        val wad = (WadParser.parse(
            SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0),
        ) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), 42, skill = 3).also { simulator ->
            if (secretExit) {
                simulator.restore(
                    simulator.snapshot().copy(
                        levelComplete = true, secretExit = true,
                    ),
                )
            }
        }
    }

    @Test
    fun `campaign cluster specs are opening rejoin E1M6E1M7 never singletons`() {
        val specs = SeamCaller.campaignClusterSpecs()
        assertEquals(
            listOf("OP1-E1M1-E1M3", "OP1-E1M4-E1M5", "OP2-E1M6-E1M7"),
            specs.map { it.name },
        )
        assertEquals(
            listOf(opening, rejoin, e1m6e1m7), specs.map { it.origins },
        )
        // E1M9 secret and E1M8 boss singletons are single-map hard
        // breaks, never prepared as routing clusters.
        assertTrue(specs.none { "E1M9" in it.origins })
        assertTrue(specs.none { "E1M8" in it.origins })
        // The E1M6+E1M7 spec carries the plan seams verbatim:
        // chapter entry virtual+vista, internal graft physical,
        // boss-exit break virtual with no vista (arena unpreviewed).
        val op2 = StitchBake.op2E1M6E1M7Spec()
        assertEquals(E1M6E1M7Cluster.seams, op2.seams)
        assertEquals("chapter", op2.seams[0].kind)
        assertFalse(op2.seams[0].physical); assertTrue(op2.seams[0].vista)
        assertTrue(op2.seams[1].physical)
        assertEquals("boss-exit", op2.seams[2].kind)
        assertFalse(op2.seams[2].physical); assertFalse(op2.seams[2].vista)
        assertEquals(setOf("E1M9"), op2.secretMaps)
        assertEquals(setOf("E1M8"), op2.bossExitMaps)
    }

    @Test
    fun `spec for position only at cluster first origins`() {
        assertEquals(
            "OP1-E1M1-E1M3",
            SeamCaller.specForPosition(CampaignPosition(0, 0))?.name,
        )
        assertEquals(
            "OP1-E1M4-E1M5",
            SeamCaller.specForPosition(CampaignPosition(0, 3))?.name,
        )
        assertEquals(
            "OP2-E1M6-E1M7",
            SeamCaller.specForPosition(CampaignPosition(0, 5))?.name,
        )
        // Mid-cluster, boss finale, secret map, next chapter: no
        // cluster starts here, host starts the single map. E1M8
        // (0,7) and E1M7 (0,6) in particular never start a cluster.
        for (position in listOf(
            CampaignPosition(0, 1), CampaignPosition(0, 2),
            CampaignPosition(0, 4), CampaignPosition(0, 6),
            CampaignPosition(0, 7), CampaignPosition(0, 8),
            CampaignPosition(1, 0), CampaignPosition(1, 3),
            CampaignPosition(1, 5), CampaignPosition(1, 7),
        )) {
            assertNull(
                SeamCaller.specForPosition(position),
                "position $position",
            )
        }
    }

    @Test
    fun `all clusters prepare independently fail closed`() {
        val all = maps(
            "E1M1", "E1M2", "E1M3", "E1M4", "E1M5", "E1M6", "E1M7",
        )
        val sessions = SeamCaller.campaignClusterSpecs().map { spec ->
            val result = SeamHost.prepareBaked(spec, all)
            assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
            (result as SeamHostPrepareResult.Ready).session
        }
        assertEquals(
            listOf(opening, rejoin, e1m6e1m7),
            sessions.map { it.baked.spec.origins },
        )
        assertEquals(
            listOf("OP1-E1M1-E1M3", "OP1-E1M4-E1M5", "OP2-E1M6-E1M7"),
            sessions.map { it.baked.map.name },
        )

        // Missing E1M5 denies only the rejoin; opening still ready.
        val noE1M5 = maps("E1M1", "E1M2", "E1M3", "E1M4")
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), noE1M5)
                is SeamHostPrepareResult.Ready,
        )
        val denied = SeamHost.prepareBaked(StitchBake.op1RejoinSpec(), noE1M5)
        assertTrue(denied is SeamHostPrepareResult.Denied)
        assertTrue(
            (denied as SeamHostPrepareResult.Denied).reasons
                .any { "E1M5" in it },
        )
        // And missing opening maps deny only the opening.
        val onlyRejoin = maps("E1M4", "E1M5")
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op1RejoinSpec(), onlyRejoin)
                is SeamHostPrepareResult.Ready,
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), onlyRejoin)
                is SeamHostPrepareResult.Denied,
        )
        // Missing E1M7 denies only E1M6+E1M7; the Op1 clusters and
        // a pack with only E1M6+E1M7 both stay independent.
        val noE1M7 = maps("E1M1", "E1M2", "E1M3", "E1M4", "E1M5", "E1M6")
        val deniedOp2 = SeamHost.prepareBaked(
            StitchBake.op2E1M6E1M7Spec(), noE1M7,
        )
        assertTrue(deniedOp2 is SeamHostPrepareResult.Denied)
        assertTrue(
            (deniedOp2 as SeamHostPrepareResult.Denied).reasons
                .any { "E1M7" in it },
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op1RejoinSpec(), noE1M7)
                is SeamHostPrepareResult.Ready,
        )
        val onlyOp2 = maps("E1M6", "E1M7")
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op2E1M6E1M7Spec(), onlyOp2)
                is SeamHostPrepareResult.Ready,
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op1RejoinSpec(), onlyOp2)
                is SeamHostPrepareResult.Denied,
        )
        // A spec smuggling the E1M8 boss arena into a graft denies
        // whole at bake, even with both maps supplied.
        val smuggled = StitchBake.op2E1M6E1M7Spec().copy(
            name = "OP2-E1M7-E1M8", origins = listOf("E1M7", "E1M8"),
        )
        assertTrue(
            SeamHost.prepareBaked(smuggled, maps("E1M7", "E1M8"))
                is SeamHostPrepareResult.Denied,
        )
    }

    @Test
    fun `route over prepared clusters stitches exact position only`() {
        val prepared = listOf(opening, rejoin, e1m6e1m7)
        assertEquals(
            SeamCaller.StartRoute.Stitch(opening),
            SeamCaller.routeStartPrepared(CampaignPosition(0, 0), prepared),
        )
        // Standing at E1M4 with the opening also prepared: the
        // rejoin routes, the opening is ignored, never force-fit.
        assertEquals(
            SeamCaller.StartRoute.Stitch(rejoin),
            SeamCaller.routeStartPrepared(CampaignPosition(0, 3), prepared),
        )
        // Standing at E1M6: the E1M6+E1M7 graft routes; earlier
        // clusters are ignored, never drag the player backwards.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e1m6e1m7),
            SeamCaller.routeStartPrepared(CampaignPosition(0, 5), prepared),
        )
        // Mid-cluster, boss, and secret positions never stitch:
        // E1M7 is mid-cluster, E1M8/E1M9 are singletons.
        for ((position, map) in listOf(
            CampaignPosition(0, 1) to "E1M2",
            CampaignPosition(0, 4) to "E1M5",
            CampaignPosition(0, 6) to "E1M7",
            CampaignPosition(0, 7) to "E1M8",
            CampaignPosition(0, 8) to "E1M9",
        )) {
            val route = SeamCaller.routeStartPrepared(position, prepared)
            assertTrue(route is SeamCaller.StartRoute.SingleMap, "$route")
            assertEquals(
                map,
                (route as SeamCaller.StartRoute.SingleMap).mapName,
            )
        }
        // Even a prepared candidate that tries to include the
        // boss arena never stitches, at any position.
        for ((position, candidate) in listOf(
            CampaignPosition(0, 5) to listOf("E1M6", "E1M7", "E1M8"),
            CampaignPosition(0, 6) to listOf("E1M7", "E1M8"),
            CampaignPosition(0, 7) to listOf("E1M8"),
            CampaignPosition(0, 7) to listOf("E1M8", "E1M9"),
        )) {
            assertFalse(
                SeamCaller.isConsecutiveCluster(position, candidate),
                "$candidate at $position",
            )
            assertTrue(
                SeamCaller.routeStartPrepared(position, listOf(candidate))
                    is SeamCaller.StartRoute.SingleMap,
                "$candidate at $position",
            )
            assertNull(SeamCaller.clusterExitPosition(position, candidate))
        }
    }

    @Test
    fun `route falls back single when rejoin unprepared or inexact`() {
        // Only opening prepared (rejoin denied/missing): E1M4 single.
        val onlyOpening = SeamCaller.routeStartPrepared(
            CampaignPosition(0, 3), listOf(opening),
        )
        assertEquals(
            "E1M4",
            (onlyOpening as SeamCaller.StartRoute.SingleMap).mapName,
        )
        // Nothing prepared: single, never an error.
        assertTrue(
            SeamCaller.routeStartPrepared(CampaignPosition(0, 3), emptyList())
                is SeamCaller.StartRoute.SingleMap,
        )
        // Inexact candidates are ignored even beside a valid one;
        // a non-consecutive or reversed rejoin never stitches.
        assertEquals(
            SeamCaller.StartRoute.Stitch(rejoin),
            SeamCaller.routeStartPrepared(
                CampaignPosition(0, 3),
                listOf(listOf("E1M4", "E1M6"), rejoin),
            ),
        )
        for (inexact in listOf(
            listOf("E1M5", "E1M4"),
            listOf("E1M4", "E1M4"),
            listOf("E1M4", "E1M5", "E1M9"),
            listOf("E1M3", "E1M4", "E1M5"),
        )) {
            assertTrue(
                SeamCaller.routeStartPrepared(CampaignPosition(0, 3), listOf(inexact))
                    is SeamCaller.StartRoute.SingleMap,
                "$inexact",
            )
        }
        // Prefix + full cluster both exact: longest wins.
        assertEquals(
            SeamCaller.StartRoute.Stitch(rejoin),
            SeamCaller.routeStartPrepared(
                CampaignPosition(0, 3),
                listOf(listOf("E1M4"), rejoin, rejoin),
            ),
        )
    }

    @Test
    fun `entry manifest never drags continuation back to opening`() {
        // Fresh entry honours the manifest entry map.
        assertTrue(
            SeamCaller.mayStitchEntry(CampaignPosition(0, 0), opening, "E1M1"),
        )
        assertFalse(
            SeamCaller.mayStitchEntry(CampaignPosition(0, 0), opening, "E1M4"),
        )
        assertEquals(
            "E1M4",
            SeamCaller.entrySingleMap(CampaignPosition(0, 0), "E1M4"),
        )
        // Continuation at E1M4 (manifest still says E1M1): rejoin
        // stitches, and its single-map fallback is E1M4, not E1M1.
        assertTrue(
            SeamCaller.mayStitchEntry(CampaignPosition(0, 3), rejoin, "E1M1"),
        )
        assertEquals(
            "E1M4",
            SeamCaller.entrySingleMap(CampaignPosition(0, 3), "E1M1"),
        )
        assertEquals(
            "E1M1",
            SeamCaller.entrySingleMap(CampaignPosition(0, 0), null),
        )
        // Inexact origins never stitch regardless of manifest.
        assertFalse(
            SeamCaller.mayStitchEntry(
                CampaignPosition(0, 3), listOf("E1M4", "E1M6"), null,
            ),
        )
        // Continuation at E1M6 (manifest still E1M1): the graft
        // stitches, and its fallback is E1M6 single, never E1M1.
        assertTrue(
            SeamCaller.mayStitchEntry(CampaignPosition(0, 5), e1m6e1m7, "E1M1"),
        )
        assertEquals(
            "E1M6",
            SeamCaller.entrySingleMap(CampaignPosition(0, 5), "E1M1"),
        )
        // Boss/secret continuations fall back to their own map.
        assertEquals(
            "E1M8",
            SeamCaller.entrySingleMap(CampaignPosition(0, 7), "E1M1"),
        )
        assertFalse(
            SeamCaller.mayStitchEntry(
                CampaignPosition(0, 6), listOf("E1M7", "E1M8"), null,
            ),
        )
    }

    @Test
    fun `route falls back E1M6 single when graft unprepared or inexact`() {
        // Only Op1 clusters prepared (E1M6+E1M7 denied/missing):
        // E1M6 single, never back to E1M4/E1M1.
        val unprepared = SeamCaller.routeStartPrepared(
            CampaignPosition(0, 5), listOf(opening, rejoin),
        )
        assertEquals(
            "E1M6",
            (unprepared as SeamCaller.StartRoute.SingleMap).mapName,
        )
        assertTrue(
            SeamCaller.routeStartPrepared(CampaignPosition(0, 5), emptyList())
                is SeamCaller.StartRoute.SingleMap,
        )
        // Inexact candidates ignored beside the valid graft;
        // reversed/duplicate/skipping/boss-reaching never stitch.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e1m6e1m7),
            SeamCaller.routeStartPrepared(
                CampaignPosition(0, 5),
                listOf(listOf("E1M6", "E1M8"), e1m6e1m7),
            ),
        )
        for (inexact in listOf(
            listOf("E1M7", "E1M6"),
            listOf("E1M6", "E1M6"),
            listOf("E1M5", "E1M6", "E1M7"),
            listOf("E1M6", "E1M7", "E1M8"),
        )) {
            assertTrue(
                SeamCaller.routeStartPrepared(CampaignPosition(0, 5), listOf(inexact))
                    is SeamCaller.StartRoute.SingleMap,
                "$inexact",
            )
        }
        // Prefix + full cluster both exact: longest wins, but a
        // boss-reaching extension is not an exact match at all.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e1m6e1m7),
            SeamCaller.routeStartPrepared(
                CampaignPosition(0, 5),
                listOf(listOf("E1M6"), e1m6e1m7, listOf("E1M6", "E1M7", "E1M8")),
            ),
        )
    }

    @Test
    fun `rejoin cluster exit advances to E1M6 exactly once`() {
        val shell = GameStateMachine(position = CampaignPosition(0, 3))
        assertTrue(shell.beginCluster(rejoin, "E1M1"))
        val simulator = sim()
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        // E1M4+E1M5 exit lands on E1M6, not E1M5; credited to E1M5.
        assertEquals("E1M6", shell.position.mapLumpName())
        assertEquals("E1M5", shell.lastIntermission?.mapName)
        assertNull(shell.activeClusterOrigins)

        val carryBefore = shell.carryover
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        assertEquals("E1M6", shell.position.mapLumpName())
        assertEquals(carryBefore, shell.carryover)
    }

    @Test
    fun `rejoin secret flag has no secret target and still advances once`() {
        // E1M5 authors no secret exit in the campaign table: a
        // secret-flagged rejoin exit must not invent one.
        val shell = GameStateMachine(position = CampaignPosition(0, 3))
        assertTrue(shell.beginCluster(rejoin, "E1M1"))
        val result = shell.onLevelComplete(sim(secretExit = true))
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E1M6", shell.position.mapLumpName())
    }

    @Test
    fun `secret chain opening to E1M9 to rejoin to E1M6`() {
        val shell = GameStateMachine()
        assertTrue(shell.beginCluster(opening, "E1M1"))
        // E1M3 secret exit -> E1M9 (preserved Round 18 behaviour).
        shell.onLevelComplete(sim(secretExit = true))
        assertEquals("E1M9", shell.position.mapLumpName())
        // E1M9 is single-map: no cluster binds or routes there.
        assertFalse(shell.beginCluster(rejoin, "E1M1"))
        shell.endCluster()
        shell.onLevelComplete(sim())
        // Secret return lands on E1M4, the rejoin first origin.
        assertEquals("E1M4", shell.position.mapLumpName())
        assertEquals(
            SeamCaller.StartRoute.Stitch(rejoin),
            SeamCaller.routeStartPrepared(shell.position, listOf(opening, rejoin)),
        )
        assertTrue(shell.beginCluster(rejoin, "E1M1"))
        shell.onLevelComplete(sim())
        assertEquals("E1M6", shell.position.mapLumpName())
    }

    @Test
    fun `normal chain opening to rejoin to E1M6`() {
        val shell = GameStateMachine()
        assertTrue(shell.beginCluster(opening, "E1M1"))
        shell.onLevelComplete(sim())
        assertEquals("E1M4", shell.position.mapLumpName())
        assertTrue(shell.beginCluster(rejoin, "E1M1"))
        val simulator = sim()
        shell.onLevelComplete(simulator)
        assertEquals("E1M6", shell.position.mapLumpName())
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        assertEquals("E1M6", shell.position.mapLumpName())
    }

    @Test
    fun `E1M6E1M7 cluster exit advances to E1M8 exactly once`() {
        val shell = GameStateMachine(position = CampaignPosition(0, 5))
        assertTrue(shell.beginCluster(e1m6e1m7, "E1M1"))
        val simulator = sim()
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
        // E1M6+E1M7 exit lands on boss singleton E1M8, not E1M7;
        // intermission credited to the final origin E1M7.
        assertEquals("E1M8", shell.position.mapLumpName())
        assertEquals("E1M7", shell.lastIntermission?.mapName)
        assertNull(shell.activeClusterOrigins)

        val carryBefore = shell.carryover
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        assertEquals("E1M8", shell.position.mapLumpName())
        assertEquals(carryBefore, shell.carryover)
    }

    @Test
    fun `E1M6E1M7 secret flag has no secret target and still advances once`() {
        // E1M7 authors no secret exit in the campaign table: a
        // secret-flagged cluster exit must not invent E1M9 (or
        // drag the player back to the secret return).
        val shell = GameStateMachine(position = CampaignPosition(0, 5))
        assertTrue(shell.beginCluster(e1m6e1m7, "E1M1"))
        val result = shell.onLevelComplete(sim(secretExit = true))
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E1M8", shell.position.mapLumpName())
    }

    @Test
    fun `full chain opening rejoin E1M6E1M7 then E1M8 single to E2M1`() {
        val shell = GameStateMachine()
        assertTrue(shell.beginCluster(opening, "E1M1"))
        shell.onLevelComplete(sim())
        assertEquals("E1M4", shell.position.mapLumpName())
        assertTrue(shell.beginCluster(rejoin, "E1M1"))
        shell.onLevelComplete(sim())
        // Rejoin exit lands on the E1M6+E1M7 first origin, which
        // routes as the graft when prepared.
        assertEquals("E1M6", shell.position.mapLumpName())
        assertEquals(
            SeamCaller.StartRoute.Stitch(e1m6e1m7),
            SeamCaller.routeStartPrepared(
                shell.position, listOf(opening, rejoin, e1m6e1m7),
            ),
        )
        assertTrue(shell.beginCluster(e1m6e1m7, "E1M1"))
        shell.onLevelComplete(sim())
        assertEquals("E1M8", shell.position.mapLumpName())
        // E1M8 is the boss singleton: no cluster binds there, in
        // any shape; the refusal clears the consumed-exit latch
        // so the boss exit itself advances (chapter boundary).
        assertFalse(shell.beginCluster(e1m6e1m7, "OP2-E1M6-E1M7"))
        assertFalse(shell.beginCluster(listOf("E1M8"), "E1M8"))
        assertFalse(shell.beginCluster(listOf("E1M7", "E1M8"), "E1M8"))
        assertNull(shell.activeClusterOrigins)
        val result = shell.onLevelComplete(sim())
        assertTrue(result is AdvanceResult.NextMap)
        assertTrue((result as AdvanceResult.NextMap).chapterBoundary)
        assertEquals("E2M1", shell.position.mapLumpName())
        assertEquals("E1M8", shell.lastIntermission?.mapName)
    }

    @Test
    fun `cluster save routing key resolves E1M6E1M7 spec by lump name`() {
        // SNSV untouched: the host resolves a cluster save by
        // lump name against campaignClusterSpecs(), preparing
        // that exact spec on demand, then rebinds only when the
        // restored position is the cluster's first origin.
        val spec = SeamCaller.campaignClusterSpecs()
            .firstOrNull { it.name == "OP2-E1M6-E1M7" }
        assertEquals(e1m6e1m7, spec?.origins)
        assertEquals("E1M6", spec?.origins?.first())
        // Mid-cluster save (position E1M6): rebind succeeds.
        val midCluster = GameStateMachine(position = CampaignPosition(0, 5))
        assertTrue(midCluster.beginCluster(e1m6e1m7, "OP2-E1M6-E1M7"))
        assertEquals(e1m6e1m7, midCluster.activeClusterOrigins)
        // Intermission save after the cluster exit (position
        // E1M8) and a save at E1M7 stay unbound: boundary already
        // consumed / not a cluster entry, never force-fit.
        for (position in listOf(CampaignPosition(0, 6), CampaignPosition(0, 7))) {
            val shell = GameStateMachine(position = position)
            assertFalse(
                shell.beginCluster(e1m6e1m7, "OP2-E1M6-E1M7"),
                "position $position",
            )
            assertNull(shell.activeClusterOrigins)
        }
        // A lump name no spec carries (boss/secret singleton, or
        // a smuggled boss graft) resolves to no spec: the host
        // falls through to single-map, failing closed.
        for (lump in listOf("OP2-E1M7-E1M8", "OP1-E1M8", "OP1-E1M9")) {
            assertNull(
                SeamCaller.campaignClusterSpecs()
                    .firstOrNull { it.name == lump },
                lump,
            )
        }
    }
}
