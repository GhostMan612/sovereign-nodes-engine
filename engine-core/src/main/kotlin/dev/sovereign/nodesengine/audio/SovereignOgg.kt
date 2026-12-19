package dev.sovereign.nodesengine.audio

/**
 * Lane06 round-3 prototype (19 Dec 2026, base db570da) — NOT wired.
 * Proposed home: engine-core/.../audio/SovereignOgg.kt
 *
 * Sovereign pure-Kotlin OGG/Vorbis decoder PROTOTYPE SEAM behind the
 * existing [StreamDeckPlayer] contract (DeckRoute.kt), pull shape per
 * docs/phase01/MUSIC-DECK-OGG-ROUTE.md ("Pull decoder (preferred)").
 *
 * Clean-room: written from the Ogg container format (RFC 3533) and the
 * Vorbis I specification's documented bit layouts only. No codec
 * source was read or copied. Test vectors are synthetic/original,
 * built byte-by-byte in SovereignOggTest; no BYO/import path, no
 * music payload, bytes arrive only from the personal baked pack via
 * [BakedMusicCatalog] exactly as the MediaPlayer deck receives them.
 *
 * WHAT THIS IS (verified by synthetic tests):
 *  - [OggDemuxer]: full page walk reusing [OggProbe] CRC/framing
 *    truth, packet reassembly across pages (continued-packet flag,
 *    255-byte lacing, zero-length terminator), BOS/EOS, per-stream
 *    sequence continuity, single-logical-stream enforcement
 *    (chained/multiplexed streams are a typed refusal, not a guess),
 *    granule tracking.
 *  - [VorbisBitReader]: LSB-first bit reader, bounds-checked.
 *  - Header parse: identification (incl. blocksize exponents),
 *    comment (vendor + user comments, capped), and the full setup
 *    header structure — codebooks (ordered/sparse lengths, lookup
 *    types 0/1/2), time, floors 0/1, residues 0/1/2, mappings
 *    (submaps, coupling, mux), modes — with allocation caps so a
 *    hostile/corrupt bake cannot force unbounded allocation.
 *  - Audio-packet header parse: packet-type bit + mode number +
 *    blocksize selection, i.e. decode stops at the exact spec point
 *    where floor/residue/MDCT work begins.
 *  - [SovereignOggDeckPlayer]: [StreamDeckPlayer] adapter + pull
 *    `renderInto(out, frames, gain)` seam shaped like MusicPlayer's,
 *    so Deck A PCM can sum into the single engine limiter bus when
 *    the audio stage lands (restoring the one-bus -1.5 dBTP story).
 *
 * WHAT THIS IS NOT (honest limits, do not overclaim):
 *  - NO audio decoding yet: floor curve decode, residue decode,
 *    inverse coupling, IMDCT + window/overlap-add are NOT
 *    implemented. [SovereignVorbisDecoder.decodeNextPacket] returns
 *    a typed [OggDecodeError.AudioStageNotImplemented] carrying the
 *    parsed mode/blocksize — never fabricated PCM, never silence
 *    passed off as music.
 *  - Consequently [SovereignOggDeckPlayer.start] REFUSES (returns
 *    false, [SovereignOggDeckPlayer.lastRefusal] set) even for a
 *    perfectly valid track, so [DeckRouter] falls back to the
 *    classic deck / MediaPlayer route instead of bleeding into
 *    silence. Flipping start() to accept is gated on the audio
 *    stage + the route doc's acceptance criteria (reference-decode
 *    tolerance on synthetic + bake tracks, gapless loop, CPU budget
 *    on BLU B160V + Moto G) — all UNTESTED here.
 *  - No seeking, no chained-stream support, no Opus/FLAC-in-Ogg.
 *    Cosmetic-only: nothing here reads/writes playsim, saves, demos.
 */

// ---------------------------------------------------------------- errors

sealed interface OggDecodeError {
    /** Container-level failure; wraps the probe's typed error. */
    data class Container(val error: OggError) : OggDecodeError
    data class BadPacketSequence(val why: String) : OggDecodeError
    data class UnsupportedStreamLayout(val why: String) : OggDecodeError
    data class BadHeader(val why: String) : OggDecodeError
    data class BadSetup(val why: String) : OggDecodeError
    data class TruncatedPacket(val why: String) : OggDecodeError
    /** The honest prototype boundary: headers/setup/mode parsed,
     *  floor+residue+IMDCT not implemented in this lane. */
    data class AudioStageNotImplemented(
        val mode: Int, val blockSize: Int, val packetIndex: Int,
    ) : OggDecodeError
    data object EndOfStream : OggDecodeError
}

