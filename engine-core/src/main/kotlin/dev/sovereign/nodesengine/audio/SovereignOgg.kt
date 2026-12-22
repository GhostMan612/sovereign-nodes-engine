package dev.sovereign.nodesengine.audio

/**
 * Lane01: round-4 audio stage, round-5 wired into AudioEngine
 * (19 Dec 2026, base 0d7dac1) replacing the MediaPlayer Deck A.
 *
 * Sovereign pure-Kotlin OGG/Vorbis decoder behind the
 * [PullDeckPlayer] contract (DeckRoute.kt), pull shape per
 * docs/phase01/MUSIC-DECK-OGG-ROUTE.md ("Pull decoder (preferred)"):
 * [AudioEngine.render] sums Deck A PCM into the one true-peak
 * limiter bus. Fail-closed: any refusal or decode error slews
 * the router to classic-full; no off-bus fallback player exists.
 *
 * Clean-room: written from the Ogg container format (RFC 3533) and the
 * Vorbis I specification's documented bit layouts only. No codec
 * source was read or copied. Test vectors are synthetic/original,
 * built byte-by-byte in SovereignOggTest; no BYO/import path, no
 * music payload, bytes arrive only from the personal baked pack via
 * [BakedMusicCatalog].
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
 *  - Audio stage: canonical Huffman + VQ lookup expansion, floor1
 *    curve decode, residue 0/1/2 decode, inverse channel coupling,
 *    floor*residue dot product, FFT IMDCT ([FftImdct], radix-2,
 *    replacing the round-4 naive O(n^2) form; verified against
 *    the naive cosine sum on synthetic spectra) + Vorbis window
 *    overlap-add with granule-trimmed flush.
 *  - [SovereignOggDeckPlayer]: [PullDeckPlayer] adapter;
 *    [AudioEngine.render] sums its PCM into the single engine
 *    true-peak limiter bus (one-bus -1.5 dBTP story restored).
 *
 * WHAT THIS IS NOT (honest limits, do not overclaim):
 *  - Floor0 is NOT implemented (typed [OggDecodeError.Unsupported];
 *    libvorbis-encoded tracks use floor1 — verified only on
 *    synthetic encodes in this lane, real bake headers UNTESTED).
 *  - Acceptance on real bake tracks is UNTESTED in-lane
 *    (payload rule): reference tolerance on the baked Hodges
 *    tracks, gapless loop exactness, and CPU budget on
 *    BLU B160V + Moto G remain device/laptop legs. A bake the
 *    decoder refuses degrades to classic-full, never silence.
 *  - No seeking, no chained-stream support, no Opus/FLAC-in-Ogg,
 *    no resampling: a track whose sample rate differs from the
 *    engine rate refuses at start (fail-closed to classic).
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
    /** Well-formed stream using a feature this stage refuses
     *  (e.g. floor0, >2 channels at the deck seam). */
    data class Unsupported(val why: String) : OggDecodeError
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
    // floor 1 class structure, indexed by class number (0..maxClass);
    val classDims: IntArray = IntArray(0),
    val classSubclasses: IntArray = IntArray(0),
    /** Master book per class, -1 when subclasses == 0. */
    val classMasterBooks: IntArray = IntArray(0),
    /** subclassBooks[class][subclass] = book index or -1. */
    val subclassBooks: Array<IntArray> = emptyArray(),
    // floor 0 parameters (retained for a future floor0 stage)
    val floor0Rate: Int = 0,
    val floor0BarkMapSize: Int = 0,
    val floor0AmplitudeBits: Int = 0,
    val floor0AmplitudeOffset: Int = 0,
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
            // float32_unpack can yield Inf/huge values; residue
            // amplitudes are ~unity, anything else is malformed
            // and would NaN the whole PCM block.
            if (!minimum.isFinite() || !delta.isFinite() ||
                kotlin.math.abs(minimum) > 1e4f ||
                kotlin.math.abs(delta) > 1e4f) {
                fail("lookup minimum/delta $minimum/$delta")
            }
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
                val rate = r.need(16, "floor0 rate").toInt()
                val bark = r.need(16, "floor0 bark map size").toInt()
                val ampBits = r.need(6, "floor0 amplitude bits").toInt()
                val ampOff = r.need(8, "floor0 amplitude offset").toInt()
                val books = IntArray(r.need(4, "floor0 book count").toInt() + 1) {
                    val b = r.need(8, "floor0 book").toInt()
                    if (b >= bookCount) fail("floor0 book $b out of range")
                    b
                }
                VorbisFloor(0, 0, IntArray(0), 0, 0, IntArray(0), order, books,
                    floor0Rate = rate, floor0BarkMapSize = bark,
                    floor0AmplitudeBits = ampBits,
                    floor0AmplitudeOffset = ampOff)
            }
            1 -> {
                val partitions = r.need(5, "floor1 partitions").toInt()
                val classes = IntArray(partitions) {
                    r.need(4, "floor1 partition class").toInt()
                }
                val maxClass = classes.maxOrNull() ?: -1
                val classDims = IntArray(maxClass + 1)
                val classSubclasses = IntArray(maxClass + 1)
                val classMasterBooks = IntArray(maxClass + 1) { -1 }
                val subclassBooks = Array(maxClass + 1) { IntArray(0) }
                // Spec: class structure is present for every class
                // 0..maximum_class. (Round-3 parser skipped class 0;
                // that misparses real libvorbis setups — verified
                // round-4 against a synthetic libvorbis encode,
                // framing bit aligns only with class 0 included.)
                for (c in 0..maxClass) {
                    classDims[c] = r.need(3, "floor1 class dimensions").toInt() + 1
                    val subclasses = r.need(2, "floor1 subclasses").toInt()
                    classSubclasses[c] = subclasses
                    if (subclasses != 0) {
                        val master = r.need(8, "floor1 master book").toInt()
                        if (master >= bookCount) {
                            fail("floor1 master book $master out of range")
                        }
                        classMasterBooks[c] = master
                    }
                    subclassBooks[c] = IntArray(1 shl subclasses) {
                        val b = r.need(8, "floor1 subclass book").toInt() - 1
                        if (b >= bookCount) fail("floor1 book $b out of range")
                        b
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
                    xs.toIntArray(), 0, IntArray(0),
                    classDims, classSubclasses, classMasterBooks,
                    subclassBooks)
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

// ---------------------------------------------------------------- audio stage

/**
 * Huffman decode tree for one codebook, built from the setup
 * codeword lengths (Vorbis I spec, codebook decode): codewords
 * are assigned in entry order, each entry taking the smallest
 * available code of its length that conflicts with no earlier
 * codeword (unused entries have length 0); codeword bits are
 * read root-first from the LSB-first bit stream. This is NOT
 * grouped-by-length canonical assignment — that misdecodes real
 * streams (verified round-4: entry-order assignment decodes
 * synthetic libvorbis encodes sample-exact vs reference, grouped
 * canonical produces garbage). Returns -1 on underflow / invalid
 * code instead of throwing; residue decode treats that as the
 * spec's packet-end truncation, floor decode as an unused floor.
 */
internal class HuffmanTree private constructor(
    private val child0: IntArray,
    private val child1: IntArray,
    private val entryAt: IntArray,
) {
    fun decode(r: VorbisBitReader): Int {
        var node = 0
        while (true) {
            val e = entryAt[node]
            if (e >= 0) return e
            val bit = r.readBit()
            if (bit < 0) return -1
            node = if (bit == 0) child0[node] else child1[node]
            if (node < 0) return -1
        }
    }

    companion object {
        /** Null when lengths are overfull / no code is available. */
        fun build(lengths: IntArray): HuffmanTree? {
            val maxLen = lengths.maxOrNull() ?: 0
            if (maxLen == 0 || maxLen > 32) return null
            val c0 = ArrayList<Int>(); val c1 = ArrayList<Int>()
            val ent = ArrayList<Int>(); val full = ArrayList<Boolean>()
            fun newNode(): Int {
                c0 += -1; c1 += -1; ent += -1; full += false
                return ent.size - 1
            }
            newNode()
            // Smallest available code of length [len]: depth-first,
            // 0-branch first, pruning leaf/full subtrees. A node at
            // the target depth is assignable only with no descendant
            // leaf. [path] collects node indices root..leaf.
            fun find(node: Int, depth: Int, len: Int, path: ArrayList<Int>): Boolean {
                if (ent[node] >= 0 || full[node]) return false
                if (depth == len) {
                    if (c0[node] >= 0 || c1[node] >= 0) return false
                    path += node
                    return true
                }
                for (bit in 0..1) {
                    var child = if (bit == 0) c0[node] else c1[node]
                    if (child < 0) {
                        child = newNode()
                        if (bit == 0) c0[node] = child else c1[node] = child
                    }
                    path += node
                    if (find(child, depth + 1, len, path)) return true
                    path.removeAt(path.size - 1)
                }
                return false
            }
            for (e in lengths.indices) {
                val len = lengths[e]
                if (len == 0) continue
                val path = ArrayList<Int>()
                if (!find(0, 0, len, path)) return null
                ent[path.last()] = e
                // Refresh full flags leaf-to-root along the path.
                for (node in path.asReversed()) {
                    val a = c0[node]; val b = c1[node]
                    full[node] = ent[node] >= 0 ||
                        (a >= 0 && b >= 0 && full[a] && full[b])
                }
            }
            return HuffmanTree(c0.toIntArray(), c1.toIntArray(), ent.toIntArray())
        }
    }
}

/** One decoded audio packet's emitted PCM (interleaved by channel). */
class DecodedBlock(
    val pcm: FloatArray,
    val frames: Int,
    val channels: Int,
    val blockSize: Int,
    val mode: Int,
)

/**
 * FFT IMDCT (round 5, replacing the naive O(n^2) cosine sum).
 *
 * Computes exactly the round-4 transform
 *   out[i] = sum_{k=0}^{N/2-1} X[k] cos(2pi/N (i+0.5+N/4)(k+0.5))
 * for block size N (power of two), factored as one length-N
 * complex FFT: with theta_i = 2pi(i+0.5)/N + pi/2,
 * cos(theta_i (k+0.5)) = Re[exp(j theta_i/2) exp(j theta_i k)]
 * and exp(j theta_i k) = j^k exp(j pi k/N) exp(j 2pi k i/N), so
 * out[i] = Re[exp(j(pi(i+0.5)/N + pi/4)) * S[i]] where S is the
 * unnormalized inverse DFT of B[k] = X[k] j^k exp(j pi k/N)
 * (k < N/2, zero above). Iterative radix-2 Cooley-Tukey in
 * double precision with per-block-size cached plans (bit
 * reversal, roots, pre/post twiddles, scratch); an all-zero
 * spectrum short-circuits. Verified sample-wise against the
 * naive sum on synthetic spectra in SovereignOggTest (max error
 * far below float PCM resolution); device CPU UNTESTED.
 * Clean-room: derived above from the transform definition; no
 * codec/DSP source read or copied. One instance per decoder —
 * scratch is not shared across threads.
 */
internal class FftImdct {
    private class Plan(val n: Int) {
        val rev = IntArray(n)
        val rootRe = DoubleArray(n / 2)
        val rootIm = DoubleArray(n / 2)
        val preRe = DoubleArray(n / 2)
        val preIm = DoubleArray(n / 2)
        val postRe = DoubleArray(n)
        val postIm = DoubleArray(n)
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        init {
            var bits = 0
            while ((1 shl bits) < n) bits++
            for (i in 0 until n) {
                var r = 0
                for (b in 0 until bits) {
                    if (i and (1 shl b) != 0) r = r or (1 shl (bits - 1 - b))
                }
                rev[i] = r
            }
            for (k in 0 until n / 2) {
                val a = 2.0 * Math.PI * k / n
                rootRe[k] = Math.cos(a); rootIm[k] = Math.sin(a)
                val pre = Math.PI * k / n
                preRe[k] = Math.cos(pre); preIm[k] = Math.sin(pre)
            }
            for (i in 0 until n) {
                val a = Math.PI * (i + 0.5) / n + Math.PI / 4.0
                postRe[i] = Math.cos(a); postIm[i] = Math.sin(a)
            }
        }
    }

    private val plans = HashMap<Int, Plan>()

    /** Unwindowed IMDCT of [spectrum] (size blockSize/2) into [out]. */
    fun transform(spectrum: FloatArray, blockSize: Int, out: FloatArray) {
        require(blockSize >= 64 && blockSize and (blockSize - 1) == 0) {
            "blockSize $blockSize"
        }
        val n = blockSize
        val m = n / 2
        var any = false
        for (k in 0 until m) if (spectrum[k] != 0f) { any = true; break }
        if (!any) { out.fill(0f, 0, n); return }
        val plan = plans.getOrPut(n) { Plan(n) }
        val re = plan.re; val im = plan.im
        // B[k] = X[k] * j^k * exp(j pi k/N), bit-reversed into FFT input.
        for (k in 0 until n) {
            val dst = plan.rev[k]
            if (k >= m) { re[dst] = 0.0; im[dst] = 0.0; continue }
            val x = spectrum[k].toDouble()
            val c = plan.preRe[k]; val s = plan.preIm[k]
            // Multiply exp(j pi k/N) by j^k (cycle 1, j, -1, -j).
            val (br, bi) = when (k and 3) {
                0 -> c to s
                1 -> -s to c
                2 -> -c to -s
                else -> s to -c
            }
            re[dst] = x * br; im[dst] = x * bi
        }
        // Iterative radix-2 inverse DFT (positive exponent, unnormalized).
        var len = 2
        while (len <= n) {
            val half = len / 2
            val step = n / len
            var base = 0
            while (base < n) {
                for (j in 0 until half) {
                    val wr = plan.rootRe[j * step]
                    val wi = plan.rootIm[j * step]
                    val a = base + j
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
                base += len
            }
            len = len shl 1
        }
        for (i in 0 until n) {
            out[i] = (plan.postRe[i] * re[i] - plan.postIm[i] * im[i]).toFloat()
        }
    }
}

/**
 * Vorbis audio decoder: opens a stream (demux + all three headers),
 * then decodes audio packets to interleaved PCM frames.
 *
 * Emission model (spec overlap-add): the first packet primes the
 * overlap state and emits 0 frames; each later packet emits
 * (prevBlockSize + blockSize) / 4 frames (the overlap region);
 * [flush] emits the final windowed tail, trimmed so total emitted
 * frames never exceed the stream granule total when known.
 * [rewind] resets cursor + overlap + emitted count for looping.
 *
 * Floor1 + residue 0/1/2 + inverse coupling are implemented;
 * floor0 packets return typed [OggDecodeError.Unsupported].
 * IMDCT is the FFT form ([FftImdct]); device CPU UNTESTED.
 */
class SovereignVorbisDecoder private constructor(
    val headers: VorbisHeaders,
    val stream: OggStreamInfo,
    private val audioPackets: List<OggPacket>,
) {
    var packetCursor: Int = 0; private set
    var loops: Int = 0; private set
    var emittedFrames: Long = 0; private set
    val audioPacketCount: Int get() = audioPackets.size
    val atEnd: Boolean get() = packetCursor >= audioPackets.size

    private val channels = headers.id.channels
    private val trees: List<HuffmanTree?> =
        headers.setup.codebooks.map { HuffmanTree.build(it.codewordLengths) }
    // Per-floor1 precomputation: X-sorted point order + neighbours.
    private class Floor1Plan(
        val sorted: IntArray, val low: IntArray, val high: IntArray,
    )
    private val floorPlans: List<Floor1Plan?> = headers.setup.floors.map { f ->
        if (f.type != 1) null else {
            val n = f.xList.size
            val low = IntArray(n) { -1 }; val high = IntArray(n) { -1 }
            for (i in 2 until n) {
                for (j in 0 until i) {
                    if (f.xList[j] < f.xList[i] &&
                        (low[i] < 0 || f.xList[j] > f.xList[low[i]])) low[i] = j
                    if (f.xList[j] > f.xList[i] &&
                        (high[i] < 0 || f.xList[j] < f.xList[high[i]])) high[i] = j
                }
            }
            Floor1Plan(
                (0 until n).sortedBy { f.xList[it] }.toIntArray(), low, high)
        }
    }
    private val fftImdct = FftImdct()
    private val windowTables = HashMap<Int, FloatArray>()

    private var prevWindowed: Array<FloatArray>? = null
    private var prevBlockSize = 0
    private var flushed = false

    fun rewind() {
        packetCursor = 0
        prevWindowed = null
        prevBlockSize = 0
        emittedFrames = 0
        flushed = false
        loops++
    }

    /**
     * Why this stream cannot be fully decoded by this stage, or
     * null when every mode's mapping uses supported features.
     * Deck start checks this so a floor0 track refuses up front
     * (router fallback) instead of dying mid-track.
     */
    fun unsupportedReason(): String? {
        for (mode in headers.setup.modes) {
            val m = headers.setup.mappings[mode.mapping]
            for (s in 0 until m.submaps) {
                val f = headers.setup.floors[m.submapFloor[s]]
                if (f.type != 1) return "floor type ${f.type} not implemented"
            }
        }
        for ((i, t) in trees.withIndex()) {
            if (t == null) return "codebook $i has no usable Huffman tree"
        }
        return null
    }

    private fun decodeBook(book: Int, r: VorbisBitReader): Int =
        trees.getOrNull(book)?.decode(r) ?: -1

    /** Expand one VQ entry element-wise into [out] at [base]+j*[stride], adding. */
    private fun expandEntry(
        book: VorbisCodebook, entry: Int,
        out: FloatArray, base: Int, stride: Int, limit: Int,
    ) {
        var last = 0f
        if (book.lookupType == 1) {
            val values = VorbisHeaderParser.lookup1Values(
                book.entries, book.dimensions)
            var divisor = 1
            for (j in 0 until book.dimensions) {
                val off = (entry / divisor) % values
                var v = book.multiplicands[off] * book.lookupDelta +
                    book.lookupMinimum
                if (book.lookupSequenceP && j > 0) v += last
                if (!v.isFinite()) v = 0f
                last = v
                val at = base + j * stride
                if (at in 0 until limit) out[at] += v
                divisor *= values
            }
        } else if (book.lookupType == 2) {
            for (j in 0 until book.dimensions) {
                var v = book.multiplicands[entry * book.dimensions + j] *
                    book.lookupDelta + book.lookupMinimum
                if (book.lookupSequenceP && j > 0) v += last
                if (!v.isFinite()) v = 0f
                last = v
                val at = base + j * stride
                if (at in 0 until limit) out[at] += v
            }
        }
    }

    // ---- floor1 ------------------------------------------------------

    private fun renderPoint(x0: Int, y0: Int, x1: Int, y1: Int, x: Int): Int {
        val dy = y1 - y0
        val adx = x1 - x0
        if (adx == 0) return y0
        val off = (kotlin.math.abs(dy).toLong() * (x - x0) / adx).toInt()
        return if (dy < 0) y0 - off else y0 + off
    }

    private fun inverseDb(index: Int): Float {
        val i = index.coerceIn(0, 255)
        // Spec floor1 inverse-dB table: 10^((i - 255) * 7 / 256)
        // (140 dB span over the 256-entry table, unity at i = 255).
        // Verified black-box: spectrum ratio vs reference MDCT is
        // exactly 4/blockSize with this table (round-4 lane).
        return Math.pow(10.0, (i - 255) * 7.0 / 256.0).toFloat()
    }

    /** Bresenham line of dB indices into [out] as linear amplitudes. */
    private fun renderLine(
        x0: Int, y0: Int, x1: Int, y1: Int, out: FloatArray, limit: Int,
    ) {
        val adx = x1 - x0
        if (adx <= 0) return
        val dy = y1 - y0
        val base = dy / adx
        val sy = if (dy < 0) base - 1 else base + 1
        val ady = kotlin.math.abs(dy) - kotlin.math.abs(base) * adx
        var err = 0
        var y = y0
        if (x0 < limit) out[x0] = inverseDb(y)
        for (x in x0 + 1 until x1) {
            err += ady
            if (err >= adx) { err -= adx; y += sy } else y += base
            if (x < limit) out[x] = inverseDb(y)
        }
    }

    /**
     * Decode a floor1 curve into [out] (size blockSize/2).
     * Returns true when the floor is nonzero (residue present).
     * Packet underflow anywhere in the floor = unused floor (spec).
     */
    private fun decodeFloor1(
        floorIdx: Int, r: VorbisBitReader, out: FloatArray,
    ): Boolean {
        out.fill(0f)
        val f = headers.setup.floors[floorIdx]
        val plan = floorPlans[floorIdx] ?: return false
        if (r.readBit() != 1) return false
        val range = when (f.multiplier) {
            1 -> 256; 2 -> 128; 3 -> 86; else -> 64
        }
        val yBits = vorbisIlog((range - 1).toLong())
        val values = f.xList.size
        val y = IntArray(values)
        val y0 = r.read(yBits); if (y0 < 0) return false
        val y1 = r.read(yBits); if (y1 < 0) return false
        y[0] = y0.toInt(); y[1] = y1.toInt()
        var offset = 2
        for (p in 0 until f.partitions) {
            val cls = f.partitionClasses[p]
            val cdim = f.classDims[cls]
            val cbits = f.classSubclasses[cls]
            var cval = 0
            if (cbits > 0) {
                cval = decodeBook(f.classMasterBooks[cls], r)
                if (cval < 0) return false
            }
            val csub = (1 shl cbits) - 1
            for (j in 0 until cdim) {
                val book = f.subclassBooks[cls][cval and csub]
                cval = cval ushr cbits
                if (book >= 0) {
                    val v = decodeBook(book, r)
                    if (v < 0) return false
                    if (offset + j < values) y[offset + j] = v
                }
            }
            offset += cdim
        }
        // Curve computation: Y[2..] are deviations from the value
        // predicted by the already-decoded neighbours.
        val step2 = BooleanArray(values)
        step2[0] = true; if (values > 1) step2[1] = true
        for (i in 2 until values) {
            val lo = plan.low[i]; val hi = plan.high[i]
            if (lo < 0 || hi < 0) continue
            val predicted = renderPoint(
                f.xList[lo], y[lo], f.xList[hi], y[hi], f.xList[i])
            val d = y[i]
            if (d == 0) {
                y[i] = predicted
            } else {
                step2[lo] = true; step2[hi] = true; step2[i] = true
                val room = 2 * minOf(predicted, range - 1 - predicted)
                y[i] = when {
                    d <= room ->
                        if (d % 2 == 0) predicted + d / 2
                        else predicted - (d + 1) / 2
                    predicted <= range - 1 - predicted -> d
                    else -> (range - 1) - d
                }
            }
        }
        // Render flagged points in X order; fill the tail flat.
        val n = out.size
        var lx = 0
        var ly = y[plan.sorted[0]] * f.multiplier
        var hx = 0
        var hy = ly
        for (k in 1 until values) {
            val i = plan.sorted[k]
            if (!step2[i]) continue
            hx = f.xList[i]; hy = y[i] * f.multiplier
            renderLine(lx, ly, hx, hy, out, n)
            lx = hx; ly = hy
            if (hx >= n) break
        }
        if (hx < n) {
            val v = inverseDb(hy)
            for (x in hx until n) out[x] = v
        }
        return true
    }

    // ---- residue -----------------------------------------------------

    /** False on packet-end truncation (spec: stop, keep what decoded). */
    private fun decodeResiduePartition(
        bookIdx: Int, r: VorbisBitReader, vec: FloatArray,
        base: Int, partitionSize: Int, type: Int,
    ): Boolean {
        val book = headers.setup.codebooks[bookIdx]
        if (book.lookupType == 0) return false
        val limit = minOf(base + partitionSize, vec.size)
        if (type == 0) {
            val step = partitionSize / book.dimensions
            if (step <= 0) return false
            for (i in 0 until step) {
                val e = decodeBook(bookIdx, r)
                if (e < 0) return false
                expandEntry(book, e, vec, base + i, step, limit)
            }
        } else {
            var i = 0
            while (i < partitionSize) {
                val e = decodeBook(bookIdx, r)
                if (e < 0) return false
                expandEntry(book, e, vec, base + i, 1, limit)
                i += book.dimensions
            }
        }
        return true
    }

    private fun decodeResidue(
        resIdx: Int, r: VorbisBitReader,
        vecs: Array<FloatArray>, doNotDecode: BooleanArray, n: Int,
    ) {
        val res = headers.setup.residues[resIdx]
        val actualSize = if (res.type == 2) vecs[0].size else n
        // Type 2 carries one interleaved vector in vecs[0] sized
        // channels*n; begin/end are already in that interleaved scale.
        val end = minOf(res.end, actualSize)
        val begin = minOf(res.begin, end)
        val partitions = (end - begin) / res.partitionSize
        if (partitions <= 0) return
        val classBook = headers.setup.codebooks[res.classBook]
        val classwords = classBook.dimensions
        val vecCount = if (res.type == 2) 1 else vecs.size
        val classifications = Array(vecCount) {
            IntArray(partitions + classwords)
        }
        for (stage in 0..7) {
            var partitionCount = 0
            while (partitionCount < partitions) {
                if (stage == 0) {
                    for (ch in 0 until vecCount) {
                        if (doNotDecode[ch]) continue
                        var entry = decodeBook(res.classBook, r)
                        if (entry < 0) return
                        for (i in classwords - 1 downTo 0) {
                            classifications[ch][partitionCount + i] =
                                entry % res.classifications
                            entry /= res.classifications
                        }
                    }
                }
                for (i in 0 until classwords) {
                    if (partitionCount >= partitions) break
                    for (ch in 0 until vecCount) {
                        if (doNotDecode[ch]) continue
                        val cls = classifications[ch][partitionCount]
                        if (res.cascade[cls] and (1 shl stage) == 0) continue
                        val book = res.books[cls][stage]
                        if (book < 0) continue
                        val ok = decodeResiduePartition(
                            book, r, vecs[ch],
                            begin + partitionCount * res.partitionSize,
                            res.partitionSize, res.type)
                        if (!ok) return
                    }
                    partitionCount++
                }
            }
        }
    }

    // ---- IMDCT + window ----------------------------------------------

    private fun window(blockSize: Int): FloatArray =
        windowTables.getOrPut(blockSize) {
            // Vorbis window slope, length blockSize/2:
            // w(i) = sin(pi/2 * sin^2((i+0.5) * pi / blockSize))
            FloatArray(blockSize / 2) { i ->
                val s = Math.sin((i + 0.5) * Math.PI / blockSize)
                Math.sin(Math.PI / 2 * s * s).toFloat()
            }
        }

    /**
     * Windowed IMDCT of one channel spectrum (size blockSize/2)
     * into [out] (size blockSize). [prevLong]/[nextLong] select the
     * slope lengths: a short neighbour centres a short slope in
     * that half, with zeros outside it (spec window shape).
     */
    private fun imdctWindow(
        spectrum: FloatArray, blockSize: Int,
        prevLong: Boolean, nextLong: Boolean, out: FloatArray,
    ) {
        val n = blockSize / 2
        // Spectrum is normalized (4/blockSize vs raw MDCT), so the
        // IMDCT itself carries unit scale (verified vs reference
        // decode on synthetic encodes, round-4 lane; FFT form
        // verified vs the naive sum, round-5 lane).
        fftImdct.transform(spectrum, blockSize, out)
        val longWin = window(blockSize)
        val shortSize = headers.id.blockSize0
        val shortWin = window(shortSize)
        // Left half.
        if (prevLong || blockSize == shortSize) {
            for (i in 0 until n) out[i] *= longWin[i]
        } else {
            val start = blockSize / 4 - shortSize / 4
            for (i in 0 until blockSize) {
                if (i < start) out[i] = 0f
                else if (i < start + shortSize / 2) {
                    out[i] *= shortWin[i - start]
                } else break
            }
        }
        // Right half (mirror slope).
        if (nextLong || blockSize == shortSize) {
            for (i in 0 until n) out[n + i] *= longWin[n - 1 - i]
        } else {
            val start = n + blockSize / 4 - shortSize / 4
            for (i in start until blockSize) {
                val j = i - start
                out[i] = if (j < shortSize / 2) {
                    out[i] * shortWin[shortSize / 2 - 1 - j]
                } else 0f
            }
        }
    }

    // ---- packet decode -------------------------------------------------

    /**
     * Decode the next audio packet. Emitted frames are the overlap
     * with the previous packet (0 for the priming first packet).
     */
    fun decodeNextPacket(): OggDecodeResult<DecodedBlock> {
        if (atEnd) return err(OggDecodeError.EndOfStream)
        val pkt = audioPackets[packetCursor]
        val r = VorbisBitReader(pkt.bytes)
        if (r.readBit() != 0) {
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
        val mode = modes[modeNumber]
        val blockSize = if (mode.blockFlag) headers.id.blockSize1
            else headers.id.blockSize0
        val n = blockSize / 2
        // Long blocks carry previous/next window flags (1 = long).
        var prevLong = true
        var nextLong = true
        if (mode.blockFlag && headers.id.blockSize0 != headers.id.blockSize1) {
            prevLong = r.readBit() == 1
            nextLong = r.readBit() == 1
        }
        val mapping = headers.setup.mappings[mode.mapping]

        // Floors, channel order.
        val floorCurves = Array(channels) { FloatArray(n) }
        val noResidue = BooleanArray(channels)
        for (ch in 0 until channels) {
            val sub = mapping.mux[ch]
            val floorIdx = mapping.submapFloor[sub]
            if (headers.setup.floors[floorIdx].type != 1) {
                return err(OggDecodeError.Unsupported(
                    "floor type ${headers.setup.floors[floorIdx].type} " +
                        "not implemented"))
            }
            noResidue[ch] = !decodeFloor1(floorIdx, r, floorCurves[ch])
        }
        // Coupling: a nonzero partner forces residue decode of both.
        for (s in 0 until mapping.couplingSteps) {
            val m = mapping.couplingMagnitude[s]
            val a = mapping.couplingAngle[s]
            if (!noResidue[m] || !noResidue[a]) {
                noResidue[m] = false; noResidue[a] = false
            }
        }
        // Residues, per submap.
        val residueVecs = Array(channels) { FloatArray(n) }
        for (sub in 0 until mapping.submaps) {
            val chans = (0 until channels).filter { mapping.mux[it] == sub }
            if (chans.isEmpty()) continue
            val resIdx = mapping.submapResidue[sub]
            val res = headers.setup.residues[resIdx]
            if (res.type == 2) {
                val interleaved = FloatArray(n * chans.size)
                val allUnused = chans.all { noResidue[it] }
                decodeResidue(resIdx, r, arrayOf(interleaved),
                    booleanArrayOf(allUnused), n)
                for ((ci, ch) in chans.withIndex()) {
                    for (i in 0 until n) {
                        residueVecs[ch][i] = interleaved[i * chans.size + ci]
                    }
                }
            } else {
                val vecs = Array(chans.size) { residueVecs[chans[it]] }
                val dnd = BooleanArray(chans.size) { noResidue[chans[it]] }
                decodeResidue(resIdx, r, vecs, dnd, n)
            }
        }
        // Inverse coupling, reverse step order.
        for (s in mapping.couplingSteps - 1 downTo 0) {
            val mv = residueVecs[mapping.couplingMagnitude[s]]
            val av = residueVecs[mapping.couplingAngle[s]]
            for (i in 0 until n) {
                val m = mv[i]; val a = av[i]
                if (m > 0f) {
                    if (a > 0f) { mv[i] = m; av[i] = m - a }
                    else { av[i] = m; mv[i] = m + a }
                } else {
                    if (a > 0f) { mv[i] = m; av[i] = m + a }
                    else { av[i] = m; mv[i] = m - a }
                }
            }
        }
        // Dot product + IMDCT/window per channel.
        val windowed = Array(channels) { FloatArray(blockSize) }
        for (ch in 0 until channels) {
            val spectrum = FloatArray(n)
            if (!noResidue[ch]) {
                for (i in 0 until n) {
                    spectrum[i] = floorCurves[ch][i] * residueVecs[ch][i]
                }
            }
            imdctWindow(spectrum, blockSize, prevLong, nextLong, windowed[ch])
        }
        packetCursor++

        // Overlap-add against the previous packet.
        val prev = prevWindowed
        val prevSize = prevBlockSize
        prevWindowed = windowed
        prevBlockSize = blockSize
        if (prev == null) {
            return OggDecodeResult.Ok(
                DecodedBlock(FloatArray(0), 0, channels, blockSize, modeNumber))
        }
        var frames = (prevSize + blockSize) / 4
        frames = capFrames(frames)
        val pcm = FloatArray(frames * channels)
        val currOffset = blockSize / 2 - (prevSize + blockSize) / 4
        for (i in 0 until frames) {
            for (ch in 0 until channels) {
                // Prev support ends prevSize/2 into the hop when the
                // current block is longer; curr support starts late
                // when it is shorter. Guard both sides.
                var v = if (i < prevSize / 2) prev[ch][prevSize / 2 + i] else 0f
                val ci = currOffset + i
                if (ci in 0 until blockSize) v += windowed[ch][ci]
                pcm[i * channels + ch] = v
            }
        }
        emittedFrames += frames
        return OggDecodeResult.Ok(
            DecodedBlock(pcm, frames, channels, blockSize, modeNumber))
    }

    private fun capFrames(frames: Int): Int {
        val total = stream.lastGranule
        if (total <= 0) return frames
        val remaining = total - emittedFrames
        return when {
            remaining <= 0 -> 0
            remaining < frames -> remaining.toInt()
            else -> frames
        }
    }

    /**
     * Emit the final windowed tail after the last packet, trimmed
     * to the granule total when known. Empty when already flushed
     * or no packet was decoded. Splice discontinuity on loop is
     * possible (encoder start/end padding); gapless loop UNTESTED.
     */
    fun flush(): DecodedBlock {
        val prev = prevWindowed
        if (flushed || prev == null) {
            return DecodedBlock(FloatArray(0), 0, channels, prevBlockSize, -1)
        }
        flushed = true
        var frames = prevBlockSize / 2
        frames = capFrames(frames)
        val pcm = FloatArray(frames * channels)
        for (i in 0 until frames) {
            for (ch in 0 until channels) {
                pcm[i * channels + ch] = prev[ch][prevBlockSize / 2 + i]
            }
        }
        emittedFrames += frames
        return DecodedBlock(pcm, frames, channels, prevBlockSize, -1)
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
 * [PullDeckPlayer] adapter: Deck A live player (round 5,
 * replacing MediaPlayer). Bytes come only from the baked-pack
 * catalog handed in at construction — no BYO/import surface.
 *
 * Fail-closed [start]: refuses (typed [lastRefusal], router
 * slews to classic-full) on missing lump, unsupported feature
 * (floor0, >2 channels, unusable codebook), sample-rate
 * mismatch against [expectedSampleRate] (0 = accept any, for
 * standalone/test use; production passes the engine rate — no
 * resampler exists), or a decode error / zero-frame track found
 * while priming the first PCM block. Priming at start means a
 * track that cannot produce audio never reports playing.
 * [renderInto] sums decoded PCM into the caller's interleaved
 * stereo buffer at the caller's gain (the router's stream
 * render gain; the stored [setGain] scalar is not applied
 * twice). A mid-track decode error stops the deck, sets
 * [lastRefusal] and [failed]; [AudioEngine.render] forwards
 * that to DeckRouter.markStreamFailed. Natural end-of-track
 * sets neither.
 */
class SovereignOggDeckPlayer(
    private val catalog: BakedMusicCatalog,
    private val expectedSampleRate: Int = 0,
) : PullDeckPlayer {

    var lastRefusal: OggDecodeError? = null; private set
    var gain: Double = 0.0; private set
    var paused: Boolean = false; private set
    override var sampleRate: Int = 0; private set
    override var failed: Boolean = false; private set
    private var decoder: SovereignVorbisDecoder? = null
    private var loop: Boolean = false
    private var pending: FloatArray = FloatArray(0)
    private var pendingChannels: Int = 2
    private var pendingAt: Int = 0
    private var exhausted: Boolean = false

    override var playing: Boolean = false; private set
    override var lumpName: String? = null; private set

    override fun start(lump: String, loop: Boolean): Boolean {
        stop()
        // No stale rate/failure from a previous track may leak
        // into a refused start (engine checks rate only while
        // playing, but the contract is 0/false before start).
        failed = false
        sampleRate = 0
        val bytes = catalog.bytes(lump)
        if (bytes == null || !catalog.isAvailable(lump)) {
            lastRefusal = OggDecodeError.BadPacketSequence(
                "lump $lump not in baked catalog")
            return false
        }
        return when (val opened = SovereignVorbisDecoder.open(bytes)) {
            is OggDecodeResult.Err -> { lastRefusal = opened.error; false }
            is OggDecodeResult.Ok -> {
                val dec = opened.value
                val unsupported = dec.unsupportedReason()
                when {
                    dec.audioPacketCount == 0 -> {
                        lastRefusal = OggDecodeError.BadPacketSequence(
                            "lump $lump has no audio packets")
                        false
                    }
                    dec.headers.id.channels > 2 -> {
                        lastRefusal = OggDecodeError.Unsupported(
                            "${dec.headers.id.channels} channels at deck seam")
                        false
                    }
                    unsupported != null -> {
                        lastRefusal = OggDecodeError.Unsupported(unsupported)
                        false
                    }
                    expectedSampleRate > 0 &&
                        dec.headers.id.sampleRate != expectedSampleRate -> {
                        lastRefusal = OggDecodeError.Unsupported(
                            "sample rate ${dec.headers.id.sampleRate} != " +
                                "engine $expectedSampleRate (no resampler)")
                        false
                    }
                    else -> {
                        decoder = dec
                        this.loop = loop
                        lumpName = lump.uppercase()
                        sampleRate = dec.headers.id.sampleRate
                        lastRefusal = null
                        failed = false
                        playing = true
                        // Prime: decode to first PCM now so a
                        // corrupt/zero-frame track refuses here
                        // (classic fallback this map) instead of
                        // dying silently on the first render block.
                        if (refill()) {
                            true
                        } else {
                            if (lastRefusal == null) {
                                lastRefusal =
                                    OggDecodeError.BadPacketSequence(
                                        "lump $lump produced no PCM frames")
                            }
                            val refusal = lastRefusal
                            stop()
                            lastRefusal = refusal
                            false
                        }
                    }
                }
            }
        }
    }

    override fun stop() {
        playing = false
        lumpName = null
        decoder = null
        pending = FloatArray(0)
        pendingAt = 0
        exhausted = false
    }

    override fun setGain(gain: Double) {
        this.gain = if (gain.isFinite()) gain.coerceIn(0.0, 1.0) else 0.0
    }

    override fun setPaused(paused: Boolean) {
        this.paused = paused
    }

    /** Parsed decoder from the last start attempt, if it opened. */
    fun openedDecoder(): SovereignVorbisDecoder? = decoder

    /** Refill [pending] from the decoder; false when truly done. */
    private fun refill(): Boolean {
        val dec = decoder ?: return false
        var rewound = false
        while (true) {
            if (!dec.atEnd) {
                when (val r = dec.decodeNextPacket()) {
                    is OggDecodeResult.Err -> {
                        lastRefusal = r.error
                        failed = true
                        playing = false
                        return false
                    }
                    is OggDecodeResult.Ok -> {
                        if (r.value.frames > 0) {
                            pending = r.value.pcm
                            pendingChannels = r.value.channels
                            pendingAt = 0
                            return true
                        }
                        // priming packet: keep decoding
                    }
                }
            } else {
                val tail = dec.flush()
                if (tail.frames > 0) {
                    pending = tail.pcm
                    pendingChannels = tail.channels
                    pendingAt = 0
                    return true
                }
                if (loop && !rewound) {
                    // One rewind per refill: a zero-frame track
                    // must terminate, never spin the render thread.
                    rewound = true
                    dec.rewind()
                    continue
                }
                exhausted = true
                playing = false
                return false
            }
        }
    }

    /**
     * Pull render: sum up to [frames] stereo frames into [out]
     * (interleaved L/R) scaled by [gain]. Mono duplicates to both
     * channels. Returns frames written; 0 when paused/stopped/done.
     * Never fabricates audio: short return means end of track.
     */
    override fun renderInto(out: FloatArray, frames: Int, gain: Double): Int {
        if (!playing || paused || frames <= 0) return 0
        // Never write past the caller's buffer, and a short
        // buffer must advance pending exactly by frames written
        // (no duplicated audio on the next call). NaN gain = 0.
        val frames = minOf(frames, out.size / 2)
        val gain = if (gain.isFinite()) gain.coerceIn(0.0, 1.0) else 0.0
        if (frames <= 0) return 0
        var written = 0
        while (written < frames) {
            if (pendingAt >= pending.size / pendingChannels) {
                if (exhausted || !refill()) break
            }
            val avail = pending.size / pendingChannels - pendingAt
            val take = minOf(avail, frames - written)
            for (i in 0 until take) {
                val src = (pendingAt + i) * pendingChannels
                val dst = (written + i) * 2
                val l = pending[src]
                val rgt = if (pendingChannels > 1) pending[src + 1] else l
                if (l.isFinite()) out[dst] += (l * gain).toFloat()
                if (rgt.isFinite()) out[dst + 1] += (rgt * gain).toFloat()
            }
            pendingAt += take
            written += take
        }
        return written
    }
}
