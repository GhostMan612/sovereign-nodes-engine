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
 * lane 01 adds E1M6+E1M7 with E1M8 kept a boss singleton; Round 23
 * lane 02 adds E2M1-E2M4 with E2M5/E2M9/E2M8 kept singletons;
 * Round 25 lane 01 adds the E2M6+E2M7 Op3 graft, same singletons;
 * Round 26 lane 01 adds the E3M1+E3M2 Op3-final graft, with
 * E3M3 unplanned and E3M8/E3M9 kept single-map):
 * every campaign cluster prepares independently fail-closed,
 * routing stitches only exact consecutive origins from the current
 * position, the E1M3 -> E1M9 -> E1M4 secret advance lands on the
 * rejoin cluster, the rejoin exit advances exactly once to the
 * E1M6+E1M7 cluster, that cluster's exit advances exactly once to
 * single-map E1M8 (never co-resident, never bound), the E1M8
 * bridge exit lands on the E2M1-E2M4 cluster, its exit advances
 * exactly once to single-map E2M5, the E2M5 host exit lands on
 * the E2M6+E2M7 graft, that graft's exit advances exactly
 * once to single-map boss E2M8, the E2M8 bridge exit lands on
 * the E3M1+E3M2 graft, and its exit advances exactly once to
 * single-map E3M3.
 * Synthetic fixtures only; no authored data, no WAD payload.
 */
class ClusterPreparationTest {