sealed interface OggDecodeResult<out T> {
    data class Ok<T>(val value: T) : OggDecodeResult<T>
    data class Err(val error: OggDecodeError) : OggDecodeResult<Nothing>
}

private fun <T> err(e: OggDecodeError): OggDecodeResult<T> =
    OggDecodeResult.Err(e)

// ---------------------------------------------------------------- demuxer

/** One reassembled Ogg packet with the granule of its final page. */
class OggPacket(val bytes: ByteArray, val granule: Long, val index: Int)

data class OggStreamInfo(
    val serial: Int,
    val pages: Int,
    val packets: Int,
    val lastGranule: Long,
    val sawEos: Boolean,
)

/**
 * Single-logical-stream Ogg demuxer (RFC 3533 page format).
 * Bounds-checked, typed errors, never throws on bad data.
 * Reuses [OggProbe.crc] so page-CRC truth stays in one place.
 */
object OggDemuxer {
    private const val MAX_BYTES = 64 * 1024 * 1024
    private const val MAX_PACKET = 16 * 1024 * 1024

    fun demux(data: ByteArray): OggDecodeResult<Pair<OggStreamInfo, List<OggPacket>>> {
        if (data.size < 27) {
            return err(OggDecodeError.Container(OggError.TooSmall(data.size)))
        }
        if (data.size > MAX_BYTES) {
            return err(OggDecodeError.Container(
                OggError.BadVorbisHeader("oversize ${data.size}")))
        }
        fun u8(at: Int) = data[at].toInt() and 0xFF
        fun u32le(at: Int): Int {
            var v = 0; for (i in 0..3) v = v or (u8(at + i) shl (8 * i)); return v
        }
        fun i64le(at: Int): Long {
            var v = 0L; for (i in 0..7) v = v or (u8(at + i).toLong() shl (8 * i)); return v
        }

        val packets = ArrayList<OggPacket>()
        var pending = ArrayList<Byte>()      // packet spanning pages
        var pendingOpen = false              // last segment was 255
        var serial: Int? = null
        var expectSeq = 0
        var at = 0
        var page = 0
        var lastGranule = -1L
        var sawEos = false
        var sawBos = false

        while (at < data.size) {
            if (sawEos) {
                return err(OggDecodeError.UnsupportedStreamLayout(
                    "data after EOS (chained stream) at $at"))
            }
            if (data.size - at < 27) {
                return err(OggDecodeError.Container(OggError.Truncated(at)))
            }
            if (!(u8(at) == 'O'.code && u8(at + 1) == 'g'.code &&
                    u8(at + 2) == 'g'.code && u8(at + 3) == 'S'.code)) {
                return err(OggDecodeError.Container(OggError.BadCapture(at)))
            }
            if (u8(at + 4) != 0) {
                return err(OggDecodeError.Container(
                    OggError.BadVersion(at, u8(at + 4))))
            }
            val headerType = u8(at + 5)
            val continued = headerType and 0x01 != 0
            val bos = headerType and 0x02 != 0
            val eos = headerType and 0x04 != 0
            val granule = i64le(at + 6)
            val pageSerial = u32le(at + 14)
            val seq = u32le(at + 18)
            val storedCrc = u32le(at + 22)
            val nSeg = u8(at + 26)
            if (data.size - at < 27 + nSeg) {
                return err(OggDecodeError.Container(OggError.Truncated(at)))
            }
            var payload = 0
            for (i in 0 until nSeg) payload += u8(at + 27 + i)
            val pageEnd = at + 27 + nSeg + payload
            if (pageEnd > data.size) {
                return err(OggDecodeError.Container(OggError.Truncated(at)))
            }
            // CRC with field treated as zero, without mutating or
            // copying the caller's bytes: header, 4 zero bytes, rest.
            // (OggProbe.crc over a zeroed scratch of the same spans
            // would need a page copy; feed the table via crc() on
            // each span is not composable, so build one scratch.)
            val scratch = data.copyOfRange(at, pageEnd)
            for (i in 0..3) scratch[22 + i] = 0
            val crc = OggProbe.crc(scratch, 0, scratch.size)
            if (crc != storedCrc) {
                return err(OggDecodeError.Container(OggError.BadCrc(page)))
            }

            if (serial == null) {
                serial = pageSerial
                if (!bos) return err(OggDecodeError.BadPacketSequence(
                    "first page lacks BOS"))
                sawBos = true
            } else if (pageSerial != serial) {
                return err(OggDecodeError.UnsupportedStreamLayout(
                    "second serial $pageSerial (multiplexed/chained)"))
            }
            if (bos && page > 0) {
                return err(OggDecodeError.UnsupportedStreamLayout(
                    "BOS on page $page (chained stream)"))
            }
            if (seq != expectSeq) {
                return err(OggDecodeError.BadPacketSequence(
                    "page sequence $seq, expected $expectSeq"))
            }
            expectSeq++
            if (continued != pendingOpen) {
                return err(OggDecodeError.BadPacketSequence(
                    "continued flag $continued but pendingOpen=$pendingOpen " +
                        "on page $page"))
            }
            if (granule >= 0) lastGranule = granule

            var p = at + 27 + nSeg
            for (i in 0 until nSeg) {
                val seg = u8(at + 27 + i)
                if (pending.size + seg > MAX_PACKET) {
                    return err(OggDecodeError.BadPacketSequence(
                        "packet exceeds $MAX_PACKET bytes"))
                }
                for (j in 0 until seg) pending.add(data[p + j])
                p += seg
                if (seg < 255) {
                    packets += OggPacket(
                        ByteArray(pending.size) { pending[it] },
                        granule, packets.size)
                    pending = ArrayList()
                    pendingOpen = false
                } else {
                    pendingOpen = true
                }
            }
            if (eos) sawEos = true
            at = pageEnd
            page++
        }
        if (!sawBos || page == 0) {
            return err(OggDecodeError.BadPacketSequence("no pages"))
        }
        if (pendingOpen) {
            return err(OggDecodeError.TruncatedPacket(
                "stream ends mid-packet (${pending.size} bytes pending)"))
        }
        val info = OggStreamInfo(serial ?: 0, page, packets.size,
            lastGranule, sawEos)
        return OggDecodeResult.Ok(info to packets)
    }
}

