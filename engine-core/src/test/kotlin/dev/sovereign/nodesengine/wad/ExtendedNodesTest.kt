package dev.sovereign.nodesengine.wad

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import kotlin.random.Random

/**
 * R32 lane01: clean-room XNOD/ZNOD extended-node loading.
 * All fixtures are synthetic bytes authored here; no commercial
 * map data. Geometry: two rooms split by a divider at x=128
 * (west sector floor 0, east sector floor 32), divider segs split
 * at BSP-generated vertices stored only in the extended lump.
 */
class ExtendedNodesTest {

    // ---- little-endian fixture writers ----
    private class Le {
        val out = ByteArrayOutputStream()
        fun u8(v: Int) = apply { out.write(v and 0xFF) }
        fun u16(v: Int) = apply { u8(v); u8(v shr 8) }
        fun i16(v: Int) = u16(v)
        fun u32(v: Long) = apply { u16(v.toInt()); u16((v shr 16).toInt()) }
        fun i32(v: Int) = u32(v.toLong())
        fun name8(s: String) = apply {
            val bytes = ByteArray(8)
            s.toByteArray(Charsets.US_ASCII).copyInto(bytes)
            out.write(bytes)
        }
        fun raw(b: ByteArray) = apply { out.write(b) }
        fun bytes(): ByteArray = out.toByteArray()
    }

    private fun things(): ByteArray = Le().i16(0).i16(0).i16(0).u16(1).u16(7).bytes()

    private fun vertexes(extra: List<Pair<Int, Int>> = emptyList()): ByteArray {
        val le = Le()
        val verts = listOf(
            -128 to 128, 128 to 128, 384 to 128,
            384 to -128, 128 to -128, -128 to -128,
        ) + extra
        for ((x, y) in verts) le.i16(x).i16(y)
        return le.bytes()
    }

    private fun linedefs(): ByteArray {
        // v1, v2, side0, side1 (-1 = none); divider is line 0.
        val lines = listOf(
            intArrayOf(4, 1, 0, 1),
            intArrayOf(5, 0, 2, -1),
            intArrayOf(0, 1, 3, -1),
            intArrayOf(4, 5, 4, -1),
            intArrayOf(1, 2, 5, -1),
            intArrayOf(2, 3, 6, -1),
            intArrayOf(3, 4, 7, -1),
        )
        val le = Le()
        for (line in lines) {
            le.u16(line[0]).u16(line[1]).u16(0).u16(0).u16(0)
                .u16(line[2]).u16(if (line[3] < 0) 0xFFFF else line[3])
        }
        return le.bytes()
    }

    private fun sidedefs(): ByteArray {
        val le = Le()
        for (sector in listOf(1, 0, 0, 0, 0, 1, 1, 1)) {
            le.i16(0).i16(0).name8("-").name8("-").name8("WALLTEX").i16(sector)
        }
        return le.bytes()
    }

    private fun sectors(): ByteArray {
        val le = Le()
        le.i16(0).i16(128).name8("FLOOR0").name8("CEIL0").i16(160).i16(0).i16(0)
        le.i16(32).i16(128).name8("FLOOR1").name8("CEIL1").i16(160).i16(0).i16(0)
        return le.bytes()
    }

    /**
     * XNOD body for the two-room map. New vertices: (128, 0.25)
     * and (127.5, -64) in 16.16 fixed point, exercising rounding.
     * Seg vertex numbers 6 and 7 are orgVerts(6) + new index.
     */
    private fun xnodBody(
        orgVerts: Long = 6,
        newVerts: List<Pair<Int, Int>> = listOf(
            (128 shl 16) to 16384,
            (127 shl 16) + 32768 to (-64 shl 16),
        ),
        subsectorSegCounts: List<Long> = listOf(5, 5),
        segs: List<LongArray> = listOf(
            // west subsector: divider side 1 split at new vertex 6
            longArrayOf(1, 6, 0, 1),
            longArrayOf(6, 4, 0, 1),
            longArrayOf(5, 0, 1, 0),
            longArrayOf(0, 1, 2, 0),
            longArrayOf(4, 5, 3, 0),
            // east subsector: divider side 0 split at new vertex 7
            longArrayOf(4, 7, 0, 0),
            longArrayOf(7, 1, 0, 0),
            longArrayOf(1, 2, 4, 0),
            longArrayOf(2, 3, 5, 0),
            longArrayOf(3, 4, 6, 0),
        ),
        segTotal: Long = segs.size.toLong(),
        nodes: List<LongArray> = listOf(
            // x, y, dx, dy, rightBox(4), leftBox(4), rightChild, leftChild
            longArrayOf(
                128, -128, 0, 256,
                128, -128, 128, 384,
                128, -128, -128, 128,
                0x8000_0001L, 0x8000_0000L,
            ),
        ),
        nodeTotal: Long = nodes.size.toLong(),
        trailing: ByteArray = ByteArray(0),
    ): ByteArray {
        val le = Le().raw("XNOD".toByteArray(Charsets.US_ASCII))
        le.u32(orgVerts).u32(newVerts.size.toLong())
        for ((x, y) in newVerts) le.i32(x).i32(y)
        le.u32(subsectorSegCounts.size.toLong())
        for (count in subsectorSegCounts) le.u32(count)
        le.u32(segTotal)
        for (seg in segs) le.u32(seg[0]).u32(seg[1]).u16(seg[2].toInt()).u8(seg[3].toInt())
        le.u32(nodeTotal)
        for (node in nodes) {
            for (i in 0 until 12) le.i16(node[i].toInt())
            le.u32(node[12]).u32(node[13])
        }
        return le.raw(trailing).bytes()
    }

