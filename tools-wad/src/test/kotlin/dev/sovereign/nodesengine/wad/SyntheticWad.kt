package dev.sovereign.nodesengine.wad

import java.io.ByteArrayOutputStream

/** Authors synthetic WAD bytes in test code. No commercial WAD data, ever. */
object SyntheticWad {
    fun build(kind: String = "IWAD", lumps: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(kind.toByteArray(Charsets.US_ASCII))
        writeLe(out, lumps.size)
        val dirOffset = 12 + lumps.sumOf { it.second.size }
        writeLe(out, dirOffset)
        val offsets = mutableListOf<Int>()
        var pos = 12
        for ((_, data) in lumps) { offsets += pos; out.write(data); pos += data.size }
        for ((i, pair) in lumps.withIndex()) {
            writeLe(out, offsets[i]); writeLe(out, pair.second.size)
            val name = ByteArray(8)
            pair.first.toByteArray(Charsets.US_ASCII).copyInto(name)
            out.write(name)
        }
        return out.toByteArray()
    }
    private fun writeLe(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
    }
}
