package dev.sovereign.nodesengine.audio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Round-42 audio audit: fail-closed regressions for malformed
 * input, overflow, NaN/Inf, cache poisoning, backwards tic, and
 * coercion traps (Kotlin coerceIn keeps NaN). Synthetic only.
 */
class AudioFailClosedTest {

    @Test fun nanSettingsClampToSilence() {
        val s = AudioSettings(
            musicVolume = Double.NaN,
            sfxVolume = Double.POSITIVE_INFINITY).clamped()
        assertEquals(0.0, s.musicVolume)
        assertEquals(0.0, s.sfxVolume)
        val engine = AudioEngine(null, AudioSettings(
            musicVolume = Double.NaN, sfxVolume = Double.NaN))
        assertTrue(engine.render(256).all { it == 0f })
        assertEquals(0, engine.render(-5).size)
    }

    @Test fun limiterSanitizesNonFinite() {
        assertEquals(0f, Limiter.limit(Float.NaN))
        assertTrue(abs(Limiter.limit(Float.POSITIVE_INFINITY)) <= Limiter.CEILING)
        assertEquals(Double.NEGATIVE_INFINITY, Limiter.peakDbfs(Float.NaN))
        assertEquals(Double.NEGATIVE_INFINITY, Limiter.peakDbfs(-1f))
    }

    @Test fun truePeakInfNanNeverEmitsNonFinite() {
        val buf = FloatArray(1000 * 2) { i ->
            when (i % 7) {
                0 -> Float.POSITIVE_INFINITY
                1 -> Float.NaN
                2 -> Float.NEGATIVE_INFINITY
                else -> 0.5f
            }
        }
        // frames beyond the buffer must clamp, not crash.
        TruePeakLimiter().process(buf, 5000)
        assertTrue(buf.all { it.isFinite() && abs(it) <= Limiter.CEILING },
            "non-finite/over-ceiling sample escaped true-peak limiter")
    }

    @Test fun mixerRejectsNanAndBadSamples() {
        val mixer = Mixer()
        val good = SoundSample(44100, FloatArray(4410) { 0.5f })
        assertFalse(mixer.play(good, gain = Double.NaN))
        assertFalse(mixer.play(good, pan = Double.NaN))
        assertFalse(mixer.play(good, pitch = Double.NaN))
        assertFalse(mixer.play(SoundSample(0, FloatArray(100) { 0.5f })))
        assertFalse(mixer.play(SoundSample(-44100, FloatArray(100) { 0.5f })))
        assertFalse(mixer.play(SoundSample(44100, FloatArray(0))))
        assertEquals(0, mixer.activeVoices)
        assertTrue(mixer.render(128).all { it == 0f })
        assertEquals(0, mixer.render(-1).size)
    }

    @Test fun mixerNanSampleDataStaysFiniteAndFinishes() {
        val mixer = Mixer()
        val bad = SoundSample(44100, FloatArray(4410) { Float.NaN })
        assertTrue(mixer.play(bad))
        val out = mixer.render(4410)
        assertTrue(out.all { it.isFinite() })
        assertEquals(0, mixer.activeVoices)
    }

    @Test fun positionalNonFiniteAndHugeAngle() {
        val inf = Listener(0.0, 0.0, Double.POSITIVE_INFINITY)
        assertEquals(0.0, Positional.gainPan(inf, 100.0, 0.0).first)
        val nan = Listener(Double.NaN, 0.0, 0.0)
        assertEquals(0.0, Positional.gainPan(nan, 100.0, 0.0).first)
        assertEquals(0.0, Positional.gainPan(
            Listener(0.0, 0.0, 0.0), Double.NaN, 0.0).first)
        // Huge finite angle: modulo normalization, no spin loop.
        val huge = Positional.gainPan(Listener(0.0, 0.0, 1e15), 100.0, 0.0)
        assertTrue(huge.first.isFinite() && huge.second.isFinite())
    }