// ---------------------------------------------------------------- bit reader

/**
 * Vorbis LSB-first bit reader: bits are consumed low-bit-first
 * within each byte, bytes in order (Vorbis I spec, "bitpacking").
 * [read] returns -1 on underflow instead of throwing; callers turn
 * that into a typed error. Reads are capped at 32 bits.
 */
class VorbisBitReader(private val data: ByteArray) {
    private var bytePos = 0
    private var bitPos = 0

    val bitsRead: Long get() = bytePos * 8L + bitPos
    val exhausted: Boolean get() = bytePos >= data.size

    fun read(bits: Int): Long {
        require(bits in 0..32) { "bits $bits" }
        var value = 0L
        var got = 0
        while (got < bits) {
            if (bytePos >= data.size) return -1L
            val avail = 8 - bitPos
            val take = minOf(avail, bits - got)
            val chunk = ((data[bytePos].toInt() and 0xFF) ushr bitPos) and
                ((1 shl take) - 1)
            value = value or (chunk.toLong() shl got)
            got += take
            bitPos += take
            if (bitPos == 8) { bitPos = 0; bytePos++ }
        }
        return value
    }

    fun readBit(): Int = read(1).toInt()
}

/** Vorbis ilog: position of highest set bit; ilog(0) = 0. */
internal fun vorbisIlog(x: Long): Int {
    var v = x
    var n = 0
    while (v > 0) { n++; v = v ushr 1 }
    return n
}

// ---------------------------------------------------------------- headers

data class VorbisIdHeader(
    val channels: Int,
    val sampleRate: Int,
    val bitrateMaximum: Int,
    val bitrateNominal: Int,
    val bitrateMinimum: Int,
    val blockSize0: Int,
    val blockSize1: Int,
)

data class VorbisCommentHeader(
    val vendor: String,
    val comments: List<String>,
)

class VorbisCodebook(
    val dimensions: Int,
    val entries: Int,
    /** Codeword length per entry; 0 = unused entry. */
    val codewordLengths: IntArray,
    val lookupType: Int,
    val lookupMinimum: Float,
    val lookupDelta: Float,
    val lookupValueBits: Int,
    val lookupSequenceP: Boolean,
    val multiplicands: IntArray,
)

class VorbisFloor(
    val type: Int,
    // floor 1 structure (empty/zero for floor 0 beyond books)
    val partitions: Int,
    val partitionClasses: IntArray,
    val multiplier: Int,
    val rangeBits: Int,
    val xList: IntArray,
    // floor 0 structure
    val order: Int,
    val books: IntArray,
)

class VorbisResidue(
    val type: Int,
    val begin: Int,
    val end: Int,
    val partitionSize: Int,
    val classifications: Int,
    val classBook: Int,
    val cascade: IntArray,
    /** books[classification][stage], -1 = no book for that stage. */
    val books: Array<IntArray>,
)