    private fun znodLump(body: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(body, 4, body.size - 4)
        deflater.finish()
        val compressed = ByteArray(body.size + 64)
        val size = deflater.deflate(compressed)
        deflater.end()
        return "ZNOD".toByteArray(Charsets.US_ASCII) + compressed.copyOf(size)
    }

    private fun mapWad(
        nodes: ByteArray,
        segsLump: ByteArray? = ByteArray(0),
        ssectorsLump: ByteArray? = ByteArray(0),
        vertexesLump: ByteArray = vertexes(),
    ): ByteArray {
        val lumps = mutableListOf(
            "MAP13" to ByteArray(0),
            "THINGS" to things(),
            "LINEDEFS" to linedefs(),
            "SIDEDEFS" to sidedefs(),
            "VERTEXES" to vertexesLump,
        )
        if (segsLump != null) lumps += "SEGS" to segsLump
        if (ssectorsLump != null) lumps += "SSECTORS" to ssectorsLump
        lumps += "NODES" to nodes
        lumps += "SECTORS" to sectors()
        lumps += "REJECT" to ByteArray(0)
        lumps += "BLOCKMAP" to ByteArray(0)
        return SyntheticWad.build(lumps = lumps)
    }

    private fun load(bytes: ByteArray): MapResult =
        MapLoader.load((WadParser.parse(bytes) as WadResult.Ok).wad, "MAP13")

    private fun okMap(bytes: ByteArray): MapData = (load(bytes) as MapResult.Ok).map

    private fun err(bytes: ByteArray): MapError = (load(bytes) as MapResult.Err).error

    @Test
    fun `xnod map loads with normalized bsp`() {
        val map = okMap(mapWad(xnodBody()))
        assertEquals(8, map.vertexes.size)
        assertEquals(Vertex(128, 0), map.vertexes[6]) // 0.25 rounds to 0
        assertEquals(Vertex(128, -64), map.vertexes[7]) // 127.5 rounds up
        assertEquals(10, map.segs.size)
        assertEquals(listOf(Subsector(5, 0), Subsector(5, 5)), map.subsectors)
        assertEquals(1, map.nodes.size)
        assertEquals(Node.SUBSECTOR_FLAG or 1, map.nodes[0].rightChild)
        assertEquals(Node.SUBSECTOR_FLAG, map.nodes[0].leftChild)
        assertEquals(0, map.sectorAt(0, 0)?.floorHeight)
        assertEquals(32, map.sectorAt(256, 0)?.floorHeight)
        // Recomputed seg angle/offset: divider west seg heads south
        // from the linedef's v2; second half starts 128 units along.
        assertEquals(-0x4000, map.segs[0].angle)
        assertEquals(0, map.segs[0].offset)
        assertEquals(128, map.segs[1].offset)
        assertEquals(64, map.segs[6].offset)
        assertEquals(0, map.frontSector(map.segs[0])?.floorHeight)
        assertEquals(32, map.frontSector(map.segs[5])?.floorHeight)
    }

    @Test
    fun `znod compressed body loads identically`() {
        val map = okMap(mapWad(znodLump(xnodBody())))
        assertEquals(10, map.segs.size)
        assertEquals(32, map.sectorAt(256, 0)?.floorHeight)
    }

    @Test
    fun `segs and ssectors may be absent or stale`() {
        assertEquals(10, okMap(mapWad(xnodBody(), segsLump = null, ssectorsLump = null)).segs.size)
        val stale = okMap(mapWad(xnodBody(), segsLump = ByteArray(37), ssectorsLump = ByteArray(9)))
        assertEquals(10, stale.segs.size)
    }

    @Test
    fun `orgVerts below vertexes size appends new vertices after lump`() {
        val map = okMap(mapWad(xnodBody(), vertexesLump = vertexes(listOf(999 to 999))))
        assertEquals(9, map.vertexes.size)
        assertEquals(Vertex(999, 999), map.vertexes[6]) // authored entry untouched
        assertEquals(Vertex(128, 0), map.vertexes[7]) // seg vertex 6 remapped here
        assertEquals(7, map.segs[0].v2)
        assertEquals(32, map.sectorAt(256, 0)?.floorHeight)
    }

