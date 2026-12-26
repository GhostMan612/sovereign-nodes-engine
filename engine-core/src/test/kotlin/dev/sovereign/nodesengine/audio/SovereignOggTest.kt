package dev.sovereign.nodesengine.audio

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Lane01 round-4 audio stage + round-5 AudioEngine wiring,
 * FFT IMDCT and true-peak bus (base 0d7dac1).
 * Synthetic/original vectors only — every byte below is built by the
 * writers in this file from the documented Ogg (RFC 3533) and Vorbis
 * I bit layouts. No music payload, no copied codec vectors.
 */
class SovereignOggTest {

    // ---- synthetic writers -------------------------------------------

    /** LSB-first bit writer, mirror of the Vorbis bitpacking rule. */
    private class BitWriter {
        private val bytes = ArrayList<Byte>()
        private var cur = 0
        private var used = 0
        fun write(value: Long, bits: Int): BitWriter {
            for (i in 0 until bits) {
                if ((value ushr i) and 1L == 1L) cur = cur or (1 shl used)
                used++
                if (used == 8) { bytes += cur.toByte(); cur = 0; used = 0 }
            }
            return this
        }
        fun finish(): ByteArray {
            if (used > 0) { bytes += cur.toByte(); cur = 0; used = 0 }
            return ByteArray(bytes.size) { bytes[it] }
        }
    }

    private fun page(
        segments: List<ByteArray>, seq: Int, granule: Long,
        type: Int = 0, serial: Int = 0x1234, corruptCrc: Boolean = false,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("OggS".toByteArray(Charsets.US_ASCII))
        out.write(0); out.write(type)
        for (i in 0..7) out.write(((granule shr (8 * i)) and 0xFF).toInt())
        for (i in 0..3) out.write((serial shr (8 * i)) and 0xFF)
        for (i in 0..3) out.write((seq shr (8 * i)) and 0xFF)
        out.write(ByteArray(4))
        out.write(segments.size)
        segments.forEach { out.write(it.size) }
        segments.forEach { out.write(it) }
        val bytes = out.toByteArray()
        var crc = OggProbe.crc(bytes, 0, bytes.size)
        if (corruptCrc) crc = crc xor 1
        for (i in 0..3) bytes[22 + i] = (crc shr (8 * i)).toByte()
        return bytes
    }

    /** Lace one packet into segments (255-runs + terminator). */
    private fun lace(packet: ByteArray): List<ByteArray> {
        val segs = ArrayList<ByteArray>()
        var at = 0
        while (packet.size - at >= 255) {
            segs += packet.copyOfRange(at, at + 255); at += 255
        }
        segs += packet.copyOfRange(at, packet.size)
        return segs
    }

    private fun vorbisId(channels: Int = 2, rate: Int = 44100): ByteArray {
        val p = ByteArray(30)
        p[0] = 1
        "vorbis".toByteArray(Charsets.US_ASCII).copyInto(p, 1)
        p[11] = channels.toByte()
        for (i in 0..3) p[12 + i] = (rate shr (8 * i)).toByte()
        p[28] = 0xB8.toByte() // blocksize0 = 2^8, blocksize1 = 2^11
        p[29] = 1
        return p
    }

    private fun vorbisComment(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(3); out.write("vorbis".toByteArray(Charsets.US_ASCII))
        fun text(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            for (i in 0..3) out.write((b.size shr (8 * i)) and 0xFF)
            out.write(b)
        }
        text("lane06-synthetic")
        for (i in 0..3) out.write((1 shr (8 * i)) and 0xFF)
        text("TITLE=synthetic")
        out.write(1) // framing bit
        return out.toByteArray()
    }