class VorbisMapping(
    val submaps: Int,
    val couplingSteps: Int,
    val couplingMagnitude: IntArray,
    val couplingAngle: IntArray,
    val mux: IntArray,
    val submapFloor: IntArray,
    val submapResidue: IntArray,
)

data class VorbisMode(
    val blockFlag: Boolean,
    val mapping: Int,
)

class VorbisSetup(
    val codebooks: List<VorbisCodebook>,
    val floors: List<VorbisFloor>,
    val residues: List<VorbisResidue>,
    val mappings: List<VorbisMapping>,
    val modes: List<VorbisMode>,
)

class VorbisHeaders(
    val id: VorbisIdHeader,
    val comment: VorbisCommentHeader,
    val setup: VorbisSetup,
)

/**
 * Header/setup parser. Structural validation only: it proves the
 * setup is well-formed and in-bounds (book/floor/residue/mapping
 * indices resolve), it does not build decode tables (Huffman trees,
 * floor curve state) — that belongs to the audio stage.
 */
object VorbisHeaderParser {
    // Allocation caps: a corrupt/hostile bake must fail typed, not OOM.
    private const val MAX_CODEBOOKS = 256
    private const val MAX_ENTRIES = 1 shl 20
    private const val MAX_DIMENSIONS = 256
    private const val MAX_COMMENT_BYTES = 1 shl 20
    private const val MAX_COMMENTS = 1024

    private class Fail(val error: OggDecodeError) : Exception()

    private fun fail(why: String): Nothing =
        throw Fail(OggDecodeError.BadSetup(why))

    private fun VorbisBitReader.need(bits: Int, what: String): Long {
        val v = read(bits)
        if (v < 0) throw Fail(OggDecodeError.TruncatedPacket(
            "setup underflow reading $what"))
        return v
    }

    fun parseId(pkt: ByteArray): OggDecodeResult<VorbisIdHeader> {
        if (pkt.size < 30 || pkt[0].toInt() != 1 ||
            String(pkt, 1, 6, Charsets.US_ASCII) != "vorbis") {
            val head = String(pkt, 0, minOf(8, pkt.size), Charsets.US_ASCII)
                .filter { it.code in 32..126 }
            return err(OggDecodeError.Container(
                OggError.UnsupportedCodec(head)))
        }
        fun u32(at: Int): Long {
            var v = 0L
            for (i in 0..3) v = v or ((pkt[at + i].toInt() and 0xFF).toLong() shl (8 * i))
            return v
        }
        if (u32(7) != 0L) return err(OggDecodeError.BadHeader("version ${u32(7)}"))
        val channels = pkt[11].toInt() and 0xFF
        val rate = u32(12)
        if (channels !in 1..8) return err(OggDecodeError.BadHeader("channels $channels"))
        if (rate !in 4000..192000) return err(OggDecodeError.BadHeader("rate $rate"))
        val blockByte = pkt[28].toInt() and 0xFF
        val exp0 = blockByte and 0x0F
        val exp1 = (blockByte ushr 4) and 0x0F
        // Spec: blocksize0 <= blocksize1, both powers of two >= 64.
        if (exp0 < 6 || exp1 > 13 || exp0 > exp1) {
            return err(OggDecodeError.BadHeader(
                "blocksizes 2^$exp0 / 2^$exp1"))
        }
        if (pkt[29].toInt() and 1 == 0) {
            return err(OggDecodeError.BadHeader("framing bit clear"))
        }
        return OggDecodeResult.Ok(VorbisIdHeader(
            channels, rate.toInt(),
            u32(16).toInt(), u32(20).toInt(), u32(24).toInt(),
            1 shl exp0, 1 shl exp1))
    }

    fun parseComment(pkt: ByteArray): OggDecodeResult<VorbisCommentHeader> {
        if (pkt.size < 7 || pkt[0].toInt() != 3 ||
            String(pkt, 1, 6, Charsets.US_ASCII) != "vorbis") {
            return err(OggDecodeError.BadHeader("not a comment header"))
        }
        var at = 7
        fun u32(): Long? {
            if (pkt.size - at < 4) return null
            var v = 0L
            for (i in 0..3) v = v or ((pkt[at + i].toInt() and 0xFF).toLong() shl (8 * i))
            at += 4
            return v
        }
        fun text(): String? {
            val len = u32() ?: return null
            if (len < 0 || len > MAX_COMMENT_BYTES || pkt.size - at < len) return null
            val s = String(pkt, at, len.toInt(), Charsets.UTF_8)
            at += len.toInt()
            return s
        }
        val vendor = text()
            ?: return err(OggDecodeError.BadHeader("vendor string truncated/oversize"))
        val count = u32()
            ?: return err(OggDecodeError.BadHeader("comment count truncated"))
        if (count < 0 || count > MAX_COMMENTS) {
            return err(OggDecodeError.BadHeader("comment count $count"))
        }
        val comments = ArrayList<String>()
        repeat(count.toInt()) {
            comments += text()
                ?: return err(OggDecodeError.BadHeader("comment truncated/oversize"))
        }
        if (at >= pkt.size || pkt[at].toInt() and 1 == 0) {
            return err(OggDecodeError.BadHeader("comment framing bit clear"))
        }
        return OggDecodeResult.Ok(VorbisCommentHeader(vendor, comments))
    }

