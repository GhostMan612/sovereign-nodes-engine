package dev.sovereign.nodesengine.wad

/**
 * Clean-room graphics lump decoders (M1-2).
 * Source log: docs/clean-room/SOURCE-LOG.md — documented formats:
 * PLAYPAL (14 palettes x 256 RGB), COLORMAP (34 maps x 256 indices),
 * PNAMES + TEXTURE1/2 composite textures, 64x64 flats, and the picture
 * format (column posts) used by patches/sprites. ID24: any texture or
 * flat may appear on any surface, so decoders return one unified
 * [Surface] type. Missing graphics resolve to a visible checker,
 * never a crash.
 */

/** Unified decoded surface: row-major palette indices + transparency. */
class Surface(
    val name: String,
    val width: Int,
    val height: Int,
    val pixels: ByteArray, // row-major, width*height
    val transparent: BooleanArray, // row-major
    val leftOffset: Int = 0,
    val topOffset: Int = 0,
) {
    fun pixel(x: Int, y: Int): Int = pixels[y * width + x].toInt() and 0xFF
    fun isTransparent(x: Int, y: Int): Boolean = transparent[y * width + x]

    companion object {
        /** Magenta/black checker: the loud, honest missing-texture fallback. */
        fun checker(name: String, width: Int = 64, height: Int = 64): Surface {
            val px = ByteArray(width * height)
            for (y in 0 until height) for (x in 0 until width) {
                px[y * width + x] = if (((x shr 3) + (y shr 3)) % 2 == 0) 0xF8.toByte() else 0
            }
            return Surface(name, width, height, px, BooleanArray(width * height))
        }
    }
}

class Palette(val rgb: ByteArray) { // 256*3
    fun red(index: Int) = rgb[index * 3].toInt() and 0xFF
    fun green(index: Int) = rgb[index * 3 + 1].toInt() and 0xFF
    fun blue(index: Int) = rgb[index * 3 + 2].toInt() and 0xFF
}

class Graphics(val wad: WadFile) {
    val palettes: List<Palette> = run {
        val data = wad.lump("PLAYPAL")?.data
        if (data == null || data.size < 768) {
            listOf(Palette(ByteArray(768) { (it % 256).toByte() })) // grayscale fallback
        } else {
            (0 until minOf(14, data.size / 768)).map { p ->
                Palette(data.copyOfRange(p * 768, p * 768 + 768))
            }
        }
    }
    val palette: Palette get() = palettes[0]

    /** 34 colormaps x 256; identity fallback if absent/short. */
    val colormaps: List<ByteArray> = run {
        val data = wad.lump("COLORMAP")?.data
        if (data == null || data.size < 256) {
            List(34) { ByteArray(256) { it.toByte() } }
        } else {
            (0 until minOf(34, data.size / 256)).map { m ->
                data.copyOfRange(m * 256, m * 256 + 256)
            }
        }
    }

    fun shade(index: Int, colormap: Int): Int {
        val map = colormaps[colormap.coerceIn(0, colormaps.size - 1)]
        return map[index and 0xFF].toInt() and 0xFF
    }

    private val colormapLumpCache = HashMap<String, ByteArray?>()

    /**
     * ID24 sector tint (2075-2081): a named 256-byte colormap lump.
     * Returns the first 256 bytes, or null when absent/short (spec:
     * missing lump clears tint to default).
     */
    fun colormapLump(name: String): ByteArray? {
        val key = name.uppercase()
        if (key in colormapLumpCache) return colormapLumpCache[key]
        val lump = wad.lump(key)
        val map = if (lump != null && lump.data.size >= 256) {
            lump.data.copyOf(256)
        } else null
        colormapLumpCache[key] = map
        return map
    }

    private fun parsePnames(data: ByteArray?): List<String> {
        if (data == null || data.size < 4) return emptyList()
        val count = leInt(data, 0).coerceIn(0, (data.size - 4) / 8)
        return (0 until count).map { name8(data, 4 + it * 8) }
    }

    /**
     * Multi-WAD texture definitions (Op1 pack merge): scan the merged
     * directory in order; every TEXTURE1/TEXTURE2 lump registers its
     * definitions, later definitions of the same name win, and each
     * definition resolves patch indices against the PNAMES of the
     * file that defined it (Lump.sourceIndex — a PWAD TEXTURE1 must
     * not orphan the IWAD's textures or renumber its patches).
     * Before this, lump("TEXTURE1") was last-file-only, so any PWAD
     * with its own TEXTURE1 checkerboarded every IWAD wall.
     *
     * R76: pairing by directory position was still wrong — real
     * files put TEXTURE1/TEXTURE2 BEFORE their PNAMES, so a PWAD
     * texture whose patch index was appended past the IWAD's PNAMES
     * length (SIGIL SKY5: index 351 vs 351 IWAD entries) resolved
     * against the IWAD list, fell out of range, and composited as a
     * blank black texture. Pair by source file, not position.
     * A file with TEXTURE but no PNAMES falls back to the nearest
     * earlier file's PNAMES (the IWAD's, in practice).
     */
    private class TextureDef(
        val data: ByteArray, val offset: Int, val patchNames: List<String>,
    )

