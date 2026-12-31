package dev.sovereign.nodesengine.wad

import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Clean-room map lump loader (M1-1).
 * Source log: docs/clean-room/SOURCE-LOG.md — record layouts are the
 * documented formats (Unofficial Doom Specs / DoomWiki map lump
 * articles): THINGS 10B, LINEDEFS 14B, SIDEDEFS 30B, VERTEXES 4B,
 * SEGS 12B, SSECTORS 4B, NODES 28B, SECTORS 26B, all little-endian.
 * Typed errors throughout; corrupted input never crashes the loader.
 *
 * Extended nodes (R32 lane01): a NODES lump starting with the
 * documented ZDBSP "XNOD" magic (DoomWiki "ZDBSP nodes" format
 * article) carries the whole BSP tree in NODES and leaves SEGS /
 * SSECTORS empty: u32 orgVerts, u32 newVerts, newVerts x (i32,i32)
 * 16.16 fixed-point vertices, u32 subsector count + u32 seg count
 * each, u32 seg count + 11B segs (u32 v1, u32 v2, u16 linedef,
 * u8 side), u32 node count + 32B nodes (vanilla 24B head + u32
 * children, high bit = subsector). "ZNOD" is the same body
 * zlib-compressed after the magic. Seg vertex numbers below
 * orgVerts index VERTEXES; numbers at/above orgVerts index the
 * stored new vertices in order. Seg angle/offset are not stored
 * and are recomputed from geometry at load. In-memory node
 * children use the 32-bit encoding (Node.SUBSECTOR_FLAG = high
 * bit, index in the low 31 bits): XNOD children load as stored
 * and vanilla u16 children (0x8000 flag) are widened on load, so
 * maps past the vanilla 32768-subsector ceiling (Legacy of Rust
 * MAP13 carries 32993) keep a working BSP. The GL variants
 * (XGLN/XGL2/XGL3 and compressed ZGL*) and DeePBSPV4 are not
 * implemented and fail closed with a typed error rather than
 * being misparsed as vanilla records.
 */