    fun parseSetup(
        pkt: ByteArray, id: VorbisIdHeader,
    ): OggDecodeResult<VorbisSetup> {
        if (pkt.size < 7 || pkt[0].toInt() != 5 ||
            String(pkt, 1, 6, Charsets.US_ASCII) != "vorbis") {
            return err(OggDecodeError.BadHeader("not a setup header"))
        }
        val r = VorbisBitReader(pkt.copyOfRange(7, pkt.size))
        return try {
            OggDecodeResult.Ok(readSetup(r, id))
        } catch (f: Fail) {
            OggDecodeResult.Err(f.error)
        }
    }

    private fun readSetup(r: VorbisBitReader, id: VorbisIdHeader): VorbisSetup {
        // ---- codebooks
        val bookCount = r.need(8, "codebook count").toInt() + 1
        if (bookCount > MAX_CODEBOOKS) fail("codebook count $bookCount")
        val codebooks = List(bookCount) { readCodebook(r) }

        // ---- time (spec: values must be zero, unused by Vorbis I)
        val timeCount = r.need(6, "time count").toInt() + 1
        repeat(timeCount) {
            val v = r.need(16, "time value")
            if (v != 0L) fail("time value $v != 0")
        }

        // ---- floors
        val floorCount = r.need(6, "floor count").toInt() + 1
        val floors = List(floorCount) { readFloor(r, codebooks.size) }

        // ---- residues
        val residueCount = r.need(6, "residue count").toInt() + 1
        val residues = List(residueCount) { readResidue(r, codebooks.size) }

        // ---- mappings
        val mappingCount = r.need(6, "mapping count").toInt() + 1
        val mappings = List(mappingCount) {
            readMapping(r, id.channels, floors.size, residues.size)
        }

        // ---- modes
        val modeCount = r.need(6, "mode count").toInt() + 1
        val modes = List(modeCount) {
            val blockFlag = r.need(1, "mode blockflag") == 1L
            val window = r.need(16, "mode window type")
            val transform = r.need(16, "mode transform type")
            if (window != 0L || transform != 0L) {
                fail("mode window/transform $window/$transform != 0")
            }
            val mapping = r.need(8, "mode mapping").toInt()
            if (mapping >= mappings.size) fail("mode mapping $mapping out of range")
            VorbisMode(blockFlag, mapping)
        }

        if (r.need(1, "setup framing bit") != 1L) fail("setup framing bit clear")
        return VorbisSetup(codebooks, floors, residues, mappings, modes)
    }

    private fun readCodebook(r: VorbisBitReader): VorbisCodebook {
        val sync = r.need(24, "codebook sync")
        if (sync != 0x564342L) fail("codebook sync 0x${sync.toString(16)}")
        val dimensions = r.need(16, "codebook dimensions").toInt()
        val entries = r.need(24, "codebook entries").toInt()
        if (dimensions !in 1..MAX_DIMENSIONS) fail("dimensions $dimensions")
        if (entries !in 1..MAX_ENTRIES) fail("entries $entries")
        val lengths = IntArray(entries)
        val ordered = r.need(1, "codebook ordered") == 1L
        if (ordered) {
            var current = 0
            var length = r.need(5, "ordered length").toInt() + 1
            while (current < entries) {
                val number = r.need(
                    vorbisIlog((entries - current).toLong()),
                    "ordered run count").toInt()
                if (current + number > entries) fail("ordered run overflows entries")
                for (i in 0 until number) lengths[current + i] = length
                current += number
                length++
                if (length > 32) fail("codeword length > 32")
            }
        } else {
            val sparse = r.need(1, "codebook sparse") == 1L
            for (i in 0 until entries) {
                lengths[i] = if (sparse && r.need(1, "sparse flag") == 0L) 0
                    else r.need(5, "codeword length").toInt() + 1
            }
        }
        val lookupType = r.need(4, "lookup type").toInt()
        if (lookupType !in 0..2) fail("lookup type $lookupType")
        var minimum = 0f; var delta = 0f
        var valueBits = 0; var sequenceP = false
        var multiplicands = IntArray(0)
        if (lookupType > 0) {
            minimum = float32Unpack(r.need(32, "lookup minimum").toInt())
            delta = float32Unpack(r.need(32, "lookup delta").toInt())
            valueBits = r.need(4, "lookup value bits").toInt() + 1
            sequenceP = r.need(1, "lookup sequence") == 1L
            val count = if (lookupType == 1)
                lookup1Values(entries, dimensions)
            else entries * dimensions
            if (count < 0 || count > MAX_ENTRIES * 4) {
                fail("multiplicand count $count")
            }
            multiplicands = IntArray(count) {
                r.need(valueBits, "multiplicand").toInt()
            }
        }
        return VorbisCodebook(dimensions, entries, lengths, lookupType,
            minimum, delta, valueBits, sequenceP, multiplicands)
    }