    /**
     * Minimal valid setup, built field-by-field from the spec layout:
     * 1 codebook (dim 2, 4 entries, ordered lengths all 2, lookup 0),
     * 1 time, 1 floor1, 1 residue2, 1 mapping, 2 modes.
     */
    private fun vorbisSetup(
        framingBit: Long = 1,
        codebookSync: Long = 0x564342,
        mappingReserved: Long = 0,
    ): ByteArray {
        val w = BitWriter()
        w.write(0, 8)                       // codebooks - 1
        w.write(codebookSync, 24)
        w.write(2, 16)                      // dimensions
        w.write(4, 24)                      // entries
        w.write(1, 1)                       // ordered
        w.write(1, 5)                       // first length - 1 (= 2)
        w.write(4, 3)                       // run count, ilog(4) = 3 bits
        w.write(0, 4)                       // lookup type 0
        w.write(0, 6)                       // times - 1
        w.write(0, 16)                      // time value
        w.write(0, 6)                       // floors - 1
        w.write(1, 16)                      // floor type 1
        w.write(1, 5)                       // partitions
        w.write(1, 4)                       // partition class 1
        // class structure for classes 0..maximum_class (spec);
        // round-3 writer/parser skipped class 0, which misparses
        // real libvorbis setups (round-4 synthetic-encode check)
        w.write(0, 3)                       // class0 dims - 1 (= 1)
        w.write(0, 2)                       // class0 subclasses
        w.write(0, 8)                       // class0 subclass book + 1 (= none)
        w.write(0, 3)                       // class1 dims - 1 (= 1)
        w.write(0, 2)                       // class1 subclasses
        w.write(0, 8)                       // class1 subclass book + 1 (= none)
        w.write(0, 2)                       // multiplier - 1
        w.write(4, 4)                       // range bits
        w.write(8, 4)                       // one X value
        w.write(0, 6)                       // residues - 1
        w.write(2, 16)                      // residue type 2
        w.write(0, 24)                      // begin
        w.write(16, 24)                     // end
        w.write(3, 24)                      // partition size - 1
        w.write(0, 6)                       // classifications - 1
        w.write(0, 8)                       // class book
        w.write(1, 3)                       // cascade low (stage 0)
        w.write(0, 1)                       // cascade flag
        w.write(0, 8)                       // stage-0 book
        w.write(0, 6)                       // mappings - 1
        w.write(0, 16)                      // mapping type 0
        w.write(0, 1)                       // submaps flag
        w.write(0, 1)                       // coupling flag
        w.write(mappingReserved, 2)
        w.write(0, 8)                       // submap time config
        w.write(0, 8)                       // submap floor
        w.write(0, 8)                       // submap residue
        w.write(1, 6)                       // modes - 1 (= 2 modes)
        w.write(0, 1); w.write(0, 16); w.write(0, 16); w.write(0, 8)
        w.write(1, 1); w.write(0, 16); w.write(0, 16); w.write(0, 8)
        w.write(framingBit, 1)
        return byteArrayOf(5) +
            "vorbis".toByteArray(Charsets.US_ASCII) + w.finish()
    }

    /**
     * Audio packet: type bit 0 + mode bit; long mode adds prev/next
     * window flags; per channel a nonzero floor1 (Y0=Y1=140, the
     * partition Y is predicted because its subclass book is none);
     * residue classword 0 (residue book is lookup-0 in this minimal
     * setup, so residue truncates to zero spectrum by design).
     */
    private fun audioPacket(mode: Int): ByteArray {
        val w = BitWriter()
        w.write(0, 1)                       // packet type
        w.write(mode.toLong(), 1)           // mode (2 modes)
        if (mode == 1) { w.write(1, 1); w.write(1, 1) } // prev/next long
        repeat(2) {
            w.write(1, 1)                   // floor nonzero
            w.write(140, 8)                 // Y0 (range 256)
            w.write(140, 8)                 // Y1
        }
        w.write(0, 2)                       // residue classword entry 0
        return w.finish()
    }

    private fun syntheticOgg(): ByteArray =
        page(lace(vorbisId()), 0, 0, type = 2) +
            page(lace(vorbisComment()) + lace(vorbisSetup()), 1, 0) +
            page(lace(audioPacket(1)) + lace(audioPacket(0)), 2, 2304, type = 4)

    // ---- demuxer -------------------------------------------------------

    @Test fun demuxReassemblesPacketsAndGranule() {
        val (info, packets) = (OggDemuxer.demux(syntheticOgg())
            as OggDecodeResult.Ok).value
        assertEquals(3, info.pages)
        assertEquals(5, info.packets)
        assertEquals(2304L, info.lastGranule)
        assertTrue(info.sawEos)
        assertArrayEquals(vorbisId(), packets[0].bytes)
        assertEquals(1, (packets[3].bytes[0].toInt() and 0xFF) ushr 1 and 1) // mode 1
    }

    @Test fun demuxPacketSpanningPages() {
        val big = ByteArray(600) { (it % 251).toByte() }
        val data = page(listOf(big.copyOfRange(0, 255),
                big.copyOfRange(255, 510)), 0, -1, type = 2) +
            page(listOf(big.copyOfRange(510, 600)), 1, 99, type = 0x04 or 0x01)
        val (_, packets) = (OggDemuxer.demux(data)
            as OggDecodeResult.Ok).value
        assertEquals(1, packets.size)
        assertArrayEquals(big, packets[0].bytes)
        assertEquals(99L, packets[0].granule)
    }

