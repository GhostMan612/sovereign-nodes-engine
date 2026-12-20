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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Seam-corridor graft tests (Round 14 lane 03). Synthetic rooms in
 * the StitchBakeTest shape: one rectangular room (sector 0) plus a
 * secret sector, exit line on the east wall, player start inside.
 * No authored data, no WAD payload.
 */
class SeamCorridorTest {

    private fun room(
        name: String,
        w: Int = 1024,
        h: Int = 768,
        floor: Int = 0,
        ceil: Int = 128,
        exitOnEastWall: Boolean = true,
        splitExitSeg: Boolean = false,
    ): MapData {
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128),
        )
        val sectors = listOf(
            Sector(floor, ceil, "FLOOR", "CEIL", 192, 0, 7),
            Sector(floor, ceil, "FLOOR", "CEIL", 160, 9, 0),
        )
        val sidedefs = listOf(
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 1),
            Sidedef(0, 0, "-", "-", "WALL", 1),
        )
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            // Authored exit: east wall, or (denial fixture) north wall.
            if (exitOnEastWall) Linedef(1, 2, 1, 11, 0, 1, -1)
            else Linedef(2, 3, 1, 11, 0, 1, -1),
            Linedef(2, 3, 1, 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1), // west wall (entry wall)
            Linedef(4, 5, 4, 0, 0, 4, 5),
            Linedef(5, 4, 1, 0, 0, 6, -1),
        )
        val segs = linedefs.indices.flatMap { i ->
            val line = linedefs[i]
            if (splitExitSeg && i == 1) {
                listOf(
                    Seg(line.v1, line.v2, 0, i, 0, 0),
                    Seg(line.v2, line.v1, 0, i, 0, 0),
                )
            } else {
                listOf(Seg(line.v1, line.v2, 0, i, 0, 0))
            }
        }
        return MapData(
            name = name,
            things = listOf(Thing(64, 64, 0, 1, 7), Thing(192, 192, 90, 3001, 7)),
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

    private fun bakedOpening(
        mutate: (MutableMap<String, MapData>) -> Unit = {},
    ): BakedStitch {
        val maps = listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5")
            .associateWith { room(it) }.toMutableMap()
        mutate(maps)
        val result = StitchBake.bakeOp1(maps)[0]
        assertTrue(result is StitchBakeResult.Ok, "bake denied: $result")
        return (result as StitchBakeResult.Ok).baked
    }

    private fun ok(result: SeamCorridorResult): GraftedStitch {
        assertTrue(result is SeamCorridorResult.Ok, "expected Ok, got $result")
        return (result as SeamCorridorResult.Ok).grafted
    }

    private fun denied(result: SeamCorridorResult): List<String> {
        assertTrue(
            result is SeamCorridorResult.Denied, "expected Denied, got $result",
        )
        return (result as SeamCorridorResult.Denied).reasons
    }

    @Test
    fun `grafts both Op1 opening corridors as walkable geometry`() {
        val baked = bakedOpening()
        val grafted = ok(SeamCorridor.graft(baked))
        val map = grafted.baked.map
        assertEquals(2, grafted.corridors.size)
        assertEquals(
            listOf("SEAM:E1M1>E1M2", "SEAM:E1M2>E1M3"),
            grafted.corridors.map { it.seamId },
        )
        // Per seam: +1 sector, +6 lines (2 stubs, 2 portals, 2 walls;
        // the 2 authored walls become stub 1 in place).
        assertEquals(baked.map.sectors.size + 2, map.sectors.size)
        assertEquals(baked.map.linedefs.size + 12, map.linedefs.size)
        assertEquals(map.linedefs.size, grafted.baked.taggedLines.size)
        assertEquals(
            map.linedefs.indices.toList(),
            grafted.baked.taggedLines.map { it.index },
        )
        for (corridor in grafted.corridors) {
            // Corridor spans exactly the void gap, portal-width tall.
            assertEquals(StitchBake.VOID_GAP, corridor.rect.x2 - corridor.rect.x1)
            assertEquals(128, corridor.rect.y2 - corridor.rect.y1)
            val sector = map.sectors[corridor.sectorIndex]
            assertEquals(0, sector.floorHeight)
            assertEquals(128, sector.ceilingHeight)
            assertTrue(sector.tag >= StitchBake.SEAM_TAG_FLOOR)
            assertEquals(0, sector.special)
            // Sector topology: src -> corridor -> dst, walkable both ways.
            assertTrue(corridor.sectorIndex in map.neighborSectors(corridor.srcSector))
            assertTrue(corridor.dstSector in map.neighborSectors(corridor.sectorIndex))
            assertTrue(corridor.srcSector in map.neighborSectors(corridor.sectorIndex))
            // Portals are two-sided openings, not walls.
            for (portalIdx in listOf(corridor.srcPortalLine, corridor.dstPortalLine)) {
                val portal = map.linedefs[portalIdx]
                assertTrue(portal.twoSided, "portal $portalIdx not two-sided")
                assertFalse(portal.impassable, "portal $portalIdx impassable")
                assertFalse(portal.blockPlayers)
                assertEquals(0, portal.special)
                val sides = setOf(
                    map.sidedefs[portal.side0].sector,
                    map.sidedefs[portal.side1].sector,
                )
                assertTrue(corridor.sectorIndex in sides)
            }
            // Host trigger moved onto the source portal line.
            assertEquals(
                listOf(corridor.srcPortalLine),
                grafted.baked.seamTriggerLines[corridor.seamId],
            )
            // Corridor lines are seam-tagged for masking.
            val seamTagged = grafted.baked.taggedLines.filter {
                it.seam && it.origin == corridor.seamId
            }
            assertEquals(4, seamTagged.size) // 2 portals + 2 walls
        }
        assertTrue(grafted.baked.notes.none { it.contains("not synthesised") })
        assertTrue(grafted.baked.notes.any { it.contains("corridor grafted") })
    }

    @Test
    fun `slab BSP resolves origin and corridor points to their sectors`() {
        val grafted = ok(SeamCorridor.graft(bakedOpening()))
        val map = grafted.baked.map
        for (placement in grafted.baked.placements) {
            val cx = (placement.bounds.x1 + placement.bounds.x2) / 2
            val sector = map.sectorIndexAt(cx, 384)
            assertNotNull(sector, "no sector at ${placement.origin} centre")
            assertEquals(placement.sectorOffset, sector)
            assertEquals(placement.origin, grafted.baked.sectorOrigins[sector])
        }
        for (corridor in grafted.corridors) {
            val cx = (corridor.rect.x1 + corridor.rect.x2) / 2
            val cy = (corridor.rect.y1 + corridor.rect.y2) / 2
            assertEquals(corridor.sectorIndex, map.sectorIndexAt(cx, cy))
            assertEquals(corridor, grafted.corridorAt(cx, cy))
            // Just inside each portal: source / destination sector.
            assertEquals(
                corridor.srcSector,
                map.sectorIndexAt(corridor.rect.x1 - 32, cy),
            )
            assertEquals(
                corridor.dstSector,
                map.sectorIndexAt(corridor.rect.x2 + 32, cy),
            )
            // Void above the corridor belongs to no origin.
            assertNull(grafted.baked.originAt(cx, corridor.rect.y2 + 128))
        }
        // Root is last; origin subtrees + 4 slab joins (5 slabs).
        assertEquals(4, map.nodes.size)
    }

    @Test
    fun `reject and blockmap cover the corridor honestly`() {
        val baked = bakedOpening()
        val grafted = ok(SeamCorridor.graft(baked))
        val map = grafted.baked.map
        val total = map.sectors.size
        fun blocked(a: Int, b: Int): Boolean {
            val idx = a * total + b
            return map.reject[idx / 8].toInt() and (1 shl (idx % 8)) != 0
        }
        assertTrue(blocked(0, 1)) // authored E1M1 bit preserved
        assertFalse(blocked(1, 0))
        assertTrue(blocked(0, 2)) // cross-origin still blocked
        for (corridor in grafted.corridors) {
            assertFalse(blocked(corridor.sectorIndex, corridor.srcSector))
            assertFalse(blocked(corridor.srcSector, corridor.sectorIndex))
            assertFalse(blocked(corridor.sectorIndex, corridor.dstSector))
            assertFalse(blocked(corridor.dstSector, corridor.sectorIndex))
            // Blocked against a non-portal sector (E1M1 secret, 1).
            assertTrue(blocked(corridor.sectorIndex, 1))
            assertTrue(blocked(1, corridor.sectorIndex))
        }
        assertEquals((total * total + 7) / 8, map.reject.size)
        val bm = map.blockmap
        assertNotNull(bm)
        bm!!
        for (corridor in grafted.corridors) {
            val cx = (corridor.rect.x1 + corridor.rect.x2) / 2
            val cy = (corridor.rect.y1 + corridor.rect.y2) / 2
            val cell = bm.cellIndex(cx, cy)
            assertTrue(cell >= 0)
            assertTrue(
                corridor.srcPortalLine in bm.lists[cell] ||
                    corridor.dstPortalLine in bm.lists[cell] ||
                    bm.lists[cell].isNotEmpty(),
                "corridor cell lists no lines",
            )
        }
        // Every line is in the blockmap cell its midpoint touches.
        for ((index, line) in map.linedefs.withIndex()) {
            val a = map.vertexes[line.v1]
            val b = map.vertexes[line.v2]
            val cell = bm.cellIndex((a.x + b.x) / 2, (a.y + b.y) / 2)
            assertTrue(cell >= 0 && index in bm.lists[cell], "line $index")
        }
    }

    @Test
    fun `input bake is untouched and graft is deterministic`() {
        val baked = bakedOpening()
        val linesBefore = baked.map.linedefs.toList()
        val sectorsBefore = baked.map.sectors.toList()
        val a = ok(SeamCorridor.graft(baked))
        val b = ok(SeamCorridor.graft(bakedOpening()))
        assertEquals(linesBefore, baked.map.linedefs)
        assertEquals(sectorsBefore, baked.map.sectors)
        assertEquals(a.baked.map.vertexes, b.baked.map.vertexes)
        assertEquals(a.baked.map.linedefs, b.baked.map.linedefs)
        assertEquals(a.baked.map.sectors, b.baked.map.sectors)
        assertEquals(a.baked.map.nodes, b.baked.map.nodes)
        assertEquals(a.corridors, b.corridors)
        assertTrue(a.baked.map.reject.contentEquals(b.baked.map.reject))
    }

    @Test
    fun `binding hides corridor lines until the seam is approached`() {
        val grafted = ok(SeamCorridor.graft(bakedOpening()))
        val binding = grafted.binding()
        val entered = E1M1E1M3Cluster.enterCluster(
            binding.state, checkpointAlreadyArmed = false,
        )
        assertNotNull(entered)
        val corridor = grafted.corridors[0]
        assertFalse(binding.decision(corridor.srcPortalLine).draw)
        binding.state.approachSeam(corridor.seamId)
        binding.state.markSeen(
            grafted.baked.taggedLines[corridor.srcPortalLine], Sighting.WALK,
        )
        assertTrue(binding.decision(corridor.srcPortalLine).draw)
        // The far seam stays hidden.
        assertFalse(binding.decision(grafted.corridors[1].srcPortalLine).draw)
    }

    @Test
    fun `denials are fail-closed and leave the host crossing as fallback`() {
        // Exit line not on the east (shelf) edge.
        val offEdge = bakedOpening { it["E1M1"] = room("E1M1", exitOnEastWall = false) }
        assertTrue(
            denied(SeamCorridor.graft(offEdge))
                .any { it.contains("east edge") },
        )
        // Node-builder-split exit line: more than one seg.
        val split = bakedOpening { it["E1M2"] = room("E1M2", splitExitSeg = true) }
        assertTrue(
            denied(SeamCorridor.graft(split)).any { it.contains("segs") },
        )
        // Floor step too tall to walk.
        val stepped = bakedOpening { it["E1M2"] = room("E1M2", floor = 64, ceil = 192) }
        assertTrue(
            denied(SeamCorridor.graft(stepped))
                .any { it.contains("floor step") },
        )
        // Ceiling too low for corridor headroom.
        val low = bakedOpening { it["E1M2"] = room("E1M2", ceil = 48) }
        assertTrue(
            denied(SeamCorridor.graft(low)).any { it.contains("headroom") },
        )
        // Destination entry wall too short to align a portal.
        val short = bakedOpening { it["E1M2"] = room("E1M2", h = 160) }
        assertTrue(
            denied(SeamCorridor.graft(short)).any { it.contains("aligns") },
        )
        // Options that cannot be honoured.
        assertTrue(
            denied(
                SeamCorridor.graft(
                    bakedOpening(),
                    SeamCorridorOptions(minGap = StitchBake.VOID_GAP + 1),
                ),
            ).any { it.contains("void gap") },
        )
        assertTrue(
            denied(
                SeamCorridor.graft(
                    bakedOpening(),
                    SeamCorridorOptions(portalWidth = 63),
                ),
            ).any { it.contains("portalWidth") },
        )
        assertTrue(
            denied(
                SeamCorridor.graft(
                    bakedOpening(),
                    SeamCorridorOptions(minStub = 0),
                ),
            ).any { it.contains("invalid options") },
        )
        // Singleton secret unit: nothing to graft.
        val maps = listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5")
            .associateWith { room(it) }
        val singleton = (StitchBake.bakeOp1(maps)[1] as StitchBakeResult.Ok).baked
        assertTrue(
            denied(SeamCorridor.graft(singleton))
                .any { it.contains("single-origin") },
        )
        // All-or-nothing: one bad seam denies the whole graft, so
        // no corridor exists for the good seam either.
        val oneBad = bakedOpening { it["E1M2"] = room("E1M2", floor = 64, ceil = 192) }
        val reasons = denied(SeamCorridor.graft(oneBad))
        assertTrue(reasons.isNotEmpty())
        assertEquals(18, oneBad.map.linedefs.size) // untouched
    }

    @Test
    fun `rejoin unit grafts its single corridor`() {
        val maps = listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5")
            .associateWith { room(it) }
        val baked = (StitchBake.bakeOp1(maps)[2] as StitchBakeResult.Ok).baked
        val grafted = ok(SeamCorridor.graft(baked))
        assertEquals(1, grafted.corridors.size)
        assertEquals("SEAM:E1M4>E1M5", grafted.corridors[0].seamId)
        val corridor = grafted.corridors[0]
        val cx = (corridor.rect.x1 + corridor.rect.x2) / 2
        val cy = (corridor.rect.y1 + corridor.rect.y2) / 2
        assertEquals(
            corridor.sectorIndex,
            grafted.baked.map.sectorIndexAt(cx, cy),
        )
        // Final origin exit stays live and untouched.
        assertTrue(grafted.baked.map.linedefs.any { it.special == 11 })
    }
}