data class Thing(
    val x: Int, val y: Int, val angle: Int, val type: Int, val flags: Int,
    /** Render-only sprite state (lane07): frame letter, world z of the
     *  sprite base, full-bright flag, definition sprite prefix override.
     *  Defaults = M1 static frame-A floor-anchored sprite, so authored
     *  maps and golden frames are bit-identical. Set by the simulator
     *  render copy; never read by playsim, saves, or the state hash. */
    val spriteFrame: Char = 'A',
    val spriteZ: Double? = null,
    val fullBright: Boolean = false,
    val spritePrefix: String? = null,
)
data class Vertex(val x: Int, val y: Int)
data class Linedef(
    val v1: Int, val v2: Int, val flags: Int, val special: Int, val tag: Int,
    val side0: Int, val side1: Int, // -1 = none (documented 0xFFFF)
    /** Boom translucent line (260); set by simulator render copy. */
    val translucent: Boolean = false,
) {
    val twoSided: Boolean get() = side1 >= 0
    /** Documented linedef flags (Unofficial Doom Specs). */
    val impassable: Boolean get() = flags and 0x0001 != 0
    val blockMonsters: Boolean get() = flags and 0x0002 != 0
    val upperUnpegged: Boolean get() = flags and 0x0008 != 0
    val lowerUnpegged: Boolean get() = flags and 0x0010 != 0
    val secret: Boolean get() = flags and 0x0020 != 0
    val soundBlock: Boolean get() = flags and 0x0040 != 0
    /** MBF21 flags (M8): block land monsters / block players. */
    val blockLandMonsters: Boolean get() = flags and 4096 != 0
    val blockPlayers: Boolean get() = flags and 8192 != 0
}
data class Sidedef(
    val xOffset: Int, val yOffset: Int,
    val upperTexture: String, val lowerTexture: String, val middleTexture: String,
    val sector: Int,
)
data class Sector(
    val floorHeight: Int, val ceilingHeight: Int,
    val floorFlat: String, val ceilingFlat: String,
    val lightLevel: Int, val special: Int, val tag: Int,
    /** Boom/MBF sky transfer (271/272); set by simulator render copy. */
    val skyTexture: String? = null,
    val skyFlipped: Boolean = false,
    /** Boom transfer floor/ceiling light (213/261); -1 = sector
     *  light. Set by simulator render copy (M8-7). */
    val floorLight: Int = -1,
    val ceilLight: Int = -1,
    /** Floor/ceiling scroll offsets in map units (M8-7). */
    val scrollFloorX: Double = 0.0,
    val scrollFloorY: Double = 0.0,
    val scrollCeilX: Double = 0.0,
    val scrollCeilY: Double = 0.0,
    /** ID24 floor/ceiling transforms (2048-2056, M9): texture offset
     *  in map units + rotation degrees. Set by simulator render copy;
     *  defaults keep golden frames bit-identical. */
    val floorOffsetX: Double = 0.0,
    val floorOffsetY: Double = 0.0,
    val ceilOffsetX: Double = 0.0,
    val ceilOffsetY: Double = 0.0,
    val floorRotationDeg: Double = 0.0,
    val ceilRotationDeg: Double = 0.0,
    /** ID24 sector tint colormap lump name (2075-2081); null = none. */
    val colormapName: String? = null,
) {
    val isSkyCeiling: Boolean get() = ceilingFlat.equals("F_SKY1", ignoreCase = true)
}
data class Seg(
    val v1: Int, val v2: Int, val angle: Int, val linedef: Int,
    val side: Int, val offset: Int,
)
data class Subsector(val segCount: Int, val firstSeg: Int)
data class BBox(val top: Int, val bottom: Int, val left: Int, val right: Int)
data class Node(
    val x: Int, val y: Int, val dx: Int, val dy: Int,
    val rightBox: BBox, val leftBox: BBox,
    val rightChild: Int, val leftChild: Int, // SUBSECTOR_FLAG|index, else node index
) {
    companion object {
        /** High bit set = child is a subsector, low 31 bits index. */
        const val SUBSECTOR_FLAG = Int.MIN_VALUE
        const val SUBSECTOR_MASK = 0x7FFF_FFFF
    }
}
/**
 * BLOCKMAP: 128x128-unit cells over the map; each cell lists linedef
 * indices crossing it (documented format: header, u16 offset table in
 * 16-bit words, per-cell lists terminated by 0xFFFF, first entry a
 * dummy 0). [lists] is empty when the lump is absent/malformed; callers
 * fall back to scanning all linedefs.
 */
data class Blockmap(
    val originX: Int, val originY: Int, val columns: Int, val rows: Int,
    val lists: List<IntArray> = emptyList(),
) {
    fun cellIndex(x: Int, y: Int): Int {
        val cx = (x - originX) shr 7
        val cy = (y - originY) shr 7
        if (cx !in 0 until columns || cy !in 0 until rows) return -1
        return cy * columns + cx
    }
    override fun equals(other: Any?): Boolean =
        other is Blockmap && originX == other.originX && originY == other.originY &&
            columns == other.columns && rows == other.rows && lists.size == other.lists.size
    override fun hashCode(): Int = 31 * (31 * originX + originY) + columns
}