    @Test fun demuxExact255PacketNeedsZeroTerminator() {
        val pkt = ByteArray(255) { 7 }
        val data = page(lace(pkt), 0, 0, type = 2 or 4)
        val (_, packets) = (OggDemuxer.demux(data)
            as OggDecodeResult.Ok).value
        assertEquals(1, packets.size)
        assertEquals(255, packets[0].bytes.size)
    }

    @Test fun demuxRefusalsAreTyped() {
        fun errOf(data: ByteArray) =
            (OggDemuxer.demux(data) as OggDecodeResult.Err).error
        // Bad CRC
        assertTrue(errOf(page(lace(vorbisId()), 0, 0, type = 2,
            corruptCrc = true)) is OggDecodeError.Container)
        // Sequence gap
        assertTrue(errOf(
            page(lace(vorbisId()), 0, 0, type = 2) +
                page(lace(vorbisComment()), 2, 0))
            is OggDecodeError.BadPacketSequence)
        // Chained stream (data after EOS)
        assertTrue(errOf(
            page(lace(vorbisId()), 0, 0, type = 2 or 4) +
                page(lace(vorbisId()), 0, 0, type = 2))
            is OggDecodeError.UnsupportedStreamLayout)
        // Multiplexed serial
        assertTrue(errOf(
            page(lace(vorbisId()), 0, 0, type = 2) +
                page(lace(vorbisComment()), 1, 0, serial = 0x9999))
            is OggDecodeError.UnsupportedStreamLayout)
        // Continued flag without pending packet
        assertTrue(errOf(page(lace(vorbisId()), 0, 0, type = 2 or 1))
            is OggDecodeError.BadPacketSequence)
        // Truncated mid-packet (255 segment, then EOS)
        assertTrue(errOf(page(listOf(ByteArray(255)), 0, 0, type = 2 or 4))
            is OggDecodeError.TruncatedPacket)
    }

    // ---- bit reader / spec helpers ------------------------------------

    @Test fun bitReaderIsLsbFirstAndBoundsChecked() {
        val r = VorbisBitReader(byteArrayOf(0b10110001.toByte(), 0x02))
        assertEquals(1L, r.read(1))
        assertEquals(0b1000L, r.read(4))     // next bits low-first
        assertEquals(0b01L, r.read(2))       // bits 1,0 low-first
        assertEquals(1L, r.read(1))          // top bit of byte 0
        assertEquals(2L, r.read(8))
        assertEquals(-1L, r.read(1))         // underflow, no throw
    }

    @Test fun specHelpers() {
        assertEquals(0, vorbisIlog(0))
        assertEquals(1, vorbisIlog(1))
        assertEquals(3, vorbisIlog(4))
        assertEquals(3, vorbisIlog(7))
        assertEquals(3, VorbisHeaderParser.lookup1Values(27, 3))
        assertEquals(2, VorbisHeaderParser.lookup1Values(26, 3))
        // 1.0 = 2^20 * 2^-20 -> exponent field 788-20 = 768
        assertEquals(1.0f,
            VorbisHeaderParser.float32Unpack((768 shl 21) or 0x100000), 0f)
        assertEquals(-1.0f, VorbisHeaderParser.float32Unpack(
            Int.MIN_VALUE or (768 shl 21) or 0x100000), 0f)
    }

    // ---- headers / setup / decoder -------------------------------------

    @Test fun openParsesAllHeadersAndSetup() {
        val dec = (SovereignVorbisDecoder.open(syntheticOgg())
            as OggDecodeResult.Ok).value
        assertEquals(2, dec.headers.id.channels)
        assertEquals(44100, dec.headers.id.sampleRate)
        assertEquals(256, dec.headers.id.blockSize0)
        assertEquals(2048, dec.headers.id.blockSize1)
        assertEquals("lane06-synthetic", dec.headers.comment.vendor)
        assertEquals(listOf("TITLE=synthetic"), dec.headers.comment.comments)
        val setup = dec.headers.setup
        assertEquals(1, setup.codebooks.size)
        assertArrayEquals(intArrayOf(2, 2, 2, 2),
            setup.codebooks[0].codewordLengths)
        assertEquals(1, setup.floors[0].type)
        assertArrayEquals(intArrayOf(0, 16, 8), setup.floors[0].xList)
        assertEquals(2, setup.residues[0].type)
        assertEquals(4, setup.residues[0].partitionSize)
        assertEquals(1, setup.mappings[0].submaps)
        assertEquals(2, setup.modes.size)
        assertFalse(setup.modes[0].blockFlag)
        assertTrue(setup.modes[1].blockFlag)
        assertEquals(2, dec.audioPacketCount)
    }

