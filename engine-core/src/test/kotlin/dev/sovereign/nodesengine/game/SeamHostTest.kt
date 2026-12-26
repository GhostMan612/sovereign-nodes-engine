package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Seam-host wiring tests (Round 17 lane 01): grafted walk and
 * host-driven fallback over the same synthetic Op1 opening rooms
 * as SeamCorridorTest. No authored data, no WAD payload.
 */
class SeamHostTest {

    private fun room(
        name: String,
        exitOnEastWall: Boolean = true,
        distinctExits: Boolean = false,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128), Vertex(w, 384),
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
            if (distinctExits) {
                // East exit stops at mid-wall; authored wall
                // separates it from the north exit, so no
                // grouping proof joins them (east+north sharing
                // the corner would be one R31 chain).
                Linedef(1, 6, 1, 11, 0, 1, -1)
            } else if (exitOnEastWall) {
                Linedef(1, 2, 1, 11, 0, 1, -1)
            } else Linedef(2, 3, 1, 11, 0, 1, -1),
        ) + (if (distinctExits) {
            listOf(Linedef(6, 2, 1, 0, 0, 1, -1))
        } else {
            emptyList()
        }) + listOf(
            // Distinct-exits fixture: a second exit assembly
            // on the north wall (no proof joins them, so
            // graft+airlock fail closed).
            if (distinctExits) Linedef(2, 3, 1, 11, 0, 1, -1)
            else Linedef(2, 3, 1, 0, 0, 2, -1),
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

    private fun maps(
        mutate: (MutableMap<String, MapData>) -> Unit = {},
    ): Map<String, MapData> {
        val maps = listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5")
            .associateWith { room(it) }.toMutableMap()
        mutate(maps)
        return maps
    }

    private fun ready(
        result: SeamHostPrepareResult,
    ): SeamHostSession {
        assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
        return (result as SeamHostPrepareResult.Ready).session
    }

    private fun entry(session: SeamHostSession, origin: String): Thing =
        session.baked.placement(origin)!!.entryPoint!!

    @Test
    fun `grafted session walks portal corridor portal with host duties`() {
        val session = ready(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps()),
        )
        assertEquals(SeamHostMode.GRAFTED, session.mode)
        assertTrue(session.denialReasons.isEmpty())
        assertEquals(2, session.corridors.size)
        // Binding covers every merged line exactly once.
        assertEquals(
            session.baked.map.linedefs.indices.toList(),
            session.binding.lines.map { it.index }.sorted(),
        )

        val spawn = entry(session, "E1M1")
        val atSpawn = session.onPlayerAt(spawn.x, spawn.y)
        val spawnEntry = atSpawn.single {
            it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED
        }
        assertEquals("E1M1", spawnEntry.origin)
        assertTrue(spawnEntry.firstEntry)
        assertFalse(spawnEntry.keyReset) // spawn is not a seam crossing
        assertFalse(spawnEntry.checkpoint)
        // Idempotent at a fixed position.
        assertTrue(session.onPlayerAt(spawn.x, spawn.y).isEmpty())

        for ((corridor, dst) in session.corridors.zip(listOf("E1M2", "E1M3"))) {
            val cx = (corridor.rect.x1 + corridor.rect.x2) / 2
            val cy = (corridor.rect.y1 + corridor.rect.y2) / 2
            val inCorridor = session.onPlayerAt(cx, cy)
            assertTrue(
                inCorridor.any {
                    it.kind == SeamHostEvent.Kind.CORRIDOR_ENTERED &&
                        it.seamId == corridor.seamId
                },
                "no corridor event for ${corridor.seamId}: $inCorridor",
            )
            assertEquals(corridor, session.currentCorridor)
            assertTrue(session.onPlayerAt(cx, cy).isEmpty())

            val landing = entry(session, dst)
            val entered = session.onPlayerAt(landing.x, landing.y)
                .single { it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED }
            assertEquals(dst, entered.origin)
            assertEquals(corridor.seamId, entered.seamId)
            assertTrue(entered.firstEntry)
            assertTrue(entered.keyReset)
            assertTrue(entered.checkpoint)
            assertEquals(dst, session.currentOrigin)
            assertNull(session.currentCorridor)
        }
        assertTrue(session.state.entered("E1M3"))
        assertEquals(
            setOf("SEAM:E1M1>E1M2", "SEAM:E1M2>E1M3"),
            session.state.seamsApproached,
        )
        // Grafted: nothing to teleport, explicit crossing refuses.
        assertNull(session.crossHostDriven("SEAM:E1M2>E1M3"))
    }

    @Test
    fun `backtracking through a corridor re-enters without key reset`() {
        val session = ready(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps()),
        )
        val spawn = entry(session, "E1M1")
        session.onPlayerAt(spawn.x, spawn.y)
        val corridor = session.corridors[0]
        val cx = (corridor.rect.x1 + corridor.rect.x2) / 2
        val cy = (corridor.rect.y1 + corridor.rect.y2) / 2
        session.onPlayerAt(cx, cy)
        val dst = entry(session, "E1M2")
        session.onPlayerAt(dst.x, dst.y)
        session.onPlayerAt(cx, cy)
        val back = session.onPlayerAt(spawn.x, spawn.y)
            .single { it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED }
        assertEquals("E1M1", back.origin)
        assertEquals(corridor.seamId, back.seamId)
        assertFalse(back.firstEntry)
        assertFalse(back.keyReset)
        assertFalse(back.checkpoint)
    }

    @Test
    fun `interior exit airlocks in mixed cluster, graft denial kept`() {
        // R29: E1M1's north exit cannot graft (not the east-edge
        // portal wall) but airlocks; E1M2's east exit grafts.
        // The cluster is MIXED, never claimed grafted whole.
        val baked = (StitchBake.bakeOp1(
            maps { it["E1M1"] = room("E1M1", exitOnEastWall = false) },
        )[0] as StitchBakeResult.Ok).baked
        val session = SeamHost.prepare(baked)
        assertEquals(SeamHostMode.MIXED, session.mode)
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            session.outcome("SEAM:E1M1>E1M2"),
        )
        assertEquals(
            SeamCrossing.GRAFTED,
            session.outcome("SEAM:E1M2>E1M3"),
        )
        assertTrue(session.denialReasons.any { it.contains("east edge") })
        assertEquals(2, session.corridors.size)

        val spawn = entry(session, "E1M1")
        session.onPlayerAt(spawn.x, spawn.y)
        // Approach the inert trigger (north wall of E1M1) from inside.
        val trigger = session.baked.seamTriggerLines
            .getValue("SEAM:E1M1>E1M2").single()
        val line = session.baked.map.linedefs[trigger]
        val a = session.baked.map.vertexes[line.v1]
        val b = session.baked.map.vertexes[line.v2]
        val nearX = (a.x + b.x) / 2
        val nearY = (a.y + b.y) / 2 - 16
        val events = session.onPlayerAt(nearX, nearY)
        val airlockIn = events.single {
            it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
        }
        val airlock = session.corridors.single {
            it.crossing == SeamCrossing.VOID_AIRLOCK
        }
        assertTrue(airlockIn.landingX!! in airlock.rect.x1..airlock.rect.x2)
        // Armed once: standing at the trigger does not re-fire.
        assertTrue(
            session.onPlayerAt(nearX, nearY).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        // Host teleports in; east threshold teleports out to the
        // destination entry; arrival credits the seam once.
        session.onPlayerAt(airlockIn.landingX!!, airlockIn.landingY!!)
        val cy = (airlock.rect.y1 + airlock.rect.y2) / 2
        val exit = session.onPlayerAt(airlock.rect.x2 - 16, cy)
            .single { it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_EXITED }
        val landing = entry(session, "E1M2")
        assertEquals(landing.x, exit.landingX)
        assertEquals(landing.y, exit.landingY)
        val entered = session.onPlayerAt(landing.x, landing.y)
            .single { it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED }
        assertEquals("E1M2", entered.origin)
        assertEquals("SEAM:E1M1>E1M2", entered.seamId)
        assertTrue(entered.firstEntry)
        assertTrue(entered.keyReset)
        assertTrue(entered.checkpoint)
    }

    @Test
    fun `distinct assemblies preserve host-driven fallback untouched`() {
        val baked = (StitchBake.bakeOp1(
            maps {
                it["E1M1"] = room(
                    "E1M1", exitOnEastWall = false, distinctExits = true,
                )
                it["E1M2"] = room(
                    "E1M2", exitOnEastWall = false, distinctExits = true,
                )
            },
        )[0] as StitchBakeResult.Ok).baked
        val linesBefore = baked.map.linedefs.toList()
        val session = SeamHost.prepare(baked)
        assertEquals(SeamHostMode.HOST_DRIVEN_FALLBACK, session.mode)
        assertTrue(session.corridors.isEmpty())
        assertNull(session.grafted)
        // Fallback lump is the input bake itself, byte-identical.
        assertSame(baked, session.baked)
        assertEquals(linesBefore, session.baked.map.linedefs)
    }

    @Test
    fun `explicit fallback crossing validates seam and source origin`() {
        val session = ready(
            SeamHost.prepareBaked(
                StitchBake.op1OpeningSpec(),
                maps {
                    it["E1M1"] = room(
                        "E1M1", exitOnEastWall = false,
                        distinctExits = true,
                    )
                    it["E1M2"] = room(
                        "E1M2", exitOnEastWall = false,
                        distinctExits = true,
                    )
                },
            ),
        )
        assertEquals(SeamHostMode.HOST_DRIVEN_FALLBACK, session.mode)
        // No origin observed yet: refuse.
        assertNull(session.crossHostDriven("SEAM:E1M1>E1M2"))
        val spawn = entry(session, "E1M1")
        session.onPlayerAt(spawn.x, spawn.y)
        assertNull(session.crossHostDriven("SEAM:E1M2>E1M3")) // wrong src
        assertNull(session.crossHostDriven("SEAM:E1M9>E1M4")) // not internal
        assertNull(session.crossHostDriven("SEAM:NOPE>NOPE"))
        val crossing = session.crossHostDriven("SEAM:E1M1>E1M2")
        assertNotNull(crossing)
        assertEquals(
            SeamHostEvent.Kind.HOST_DRIVEN_CROSSING, crossing!!.kind,
        )
    }

    @Test
    fun `bake denial and missing maps deny whole, never fall back`() {
        val missing = SeamHost.prepareBaked(
            StitchBake.op1OpeningSpec(),
            maps() - "E1M2",
        )
        assertTrue(missing is SeamHostPrepareResult.Denied)
        assertTrue(
            (missing as SeamHostPrepareResult.Denied).reasons
                .any { it.contains("E1M2") },
        )
        // Wrong-identity map: bake denies, no session is produced.
        val wrong = SeamHost.prepareBaked(
            StitchBake.op1OpeningSpec(),
            maps { it["E1M2"] = room("E1M3") },
        )
        assertTrue(wrong is SeamHostPrepareResult.Denied)
        assertTrue(
            (wrong as SeamHostPrepareResult.Denied).reasons
                .any { it.contains("identity") },
        )
    }

    @Test
    fun `prepare is deterministic across identical bakes`() {
        val a = ready(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps()),
        )
        val b = ready(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps()),
        )
        assertEquals(a.mode, b.mode)
        assertEquals(a.corridors, b.corridors)
        assertEquals(a.baked.map.linedefs, b.baked.map.linedefs)
        assertEquals(a.denialReasons, b.denialReasons)
        val spawn = entry(a, "E1M1")
        assertEquals(
            a.onPlayerAt(spawn.x, spawn.y),
            b.onPlayerAt(spawn.x, spawn.y),
        )
    }
}
