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
 * E1M4+E1M5 cluster preparation/routing (Round 19 lane 01): both
 * Op1 clusters prepare independently fail-closed, routing stitches
 * only exact consecutive origins from the current position, the
 * E1M3 -> E1M9 -> E1M4 secret advance lands on the rejoin cluster,
 * and the rejoin exit advances exactly once to E1M6. Synthetic
 * fixtures only; no authored data, no WAD payload.
 */
class ClusterPreparationTest {

    private val opening = listOf("E1M1", "E1M2", "E1M3")
    private val rejoin = listOf("E1M4", "E1M5")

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
    fun `campaign cluster specs are opening plus rejoin never secret`() {
        val specs = SeamCaller.campaignClusterSpecs()
        assertEquals(
            listOf("OP1-E1M1-E1M3", "OP1-E1M4-E1M5"),
            specs.map { it.name },
        )
        assertEquals(listOf(opening, rejoin), specs.map { it.origins })
        // E1M9 singleton is secret-exit single-map, never prepared
        // as a routing cluster.
        assertTrue(specs.none { "E1M9" in it.origins })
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
        // Mid-cluster, secret map, finale, next chapter: no cluster
        // starts here, host starts the single map.
        for (position in listOf(
            CampaignPosition(0, 1), CampaignPosition(0, 2),
            CampaignPosition(0, 4), CampaignPosition(0, 5),
            CampaignPosition(0, 7), CampaignPosition(0, 8),
            CampaignPosition(1, 0), CampaignPosition(1, 3),
        )) {
            assertNull(
                SeamCaller.specForPosition(position),
                "position $position",
            )
        }
    }

    @Test
    fun `both clusters prepare independently fail closed`() {
        val all = maps("E1M1", "E1M2", "E1M3", "E1M4", "E1M5")
        val sessions = SeamCaller.campaignClusterSpecs().map { spec ->
            val result = SeamHost.prepareBaked(spec, all)
            assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
            (result as SeamHostPrepareResult.Ready).session
        }
        assertEquals(
            listOf(opening, rejoin),
            sessions.map { it.baked.spec.origins },
        )
        assertEquals(
            listOf("OP1-E1M1-E1M3", "OP1-E1M4-E1M5"),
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
    }

    @Test
    fun `route over prepared clusters stitches exact position only`() {
        val prepared = listOf(opening, rejoin)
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
        // Mid-cluster and secret positions never stitch.
        for ((position, map) in listOf(
            CampaignPosition(0, 1) to "E1M2",
            CampaignPosition(0, 4) to "E1M5",
            CampaignPosition(0, 8) to "E1M9",
            CampaignPosition(0, 5) to "E1M6",
        )) {
            val route = SeamCaller.routeStartPrepared(position, prepared)
            assertTrue(route is SeamCaller.StartRoute.SingleMap, "$route")
            assertEquals(
                map,
                (route as SeamCaller.StartRoute.SingleMap).mapName,
            )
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
}
