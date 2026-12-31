package dev.sovereign.nodesengine.audio

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** M5 acceptance: DMX/MUS/MIDI parsing (typed errors), limiter
 *  ceiling -1.5 dBTP, channel stealing/singular, positional pan/gain,
 *  sequencer loop + block-size invariance, catalog, settings
 *  mute/pause, and the cosmetic proof (playsim hash identical with
 *  audio consumed vs not). Synthetic fixtures only. */
class AudioTest {

    private fun dmx(rate: Int = 22050, seconds: Double = 0.25, freq: Double = 440.0): ByteArray {
        val n = (rate * seconds).toInt()
        val out = ByteArrayOutputStream()
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        fun le32(v: Int) { for (i in 0..3) out.write((v shr (8 * i)) and 0xFF) }
        le16(3); le16(rate); le32(n)
        for (i in 0 until n) out.write((128 + 100 * sin(2 * PI * freq * i / rate)).toInt())
        return out.toByteArray()
    }

    /** MUS: program 0 ch0, note 69 on (vol 110), delay 70 ticks
     *  (0.5s at 140Hz), note off, delay 70, score end. */
    private fun mus(): ByteArray {
        val score = byteArrayOf(
            0x40, 0x00, 0x00,              // controller ch0: instrument 0 (not last)
            (0x90).toByte(), (69 or 0x80).toByte(), 110, // play ch0 last, note+vol
            70,                            // delay 70
            (0x80).toByte(), 69,           // release ch0 last
            70,                            // delay 70
            (0x60).toByte(),               // score end ch0
        )
        val out = ByteArrayOutputStream()
        out.write("MUS".toByteArray()); out.write(0x1A)
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        le16(score.size); le16(16); le16(1); le16(0); le16(0); le16(0)
        out.write(score)
        return out.toByteArray()
    }

    /** MIDI format 0, division 96, tempo 500000: note 69 on, 96 ticks
     *  (0.5s), note off, end of track. */
    private fun midi(): ByteArray {
        val track = byteArrayOf(
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20, // tempo
            0x00, 0xC0.toByte(), 0x00,                                   // program 0
            0x00, 0x90.toByte(), 69, 110,                                // note on
            0x60, 0x80.toByte(), 69, 64,                                 // +96 ticks, note off
            0x60, 0xFF.toByte(), 0x2F, 0x00,                             // +96, end
        )
        val out = ByteArrayOutputStream()
        fun be32(v: Int) { for (i in 3 downTo 0) out.write((v shr (8 * i)) and 0xFF) }
        fun be16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
        out.write("MThd".toByteArray()); be32(6); be16(0); be16(1); be16(96)
        out.write("MTrk".toByteArray()); be32(track.size); out.write(track)
        return out.toByteArray()
    }

    @Test
    fun `M5-2 DMX parse ok and typed errors`() {
        val ok = DmxSoundParser.parse(dmx()) as SoundResult.Ok
        assertEquals(22050, ok.sample.sampleRate)
        assertEquals(0.25, ok.sample.durationSeconds, 0.01)
        assertTrue(ok.sample.samples.max() > 0.7f)
        assertTrue(DmxSoundParser.parse(ByteArray(4)) is SoundResult.Err)
        val badFormat = dmx().also { it[0] = 9 }
        assertEquals(SoundError.BadFormat(9),
            (DmxSoundParser.parse(badFormat) as SoundResult.Err).error)
        val truncated = dmx().copyOf(100)
        assertTrue((DmxSoundParser.parse(truncated) as SoundResult.Err).error
            is SoundError.Truncated)
        // Fuzz: random mutations never throw.
        var state = 12345
        repeat(500) {
            state = state * 1664525 + 1013904223
            val mutated = dmx().also { b ->
                repeat(8) {
                    state = state * 1664525 + 1013904223
                    b[(state ushr 8) % b.size] = (state ushr 16).toByte()
                }
            }
            DmxSoundParser.parse(mutated)
            ScoreParser.parse(mutated)
        }
    }