    @Test fun audioStageDecodesOverlapFramesAndFlush() {
        val dec = (SovereignVorbisDecoder.open(syntheticOgg())
            as OggDecodeResult.Ok).value
        assertEquals(null, dec.unsupportedReason())
        // First (long) packet primes overlap: 0 frames.
        val b1 = (dec.decodeNextPacket() as OggDecodeResult.Ok).value
        assertEquals(1, b1.mode); assertEquals(2048, b1.blockSize)
        assertEquals(0, b1.frames)
        // Short packet emits (2048+256)/4 overlap frames.
        val b2 = (dec.decodeNextPacket() as OggDecodeResult.Ok).value
        assertEquals(0, b2.mode); assertEquals(256, b2.blockSize)
        assertEquals(576, b2.frames)
        assertEquals(576 * 2, b2.pcm.size)
        // Minimal setup residue is lookup-0: spectrum is zero,
        // so PCM is exactly zero (never fabricated signal).
        assertTrue(b2.pcm.all { it == 0f })
        assertTrue((dec.decodeNextPacket() as OggDecodeResult.Err).error
            is OggDecodeError.EndOfStream)
        // Flush emits the short tail (256/2), granule cap 2304 not hit.
        assertEquals(128, dec.flush().frames)
        assertEquals(0, dec.flush().frames)
        assertEquals(704L, dec.emittedFrames)
        dec.rewind()
        assertFalse(dec.atEnd)
        assertEquals(0L, dec.emittedFrames)
    }

    @Test fun huffmanEntryOrderAssignment() {
        // Lengths [2,1,2]: entry-order smallest-available codes
        // 00, 1, 01 (root-first bits) — NOT grouped canonical
        // (10, 0, 11), which misdecodes real streams.
        val tree = HuffmanTree.build(intArrayOf(2, 1, 2))!!
        fun dec(vararg bits: Int): Int {
            val w = BitWriter(); bits.forEach { w.write(it.toLong(), 1) }
            return tree.decode(VorbisBitReader(w.finish()))
        }
        assertEquals(0, dec(0, 0))
        assertEquals(1, dec(1))
        assertEquals(2, dec(0, 1))
        // Overfull lengths refuse.
        assertEquals(null, HuffmanTree.build(intArrayOf(1, 1, 1)))
    }

    /**
     * Richer mono stream with a real VQ residue book: floor flat at
     * Y=140 (linear 1.0), residue type1 puts a single unit bin at
     * spectrum[0]. Proves floor*residue*IMDCT/window/overlap wiring
     * produces nonzero PCM of the expected magnitude.
     */
    private fun richMonoOgg(): ByteArray {
        val w = BitWriter()
        w.write(2, 8)                        // 3 codebooks
        // book0: dim1, 2 entries, lengths [1,1], lookup 0
        w.write(0x564342, 24); w.write(1, 16); w.write(2, 24)
        w.write(0, 1); w.write(0, 1)         // unordered, non-sparse
        w.write(0, 5); w.write(0, 5)         // lengths 1,1
        w.write(0, 4)                        // lookup 0
        // book1: classbook dim1, 1 entry length1, lookup0
        w.write(0x564342, 24); w.write(1, 16); w.write(1, 24)
        w.write(0, 1); w.write(0, 1); w.write(0, 5); w.write(0, 4)
        // book2: VQ dim4, 2 entries lengths[1,1], lookup2
        w.write(0x564342, 24); w.write(4, 16); w.write(2, 24)
        w.write(0, 1); w.write(0, 1); w.write(0, 5); w.write(0, 5)
        w.write(2, 4)                        // lookup type 2
        w.write(0, 32)                       // minimum 0.0
        w.write((768L shl 21) or 0x100000, 32) // delta 1.0
        w.write(0, 4)                        // value bits - 1 (=1)
        w.write(0, 1)                        // sequence flag
        // multiplicands: entry0 all zero, entry1 [1,0,0,0]
        repeat(4) { w.write(0, 1) }
        w.write(1, 1); repeat(3) { w.write(0, 1) }
        w.write(0, 6); w.write(0, 16)        // 1 time, value 0
        w.write(0, 6)                        // 1 floor
        w.write(1, 16)                       // floor1
        w.write(0, 5)                        // partitions 0
        w.write(0, 2)                        // multiplier 1 (range 256)
        w.write(7, 4)                        // range bits (x1=128)
        w.write(0, 6)                        // 1 residue
        w.write(1, 16)                       // residue type1
        w.write(0, 24); w.write(128, 24)     // begin/end
        w.write(127, 24)                     // partition size 128
        w.write(0, 6)                        // classifications 1
        w.write(1, 8)                        // class book 1
        w.write(1, 3); w.write(0, 1)         // cascade stage0
        w.write(2, 8)                        // stage0 book 2
        w.write(0, 6)                        // 1 mapping
        w.write(0, 16); w.write(0, 1); w.write(0, 1); w.write(0, 2)
        w.write(0, 8); w.write(0, 8); w.write(0, 8)
        w.write(0, 6)                        // 1 mode
        w.write(0, 1); w.write(0, 16); w.write(0, 16); w.write(0, 8)
        w.write(1, 1)                        // framing
        val setup = byteArrayOf(5) +
            "vorbis".toByteArray(Charsets.US_ASCII) + w.finish()
        val id = ByteArray(30)
        id[0] = 1; "vorbis".toByteArray(Charsets.US_ASCII).copyInto(id, 1)
        id[11] = 1
        for (i in 0..3) id[12 + i] = (44100 shr (8 * i)).toByte()
        id[28] = 0x88.toByte()               // both blocksizes 256
        id[29] = 1
        fun packet(): ByteArray {
            val pw = BitWriter()
            pw.write(0, 1)                   // type (mode bits: none)
            pw.write(1, 1)                   // floor nonzero
            pw.write(140, 8); pw.write(140, 8)
            pw.write(0, 1)                   // classword entry 0
            pw.write(1, 1)                   // residue entry1: bin0 = 1
            repeat(31) { pw.write(0, 1) }    // entry0 vectors
            return pw.finish()
        }
        return page(lace(id), 0, 0, type = 2) +
            page(lace(vorbisComment()) + lace(setup), 1, 0) +
            page(lace(packet()) + lace(packet()) + lace(packet()),
                2, 256, type = 4)
    }