    private val opening = listOf("E1M1", "E1M2", "E1M3")
    private val rejoin = listOf("E1M4", "E1M5")
    private val e1m6e1m7 = listOf("E1M6", "E1M7")
    private val e2m1e2m4 = listOf("E2M1", "E2M2", "E2M3", "E2M4")
    private val e2m6e2m7 = listOf("E2M6", "E2M7")
    private val e3m1e3m2 = listOf("E3M1", "E3M2")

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
    fun `campaign cluster specs are six in route order never singletons`() {
        val specs = SeamCaller.campaignClusterSpecs()
        assertEquals(
            listOf(
                "OP1-E1M1-E1M3", "OP1-E1M4-E1M5", "OP2-E1M6-E1M7",
                "OP2-E2M1-E2M4", "OP3-E2M6-E2M7", "OP3-E3M1-E3M2",
            ),
            specs.map { it.name },
        )
        assertEquals(
            listOf(opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7, e3m1e3m2),
            specs.map { it.origins },
        )
        // E1M9/E2M9/E3M9 secret, E1M8/E2M8/E3M8 boss, E2M5
        // secret-host, and unplanned E3M3 singletons are
        // single-map hard breaks, never prepared as routing
        // clusters.
        for (singleton in listOf(
            "E1M9", "E1M8", "E2M5", "E2M9", "E2M8", "E3M3", "E3M8", "E3M9",
        )) {
            assertTrue(specs.none { singleton in it.origins }, singleton)
        }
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
        // The E2M1-E2M4 spec carries the plan seams verbatim:
        // bridge entry virtual+vista (same seam object the E1M8
        // boss singleton exits through), three internal grafts
        // physical, chapter exit to the E2M5 secret host virtual.
        val op2e2 = StitchBake.op2E2M1E2M4Spec()
        assertEquals(E2M1E2M4Cluster.seams, op2e2.seams)
        assertEquals(
            E1M8E1M9Plan.E1M8Boss.exitSeam, op2e2.seams[0],
        )
        assertEquals("bridge", op2e2.seams[0].kind)
        assertFalse(op2e2.seams[0].physical); assertTrue(op2e2.seams[0].vista)
        for (internal in op2e2.seams.subList(1, 4)) {
            assertEquals("mainline", internal.kind)
            assertTrue(internal.physical)
        }
        assertEquals("chapter", op2e2.seams[4].kind)
        assertEquals("E2M5", op2e2.seams[4].dst)
        assertFalse(op2e2.seams[4].physical); assertTrue(op2e2.seams[4].vista)
        // Hard-break guards exactly as the plan validates them.
        assertEquals(setOf("E1M9", "E2M9"), op2e2.secretMaps)
        assertEquals(setOf("E1M8", "E2M8"), op2e2.bossExitMaps)
        assertTrue(E2M1E2M4Cluster.validate().isEmpty())
        // The E2M6+E2M7 spec carries the plan seams verbatim:
        // double-rejoin entry (skip virtual+vista, secret-return
        // virtual no-vista), internal graft physical, boss-exit
        // break virtual with no vista (arena unpreviewed). The
        // entry seams are the same objects the E2M5 host / E2M9
        // secret singletons exit through.
        val op3 = StitchBake.op3E2M6E2M7Spec()
        assertEquals(E2M6E2M7Cluster.seams, op3.seams)
        assertEquals("skip", op3.seams[0].kind)
        assertEquals("E2M5", op3.seams[0].src)
        assertFalse(op3.seams[0].physical); assertTrue(op3.seams[0].vista)
        assertEquals(
            E2M5E2M8E2M9Plan.E2M5Host.skipExitSeam, op3.seams[0],
        )
        assertEquals("secret-return", op3.seams[1].kind)
        assertEquals("E2M9", op3.seams[1].src)
        assertFalse(op3.seams[1].physical); assertFalse(op3.seams[1].vista)
        assertEquals(
            E2M5E2M8E2M9Plan.E2M9Secret.exitSeam, op3.seams[1],
        )
        assertEquals("mainline", op3.seams[2].kind)
        assertTrue(op3.seams[2].physical)
        assertEquals("boss-exit", op3.seams[3].kind)
        assertEquals("E2M8", op3.seams[3].dst)
        assertFalse(op3.seams[3].physical); assertFalse(op3.seams[3].vista)
        assertEquals(
            E2M5E2M8E2M9Plan.E2M8Boss.entrySeam, op3.seams[3],
        )
        assertEquals(setOf("E1M9", "E2M9"), op3.secretMaps)
        assertEquals(setOf("E1M8", "E2M8"), op3.bossExitMaps)
        assertTrue(E2M6E2M7Cluster.validate().isEmpty())
        assertTrue(E2M5E2M8E2M9Plan.validate().isEmpty())
        // The E3M1+E3M2 spec carries the plan seams verbatim:
        // bridge entry virtual+vista (same seam object the E2M8
        // boss singleton exits through), internal graft
        // physical, chapter-break exit to unplanned E3M3
        // virtual. Guards extend to E3M9/E3M8.
        val op3e3 = StitchBake.op3E3M1E3M2Spec()
        assertEquals(E3M1E3M2Cluster.seams, op3e3.seams)
        assertEquals("bridge", op3e3.seams[0].kind)
        assertEquals("E2M8", op3e3.seams[0].src)
        assertFalse(op3e3.seams[0].physical); assertTrue(op3e3.seams[0].vista)
        assertEquals(
            E2M5E2M8E2M9Plan.E2M8Boss.exitSeam, op3e3.seams[0],
        )
        assertEquals("mainline", op3e3.seams[1].kind)
        assertTrue(op3e3.seams[1].physical)
        assertEquals("chapter", op3e3.seams[2].kind)
        assertEquals("E3M3", op3e3.seams[2].dst)
        assertFalse(op3e3.seams[2].physical); assertTrue(op3e3.seams[2].vista)
        assertEquals(setOf("E1M9", "E2M9", "E3M9"), op3e3.secretMaps)
        assertEquals(setOf("E1M8", "E2M8", "E3M8"), op3e3.bossExitMaps)
        assertTrue(E3M1E3M2Cluster.validate().isEmpty())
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
        assertEquals(
            "OP2-E2M1-E2M4",
            SeamCaller.specForPosition(CampaignPosition(1, 0))?.name,
        )
        assertEquals(
            "OP3-E2M6-E2M7",
            SeamCaller.specForPosition(CampaignPosition(1, 5))?.name,
        )
        assertEquals(
            "OP3-E3M1-E3M2",
            SeamCaller.specForPosition(CampaignPosition(2, 0))?.name,
        )
        // Mid-cluster, boss finale, secret map/host, unplanned:
        // no cluster starts here, host starts the single map.
        // E1M8 (0,7), E1M7 (0,6), E2M4 (1,3), E2M5 (1,4), E2M8
        // (1,7), E2M9 (1,8), E3M2 (2,1), E3M3 (2,2), E3M8 (2,7),
        // and E3M9 (2,8) in particular never start a cluster.
        for (position in listOf(
            CampaignPosition(0, 1), CampaignPosition(0, 2),
            CampaignPosition(0, 4), CampaignPosition(0, 6),
            CampaignPosition(0, 7), CampaignPosition(0, 8),
            CampaignPosition(1, 1), CampaignPosition(1, 2),
            CampaignPosition(1, 3), CampaignPosition(1, 4),
            CampaignPosition(1, 6), CampaignPosition(1, 7),
            CampaignPosition(1, 8),
            CampaignPosition(2, 1), CampaignPosition(2, 2),
            CampaignPosition(2, 6), CampaignPosition(2, 7),
            CampaignPosition(2, 8),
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
            "E2M1", "E2M2", "E2M3", "E2M4", "E2M6", "E2M7",
            "E3M1", "E3M2",
        )
        val sessions = SeamCaller.campaignClusterSpecs().map { spec ->
            val result = SeamHost.prepareBaked(spec, all)
            assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
            (result as SeamHostPrepareResult.Ready).session
        }
        assertEquals(
            listOf(opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7, e3m1e3m2),
            sessions.map { it.baked.spec.origins },
        )
        assertEquals(
            listOf(
                "OP1-E1M1-E1M3", "OP1-E1M4-E1M5", "OP2-E1M6-E1M7",
                "OP2-E2M1-E2M4", "OP3-E2M6-E2M7", "OP3-E3M1-E3M2",
            ),
            sessions.map { it.baked.map.name },
        )
        // Internal origins' authored exit lines are inert seam
        // triggers in the baked E2 lump (three internal seams);
        // only final origin E2M4's exit line stays live.
        val e2Baked = sessions[3].baked
        assertEquals(3, e2Baked.seamTriggerLines.size)
        assertTrue(e2Baked.seamTriggerLines.values.all { it.isNotEmpty() })
        for (placement in e2Baked.placements) {
            val exits = e2Baked.map.linedefs
                .subList(
                    placement.lineOffset,
                    placement.lineOffset + 6,
                )
                .count { it.special == 11 || it.special == 51 }
            assertEquals(
                if (placement.origin == "E2M4") 1 else 0, exits,
                placement.origin,
            )
        }

        // Internal origin E2M6's authored exit line is an inert
        // seam trigger in the baked Op3 lump; only final origin
        // E2M7's exit line stays live.
        val op3Baked = sessions[4].baked
        assertEquals(1, op3Baked.seamTriggerLines.size)
        assertTrue(op3Baked.seamTriggerLines.values.all { it.isNotEmpty() })
        for (placement in op3Baked.placements) {
            val exits = op3Baked.map.linedefs
                .subList(
                    placement.lineOffset,
                    placement.lineOffset + 6,
                )
                .count { it.special == 11 || it.special == 51 }
            assertEquals(
                if (placement.origin == "E2M7") 1 else 0, exits,
                placement.origin,
            )
        }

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
        // Missing E2M4 denies only E2M1-E2M4; earlier clusters
        // and a pack with only the E2 maps stay independent.
        val noE2M4 = maps(
            "E1M6", "E1M7", "E2M1", "E2M2", "E2M3",
        )
        val deniedE2 = SeamHost.prepareBaked(
            StitchBake.op2E2M1E2M4Spec(), noE2M4,
        )
        assertTrue(deniedE2 is SeamHostPrepareResult.Denied)
        assertTrue(
            (deniedE2 as SeamHostPrepareResult.Denied).reasons
                .any { "E2M4" in it },
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op2E1M6E1M7Spec(), noE2M4)
                is SeamHostPrepareResult.Ready,
        )
        val onlyE2 = maps("E2M1", "E2M2", "E2M3", "E2M4")
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op2E2M1E2M4Spec(), onlyE2)
                is SeamHostPrepareResult.Ready,
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op2E1M6E1M7Spec(), onlyE2)
                is SeamHostPrepareResult.Denied,
        )
        // Specs smuggling the E2M9 secret map, the E2M8 boss
        // arena, or the E2M5 secret host into a graft deny whole
        // at bake, even with every map supplied.
        for ((name, origins) in listOf(
            "OP2-E2M4-E2M9" to listOf("E2M4", "E2M9"),
            "OP2-E2M7-E2M8" to listOf("E2M7", "E2M8"),
            "OP2-E2M4-E2M5" to listOf("E2M4", "E2M5"),
        )) {
            val smuggledE2 = StitchBake.op2E2M1E2M4Spec().copy(
                name = name, origins = origins,
            )
            assertTrue(
                SeamHost.prepareBaked(
                    smuggledE2, maps(*origins.toTypedArray()),
                ) is SeamHostPrepareResult.Denied,
                name,
            )
        }
        // Missing E2M7 denies only E2M6+E2M7; earlier clusters
        // and a pack with only the Op3 maps stay independent.
        val noE2M7 = maps("E2M1", "E2M2", "E2M3", "E2M4", "E2M6")
        val deniedOp3 = SeamHost.prepareBaked(
            StitchBake.op3E2M6E2M7Spec(), noE2M7,
        )
        assertTrue(deniedOp3 is SeamHostPrepareResult.Denied)
        assertTrue(
            (deniedOp3 as SeamHostPrepareResult.Denied).reasons
                .any { "E2M7" in it },
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op2E2M1E2M4Spec(), noE2M7)
                is SeamHostPrepareResult.Ready,
        )
        val onlyOp3 = maps("E2M6", "E2M7")
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op3E2M6E2M7Spec(), onlyOp3)
                is SeamHostPrepareResult.Ready,
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op2E2M1E2M4Spec(), onlyOp3)
                is SeamHostPrepareResult.Denied,
        )
        // Specs smuggling the E2M5 secret host, the E2M9 secret
        // map, or the E2M8 boss arena into the Op3 graft deny
        // whole at bake, even with every map supplied. E2M5 in
        // particular: co-residence would inert its secret exit.
        for ((name, origins) in listOf(
            "OP3-E2M5-E2M7" to listOf("E2M5", "E2M6", "E2M7"),
            "OP3-E2M6-E2M9" to listOf("E2M6", "E2M9"),
            "OP3-E2M7-E2M8" to listOf("E2M7", "E2M8"),
            "OP3-E2M6-E2M8" to listOf("E2M6", "E2M7", "E2M8"),
        )) {
            val smuggledOp3 = StitchBake.op3E2M6E2M7Spec().copy(
                name = name, origins = origins,
            )
            assertTrue(
                SeamHost.prepareBaked(
                    smuggledOp3, maps(*origins.toTypedArray()),
                ) is SeamHostPrepareResult.Denied,
                name,
            )
        }

        // Internal origin E3M1's authored exit line is an inert
        // seam trigger in the baked E3 lump; only final origin
        // E3M2's exit line stays live.
        val e3Baked = sessions.last().baked
        assertEquals(1, e3Baked.seamTriggerLines.size)
        assertTrue(e3Baked.seamTriggerLines.values.all { it.isNotEmpty() })
        for (placement in e3Baked.placements) {
            val exits = e3Baked.map.linedefs
                .subList(
                    placement.lineOffset,
                    placement.lineOffset + 6,
                )
                .count { it.special == 11 || it.special == 51 }
            assertEquals(
                if (placement.origin == "E3M2") 1 else 0, exits,
                placement.origin,
            )
        }
        // Missing E3M2 denies only E3M1+E3M2; earlier clusters
        // and a pack with only the E3 maps stay independent.
        val noE3M2 = maps("E2M6", "E2M7", "E3M1")
        val deniedE3 = SeamHost.prepareBaked(
            StitchBake.op3E3M1E3M2Spec(), noE3M2,
        )
        assertTrue(deniedE3 is SeamHostPrepareResult.Denied)
        assertTrue(
            (deniedE3 as SeamHostPrepareResult.Denied).reasons
                .any { "E3M2" in it },
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op3E2M6E2M7Spec(), noE3M2)
                is SeamHostPrepareResult.Ready,
        )
        val onlyE3 = maps("E3M1", "E3M2")
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op3E3M1E3M2Spec(), onlyE3)
                is SeamHostPrepareResult.Ready,
        )
        assertTrue(
            SeamHost.prepareBaked(StitchBake.op3E2M6E2M7Spec(), onlyE3)
                is SeamHostPrepareResult.Denied,
        )
        // Specs smuggling unplanned E3M3, the E3M9 secret map,
        // or the E3M8 boss arena into the E3 graft deny whole at
        // bake, even with every map supplied. E3M3 in particular:
        // no plan assigns it, so it is never co-resident.
        for ((name, origins) in listOf(
            "OP3-E3M1-E3M3" to listOf("E3M1", "E3M2", "E3M3"),
            "OP3-E3M2-E3M3" to listOf("E3M2", "E3M3"),
            "OP3-E3M1-E3M9" to listOf("E3M1", "E3M9"),
            "OP3-E3M2-E3M8" to listOf("E3M2", "E3M8"),
            "OP3-E3M1-E3M8" to listOf("E3M1", "E3M2", "E3M8"),
        )) {
            val smuggledE3 = StitchBake.op3E3M1E3M2Spec().copy(
                name = name, origins = origins,
            )
            assertTrue(
                SeamHost.prepareBaked(
                    smuggledE3, maps(*origins.toTypedArray()),
                ) is SeamHostPrepareResult.Denied,
                name,
            )
        }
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

    @Test
    fun `route E2M1E2M4 exact only and falls back E2M1 single`() {
        val prepared = listOf(opening, rejoin, e1m6e1m7, e2m1e2m4)
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m1e2m4),
            SeamCaller.routeStartPrepared(CampaignPosition(1, 0), prepared),
        )
        // Mid-cluster, secret-host, boss, and secret positions
        // never stitch: they start as their own single map.
        for ((position, map) in listOf(
            CampaignPosition(1, 1) to "E2M2",
            CampaignPosition(1, 3) to "E2M4",
            CampaignPosition(1, 4) to "E2M5",
            CampaignPosition(1, 7) to "E2M8",
            CampaignPosition(1, 8) to "E2M9",
        )) {
            val route = SeamCaller.routeStartPrepared(position, prepared)
            assertTrue(route is SeamCaller.StartRoute.SingleMap, "$route")
            assertEquals(
                map,
                (route as SeamCaller.StartRoute.SingleMap).mapName,
            )
        }
        // Only earlier clusters prepared (E2 denied/missing):
        // E2M1 single, never back to E1M6/E1M1.
        val unprepared = SeamCaller.routeStartPrepared(
            CampaignPosition(1, 0), listOf(opening, rejoin, e1m6e1m7),
        )
        assertEquals(
            "E2M1",
            (unprepared as SeamCaller.StartRoute.SingleMap).mapName,
        )
        assertTrue(
            SeamCaller.routeStartPrepared(CampaignPosition(1, 0), emptyList())
                is SeamCaller.StartRoute.SingleMap,
        )
        // Inexact candidates ignored beside the valid graft;
        // reversed/duplicate/skipping never stitch, and any
        // candidate reaching the E2M8 boss finale or the E2M9
        // secret map is refused at every position.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m1e2m4),
            SeamCaller.routeStartPrepared(
                CampaignPosition(1, 0),
                listOf(listOf("E2M1", "E2M3"), e2m1e2m4),
            ),
        )
        for (inexact in listOf(
            listOf("E2M4", "E2M3", "E2M2", "E2M1"),
            listOf("E2M1", "E2M2", "E2M2", "E2M4"),
            listOf("E1M8", "E2M1", "E2M2"),
        )) {
            assertTrue(
                SeamCaller.routeStartPrepared(CampaignPosition(1, 0), listOf(inexact))
                    is SeamCaller.StartRoute.SingleMap,
                "$inexact",
            )
        }
        for ((position, candidate) in listOf(
            CampaignPosition(1, 6) to listOf("E2M7", "E2M8"),
            CampaignPosition(1, 7) to listOf("E2M8"),
            CampaignPosition(1, 7) to listOf("E2M8", "E2M9"),
            CampaignPosition(1, 4) to listOf(
                "E2M5", "E2M6", "E2M7", "E2M8",
            ),
        )) {
            assertFalse(
                SeamCaller.isConsecutiveCluster(position, candidate),
                "$candidate at $position",
            )
            assertNull(SeamCaller.clusterExitPosition(position, candidate))
        }
        // Prefix + full cluster both exact: longest wins.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m1e2m4),
            SeamCaller.routeStartPrepared(
                CampaignPosition(1, 0),
                listOf(listOf("E2M1", "E2M2"), e2m1e2m4),
            ),
        )
    }

    @Test
    fun `entry manifest never drags E2M1 continuation back to opening`() {
        // Continuation at E2M1 (manifest still says E1M1, after
        // the E1M8 bridge): the graft stitches, and its
        // single-map fallback is E2M1, never E1M1.
        assertTrue(
            SeamCaller.mayStitchEntry(CampaignPosition(1, 0), e2m1e2m4, "E1M1"),
        )
        assertEquals(
            "E2M1",
            SeamCaller.entrySingleMap(CampaignPosition(1, 0), "E1M1"),
        )
        // Secret-host/boss/secret continuations fall back to
        // their own map; inexact origins never stitch.
        assertEquals(
            "E2M5",
            SeamCaller.entrySingleMap(CampaignPosition(1, 4), "E1M1"),
        )
        assertEquals(
            "E2M8",
            SeamCaller.entrySingleMap(CampaignPosition(1, 7), "E1M1"),
        )
        assertFalse(
            SeamCaller.mayStitchEntry(
                CampaignPosition(1, 0),
                listOf("E2M1", "E2M2", "E2M3", "E2M5"), null,
            ),
        )
    }

    @Test
    fun `E2M1E2M4 cluster exit advances to E2M5 exactly once`() {
        val shell = GameStateMachine(position = CampaignPosition(1, 0))
        assertTrue(shell.beginCluster(e2m1e2m4, "E1M1"))
        val simulator = sim()
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
        // E2M1-E2M4 exit lands on secret-host singleton E2M5,
        // not E2M2; intermission credited to final origin E2M4.
        assertEquals("E2M5", shell.position.mapLumpName())
        assertEquals("E2M4", shell.lastIntermission?.mapName)
        assertNull(shell.activeClusterOrigins)

        val carryBefore = shell.carryover
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        assertEquals("E2M5", shell.position.mapLumpName())
        assertEquals(carryBefore, shell.carryover)
    }

    @Test
    fun `E2M1E2M4 secret flag has no secret target and still advances once`() {
        // Final origin E2M4 authors no secret exit in the
        // campaign table (the secret route hangs off the E2M5
        // host singleton): a secret-flagged cluster exit must
        // not invent E2M9.
        val shell = GameStateMachine(position = CampaignPosition(1, 0))
        assertTrue(shell.beginCluster(e2m1e2m4, "E1M1"))
        val result = shell.onLevelComplete(sim(secretExit = true))
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E2M5", shell.position.mapLumpName())
    }

    @Test
    fun `chain E1M8 single to E2M1E2M4 cluster then E2M5 single`() {
        val shell = GameStateMachine(position = CampaignPosition(0, 7))
        // E1M8 boss singleton: no cluster binds there; its exit
        // crosses the chapter boundary onto the E2 cluster's
        // first origin, which routes as the graft when prepared.
        assertFalse(shell.beginCluster(e2m1e2m4, "OP2-E2M1-E2M4"))
        val bridge = shell.onLevelComplete(sim())
        assertTrue(bridge is AdvanceResult.NextMap)
        assertTrue((bridge as AdvanceResult.NextMap).chapterBoundary)
        assertEquals("E2M1", shell.position.mapLumpName())
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m1e2m4),
            SeamCaller.routeStartPrepared(
                shell.position,
                listOf(opening, rejoin, e1m6e1m7, e2m1e2m4),
            ),
        )
        assertTrue(shell.beginCluster(e2m1e2m4, "OP2-E2M1-E2M4"))
        shell.onLevelComplete(sim())
        assertEquals("E2M5", shell.position.mapLumpName())
        // E2M5 secret host is a singleton: the E2 cluster does
        // not rebind there, and the refusal clears the latch so
        // its own exit advances to E2M6 (the Op3 graft's first
        // origin; that leg is chained in the Round 25 test).
        assertFalse(shell.beginCluster(e2m1e2m4, "OP2-E2M1-E2M4"))
        assertNull(shell.activeClusterOrigins)
        val hostExit = shell.onLevelComplete(sim())
        assertTrue(hostExit is AdvanceResult.NextMap)
        assertEquals("E2M6", shell.position.mapLumpName())
        assertEquals("E2M5", shell.lastIntermission?.mapName)
    }

    @Test
    fun `cluster save routing key resolves E2M1E2M4 spec by lump name`() {
        // SNSV untouched, same contract as E1M6+E1M7: resolve by
        // lump name against campaignClusterSpecs(), rebind only
        // at the cluster's first origin.
        val spec = SeamCaller.campaignClusterSpecs()
            .firstOrNull { it.name == "OP2-E2M1-E2M4" }
        assertEquals(e2m1e2m4, spec?.origins)
        assertEquals("E2M1", spec?.origins?.first())
        val midCluster = GameStateMachine(position = CampaignPosition(1, 0))
        assertTrue(midCluster.beginCluster(e2m1e2m4, "OP2-E2M1-E2M4"))
        assertEquals(e2m1e2m4, midCluster.activeClusterOrigins)
        // Saves at mid-cluster origins, the E2M5 host after the
        // exit, and the E2M8 boss stay unbound, never force-fit.
        for (position in listOf(
            CampaignPosition(1, 1), CampaignPosition(1, 3),
            CampaignPosition(1, 4), CampaignPosition(1, 7),
        )) {
            val shell = GameStateMachine(position = position)
            assertFalse(
                shell.beginCluster(e2m1e2m4, "OP2-E2M1-E2M4"),
                "position $position",
            )
            assertNull(shell.activeClusterOrigins)
        }
        // Lump names no spec carries (secret/boss/host singleton
        // or smuggled graft) resolve to no spec: single-map,
        // failing closed.
        for (lump in listOf(
            "OP2-E2M4-E2M5", "OP2-E2M7-E2M8", "OP2-E2M9", "OP2-E2M5",
        )) {
            assertNull(
                SeamCaller.campaignClusterSpecs()
                    .firstOrNull { it.name == lump },
                lump,
            )
        }
    }

    @Test
    fun `route E2M6E2M7 exact only and falls back E2M6 single`() {
        val prepared = listOf(opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7)
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m6e2m7),
            SeamCaller.routeStartPrepared(CampaignPosition(1, 5), prepared),
        )
        // Secret-host, mid-cluster, boss, and secret positions
        // never stitch: they start as their own single map.
        for ((position, map) in listOf(
            CampaignPosition(1, 4) to "E2M5",
            CampaignPosition(1, 6) to "E2M7",
            CampaignPosition(1, 7) to "E2M8",
            CampaignPosition(1, 8) to "E2M9",
        )) {
            val route = SeamCaller.routeStartPrepared(position, prepared)
            assertTrue(route is SeamCaller.StartRoute.SingleMap, "$route")
            assertEquals(
                map,
                (route as SeamCaller.StartRoute.SingleMap).mapName,
            )
        }
        // Only earlier clusters prepared (Op3 denied/missing):
        // E2M6 single, never back to E2M1/E1M1.
        val unprepared = SeamCaller.routeStartPrepared(
            CampaignPosition(1, 5),
            listOf(opening, rejoin, e1m6e1m7, e2m1e2m4),
        )
        assertEquals(
            "E2M6",
            (unprepared as SeamCaller.StartRoute.SingleMap).mapName,
        )
        assertTrue(
            SeamCaller.routeStartPrepared(CampaignPosition(1, 5), emptyList())
                is SeamCaller.StartRoute.SingleMap,
        )
        // Inexact candidates ignored beside the valid graft;
        // reversed/duplicate/skipping/host-including never
        // stitch, and any candidate reaching the E2M8 boss
        // finale or the E2M9 secret map is refused everywhere.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m6e2m7),
            SeamCaller.routeStartPrepared(
                CampaignPosition(1, 5),
                listOf(listOf("E2M6", "E2M8"), e2m6e2m7),
            ),
        )
        for (inexact in listOf(
            listOf("E2M7", "E2M6"),
            listOf("E2M6", "E2M6"),
            listOf("E2M5", "E2M6", "E2M7"),
            listOf("E2M6", "E2M7", "E2M9"),
        )) {
            assertTrue(
                SeamCaller.routeStartPrepared(CampaignPosition(1, 5), listOf(inexact))
                    is SeamCaller.StartRoute.SingleMap,
                "$inexact",
            )
        }
        for ((position, candidate) in listOf(
            CampaignPosition(1, 5) to listOf("E2M6", "E2M7", "E2M8"),
            CampaignPosition(1, 6) to listOf("E2M7", "E2M8"),
            CampaignPosition(1, 7) to listOf("E2M8"),
            CampaignPosition(1, 7) to listOf("E2M8", "E2M9"),
        )) {
            assertFalse(
                SeamCaller.isConsecutiveCluster(position, candidate),
                "$candidate at $position",
            )
            assertNull(SeamCaller.clusterExitPosition(position, candidate))
        }
        // Prefix + full cluster both exact: longest wins, but a
        // boss-reaching extension is not an exact match at all.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m6e2m7),
            SeamCaller.routeStartPrepared(
                CampaignPosition(1, 5),
                listOf(
                    listOf("E2M6"), e2m6e2m7,
                    listOf("E2M6", "E2M7", "E2M8"),
                ),
            ),
        )
    }

    @Test
    fun `entry manifest never drags E2M6 continuation back to opening`() {
        // Continuation at E2M6 (manifest still says E1M1, after
        // the E2M5 host exit): the graft stitches, and its
        // single-map fallback is E2M6, never E1M1.
        assertTrue(
            SeamCaller.mayStitchEntry(CampaignPosition(1, 5), e2m6e2m7, "E1M1"),
        )
        assertEquals(
            "E2M6",
            SeamCaller.entrySingleMap(CampaignPosition(1, 5), "E1M1"),
        )
        // Secret-host/boss/secret continuations fall back to
        // their own map; inexact origins never stitch.
        assertEquals(
            "E2M5",
            SeamCaller.entrySingleMap(CampaignPosition(1, 4), "E1M1"),
        )
        assertEquals(
            "E2M9",
            SeamCaller.entrySingleMap(CampaignPosition(1, 8), "E1M1"),
        )
        assertFalse(
            SeamCaller.mayStitchEntry(
                CampaignPosition(1, 5), listOf("E2M6", "E2M8"), null,
            ),
        )
    }

    @Test
    fun `E2M6E2M7 cluster exit advances to E2M8 exactly once`() {
        val shell = GameStateMachine(position = CampaignPosition(1, 5))
        assertTrue(shell.beginCluster(e2m6e2m7, "E1M1"))
        val simulator = sim()
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
        // E2M6+E2M7 exit lands on boss singleton E2M8, not E2M7;
        // intermission credited to the final origin E2M7.
        assertEquals("E2M8", shell.position.mapLumpName())
        assertEquals("E2M7", shell.lastIntermission?.mapName)
        assertNull(shell.activeClusterOrigins)

        val carryBefore = shell.carryover
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        assertEquals("E2M8", shell.position.mapLumpName())
        assertEquals(carryBefore, shell.carryover)
    }

    @Test
    fun `E2M6E2M7 secret flag has no secret target and still advances once`() {
        // Final origin E2M7 authors no secret exit in the
        // campaign table (the secret route hangs off the E2M5
        // host singleton): a secret-flagged cluster exit must
        // not invent E2M9.
        val shell = GameStateMachine(position = CampaignPosition(1, 5))
        assertTrue(shell.beginCluster(e2m6e2m7, "E1M1"))
        val result = shell.onLevelComplete(sim(secretExit = true))
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E2M8", shell.position.mapLumpName())
    }

    @Test
    fun `chain E2M1E2M4 cluster to E2M5 single to E2M6E2M7 then E2M8 single to E3M1`() {
        val prepared = listOf(opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7)
        val shell = GameStateMachine(position = CampaignPosition(1, 0))
        assertTrue(shell.beginCluster(e2m1e2m4, "OP2-E2M1-E2M4"))
        shell.onLevelComplete(sim())
        assertEquals("E2M5", shell.position.mapLumpName())
        // E2M5 secret host is a singleton: no cluster binds
        // there; its normal exit lands on the Op3 graft's first
        // origin, which routes as the graft when prepared.
        assertFalse(shell.beginCluster(e2m6e2m7, "OP3-E2M6-E2M7"))
        assertNull(shell.activeClusterOrigins)
        val hostExit = shell.onLevelComplete(sim())
        assertTrue(hostExit is AdvanceResult.NextMap)
        assertEquals("E2M6", shell.position.mapLumpName())
        assertEquals("E2M5", shell.lastIntermission?.mapName)
        assertEquals(
            SeamCaller.StartRoute.Stitch(e2m6e2m7),
            SeamCaller.routeStartPrepared(shell.position, prepared),
        )
        assertTrue(shell.beginCluster(e2m6e2m7, "OP3-E2M6-E2M7"))
        shell.onLevelComplete(sim())
        assertEquals("E2M8", shell.position.mapLumpName())
        // E2M8 is the boss singleton: no cluster binds there, in
        // any shape; the refusal clears the consumed-exit latch
        // so the boss exit itself advances (chapter boundary).
        assertFalse(shell.beginCluster(e2m6e2m7, "OP3-E2M6-E2M7"))
        assertFalse(shell.beginCluster(listOf("E2M8"), "E2M8"))
        assertFalse(shell.beginCluster(listOf("E2M7", "E2M8"), "E2M8"))
        assertNull(shell.activeClusterOrigins)
        val bridge = shell.onLevelComplete(sim())
        assertTrue(bridge is AdvanceResult.NextMap)
        assertTrue((bridge as AdvanceResult.NextMap).chapterBoundary)
        assertEquals("E3M1", shell.position.mapLumpName())
        assertEquals("E2M8", shell.lastIntermission?.mapName)
    }

    @Test
    fun `cluster save routing key resolves E2M6E2M7 spec by lump name`() {
        // SNSV untouched, same contract as E2M1-E2M4: resolve by
        // lump name against campaignClusterSpecs(), rebind only
        // at the cluster's first origin.
        val spec = SeamCaller.campaignClusterSpecs()
            .firstOrNull { it.name == "OP3-E2M6-E2M7" }
        assertEquals(e2m6e2m7, spec?.origins)
        assertEquals("E2M6", spec?.origins?.first())
        val midCluster = GameStateMachine(position = CampaignPosition(1, 5))
        assertTrue(midCluster.beginCluster(e2m6e2m7, "OP3-E2M6-E2M7"))
        assertEquals(e2m6e2m7, midCluster.activeClusterOrigins)
        // Saves at the E2M5 host before the cluster, mid-cluster
        // E2M7, the E2M8 boss after the exit, and the E2M9 secret
        // stay unbound, never force-fit.
        for (position in listOf(
            CampaignPosition(1, 4), CampaignPosition(1, 6),
            CampaignPosition(1, 7), CampaignPosition(1, 8),
        )) {
            val shell = GameStateMachine(position = position)
            assertFalse(
                shell.beginCluster(e2m6e2m7, "OP3-E2M6-E2M7"),
                "position $position",
            )
            assertNull(shell.activeClusterOrigins)
        }
        // Lump names no spec carries (host/secret/boss singleton
        // or smuggled graft) resolve to no spec: single-map,
        // failing closed.
        for (lump in listOf(
            "OP3-E2M5-E2M7", "OP3-E2M7-E2M8", "OP3-E2M9", "OP3-E2M5",
            "OP3-E2M8",
        )) {
            assertNull(
                SeamCaller.campaignClusterSpecs()
                    .firstOrNull { it.name == lump },
                lump,
            )
        }
    }
    @Test
    fun `route E3M1E3M2 exact only and falls back E3M1 single`() {
        val prepared = listOf(
            opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7, e3m1e3m2,
        )
        assertEquals(
            SeamCaller.StartRoute.Stitch(e3m1e3m2),
            SeamCaller.routeStartPrepared(CampaignPosition(2, 0), prepared),
        )
        // Mid-cluster, unplanned, boss, and secret positions
        // never stitch: they start as their own single map.
        for ((position, map) in listOf(
            CampaignPosition(2, 1) to "E3M2",
            CampaignPosition(2, 2) to "E3M3",
            CampaignPosition(2, 7) to "E3M8",
            CampaignPosition(2, 8) to "E3M9",
        )) {
            val route = SeamCaller.routeStartPrepared(position, prepared)
            assertTrue(route is SeamCaller.StartRoute.SingleMap, "$route")
            assertEquals(
                map,
                (route as SeamCaller.StartRoute.SingleMap).mapName,
            )
        }
        // Only earlier clusters prepared (E3 denied/missing):
        // E3M1 single, never back to E2M6/E1M1.
        val unprepared = SeamCaller.routeStartPrepared(
            CampaignPosition(2, 0),
            listOf(opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7),
        )
        assertEquals(
            "E3M1",
            (unprepared as SeamCaller.StartRoute.SingleMap).mapName,
        )
        assertTrue(
            SeamCaller.routeStartPrepared(CampaignPosition(2, 0), emptyList())
                is SeamCaller.StartRoute.SingleMap,
        )
        // Inexact candidates ignored beside the valid graft;
        // reversed/duplicate/skipping never stitch, and any
        // candidate reaching the E3M8 boss finale or the E3M9
        // secret map is refused everywhere. E3M1+E3M2+E3M3 is
        // consecutive, so the generic router cannot refuse it
        // on shape alone -- it is refused at the layers that
        // own the plan: no campaign spec carries it (asserted
        // in the specs test) and bake denies it whole (asserted
        // in the prepare test), so it can never be prepared.
        assertTrue(
            SeamCaller.campaignClusterSpecs().none {
                it.origins == listOf("E3M1", "E3M2", "E3M3")
            },
        )
        for (inexact in listOf(
            listOf("E3M2", "E3M1"),
            listOf("E3M1", "E3M1"),
            listOf("E3M1", "E3M3"),
            listOf("E3M1", "E3M2", "E3M9"),
        )) {
            assertTrue(
                SeamCaller.routeStartPrepared(CampaignPosition(2, 0), listOf(inexact))
                    is SeamCaller.StartRoute.SingleMap,
                "$inexact",
            )
        }
        for ((position, candidate) in listOf(
            CampaignPosition(2, 5) to listOf("E3M6", "E3M7", "E3M8"),
            CampaignPosition(2, 6) to listOf("E3M7", "E3M8"),
            CampaignPosition(2, 7) to listOf("E3M8"),
            CampaignPosition(2, 7) to listOf("E3M8", "E3M9"),
        )) {
            assertFalse(
                SeamCaller.isConsecutiveCluster(position, candidate),
                "$candidate at $position",
            )
            assertNull(SeamCaller.clusterExitPosition(position, candidate))
        }
        // Prefix + full cluster both exact: longest wins.
        assertEquals(
            SeamCaller.StartRoute.Stitch(e3m1e3m2),
            SeamCaller.routeStartPrepared(
                CampaignPosition(2, 0),
                listOf(listOf("E3M1"), e3m1e3m2),
            ),
        )
    }

    @Test
    fun `entry manifest never drags E3M1 continuation back to opening`() {
        // Continuation at E3M1 (manifest still says E1M1, after
        // the E2M8 bridge exit): the graft stitches, and its
        // single-map fallback is E3M1, never E1M1.
        assertTrue(
            SeamCaller.mayStitchEntry(CampaignPosition(2, 0), e3m1e3m2, "E1M1"),
        )
        assertEquals(
            "E3M1",
            SeamCaller.entrySingleMap(CampaignPosition(2, 0), "E1M1"),
        )
        // Unplanned/boss/secret continuations fall back to their
        // own map; inexact origins never stitch.
        assertEquals(
            "E3M3",
            SeamCaller.entrySingleMap(CampaignPosition(2, 2), "E1M1"),
        )
        assertEquals(
            "E3M9",
            SeamCaller.entrySingleMap(CampaignPosition(2, 8), "E1M1"),
        )
        // Non-consecutive origins never stitch at entry either.
        assertFalse(
            SeamCaller.mayStitchEntry(
                CampaignPosition(2, 0),
                listOf("E3M1", "E3M3"), null,
            ),
        )
    }

    @Test
    fun `E3M1E3M2 cluster exit advances to E3M3 exactly once`() {
        val shell = GameStateMachine(position = CampaignPosition(2, 0))
        assertTrue(shell.beginCluster(e3m1e3m2, "E1M1"))
        val simulator = sim()
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
        // E3M1+E3M2 exit lands on unplanned single-map E3M3,
        // not E3M2; intermission credited to final origin E3M2.
        assertEquals("E3M3", shell.position.mapLumpName())
        assertEquals("E3M2", shell.lastIntermission?.mapName)
        assertNull(shell.activeClusterOrigins)

        val carryBefore = shell.carryover
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        assertEquals("E3M3", shell.position.mapLumpName())
        assertEquals(carryBefore, shell.carryover)
    }

    @Test
    fun `E3M1E3M2 secret flag has no secret target and still advances once`() {
        // Final origin E3M2 (index 1) has no secret-exit target
        // in the campaign table, and no E3 secret host is
        // verified in-repo: a secret-flagged cluster exit must
        // not invent E3M9.
        val shell = GameStateMachine(position = CampaignPosition(2, 0))
        assertTrue(shell.beginCluster(e3m1e3m2, "E1M1"))
        val result = shell.onLevelComplete(sim(secretExit = true))
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E3M3", shell.position.mapLumpName())
    }

    @Test
    fun `chain E2M6E2M7 cluster to E2M8 single to E3M1E3M2 then E3M3 single`() {
        val prepared = listOf(
            opening, rejoin, e1m6e1m7, e2m1e2m4, e2m6e2m7, e3m1e3m2,
        )
        val shell = GameStateMachine(position = CampaignPosition(1, 5))
        assertTrue(shell.beginCluster(e2m6e2m7, "OP3-E2M6-E2M7"))
        shell.onLevelComplete(sim())
        assertEquals("E2M8", shell.position.mapLumpName())
        // E2M8 is the boss singleton: no cluster binds there, in
        // any shape; the refusal clears the consumed-exit latch
        // so the boss exit itself advances (chapter boundary)
        // onto the E3 graft's first origin.
        assertFalse(shell.beginCluster(e3m1e3m2, "OP3-E3M1-E3M2"))
        assertFalse(shell.beginCluster(listOf("E2M8"), "E2M8"))
        assertNull(shell.activeClusterOrigins)
        val bridge = shell.onLevelComplete(sim())
        assertTrue(bridge is AdvanceResult.NextMap)
        assertTrue((bridge as AdvanceResult.NextMap).chapterBoundary)
        assertEquals("E3M1", shell.position.mapLumpName())
        assertEquals("E2M8", shell.lastIntermission?.mapName)
        assertEquals(
            SeamCaller.StartRoute.Stitch(e3m1e3m2),
            SeamCaller.routeStartPrepared(shell.position, prepared),
        )
        assertTrue(shell.beginCluster(e3m1e3m2, "OP3-E3M1-E3M2"))
        shell.onLevelComplete(sim())
        assertEquals("E3M3", shell.position.mapLumpName())
        // E3M3 is unplanned: the E3 cluster does not rebind
        // there, and the refusal clears the latch so its own
        // exit advances to E3M4 single.
        assertFalse(shell.beginCluster(e3m1e3m2, "OP3-E3M1-E3M2"))
        assertNull(shell.activeClusterOrigins)
        val e3m3Exit = shell.onLevelComplete(sim())
        assertTrue(e3m3Exit is AdvanceResult.NextMap)
        assertEquals("E3M4", shell.position.mapLumpName())
        assertEquals("E3M3", shell.lastIntermission?.mapName)
    }

    @Test
    fun `cluster save routing key resolves E3M1E3M2 spec by lump name`() {
        // SNSV untouched, same contract as E2M6+E2M7: resolve by
        // lump name against campaignClusterSpecs(), rebind only
        // at the cluster's first origin.
        val spec = SeamCaller.campaignClusterSpecs()
            .firstOrNull { it.name == "OP3-E3M1-E3M2" }
        assertEquals(e3m1e3m2, spec?.origins)
        assertEquals("E3M1", spec?.origins?.first())
        val midCluster = GameStateMachine(position = CampaignPosition(2, 0))
        assertTrue(midCluster.beginCluster(e3m1e3m2, "OP3-E3M1-E3M2"))
        assertEquals(e3m1e3m2, midCluster.activeClusterOrigins)
        // Saves at mid-cluster E3M2, unplanned E3M3 after the
        // exit, the E3M8 boss, and the E3M9 secret stay unbound,
        // never force-fit.
        for (position in listOf(
            CampaignPosition(2, 1), CampaignPosition(2, 2),
            CampaignPosition(2, 7), CampaignPosition(2, 8),
        )) {
            val shell = GameStateMachine(position = position)
            assertFalse(
                shell.beginCluster(e3m1e3m2, "OP3-E3M1-E3M2"),
                "position $position",
            )
            assertNull(shell.activeClusterOrigins)
        }
        // Lump names no spec carries (unplanned-extended graft
        // or secret/boss singleton) resolve to no spec:
        // single-map, failing closed.
        for (lump in listOf(
            "OP3-E3M1-E3M3", "OP3-E3M2-E3M3", "OP3-E3M9", "OP3-E3M8",
            "OP3-E3M3",
        )) {
            assertNull(
                SeamCaller.campaignClusterSpecs()
                    .firstOrNull { it.name == lump },
                lump,
            )
        }
    }
}