    @Test
    fun `M5-1 limiter ceiling minus 1_5 dBTP worst case mix`() {
        assertEquals(-1.5, Limiter.peakDbfs(Limiter.CEILING), 0.01)
        val mixer = Mixer(maxVoices = 32)
        val loud = SoundSample(44100, FloatArray(4410) { 1f })
        repeat(32) { mixer.play(loud, gain = 1.0, priority = 64) }
        val out = mixer.render(4410)
        val peak = out.maxOf { abs(it) }
        assertTrue(peak <= Limiter.CEILING, "peak $peak exceeds ceiling")
        assertTrue(Limiter.peakDbfs(peak) <= -1.5 + 0.001)
        // Quiet signal passes near-identity.
        assertEquals(0.1f, Limiter.limit(0.1f), 0.002f)
        // WAV encoder shape.
        val wav = WavEncoder.encode(out, 44100)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4)))
        assertEquals(44 + out.size * 2, wav.size)
    }

    @Test
    fun `M5-2 channel stealing singular and resample`() {
        val sample = SoundSample(22050, FloatArray(22050) { 0.5f })
        val mixer = Mixer(maxVoices = 4)
        repeat(4) { assertTrue(mixer.play(sample, priority = 10 + it)) }
        // Lower priority than all: dropped.
        assertFalse(mixer.play(sample, priority = 1))
        assertEquals(1, mixer.droppedVoices)
        // Higher priority steals the lowest.
        assertTrue(mixer.play(sample, priority = 100))
        assertEquals(1, mixer.stolenVoices)
        assertEquals(4, mixer.activeVoices)
        // Singular replaces same key.
        val m2 = Mixer()
        m2.play(sample, singularKey = "saw:1"); m2.play(sample, singularKey = "saw:1")
        assertEquals(1, m2.activeVoices)
        // 22050 -> 44100 resample: 1s sample renders ~1s of frames.
        val m3 = Mixer()
        m3.play(sample)
        var frames = 0
        while (m3.activeVoices > 0 && frames < 100_000) { m3.render(1024); frames += 1024 }
        assertTrue(frames in 43_000..46_000, "resampled length $frames")
    }

    @Test
    fun `M5-3 positional gain and pan`() {
        val listener = Listener(0.0, 0.0, 0.0) // facing east
        assertEquals(1.0, Positional.gainPan(listener, 100.0, 0.0).first, 1e-9)
        assertEquals(0.0, Positional.gainPan(listener, 2000.0, 0.0).first, 1e-9)
        val mid = Positional.gainPan(listener, 680.0, 0.0).first
        assertTrue(mid in 0.4..0.6, "mid gain $mid")
        // North of east-facing listener = left = negative pan.
        assertTrue(Positional.gainPan(listener, 0.0, 400.0).second < -0.9)
        // South = right = positive pan.
        assertTrue(Positional.gainPan(listener, 0.0, -400.0).second > 0.9)
        // Muffle reduces gain.
        assertTrue(Positional.gainPan(listener, 100.0, 0.0, muffle = 1.0).first < 0.4)
    }

    @Test
    fun `M5-4 MUS and MIDI parse to same musical shape`() {
        val musScore = (ScoreParser.parse(mus()) as ScoreResult.Ok).score
        assertEquals("MUS", musScore.format)
        assertEquals(1.0, musScore.durationSeconds, 0.02)
        val musOn = musScore.events.filterIsInstance<ScoreEvent.NoteOn>().single()
        assertEquals(69, musOn.note); assertEquals(110, musOn.velocity)
        assertEquals(0.0, musOn.timeSeconds, 1e-9)
        val musOff = musScore.events.filterIsInstance<ScoreEvent.NoteOff>().single()
        assertEquals(0.5, musOff.timeSeconds, 0.02)

        val midiScore = (ScoreParser.parse(midi()) as ScoreResult.Ok).score
        assertEquals("MIDI", midiScore.format)
        val midiOn = midiScore.events.filterIsInstance<ScoreEvent.NoteOn>().single()
        assertEquals(69, midiOn.note)
        val midiOff = midiScore.events.filterIsInstance<ScoreEvent.NoteOff>().single()
        assertEquals(0.5, midiOff.timeSeconds, 0.02)

        assertTrue(ScoreParser.parse(ByteArray(32)) is ScoreResult.Err)
        assertTrue(ScoreParser.parse(byteArrayOf(1, 2)) is ScoreResult.Err)
    }

    @Test
    fun `M5-4 M5-5 sequencer loops and block size does not change output`() {
        fun renderInBlocks(block: Int, totalFrames: Int): FloatArray {
            val player = MusicPlayer()
            player.start((ScoreParser.parse(midi()) as ScoreResult.Ok).score)
            val out = FloatArray(totalFrames * 2)
            var done = 0
            while (done < totalFrames) {
                val n = minOf(block, totalFrames - done)
                val slice = FloatArray(n * 2)
                player.renderInto(slice, n, 0.8)
                slice.copyInto(out, done * 2)
                done += n
            }
            return out
        }
        val total = 44100 * 2 // 2 seconds: score is 1s, must loop
        val a = renderInBlocks(1260, total)
        val b = renderInBlocks(4410, total)
        assertTrue(a.contentEquals(b), "block size changed music output")
        assertTrue(a.maxOf { abs(it) } > 0.05f, "music silent")
        // Second loop second resembles first (same notes retrigger).
        val firstPeak = a.copyOfRange(0, 44100 * 2).maxOf { abs(it) }
        val secondPeak = a.copyOfRange(44100 * 2, total * 2).maxOf { abs(it) }
        assertEquals(firstPeak, secondPeak, 0.05f)
        val player = MusicPlayer()
        player.start((ScoreParser.parse(midi()) as ScoreResult.Ok).score)
        val buf = FloatArray(44100 * 2 * 2)
        player.renderInto(buf, 44100 * 2, 0.8)
        assertTrue(player.loops >= 1, "sequencer did not loop")
    }

    @Test
    fun `M5-4 music catalog mapping`() {
        assertEquals("D_E1M1", MusicCatalog.lumpForMap("E1M1"))
        assertEquals("D_E4M9", MusicCatalog.lumpForMap("e4m9"))
        assertEquals("D_RUNNIN", MusicCatalog.lumpForMap("MAP01"))
        assertEquals("D_ULTIMA", MusicCatalog.lumpForMap("MAP32"))
        assertEquals("D_CUSTOM", MusicCatalog.lumpForMap("MAP01", mapOf("MAP01" to "D_CUSTOM")))
        // MAP33 is assigned (Op20b, R84) and lives on a per-lump override;
        // MAP99 is reserved/never assigned, so it is the unknown-map example.
        assertNull(MusicCatalog.lumpForMap("MAP99"))
        assertNull(MusicCatalog.lumpForMap("TITLE"))
    }

    @Test
    fun `M5-6 settings mute pause volumes and missing lump silence`() {
        val wad = (WadParser.parse(SyntheticWad.build(lumps = listOf(
            "DSPISTOL" to dmx(), "D_E1M1" to midi(),
        ))) as WadResult.Ok).wad
        val engine = AudioEngine(wad)
        assertTrue(engine.play("weapon.pistol", tic = 1))
        assertFalse(engine.play("weapon.bfg9000", tic = 2)) // missing lump: silent, logged
        assertTrue(engine.eventLog.last().missing)
        assertTrue(engine.startMusic(wad, "D_E1M1"))
        val audible = engine.render(4410)
        assertTrue(audible.maxOf { abs(it) } > 0.01f)
        engine.settings = AudioSettings(muted = true)
        assertTrue(engine.render(4410).all { it == 0f })
        engine.settings = AudioSettings(paused = true)
        val posBefore = engine.music.positionSeconds
        assertTrue(engine.render(4410).all { it == 0f })
        assertEquals(posBefore, engine.music.positionSeconds, 1e-9)
        engine.settings = AudioSettings(musicVolume = 0.0, sfxVolume = 0.0)
        assertTrue(engine.render(4410).all { it == 0f })
        val sink = NullAudioSink()
        engine.settings = AudioSettings()
        engine.renderToSink(1260, sink)
        assertEquals(1260, sink.framesWritten)
        assertTrue(sink.peak <= Limiter.CEILING)
    }

    @Test
    fun `M5-7 cosmetic proof playsim hash identical audio on and off`() {
        fun registries(): EngineRegistries {
            val r = EngineRegistries()
            r.things.register(ThingDefinition(
                ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER),
                directorCost = 10, monster = true, painChance = 200,
                attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true))
            r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
            r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
            return r
        }
        fun run(withAudio: Boolean): Pair<String, AudioEngine?> {
            val wadBytes = SyntheticMapWad.threeRoom(
                midCeil = 128, dividerSpecial = 0,
                extraThings = listOf(intArrayOf(96, 0, 180, 3004, 7)))
            val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
            val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
            val sim = Simulator(map, registries(), 42, skill = 3)
            val audio = if (withAudio) AudioEngine(wad).also {
                it.bank.register(SoundDefinition("weapon.pistol", "DSPISTOL"))
            } else null
            repeat(350) { tic ->
                val cmd = when {
                    tic % 35 == 0 -> TicCmd(buttons = TicCmd.BUTTON_FIRE)
                    tic < 100 -> TicCmd(forward = 25)
                    else -> TicCmd.EMPTY
                }
                sim.tick(cmd)
                audio?.consumeSimEvents(sim)
                audio?.render(1260)
            }
            return sim.stateHash() to audio
        }
        val (hashOff, _) = run(false)
        val (hashOn, audio) = run(true)
        assertEquals(hashOff, hashOn, "audio changed playsim state")
        assertTrue(audio!!.eventLog.isNotEmpty(), "no sound events consumed")
        assertTrue(audio.eventLog.any { it.logical == "weapon.pistol" })
    }
}
