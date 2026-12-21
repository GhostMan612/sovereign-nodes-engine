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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * Measured cluster linedef cap (R36 cap lane). The Round-1 assumed
 * 10,000 cap denied the RUST MAP13>MAP14 join (42,718 linedefs)
 * although no code path truncates at 10,000: in-memory indices are
 * Int, the baked lump is never serialised, BLOCKMAP is rebuilt as
 * IntArray lists. The ceiling is now the documented u16
 * linedef-index limit, 65,535 (see ClusterPlan). Synthetic origins
 * at census ratio (~6 linedefs/sector, StitchMask census
 * constants); no authored data.
 */
class ClusterCapTest {

    /** Exact linedef count: 256x256 sector rooms (4 perimeter
     *  lines each) plus interior detail lines. Sector 0 authors
     *  an exit-special line; player start in sector 0. */
    private fun synth(name: String, targetLines: Int): MapData {
        val sectors = maxOf(2, targetLines / 6)
        val cell = 256
        val cols = ceil(sqrt(sectors.toDouble())).toInt()
        val vertexes = mutableListOf<Vertex>()
        val sidedefs = mutableListOf<Sidedef>()
        val linedefs = mutableListOf<Linedef>()
        val segs = mutableListOf<Seg>()
        val subsectors = mutableListOf<Subsector>()
        val sectorList = mutableListOf<Sector>()
        var detailLeft = targetLines - 4 * sectors
        for (s in 0 until sectors) {
            val cx = (s % cols) * cell
            val cy = (s / cols) * cell
            val firstSeg = segs.size
            val vBase = vertexes.size
            vertexes += Vertex(cx, cy)
            vertexes += Vertex(cx + cell, cy)
            vertexes += Vertex(cx + cell, cy + cell)
            vertexes += Vertex(cx, cy + cell)
            sectorList += Sector(0, 128, "FLOOR", "CEIL", 192, 0, 0)
            val corners = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0)
            for ((i, c) in corners.withIndex()) {
                val side = sidedefs.size
                sidedefs += Sidedef(0, 0, "-", "-", "WALL", s)
                val special = if (s == 0 && i == 0) 11 else 0
                linedefs += Linedef(
                    vBase + c.first, vBase + c.second, 1, special, 0,
                    side, -1,
                )
                segs += Seg(
                    vBase + c.first, vBase + c.second, 0,
                    linedefs.size - 1, 0, 0,
                )
            }
            val mine = detailLeft / (sectors - s)
            detailLeft -= mine
            for (d in 0 until mine) {
                val x = cx + 32 + (d % 4) * 48
                val y = cy + 32 + (d / 4) * 48
                val va = vertexes.size
                vertexes += Vertex(x, y)
                vertexes += Vertex(x + 32, y)
                val side = sidedefs.size
                sidedefs += Sidedef(0, 0, "-", "-", "WALL", s)
                linedefs += Linedef(va, va + 1, 1, 0, 0, side, -1)
                segs += Seg(va, va + 1, 0, linedefs.size - 1, 0, 0)
            }
            subsectors += Subsector(segs.size - firstSeg, firstSeg)
        }
        assertEquals(targetLines, linedefs.size)
        return MapData(
            name = name,
            things = listOf(Thing(cell / 2, cell / 2, 0, 1, 7)),
            linedefs = linedefs, sidedefs = sidedefs,
            vertexes = vertexes, segs = segs,
            subsectors = subsectors, nodes = emptyList(),
            sectors = sectorList,
            rejectSize = (sectors * sectors + 7) / 8,
            blockmap = null,
            reject = ByteArray((sectors * sectors + 7) / 8),
        )
    }

    private fun spec() = StitchClusterSpec(
        name = "CAP-PROBE",
        origins = listOf("MAP13", "MAP14"),
        seams = listOf(
            ClusterSeam("MAP13", "MAP14", "mainline", physical = true),
        ),
    )

    @Test
    fun `cap is the u16 linedef-index ceiling with exact boundary`() {
        assertEquals(65_535, ClusterPlan.MAX_CLUSTER_LINEDEFS)
        for (n in listOf(10_001, 42_718, 65_535)) {
            val errs = ClusterPlan.validate(
                origins = listOf("MAP13", "MAP14"), linedefs = n,
                shelfSpanX = 0, shelfSpanY = 0, seams = emptyList(),
            )
            assertTrue(errs.isEmpty(), "linedefs=$n must pass: $errs")
        }
        val over = ClusterPlan.validate(
            origins = listOf("MAP13", "MAP14"), linedefs = 65_536,
            shelfSpanX = 0, shelfSpanY = 0, seams = emptyList(),
        )
        assertEquals(1, over.size, "$over")
        assertTrue(over.single().contains("65536 linedefs over 65535"))
        assertEquals(
            "CLUSTER-LINEDEF-CAP", MapSmoke.auditRule(over.single()),
        )
    }

    @Test
    fun `singleton stays cap-exempt at loader scale`() {
        val errs = ClusterPlan.validate(
            origins = listOf("MAP13"), linedefs = 200_000,
            shelfSpanX = 0, shelfSpanY = 0, seams = emptyList(),
        )
        assertTrue(errs.isEmpty(), "$errs")
    }

    @Test
    fun `rust join size 42718 bakes whole`() {
        val result = StitchBake.bake(
            spec(),
            listOf(synth("MAP13", 21_359), synth("MAP14", 21_359)),
        )
        assertTrue(result is StitchBakeResult.Ok, "expected Ok, got $result")
        val baked = (result as StitchBakeResult.Ok).baked
        assertEquals(42_718, baked.map.linedefs.size)
        assertEquals(42_718, baked.taggedLines.size)
        // Internal exit inert + recorded; final exit stays live.
        assertEquals(
            listOf(0), baked.seamTriggerLines["SEAM:MAP13>MAP14"],
        )
        assertEquals(0, baked.map.linedefs[0].special)
        assertEquals(
            11,
            baked.map.linedefs[baked.placements[1].lineOffset].special,
        )
        // BLOCKMAP rebuilt over every merged line, indices Int.
        val blockmap = baked.map.blockmap
        assertTrue(blockmap != null && blockmap.lists.isNotEmpty())
        val listed = blockmap!!.lists.flatMap { it.asIterable() }.toSet()
        assertEquals((0 until 42_718).toSet(), listed)
        // REJECT sized sectors^2 bits, cross-origin blocked.
        val sectors = baked.map.sectors.size
        assertEquals((sectors * sectors + 7) / 8, baked.map.reject.size)
    }

    @Test
    fun `one line over the ceiling denies the whole bake`() {
        val result = StitchBake.bake(
            spec(),
            listOf(synth("MAP13", 32_768), synth("MAP14", 32_768)),
        )
        assertTrue(
            result is StitchBakeResult.Denied,
            "expected Denied, got $result",
        )
        val reasons = (result as StitchBakeResult.Denied).reasons
        assertTrue(
            reasons.any {
                it.contains("65536 linedefs over 65535 measured cap")
            },
            "$reasons",
        )
    }
}
