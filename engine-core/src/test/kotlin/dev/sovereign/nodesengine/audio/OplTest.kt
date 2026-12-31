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
import kotlin.math.abs

/**
 * M6 acceptance: GENMIDI parsing (typed errors + fuzz), OPL math
 * (waveforms/multipliers/levels/envelope), OPL bank rendering
 * (deterministic, block-size invariant, double voice, fixed-pitch
 * percussion), 4-op + rhythm basics, B/OPL setting with fallback,
 * limiter ceiling under OPL load, door/pain/active cosmetic events
 * with playsim hash unchanged. Synthetic fixtures only.
 */
class OplTest {

    /** Synthetic GENMIDI: program 0 double-voice piano-ish, program 1
     *  single flute-ish, percussion 128 fixed-pitch drum. */
    private fun genMidi(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("#OPL_II#".toByteArray())
        fun op(trem: Int, atk: Int, sus: Int, wave: Int, scale: Int, level: Int, fb: Int) {
            out.write(trem); out.write(atk); out.write(sus); out.write(wave)
            out.write(scale); out.write(level); out.write(fb)
        }
        fun voice(modLevel: Int, carLevel: Int, offset: Int) {
            op(0x33, 0xE1, 0x23, 2, 0x80, modLevel, 0x0E) // modulator
            op(0x31, 0xF1, 0xF4, 0, 0x00, carLevel, 0x00) // carrier
            out.write(offset and 0xFF); out.write((offset shr 8) and 0xFF)
        }
        for (i in 0 until 175) {
            val flags = when (i) { 0 -> 4; 128 -> 1; 135 -> 5; else -> 0 }
            out.write(flags); out.write(0)
            out.write(if (i == 0) 130 else 128) // fine tune
            out.write(if (i >= 128) 36 + (i - 128) / 2 else 0) // fixed note
            voice(0x25, 0x09, -12)
            voice(0x24, 0x0A, -12)
        }
        for (i in 0 until 175) {
            val name = "Instrument $i".toByteArray()
            out.write(name); repeat(32 - name.size) { out.write(0) }
        }
        return out.toByteArray()
    }

    private fun bank(): GenMidiBank =
        (GenMidiParser.parse(genMidi()) as GenMidiResult.Ok).bank

    @Test
    fun `M6 GENMIDI parse fields and typed errors`() {
        val data = genMidi()
        assertEquals(GenMidiParser.EXPECTED_SIZE, data.size)
        val bank = bank()
        assertEquals(175, bank.instruments.size)
        val piano = bank.melodic(0)
        assertTrue(piano.doubleVoice); assertFalse(piano.fixedPitch)
        assertEquals(130, piano.fineTune)
        assertEquals("Instrument 0", piano.name)
        assertEquals(3, piano.voice0.modulator.multiplierCode)
        assertEquals(0x25, piano.voice0.modulator.totalLevel)
        assertEquals(7, piano.voice0.modulator.feedback)
        assertEquals(-12, piano.voice0.baseNoteOffset)
        val drum = bank.percussion(35) // GM 35 -> instrument 128
        assertTrue(drum.fixedPitch)
        assertEquals(36, drum.fixedNote)
        assertTrue(GenMidiParser.parse(ByteArray(4)) is GenMidiResult.Err)
        val badMagic = genMidi().also { it[0] = 'X'.code.toByte() }
        assertTrue((GenMidiParser.parse(badMagic) as GenMidiResult.Err).error
            is GenMidiError.BadMagic)
        val truncated = genMidi().copyOf(5000)
        assertEquals(GenMidiError.Truncated(GenMidiParser.EXPECTED_SIZE, 5000),
            (GenMidiParser.parse(truncated) as GenMidiResult.Err).error)
        // Fuzz: mutations never throw.
        var state = 999
        repeat(500) {
            state = state * 1664525 + 1013904223
            val mutated = genMidi().also { b ->
                val pos = ((state ushr 8) and 0xFFFF) % b.size
                b[pos] = (state and 0xFF).toByte()
            }
            GenMidiParser.parse(mutated) // must not throw
        }
    }