class MapData(
    val name: String,
    val things: List<Thing>,
    val linedefs: List<Linedef>,
    val sidedefs: List<Sidedef>,
    val vertexes: List<Vertex>,
    val segs: List<Seg>,
    val subsectors: List<Subsector>,
    val nodes: List<Node>,
    val sectors: List<Sector>,
    val rejectSize: Int,
    val blockmap: Blockmap?,
    /** REJECT lump bytes (sector-pair visibility bit table, M3-2). */
    val reject: ByteArray = ByteArray(0),
) {
    /** Front sector of a seg (the sector on the seg's side of its linedef). */
    fun frontSector(seg: Seg): Sector? {
        val line = linedefs.getOrNull(seg.linedef) ?: return null
        val sideIndex = if (seg.side == 0) line.side0 else line.side1
        val sidedef = sidedefs.getOrNull(sideIndex) ?: return null
        return sectors.getOrNull(sidedef.sector)
    }
    fun backSector(seg: Seg): Sector? {
        val line = linedefs.getOrNull(seg.linedef) ?: return null
        val sideIndex = if (seg.side == 0) line.side1 else line.side0
        if (sideIndex < 0) return null
        val sidedef = sidedefs.getOrNull(sideIndex) ?: return null
        return sectors.getOrNull(sidedef.sector)
    }
    fun frontSidedef(seg: Seg): Sidedef? {
        val line = linedefs.getOrNull(seg.linedef) ?: return null
        return sidedefs.getOrNull(if (seg.side == 0) line.side0 else line.side1)
    }
    /** Sector containing a point, via BSP descent; null if unresolvable. */
    fun sectorAt(x: Int, y: Int): Sector? = sectorIndexAt(x, y)?.let { sectors.getOrNull(it) }

    /** Index of the sector containing a point, via BSP descent. */
    fun sectorIndexAt(x: Int, y: Int): Int? {
        fun segSector(seg: Seg): Int? {
            val line = linedefs.getOrNull(seg.linedef) ?: return null
            val sideIndex = if (seg.side == 0) line.side0 else line.side1
            return sidedefs.getOrNull(sideIndex)?.sector
        }
        if (nodes.isEmpty()) {
            return subsectors.firstOrNull()?.let { ss ->
                segs.getOrNull(ss.firstSeg)?.let { segSector(it) }
            }
        }
        var child = nodes.size - 1
        var guard = 0
        while (child and Node.SUBSECTOR_FLAG == 0) {
            if (++guard > nodes.size + 1) return null
            val node = nodes.getOrNull(child) ?: return null
            val side = node.dx.toLong() * (y - node.y) - node.dy.toLong() * (x - node.x)
            child = if (side < 0) node.rightChild else node.leftChild
        }
        val ss = subsectors.getOrNull(child and Node.SUBSECTOR_MASK) ?: return null
        val seg = segs.getOrNull(ss.firstSeg) ?: return null
        return segSector(seg)
    }

    /** Every sector a point is in: more than one when it lies exactly on a node line, where [sectorIndexAt] has to pick a side. */
    fun sectorsTouching(x: Int, y: Int): Set<Int> {
        val out = LinkedHashSet<Int>()
        val todo = ArrayDeque<Int>()
        if (nodes.isEmpty()) sectorIndexAt(x, y)?.let { out += it } else todo += nodes.size - 1
        var guard = 0
        while (todo.isNotEmpty() && guard++ <= nodes.size * 2 + 1) {
            val child = todo.removeLast()
            if (child and Node.SUBSECTOR_FLAG != 0) {
                val seg = subsectors.getOrNull(child and Node.SUBSECTOR_MASK)?.let { segs.getOrNull(it.firstSeg) } ?: continue
                val line = linedefs.getOrNull(seg.linedef) ?: continue
                sidedefs.getOrNull(if (seg.side == 0) line.side0 else line.side1)?.let { out += it.sector }
                continue
            }
            val node = nodes.getOrNull(child) ?: continue
            val side = node.dx.toLong() * (y - node.y) - node.dy.toLong() * (x - node.x)
            if (side <= 0) todo += node.rightChild
            if (side >= 0) todo += node.leftChild
        }
        return out
    }

    /** Sector indices adjacent to [sector] across two-sided linedefs. */
    fun neighborSectors(sector: Int): List<Int> {
        val out = LinkedHashSet<Int>()
        for (line in linedefs) {
            if (!line.twoSided) continue
            val a = sidedefs.getOrNull(line.side0)?.sector ?: continue
            val b = sidedefs.getOrNull(line.side1)?.sector ?: continue
            if (a == sector && b != sector) out += b
            if (b == sector && a != sector) out += a
        }
        return out.toList()
    }
}

sealed interface MapError {
    data class MapNotFound(val map: String) : MapError
    data class MissingLump(val map: String, val lump: String) : MapError
    data class BadRecordSize(val lump: String, val size: Int, val recordSize: Int) : MapError
    data class IndexOutOfBounds(val lump: String, val index: Int, val count: Int) : MapError
    data class TooManyRecords(val lump: String, val count: Int, val cap: Int) : MapError
    /** Extended-node lump (XNOD/ZNOD family) malformed or unsupported. */
    data class BadExtendedNodes(val lump: String, val detail: String) : MapError
}