    @Test fun richMonoDecodesNonzeroPcm() {
        val dec = (SovereignVorbisDecoder.open(richMonoOgg())
            as OggDecodeResult.Ok).value
        assertEquals(1, dec.headers.id.channels)
        assertEquals(0, (dec.decodeNextPacket()
            as OggDecodeResult.Ok).value.frames)
        val b = (dec.decodeNextPacket() as OggDecodeResult.Ok).value
        assertEquals(128, b.frames)
        val peak = b.pcm.maxOf { kotlin.math.abs(it) }
        // Unit DC bin, flat floor at Y=140: inverse-dB(140) =
        // 10^((140-255)*7/256) ~= 0.00072, unit-scale IMDCT.
        assertTrue(peak > 0.0002f && peak < 0.002f, "peak $peak")
        val b3 = (dec.decodeNextPacket() as OggDecodeResult.Ok).value
        assertEquals(128, b3.frames)
        // Identical packets: steady-state overlap repeats exactly.
        assertArrayEquals(b.pcm, b3.pcm, 0f)
        // Granule 256 caps flush: 128+128 already emitted.
        assertEquals(0, dec.flush().frames)
        assertEquals(256L, dec.emittedFrames)
    }

    @Test fun badSetupRefusalsAreTyped() {
        fun openWith(setup: ByteArray): OggDecodeError {
            val data = page(lace(vorbisId()), 0, 0, type = 2) +
                page(lace(vorbisComment()) + lace(setup), 1, 0, type = 4)
            return (SovereignVorbisDecoder.open(data)
                as OggDecodeResult.Err).error
        }
        assertTrue(openWith(vorbisSetup(framingBit = 0))
            is OggDecodeError.BadSetup)
        assertTrue(openWith(vorbisSetup(codebookSync = 0x123456))
            is OggDecodeError.BadSetup)
        assertTrue(openWith(vorbisSetup(mappingReserved = 1))
            is OggDecodeError.BadSetup)
        // Truncated setup packet
        assertTrue(openWith(vorbisSetup().copyOf(12))
            is OggDecodeError.TruncatedPacket)
        // Non-Vorbis first packet
        val opus = page(lace("OpusHead".toByteArray() + ByteArray(11)),
            0, 0, type = 2 or 4)
        assertTrue((SovereignVorbisDecoder.open(opus)
            as OggDecodeResult.Err).error is OggDecodeError.Container)
    }

    // ---- deck seam -------------------------------------------------------

    private class FakeClassic : ClassicDeckSink {
        var started: String? = null
        override fun start(lump: String, loop: Boolean): Boolean {
            started = lump; return true
        }
        override fun stop() { started = null }
    }

