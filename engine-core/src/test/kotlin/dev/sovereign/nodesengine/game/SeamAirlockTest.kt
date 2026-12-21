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
            Vertex(w, 384),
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
                // a distinct east assembly separated by authored
                // wall: no proof joins them. (North+east sharing
                // the corner vertex would be one R31 chain.)
                Linedef(2, 3, 1, exitSpecial, 0, exitSide, -1),
                Linedef(1, 10, 1, exitSpecial, 0, exitSide, -1),
                Linedef(10, 2, 1, 0, 0, 1, -1),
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
        // R31 joins: an angle at a shared vertex (same front)
        // is one contiguous chain; a differing back behind a
        // common front is one collinear wall.
        assertEquals(
            AssemblyGrouping.CONTIGUOUS_CHAIN,
            TriggerAssemblies.group(
                seam,
                listOf(
                    cand(0, ax = 0, ay = 0, bx = 100, by = 0),
                    cand(1, ax = 100, ay = 0, bx = 100, by = 100),
                ),
            ).single().grouping,
        )
        assertEquals(
            1,
            TriggerAssemblies.group(
                seam,
                listOf(
                    cand(0, ax = 0, ay = 0, bx = 100, by = 0),
                    cand(1, back = 5, ax = 100, ay = 0, bx = 200, by = 0),
                ),
            ).size,
        )
        // Gap, kind, sector, degenerate, offset: each keeps
        // assemblies distinct (fail closed).
        val base = cand(0, ax = 0, ay = 0, bx = 100, by = 0)
        for (other in listOf(
            cand(1, ax = 101, ay = 0, bx = 200, by = 0),
            cand(1, special = 52, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, front = 4, ax = 100, ay = 0, bx = 200, by = 0),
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

    // ---- R30 unified assemblies (Glenn choice A) ----

    private fun cand(
        i: Int, special: Int = 52, front: Int, back: Int,
        ax: Int, ay: Int, bx: Int, by: Int,
    ) = TriggerAssemblies.Candidate(
        i, special, front, back, ax, ay, bx, by,
    )

    @Test
    fun `collinear segments differing fronts shared back unify`() {
        // E2M3>E2M4 shape: 5 contiguous segments, 5 front
        // sectors, one shared back sector, one walk-over exit.
        val segments = (0 until 5).map { i ->
            cand(
                i, front = 10 + i, back = 99,
                ax = i * 100, ay = 0, bx = (i + 1) * 100, by = 0,
            )
        }
        val grouped = TriggerAssemblies.group("SEAM:A>B", segments)
        assertEquals(1, grouped.size)
        assertEquals(
            AssemblyGrouping.COLLINEAR_CONTIGUOUS,
            grouped[0].grouping,
        )
        assertEquals((0 until 5).toList(), grouped[0].lineIndices)
        assertEquals(
            listOf(10, 11, 12, 13, 14), grouped[0].allFrontSectors,
        )
        assertEquals(listOf(99), grouped[0].allBackSectors)
        assertEquals(TriggerKind.WALK_OVER, grouped[0].kind)
        // Rejections stay distinct assemblies (fail closed):
        // different back, one-sided differing fronts, gap, angle,
        // different special, unknown special.
        val base = cand(0, front = 10, back = 99, ax = 0, ay = 0, bx = 100, by = 0)
        for (other in listOf(
            cand(1, front = 11, back = 98, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, front = 11, back = -1, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, front = 11, back = 99, ax = 101, ay = 0, bx = 200, by = 0),
            cand(1, front = 11, back = 99, ax = 100, ay = 0, bx = 100, by = 100),
            cand(1, special = 11, front = 11, back = 99, ax = 100, ay = 0, bx = 200, by = 0),
            cand(1, special = 51, front = 11, back = 99, ax = 100, ay = 0, bx = 200, by = 0),
        )) {
            assertEquals(
                2,
                TriggerAssemblies.group(
                    "SEAM:A>B", listOf(base, other),
                ).size,
                "should not join: $other",
            )
        }
        // One-sided differing fronts prove nothing even in a
        // contiguous chain; same-front one-sided still joins
        // exactly as R29.
        assertEquals(
            2,
            TriggerAssemblies.group(
                "SEAM:A>B",
                listOf(
                    cand(0, front = 10, back = -1, ax = 0, ay = 0, bx = 100, by = 0),
                    cand(1, front = 11, back = -1, ax = 100, ay = 0, bx = 200, by = 0),
                ),
            ).size,
        )
        assertEquals(
            1,
            TriggerAssemblies.group(
                "SEAM:A>B",
                listOf(
                    cand(0, front = 10, back = -1, ax = 0, ay = 0, bx = 100, by = 0),
                    cand(1, front = 10, back = -1, ax = 100, ay = 0, bx = 200, by = 0),
                ),
            ).size,
        )
    }

    @Test
    fun `closed perimeter same sector pair unifies`() {
        // E3M1>E3M2 shape: 4 perimeter sides, same special and
        // same front/back pair, not collinear-contiguous.
        fun rect(
            base: Int, x0: Int, y0: Int, front: Int = 7, back: Int = 8,
            special: Int = 52,
        ) = listOf(
            cand(base, special, front, back, x0, y0, x0 + 256, y0),
            cand(base + 1, special, front, back, x0 + 256, y0, x0 + 256, y0 + 256),
            cand(base + 2, special, front, back, x0 + 256, y0 + 256, x0, y0 + 256),
            cand(base + 3, special, front, back, x0, y0 + 256, x0, y0),
        )
        val grouped = TriggerAssemblies.group("SEAM:A>B", rect(0, 0, 0))
        assertEquals(1, grouped.size)
        assertEquals(
            AssemblyGrouping.CLOSED_PERIMETER, grouped[0].grouping,
        )
        assertEquals(listOf(0, 1, 2, 3), grouped[0].lineIndices)
        assertEquals(listOf(7), grouped[0].allFrontSectors)
        assertEquals(listOf(8), grouped[0].allBackSectors)
        // A split side (5 segments) is still one perimeter.
        val split = rect(0, 0, 0).drop(1) + listOf(
            cand(4, front = 7, back = 8, ax = 0, ay = 0, bx = 128, by = 0),
            cand(5, front = 7, back = 8, ax = 128, ay = 0, bx = 256, by = 0),
        )
        val splitGrouped = TriggerAssemblies.group("SEAM:A>B", split)
        assertEquals(1, splitGrouped.size)
        assertEquals(
            AssemblyGrouping.CLOSED_PERIMETER,
            splitGrouped[0].grouping,
        )
        assertEquals(5, splitGrouped[0].lineIndices.size)
        // Two disjoint perimeters are two assemblies: choosing
        // between them is explicit spec data, never a guess.
        val two = TriggerAssemblies.group(
            "SEAM:A>B", rect(0, 0, 0) + rect(4, 512, 0),
        )
        assertEquals(2, two.size)
        assertTrue(
            two.all { it.grouping == AssemblyGrouping.CLOSED_PERIMETER },
        )
        // Fail-closed shapes: perimeter plus spur, bowtie, one
        // side with a different front sector, one side with a
        // different special, duplicated side. (The open chain
        // rect-minus-one-side is R31 CONTIGUOUS_CHAIN, tested
        // below -- never a perimeter.)
        val open = rect(0, 0, 0).drop(1)
        assertTrue(
            TriggerAssemblies.group("SEAM:A>B", open).none {
                it.grouping == AssemblyGrouping.CLOSED_PERIMETER
            },
        )
        val spur = rect(0, 0, 0) + cand(
            4, front = 7, back = 8, ax = 256, ay = 0, bx = 384, by = 0,
        )
        assertTrue(
            TriggerAssemblies.group("SEAM:A>B", spur).none {
                it.grouping == AssemblyGrouping.CLOSED_PERIMETER
            },
        )
        val bowtie = listOf(
            cand(0, front = 7, back = 8, ax = 0, ay = 0, bx = 256, by = 256),
            cand(1, front = 7, back = 8, ax = 256, ay = 256, bx = 256, by = 0),
            cand(2, front = 7, back = 8, ax = 256, ay = 0, bx = 0, by = 256),
            cand(3, front = 7, back = 8, ax = 0, ay = 256, bx = 0, by = 0),
        )
        assertTrue(
            TriggerAssemblies.group("SEAM:A>B", bowtie).none {
                it.grouping == AssemblyGrouping.CLOSED_PERIMETER
            },
        )
        val wrongFront = rect(0, 0, 0).toMutableList()
        wrongFront[2] = wrongFront[2].copy(frontSector = 9)
        assertTrue(
            TriggerAssemblies.group("SEAM:A>B", wrongFront).size > 1,
        )
        val wrongSpecial = rect(0, 0, 0).toMutableList()
        wrongSpecial[1] = wrongSpecial[1].copy(special = 11)
        assertTrue(
            TriggerAssemblies.group("SEAM:A>B", wrongSpecial).size > 1,
        )
        val duplicated = rect(0, 0, 0) + rect(4, 0, 0).take(1)
        assertTrue(
            TriggerAssemblies.group("SEAM:A>B", duplicated).none {
                it.grouping == AssemblyGrouping.CLOSED_PERIMETER &&
                    it.lineIndices.size == 5
            },
        )
    }

    @Test
    fun `r31 common-front chain perimeter and collinear unify`() {
        // Open chain: exit wall turning two corners of front
        // sector 7, backs differing per segment (one one-sided).
        val chain = listOf(
            cand(0, front = 7, back = 8, ax = 0, ay = 0, bx = 256, by = 0),
            cand(1, front = 7, back = 9, ax = 256, ay = 0, bx = 256, by = 256),
            cand(2, front = 7, back = -1, ax = 256, ay = 256, bx = 0, by = 256),
        )
        val grouped = TriggerAssemblies.group("SEAM:A>B", chain)
        assertEquals(1, grouped.size)
        assertEquals(
            AssemblyGrouping.CONTIGUOUS_CHAIN, grouped[0].grouping,
        )
        assertEquals(listOf(0, 1, 2), grouped[0].lineIndices)
        assertEquals(listOf(7), grouped[0].allFrontSectors)
        assertEquals(listOf(8, 9, -1), grouped[0].allBackSectors)
        // Chain plus a disjoint exit: two assemblies, explicit
        // spec choice required, never a guess.
        val plus = TriggerAssemblies.group(
            "SEAM:A>B",
            chain + cand(
                3, front = 7, back = 8,
                ax = 512, ay = 0, bx = 768, by = 0,
            ),
        )
        assertEquals(2, plus.size)
        // Fail-closed chain shapes stay distinct (>1 assembly,
        // none labelled chain): branch/spur at a corner,
        // differing front past the corner, differing special,
        // gap at the corner, backtrack overlap, crossing legs.
        val spur = chain + cand(
            3, front = 7, back = 8, ax = 256, ay = 0, bx = 384, by = 0,
        )
        val wrongFront = chain.toMutableList()
        wrongFront[2] = wrongFront[2].copy(frontSector = 10)
        val wrongSpecial = chain.toMutableList()
        wrongSpecial[1] = wrongSpecial[1].copy(special = 11)
        val gap = chain.toMutableList()
        gap[1] = cand(
            1, front = 7, back = 9, ax = 257, ay = 0, bx = 257, by = 256,
        )
        val backtrack = listOf(
            cand(0, front = 7, back = 8, ax = 0, ay = 0, bx = 256, by = 0),
            cand(1, front = 7, back = 8, ax = 256, ay = 0, bx = 128, by = 0),
            cand(2, front = 7, back = 8, ax = 128, ay = 0, bx = 128, by = 128),
        )
        val crossing = listOf(
            cand(0, front = 7, back = 8, ax = 0, ay = 0, bx = 256, by = 256),
            cand(1, front = 7, back = 8, ax = 256, ay = 256, bx = 256, by = 0),
            cand(2, front = 7, back = 8, ax = 256, ay = 0, bx = 0, by = 256),
        )
        // Differing front past the corner: the common-front
        // legs still prove a chain, but the odd segment is a
        // second assembly -- no airlock without spec choice.
        assertEquals(
            2,
            TriggerAssemblies.group("SEAM:A>B", wrongFront).size,
        )
        for (shape in listOf(
            spur, wrongSpecial, gap, backtrack, crossing,
        )) {
            val result = TriggerAssemblies.group("SEAM:A>B", shape)
            assertTrue(result.size > 1, "should split: $shape")
            assertTrue(
                result.none {
                    it.grouping == AssemblyGrouping.CONTIGUOUS_CHAIN
                },
                "no chain label: $shape",
            )
        }
        // Closed perimeter, common front, backs differing per
        // side: one perimeter (R31), all backs gated.
        val perimeter = listOf(
            cand(0, front = 7, back = 8, ax = 0, ay = 0, bx = 256, by = 0),
            cand(1, front = 7, back = 9, ax = 256, ay = 0, bx = 256, by = 256),
            cand(2, front = 7, back = 10, ax = 256, ay = 256, bx = 0, by = 256),
            cand(3, front = 7, back = -1, ax = 0, ay = 256, bx = 0, by = 0),
        )
        val perimGrouped =
            TriggerAssemblies.group("SEAM:A>B", perimeter)
        assertEquals(1, perimGrouped.size)
        assertEquals(
            AssemblyGrouping.CLOSED_PERIMETER,
            perimGrouped[0].grouping,
        )
        assertEquals(
            listOf(8, 9, 10, -1), perimGrouped[0].allBackSectors,
        )
        // Collinear, common front, backs differing: one wall.
        val wall = (0 until 3).map { i ->
            cand(
                i, front = 7, back = 20 + i,
                ax = i * 100, ay = 0, bx = (i + 1) * 100, by = 0,
            )
        }
        val wallGrouped = TriggerAssemblies.group("SEAM:A>B", wall)
        assertEquals(1, wallGrouped.size)
        assertEquals(
            AssemblyGrouping.COLLINEAR_CONTIGUOUS,
            wallGrouped[0].grouping,
        )
        assertEquals(
            listOf(20, 21, 22), wallGrouped[0].allBackSectors,
        )
        // Neither sector common to the whole collinear chain
        // (fronts and backs both change): fail closed to
        // distinct assemblies, no guessed split point.
        val neither = listOf(
            cand(0, front = 10, back = 99, ax = 0, ay = 0, bx = 100, by = 0),
            cand(1, front = 11, back = 99, ax = 100, ay = 0, bx = 200, by = 0),
            cand(2, front = 11, back = 98, ax = 200, ay = 0, bx = 300, by = 0),
        )
        assertEquals(
            3,
            TriggerAssemblies.group("SEAM:A>B", neither).size,
        )
    }

    /** Room whose exit is a unified multi-segment assembly:
     *  MULTI_FRONT = north wall in 3 collinear segments fronting
     *  sectors 0/2/3 over shared back sector 4; PERIMETER = an
     *  inner rectangle of 4 walk-over sides, front sector 0,
     *  back sector 4. [secretSector] marks one sector special 9. */
    private fun unifiedRoom(
        name: String,
        perimeter: Boolean,
        secretSector: Int = -1,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(341, h), Vertex(682, h),
            Vertex(384, 256), Vertex(640, 256),
            Vertex(640, 512), Vertex(384, 512),
        )
        val sectors = (0..4).map { i ->
            Sector(
                0, 128, "FLOOR", "CEIL", 192,
                if (i == secretSector) 9 else 0, 7,
            )
        }
        // Sidedefs: 0=front sector 0, 1=front 2, 2=front 3,
        // 3=back sector 4.
        val sidedefs = listOf(0, 2, 3, 4).map {
            Sidedef(0, 0, "-", "-", "WALL", it)
        }
        val walls = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            Linedef(1, 2, 1, 0, 0, 0, -1),
            Linedef(3, 0, 1, 0, 0, 0, -1),
        )
        val exitLines = if (perimeter) {
            listOf(Linedef(2, 3, 1, 0, 0, 0, -1)) + listOf(
                Linedef(6, 7, 4, 52, 0, 0, 3),
                Linedef(7, 8, 4, 52, 0, 0, 3),
                Linedef(8, 9, 4, 52, 0, 0, 3),
                Linedef(9, 6, 4, 52, 0, 0, 3),
            )
        } else {
            listOf(
                Linedef(2, 5, 4, 52, 0, 0, 3),
                Linedef(5, 4, 4, 52, 0, 1, 3),
                Linedef(4, 3, 4, 52, 0, 2, 3),
            )
        }
        val linedefs = walls + exitLines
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
            rejectSize = 4,
            blockmap = null,
            reject = ByteArray(4),
        )
    }

    @Test
    fun `unified assemblies airlock never graft and fire chosen only`() {
        for (perimeter in listOf(false, true)) {
            val session = ready(
                SeamHost.prepareBaked(
                    StitchBake.op1OpeningSpec(),
                    maps(
                        e1m1 = unifiedRoom("E1M1", perimeter),
                        e1m2 = unifiedRoom("E1M2", perimeter),
                    ),
                ),
            )
            assertEquals(
                SeamHostMode.VOID_AIRLOCK, session.mode,
                session.denialReasons.toString(),
            )
            assertEquals(
                listOf(
                    SeamCrossing.VOID_AIRLOCK,
                    SeamCrossing.VOID_AIRLOCK,
                ),
                session.seamOutcomes.map { it.crossing },
            )
            assertTrue(session.statusLine().contains("NOT GRAFTED"))
            val assembly = session.baked.seamTriggerAssemblies
                .getValue("SEAM:E1M1>E1M2").single()
            assertEquals(
                if (perimeter) {
                    AssemblyGrouping.CLOSED_PERIMETER
                } else {
                    AssemblyGrouping.COLLINEAR_CONTIGUOUS
                },
                assembly.grouping,
            )
            assertEquals(
                if (perimeter) 4 else 3, assembly.lineIndices.size,
            )
            if (!perimeter) {
                assertEquals(
                    3, assembly.allFrontSectors.size,
                    assembly.allFrontSectors.toString(),
                )
            }
            // Multi-segment graft denial retained, audit-classified;
            // no COUNT denial (one unified assembly).
            assertTrue(
                session.denialReasons.any {
                    MapSmoke.auditRule(it) ==
                        "CORRIDOR-TRIGGER-ASSEMBLY"
                },
                session.denialReasons.toString(),
            )
            assertFalse(
                session.denialReasons.any {
                    MapSmoke.auditRule(it) ==
                        "CORRIDOR-TRIGGER-COUNT"
                },
                session.denialReasons.toString(),
            )
            assertTrue(
                session.baked.notes.any {
                    it.contains("unified trigger assembly") &&
                        it.contains("never true-graft")
                },
                session.baked.notes.toString(),
            )
            // No gating bypass: explicit shortcut refuses; the
            // authored assembly proximity is the only entry.
            assertNull(session.crossHostDriven("SEAM:E1M1>E1M2"))
            val bounds = session.baked.placement("E1M1")!!.bounds
            val spawn = session.baked.placement("E1M1")!!.entryPoint!!
            session.onPlayerAt(spawn.x, spawn.y)
            val near = if (perimeter) {
                // Just south of the perimeter's south side.
                session.onPlayerAt(
                    bounds.x1 + 512, bounds.y1 + 240,
                )
            } else {
                // Just south of the middle north-wall segment
                // (a non-first front sector of the assembly).
                session.onPlayerAt(
                    bounds.x1 + 512, bounds.y2 - 16,
                )
            }
            assertTrue(
                near.any {
                    it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
                },
                near.toString(),
            )
        }
    }

    @Test
    fun `secret sector in unified assembly denies airlock closed`() {
        // Secret on a non-first front sector (multi-front) and
        // secret on the shared back sector (perimeter): grouping
        // must not smuggle either past the airlock gates.
        for ((perimeter, secret) in listOf(
            false to 3, true to 4, false to 4,
        )) {
            val session = ready(
                SeamHost.prepareBaked(
                    StitchBake.op1OpeningSpec(),
                    maps(
                        e1m1 = unifiedRoom("E1M1", perimeter, secret),
                        e1m2 = unifiedRoom("E1M2", perimeter, secret),
                    ),
                ),
            )
            assertEquals(
                SeamHostMode.HOST_DRIVEN_FALLBACK, session.mode,
                session.denialReasons.toString(),
            )
            assertTrue(session.corridors.isEmpty())
            assertTrue(
                session.denialReasons.any {
                    it.contains("is secret (special 9)") &&
                        MapSmoke.auditRule(it) == "AIRLOCK-DENIED"
                },
                session.denialReasons.toString(),
            )
        }
    }

    @Test
    fun `hard virtual seam never grafts or airlocks`() {
        // Same unified assembly, but the seam kind is bridge:
        // hard-virtual seams stay host-driven however clean the
        // assembly proof is.
        val maps = maps(
            e1m1 = unifiedRoom("E1M1", perimeter = true),
            e1m2 = unifiedRoom("E1M2", perimeter = true),
        )
        val baked = baked(maps)
        val bridgeSpec = baked.spec.copy(
            seams = baked.spec.seams.map {
                if (it.id == "SEAM:E1M1>E1M2") {
                    it.copy(kind = "bridge")
                } else {
                    it
                }
            },
        )
        val relabelled = BakedStitch(
            spec = bridgeSpec,
            map = baked.map,
            placements = baked.placements,
            taggedLines = baked.taggedLines,
            sectorOrigins = baked.sectorOrigins,
            secretSectors = baked.secretSectors,
            seamTriggerLines = baked.seamTriggerLines,
            spanX = baked.spanX,
            spanY = baked.spanY,
            notes = baked.notes,
            seamTriggerAssemblies = baked.seamTriggerAssemblies,
        )
        val session = SeamHost.prepare(relabelled)
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            session.outcome("SEAM:E1M1>E1M2"),
        )
        assertTrue(
            session.corridors.none {
                it.seamId == "SEAM:E1M1>E1M2"
            },
        )
        assertTrue(
            session.denialReasons.any {
                MapSmoke.auditRule(it) == "CORRIDOR-HARD-VIRTUAL"
            },
            session.denialReasons.toString(),
        )
    }

    // ---- R34 unified multi-assembly choice -1 ----

    @Test
    fun `unified choice minus one airlocks all assemblies any segment`() {
        val maps = maps(
            e1m1 = room("E1M1", Exit.DISTINCT),
            e1m2 = room("E1M2", Exit.DISTINCT),
        )
        val spec = StitchBake.op1OpeningSpec().copy(
            triggerAssemblyChoices = mapOf(
                "SEAM:E1M1>E1M2" to -1,
                "SEAM:E1M2>E1M3" to
                    StitchClusterSpec.ALL_ASSEMBLIES,
            ),
        )
        assertEquals(-1, StitchClusterSpec.ALL_ASSEMBLIES)
        val session = ready(SeamHost.prepareBaked(spec, maps))
        // Both seams airlock; unified never true-grafts/GREEN.
        assertEquals(SeamHostMode.VOID_AIRLOCK, session.mode)
        assertEquals(
            listOf(
                SeamCrossing.VOID_AIRLOCK,
                SeamCrossing.VOID_AIRLOCK,
            ),
            session.seamOutcomes.map { it.crossing },
        )
        assertTrue(session.statusLine().contains("NOT GRAFTED"))
        // No COUNT denial; graft denial is the unified-set proof.
        assertFalse(
            session.denialReasons.any {
                MapSmoke.auditRule(it) == "CORRIDOR-TRIGGER-COUNT"
            },
            session.denialReasons.toString(),
        )
        assertTrue(
            session.denialReasons.any {
                it.contains("unified") &&
                    it.contains("choice -1 = ALL") &&
                    MapSmoke.auditRule(it) ==
                    "CORRIDOR-TRIGGER-ASSEMBLY"
            },
            session.denialReasons.toString(),
        )
        assertTrue(
            session.baked.notes.any {
                it.contains("unifies ALL assemblies")
            },
            session.baked.notes.toString(),
        )
        // Trigger set = every assembly segment, ascending.
        val corridor = session.corridors[0]
        assertEquals(
            session.baked.seamTriggerLines
                .getValue("SEAM:E1M1>E1M2").sorted(),
            corridor.triggerLines,
        )
        assertEquals(2, corridor.triggerLines.size)
        assertNull(session.crossHostDriven("SEAM:E1M1>E1M2"))
        // Any segment fires: east assembly (unchosen under a
        // single index choice) enters the one airlock...
        val bounds = session.baked.placement("E1M1")!!.bounds
        val spawn = session.baked.placement("E1M1")!!.entryPoint!!
        session.onPlayerAt(spawn.x, spawn.y)
        val nearEast = session.onPlayerAt(bounds.x2 - 16, 384)
        assertTrue(
            nearEast.any {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED &&
                    it.seamId == "SEAM:E1M1>E1M2" &&
                    it.origin == "E1M2"
            },
            nearEast.toString(),
        )
        // ...and in a fresh session the north assembly fires
        // the same seam to the same next map.
        val again = ready(SeamHost.prepareBaked(spec, maps))
        assertEquals(session.corridors, again.corridors)
        assertEquals(session.seamOutcomes, again.seamOutcomes)
        val spawn2 = again.baked.placement("E1M1")!!.entryPoint!!
        again.onPlayerAt(spawn2.x, spawn2.y)
        val nearNorth = again.onPlayerAt(
            (bounds.x1 + bounds.x2) / 2, bounds.y2 - 16,
        )
        assertTrue(
            nearNorth.any {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED &&
                    it.origin == "E1M2"
            },
            nearNorth.toString(),
        )
    }

    @Test
    fun `unified choice gate failure in second assembly denies`() {
        // DISTINCT room whose SECOND (east) assembly fronts a
        // gated sector: secret (sidedef 8 = sector 1), or a
        // low-headroom sector appended for the purpose. The
        // first (north) assembly stays clean.
        fun gated(name: String, headroom: Boolean): MapData {
            val base = room(name, Exit.DISTINCT)
            val sectors = if (headroom) {
                base.sectors + Sector(
                    0, 32, "FLOOR", "CEIL", 192, 0, 0,
                )
            } else {
                base.sectors
            }
            val sidedefs = if (headroom) {
                base.sidedefs + Sidedef(
                    0, 0, "-", "-", "WALL", base.sectors.size,
                )
            } else {
                base.sidedefs
            }
            // East assembly is linedef 2; sidedef 8 fronts the
            // secret sector 1, the appended sidedef the
            // low-headroom sector.
            val eastSide = if (headroom) base.sidedefs.size else 8
            return MapData(
                name = base.name,
                things = base.things,
                linedefs = base.linedefs.mapIndexed { i, line ->
                    if (i == 2) line.copy(side0 = eastSide) else line
                },
                sidedefs = sidedefs,
                vertexes = base.vertexes,
                segs = base.segs,
                subsectors = base.subsectors,
                nodes = base.nodes,
                sectors = sectors,
                rejectSize = base.rejectSize,
                blockmap = base.blockmap,
                reject = base.reject,
            )
        }
        for (headroom in listOf(false, true)) {
            val maps = maps(
                e1m1 = gated("E1M1", headroom),
                e1m2 = gated("E1M2", headroom),
            )
            val unified = StitchBake.op1OpeningSpec().copy(
                triggerAssemblyChoices = mapOf(
                    "SEAM:E1M1>E1M2" to -1,
                    "SEAM:E1M2>E1M3" to -1,
                ),
            )
            val denied = ready(SeamHost.prepareBaked(unified, maps))
            assertEquals(
                SeamHostMode.HOST_DRIVEN_FALLBACK, denied.mode,
                denied.denialReasons.toString(),
            )
            assertTrue(denied.corridors.isEmpty())
            assertTrue(
                denied.denialReasons.any {
                    MapSmoke.auditRule(it) == "AIRLOCK-DENIED" &&
                        it.contains(
                            if (headroom) {
                                "airlock headroom"
                            } else {
                                "is secret (special 9)"
                            },
                        )
                },
                denied.denialReasons.toString(),
            )
            // Single choice 0 (clean north assembly only) still
            // airlocks the same seam: the denial is the second
            // assembly's gate, and single-choice is unchanged.
            val single = StitchBake.op1OpeningSpec().copy(
                triggerAssemblyChoices = mapOf(
                    "SEAM:E1M1>E1M2" to 0,
                ),
            )
            val chosen = ready(SeamHost.prepareBaked(single, maps))
            assertEquals(
                SeamCrossing.VOID_AIRLOCK,
                chosen.outcome("SEAM:E1M1>E1M2"),
            )
            assertEquals(
                1, chosen.corridors[0].triggerLines.size,
            )
        }
    }

    @Test
    fun `invalid unified-adjacent choices deny closed`() {
        val distinct = maps(
            e1m1 = room("E1M1", Exit.DISTINCT),
            e1m2 = room("E1M2", Exit.DISTINCT),
        )
        // -2 (below the unified value) and >= count deny.
        for (choice in listOf(-2, -100, 2, 9)) {
            val spec = StitchBake.op1OpeningSpec().copy(
                triggerAssemblyChoices = mapOf(
                    "SEAM:E1M1>E1M2" to choice,
                ),
            )
            val session = ready(
                SeamHost.prepareBaked(spec, distinct),
            )
            assertEquals(
                SeamCrossing.HOST_DRIVEN_FALLBACK,
                session.outcome("SEAM:E1M1>E1M2"),
                "choice $choice: ${session.denialReasons}",
            )
            assertTrue(
                session.denialReasons.any {
                    MapSmoke.auditRule(it) ==
                        "CORRIDOR-TRIGGER-ASSEMBLY-CHOICE"
                },
                session.denialReasons.toString(),
            )
        }
        // Invalid choices deny even on a single-assembly seam:
        // a spec error is never silently ignored.
        for (choice in listOf(-2, 1)) {
            val spec = StitchBake.op1OpeningSpec().copy(
                triggerAssemblyChoices = mapOf(
                    "SEAM:E1M1>E1M2" to choice,
                ),
            )
            val session = ready(
                SeamHost.prepareBaked(spec, maps()),
            )
            assertEquals(
                SeamCrossing.HOST_DRIVEN_FALLBACK,
                session.outcome("SEAM:E1M1>E1M2"),
                "choice $choice: ${session.denialReasons}",
            )
        }
        // Unified -1 on a seam that would otherwise true-graft
        // (single east-edge assembly) airlocks at best: GREEN
        // stays true-graft-only.
        val graftable = maps(e1m2 = room("E1M2", Exit.EAST))
        val unified = StitchBake.op1OpeningSpec().copy(
            triggerAssemblyChoices = mapOf(
                "SEAM:E1M2>E1M3" to -1,
            ),
        )
        val session = ready(
            SeamHost.prepareBaked(unified, graftable),
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            session.outcome("SEAM:E1M2>E1M3"),
            session.denialReasons.toString(),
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