sealed interface MapResult {
    data class Ok(val map: MapData) : MapResult
    data class Err(val error: MapError) : MapResult
}

object MapLoader {
    const val MAX_RECORDS = 200_000
    private val MAP_LUMPS = listOf(
        "THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS",
        "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP",
    )

    fun load(wad: WadFile, mapName: String): MapResult {
        val markerIndex = wad.lumps.indexOfLast {
            it.name.equals(mapName, ignoreCase = true) && WadFile.isMapMarker(it.name)
        }
        if (markerIndex < 0) return MapResult.Err(MapError.MapNotFound(mapName))
        // Map lumps follow the marker until the next marker / non-map lump.
        val group = HashMap<String, ByteArray>()
        for (i in markerIndex + 1 until wad.lumps.size) {
            val lump = wad.lumps[i]
            if (WadFile.isMapMarker(lump.name) || lump.name !in MAP_LUMPS) break
            group[lump.name] = lump.data
        }
        // Extended-node detection: XNOD/ZNOD in NODES carries the
        // whole BSP tree (SEGS/SSECTORS empty or absent). Known but
        // unsupported extended formats fail closed here instead of
        // being misparsed as vanilla records.
        val nodesMagic = magic4(group["NODES"])
        val ssectorsMagic = magic4(group["SSECTORS"])
        if (ssectorsMagic in UNSUPPORTED_EXTENDED_MAGICS) {
            return MapResult.Err(
                MapError.BadExtendedNodes("SSECTORS", "unsupported format $ssectorsMagic")
            )
        }
        if (nodesMagic in UNSUPPORTED_EXTENDED_MAGICS || nodesMagic == "xNd4") {
            return MapResult.Err(
                MapError.BadExtendedNodes("NODES", "unsupported format $nodesMagic")
            )
        }
        val extendedNodes = nodesMagic == "XNOD" || nodesMagic == "ZNOD"
        val requiredLumps = if (extendedNodes) {
            listOf("THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SECTORS")
        } else {
            listOf("THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS", "SECTORS")
        }
        for (required in requiredLumps) {
            if (required !in group) return MapResult.Err(MapError.MissingLump(mapName, required))
        }

        fun records(lump: String, size: Int): List<ByteArray>? {
            val data = group[lump] ?: return emptyList()
            if (data.size % size != 0) return null
            val count = data.size / size
            if (count > MAX_RECORDS) return null
            return (0 until count).map { data.copyOfRange(it * size, it * size + size) }
        }
        fun bad(lump: String, size: Int): MapResult {
            val data = group[lump]
            return if (data != null && data.size / size > MAX_RECORDS && data.size % size == 0) {
                MapResult.Err(MapError.TooManyRecords(lump, data.size / size, MAX_RECORDS))
            } else {
                MapResult.Err(MapError.BadRecordSize(lump, data?.size ?: -1, size))
            }
        }

        val thingRecs = records("THINGS", 10) ?: return bad("THINGS", 10)
        val lineRecs = records("LINEDEFS", 14) ?: return bad("LINEDEFS", 14)
        val sideRecs = records("SIDEDEFS", 30) ?: return bad("SIDEDEFS", 30)
        val vertRecs = records("VERTEXES", 4) ?: return bad("VERTEXES", 4)
        val sectorRecs = records("SECTORS", 26) ?: return bad("SECTORS", 26)

        var vertexes = vertRecs.map { Vertex(i16(it, 0), i16(it, 2)) }
        // Linedef vertices index the authored VERTEXES lump even
        // when extended nodes append BSP vertices after it.
        val authoredVertexCount = vertexes.size
        val sectors = sectorRecs.map {
            Sector(i16(it, 0), i16(it, 2), name8(it, 4), name8(it, 12), i16(it, 20), i16(it, 22), i16(it, 24))
        }
        val sidedefs = sideRecs.map {
            Sidedef(i16(it, 0), i16(it, 2), name8(it, 4), name8(it, 12), name8(it, 20), i16(it, 28))
        }
        val linedefs = lineRecs.map {
            Linedef(
                u16(it, 0), u16(it, 2), u16(it, 4), u16(it, 6), u16(it, 8),
                sideIndex(u16(it, 10)), sideIndex(u16(it, 12)),
            )
        }
        val segs: List<Seg>
        val subsectors: List<Subsector>
        val nodes: List<Node>
        if (extendedNodes) {
            // SEGS/SSECTORS content is ignored: the extended lump
            // is authoritative for the whole BSP tree.
            when (val parsed = parseExtendedNodes(
                group.getValue("NODES"), compressed = nodesMagic == "ZNOD",
                vertexes = vertexes, linedefs = linedefs,
            )) {
                is ExtendedResult.Err -> return MapResult.Err(parsed.error)
                is ExtendedResult.Ok -> {
                    vertexes = parsed.vertexes
                    segs = parsed.segs
                    subsectors = parsed.subsectors
                    nodes = parsed.nodes
                }
            }
        } else {
            val segRecs = records("SEGS", 12) ?: return bad("SEGS", 12)
            val subRecs = records("SSECTORS", 4) ?: return bad("SSECTORS", 4)
            val nodeRecs = records("NODES", 28) ?: return bad("NODES", 28)
            segs = segRecs.map {
                Seg(u16(it, 0), u16(it, 2), i16(it, 4), u16(it, 6), u16(it, 8), i16(it, 10))
            }
            subsectors = subRecs.map { Subsector(u16(it, 0), u16(it, 2)) }
            nodes = nodeRecs.map {
                Node(
                    i16(it, 0), i16(it, 2), i16(it, 4), i16(it, 6),
                    BBox(i16(it, 8), i16(it, 10), i16(it, 12), i16(it, 14)),
                    BBox(i16(it, 16), i16(it, 18), i16(it, 20), i16(it, 22)),
                    vanillaChild(u16(it, 24)), vanillaChild(u16(it, 26)),
                )
            }
        }
        val things = thingRecs.map { Thing(i16(it, 0), i16(it, 2), i16(it, 4), u16(it, 6), u16(it, 8)) }

        // Bounds-check cross-references.
        fun oob(lump: String, index: Int, count: Int) =
            MapResult.Err(MapError.IndexOutOfBounds(lump, index, count))
        for (line in linedefs) {
            if (line.v1 >= authoredVertexCount) return oob("LINEDEFS.v1", line.v1, authoredVertexCount)
            if (line.v2 >= authoredVertexCount) return oob("LINEDEFS.v2", line.v2, authoredVertexCount)
            if (line.side0 >= sidedefs.size) return oob("LINEDEFS.side0", line.side0, sidedefs.size)
            if (line.side1 >= sidedefs.size) return oob("LINEDEFS.side1", line.side1, sidedefs.size)
        }
        for (side in sidedefs) {
            if (side.sector !in sectors.indices) return oob("SIDEDEFS.sector", side.sector, sectors.size)
        }
        for (seg in segs) {
            if (seg.v1 >= vertexes.size) return oob("SEGS.v1", seg.v1, vertexes.size)
            if (seg.v2 >= vertexes.size) return oob("SEGS.v2", seg.v2, vertexes.size)
            if (seg.linedef >= linedefs.size) return oob("SEGS.linedef", seg.linedef, linedefs.size)
            if (seg.side > 1) return oob("SEGS.side", seg.side, 2)
        }
        for (ss in subsectors) {
            if (ss.firstSeg + ss.segCount > segs.size) {
                return oob("SSECTORS.segs", ss.firstSeg + ss.segCount, segs.size)
            }
        }
        for (node in nodes) {
            for (child in listOf(node.rightChild, node.leftChild)) {
                if (child and Node.SUBSECTOR_FLAG != 0) {
                    if ((child and Node.SUBSECTOR_MASK) >= subsectors.size) {
                        return oob(
                            "NODES.subsector", child and Node.SUBSECTOR_MASK,
                            subsectors.size,
                        )
                    }
                } else if (child >= nodes.size) {
                    return oob("NODES.child", child, nodes.size)
                }
            }
        }

        val blockmap = group["BLOCKMAP"]?.takeIf { it.size >= 8 }?.let { data ->
            val cols = u16(data, 4); val rows = u16(data, 6)
            val cells = cols.toLong() * rows.toLong()
            val lists = if (cells in 1..MAX_RECORDS && data.size >= 8 + cells * 2) {
                (0 until cells.toInt()).map { cell ->
                    val wordOffset = u16(data, 8 + cell * 2)
                    val start = wordOffset * 2
                    val entries = mutableListOf<Int>()
                    var p = start
                    var guard = 0
                    while (p + 2 <= data.size && guard++ <= linedefs.size + 1) {
                        val v = u16(data, p); p += 2
                        if (v == 0xFFFF) break
                        if (entries.isNotEmpty() || v != 0) entries += v // skip dummy 0
                        else entries += -1 // mark dummy consumed
                    }
                    entries.filter { it in linedefs.indices }.toIntArray()
                }
            } else emptyList()
            Blockmap(i16(data, 0), i16(data, 2), cols, rows, lists)
        }
        return MapResult.Ok(
            MapData(
                mapName.uppercase(), things, linedefs, sidedefs, vertexes, segs,
                subsectors, nodes, sectors, group["REJECT"]?.size ?: 0, blockmap,
                group["REJECT"] ?: ByteArray(0),
            )
        )
    }