    /** Spec float32_unpack: sign/exponent/mantissa custom layout. */
    internal fun float32Unpack(x: Int): Float {
        val mantissa = x and 0x1FFFFF
        val sign = x and Int.MIN_VALUE
        val exponent = ((x ushr 21) and 0x3FF).toLong() - 788
        val value = mantissa.toDouble() *
            Math.pow(2.0, exponent.toDouble())
        return (if (sign != 0) -value else value).toFloat()
    }

    /** Greatest value v with v^dimensions <= entries (spec lookup). */
    internal fun lookup1Values(entries: Int, dimensions: Int): Int {
        var v = 0
        while (true) {
            var acc = 1L
            var overflow = false
            repeat(dimensions) {
                acc *= (v + 1)
                if (acc > entries) overflow = true
            }
            if (overflow) return v
            v++
        }
    }

    private fun readFloor(r: VorbisBitReader, bookCount: Int): VorbisFloor {
        val type = r.need(16, "floor type").toInt()
        return when (type) {
            0 -> {
                val order = r.need(8, "floor0 order").toInt()
                r.need(16, "floor0 rate")
                r.need(16, "floor0 bark map size")
                r.need(6, "floor0 amplitude bits")
                r.need(8, "floor0 amplitude offset")
                val books = IntArray(r.need(4, "floor0 book count").toInt() + 1) {
                    val b = r.need(8, "floor0 book").toInt()
                    if (b >= bookCount) fail("floor0 book $b out of range")
                    b
                }
                VorbisFloor(0, 0, IntArray(0), 0, 0, IntArray(0), order, books)
            }
            1 -> {
                val partitions = r.need(5, "floor1 partitions").toInt()
                val classes = IntArray(partitions) {
                    r.need(4, "floor1 partition class").toInt()
                }
                val maxClass = classes.maxOrNull() ?: 0
                val classDims = IntArray(maxClass + 1)
                for (c in 0..maxClass) {
                    if (c == 0) continue
                    classDims[c] = r.need(3, "floor1 class dimensions").toInt() + 1
                    val subclasses = r.need(2, "floor1 subclasses").toInt()
                    if (subclasses != 0) {
                        val master = r.need(8, "floor1 master book").toInt()
                        if (master >= bookCount) {
                            fail("floor1 master book $master out of range")
                        }
                    }
                    repeat(1 shl subclasses) {
                        val b = r.need(8, "floor1 subclass book").toInt() - 1
                        if (b >= bookCount) fail("floor1 book $b out of range")
                    }
                }
                val multiplier = r.need(2, "floor1 multiplier").toInt() + 1
                val rangeBits = r.need(4, "floor1 range bits").toInt()
                val xs = ArrayList<Int>()
                xs += 0
                xs += 1 shl rangeBits
                for (p in 0 until partitions) {
                    repeat(classDims[classes[p]]) {
                        xs += r.need(rangeBits, "floor1 X").toInt()
                    }
                }
                VorbisFloor(1, partitions, classes, multiplier, rangeBits,
                    xs.toIntArray(), 0, IntArray(0))
            }
            else -> fail("floor type $type")
        }
    }