    private fun mus(score: ByteArray, scoreStart: Int = 16): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MUS".toByteArray()); out.write(0x1A)
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        le16(score.size); le16(scoreStart); le16(1); le16(0); le16(0); le16(0)
        out.write(score)
        return out.toByteArray()
    }

    @Test fun musDelayOverflowAndBadScoreStartRejected() {
        // Play note (last in group), then a delay with many
        // continuation bytes that would wrap tick negative.
        val score = byteArrayOf(0x90.toByte(), 69) +
            ByteArray(12) { 0xFF.toByte() } + byteArrayOf(0x60)
        assertTrue(ScoreParser.parse(mus(score)) is ScoreResult.Err)
        val ok = byteArrayOf(0x90.toByte(), 69, 70, 0x60)
        assertTrue(ScoreParser.parse(mus(ok, scoreStart = 4))
            is ScoreResult.Err)
        assertTrue(ScoreParser.parse(mus(ok)) is ScoreResult.Ok)
    }

    private fun midi(track: ByteArray, headerLen: Int = 6,
                     trackLen: Int = track.size): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray())
        fun be32(v: Int) { for (i in 3 downTo 0) out.write((v shr (8 * i)) and 0xFF) }
        fun be16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
        be32(headerLen); be16(0); be16(1); be16(96)
        // Pad only plausible headers; oversize claims stay truncated.
        if (headerLen in 7..64) repeat(headerLen - 6) { out.write(0) }
        out.write("MTrk".toByteArray()); be32(trackLen); out.write(track)
        return out.toByteArray()
    }

    @Test fun midiMalformedLengthsRejectedNotHangOrCrash() {
        val goodTrack = byteArrayOf(
            0x00, 0x90.toByte(), 69, 100,
            0x60, 0x80.toByte(), 69, 0,
            0x00, 0xFF.toByte(), 0x2F, 0x00)
        assertTrue(ScoreParser.parse(midi(goodTrack)) is ScoreResult.Ok)
        // Header length wrapping negative / past EOF.
        assertTrue(ScoreParser.parse(midi(goodTrack, headerLen = -1))
            is ScoreResult.Err)
        assertTrue(ScoreParser.parse(midi(goodTrack, headerLen = 9999))
            is ScoreResult.Err)
        // Track length past EOF.
        assertTrue(ScoreParser.parse(midi(goodTrack, trackLen = Int.MAX_VALUE))
            is ScoreResult.Err)
        // Meta length VLQ that wraps / exceeds track (backtrack hang).
        val metaBad = byteArrayOf(0x00, 0xFF.toByte(), 0x01,
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F)
        assertTrue(ScoreParser.parse(midi(metaBad)) is ScoreResult.Err)
        // Overlong delta VLQ.
        val vlqBad = byteArrayOf(0xFF.toByte(), 0xFF.toByte(),
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x00,
            0x90.toByte(), 69, 100)
        assertTrue(ScoreParser.parse(midi(vlqBad)) is ScoreResult.Err)
        // Truncated channel event (missing velocity) not fabricated.
        val trunc = byteArrayOf(0x00, 0x90.toByte(), 69)
        assertTrue(ScoreParser.parse(midi(trunc)) is ScoreResult.Err)
        // Zero tempo.
        val zeroTempo = byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0, 0, 0,
            0x00, 0xFF.toByte(), 0x2F, 0x00)
        assertTrue(ScoreParser.parse(midi(zeroTempo)) is ScoreResult.Err)
    }

    @Test fun deckScoreAndInvertedTierBounds() {
        val c = MusicDeckController()
        assertEquals(0, c.scoreOf(IntensitySample(
            awakeCount = Int.MIN_VALUE,
            painEventsLastSecond = Int.MIN_VALUE,
            killsLastSecond = -5)))
        // floor above ceiling must not throw on map start / tic.
        c.onMapStart(DeckAssignment("E1M1", "D_PSX01", "D_E1M1",
            floorTier = MusicTier.BOSS, ceilingTier = MusicTier.CALM),
            true, true)
        val frame = c.onTic(IntensitySample(awakeCount = 12, bossActive = true))
        assertTrue(frame.mixPermille in 0..1000)
        assertTrue(frame.gainA.isFinite() && frame.gainB.isFinite())
    }

    @Test fun trackerBackwardsTicAndWaveOverflow() {
        val t = IntensityTracker(windowTics = 35)
        t.onPain(100); t.onKill(100)
        assertEquals(1, t.sample(100, 0).painEventsLastSecond)
        // Backwards sample must not resurrect after aging out.
        assertEquals(0, t.sample(200, 0).painEventsLastSecond)
        assertEquals(0, t.sample(50, 0).painEventsLastSecond)
        assertEquals(0, t.sample(50, 0).killsLastSecond)
        // Huge spawn counts cap instead of overflow-wrapping.
        val t2 = IntensityTracker()
        t2.onDirectorWave(Int.MAX_VALUE, 10)
        assertTrue(t2.sample(10, 0).directorWave)
        // Negative awake count clamps.
        assertEquals(0, t2.sample(11, -3).awakeCount)
    }

    @Test fun musicChangerBackwardsTicRestartsDelay() {
        val info = (MusInfo.parse("E1M1\n1 D_ALT\n") as MusInfoResult.Ok).info
        val changer = MusicChanger(info, "E1M1", "D_E1M1", mapOf(3 to 1))
        assertEquals(null, changer.onTic(1000, 3))
        // Timeline resets: fires 30 tics after the reset point,
        // not after catching up to tic 1030.
        assertEquals(null, changer.onTic(0, 3))
        assertEquals("D_ALT", changer.onTic(30, 3))
    }

    private fun oggIdPage(): ByteArray {
        val pkt = ByteArray(30)
        pkt[0] = 1
        "vorbis".toByteArray(Charsets.US_ASCII).copyInto(pkt, 1)
        pkt[11] = 2
        for (i in 0..3) pkt[12 + i] = (44100 shr (8 * i)).toByte()
        pkt[28] = 0xB8.toByte(); pkt[29] = 1
        val out = ByteArrayOutputStream()
        out.write("OggS".toByteArray(Charsets.US_ASCII))
        out.write(0); out.write(2) // BOS
        repeat(8) { out.write(0) } // granule
        for (i in 0..3) out.write((0x1234 shr (8 * i)) and 0xFF)
        repeat(4) { out.write(0) } // seq
        repeat(4) { out.write(0) } // crc placeholder
        out.write(1); out.write(pkt.size); out.write(pkt)
        val bytes = out.toByteArray()
        val crc = OggProbe.crc(bytes, 0, bytes.size)
        for (i in 0..3) bytes[22 + i] = (crc shr (8 * i)).toByte()
        return bytes
    }

    @Test fun catalogBytesCannotBePoisonedByMutation() {
        val source = oggIdPage()
        val catalog = BakedMusicCatalog(mapOf("D_PSX01" to source))
        assertTrue(catalog.isAvailable("D_PSX01"))
        source[0] = 'X'.code.toByte() // mutate caller's array
        val fetched = catalog.bytes("D_PSX01")!!
        assertEquals('O'.code.toByte(), fetched[0])
        fetched[0] = 'X'.code.toByte() // mutate returned array
        assertEquals('O'.code.toByte(), catalog.bytes("D_PSX01")!![0])
        assertTrue(catalog.isAvailable("D_PSX01"))
    }

    @Test fun deckPlayerNanGainAndStaleState() {
        val player = SovereignOggDeckPlayer(
            BakedMusicCatalog(emptyMap()), expectedSampleRate = 44100)
        player.setGain(Double.NaN)
        assertEquals(0.0, player.gain)
        assertFalse(player.start("D_PSX01", loop = true))
        assertFalse(player.failed)
        assertEquals(0, player.sampleRate)
        assertEquals(0, player.renderInto(FloatArray(16), 8, Double.NaN))
    }

    @Test fun voiceBankAndPlayerBadChannelNanScore() {
        val bank = SimpleFmVoiceBank()
        bank.noteOn(99, 69, 100, 0) // must not crash
        bank.control(-1, 7, 100)
        bank.pitchBend(42, 0)
        bank.noteOn(0, 69, 100, 0)
        val out = FloatArray(512)
        bank.renderInto(out, 256, 44100, Double.NaN)
        assertTrue(out.all { it == 0f })

        val player = MusicPlayer()
        player.start(Score(
            listOf(
                ScoreEvent.NoteOn(Double.NaN, 99, 69, 100),
                ScoreEvent.NoteOn(0.0, 0, 69, 100),
            ), Double.NaN, "TEST", 1))
        val buf = FloatArray(1024)
        player.renderInto(buf, 512, Double.NaN)
        assertTrue(buf.all { it.isFinite() })
    }
}