    private val UNSUPPORTED_EXTENDED_MAGICS = setOf(
        "XGLN", "XGL2", "XGL3", "ZGLN", "ZGL2", "ZGL3",
    )

    private fun magic4(data: ByteArray?): String? =
        if (data == null || data.size < 4) null
        else String(data, 0, 4, Charsets.US_ASCII)

    private sealed interface ExtendedResult {
        data class Ok(
            val vertexes: List<Vertex>,
            val segs: List<Seg>,
            val subsectors: List<Subsector>,
            val nodes: List<Node>,
        ) : ExtendedResult
        data class Err(val error: MapError) : ExtendedResult
    }

    private class ExtendedFail(val error: MapError) : Exception()

    private fun extendedFail(detail: String): Nothing =
        throw ExtendedFail(MapError.BadExtendedNodes("NODES", detail))

    /**
     * Parse an XNOD body (or zlib-compressed ZNOD body) per the
     * documented layout in the file header. Fail-closed on every
     * count, index, truncation, and trailing byte. New vertices
     * are appended after the VERTEXES lump entries (seg vertex
     * numbers at/above orgVerts remap onto them), so linedef
     * vertex indices keep indexing VERTEXES exactly as authored.
     */
    private fun parseExtendedNodes(
        lump: ByteArray,
        compressed: Boolean,
        vertexes: List<Vertex>,
        linedefs: List<Linedef>,
    ): ExtendedResult {
        return try {
            val body = if (compressed) inflateExtendedBody(lump) else lump
            val cursor = ExtendedCursor(body)
            cursor.skip(4) // magic, already matched by caller
            val orgVerts = cursor.count("orgVerts")
            if (orgVerts > vertexes.size) {
                extendedFail("orgVerts $orgVerts exceeds VERTEXES ${vertexes.size}")
            }
            val newVerts = cursor.count("newVerts")
            val allVertexes = ArrayList<Vertex>(vertexes.size + newVerts)
            allVertexes += vertexes
            repeat(newVerts) {
                val fx = cursor.i32("new vertex x")
                val fy = cursor.i32("new vertex y")
                // 16.16 fixed point -> map units, round half up.
                allVertexes += Vertex(
                    ((fx.toLong() + 0x8000) shr 16).toInt(),
                    ((fy.toLong() + 0x8000) shr 16).toInt(),
                )
            }
            fun segVertex(raw: Long, label: String): Int {
                if (raw >= orgVerts.toLong() + newVerts) {
                    throw ExtendedFail(
                        MapError.IndexOutOfBounds(label, raw.toInt(), orgVerts + newVerts)
                    )
                }
                return if (raw < orgVerts) raw.toInt()
                else vertexes.size + (raw - orgVerts).toInt()
            }

            val subsectorCount = cursor.count("subsectors")
            val subsectors = ArrayList<Subsector>(subsectorCount)
            var firstSeg = 0L
            repeat(subsectorCount) {
                val segCount = cursor.u32("subsector seg count")
                if (segCount > MAX_RECORDS) {
                    throw ExtendedFail(
                        MapError.TooManyRecords("NODES.subsectorSegs", segCount.toInt(), MAX_RECORDS)
                    )
                }
                subsectors += Subsector(segCount.toInt(), firstSeg.toInt())
                firstSeg += segCount
            }

            val segTotal = cursor.count("segs")
            if (firstSeg != segTotal.toLong()) {
                extendedFail("subsector seg counts sum $firstSeg != segs $segTotal")
            }
            val segs = ArrayList<Seg>(segTotal)
            repeat(segTotal) {
                val v1 = segVertex(cursor.u32("seg v1"), "SEGS.v1")
                val v2 = segVertex(cursor.u32("seg v2"), "SEGS.v2")
                val linedefIndex = cursor.u16("seg linedef")
                val side = cursor.u8("seg side")
                if (linedefIndex >= linedefs.size) {
                    throw ExtendedFail(
                        MapError.IndexOutOfBounds("SEGS.linedef", linedefIndex, linedefs.size)
                    )
                }
                if (side > 1) {
                    throw ExtendedFail(MapError.IndexOutOfBounds("SEGS.side", side, 2))
                }
                segs += Seg(
                    v1, v2,
                    segAngle(allVertexes[v1], allVertexes[v2]),
                    linedefIndex, side,
                    segOffset(allVertexes, linedefs[linedefIndex], side, allVertexes[v1]),
                )
            }

            val nodeCount = cursor.count("nodes")
            fun child(raw: Long): Int {
                return if (raw and 0x8000_0000L != 0L) {
                    val index = raw and 0x7FFF_FFFFL
                    if (index >= subsectorCount) {
                        throw ExtendedFail(
                            MapError.IndexOutOfBounds(
                                "NODES.subsector", index.toInt(), subsectorCount
                            )
                        )
                    }
                    raw.toInt() // stored 32-bit child, already in-memory form
                } else {
                    if (raw >= nodeCount) {
                        throw ExtendedFail(
                            MapError.IndexOutOfBounds("NODES.child", raw.toInt(), nodeCount)
                        )
                    }
                    raw.toInt()
                }
            }
            val nodes = ArrayList<Node>(nodeCount)
            repeat(nodeCount) {
                val x = cursor.i16("node x"); val y = cursor.i16("node y")
                val dx = cursor.i16("node dx"); val dy = cursor.i16("node dy")
                val rightBox = BBox(
                    cursor.i16("node bbox"), cursor.i16("node bbox"),
                    cursor.i16("node bbox"), cursor.i16("node bbox"),
                )
                val leftBox = BBox(
                    cursor.i16("node bbox"), cursor.i16("node bbox"),
                    cursor.i16("node bbox"), cursor.i16("node bbox"),
                )
                val rightChild = child(cursor.u32("node right child"))
                val leftChild = child(cursor.u32("node left child"))
                nodes += Node(x, y, dx, dy, rightBox, leftBox, rightChild, leftChild)
            }
            if (cursor.remaining() != 0) {
                extendedFail("trailing ${cursor.remaining()} bytes after nodes")
            }
            ExtendedResult.Ok(allVertexes, segs, subsectors, nodes)
        } catch (fail: ExtendedFail) {
            ExtendedResult.Err(fail.error)
        }
    }

