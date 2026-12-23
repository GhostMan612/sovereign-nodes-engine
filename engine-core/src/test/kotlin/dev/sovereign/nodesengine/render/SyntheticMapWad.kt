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

    private fun graphicsLumps(shadeShift: Boolean = false): List<Pair<String, ByteArray>> {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        // Default identity colormaps (shade invisible, goldens hold).
        // shadeShift (R41 fake-contrast proof): colormap s maps
        // v -> v + s, so a one-step shade difference is exactly a
        // one-index pixel difference.
        val colormap = if (shadeShift) {
            ByteArray(34 * 256) { ((it % 256) + it / 256).toByte() }
        } else {
            ByteArray(34 * 256) { (it % 256).toByte() }
        }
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
            "NUKAGE1" to flat { _, _ -> 100 },
            "NUKAGE2" to flat { _, _ -> 110 },
            "NUKAGE3" to flat { _, _ -> 120 },
            "CEIL1" to flat { _, _ -> 60 },
            "F_SKY1" to flat { _, _ -> 0 },
            "F_END" to ByteArray(0),
            "S_START" to ByteArray(0),
            // Imp sprite stand-in: 32x56 solid block, origin centered/bottom.
            "TROOA0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 90 else null
            },
            // Barrel idle A/B vs explosion C/D stand-ins (lane08 r5):
            // distinct solid colors so a wrong animation cycle is
            // visible as the explosion color on an idle barrel.
            "BAR1A0" to picture(24, 32, 12, 32) { _, _ -> 80 },
            "BAR1B0" to picture(24, 32, 12, 32) { _, _ -> 81 },
            "BAR1C0" to picture(24, 32, 12, 32) { _, _ -> 82 },
            "BAR1D0" to picture(24, 32, 12, 32) { _, _ -> 83 },
            // Health-bonus A-D cycle stand-ins (control: 4 frames).
            "BON1A0" to picture(16, 16, 8, 16) { _, _ -> 92 },
            "BON1B0" to picture(16, 16, 8, 16) { _, _ -> 93 },
            "BON1C0" to picture(16, 16, 8, 16) { _, _ -> 94 },
            "BON1D0" to picture(16, 16, 8, 16) { _, _ -> 95 },
            // Lane B5 decor stand-ins (palette renumbered R6: 92-95
            // are BON1A-D above): floor lamp 91, dead-player N 97
            // (A 103 must NOT draw for type 15), hanging victim 99,
            // tech lamp A 101 / B 105.
            "COLUA0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 91 else null
            },
            "PLAYN0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 97 else null
            },
            "PLAYA0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 103 else null
            },
            "GOR2A0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 99 else null
            },
            "TLMPA0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 101 else null
            },
            "TLMPB0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 105 else null
            },
            // Demon/spectre stand-in (R41 fuzz proof): solid 96.
            "SARGA0" to picture(32, 56, 16, 56) { x, y ->
                if (x in 4..27 && y in 4..51) 96 else null
            },
            "S_END" to ByteArray(0),
        )
    }

    private data class Line(
        val v1: Int, val v2: Int, val flags: Int = 0,
        val side0: Int, val side1: Int = -1,
        val special: Int = 0, val tag: Int = 0,
    )
    private data class Side(
        val upper: String = "-", val lower: String = "-",
        val middle: String = "WALLTEX", val sector: Int,
    )
    private data class Sect(
        val floor: Int, val ceil: Int, val floorFlat: String = "FLOOR1",
        val ceilFlat: String = "CEIL1", val light: Int = 255,
        val special: Int = 0, val tag: Int = 0,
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
                le16(this, l.special); le16(this, l.tag); le16(this, l.side0)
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
                le16(this, s.light); le16(this, s.special); le16(this, s.tag)
            }
        },
        "REJECT" to ByteArray(1),
        "BLOCKMAP" to lump { le16(this, -128); le16(this, -128); le16(this, 2); le16(this, 2) },
    )

    /** Square room, walls wound so side0 faces the interior. */
    fun room(ceiling: Int = 128, eastFlags: Int = 0, floorFlat: String = "FLOOR1", sectorSpecial: Int = 0, light: Int = 255, shadeShift: Boolean = false): ByteArray {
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
            lumps = graphicsLumps(shadeShift) + mapLumps(
                vertexes, lines, sides, listOf(Sect(0, ceiling, floorFlat = floorFlat, special = sectorSpecial, light = light)),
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
    fun step(
        middleTexture: String = "MASKTEX",
        upperTexture: String = "-",
        eastCeiling: Int = 128,
        eastCeilFlat: String = "F_SKY1",
        dividerFlags: Int = 0,
    ): ByteArray {
        // v0(-128,128) v1(128,128) v2(384,128) v3(384,-128) v4(128,-128) v5(-128,-128)
        val vertexes = listOf(
            -128 to 128, 128 to 128, 384 to 128, 384 to -128, 128 to -128, -128 to -128,
        )
        val lines = listOf(
            Line(1, 4, dividerFlags, side0 = 0, side1 = 1), // divider, dir south, side0=west
            Line(4, 5, 0, side0 = 2), // west south
            Line(5, 0, 0, side0 = 3), // west wall
            Line(0, 1, 0, side0 = 4), // west north
            Line(2, 3, 0, side0 = 5), // east wall
            Line(3, 4, 0, side0 = 6), // east south
            Line(1, 2, 0, side0 = 7), // east north
        )
        val sides = listOf(
            Side(upper = upperTexture, lower = "WALLTEX", middle = middleTexture, sector = 0),
            Side(upper = upperTexture, lower = "WALLTEX", middle = middleTexture, sector = 1),
            Side(sector = 0), Side(sector = 0), Side(sector = 0),
            Side(sector = 1), Side(sector = 1), Side(sector = 1),
        )
        val sectors = listOf(
            Sect(0, 128),
            Sect(32, eastCeiling, ceilFlat = eastCeilFlat),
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

    /**
     * Three rooms west->east: west x[-128,128], middle x[128,160],
     * east x[160,384]. Middle sector parameterized for door/lift/
     * teleport fixtures. Player starts at origin facing east.
     */
    fun threeRoom(
        midFloor: Int = 0, midCeil: Int = 0, midTag: Int = 0,
        dividerSpecial: Int = 1, dividerTag: Int = 0,
        eastDividerSpecial: Int = 0, eastDividerTag: Int = 0,
        eastTag: Int = 0, eastWallSpecial: Int = 0,
        extraThings: List<IntArray> = emptyList(),
        westFlat: String = "FLOOR1",
    ): ByteArray {
        val vertexes = listOf(
            -128 to 128, 128 to 128, 160 to 128, 384 to 128,
            384 to -128, 160 to -128, 128 to -128, -128 to -128,
        )
        val lines = listOf(
            Line(1, 6, 4, side0 = 0, side1 = 1, special = dividerSpecial, tag = dividerTag),
            Line(6, 7, 0, side0 = 2),
            Line(7, 0, 0, side0 = 3),
            Line(0, 1, 0, side0 = 4),
            Line(2, 5, 4, side0 = 5, side1 = 6, special = eastDividerSpecial, tag = eastDividerTag),
            Line(5, 6, 0, side0 = 7),
            Line(4, 5, 0, side0 = 8),
            Line(3, 4, 0, side0 = 9, special = eastWallSpecial),
            Line(2, 3, 0, side0 = 10),
            Line(1, 2, 0, side0 = 11),
        )
        val sides = listOf(
            Side(sector = 0), Side(sector = 1), Side(sector = 0), Side(sector = 0),
            Side(sector = 0), Side(sector = 1), Side(sector = 2), Side(sector = 1),
            Side(sector = 2), Side(sector = 2), Side(sector = 2), Side(sector = 1),
        )
        val sectors = listOf(
            Sect(0, 128, floorFlat = westFlat),
            Sect(midFloor, midCeil, tag = midTag),
            Sect(0, 128, tag = eastTag),
        )
        val segs = listOf(
            intArrayOf(1, 6, 0, 0, 0, 0), intArrayOf(6, 7, 0, 1, 0, 0),
            intArrayOf(7, 0, 0, 2, 0, 0), intArrayOf(0, 1, 0, 3, 0, 0),
            intArrayOf(6, 1, 0, 0, 1, 0), intArrayOf(2, 5, 0, 4, 0, 0),
            intArrayOf(5, 6, 0, 5, 0, 0), intArrayOf(1, 2, 0, 9, 0, 0),
            intArrayOf(5, 2, 0, 4, 1, 0), intArrayOf(4, 5, 0, 6, 0, 0),
            intArrayOf(3, 4, 0, 7, 0, 0), intArrayOf(2, 3, 0, 8, 0, 0),
        )
        // Node0 partition x=128 (left=west ss0, right=door ss1);
        // Node1 (root) partition x=160 (left=node0, right=east ss2).
        val nodes = listOf(
            intArrayOf(128, -128, 0, 256, 128, -128, 128, 160, 128, -128, -128, 128, 0x8001, 0x8000),
            intArrayOf(160, -128, 0, 256, 128, -128, 160, 384, 128, -128, -128, 160, 0x8002, 0),
        )
        return SyntheticWad.build(
            lumps = graphicsLumps() + mapLumps(
                vertexes, lines, sides, sectors, segs,
                listOf(4 to 0, 4 to 4, 4 to 8), nodes,
                listOf(intArrayOf(0, 0, 0, 1, 7)) + extraThings,
            )
        )
    }

    /** Manual door (special 1) between west and east rooms. */
    fun door(): ByteArray = threeRoom(midCeil = 0, dividerSpecial = 1)

    /** Key door (special 26, blue) between west and east rooms. */
    fun keyDoor(): ByteArray = threeRoom(midCeil = 0, dividerSpecial = 26)

    /** Lift sector floor 64, SR lift (62) on divider, tag 1. */
    fun lift(): ByteArray = threeRoom(
        midFloor = 64, midCeil = 128, midTag = 1,
        dividerSpecial = 62, dividerTag = 1,
    )

    /** Stair chain: divider carries [special] tag 1; mid (tagged,
     *  FLOOR1) + east (FLOOR1) chain, west flat differs so the
     *  chain cannot run backwards into the start room. */
    fun stairsChain(special: Int): ByteArray = threeRoom(
        midCeil = 128, midTag = 1,
        dividerSpecial = special, dividerTag = 1,
        westFlat = "CEIL1",
    )

    /** Walk-over teleport (39, tag 7) to dest thing in east sector;
     *  exit switch (11) on east wall. */
    fun teleportExit(): ByteArray = threeRoom(
        midCeil = 128, dividerSpecial = 39, dividerTag = 7,
        eastTag = 7, eastWallSpecial = 11,
        extraThings = listOf(intArrayOf(256, 0, 0, 14, 7)),
    )
}