    @Test
    fun `M6 OPL math waveforms multipliers levels envelope`() {
        assertEquals(0.5, OplMath.MULTIPLIERS[0], 1e-9)
        assertEquals(15.0, OplMath.MULTIPLIERS[15], 1e-9)
        assertEquals(0.0, OplMath.waveform(0, 0.0), 1e-9)
        assertEquals(1.0, OplMath.waveform(0, 0.25), 1e-9)
        assertEquals(0.0, OplMath.waveform(1, 0.75), 1e-9) // half-sine silent half
        assertEquals(1.0, OplMath.waveform(2, 0.75), 1e-9) // abs sine
        assertEquals(0.0, OplMath.waveform(4, 1.25), 1e-9) // even-period only
        assertEquals(1.0, OplMath.waveform(6, 0.1), 1e-9)  // square
        assertEquals(1.0, OplMath.levelAmp(0), 1e-9)
        assertTrue(OplMath.levelAmp(63) < 0.01)
        assertEquals(0.0, OplMath.sustainAmp(15), 1e-9)
        assertTrue(OplMath.keyScaleAmp(3, 4186.0) < OplMath.keyScaleAmp(1, 4186.0))
        assertTrue(OplMath.rateTauSeconds(15) < OplMath.rateTauSeconds(8))
        assertTrue(OplMath.rateTauSeconds(0).isInfinite())
        // Envelope: fast attack reaches sustain, release ends.
        val op = OplOperatorState(
            OplOperator(0x21, 0xF4, 0x24, 0, 0, 0, 0), 44100)
        repeat(44100) { op.advanceEnvelope(60, held = true) }
        assertEquals(OplMath.sustainAmp(2), op.envelope, 0.02)
        op.keyOff()
        repeat(44100 * 3) { op.advanceEnvelope(60, held = false) }
        assertTrue(op.done)
    }

    @Test
    fun `M6 OPL bank renders deterministic block invariant double and percussion`() {
        fun render(block: Int): FloatArray {
            val bank = OplVoiceBank(bank())
            bank.noteOn(0, 69, 110, program = 0)   // double voice
            bank.noteOn(1, 57, 90, program = 1)    // single voice
            bank.noteOn(15, 35, 120, program = 0)  // fixed-pitch drum
            bank.noteOn(15, 42, 100, program = 0)  // hat instrument
            val total = 44100
            val out = FloatArray(total * 2)
            var done = 0
            var released = false
            while (done < total) {
                if (!released && done >= 22050) {
                    bank.noteOff(0, 69); bank.noteOff(1, 57); released = true
                }
                val untilRelease = if (released) total - done else 22050 - done
                val n = minOf(block, total - done, untilRelease)
                val slice = FloatArray(n * 2)
                bank.renderInto(slice, n, 44100, 0.8)
                slice.copyInto(out, done * 2)
                done += n
            }
            return out
        }
        val a = render(1260)
        val b = render(4410)
        assertTrue(a.contentEquals(b), "block size changed OPL output")
        val peak = a.maxOf { abs(it) }
        assertTrue(peak > 0.05f, "OPL render silent: peak=$peak")
        // Release tail decays below the held peak.
        val tailPeak = a.copyOfRange(40000 * 2, a.size).maxOf { abs(it) }
        assertTrue(tailPeak < peak, "no release decay")
        // Different program = different timbre (not B-voice clone).
        val bankB = SimpleFmVoiceBank()
        bankB.noteOn(0, 69, 110, program = 0)
        val outB = FloatArray(4410 * 2)
        bankB.renderInto(outB, 4410, 44100, 0.8)
        assertFalse(outB.contentEquals(a.copyOfRange(0, 4410 * 2)))
    }

    @Test
    fun `M6 four-op algorithms and rhythm mode render`() {
        fun op(level: Int) = OplOperator(0x21, 0xF2, 0x28, 0, 0, level, 0)
        for (algo in OplFourOpAlgorithm.values()) {
            val voice = OplFourOpVoice(
                listOf(op(10), op(10), op(10), op(0)), algo, 44100)
            var peak = 0.0
            repeat(4410) { peak = maxOf(peak, abs(voice.sample(440.0, 69))) }
            assertTrue(peak > 0.01, "$algo silent")
            voice.keyOff()
            repeat(44100 * 2) { voice.sample(440.0, 69) }
            assertTrue(voice.done, "$algo never finished")
        }
        for (inst in OplRhythmInstrument.values()) {
            val voice = OplRhythmVoice(inst, 44100)
            var peak = 0.0
            repeat(22050) { peak = maxOf(peak, abs(voice.sample())) }
            assertTrue(peak > 0.05, "$inst silent")
        }
    }