    /** Largest body the per-section record caps can describe. */
    private const val MAX_EXTENDED_BODY = 16 + MAX_RECORDS * (8 + 4 + 11 + 32)

    private fun inflateExtendedBody(lump: ByteArray): ByteArray {
        val inflater = Inflater()
        try {
            inflater.setInput(lump, 4, lump.size - 4)
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val read = try {
                    inflater.inflate(buffer)
                } catch (e: DataFormatException) {
                    extendedFail("ZNOD zlib stream corrupt: ${e.message}")
                }
                if (read == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        extendedFail("ZNOD zlib stream truncated")
                    }
                } else {
                    out.write(buffer, 0, read)
                    if (out.size() > MAX_EXTENDED_BODY) {
                        extendedFail("ZNOD body exceeds $MAX_EXTENDED_BODY bytes")
                    }
                }
            }
            if (inflater.remaining != 0) {
                extendedFail("ZNOD trailing ${inflater.remaining} bytes after zlib stream")
            }
            // Re-attach the magic so the body parser sees one layout.
            return lump.copyOfRange(0, 4) + out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /** Binary angle (0 = east, 0x4000 = north) of a seg direction. */
    private fun segAngle(from: Vertex, to: Vertex): Int {
        val dx = (to.x - from.x).toDouble()
        val dy = (to.y - from.y).toDouble()
        if (dx == 0.0 && dy == 0.0) return 0
        var angle = (atan2(dy, dx) * 32768.0 / Math.PI).roundToInt() and 0xFFFF
        if (angle >= 0x8000) angle -= 0x10000
        return angle
    }

