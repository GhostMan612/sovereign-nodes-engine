package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.wad.SyntheticWad
import java.io.ByteArrayOutputStream

/**
 * Authors synthetic map+graphics WADs in test code. No commercial or
 * Freedoom data in fixtures, ever. Geometry is hand-designed:
 *  - room: 256x256, camera at origin looking east (+x).
 *  - corridor: long hall looking east.
 *  - step: west room (floor 0) -> divider -> east room (floor 32,
 *    sky ceiling, masked mid-texture, an Imp thing standing east).
 */
object SyntheticMapWad {
    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }
    private fun le32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
    }
    private fun name8(out: ByteArrayOutputStream, name: String) {
        val b = ByteArray(8)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        out.write(b)
    }
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }

    /** Picture format: one post per column, optional transparent gaps. */
    fun picture(width: Int, height: Int, left: Int, top: Int, pixel: (Int, Int) -> Int?): ByteArray {
        val columns = (0 until width).map { x ->
            val out = ByteArrayOutputStream()
            var y = 0
            while (y < height) {
                if (pixel(x, y) == null) { y++; continue }
                val start = y
                val run = mutableListOf<Int>()
                while (y < height && pixel(x, y) != null && run.size < 254) {
                    run += pixel(x, y)!!; y++
                }
                out.write(start); out.write(run.size); out.write(0)
                run.forEach { out.write(it) }
                out.write(0)
            }
            out.write(0xFF)
            out.toByteArray()
        }
        return lump {
            le16(this, width); le16(this, height); le16(this, left); le16(this, top)
            var offset = 8 + width * 4
            for (col in columns) { le32(this, offset); offset += col.size }
            columns.forEach { write(it) }
        }
    }

    private fun graphicsLumps(): List<Pair<String, ByteArray>> {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val colormap = ByteArray(34 * 256) { (it % 256).toByte() }
        val pnames = lump {
            le32(this, 3); name8(this, "WALLP"); name8(this, "MASKP"); name8(this, "SKYP")
        }
        fun texture(name: String, w: Int, h: Int, patch: Int) = lump {
            name8(this, name); le32(this, 0); le16(this, w); le16(this, h)
            le32(this, 0); le16(this, 1)
            le16(this, 0); le16(this, 0); le16(this, patch); le16(this, 0); le16(this, 0)
        }
        val textures = listOf(
            texture("WALLTEX", 64, 64, 0),
            texture("MASKTEX", 64, 64, 1),
            texture("SKY1", 256, 128, 2),
        )
        val texture1 = lump {
            le32(this, textures.size)
            var offset = 4 + textures.size * 4
            for (t in textures) { le32(this, offset); offset += t.size }
            textures.forEach { write(it) }
        }
        fun flat(value: (Int, Int) -> Int) = ByteArray(4096) { i -> value(i % 64, i / 64).toByte() }
        return listOf(
            "PLAYPAL" to playpal,
            "COLORMAP" to colormap,
            "PNAMES" to pnames,
            "TEXTURE1" to texture1,
            // Wall patch: vertical gradient, pixel = row*2.
            "WALLP" to picture(64, 64, 0, 0) { _, y -> y * 2 },
            // Masked patch: opaque bands every 16 columns, transparent between.
            "MASKP" to picture(64, 64, 0, 0) { x, _ -> if (x % 16 < 8) 120 else null },
            "SKYP" to picture(256, 128, 0, 0) { x, y -> (x / 4 + y / 2) % 256 },
            "F_START" to ByteArray(0),
            "FLOOR1" to flat { x, y -> if (((x shr 3) + (y shr 3)) % 2 == 0) 40 else 50 },
            "CEIL1" to flat { _, _ -> 60 },
            "F_SKY1" to flat { _, _ -> 0 },
            "F_END" to ByteArray(0),
            "S_START" to ByteArray(0),
            // Imp sprite stand-in: 32x56 solid block, origin centered/bottom.
            "TROOA0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 90 else null
            },
            "S_END" to ByteArray(0),
        )
    }

    private data class Line(
        val v1: Int, val v2: Int, val flags: Int = 0,
        val side0: Int, val side1: Int = -1,
    )
    private data class Side(
        val upper: String = "-", val lower: String = "-",
        val middle: String = "WALLTEX", val sector: Int,
    )
    private data class Sect(
        val floor: Int, val ceil: Int, val floorFlat: String = "FLOOR1",
        val ceilFlat: String = "CEIL1", val light: Int = 255,
    )

    private fun mapLumps(
        vertexes: List<Pair<Int, Int>>,
        lines: List<Line>,
        sides: List<Side>,
        sectors: List<Sect>,
        segs: List<IntArray>, // v1,v2,angle,linedef,side,offset
        subsectors: List<Pair<Int, Int>>,
        nodes: List<IntArray>, // x,y,dx,dy, rbox(4), lbox(4), right,left
        things: List<IntArray>, // x,y,angle,type,flags
    ): List<Pair<String, ByteArray>> = listOf(
        "E1M1" to ByteArray(0),
        "THINGS" to lump { things.forEach { t -> t.forEach { le16(this, it) } } },
        "LINEDEFS" to lump {
            lines.forEach { l ->
                le16(this, l.v1); le16(this, l.v2); le16(this, l.flags)
                le16(this, 0); le16(this, 0); le16(this, l.side0)
                le16(this, if (l.side1 < 0) 0xFFFF else l.side1)
            }
        },
        "SIDEDEFS" to lump {
            sides.forEach { s ->
                le16(this, 0); le16(this, 0)
                name8(this, s.upper); name8(this, s.lower); name8(this, s.middle)
                le16(this, s.sector)
            }
        },
        "VERTEXES" to lump { vertexes.forEach { le16(this, it.first); le16(this, it.second) } },
        "SEGS" to lump { segs.forEach { s -> s.forEach { le16(this, it) } } },
        "SSECTORS" to lump { subsectors.forEach { le16(this, it.first); le16(this, it.second) } },
        "NODES" to lump { nodes.forEach { n -> n.forEach { le16(this, it) } } },
        "SECTORS" to lump {
            sectors.forEach { s ->
                le16(this, s.floor); le16(this, s.ceil)
                name8(this, s.floorFlat); name8(this, s.ceilFlat)
                le16(this, s.light); le16(this, 0); le16(this, 0)
            }
        },
        "REJECT" to ByteArray(1),
        "BLOCKMAP" to lump { le16(this, -128); le16(this, -128); le16(this, 2); le16(this, 2) },
    )

    /** Square room, walls wound so side0 faces the interior. */
    fun room(ceiling: Int = 128, eastFlags: Int = 0): ByteArray {
        // v0 NW(-128,128) v1 NE(128,128) v2 SE(128,-128) v3 SW(-128,-128)
        val vertexes = listOf(-128 to 128, 128 to 128, 128 to -128, -128 to -128)
        val lines = listOf(
            Line(1, 2, eastFlags, side0 = 0), // east, direction south, right=west interior
            Line(2, 3, 0, side0 = 1), // south, direction west, right=north
            Line(3, 0, 0, side0 = 2), // west, direction north, right=east
            Line(0, 1, 0, side0 = 3), // north, direction east, right=south
        )
        val sides = List(4) { Side(sector = 0) }
        val segs = lines.mapIndexed { i, l -> intArrayOf(l.v1, l.v2, 0, i, 0, 0) }
        return SyntheticWad.build(
            lumps = graphicsLumps() + mapLumps(
                vertexes, lines, sides, listOf(Sect(0, ceiling)),
                segs, listOf(4 to 0), emptyList(),
                listOf(intArrayOf(0, 0, 0, 1, 7)),
            )
        )
    }

    fun corridor(): ByteArray {
        // v0(-64,64) v1(1024,64) v2(1024,-64) v3(-64,-64)
        val vertexes = listOf(-64 to 64, 1024 to 64, 1024 to -64, -64 to -64)
        val lines = listOf(
            Line(1, 2, 0, side0 = 0), Line(2, 3, 0, side0 = 1),
            Line(3, 0, 0, side0 = 2), Line(0, 1, 0, side0 = 3),
        )
        val sides = List(4) { Side(sector = 0) }
        val segs = lines.mapIndexed { i, l -> intArrayOf(l.v1, l.v2, 0, i, 0, 0) }
        return SyntheticWad.build(
            lumps = graphicsLumps() + mapLumps(
                vertexes, lines, sides, listOf(Sect(0, 128)),
                segs, listOf(4 to 0), emptyList(),
                listOf(intArrayOf(0, 0, 0, 1, 7)),
            )
        )
    }

    /**
     * West room x[-128,128] floor0/ceil128; east room x[128,384]
     * floor32/sky. Divider x=128 two-sided with lower + masked middle.
     * Imp at (256,0) facing west (angle 180).
     */
    fun step(): ByteArray {
        // v0(-128,128) v1(128,128) v2(384,128) v3(384,-128) v4(128,-128) v5(-128,-128)
        val vertexes = listOf(
            -128 to 128, 128 to 128, 384 to 128, 384 to -128, 128 to -128, -128 to -128,
        )
        val lines = listOf(
            Line(1, 4, 0, side0 = 0, side1 = 1), // divider, dir south, side0=west
            Line(4, 5, 0, side0 = 2), // west south
            Line(5, 0, 0, side0 = 3), // west wall
            Line(0, 1, 0, side0 = 4), // west north
            Line(2, 3, 0, side0 = 5), // east wall
            Line(3, 4, 0, side0 = 6), // east south
            Line(1, 2, 0, side0 = 7), // east north
        )
        val sides = listOf(
            Side(lower = "WALLTEX", middle = "MASKTEX", sector = 0),
            Side(lower = "WALLTEX", middle = "MASKTEX", sector = 1),
            Side(sector = 0), Side(sector = 0), Side(sector = 0),
            Side(sector = 1), Side(sector = 1), Side(sector = 1),
        )
        val sectors = listOf(
            Sect(0, 128),
            Sect(32, 128, ceilFlat = "F_SKY1"),
        )
        // Segs: west subsector (divider side0 + west walls), east subsector
        // (divider reversed side1 + east walls).
        val segs = listOf(
            intArrayOf(1, 4, 0, 0, 0, 0),
            intArrayOf(4, 5, 0, 1, 0, 0),
            intArrayOf(5, 0, 0, 2, 0, 0),
            intArrayOf(0, 1, 0, 3, 0, 0),
            intArrayOf(4, 1, 0, 0, 1, 0),
            intArrayOf(2, 3, 0, 4, 0, 0),
            intArrayOf(3, 4, 0, 5, 0, 0),
            intArrayOf(1, 2, 0, 6, 0, 0),
        )
        // Node partition x=128 heading north; right child = east (0x8001),
        // left child = west (0x8000).
        val nodes = listOf(
            intArrayOf(
                128, -128, 0, 256,
                128, -128, 128, 384, // right bbox top,bottom,left,right
                128, -128, -128, 128, // left bbox
                0x8001, 0x8000,
            )
        )
        return SyntheticWad.build(
            lumps = graphicsLumps() + mapLumps(
                vertexes, lines, sides, sectors, segs,
                listOf(4 to 0, 4 to 4), nodes,
                listOf(
                    intArrayOf(0, 0, 0, 1, 7),
                    intArrayOf(256, 0, 180, 3001, 7),
                ),
            )
        )
    }
}
