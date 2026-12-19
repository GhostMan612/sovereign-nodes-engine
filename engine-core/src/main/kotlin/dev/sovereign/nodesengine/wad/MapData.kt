package dev.sovereign.nodesengine.wad

/**
 * Clean-room map lump loader (M1-1).
 * Source log: docs/clean-room/SOURCE-LOG.md — record layouts are the
 * documented formats (Unofficial Doom Specs / DoomWiki map lump
 * articles): THINGS 10B, LINEDEFS 14B, SIDEDEFS 30B, VERTEXES 4B,
 * SEGS 12B, SSECTORS 4B, NODES 28B, SECTORS 26B, all little-endian.
 * Typed errors throughout; corrupted input never crashes the loader.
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
    val rightChild: Int, val leftChild: Int, // raw u16; 0x8000 = subsector
) {
    companion object { const val SUBSECTOR_FLAG = 0x8000 }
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
        val ss = subsectors.getOrNull(child and 0x7FFF) ?: return null
        val seg = segs.getOrNull(ss.firstSeg) ?: return null
        return segSector(seg)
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
        for (required in listOf("THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS", "SECTORS")) {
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
        val segRecs = records("SEGS", 12) ?: return bad("SEGS", 12)
        val subRecs = records("SSECTORS", 4) ?: return bad("SSECTORS", 4)
        val nodeRecs = records("NODES", 28) ?: return bad("NODES", 28)
        val sectorRecs = records("SECTORS", 26) ?: return bad("SECTORS", 26)

        val vertexes = vertRecs.map { Vertex(i16(it, 0), i16(it, 2)) }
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
        val segs = segRecs.map {
            Seg(u16(it, 0), u16(it, 2), i16(it, 4), u16(it, 6), u16(it, 8), i16(it, 10))
        }
        val subsectors = subRecs.map { Subsector(u16(it, 0), u16(it, 2)) }
        val nodes = nodeRecs.map {
            Node(
                i16(it, 0), i16(it, 2), i16(it, 4), i16(it, 6),
                BBox(i16(it, 8), i16(it, 10), i16(it, 12), i16(it, 14)),
                BBox(i16(it, 16), i16(it, 18), i16(it, 20), i16(it, 22)),
                u16(it, 24), u16(it, 26),
            )
        }
        val things = thingRecs.map { Thing(i16(it, 0), i16(it, 2), i16(it, 4), u16(it, 6), u16(it, 8)) }

        // Bounds-check cross-references.
        fun oob(lump: String, index: Int, count: Int) =
            MapResult.Err(MapError.IndexOutOfBounds(lump, index, count))
        for (line in linedefs) {
            if (line.v1 >= vertexes.size) return oob("LINEDEFS.v1", line.v1, vertexes.size)
            if (line.v2 >= vertexes.size) return oob("LINEDEFS.v2", line.v2, vertexes.size)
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
                    if ((child and 0x7FFF) >= subsectors.size) {
                        return oob("NODES.subsector", child and 0x7FFF, subsectors.size)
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