    private val textureDefs: Map<String, TextureDef> = run {
        val defs = LinkedHashMap<String, TextureDef>()
        val pnamesBySource = HashMap<Int, List<String>>()
        for (lump in wad.lumps) {
            // R77 reviewer LOW: a duplicate PNAMES in one
            // source file must not silently re-pair that
            // file's TEXTURE lumps; first PNAMES wins.
            if (lump.name == "PNAMES" &&
                lump.sourceIndex !in pnamesBySource
            ) {
                pnamesBySource[lump.sourceIndex] = parsePnames(lump.data)
            }
        }
        // R77 reviewer LOW: no later-file fallback. The old
        // values.firstOrNull() paired a TEXTURE lump with an
        // arbitrary later file's PNAMES (HashMap order --
        // nondeterministic), renumbering its patches.
        fun pnamesFor(source: Int): List<String> =
            pnamesBySource[source]
                ?: (source - 1 downTo 0).firstNotNullOfOrNull { pnamesBySource[it] }
                ?: emptyList()
        for (lump in wad.lumps) {
            if (lump.name != "TEXTURE1" && lump.name != "TEXTURE2") continue
            val data = lump.data
            if (data.size < 4) continue
            val count = leInt(data, 0)
            if (count < 0 || 4 + count * 4 > data.size) continue
            val patchNames = pnamesFor(lump.sourceIndex)
            for (i in 0 until count) {
                val offset = leInt(data, 4 + i * 4)
                if (offset < 0 || offset + 22 > data.size) continue
                val name = name8(data, offset)
                if (name.isNotEmpty()) {
                    defs[name] = TextureDef(data, offset, patchNames)
                }
            }
        }
        defs
    }

    private val textureCache = HashMap<String, Surface>()
    private val flatCache = HashMap<String, Surface>()
    private val pictureCache = HashMap<String, Surface?>()

    /** True when [name] resolves to a real surface (TEXTURE1/2
     *  definition or flat lump), not the checker fallback. Sky
     *  selection needs this: SKY1..SKY4 are texture definitions,
     *  not lumps, so a lump-presence check never finds them and the
     *  default sky rendered as checker (lane07). */
    fun hasTexture(name: String): Boolean {
        val key = name.uppercase()
        return key in textureDefs || flatOrNull(key) != null
    }

    /** Composite wall texture by name; checker fallback. ID24: flats also resolve here. */
    fun texture(name: String): Surface {
        val key = name.uppercase()
        if (key.isEmpty() || key == "-") return Surface.checker(key)
        textureCache[key]?.let { return it }
        val surface = decodeTexture(key) ?: flatOrNull(key) ?: Surface.checker(key)
        textureCache[key] = surface
        return surface
    }

    /**
     * Flat by name; checker fallback. ID24 texture/flat interchange:
     * any TEXTURE1/2 texture resolves here at its whole dimensions
     * (tiled 1:1 texel:unit by the renderer, no power-of-2 clamp),
     * and picture-format lumps resolve as surfaces too.
     */
    fun flat(name: String): Surface {
        val key = name.uppercase()
        flatCache[key]?.let { return it }
        val surface = flatOrNull(key) ?: decodeTexture(key)
            ?: picture(key) ?: Surface.checker(key)
        flatCache[key] = surface
        return surface
    }

    private fun flatOrNull(name: String): Surface? {
        // Last definition wins across namespaces too: a PWAD flat
        // outside F_START/F_END still overrides an IWAD namespaced
        // flat when it appears later in the merged directory.
        val namespaced = wad.lumps.lastOrNull {
            it.name.equals(name, ignoreCase = true) && it.namespace == "flats"
        }
        val global = wad.lump(name)?.takeIf { it.data.size == 4096 }
        val lump = listOfNotNull(namespaced, global)
            .maxByOrNull { it.directoryIndex } ?: return null
        if (lump.data.size == 4096) {
            return Surface(name, 64, 64, lump.data.copyOf(4096), BooleanArray(4096))
        }
        // Non-64x64 flat lump: square raw surfaces keep their size
        // (ID24 interchange); anything else is not a raw flat.
        val side = kotlin.math.sqrt(lump.data.size.toDouble()).toInt()
        if (side > 0 && side * side == lump.data.size) {
            return Surface(
                name, side, side, lump.data.copyOf(),
                BooleanArray(lump.data.size),
            )
        }
        return null
    }