    @Test
    fun `malformed xnod bodies are typed errors`() {
        val body = xnodBody()
        assertTrue(err(mapWad(body.copyOf(body.size - 1))) is MapError.BadExtendedNodes)
        assertTrue(err(mapWad(xnodBody(trailing = byteArrayOf(0)))) is MapError.BadExtendedNodes)
        assertTrue(
            err(mapWad(xnodBody(subsectorSegCounts = listOf(5, 4))))
                is MapError.BadExtendedNodes
        )
        assertTrue(err(mapWad(xnodBody(orgVerts = 7))) is MapError.BadExtendedNodes)
        // Unsupported extended formats fail closed, never misparsed.
        assertTrue(
            err(mapWad(body, ssectorsLump = "XGL3".toByteArray(Charsets.US_ASCII) + ByteArray(64)))
                is MapError.BadExtendedNodes
        )
        val xgln = "XGLN".toByteArray(Charsets.US_ASCII) + body.copyOfRange(4, body.size)
        assertTrue(err(mapWad(xgln)) is MapError.BadExtendedNodes)
        val deep = "xNd4".toByteArray(Charsets.US_ASCII) + ByteArray(64)
        assertTrue(err(mapWad(deep)) is MapError.BadExtendedNodes)
    }

    @Test
    fun `xnod index violations are typed errors`() {
        fun segError(seg: LongArray): MapError {
            val segs = listOf(seg) + List(9) { longArrayOf(5, 0, 1, 0) }
            return err(mapWad(xnodBody(segs = segs)))
        }
        assertEquals(
            MapError.IndexOutOfBounds("SEGS.v1", 99, 8),
            segError(longArrayOf(99, 0, 1, 0)),
        )
        assertEquals(
            MapError.IndexOutOfBounds("SEGS.linedef", 99, 7),
            segError(longArrayOf(5, 0, 99, 0)),
        )
        assertEquals(
            MapError.IndexOutOfBounds("SEGS.side", 2, 2),
            segError(longArrayOf(5, 0, 1, 2)),
        )
        fun childError(right: Long): MapError {
            val node = longArrayOf(
                128, -128, 0, 256, 128, -128, 128, 384, 128, -128, -128, 128,
                right, 0x8000_0000L,
            )
            return err(mapWad(xnodBody(nodes = listOf(node))))
        }
        assertEquals(
            MapError.IndexOutOfBounds("NODES.subsector", 5, 2),
            childError(0x8000_0005L),
        )
        assertEquals(
            MapError.IndexOutOfBounds("NODES.child", 7, 1),
            childError(7),
        )
    }

    @Test
    fun `xnod counts are capped but past vanilla subsector ceiling loads`() {
        // Header alone claiming too many new vertices.
        val huge = Le().raw("XNOD".toByteArray(Charsets.US_ASCII))
            .u32(6).u32(MapLoader.MAX_RECORDS + 1L).bytes()
        assertTrue(err(mapWad(huge)) is MapError.TooManyRecords)
        // Past the vanilla 32768-subsector ceiling (the Legacy of
        // Rust MAP13 shape): 40000 subsectors, root children at
        // both ends of the range, 32-bit child encoding intact.
        val manySubs = xnodBody(
            newVerts = emptyList(),
            subsectorSegCounts = List(40_000) { 0L },
            segs = emptyList(),
            nodes = listOf(
                longArrayOf(
                    128, -128, 0, 256, 128, -128, 128, 384, 128, -128, -128, 128,
                    0x8000_0000L + 39_999, 0x8000_0000L,
                )
            ),
        )
        val map = okMap(mapWad(manySubs))
        assertEquals(40_000, map.subsectors.size)
        assertEquals(Node.SUBSECTOR_FLAG or 39_999, map.nodes[0].rightChild)
        assertEquals(Node.SUBSECTOR_FLAG, map.nodes[0].leftChild)
    }

    @Test
    fun `znod corrupt or trailing stream is typed error`() {
        val corrupt = "ZNOD".toByteArray(Charsets.US_ASCII) + ByteArray(32) { 0x55 }
        assertTrue(err(mapWad(corrupt)) is MapError.BadExtendedNodes)
        val trailing = znodLump(xnodBody()) + byteArrayOf(1, 2, 3)
        assertTrue(err(mapWad(trailing)) is MapError.BadExtendedNodes)
    }

    @Test
    fun `xnod map mutation fuzz never throws`() {
        val base = mapWad(xnodBody())
        val random = Random(32)
        repeat(2000) {
            val mutated = base.copyOf()
            repeat(random.nextInt(1, 16)) {
                mutated[random.nextInt(mutated.size)] = random.nextInt(256).toByte()
            }
            val parsed = WadParser.parse(mutated)
            if (parsed is WadResult.Ok) MapLoader.load(parsed.wad, "MAP13")
        }
    }
}
