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
 * Physical stitch lump bake tests (Round 12 lane 01). All geometry
 * is synthetic: each former map is one rectangular room (sector 0)
 * plus a secret sector (sector 1, special 9) with a boundary line
 * and an interior line, an exit-special line, tagged line/sector,
 * and a player start. No authored data, no WAD payload.
 */
class StitchBakeTest {

    private fun room(
        name: String,
        w: Int = 1024,
        h: Int = 768,
        exitSpecial: Int = 11,
        playerStart: Boolean = true,
        lineTag: Int = 5,
        sectorTag: Int = 7,
    ): MapData {
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128),
        )
        val sectors = listOf(
            Sector(0, 128, "FLOOR", "CEIL", 192, 0, sectorTag),
            Sector(0, 128, "FLOOR", "CEIL", 160, 9, 0),
        )
        val sidedefs = listOf(
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0), // secret boundary, front
            Sidedef(0, 0, "-", "-", "WALL", 1), // secret boundary, back
            Sidedef(0, 0, "-", "-", "WALL", 1), // secret interior
        )
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, lineTag, 0, -1),
            Linedef(1, 2, 1, exitSpecial, 0, 1, -1), // authored exit
            Linedef(2, 3, 1, 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1),
            Linedef(4, 5, 4, 0, 0, 4, 5), // two-sided secret boundary
            Linedef(5, 4, 1, 0, 0, 6, -1), // secret interior wall
        )
        val segs = linedefs.indices.map { Seg(linedefs[it].v1, linedefs[it].v2, 0, it, 0, 0) }
        return MapData(
            name = name,
            things = if (playerStart) {
                listOf(Thing(64, 64, 0, 1, 7), Thing(192, 192, 90, 3001, 7))
            } else {
                listOf(Thing(192, 192, 90, 3001, 7))
            },
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = vertexes,
            segs = segs,
            subsectors = listOf(Subsector(segs.size, 0)),
            nodes = emptyList(),
            sectors = sectors,
            rejectSize = 1,
            blockmap = null,
            // bit (0,1) set: sector 0 cannot see secret sector 1.
            reject = byteArrayOf(0b0000_0010),
        )
    }

    private fun op1Maps(): Map<String, MapData> = listOf(
        "E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5",
    ).associateWith { room(it) }

    private fun ok(result: StitchBakeResult): BakedStitch {
        assertTrue(result is StitchBakeResult.Ok, "expected Ok, got $result")
        return (result as StitchBakeResult.Ok).baked
    }

    private fun denied(result: StitchBakeResult): List<String> {
        assertTrue(result is StitchBakeResult.Denied, "expected Denied, got $result")
        return (result as StitchBakeResult.Denied).reasons
    }

    @Test
    fun `bakeOp1 produces three units in route order`() {
        val results = StitchBake.bakeOp1(op1Maps())
        assertEquals(3, results.size)
        val units = results.map { ok(it) }
        assertEquals(
            listOf("OP1-E1M1-E1M3", "OP1-E1M9", "OP1-E1M4-E1M5"),
            units.map { it.spec.name },
        )
        assertEquals(listOf(18, 6, 12), units.map { it.map.linedefs.size })
        assertEquals(listOf(6, 2, 4), units.map { it.map.sectors.size })
        assertEquals(listOf(3, 1, 2), units.map { it.secretCount })
        for (unit in units) {
            assertEquals(unit.map.linedefs.size, unit.taggedLines.size)
            assertEquals(
                unit.map.linedefs.indices.toList(),
                unit.taggedLines.map { it.index },
            )
            assertTrue(unit.notes.any { it.contains("corridor") })
        }
    }

    @Test
    fun `shelf pack keeps orientation, void gap, and int16 span`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        val p = baked.placements
        assertEquals(listOf("E1M1", "E1M2", "E1M3"), p.map { it.origin })
        for (i in 0 until p.size - 1) {
            val gap = p[i + 1].bounds.x1 - p[i].bounds.x2
            assertTrue(gap >= StitchBake.VOID_GAP, "gap $gap < 512")
        }
        // Authored 1024x768 extents preserved, never rotated/mirrored.
        for (placement in p) {
            assertEquals(1024, placement.bounds.x2 - placement.bounds.x1)
            assertEquals(768, placement.bounds.y2 - placement.bounds.y1)
            assertEquals(0, placement.bounds.y1)
        }
        assertEquals(3 * 1024 + 2 * StitchBake.VOID_GAP, baked.spanX)
        assertEquals(768, baked.spanY)
        assertTrue(baked.map.vertexes.all { it.x in -32768..32767 })
        // Void between origins belongs to no origin.
        val voidX = p[0].bounds.x2 + StitchBake.VOID_GAP / 2
        assertNull(baked.originAt(voidX, 384))
        assertEquals("E1M2", baked.originAt(p[1].bounds.x1 + 10, 384))
    }

    @Test
    fun `tags renumber into per-origin blocks, zero stays zero`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        val lines = baked.map.linedefs
        assertEquals(5, lines[0].tag) // E1M1 block 0
        assertEquals(1005, lines[6].tag) // E1M2 block +1000
        assertEquals(2005, lines[12].tag) // E1M3 block +2000
        assertEquals(0, lines[1].tag)
        assertEquals(0, lines[7].tag)
        assertEquals(7, baked.map.sectors[0].tag)
        assertEquals(1007, baked.map.sectors[2].tag)
        assertEquals(2007, baked.map.sectors[4].tag)
        assertEquals(0, baked.map.sectors[1].tag)
        assertTrue(lines.all { it.tag < StitchBake.SEAM_TAG_FLOOR })
    }

    @Test
    fun `tag 1044 widens its origin block instead of denying the bake`() {
        // R32 regression, official E2M2 shape: authored tag 1044
        // escaped the fixed +1000 block, OP2-E2M1-E2M4 was
        // bake-denied and never reached corridor planning.
        // E2M3 authors tag 44, the exact value the old scheme
        // would have collided with (1044 + 1000 == 44 + 2000).
        val baked = ok(
            StitchBake.bake(
                StitchBake.op2E2M1E2M4Spec(),
                listOf(
                    room("E2M1"),
                    room("E2M2", lineTag = 1044, sectorTag = 1044),
                    room("E2M3", lineTag = 44, sectorTag = 44),
                    room("E2M4"),
                ),
            ),
        )
        // Per-origin blocks: minimum 1000, E2M2 widened to 1045;
        // bases cumulative, intervals disjoint, below seam floor.
        assertEquals(
            listOf(0, 1000, 2045, 3045),
            baked.placements.map { it.tagBase },
        )
        assertEquals(
            listOf(1000, 1045, 1000, 1000),
            baked.placements.map { it.tagBlockSize },
        )
        // Line/sector pairing preserved inside each interval;
        // the would-be collision pair is now distinct.
        val lines = baked.map.linedefs
        assertEquals(5, lines[0].tag) // E2M1
        assertEquals(2044, lines[6].tag) // E2M2: 1000 + 1044
        assertEquals(2089, lines[12].tag) // E2M3: 2045 + 44
        assertEquals(3050, lines[18].tag) // E2M4: 3045 + 5
        assertEquals(7, baked.map.sectors[0].tag)
        assertEquals(2044, baked.map.sectors[2].tag)
        assertEquals(2089, baked.map.sectors[4].tag)
        assertEquals(3052, baked.map.sectors[6].tag) // 3045 + 7
        // Tag 0 stays the shared no-target value in every origin.
        assertEquals(0, lines[7].tag)
        assertEquals(0, baked.map.sectors[3].tag)
        // Isolation proof over the whole lump: every nonzero
        // line/sector tag lies in its own origin interval, and
        // no nonzero tag value is shared across origins.
        val seen = HashMap<Int, String>()
        for (placement in baked.placements) {
            val lo = placement.tagBase
            val hi = lo + placement.tagBlockSize
            assertTrue(hi <= StitchBake.SEAM_TAG_FLOOR)
            val originLines = lines.subList(
                placement.lineOffset,
                placement.lineOffset + 6,
            )
            val originSectors = baked.map.sectors.subList(
                placement.sectorOffset,
                placement.sectorOffset + 2,
            )
            for (tag in originLines.map { it.tag } +
                originSectors.map { it.tag }) {
                if (tag == 0) continue
                assertTrue(
                    tag in lo until hi,
                    "tag $tag outside ${placement.origin} " +
                        "interval [$lo, $hi)",
                )
                val prior = seen.put(tag, placement.origin)
                assertTrue(
                    prior == null || prior == placement.origin,
                    "tag $tag shared by $prior and " +
                        placement.origin,
                )
            }
        }
        assertTrue(
            baked.notes.any {
                it.contains("E2M2 tag block enlarged to 1045")
            },
            "enlargement must be noted: ${baked.notes}",
        )
    }

    @Test
    fun `tag block boundary 999 keeps minimum and 1000 widens by one`() {
        val at999 = ok(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(
                    room("E1M4", lineTag = 999, sectorTag = 999),
                    room("E1M5"),
                ),
            ),
        )
        assertEquals(
            listOf(0, 1000), at999.placements.map { it.tagBase },
        )
        assertEquals(
            listOf(1000, 1000),
            at999.placements.map { it.tagBlockSize },
        )
        assertEquals(999, at999.map.linedefs[0].tag)
        assertEquals(1005, at999.map.linedefs[6].tag)
        assertTrue(
            at999.notes.none { it.contains("tag block enlarged") },
        )
        val at1000 = ok(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(
                    room("E1M4", lineTag = 1000, sectorTag = 1000),
                    room("E1M5"),
                ),
            ),
        )
        assertEquals(
            listOf(0, 1001), at1000.placements.map { it.tagBase },
        )
        assertEquals(
            listOf(1001, 1000),
            at1000.placements.map { it.tagBlockSize },
        )
        assertEquals(1000, at1000.map.linedefs[0].tag)
        assertEquals(1000, at1000.map.sectors[0].tag)
        assertEquals(1006, at1000.map.linedefs[6].tag)
        assertEquals(1008, at1000.map.sectors[2].tag)
    }

    @Test
    fun `negative line and sector tags deny fail-closed`() {
        val badLine = denied(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(room("E1M4", lineTag = -1), room("E1M5")),
            ),
        )
        assertTrue(
            badLine.any {
                it.contains("linedef tag -1") &&
                    it.contains("negative")
            },
            "reasons: $badLine",
        )
        val badSector = denied(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(room("E1M4", sectorTag = -7), room("E1M5")),
            ),
        )
        assertTrue(
            badSector.any {
                it.contains("sector tag -7") &&
                    it.contains("negative")
            },
            "reasons: $badSector",
        )
        // Denial wording stays audit-classified (MapSmoke rules).
        assertEquals(
            "BAKE-LINE-TAG-ESCAPE",
            MapSmoke.auditRule(badLine.first { "linedef tag" in it }),
        )
        assertEquals(
            "BAKE-SECTOR-TAG-ESCAPE",
            MapSmoke.auditRule(
                badSector.first { "sector tag" in it },
            ),
        )
    }

    @Test
    fun `tag blocks reaching seam range deny fail-closed`() {
        // Two origins at max tag 30000: cumulative width
        // 30001 + 30001 = 60002 reaches seam machinery 60000+.
        val cumulative = denied(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(
                    room("E1M4", lineTag = 30_000, sectorTag = 30_000),
                    room("E1M5", lineTag = 30_000, sectorTag = 30_000),
                ),
            ),
        )
        assertTrue(
            cumulative.any { it.contains("tag blocks reach") },
            "reasons: $cumulative",
        )
        assertEquals(
            "CLUSTER-TAG-RANGE",
            MapSmoke.auditRule(
                cumulative.first { "tag blocks reach" in it },
            ),
        )
        // A single authored tag inside the seam range itself.
        val seamTag = denied(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(
                    room("E1M4", lineTag = 60_000, sectorTag = 60_000),
                    room("E1M5"),
                ),
            ),
        )
        assertTrue(
            seamTag.any { it.contains("tag blocks reach") },
            "reasons: $seamTag",
        )
        // Hand-built extreme tag denies, never overflows small.
        val extreme = denied(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(
                    room(
                        "E1M4",
                        lineTag = Int.MAX_VALUE,
                        sectorTag = Int.MAX_VALUE,
                    ),
                    room("E1M5"),
                ),
            ),
        )
        assertTrue(
            extreme.any { it.contains("tag blocks reach") },
            "reasons: $extreme",
        )
        // Exact fit is allowed: 29000 + 1000... width 30000 for
        // E1M4 (max 29999) plus 30000 for E1M5 totals 60000,
        // every renumbered tag still below the seam floor.
        val exactFit = ok(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(
                    room("E1M4", lineTag = 29_999, sectorTag = 29_999),
                    room("E1M5", lineTag = 29_999, sectorTag = 29_999),
                ),
            ),
        )
        assertEquals(
            listOf(0, 30_000),
            exactFit.placements.map { it.tagBase },
        )
        assertEquals(29_999, exactFit.map.linedefs[0].tag)
        assertEquals(59_999, exactFit.map.linedefs[6].tag)
        assertTrue(
            exactFit.map.linedefs.all {
                it.tag < StitchBake.SEAM_TAG_FLOOR
            },
        )
        assertTrue(
            exactFit.map.sectors.all {
                it.tag < StitchBake.SEAM_TAG_FLOOR
            },
        )
    }

    @Test
    fun `internal exit lines go inert as seam triggers, final exit stays live`() {
        val units = StitchBake.bakeOp1(op1Maps()).map { ok(it) }
        val opening = units[0]
        // E1M1 exit (line 1) and E1M2 exit (line 7) inert + recorded.
        assertEquals(0, opening.map.linedefs[1].special)
        assertEquals(0, opening.map.linedefs[7].special)
        assertEquals(
            listOf(1), opening.seamTriggerLines["SEAM:E1M1>E1M2"],
        )
        assertEquals(
            listOf(7), opening.seamTriggerLines["SEAM:E1M2>E1M3"],
        )
        // E1M3 exit (line 13) is the cluster's virtual out: live.
        assertEquals(11, opening.map.linedefs[13].special)
        val rejoin = units[2]
        assertEquals(0, rejoin.map.linedefs[1].special) // E1M4 inert
        assertEquals(11, rejoin.map.linedefs[7].special) // E1M5 live
        // Singleton E1M9 exit stays live (secret-return is virtual).
        assertEquals(11, units[1].map.linedefs[1].special)
        assertTrue(units[1].seamTriggerLines.isEmpty())
    }

    @Test
    fun `merged BSP resolves a point in each origin to its own sector`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        for (placement in baked.placements) {
            val cx = (placement.bounds.x1 + placement.bounds.x2) / 2
            val sector = baked.map.sectorIndexAt(cx, 384)
            assertNotNull(sector, "no sector at ${placement.origin} centre")
            assertEquals(placement.origin, baked.sectorOrigins[sector])
            assertEquals(placement.sectorOffset, sector)
        }
        // Root is the last node (sectorIndexAt descends from it).
        assertEquals(2, baked.map.nodes.size) // two void separators
    }

    @Test
    fun `reject is authored within origins and blocked across them`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        val total = baked.map.sectors.size
        fun blocked(a: Int, b: Int): Boolean {
            val idx = a * total + b
            return baked.map.reject[idx / 8].toInt() and (1 shl (idx % 8)) != 0
        }
        assertTrue(blocked(0, 1)) // authored E1M1 bit preserved
        assertFalse(blocked(1, 0)) // authored zero preserved
        assertTrue(blocked(0, 2)) // E1M1 -> E1M2 cross-origin
        assertTrue(blocked(4, 0)) // E1M3 -> E1M1 cross-origin
        assertEquals((total * total + 7) / 8, baked.map.reject.size)
        assertEquals(baked.map.reject.size, baked.map.rejectSize)
    }

    @Test
    fun `blockmap lists every line in the cell its midpoint touches`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        val bm = baked.map.blockmap
        assertNotNull(bm)
        bm!!
        assertTrue(bm.lists.isNotEmpty())
        for ((index, line) in baked.map.linedefs.withIndex()) {
            val a = baked.map.vertexes[line.v1]
            val b = baked.map.vertexes[line.v2]
            val cell = bm.cellIndex((a.x + b.x) / 2, (a.y + b.y) / 2)
            assertTrue(cell >= 0, "line $index midpoint outside blockmap")
            assertTrue(
                index in bm.lists[cell],
                "line $index missing from blockmap cell $cell",
            )
        }
    }

    @Test
    fun `binding masks unentered origins and secret interiors at spawn`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        val binding = baked.binding()
        val entered = E1M1E1M3Cluster.enterCluster(
            binding.state, checkpointAlreadyArmed = false,
        )
        assertNotNull(entered)
        // Every E1M2/E1M3 line hidden (R1), whatever its flags.
        for (line in baked.taggedLines.filter { it.origin != "E1M1" }) {
            assertFalse(
                binding.decision(line.index).draw,
                "line ${line.index} (${line.origin}) leaked at spawn",
            )
        }
        // E1M1 secret interior (line 5) hidden until entered (R4);
        // boundary (line 4) disguised only once seen (R5).
        assertFalse(binding.decision(5).draw)
        assertFalse(binding.decision(4).draw)
        binding.state.markSeen(baked.taggedLines[4], Sighting.WALK)
        assertEquals(DrawStyle.SECRET_DISGUISED, binding.decision(4).style)
        // Secret ids are origin-namespaced at authored indices.
        assertEquals("E1M1:S1", baked.secretSectors[1])
        assertEquals("E1M2:S1", baked.secretSectors[3])
        assertEquals("E1M3:S1", baked.secretSectors[5])
    }

    @Test
    fun `entry points are player starts translated into the lump`() {
        val baked = ok(StitchBake.bakeOp1(op1Maps())[0])
        for (placement in baked.placements) {
            val entry = placement.entryPoint
            assertNotNull(entry, "${placement.origin} entry point")
            assertEquals(1, entry!!.type)
            assertEquals(placement.bounds.x1 + 64, entry.x)
            assertEquals(64, entry.y)
        }
        // First thing overall is the first origin's player start:
        // Simulator's first-type-1 spawn lands in E1M1.
        assertEquals(1, baked.map.things.first { it.type == 1 }.type)
        assertEquals(
            baked.placements[0].entryPoint,
            baked.map.things.first { it.type == 1 },
        )
    }

    @Test
    fun `bake is deterministic`() {
        val a = ok(StitchBake.bakeOp1(op1Maps())[0])
        val b = ok(StitchBake.bakeOp1(op1Maps())[0])
        assertEquals(a.map.vertexes, b.map.vertexes)
        assertEquals(a.map.linedefs, b.map.linedefs)
        assertEquals(a.map.sectors, b.map.sectors)
        assertEquals(a.map.nodes, b.map.nodes)
        assertTrue(a.map.reject.contentEquals(b.map.reject))
        assertEquals(a.seamTriggerLines, b.seamTriggerLines)
    }

    @Test
    fun `denials are fail-closed with reasons and no partial lump`() {
        // Wrong map identity for an origin.
        val wrong = op1Maps().toMutableMap()
        wrong["E1M2"] = room("E1M7")
        assertTrue(
            denied(StitchBake.bakeOp1(wrong)[0]).any { it.contains("E1M7") },
        )
        // Missing origin denies only its unit.
        val missing = op1Maps() - "E1M9"
        val results = StitchBake.bakeOp1(missing)
        assertTrue(results[0] is StitchBakeResult.Ok)
        assertTrue(denied(results[1]).any { it.contains("E1M9") })
        assertTrue(results[2] is StitchBakeResult.Ok)
        // Negative authored tag can never be block-isolated
        // (R32: a large positive tag widens its block instead).
        val badTag = op1Maps().toMutableMap()
        badTag["E1M1"] = room("E1M1", lineTag = -1)
        assertTrue(
            denied(StitchBake.bakeOp1(badTag)[0]).any { it.contains("tag") },
        )
        // No player start in the first origin.
        val noStart = op1Maps().toMutableMap()
        noStart["E1M1"] = room("E1M1", playerStart = false)
        assertTrue(
            denied(StitchBake.bakeOp1(noStart)[0])
                .any { it.contains("player start") },
        )
        // Secret map co-resident with another origin.
        val secretGraft = StitchClusterSpec(
            name = "BAD", origins = listOf("E1M3", "E1M9"),
            seams = listOf(
                ClusterSeam("E1M3", "E1M9", kind = "mainline", physical = true),
            ),
            secretMaps = setOf("E1M9"),
        )
        assertTrue(
            denied(StitchBake.bake(secretGraft, listOf(room("E1M3"), room("E1M9"))))
                .isNotEmpty(),
        )
        // Internal seam virtual: co-resident with no graft.
        val noGraft = StitchBake.op1RejoinSpec().copy(
            seams = E1M4E1M5Cluster.seams.map {
                if (it == E1M4E1M5Cluster.internalSeam) {
                    it.copy(physical = false)
                } else it
            },
        )
        assertTrue(
            denied(StitchBake.bake(noGraft, listOf(room("E1M4"), room("E1M5"))))
                .any { it.contains("virtual") },
        )
        // Packed span beyond int16 coordinates.
        val huge = StitchBake.op1RejoinSpec()
        assertTrue(
            denied(
                StitchBake.bake(
                    huge,
                    listOf(room("E1M4", w = 40_000), room("E1M5", w = 40_000)),
                ),
            ).isNotEmpty(),
        )
    }

    @Test
    fun `walk-over and gun exit specials go inert and trigger like switch exits`() {
        // R27 lane B: Freedoom E2/E3 internal origins exit via
        // special 52 (W1), which the old {11, 51} set left live
        // inside the lump with no recorded trigger. Every
        // EXIT_NORMAL special the engine registers behaves alike.
        for (special in listOf(11, 52, 197)) {
            val baked = ok(
                StitchBake.bake(
                    StitchBake.op1RejoinSpec(),
                    listOf(
                        room("E1M4", exitSpecial = special),
                        room("E1M5", exitSpecial = special),
                    ),
                ),
            )
            val triggers = baked.seamTriggerLines.values.single()
            assertEquals(1, triggers.size, "special $special triggers")
            assertEquals(
                0, baked.map.linedefs[triggers[0]].special,
                "special $special internal exit must be inert",
            )
            // Final origin's exit stays live: cluster virtual out.
            val finalExit = baked.placements[1].lineOffset + 1
            assertEquals(
                special, baked.map.linedefs[finalExit].special,
                "special $special final exit must stay live",
            )
        }
    }

    @Test
    fun `floor special 102 is not an exit and stays live internal`() {
        // Documented table: 102 = S1 floor lower to highest
        // neighbor floor. Freedoom E1M2 authors one; bake must
        // neither inert it nor record it as a seam trigger.
        val baked = ok(
            StitchBake.bake(
                StitchBake.op1RejoinSpec(),
                listOf(room("E1M4", exitSpecial = 102), room("E1M5")),
            ),
        )
        assertTrue(baked.seamTriggerLines.values.single().isEmpty())
        assertEquals(
            102,
            baked.map.linedefs[baked.placements[0].lineOffset + 1].special,
        )
    }

    @Test
    fun `secret exit specials go inert but never become seam triggers`() {
        for (special in listOf(51, 124, 198)) {
            val baked = ok(
                StitchBake.bake(
                    StitchBake.op1RejoinSpec(),
                    listOf(
                        room("E1M4", exitSpecial = special),
                        room("E1M5"),
                    ),
                ),
            )
            assertTrue(
                baked.seamTriggerLines.values.single().isEmpty(),
                "special $special must not trigger the normal seam",
            )
            assertEquals(
                0,
                baked.map.linedefs[baked.placements[0].lineOffset + 1]
                    .special,
                "special $special internal secret exit must be inert",
            )
            assertTrue(
                baked.notes.any { it.contains("secret exit") },
                "special $special note missing: ${baked.notes}",
            )
        }
    }
}