    private fun decodeTexture(name: String): Surface? {
        val def = textureDefs[name] ?: return null
        val data = def.data
        val offset = def.offset
        val width = i16(data, offset + 12)
        val height = i16(data, offset + 14)
        val patchCount = i16(data, offset + 20)
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null
        val pixels = ByteArray(width * height)
        val transparent = BooleanArray(width * height) { true }
        var p = offset + 22
        repeat(patchCount.coerceAtLeast(0)) {
            if (p + 10 > data.size) return@repeat
            val originX = i16(data, p)
            val originY = i16(data, p + 2)
            val patchIndex = i16(data, p + 4)
            p += 10
            // Patch index resolves in the PNAMES of the file that
            // defined this texture; the patch lump itself is
            // last-definition-wins in the merged directory.
            val patchName = def.patchNames.getOrNull(patchIndex) ?: return@repeat
            val patch = picture(patchName) ?: return@repeat
            blit(patch, pixels, transparent, width, height, originX, originY)
        }
        return Surface(name, width, height, pixels, transparent)
    }

    private fun blit(
        src: Surface, dst: ByteArray, dstTransparent: BooleanArray,
        dstW: Int, dstH: Int, originX: Int, originY: Int,
    ) {
        for (y in 0 until src.height) {
            val dy = originY + y
            if (dy !in 0 until dstH) continue
            for (x in 0 until src.width) {
                val dx = originX + x
                if (dx !in 0 until dstW) continue
                if (!src.isTransparent(x, y)) {
                    dst[dy * dstW + dx] = src.pixels[y * src.width + x]
                    dstTransparent[dy * dstW + dx] = false
                }
            }
        }
    }

    /** Picture-format lump (patch/sprite) by name; null if absent/invalid. */
    fun picture(name: String): Surface? {
        val key = name.uppercase()
        if (key in pictureCache) return pictureCache[key]
        val lump = wad.lump(key)
        val surface = lump?.let { decodePicture(key, it.data) }
        pictureCache[key] = surface
        return surface
    }

    fun decodePicture(name: String, data: ByteArray): Surface? {
        if (data.size < 8) return null
        val width = i16(data, 0)
        val height = i16(data, 2)
        val leftOffset = i16(data, 4)
        val topOffset = i16(data, 6)
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null
        if (8 + width * 4 > data.size) return null
        val pixels = ByteArray(width * height)
        val transparent = BooleanArray(width * height) { true }
        for (x in 0 until width) {
            var pos = leInt(data, 8 + x * 4)
            var guard = 0
            while (pos in data.indices) {
                if (++guard > height + 2) break
                val topDelta = data[pos].toInt() and 0xFF
                if (topDelta == 0xFF) break
                if (pos + 1 >= data.size) break
                val length = data[pos + 1].toInt() and 0xFF
                // post: topdelta, length, pad, pixels[length], pad
                for (i in 0 until length) {
                    val y = topDelta + i
                    val src = pos + 3 + i
                    if (y in 0 until height && src in data.indices) {
                        pixels[y * width + x] = data[src]
                        transparent[y * width + x] = false
                    }
                }
                pos += length + 4
            }
        }
        return Surface(name, width, height, pixels, transparent, leftOffset, topOffset)
    }

    /**
     * Sprite lump resolution: documented naming XXXX<frame><rotation>,
     * optionally with a second frame/rotation pair for mirrored sprites.
     * Returns (surface, mirrored) for the requested frame/rotation, or null.
     */
    fun sprite(prefix: String, frame: Char, rotation: Int): Pair<Surface, Boolean>? {
        val wantFrame = frame.uppercaseChar()
        var fallback: Pair<Surface, Boolean>? = null
        // Last definition wins: scan the merged directory backwards
        // so a PWAD sprite overrides the IWAD sprite of the same
        // name (forward scan returned the IWAD one).
        for (lump in wad.lumps.asReversed()) {
            val n = lump.name
            if (n.length < 6 || !n.startsWith(prefix.uppercase())) continue
            val f1 = n[4]; val r1 = n[5].digitToIntOrNull() ?: continue
            if (f1 == wantFrame && (r1 == rotation || r1 == 0)) {
                picture(n)?.let { return it to false }
            }
            if (n.length >= 8) {
                val f2 = n[6]; val r2 = n[7].digitToIntOrNull() ?: continue
                if (f2 == wantFrame && (r2 == rotation || r2 == 0)) {
                    picture(n)?.let { return it to true }
                }
            }
            if (fallback == null && f1 == wantFrame) {
                picture(n)?.let { fallback = it to false }
            }
        }
        return fallback
    }

    private fun leInt(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)
    private fun i16(b: ByteArray, o: Int): Int {
        val v = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
        return if (v >= 0x8000) v - 0x10000 else v
    }
    private fun name8(b: ByteArray, o: Int): String {
        var end = o
        while (end < o + 8 && b[end] != 0.toByte()) end++
        return String(b, o, end - o, Charsets.US_ASCII).uppercase()
    }
}
