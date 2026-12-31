package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Graft-denial census (R27 lane B): prepares every campaign
 * cluster from a real pack supplied out-of-band and prints, per
 * cluster, the seam-host mode and the verbatim graft denial
 * reasons, plus the geometry facts each denial gate saw
 * (trigger lines, shelf edges, entry sector, west-edge walls).
 *
 * Gated: runs only when -Dfreedoom.wad=<path> (or env
 * FREEDOOM_WAD) names a readable WAD; otherwise returns early
 * (pass, census not run -- CI baseline check forbids skipped
 * tests, and no WAD payload enters the repo).
 * The pack is read, never written. Assertions are fail-closed
 * invariants only (a prepared session per cluster whose maps
 * load; fallback always carries reasons) -- which clusters graft
 * is pack geometry, reported, not asserted.
 */
class GraftDenialCensusTest {

    @Test
    fun censusCampaignClusters() {
        val path = System.getProperty("freedoom.wad")
            ?: System.getenv("FREEDOOM_WAD")
        if (path.isNullOrBlank()) {
            println("CENSUS not run: no -Dfreedoom.wad supplied")
            return
        }
        val file = File(path)
        if (!file.isFile) {
            println("CENSUS not run: pack not readable: $path")
            return
        }
        val wad = (WadParser.parse(file.readBytes()) as WadResult.Ok).wad
        for (spec in SeamCaller.campaignClusterSpecs()) {
            val maps = spec.origins.associateWith { origin ->
                (MapLoader.load(wad, origin) as? MapResult.Ok)?.map
            }
            if (maps.values.any { it == null }) {
                println("CENSUS ${spec.name}: maps missing " +
                    maps.filterValues { it == null }.keys)
                continue
            }
            @Suppress("UNCHECKED_CAST")
            val loaded = maps as Map<String, dev.sovereign.nodesengine.wad.MapData>
            when (val r = SeamHost.prepareBaked(spec, loaded)) {
                is SeamHostPrepareResult.Denied ->
                    println("CENSUS ${spec.name}: BAKE DENIED ${r.reasons}")
                is SeamHostPrepareResult.Ready -> {
                    val s = r.session
                    println("CENSUS ${spec.name}: mode=${s.mode} " +
                        "corridors=${s.corridors.size} " +
                        "reasons=${s.denialReasons.size} seams=" +
                        s.seamOutcomes.joinToString(",") {
                            "${it.seamId}=${it.crossing}"
                        })
                    s.denialReasons.forEach { println("CENSUS   DENY $it") }
                    diagnose(s.baked)
                    check(
                        s.mode != SeamHostMode.HOST_DRIVEN_FALLBACK ||
                            s.denialReasons.isNotEmpty(),
                    ) { "${spec.name}: fallback without reasons" }
                }
            }
        }
    }

    /** Geometry facts behind the planSeam gates, per internal seam. */
    private fun diagnose(baked: BakedStitch) {
        val map = baked.map
        for (i in 0 until baked.placements.size - 1) {
            val src = baked.placements[i]
            val dst = baked.placements[i + 1]
            val seam = baked.spec.seams.firstOrNull {
                it.physical && it.src == src.origin && it.dst == dst.origin
            }
            println("CENSUS   ${src.origin}->${dst.origin} seam=${seam?.id} " +
                "srcBounds=${src.bounds} dstBounds=${dst.bounds} " +
                "gap=${dst.bounds.x1 - src.bounds.x2}")
            val triggers = seam?.let { baked.seamTriggerLines[it.id] }.orEmpty()
            println("CENSUS     triggers=${triggers.size} $triggers")
            val assemblies = seam?.let {
                baked.seamTriggerAssemblies[it.id]
            }.orEmpty()
            println("CENSUS     assemblies=${assemblies.size} " +
                assemblies.joinToString(" ") {
                    "[${it.lineIndices} kind=${it.kind} " +
                        "special=${it.special} " +
                        "grouping=${it.grouping} " +
                        "front=${it.allFrontSectors} " +
                        "back=${it.allBackSectors}]"
                })
            for (idx in triggers) {
                val line = map.linedefs.getOrNull(idx) ?: continue
                val a = map.vertexes.getOrNull(line.v1)
                val b = map.vertexes.getOrNull(line.v2)
                val segs = map.segs.count { it.linedef == idx }
                println("CENSUS     trigger $idx a=$a b=$b " +
                    "special=${line.special} flags=${line.flags} " +
                    "side0=${line.side0} side1=${line.side1} segs=$segs " +
                    "frontSector=${map.sidedefs.getOrNull(line.side0)?.sector}")
            }
            val entry = dst.entryPoint
            val entrySector = entry?.let { map.sectorIndexAt(it.x, it.y) }
            println("CENSUS     dstEntry=$entry entrySector=$entrySector")
            if (entrySector != null) {
                val west = map.linedefs.withIndex().filter { (_, line) ->
                    line.side1 < 0 &&
                        map.sidedefs.getOrNull(line.side0)?.sector == entrySector &&
                        map.vertexes.getOrNull(line.v1)?.x == dst.bounds.x1 &&
                        map.vertexes.getOrNull(line.v2)?.x == dst.bounds.x1
                }
                println("CENSUS     dst west-edge entry-sector walls=${west.size}")
                for ((idx, line) in west) {
                    val a = map.vertexes[line.v1]; val b = map.vertexes[line.v2]
                    println("CENSUS       wall $idx y=${minOf(a.y, b.y)}..${maxOf(a.y, b.y)}")
                }
                // Any one-sided vertical wall of the entry sector,
                // wherever it sits (is the west edge the problem?).
                val anyVert = map.linedefs.withIndex().filter { (_, line) ->
                    val a = map.vertexes.getOrNull(line.v1)
                    val b = map.vertexes.getOrNull(line.v2)
                    line.side1 < 0 && a != null && b != null && a.x == b.x &&
                        map.sidedefs.getOrNull(line.side0)?.sector == entrySector
                }
                println("CENSUS     dst entry-sector vertical walls anywhere=" +
                    anyVert.map { (idx, line) ->
                        val a = map.vertexes[line.v1]; val b = map.vertexes[line.v2]
                        "$idx@x=${a.x},y=${minOf(a.y, b.y)}..${maxOf(a.y, b.y)}"
                    })
            }
        }
    }
}