    @Test fun deckPlayerAcceptsValidTrackAndRenders() {
        val catalog = BakedMusicCatalog(mapOf("D_PSX01" to syntheticOgg()))
        assertTrue(catalog.isAvailable("D_PSX01"))
        val deck = SovereignOggDeckPlayer(catalog)
        assertTrue(deck.start("D_PSX01", loop = false))
        assertEquals(null, deck.lastRefusal)
        assertTrue(deck.playing)
        assertEquals(44100, deck.sampleRate)
        assertEquals(2, deck.openedDecoder()!!.audioPacketCount)
        // Pull render: 576 overlap + 128 tail = 704 stereo frames,
        // summed into the caller buffer (zero spectrum here).
        val out = FloatArray(800 * 2) { 0.5f }
        assertEquals(704, deck.renderInto(out, 800, 1.0))
        assertTrue(out.all { it == 0.5f })
        assertFalse(deck.playing) // play-once exhausted
        assertEquals(0, deck.renderInto(out, 10, 1.0))
        deck.setGain(2.0); assertEquals(1.0, deck.gain, 0.0)
        // Paused freezes position.
        assertTrue(deck.start("D_PSX01", loop = true))
        deck.setPaused(true); assertTrue(deck.paused)
        assertEquals(0, deck.renderInto(out, 10, 1.0))
        deck.setPaused(false)
        // Loop renders past one pass (704) without stopping.
        assertEquals(800, deck.renderInto(out, 800, 1.0))
        assertTrue(deck.playing)
        deck.stop(); assertFalse(deck.playing)
        // Missing lump refuses typed.
        assertFalse(deck.start("D_NOPE", loop = true))
        assertTrue(deck.lastRefusal is OggDecodeError.BadPacketSequence)

        // Router integration: sovereign deck starts, stream usable.
        val classic = FakeClassic()
        val router = DeckRouter(SovereignOggDeckPlayer(catalog), classic)
        router.onMapStart(
            DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        assertTrue(router.streamUsable)
    }

    // ---- round 5: FFT IMDCT -------------------------------------------

    @Test fun fftImdctMatchesNaiveSumSampleWise() {
        val fft = FftImdct()
        for (blockSize in intArrayOf(64, 256, 2048, 8192)) {
            val m = blockSize / 2
            // Deterministic synthetic spectrum (LCG, no payload).
            var state = 0x1234567 + blockSize
            val spectrum = FloatArray(m) {
                state = state * 1664525 + 1013904223
                ((state ushr 8) and 0xFFFF) / 32768f - 1f
            }
            val out = FloatArray(blockSize)
            fft.transform(spectrum, blockSize, out)
            var maxErr = 0.0
            // Stride the naive reference at the largest block size
            // (8192x4096 cosines) — still sample-wise vs the FFT.
            val stride = if (blockSize > 2048) 13 else 1
            for (i in 0 until blockSize step stride) {
                var sum = 0.0
                for (k in 0 until m) {
                    sum += spectrum[k] * Math.cos(
                        2.0 * Math.PI / blockSize *
                            (i + 0.5 + blockSize / 4.0) * (k + 0.5))
                }
                maxErr = maxOf(maxErr, kotlin.math.abs(sum - out[i]))
            }
            assertTrue(maxErr < 2e-5,
                "blockSize $blockSize maxErr $maxErr")
        }
        // Zero spectrum is exactly zero; single bin is the cosine.
        val zero = FloatArray(256)
        fft.transform(FloatArray(128), 256, zero)
        assertTrue(zero.all { it == 0f })
        val single = FloatArray(128); single[3] = 0.5f
        val out = FloatArray(256)
        fft.transform(single, 256, out)
        for (i in 0 until 256) {
            val expected = 0.5 * Math.cos(
                2.0 * Math.PI / 256 * (i + 0.5 + 64.0) * 3.5)
            assertEquals(expected, out[i].toDouble(), 1e-6)
        }
    }

    // ---- round 5: fail-closed deck + engine wiring ---------------------

    @Test fun deckRefusesRateMismatchAndCorruptPrime() {
        val catalog = BakedMusicCatalog(mapOf("D_PSX01" to richMonoOgg()))
        val wrongRate = SovereignOggDeckPlayer(catalog, expectedSampleRate = 48000)
        assertFalse(wrongRate.start("D_PSX01", loop = true))
        assertTrue(wrongRate.lastRefusal is OggDecodeError.Unsupported)
        assertFalse(wrongRate.playing)
        // Router falls back to classic-full, never silence.
        val classic = FakeClassic()
        val router = DeckRouter(wrongRate, classic)
        router.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        assertFalse(router.streamUsable)
        var frame = router.onTic(1, 0)
        repeat(60) { frame = router.onTic(2 + it, 0) }
        assertEquals(1.0, frame.gainB, 1e-9)
        assertEquals(0.0, frame.gainA, 1e-9)

        // Corrupt first audio packet (header type bit set) refuses
        // at prime time, not on the first render block.
        val corrupt = page(lace(vorbisId()), 0, 0, type = 2) +
            page(lace(vorbisComment()) + lace(vorbisSetup()), 1, 0) +
            page(lace(byteArrayOf(1)), 2, 0, type = 4)
        val deck = SovereignOggDeckPlayer(
            BakedMusicCatalog(mapOf("D_PSX01" to corrupt)),
            expectedSampleRate = 44100)
        assertFalse(deck.start("D_PSX01", loop = true))
        assertTrue(deck.lastRefusal is OggDecodeError.BadPacketSequence)
        assertFalse(deck.playing)
    }

    @Test fun engineSumsSovereignDeckOnTruePeakBus() {
        fun engineAt(volume: Double): AudioEngine {
            val catalog = BakedMusicCatalog(mapOf("D_PSX01" to richMonoOgg()))
            val engine = AudioEngine(null)
            engine.settings = AudioSettings(musicVolume = volume, sfxVolume = 0.0)
            engine.attachStreamDeck(
                SovereignOggDeckPlayer(catalog, expectedSampleRate = 44100),
                streamLumpAvailable = catalog::isAvailable)
            engine.startDeckMap(
                DeckAssignment("E1M1", "D_PSX01", null),
                hodgesAvailable = true, classicAvailable = false)
            repeat(20) { engine.deckOnTic(it + 1, awakeCount = 0) }
            return engine
        }
        val full = engineAt(1.0)
        assertTrue(full.deckRouter!!.streamOnBus)
        assertEquals(1.0, full.deckRouter!!.streamRenderGain, 1e-9)
        val outFull = full.render(512)
        val peak = outFull.maxOf { kotlin.math.abs(it) }
        assertTrue(peak > 0.0002f, "Deck A silent on bus, peak $peak")
        assertTrue(peak <= Limiter.CEILING, "peak $peak over ceiling")
        // Mono duplicates: channels identical sample-for-sample.
        for (f in 0 until 512) assertEquals(outFull[f * 2], outFull[f * 2 + 1], 0f)
        // Half music volume = half Deck A amplitude (limiter is
        // near-linear at this level; no headroom double-count).
        val half = engineAt(0.5).render(512)
        for (i in outFull.indices) {
            assertEquals(outFull[i].toDouble(), half[i] * 2.0, 1e-6)
        }
        // Muted render is exact silence; deck stays alive.
        full.settings = full.settings.copy(muted = true)
        assertTrue(full.render(128).all { it == 0f })
        assertTrue(full.deckRouter!!.streamUsable)
    }

    @Test fun engineForwardsMidTrackDecodeFailureToClassic() {
        // Two good packets (576 overlap frames), then a corrupt
        // packet: failure must reach the router during render.
        val data = page(lace(vorbisId()), 0, 0, type = 2) +
            page(lace(vorbisComment()) + lace(vorbisSetup()), 1, 0) +
            page(lace(audioPacket(1)) + lace(audioPacket(0)) +
                lace(byteArrayOf(1)), 2, 100000, type = 4)
        val catalog = BakedMusicCatalog(mapOf("D_PSX01" to data))
        val wad = (dev.sovereign.nodesengine.wad.WadParser.parse(
            dev.sovereign.nodesengine.wad.SyntheticWad.build(
                lumps = listOf("D_E1M1" to musLump())))
            as dev.sovereign.nodesengine.wad.WadResult.Ok).wad
        val engine = AudioEngine(wad)
        engine.attachStreamDeck(
            SovereignOggDeckPlayer(catalog, expectedSampleRate = 44100),
            streamLumpAvailable = catalog::isAvailable)
        engine.startDeckMap(
            DeckAssignment("E1M1", "D_PSX01", "D_E1M1"),
            hodgesAvailable = true, classicAvailable = true)
        assertTrue(engine.deckRouter!!.streamUsable)
        engine.render(700) // consumes 576, hits corrupt packet
        assertFalse(engine.deckRouter!!.streamUsable)
        var frame = engine.deckOnTic(1, awakeCount = 0)!!
        repeat(60) { frame = engine.deckOnTic(2 + it, awakeCount = 0)!! }
        assertEquals(1.0, frame.gainB, 1e-9) // classic-full fallback
    }

    @Test fun onBusGainHasNoHeadroomDoubleCount() {
        val catalog = BakedMusicCatalog(mapOf("D_PSX01" to richMonoOgg()))
        val deck = SovereignOggDeckPlayer(catalog, expectedSampleRate = 44100)
        val router = DeckRouter(deck, FakeClassic())
        router.setOutput(muted = false, paused = false, musicVolume = 0.8)
        router.onMapStart(DeckAssignment("E1M1", "D_PSX01", null), true, false)
        repeat(20) { router.onTic(it + 1, 0) }
        assertTrue(router.streamOnBus)
        assertEquals(0.8, router.streamRenderGain, 1e-9)
        assertEquals(0.8, deck.gain, 1e-9) // not 0.8 * STREAM_HEADROOM
    }

    /** Minimal MUS: note 69 on, delay, off, end (synthetic). */
    private fun musLump(): ByteArray {
        val score = byteArrayOf(
            0x40, 0x00, 0x00,
            (0x90).toByte(), (69 or 0x80).toByte(), 110,
            70, (0x80).toByte(), 69, 70, (0x60).toByte(),
        )
        val out = ByteArrayOutputStream()
        out.write("MUS".toByteArray()); out.write(0x1A)
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        le16(score.size); le16(16); le16(1); le16(0); le16(0); le16(0)
        out.write(score)
        return out.toByteArray()
    }

    // ---- round 5: true-peak limiter -------------------------------------

    /** Independent 16x windowed-sinc intersample peak (mono). */
    private fun truePeak16x(x: FloatArray): Double {
        var peak = 0.0
        for (n in 40 until x.size - 40) {
            for (phase in 0 until 16) {
                val t = n + phase / 16.0
                var sum = 0.0
                for (k in n - 31..n + 31) {
                    val d = t - k
                    val sinc = if (kotlin.math.abs(d) < 1e-9) 1.0
                        else Math.sin(Math.PI * d) / (Math.PI * d)
                    val w = 0.42 - 0.5 * Math.cos(
                        2.0 * Math.PI * (k - (n - 31)) / 62.0) +
                        0.08 * Math.cos(4.0 * Math.PI * (k - (n - 31)) / 62.0)
                    sum += x[k] * sinc * w
                }
                peak = maxOf(peak, kotlin.math.abs(sum))
            }
        }
        return peak
    }

    @Test fun truePeakLimiterHoldsCeilingBetweenSamples() {
        var state = 987654321
        val signals = listOf(
            FloatArray(4000) { (2.0 * Math.sin(2.0 * Math.PI * 0.45 * it + 0.7)).toFloat() },
            FloatArray(4000) { (2.0 * Math.sin(2.0 * Math.PI * 0.49 * it + 1.9)).toFloat() },
            FloatArray(4000) { if (it % 2 == 0) 2f else -2f },
            FloatArray(4000) {
                state = state * 1664525 + 1013904223
                (((state ushr 8) and 0xFFFF) / 16384f - 2f)
            },
        )
        for ((index, mono) in signals.withIndex()) {
            val stereo = FloatArray(mono.size * 2)
            for (i in mono.indices) { stereo[i * 2] = mono[i]; stereo[i * 2 + 1] = mono[i] }
            TruePeakLimiter().process(stereo, mono.size)
            val outMono = FloatArray(mono.size) { stereo[it * 2] }
                .copyOfRange(200, mono.size - 200)
            val samplePeak = outMono.maxOf { kotlin.math.abs(it) }
            assertTrue(samplePeak <= Limiter.CEILING,
                "signal $index sample peak $samplePeak")
            val tp = truePeak16x(outMono)
            assertTrue(tp <= Limiter.CEILING + 0.005,
                "signal $index true peak $tp over -1.5 dBTP ceiling")
        }
        // Quiet signal passes near-identity; block size is invisible.
        val quiet = FloatArray(4410 * 2) {
            (0.1 * Math.sin(2.0 * Math.PI * 0.05 * (it / 2))).toFloat()
        }
        val whole = quiet.copyOf()
        TruePeakLimiter().process(whole, 4410)
        val blocked = quiet.copyOf()
        val limiter = TruePeakLimiter()
        var done = 0
        while (done < 4410) {
            val n = minOf(1260, 4410 - done)
            val slice = blocked.copyOfRange(done * 2, (done + n) * 2)
            limiter.process(slice, n)
            slice.copyInto(blocked, done * 2)
            done += n
        }
        assertTrue(whole.contentEquals(blocked),
            "true-peak output depends on block size")
        val peak = whole.copyOfRange(400, whole.size - 400)
            .maxOf { kotlin.math.abs(it) }
        assertEquals(0.1, peak.toDouble(), 0.005)
    }
}
