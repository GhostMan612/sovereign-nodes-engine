package dev.sovereign.nodesengine.audio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/** Round-2 OGG route: probe, catalog, router, engine gain wiring.
 *  Synthetic OGG pages only — no music payload in git. */
class DeckRouteTest {

    // ---- synthetic Ogg/Vorbis builder --------------------------------

    private fun vorbisId(channels: Int = 2, rate: Int = 44100): ByteArray {
        val p = ByteArray(30)
        p[0] = 1
        "vorbis".toByteArray(Charsets.US_ASCII).copyInto(p, 1)
        p[11] = channels.toByte()
        for (i in 0..3) p[12 + i] = (rate shr (8 * i)).toByte()
        p[29] = 1 // framing bit
        return p
    }

    private fun page(
        payload: ByteArray, seq: Int, granule: Long,
        type: Int = 0, corruptCrc: Boolean = false,
    ): ByteArray {
        val segs = ArrayList<Int>()
        var left = payload.size
        while (left >= 255) { segs += 255; left -= 255 }
        segs += left
        val out = ByteArrayOutputStream()
        out.write("OggS".toByteArray(Charsets.US_ASCII))
        out.write(0); out.write(type)
        for (i in 0..7) out.write(((granule shr (8 * i)) and 0xFF).toInt())
        for (i in 0..3) out.write((0x1234 shr (8 * i)) and 0xFF) // serial
        for (i in 0..3) out.write((seq shr (8 * i)) and 0xFF)
        out.write(ByteArray(4)) // CRC placeholder
        out.write(segs.size)
        segs.forEach { out.write(it) }
        out.write(payload)
        val bytes = out.toByteArray()
        var crc = OggProbe.crc(bytes, 0, bytes.size)
        if (corruptCrc) crc = crc xor 1
        for (i in 0..3) bytes[22 + i] = (crc shr (8 * i)).toByte()
        return bytes
    }

    private fun ogg(frames: Long = 44100L * 3): ByteArray =
        page(vorbisId(), 0, 0, type = 2) +
            page(ByteArray(100) { 7 }, 1, frames, type = 4)

    // ---- probe ---------------------------------------------------------

    @Test fun probeAcceptsSyntheticVorbis() {
        val r = OggProbe.probe(ogg()) as OggResult.Ok
        assertEquals(2, r.info.channels)
        assertEquals(44100, r.info.sampleRate)
        assertEquals(3.0, r.info.durationSeconds, 1e-9)
        assertEquals(2, r.info.pages)
    }

    @Test fun probeRejectsBadDataTyped() {
        assertTrue(OggProbe.probe(ByteArray(3)) is OggResult.Err)
        assertTrue(OggProbe.probe(ByteArray(200)) is OggResult.Err)
        val badCrc = page(vorbisId(), 0, 0, corruptCrc = true)
        val e = (OggProbe.probe(badCrc) as OggResult.Err).error
        assertTrue(e is OggError.BadCrc, "$e")
        val opus = page("OpusHead".toByteArray() + ByteArray(11), 0, 0)
        assertTrue(
            (OggProbe.probe(opus) as OggResult.Err).error
                is OggError.UnsupportedCodec)
        assertTrue(OggProbe.probe(ogg().copyOf(40)) is OggResult.Err)
    }

    @Test fun catalogAvailabilityAndAssignment() {
        val catalog = BakedMusicCatalog(mapOf(
            "D_PSX02" to ogg(), "D_PSX01" to ogg(), "D_PSX99" to ByteArray(10),
        ))
        assertEquals(listOf("D_PSX01", "D_PSX02"), catalog.availableLumps)
        assertEquals(listOf("D_PSX99"), catalog.unavailableLumps)
        val a1 = catalog.assignmentFor("E1M1", "D_E1M1")
        val a2 = catalog.assignmentFor("E1M1", "D_E1M1")
        assertEquals(a1, a2) // deterministic rotation
        assertTrue(a1.hodgesLump in catalog.availableLumps)
        assertEquals("D_E1M1", a1.classicLump)
        assertEquals("D_PSX01", BakedMusicCatalog.lumpForAssetName("music-d_psx01.ogg"))
        assertEquals(null, BakedMusicCatalog.lumpForAssetName("d_psx01.ogg"))
        assertEquals(null, BakedMusicCatalog.lumpForAssetName("music-../x.ogg"))
    }

    // ---- router --------------------------------------------------------

    private class FakeStream(var failStart: Boolean = false) : StreamDeckPlayer {
        val starts = mutableListOf<Pair<String, Boolean>>()
        var stops = 0; var lastGain = -1.0; var paused: Boolean? = null
        override var lumpName: String? = null; private set
        override val playing: Boolean get() = lumpName != null
        override fun start(lump: String, loop: Boolean): Boolean {
            if (failStart) return false
            starts += lump to loop; lumpName = lump; return true
        }
        override fun stop() { stops++; lumpName = null }
        override fun setGain(gain: Double) { lastGain = gain }
        override fun setPaused(paused: Boolean) { this.paused = paused }
    }

