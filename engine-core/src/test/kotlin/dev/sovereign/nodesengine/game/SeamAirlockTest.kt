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
 * R29 trigger assemblies + labelled host-assisted void airlock.
 * Synthetic rooms only; no authored data, no WAD payload.
 * Interior exits can never prove a true graft (the exit line is
 * not the shelf east-edge portal wall) -- they airlock, honestly
 * labelled, or fall back. GREEN/GRAFTED stays true-graft only.
 */
class SeamAirlockTest {

    private enum class Exit { EAST, NORTH, SEGMENTED_NORTH, DISTINCT, GAP }

    private fun room(
        name: String,
        exit: Exit = Exit.EAST,
        exitSpecial: Int = 11,
        exitFrontSector: Int = 0,
        ceiling: Int = 128,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128),
            Vertex(341, h), Vertex(682, h),
            Vertex(300, h), Vertex(400, h),
        )
        val sectors = listOf(
            Sector(0, ceiling, "FLOOR", "CEIL", 192, 0, 7),
            Sector(0, 128, "FLOOR", "CEIL", 160, 9, 0),
        )
        // Sidedef 0..7 front sector 0 (or exitFrontSector at 7),
        // 8..9 secret sector 1 (inner fixture lines).
        val sidedefs = (0..6).map { Sidedef(0, 0, "-", "-", "WALL", 0) } +
            listOf(
                Sidedef(0, 0, "-", "-", "WALL", exitFrontSector),
                Sidedef(0, 0, "-", "-", "WALL", 1),
                Sidedef(0, 0, "-", "-", "WALL", 1),
            )
        val exitSide = 7
        val linedefs = when (exit) {
            Exit.EAST -> listOf(
                Linedef(0, 1, 1, 0, 5, 0, -1),
                Linedef(1, 2, 1, exitSpecial, 0, exitSide, -1),
                Linedef(2, 3, 1, 0, 0, 2, -1),
                Linedef(3, 0, 1, 0, 0, 3, -1),
            )
            Exit.NORTH -> listOf(
                Linedef(0, 1, 1, 0, 5, 0, -1),
                Linedef(1, 2, 1, 0, 0, 1, -1),
                Linedef(2, 3, 1, exitSpecial, 0, exitSide, -1),
                Linedef(3, 0, 1, 0, 0, 3, -1),
            )
            Exit.SEGMENTED_NORTH -> listOf(
                Linedef(0, 1, 1, 0, 5, 0, -1),
                Linedef(1, 2, 1, 0, 0, 1, -1),
                // One exit wall in three collinear contiguous
                // segments, east-to-west like the north wall.
                Linedef(2, 7, 1, exitSpecial, 0, exitSide, -1),
                Linedef(7, 6, 1, exitSpecial, 0, exitSide, -1),
                Linedef(6, 3, 1, exitSpecial, 0, exitSide, -1),
                Linedef(3, 0, 1, 0, 0, 3, -1),
            )
            Exit.DISTINCT -> listOf(
                Linedef(0, 1, 1, 0, 5, 0, -1),
                // North assembly first (lowest line index), then
                // a distinct east assembly: no proof joins them.
                Linedef(2, 3, 1, exitSpecial, 0, exitSide, -1),
                Linedef(1, 2, 1, exitSpecial, 0, exitSide, -1),
                Linedef(3, 0, 1, 0, 0, 3, -1),
            )
            Exit.GAP -> listOf(
                Linedef(0, 1, 1, 0, 5, 0, -1),
                Linedef(1, 2, 1, 0, 0, 1, -1),
                Linedef(2, 9, 1, exitSpecial, 0, exitSide, -1),
                Linedef(9, 8, 1, 0, 0, 2, -1), // authored wall gap
                Linedef(8, 3, 1, exitSpecial, 0, exitSide, -1),
                Linedef(3, 0, 1, 0, 0, 3, -1),
            )
        } + listOf(
            Linedef(4, 5, 4, 0, 0, 4, 8),
            Linedef(5, 4, 1, 0, 0, 9, -1),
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
        e1m1: MapData = room("E1M1", Exit.NORTH),
        e1m2: MapData = room("E1M2", Exit.NORTH),
    ): Map<String, MapData> = mapOf(
        "E1M1" to e1m1, "E1M2" to e1m2,
        "E1M3" to room("E1M3"), "E1M9" to room("E1M9"),
        "E1M4" to room("E1M4"), "E1M5" to room("E1M5"),
    )

    private fun ready(
        result: SeamHostPrepareResult,
    ): SeamHostSession {
        assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
        return (result as SeamHostPrepareResult.Ready).session
    }

    private fun baked(maps: Map<String, MapData>): BakedStitch =
        (StitchBake.bake(
            StitchBake.op1OpeningSpec(),
            listOf("E1M1", "E1M2", "E1M3").map { maps.getValue(it) },
        ) as StitchBakeResult.Ok).baked

    @Test
    fun `assembly grouping proof and rejection`() {
        fun cand(
            i: Int, special: Int = 11, front: Int = 3, back: Int = -1,
            ax: Int, ay: Int, bx: Int, by: Int,
        ) = TriggerAssemblies.Candidate(
            i, special, front, back, ax, ay, bx, by,
        )
        val seam = "SEAM:A>B"
        // Collinear contiguous chain (shared vertices) = one.
        assertEquals(
            1,
            TriggerAssemblies.group(
                seam,
                listOf(
                    cand(0, ax = 0, ay = 0, bx = 100, by = 0),
                    cand(1, ax = 100, ay = 0, bx = 250, by = 0),
                    cand(2, ax = 250, ay = 0, bx = 300, by = 0),
                ),
            ).size,
        )
        // Gap, angle, kind, sector, back sector, degenerate:
        // each keeps assemblies distinct (fail closed).
        val base = cand(0, ax = 0, ay = 0, bx = 100, by = 0)
        for (other in listOf(
            cand(1, ax = 101, ay = 0, bx = 200, by = 0),
            cand(1, ax = 100, ay = 0, bx = 100, by = 100),
            cand(1, special = 52, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, front = 4, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, back = 5, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, ax = 100, ay = 0, bx = 100, by = 0),
            cand(1, ax = 100, ay = 8, bx = 200, by = 8),
        )) {
            assertEquals(
                2,
                TriggerAssemblies.group(seam, listOf(base, other)).size,
                "should not join: $other",
            )
        }
    }

    @Test
    fun `bake records assembly kind and segmented exit is one assembly`() {
        val b = baked(
            maps(
                e1m1 = room("E1M1", Exit.SEGMENTED_NORTH),
                e1m2 = room("E1M2", Exit.NORTH, exitSpecial = 52),
            ),
        )
        val a1 = b.seamTriggerAssemblies.getValue("SEAM:E1M1>E1M2")
        assertEquals(1, a1.size)
        assertEquals(3, a1[0].lineIndices.size)
        assertEquals(11, a1[0].special)
        assertEquals(TriggerKind.SWITCH, a1[0].kind)
        val a2 = b.seamTriggerAssemblies.getValue("SEAM:E1M2>E1M3")
        assertEquals(1, a2.size)
        assertEquals(TriggerKind.WALK_OVER, a2[0].kind)
        // Lines themselves are inert after bake.
        for (idx in a1[0].lineIndices) {
            assertEquals(0, b.map.linedefs[idx].special)
        }
    }

    @Test
    fun `interior exits airlock labelled never grafted and walk crosses`() {
        val maps = maps()
        val before = baked(maps)
        val session = ready(
            SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps),
        )
        assertEquals(SeamHostMode.VOID_AIRLOCK, session.mode)
        assertEquals(
            listOf(SeamCrossing.VOID_AIRLOCK, SeamCrossing.VOID_AIRLOCK),
            session.seamOutcomes.map { it.crossing },
        )
        assertTrue(session.statusLine().contains("VOID AIRLOCK"))
        assertTrue(session.statusLine().contains("NOT GRAFTED"))
        assertFalse(session.statusLine().contains(": GRAFTED"))
        assertTrue(
            session.logLine().contains("SEAM:E1M1>E1M2=VOID_AIRLOCK"),
            session.logLine(),
        )
        // Graft denial reasons retained verbatim (east edge).
        assertTrue(
            session.denialReasons.all { it.contains("east edge") },
            session.denialReasons.toString(),
        )
        assertTrue(
            session.baked.notes.any { it.contains("NOT grafted") },
        )
        // Append-only: authored tables are exact prefixes.
        val after = session.baked.map
        assertEquals(
            before.map.linedefs,
            after.linedefs.take(before.map.linedefs.size),
        )
        assertEquals(
            before.map.vertexes,
            after.vertexes.take(before.map.vertexes.size),
        )
        assertEquals(
            before.map.sectors,
            after.sectors.take(before.map.sectors.size),
        )
        assertEquals(before.map.things, after.things)
        assertEquals(
            after.linedefs.indices.toList(),
            session.binding.lines.map { it.index }.sorted(),
        )
        // Airlock sector: enclosed, seam-tagged, REJECT-isolated.
        val airlock = session.corridors[0]
        assertEquals(SeamCrossing.VOID_AIRLOCK, airlock.crossing)
        assertEquals(-1, airlock.srcPortalLine)
        assertEquals(-1, airlock.dstPortalLine)
        val cx = (airlock.rect.x1 + airlock.rect.x2) / 2
        val cy = (airlock.rect.y1 + airlock.rect.y2) / 2
        assertEquals(airlock.sectorIndex, after.sectorIndexAt(cx, cy))
        assertNull(session.baked.originAt(cx, cy))
        val total = after.sectors.size
        fun blocked(a: Int, b: Int): Boolean {
            val idx = a * total + b
            return after.reject[idx / 8].toInt() and
                (1 shl (idx % 8)) != 0
        }
        for (other in 0 until total) {
            if (other == airlock.sectorIndex) {
                assertFalse(blocked(other, other))
            } else {
                assertTrue(blocked(airlock.sectorIndex, other))
                assertTrue(blocked(other, airlock.sectorIndex))
            }
        }
        // No gating bypass: explicit shortcut refuses, standing
        // away from the exit fires nothing.
        assertNull(session.crossHostDriven("SEAM:E1M1>E1M2"))
        val spawn = session.baked.placement("E1M1")!!.entryPoint!!
        session.onPlayerAt(spawn.x, spawn.y)
        assertTrue(
            session.onPlayerAt(spawn.x, spawn.y).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        // Approach the authored north exit: teleport into airlock.
        val trigger = session.baked.seamTriggerLines
            .getValue("SEAM:E1M1>E1M2").single()
        val line = after.linedefs[trigger]
        val a = after.vertexes[line.v1]
        val b = after.vertexes[line.v2]
        val nearX = (a.x + b.x) / 2
        val nearY = (a.y + b.y) / 2 - 16
        val entered = session.onPlayerAt(nearX, nearY)
        val airlockIn = entered.single {
            it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
        }
        assertTrue(
            entered.none {
                it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED &&
                    it.origin == "E1M2"
            },
        )
        assertTrue(airlockIn.landingX!! in airlock.rect.x1..airlock.rect.x2)
        assertTrue(airlockIn.landingY!! in airlock.rect.y1..airlock.rect.y2)
        // Armed once at the trigger.
        assertTrue(
            session.onPlayerAt(nearX, nearY).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        // Inside the airlock: no origin entry yet.
        val inside = session.onPlayerAt(
            airlockIn.landingX!!, airlockIn.landingY!!,
        )
        assertTrue(
            inside.none {
                it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED
            },
            inside.toString(),
        )
        assertEquals(airlock, session.currentCorridor)
        // East threshold: teleport to destination entry, then
        // origin entry credits key reset/checkpoint exactly once.
        val exit = session.onPlayerAt(airlock.rect.x2 - 16, cy)
            .single { it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_EXITED }
        val landing = session.baked.placement("E1M2")!!.entryPoint!!
        assertEquals(landing.x, exit.landingX)
        assertEquals(landing.y, exit.landingY)
        val originEntered = session.onPlayerAt(landing.x, landing.y)
            .single { it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED }
        assertEquals("E1M2", originEntered.origin)
        assertEquals("SEAM:E1M1>E1M2", originEntered.seamId)
        assertTrue(originEntered.firstEntry)
        assertTrue(originEntered.keyReset)
        assertTrue(originEntered.checkpoint)
        assertTrue(session.onPlayerAt(landing.x, landing.y).isEmpty())
    }

    @Test
    fun `segmented exit clears count gate and airlocks`() {
        val session = ready(
            SeamHost.prepareBaked(
                StitchBake.op1OpeningSpec(),
                maps(e1m1 = room("E1M1", Exit.SEGMENTED_NORTH)),
            ),
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            session.outcome("SEAM:E1M1>E1M2"),
        )
        // No COUNT denial; graft denial is the assembly-segments
        // portal proof, audit-classified as such.
        assertFalse(
            session.denialReasons.any {
                it.contains("recorded trigger line assembly, have")
            },
            session.denialReasons.toString(),
        )
        assertTrue(
            session.denialReasons.any {
                MapSmoke.auditRule(it) ==
                    "CORRIDOR-TRIGGER-ASSEMBLY"
            },
            session.denialReasons.toString(),
        )
    }

    @Test
    fun `distinct assemblies fall back until explicit spec choice`() {
        val maps = maps(
            e1m1 = room("E1M1", Exit.DISTINCT),
            e1m2 = room("E1M2", Exit.DISTINCT),
        )
        val before = baked(maps)
        val session = SeamHost.prepare(before)
        assertEquals(SeamHostMode.HOST_DRIVEN_FALLBACK, session.mode)
        assertSame(before, session.baked) // untouched bake
        assertTrue(
            session.denialReasons.any {
                it.contains("2 assemblies") &&
                    MapSmoke.auditRule(it) ==
                    "CORRIDOR-TRIGGER-COUNT"
            },
            session.denialReasons.toString(),
        )
        assertTrue(
            session.denialReasons.any {
                MapSmoke.auditRule(it) == "AIRLOCK-DENIED"
            },
        )
        // Fallback crossing preserved.
        val spawn = session.baked.placement("E1M1")!!.entryPoint!!
        session.onPlayerAt(spawn.x, spawn.y)
        val crossing = session.crossHostDriven("SEAM:E1M1>E1M2")
        assertNotNull(crossing)
        assertEquals(
            SeamHostEvent.Kind.HOST_DRIVEN_CROSSING, crossing!!.kind,
        )

        // Explicit choice (assembly 0 = north) airlocks seam 1;
        // the unchosen east assembly must not fire it.
        val spec = StitchBake.op1OpeningSpec().copy(
            triggerAssemblyChoices = mapOf("SEAM:E1M1>E1M2" to 0),
        )
        val chosen = ready(SeamHost.prepareBaked(spec, maps))
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            chosen.outcome("SEAM:E1M1>E1M2"),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            chosen.outcome("SEAM:E1M2>E1M3"),
        )
        assertEquals(SeamHostMode.MIXED, chosen.mode)
        val spawn2 = chosen.baked.placement("E1M1")!!.entryPoint!!
        chosen.onPlayerAt(spawn2.x, spawn2.y)
        val bounds = chosen.baked.placement("E1M1")!!.bounds
        val nearEast = chosen.onPlayerAt(bounds.x2 - 16, 384)
        assertTrue(
            nearEast.none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
            nearEast.toString(),
        )
        val nearNorth = chosen.onPlayerAt(
            (bounds.x1 + bounds.x2) / 2, bounds.y2 - 16,
        )
        assertTrue(
            nearNorth.any {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
            nearNorth.toString(),
        )
        // Out-of-range choice fails closed to fallback.
        val badSpec = StitchBake.op1OpeningSpec().copy(
            triggerAssemblyChoices = mapOf("SEAM:E1M1>E1M2" to 9),
        )
        val bad = ready(SeamHost.prepareBaked(badSpec, maps))
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            bad.outcome("SEAM:E1M1>E1M2"),
        )
        assertTrue(
            bad.denialReasons.any {
                MapSmoke.auditRule(it) ==
                    "CORRIDOR-TRIGGER-ASSEMBLY-CHOICE"
            },
            bad.denialReasons.toString(),
        )
    }

    @Test
    fun `gap secret-front and low-headroom exits fall back closed`() {
        for (maps in listOf(
            maps(
                e1m1 = room("E1M1", Exit.GAP),
                e1m2 = room("E1M2", Exit.GAP),
            ),
            maps(
                e1m1 = room("E1M1", Exit.NORTH, exitFrontSector = 1),
                e1m2 = room("E1M2", Exit.NORTH, exitFrontSector = 1),
            ),
            maps(
                e1m1 = room("E1M1", Exit.NORTH, ceiling = 32),
                e1m2 = room("E1M2", Exit.NORTH, ceiling = 32),
            ),
        )) {
            val session = ready(
                SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps),
            )
            assertEquals(
                SeamHostMode.HOST_DRIVEN_FALLBACK, session.mode,
                session.denialReasons.toString(),
            )
            assertTrue(session.corridors.isEmpty())
            assertTrue(
                session.denialReasons.any {
                    MapSmoke.auditRule(it) == "AIRLOCK-DENIED"
                },
                session.denialReasons.toString(),
            )
        }
    }

    @Test
    fun `mixed cluster grafts one seam and airlocks the other`() {
        val session = ready(
            SeamHost.prepareBaked(
                StitchBake.op1OpeningSpec(),
                maps(e1m2 = room("E1M2", Exit.EAST)),
            ),
        )
        assertEquals(SeamHostMode.MIXED, session.mode)
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            session.outcome("SEAM:E1M1>E1M2"),
        )
        assertEquals(
            SeamCrossing.GRAFTED,
            session.outcome("SEAM:E1M2>E1M3"),
        )
        assertTrue(
            session.statusLine().contains("MIXED GRAFTED=1 AIRLOCK=1"),
            session.statusLine(),
        )
        assertTrue(session.statusLine().length <= 76)
        // Deterministic across identical prepares.
        val again = ready(
            SeamHost.prepareBaked(
                StitchBake.op1OpeningSpec(),
                maps(e1m2 = room("E1M2", Exit.EAST)),
            ),
        )
        assertEquals(session.corridors, again.corridors)
        assertEquals(session.seamOutcomes, again.seamOutcomes)
        assertEquals(
            session.baked.map.linedefs, again.baked.map.linedefs,
        )
    }

    @Test
    fun `audit rules classify airlock and assembly denials`() {
        assertEquals(
            "AIRLOCK-DENIED",
            MapSmoke.auditRule(
                "CORRIDOR SEAM:A>B: void airlock denied: " +
                    "assembly front sector is secret (special 9)",
            ),
        )
        assertEquals(
            "CORRIDOR-TRIGGER-COUNT",
            MapSmoke.auditRule(
                "CORRIDOR SEAM:A>B: want exactly 1 recorded " +
                    "trigger line assembly, have 2 assemblies",
            ),
        )
        assertEquals(
            "CORRIDOR-TRIGGER-LINE",
            MapSmoke.auditRule(
                "CORRIDOR SEAM:A>B: trigger line 7 is not a " +
                    "one-sided vertical wall on the source east edge",
            ),
        )
    }
}