    @Test
    fun `M6 B OPL setting switch and GENMIDI fallback`() {
        val midi = byteArrayOf(
            0x00, 0xC0.toByte(), 0x00,
            0x00, 0x90.toByte(), 69, 110,
            0x60, 0x80.toByte(), 69, 64,
        )
        fun smf(): ByteArray {
            val out = ByteArrayOutputStream()
            fun be32(v: Int) { for (i in 3 downTo 0) out.write((v shr (8 * i)) and 0xFF) }
            fun be16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
            out.write("MThd".toByteArray()); be32(6); be16(0); be16(1); be16(96)
            out.write("MTrk".toByteArray()); be32(midi.size); out.write(midi)
            return out.toByteArray()
        }
        val wadOpl = (WadParser.parse(SyntheticWad.build(lumps = listOf(
            "GENMIDI" to genMidi(), "D_E1M1" to smf(),
        ))) as WadResult.Ok).wad
        val engine = AudioEngine(wadOpl)
        assertTrue(engine.oplAvailable)
        assertTrue(engine.startMusic(wadOpl, "D_E1M1"))
        assertTrue(engine.activeMusicBankName.contains("simple"))
        engine.settings = AudioSettings(musicBank = MusicBankKind.OPL)
        val oplRender = engine.render(4410)
        assertTrue(engine.activeMusicBankName.contains("opl"))
        assertTrue(oplRender.maxOf { abs(it) } > 0.01f)
        assertTrue(oplRender.maxOf { abs(it) } <= Limiter.CEILING)
        engine.settings = AudioSettings(musicBank = MusicBankKind.SIMPLE_FM)
        engine.render(1260)
        assertTrue(engine.activeMusicBankName.contains("simple"))

        // No GENMIDI: OPL request falls back to B, still audible.
        val wadPlain = (WadParser.parse(SyntheticWad.build(lumps = listOf(
            "D_E1M1" to smf(),
        ))) as WadResult.Ok).wad
        val fallback = AudioEngine(wadPlain,
            AudioSettings(musicBank = MusicBankKind.OPL))
        assertFalse(fallback.oplAvailable)
        assertTrue(fallback.startMusic(wadPlain, "D_E1M1"))
        val rendered = fallback.render(4410)
        assertTrue(fallback.activeMusicBankName.contains("simple"))
        assertTrue(rendered.maxOf { abs(it) } > 0.01f)
    }

    @Test
    fun `M6 limiter ceiling under dense OPL load`() {
        val wad = (WadParser.parse(SyntheticWad.build(lumps = listOf(
            "GENMIDI" to genMidi(),
        ))) as WadResult.Ok).wad
        val engine = AudioEngine(wad, AudioSettings(
            musicVolume = 1.0, musicBank = MusicBankKind.OPL))
        engine.applyMusicBankSelection()
        val bank = engine.music.voiceBank as OplVoiceBank
        for (ch in 0 until 12) for (n in 0 until 3) {
            bank.noteOn(ch, 48 + n * 12 + ch, 127, program = 0)
        }
        val out = engine.render(44100)
        val peak = out.maxOf { abs(it) }
        assertTrue(peak <= Limiter.CEILING, "peak $peak over ceiling")
        assertTrue(Limiter.peakDbfs(peak) <= -1.5)
    }

    @Test
    fun `M6 door pain active events cosmetic hash unchanged`() {
        fun registries(): EngineRegistries {
            val r = EngineRegistries()
            r.linedefSpecials.register(LinedefSpecial(
                1, "door", false, SpecialTrigger.USE, SpecialKind.DOOR,
                true, null, 2 shl 16, 150, tagged = false))
            r.things.register(ThingDefinition(
                ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER),
                directorCost = 10, monster = true, painChance = 255,
                attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true))
            r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1,
                damageMax = 20, meleeRange = 64))
            r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2,
                AmmoType.BULLETS, 1, 1, 15, 0, 14))
            return r
        }
        fun run(withAudio: Boolean): Pair<String, AudioEngine?> {
            val wadBytes = SyntheticMapWad.threeRoom(
                midCeil = 0, dividerSpecial = 1,
                extraThings = listOf(intArrayOf(288, 0, 180, 3004, 7)))
            val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
            val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
            val sim = Simulator(map, registries(), 42, skill = 3)
            val audio = if (withAudio) AudioEngine(wad) else null
            repeat(700) { tic ->
                val cmd = when {
                    tic == 61 -> TicCmd(buttons = TicCmd.BUTTON_USE)
                    tic < 60 -> TicCmd(forward = 50)
                    tic % 35 == 0 -> TicCmd(buttons = TicCmd.BUTTON_FIRE)
                    else -> TicCmd.EMPTY
                }
                sim.tick(cmd)
                audio?.consumeSimEvents(sim)
                audio?.render(1260)
            }
            // Direct pain/active/player-pain event proof (deterministic).
            val monster = sim.things.firstOrNull { it.type == 3004 }
            if (monster != null && monster.alive) {
                sim.damageThing(monster, 1, -2)
            }
            sim.damagePlayer(5, -1)
            audio?.consumeSimEvents(sim)
            return sim.stateHash() to audio
        }
        val (hashOff, _) = run(false)
        val (hashOn, audio) = run(true)
        assertEquals(hashOff, hashOn, "M6 audio events changed playsim state")
        val logicals = audio!!.eventLog.map { it.logical }
        assertTrue(logicals.any { it.startsWith("door.") },
            "no door sound event: $logicals")
        assertTrue(logicals.any { it == "player.pain" },
            "no player pain event: $logicals")
    }
}
