package dev.sovereign.nodesengine.audio

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Lane06 round-3: sovereign OGG/Vorbis prototype seam.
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
        w.write(0, 3)                       // class dims - 1 (= 1)
        w.write(0, 2)                       // subclasses
        w.write(0, 8)                       // subclass book + 1 (= none)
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

    /** Audio packet: type bit 0 + 1 mode bit (2 modes). */
    private fun audioPacket(mode: Int): ByteArray =
        byteArrayOf((mode shl 1).toByte(), 0x55, 0x55)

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
        assertEquals(1, packets[3].bytes[0].toInt() ushr 1) // mode 1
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

    @Test fun audioStageBoundaryIsTypedAndHonest() {
        val dec = (SovereignVorbisDecoder.open(syntheticOgg())
            as OggDecodeResult.Ok).value
        val e1 = (dec.decodeNextPacket() as OggDecodeResult.Err).error
            as OggDecodeError.AudioStageNotImplemented
        assertEquals(1, e1.mode)
        assertEquals(2048, e1.blockSize)
        val e2 = (dec.decodeNextPacket() as OggDecodeResult.Err).error
            as OggDecodeError.AudioStageNotImplemented
        assertEquals(0, e2.mode)
        assertEquals(256, e2.blockSize)
        assertTrue((dec.decodeNextPacket() as OggDecodeResult.Err).error
            is OggDecodeError.EndOfStream)
        dec.rewind()
        assertFalse(dec.atEnd)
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

    @Test fun deckPlayerRefusesHonestlyAndRouterFallsBack() {
        val catalog = BakedMusicCatalog(mapOf("D_PSX01" to syntheticOgg()))
        assertTrue(catalog.isAvailable("D_PSX01"))
        val deck = SovereignOggDeckPlayer(catalog)
        // Valid track, but no PCM stage yet: refuse, never silence.
        assertFalse(deck.start("D_PSX01", loop = true))
        assertTrue(deck.lastRefusal
            is OggDecodeError.AudioStageNotImplemented)
        assertFalse(deck.playing)
        assertEquals(2, deck.openedDecoder()!!.audioPacketCount)
        // Pull seam writes nothing today.
        val out = FloatArray(8) { 0.5f }
        assertEquals(0, deck.renderInto(out, 4, 1.0))
        assertTrue(out.all { it == 0.5f })
        deck.setGain(2.0); assertEquals(1.0, deck.gain, 0.0)
        deck.setPaused(true); assertTrue(deck.paused)
        // Missing lump refuses typed too.
        assertFalse(deck.start("D_NOPE", loop = true))
        assertTrue(deck.lastRefusal is OggDecodeError.BadPacketSequence)

        // Router integration: sovereign deck refusal slews to classic.
        val classic = FakeClassic()
        val router = DeckRouter(SovereignOggDeckPlayer(catalog), classic)
        router.onMapStart(
            DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        assertEquals("D_E1M1", classic.started)
        assertFalse(router.streamUsable)
    }
}