    /**
     * Distance from the linedef vertex the seg starts from (v1 for
     * side 0, v2 for side 1) to the seg's first vertex, projected
     * onto the linedef direction: the vanilla SEGS offset field.
     */
    private fun segOffset(
        vertexes: List<Vertex>,
        line: Linedef,
        side: Int,
        segStart: Vertex,
    ): Int {
        val start = vertexes.getOrNull(if (side == 0) line.v1 else line.v2) ?: return 0
        val end = vertexes.getOrNull(if (side == 0) line.v2 else line.v1) ?: return 0
        val dx = (end.x - start.x).toDouble()
        val dy = (end.y - start.y).toDouble()
        val length = hypot(dx, dy)
        if (length == 0.0) return 0
        val along = ((segStart.x - start.x) * dx + (segStart.y - start.y) * dy) / length
        return along.roundToInt()
    }

    private class ExtendedCursor(private val data: ByteArray) {
        private var pos = 0
        fun remaining(): Int = data.size - pos
        fun skip(bytes: Int) {
            if (remaining() < bytes) extendedFail("truncated at $pos")
            pos += bytes
        }
        private fun take(bytes: Int, what: String): Int {
            if (remaining() < bytes) extendedFail("truncated reading $what at $pos")
            val at = pos
            pos += bytes
            return at
        }
        fun u8(what: String): Int = data[take(1, what)].toInt() and 0xFF
        fun u16(what: String): Int {
            val at = take(2, what)
            return (data[at].toInt() and 0xFF) or ((data[at + 1].toInt() and 0xFF) shl 8)
        }
        fun i16(what: String): Int {
            val v = u16(what)
            return if (v >= 0x8000) v - 0x10000 else v
        }
        fun u32(what: String): Long {
            val at = take(4, what)
            return (data[at].toLong() and 0xFF) or
                ((data[at + 1].toLong() and 0xFF) shl 8) or
                ((data[at + 2].toLong() and 0xFF) shl 16) or
                ((data[at + 3].toLong() and 0xFF) shl 24)
        }
        fun i32(what: String): Int = u32(what).toInt()
        /** Section count, capped like every other record lump. */
        fun count(what: String): Int {
            val value = u32("$what count")
            if (value > MAX_RECORDS) {
                throw ExtendedFail(
                    MapError.TooManyRecords(
                        "NODES.$what", value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                        MAX_RECORDS,
                    )
                )
            }
            return value.toInt()
        }
    }

    /** Vanilla u16 node child (0x8000 = subsector) widened to 32-bit. */
    private fun vanillaChild(raw: Int): Int =
        if (raw and 0x8000 != 0) Node.SUBSECTOR_FLAG or (raw and 0x7FFF) else raw

    private fun sideIndex(v: Int) = if (v == 0xFFFF) -1 else v
    private fun i16(b: ByteArray, o: Int): Int {
        val v = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
        return if (v >= 0x8000) v - 0x10000 else v
    }
    private fun u16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun name8(b: ByteArray, o: Int): String {
        var end = o
        while (end < o + 8 && b[end] != 0.toByte()) end++
        return String(b, o, end - o, Charsets.US_ASCII).uppercase()
    }
}