    private fun readResidue(r: VorbisBitReader, bookCount: Int): VorbisResidue {
        val type = r.need(16, "residue type").toInt()
        if (type !in 0..2) fail("residue type $type")
        val begin = r.need(24, "residue begin").toInt()
        val end = r.need(24, "residue end").toInt()
        val partitionSize = r.need(24, "residue partition size").toInt() + 1
        val classifications = r.need(6, "residue classifications").toInt() + 1
        val classBook = r.need(8, "residue class book").toInt()
        if (classBook >= bookCount) fail("residue class book $classBook out of range")
        val cascade = IntArray(classifications) {
            var bits = r.need(3, "residue cascade low").toInt()
            if (r.need(1, "residue cascade flag") == 1L) {
                bits = bits or (r.need(5, "residue cascade high").toInt() shl 3)
            }
            bits
        }
        val books = Array(classifications) { c ->
            IntArray(8) { stage ->
                if (cascade[c] and (1 shl stage) != 0) {
                    val b = r.need(8, "residue book").toInt()
                    if (b >= bookCount) fail("residue book $b out of range")
                    b
                } else -1
            }
        }
        return VorbisResidue(type, begin, end, partitionSize,
            classifications, classBook, cascade, books)
    }

    private fun readMapping(
        r: VorbisBitReader, channels: Int, floorCount: Int, residueCount: Int,
    ): VorbisMapping {
        val type = r.need(16, "mapping type").toInt()
        if (type != 0) fail("mapping type $type")
        val submaps = if (r.need(1, "mapping submaps flag") == 1L)
            r.need(4, "mapping submaps").toInt() + 1 else 1
        var couplingSteps = 0
        var magnitude = IntArray(0)
        var angle = IntArray(0)
        if (r.need(1, "mapping coupling flag") == 1L) {
            couplingSteps = r.need(8, "coupling steps").toInt() + 1
            val chanBits = vorbisIlog((channels - 1).toLong())
            magnitude = IntArray(couplingSteps)
            angle = IntArray(couplingSteps)
            for (i in 0 until couplingSteps) {
                magnitude[i] = r.need(chanBits, "coupling magnitude").toInt()
                angle[i] = r.need(chanBits, "coupling angle").toInt()
                if (magnitude[i] >= channels || angle[i] >= channels ||
                    magnitude[i] == angle[i]) {
                    fail("coupling ${magnitude[i]}/${angle[i]} for $channels ch")
                }
            }
        }
        if (r.need(2, "mapping reserved") != 0L) fail("mapping reserved bits set")
        val mux = IntArray(channels)
        if (submaps > 1) {
            for (ch in 0 until channels) {
                mux[ch] = r.need(4, "mapping mux").toInt()
                if (mux[ch] >= submaps) fail("mux ${mux[ch]} >= submaps $submaps")
            }
        }
        val subFloor = IntArray(submaps)
        val subResidue = IntArray(submaps)
        for (s in 0 until submaps) {
            r.need(8, "submap time config") // unused, discarded per spec
            subFloor[s] = r.need(8, "submap floor").toInt()
            subResidue[s] = r.need(8, "submap residue").toInt()
            if (subFloor[s] >= floorCount) fail("submap floor ${subFloor[s]} out of range")
            if (subResidue[s] >= residueCount) {
                fail("submap residue ${subResidue[s]} out of range")
            }
        }
        return VorbisMapping(submaps, couplingSteps, magnitude, angle,
            mux, subFloor, subResidue)
    }
}

// ---------------------------------------------------------------- decoder

/**
 * Prototype decoder: opens a stream (demux + all three headers),
 * then parses each audio packet's mode header and stops at the
 * typed not-implemented boundary. Packet cursor/loop bookkeeping
 * is real so the audio stage drops into [decodeNextPacket] without
 * changing callers.
 */