    private class FakeClassic(var failStart: Boolean = false) : ClassicDeckSink {
        val starts = mutableListOf<Pair<String, Boolean>>()
        var stops = 0
        override fun start(lump: String, loop: Boolean): Boolean {
            if (failStart) return false
            starts += lump to loop; return true
        }
        override fun stop() { stops++ }
    }

    private fun router(stream: FakeStream, classic: FakeClassic) =
        DeckRouter(stream, classic)

    @Test fun mapStartStartsBothDecksAtNormalBleed() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        r.setOutput(muted = false, paused = false, musicVolume = 0.8)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        assertEquals(listOf("D_PSX01" to true), stream.starts)
        assertEquals(listOf("D_E1M1" to true), classic.starts)
        // NORMAL mix 80: Hodges near-full, classic bleed ~0.125.
        assertTrue(r.gainA > 0.99, "gainA ${r.gainA}")
        assertTrue(abs(r.gainB - 0.125) < 0.01, "gainB ${r.gainB}")
        // Stream gain carries music volume + -1.5 dB headroom cap.
        assertEquals(0.8 * r.gainA * DeckRouter.STREAM_HEADROOM, stream.lastGain, 1e-9)
    }

    @Test fun directorWavePunchesClassicInAndDucksHodges() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        r.setOutput(false, false, 1.0)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        r.onDirectorWave()
        var frame = r.onTic(1, awakeCount = 0)
        repeat(40) { frame = r.onTic(2 + it, awakeCount = 8) }
        assertEquals(MusicTier.HARD, frame.tier)
        assertTrue(frame.gainB > 0.99, "gainB ${frame.gainB}")
        assertTrue(frame.gainA < 0.14, "gainA ${frame.gainA}")
        assertTrue(stream.lastGain < 0.12, "stream gain ${stream.lastGain}")
        // No restarts during crossfade: decks keep playing through.
        assertEquals(1, stream.starts.size)
        assertEquals(1, classic.starts.size)
    }

    @Test fun streamFailureFallsBackToClassicFull() {
        val stream = FakeStream(failStart = true); val classic = FakeClassic()
        val r = router(stream, classic)
        r.setOutput(false, false, 1.0)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        assertFalse(r.streamUsable)
        var frame = r.onTic(1, 0)
        repeat(60) { frame = r.onTic(2 + it, 0) }
        assertEquals(1000, frame.mixPermille)
        assertEquals(1.0, frame.gainB, 1e-9)
    }

    @Test fun asyncStreamFailureMidMapFallsBack() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        r.markStreamFailed()
        assertEquals(1, stream.stops)
        var frame = r.onTic(1, 0)
        repeat(60) { frame = r.onTic(2 + it, 0) }
        assertEquals(1.0, frame.gainB, 1e-9)
    }

    @Test fun musicLineRoutesByCatalogAndResetRestores() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        r.onMusicLine("D_PSX07", loop = false, resetToDefault = false)
        assertEquals("D_PSX07" to false, stream.starts.last())
        r.onMusicLine("D_RUNNIN", loop = true, resetToDefault = false)
        assertEquals("D_RUNNIN" to true, classic.starts.last())
        r.onMusicLine(null, loop = true, resetToDefault = true)
        assertEquals("D_PSX01" to true, stream.starts.last())
        assertEquals("D_E1M1" to true, classic.starts.last())
        // Same lump again: no restart command reaches the player.
        val before = stream.starts.size
        r.onMusicLine("D_PSX01", loop = true, resetToDefault = false)
        assertEquals(before, stream.starts.size)
    }

    @Test fun mutedAndPausedReachStreamDeck() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        r.setOutput(muted = true, paused = false, musicVolume = 0.8)
        assertEquals(0.0, stream.lastGain, 1e-9)
        r.setOutput(muted = false, paused = true, musicVolume = 0.8)
        assertEquals(true, stream.paused)
        assertEquals(0.0, stream.lastGain, 1e-9)
        r.setOutput(muted = false, paused = false, musicVolume = 0.8)
        assertEquals(false, stream.paused)
        assertTrue(stream.lastGain > 0.5)
    }

    @Test fun stopAllThenSameMapRestartsDecks() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        val assignment = DeckAssignment("E1M1", "D_PSX01", "D_E1M1")
        r.onMapStart(assignment, true, true)
        r.stopAll()
        r.onMapStart(assignment, true, true)
        assertEquals(2, stream.starts.size)
        assertEquals(2, classic.starts.size)
    }

    @Test fun classicOnlyModePinsClassicFull() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = DeckRouter(stream, classic, MusicDeckController(
            MusicDeckConfig(mode = DeckMode.CLASSIC_ONLY)))
        r.setOutput(false, false, 1.0)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        var frame = r.onTic(1, 0)
        repeat(60) { frame = r.onTic(2 + it, 0) }
        assertEquals(1.0, frame.gainB, 1e-9)
        assertEquals(0.0, frame.gainA, 1e-9)
        assertEquals(0.0, stream.lastGain, 1e-9)
    }

    // ---- engine wiring ---------------------------------------------------

    @Test fun engineRenderScalesClassicByDeckGain() {
        val wad = (dev.sovereign.nodesengine.wad.WadParser.parse(
            dev.sovereign.nodesengine.wad.SyntheticWad.build(
                lumps = listOf("D_E1M1" to musLump())))
            as dev.sovereign.nodesengine.wad.WadResult.Ok).wad
        val engine = AudioEngine(wad)
        val stream = FakeStream()
        engine.attachStreamDeck(stream)
        engine.startDeckMap(
            DeckAssignment("E1M1", "D_PSX01", "D_E1M1"),
            hodgesAvailable = true, classicAvailable = true)
        assertTrue(engine.music.playing, "classic deck did not start")
        engine.deckOnTic(1, awakeCount = 0) // NORMAL bleed
        val bleed = engine.render(4410)
        val bleedPeak = bleed.maxOf { abs(it) }
        engine.deckRouter!!.onDirectorWave()
        repeat(40) { engine.deckOnTic(2 + it, awakeCount = 8) } // HARD
        val hard = engine.render(4410)
        val hardPeak = hard.maxOf { abs(it) }
        assertTrue(bleedPeak > 0f, "bleed silent")
        assertTrue(hardPeak > bleedPeak * 2, "bleed $bleedPeak hard $hardPeak")
        assertTrue(hardPeak <= Limiter.CEILING + 1e-6f)
        // Muted render silences engine bus AND stream deck gain.
        engine.settings = engine.settings.copy(muted = true)
        engine.render(128)
        assertEquals(0.0, stream.lastGain, 1e-9)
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

    @Test fun missingHodgesLineKeepsCurrentDeckAlive() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = DeckRouter(stream, classic,
            streamLumpAvailable = { it == "D_PSX01" })
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        r.onMusicLine("D_PSX99", loop = true, resetToDefault = false)
        assertEquals(1, stream.starts.size) // ignored, not a failure
        assertTrue(r.streamUsable)
        assertEquals("D_PSX01", stream.lumpName)
    }

    @Test fun classicStartFailureSlewsToHodgesFull() {
        val stream = FakeStream(); val classic = FakeClassic(failStart = true)
        val r = router(stream, classic)
        r.setOutput(false, false, 1.0)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        var frame = r.onTic(1, 0)
        repeat(60) { frame = r.onTic(2 + it, 0) }
        assertEquals(0, frame.mixPermille)
        assertEquals(1.0, frame.gainA, 1e-9)
        assertTrue(stream.lastGain > 0.8, "stream gain ${stream.lastGain}")
    }

    @Test fun streamFailureRetriesNextMapSameLump() {
        val stream = FakeStream(failStart = true); val classic = FakeClassic()
        val r = router(stream, classic)
        val assignment = DeckAssignment("E1M1", "D_PSX01", "D_E1M1")
        r.onMapStart(assignment, true, true)
        assertFalse(r.streamUsable)
        stream.failStart = false
        r.onMapStart(assignment, true, true) // same lump: must retry
        assertTrue(r.streamUsable)
        assertEquals(listOf("D_PSX01" to true), stream.starts)
    }

    @Test fun startUnderPauseReassertsPausedAndZeroGain() {
        val stream = FakeStream(); val classic = FakeClassic()
        val r = router(stream, classic)
        r.setOutput(muted = false, paused = true, musicVolume = 0.8)
        r.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1"), true, true)
        assertEquals(true, stream.paused)
        assertEquals(0.0, stream.lastGain, 1e-9)
        r.setOutput(muted = false, paused = false, musicVolume = 0.8)
        assertEquals(false, stream.paused)
        assertTrue(stream.lastGain > 0.5)
    }

    @Test fun musicPlayerPlayOnceAndGainZeroAdvance() {
        val player = MusicPlayer(44100)
        val score = Score(
            listOf(ScoreEvent.NoteOn(0.0, 0, 60, 100)),
            durationSeconds = 0.1, format = "test", channelsUsed = 1)
        player.start(score, "D_TEST")
        player.loopEnabled = false
        player.renderInto(FloatArray(4410 * 2), 4410, gain = 0.0)
        // Position advanced despite gain 0, then stopped at end.
        assertFalse(player.playing)
        assertEquals(0, player.loops)
        player.start(score, "D_TEST")
        player.loopEnabled = true
        player.renderInto(FloatArray(4410 * 2), 4410, gain = 0.0)
        assertTrue(player.playing)
        assertTrue(player.loops >= 1)
    }
}
