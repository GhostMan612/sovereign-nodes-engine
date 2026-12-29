package dev.sovereign.nodesengine.wad

/**
 * Clean-room WAD parser, written from format documentation only.
 * Source log: docs/clean-room/SOURCE-LOG.md.
 *
 * Format summary (documented): 12-byte header — 4-byte magic "IWAD"/"PWAD",
 * little-endian int32 lump count, little-endian int32 directory offset.
 * Directory entries are 16 bytes: int32 data offset, int32 size, 8-byte
 * NUL-padded ASCII name. Namespace marker pairs (S_START/S_END etc.)
 * bracket sprite/flat/patch lumps.
 */
object WadParser {
    const val MAX_LUMPS = 100_000
    const val MAX_LUMP_BYTES = 64 * 1024 * 1024

    private val NAMESPACES = mapOf(
        "S_START" to "sprites", "SS_START" to "sprites",
        "F_START" to "flats", "FF_START" to "flats",
        "P_START" to "patches", "PP_START" to "patches",
        "TX_START" to "textures",
    )
    private val NAMESPACE_ENDS = setOf("S_END", "SS_END", "F_END", "FF_END", "P_END", "PP_END", "TX_END")

    fun parse(bytes: ByteArray): WadResult {
        if (bytes.size < 12) return WadResult.Err(WadError.TooSmall(bytes.size))
        val magic = String(bytes, 0, 4, Charsets.US_ASCII)
        val kind = when (magic) {
            "IWAD" -> WadKind.IWAD
            "PWAD" -> WadKind.PWAD
            else -> return WadResult.Err(WadError.BadMagic(magic))
        }
        val count = leInt(bytes, 4)
        val dirOffset = leInt(bytes, 8)
        if (count < 0) return WadResult.Err(WadError.NegativeField("lumpCount", count))
        if (dirOffset < 0) return WadResult.Err(WadError.NegativeField("directoryOffset", dirOffset))
        if (count > MAX_LUMPS) return WadResult.Err(WadError.TooManyLumps(count, MAX_LUMPS))
        val dirEnd = dirOffset.toLong() + count.toLong() * 16L
        if (dirEnd > bytes.size) {
            return WadResult.Err(WadError.DirectoryOutOfBounds(dirOffset.toLong(), count.toLong(), bytes.size))
        }
        val lumps = ArrayList<Lump>(count)
        var namespace: String? = null
        for (i in 0 until count) {
            val entry = dirOffset + i * 16
            val dataOffset = leInt(bytes, entry)
            val size = leInt(bytes, entry + 4)
            val name = lumpName(bytes, entry + 8)
            if (dataOffset < 0) return WadResult.Err(WadError.NegativeField("lumpOffset:$name", dataOffset))
            if (size < 0) return WadResult.Err(WadError.NegativeField("lumpSize:$name", size))
            if (size > MAX_LUMP_BYTES) {
                return WadResult.Err(WadError.LumpTooLarge(name, size.toLong(), MAX_LUMP_BYTES))
            }
            if (dataOffset.toLong() + size.toLong() > bytes.size) {
                return WadResult.Err(
                    WadError.LumpOutOfBounds(name, dataOffset.toLong(), size.toLong(), bytes.size)
                )
            }
            when {
                name in NAMESPACES -> namespace = NAMESPACES[name]
                name in NAMESPACE_ENDS -> namespace = null
            }
            val data = bytes.copyOfRange(dataOffset, dataOffset + size)
            lumps += Lump(name, data, i, namespace)
        }
        return WadResult.Ok(WadFile(kind, lumps))
    }

    /** Merge IWAD + PWADs in load order; later lumps override earlier by name. */
    fun merge(files: List<WadFile>): WadFile {
        val merged = ArrayList<Lump>()
        var nextSource = 0
        for (file in files) {
            // R77 reviewer LOW: nested merge must preserve
            // source grouping. Re-stamping every lump of an
            // already-merged file with one sourceIndex
            // collapsed its files together and re-paired
            // TEXTURE lumps with the wrong PNAMES. Each
            // distinct incoming sourceIndex gets a fresh
            // sequential id, in first-seen order.
            val remap = HashMap<Int, Int>()
            for (lump in file.lumps) {
                val source = remap.getOrPut(lump.sourceIndex) {
                    nextSource++
                }
                merged += lump.copy(
                    directoryIndex = merged.size, sourceIndex = source)
            }
        }
        val kind = if (files.any { it.kind == WadKind.IWAD }) WadKind.IWAD else WadKind.PWAD
        return WadFile(kind, merged)
    }

    private fun leInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun lumpName(bytes: ByteArray, offset: Int): String {
        var end = offset
        while (end < offset + 8 && bytes[end] != 0.toByte()) end++
        return String(bytes, offset, end - offset, Charsets.US_ASCII).uppercase()
    }
}
