package dev.sovereign.nodesengine.wad

/**
 * Clean-room map lump loader (M1-1).
 * Source log: docs/clean-room/SOURCE-LOG.md — record layouts are the
 * documented formats (Unofficial Doom Specs / DoomWiki map lump
 * articles): THINGS 10B, LINEDEFS 14B, SIDEDEFS 30B, VERTEXES 4B,
 * SEGS 12B, SSECTORS 4B, NODES 28B, SECTORS 26B, all little-endian.
 * Typed errors throughout; corrupted input never crashes the loader.
 */

data class Thing(val x: Int, val y: Int, val angle: Int, val type: Int, val flags: Int)
data class Vertex(val x: Int, val y: Int)
data class Linedef(
    val v1: Int, val v2: Int, val flags: Int, val special: Int, val tag: Int,
    val side0: Int, val side1: Int, // -1 = none (documented 0xFFFF)
) {
    val twoSided: Boolean get() = side1 >= 0
    val upperUnpegged: Boolean get() = flags and 0x0008 != 0
    val lowerUnpegged: Boolean get() = flags and 0x0010 != 0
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
data class Blockmap(val originX: Int, val originY: Int, val columns: Int, val rows: Int)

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
    fun sectorAt(x: Int, y: Int): Sector? {
        if (nodes.isEmpty()) {
            return subsectors.firstOrNull()?.let { ss ->
                segs.getOrNull(ss.firstSeg)?.let { frontSector(it) }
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
        return frontSector(seg)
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

        val blockmap = group["BLOCKMAP"]?.takeIf { it.size >= 8 }?.let {
            Blockmap(i16(it, 0), i16(it, 2), u16(it, 4), u16(it, 6))
        }
        return MapResult.Ok(
            MapData(
                mapName.uppercase(), things, linedefs, sidedefs, vertexes, segs,
                subsectors, nodes, sectors, group["REJECT"]?.size ?: 0, blockmap,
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