class SovereignVorbisDecoder private constructor(
    val headers: VorbisHeaders,
    val stream: OggStreamInfo,
    private val audioPackets: List<OggPacket>,
) {
    var packetCursor: Int = 0; private set
    var loops: Int = 0; private set
    val audioPacketCount: Int get() = audioPackets.size
    val atEnd: Boolean get() = packetCursor >= audioPackets.size

    fun rewind() { packetCursor = 0 }

    /**
     * Parse the next audio packet header (type bit + mode) and
     * report the honest boundary. When floor/residue/IMDCT land,
     * this returns interleaved PCM frames instead of the typed
     * refusal; the signature change is the audio stage's work order.
     */
    fun decodeNextPacket(): OggDecodeResult<Nothing> {
        if (atEnd) return err(OggDecodeError.EndOfStream)
        val pkt = audioPackets[packetCursor]
        val r = VorbisBitReader(pkt.bytes)
        val typeBit = r.readBit()
        if (typeBit != 0) {
            return err(OggDecodeError.BadPacketSequence(
                "audio packet ${pkt.index} has header type bit set"))
        }
        val modes = headers.setup.modes
        val modeBits = vorbisIlog((modes.size - 1).toLong())
        val modeNumber = if (modeBits == 0) 0 else r.read(modeBits).toInt()
        if (modeNumber < 0 || modeNumber >= modes.size) {
            return err(OggDecodeError.BadPacketSequence(
                "mode $modeNumber of ${modes.size}"))
        }
        val blockSize = if (modes[modeNumber].blockFlag)
            headers.id.blockSize1 else headers.id.blockSize0
        packetCursor++
        return err(OggDecodeError.AudioStageNotImplemented(
            modeNumber, blockSize, pkt.index))
    }

    companion object {
        fun open(data: ByteArray): OggDecodeResult<SovereignVorbisDecoder> {
            val (info, packets) = when (val d = OggDemuxer.demux(data)) {
                is OggDecodeResult.Err -> return OggDecodeResult.Err(d.error)
                is OggDecodeResult.Ok -> d.value
            }
            if (packets.isEmpty()) {
                return err(OggDecodeError.BadPacketSequence("no packets"))
            }
            val id = when (val v = VorbisHeaderParser.parseId(packets[0].bytes)) {
                is OggDecodeResult.Err -> return OggDecodeResult.Err(v.error)
                is OggDecodeResult.Ok -> v.value
            }
            if (packets.size < 3) {
                return err(OggDecodeError.BadPacketSequence(
                    "only ${packets.size} packets, need 3 headers"))
            }
            val comment = when (val v =
                VorbisHeaderParser.parseComment(packets[1].bytes)) {
                is OggDecodeResult.Err -> return OggDecodeResult.Err(v.error)
                is OggDecodeResult.Ok -> v.value
            }
            val setup = when (val v =
                VorbisHeaderParser.parseSetup(packets[2].bytes, id)) {
                is OggDecodeResult.Err -> return OggDecodeResult.Err(v.error)
                is OggDecodeResult.Ok -> v.value
            }
            return OggDecodeResult.Ok(SovereignVorbisDecoder(
                VorbisHeaders(id, comment, setup), info,
                packets.drop(3)))
        }
    }
}

// ---------------------------------------------------------------- deck seam

/**
 * [StreamDeckPlayer] adapter (pull shape). Bytes come only from the
 * baked-pack catalog handed in at construction — same source as the
 * MediaPlayer deck, no BYO/import surface.
 *
 * Prototype honesty: [start] validates the track end-to-end through
 * header/setup parse, then REFUSES with [lastRefusal] =
 * [OggDecodeError.AudioStageNotImplemented] because no PCM can be
 * produced yet. Returning true and rendering silence would bleed
 * into silence, which the router contract forbids. [renderInto] is
 * the pull seam AudioEngine will sum into the limiter bus; today it
 * writes nothing and returns 0 frames.
 */
class SovereignOggDeckPlayer(
    private val catalog: BakedMusicCatalog,
) : StreamDeckPlayer {

    var lastRefusal: OggDecodeError? = null; private set
    var gain: Double = 0.0; private set
    var paused: Boolean = false; private set
    private var decoder: SovereignVorbisDecoder? = null
    private var loop: Boolean = false

    override var playing: Boolean = false; private set
    override var lumpName: String? = null; private set

    override fun start(lump: String, loop: Boolean): Boolean {
        stop()
        val bytes = catalog.bytes(lump)
        if (bytes == null || !catalog.isAvailable(lump)) {
            lastRefusal = OggDecodeError.BadPacketSequence(
                "lump $lump not in baked catalog")
            return false
        }
        return when (val opened = SovereignVorbisDecoder.open(bytes)) {
            is OggDecodeResult.Err -> { lastRefusal = opened.error; false }
            is OggDecodeResult.Ok -> {
                decoder = opened.value
                this.loop = loop
                lumpName = lump.uppercase()
                // Audio stage not implemented: refuse so the router
                // falls back instead of playing silence. The parsed
                // decoder is retained for inspection/tests.
                lastRefusal = OggDecodeError.AudioStageNotImplemented(
                    mode = -1,
                    blockSize = opened.value.headers.id.blockSize1,
                    packetIndex = -1)
                playing = false
                false
            }
        }
    }

    override fun stop() {
        playing = false
        lumpName = null
        decoder = null
    }

    override fun setGain(gain: Double) {
        this.gain = gain.coerceIn(0.0, 1.0)
    }

    override fun setPaused(paused: Boolean) {
        this.paused = paused
    }

    /** Parsed decoder from the last start attempt, if it opened. */
    fun openedDecoder(): SovereignVorbisDecoder? = decoder

    /**
     * Pull render seam (MusicPlayer-shaped): sum Deck A PCM into
     * [out] (interleaved stereo) at [gain]. Prototype: no PCM
     * exists, writes nothing, returns 0. Never fabricates audio.
     */
    fun renderInto(out: FloatArray, frames: Int, gain: Double): Int = 0
}
