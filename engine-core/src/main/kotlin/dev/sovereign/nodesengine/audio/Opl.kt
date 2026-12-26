package dev.sovereign.nodesengine.audio

import dev.sovereign.nodesengine.wad.WadFile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin

/**
 * M6 clean-room OPL voices (D3 follow-up: B architecture, OPL later —
 * this is the later). YM3812/YMF262-style FM synthesis implemented
 * from chip documentation and mathematics only.
 *
 * Source log (M6): GENMIDI lump layout and DMX operator fields from
 * format documentation (header "#OPL_II#", 175 instrument records of
 * 36 bytes, then 175 names of 32 bytes); operator register semantics
 * (0x20 AM/VIB/EG/KSR/MULT, 0x40 KSL/TL, 0x60 AR/DR, 0x80 SL/RR,
 * 0xC0 feedback/connection, 0xE0 waveform) from Yamaha OPL family
 * documentation; multiplier table and waveform shapes from the same
 * documentation, generated here from math. NO existing OPL emulator
 * source (Nuked, DBOPL, or any other) was consulted or copied.
 *
 * Labeled approximations: envelope rate curves are exponential fits
 * to documented attack/decay time ranges, not cycle-exact chip
 * timing; KSL is a dB/octave fit, not the chip lookup table;
 * tremolo/vibrato depths are documented nominal values; feedback
 * gain doubles per step from a nominal base; fine-tune byte maps
 * linearly around center 128; double-voice second voice gets a
 * nominal 4-cent detune. Timbre is OPL-shaped, not bit-exact silicon.
 */

// ---------------------------------------------------------------- GENMIDI

/** One FM operator, DMX/GENMIDI field order (documented). */
data class OplOperator(
    val tremoloVibratoEgKsrMult: Int, // reg 0x20
    val attackDecay: Int,             // reg 0x60
    val sustainRelease: Int,          // reg 0x80
    val waveform: Int,                // reg 0xE0 (0..7)
    val keyScale: Int,                // reg 0x40 high bits (KSL << 6)
    val totalLevel: Int,              // reg 0x40 low 6 bits (0=loudest)
    val feedbackConnection: Int,      // reg 0xC0 low bits
) {
    val multiplierCode: Int get() = tremoloVibratoEgKsrMult and 0x0F
    val keyScaleRate: Boolean get() = tremoloVibratoEgKsrMult and 0x10 != 0
    val sustainedEg: Boolean get() = tremoloVibratoEgKsrMult and 0x20 != 0
    val vibrato: Boolean get() = tremoloVibratoEgKsrMult and 0x40 != 0
    val tremolo: Boolean get() = tremoloVibratoEgKsrMult and 0x80 != 0
    val attackRate: Int get() = (attackDecay shr 4) and 0x0F
    val decayRate: Int get() = attackDecay and 0x0F
    val sustainLevel: Int get() = (sustainRelease shr 4) and 0x0F
    val releaseRate: Int get() = sustainRelease and 0x0F
    val keyScaleLevel: Int get() = (keyScale shr 6) and 0x03
    val feedback: Int get() = (feedbackConnection shr 1) and 0x07
    val additive: Boolean get() = feedbackConnection and 0x01 != 0
}

/** One 2-operator voice: modulator + carrier + base note offset. */
data class OplVoiceDef(
    val modulator: OplOperator,
    val carrier: OplOperator,
    val baseNoteOffset: Int, // semitones, signed
)

data class GenMidiInstrument(
    val flags: Int,
    val fineTune: Int,   // centered at 128 (documented DMX field)
    val fixedNote: Int,  // used when FLAG_FIXED_PITCH
    val voice0: OplVoiceDef,
    val voice1: OplVoiceDef,
    val name: String,
) {
    val fixedPitch: Boolean get() = flags and FLAG_FIXED_PITCH != 0
    val doubleVoice: Boolean get() = flags and FLAG_DOUBLE_VOICE != 0
    companion object {
        const val FLAG_FIXED_PITCH = 0x01
        const val FLAG_DOUBLE_VOICE = 0x04
    }
}

class GenMidiBank(val instruments: List<GenMidiInstrument>) {
    fun melodic(program: Int): GenMidiInstrument =
        instruments[program.coerceIn(0, 127)]
    /** Percussion: GM note 35..81 -> instruments 128..174. */
    fun percussion(note: Int): GenMidiInstrument =
        instruments[(128 + (note - 35)).coerceIn(128, instruments.size - 1)]
}

sealed interface GenMidiError {
    data class TooSmall(val size: Int) : GenMidiError
    data class BadMagic(val magic: String) : GenMidiError
    data class Truncated(val expected: Int, val actual: Int) : GenMidiError
}

sealed interface GenMidiResult {
    data class Ok(val bank: GenMidiBank) : GenMidiResult
    data class Err(val error: GenMidiError) : GenMidiResult
}

/**
 * GENMIDI parser (documented DMX layout): 8-byte "#OPL_II#" header,
 * 175 records x 36 bytes (u16 flags, u8 fine tune, u8 fixed note,
 * two 16-byte voices; voice = 7-byte modulator, 7-byte carrier,
 * i16 base note offset), then 175 names x 32 bytes NUL-padded.
 * Total 11908 bytes. Extra trailing bytes are ignored (labeled).
 */
object GenMidiParser {
    const val INSTRUMENT_COUNT = 175
    const val EXPECTED_SIZE = 8 + INSTRUMENT_COUNT * 36 + INSTRUMENT_COUNT * 32

    fun parse(data: ByteArray): GenMidiResult {
        if (data.size < 8) return GenMidiResult.Err(GenMidiError.TooSmall(data.size))
        val magic = data.copyOfRange(0, 8).decodeToString()
        if (magic != "#OPL_II#") return GenMidiResult.Err(GenMidiError.BadMagic(magic))
        if (data.size < EXPECTED_SIZE)
            return GenMidiResult.Err(GenMidiError.Truncated(EXPECTED_SIZE, data.size))
        fun u8(at: Int) = data[at].toInt() and 0xFF
        fun i16(at: Int): Int {
            val v = u8(at) or (u8(at + 1) shl 8)
            return if (v >= 0x8000) v - 0x10000 else v
        }
        fun operator(at: Int) = OplOperator(
            u8(at), u8(at + 1), u8(at + 2), u8(at + 3) and 0x07,
            u8(at + 4) and 0xC0, u8(at + 5) and 0x3F, u8(at + 6) and 0x0F,
        )
        // Base offset is semitones; clamp malformed i16 values so
        // 2^(offset/12) can never overflow to Inf/NaN in the synth.
        fun voice(at: Int) = OplVoiceDef(operator(at), operator(at + 7),
            i16(at + 14).coerceIn(-64, 64))
        val namesBase = 8 + INSTRUMENT_COUNT * 36
        val instruments = (0 until INSTRUMENT_COUNT).map { i ->
            val rec = 8 + i * 36
            val nameBytes = data.copyOfRange(namesBase + i * 32, namesBase + (i + 1) * 32)
            val name = nameBytes.decodeToString().trimEnd('\u0000', ' ')
            GenMidiInstrument(
                flags = u8(rec) or (u8(rec + 1) shl 8),
                fineTune = u8(rec + 2),
                fixedNote = u8(rec + 3),
                voice0 = voice(rec + 4),
                voice1 = voice(rec + 20),
                name = name,
            )
        }
        return GenMidiResult.Ok(GenMidiBank(instruments))
    }

    fun fromWad(wad: WadFile?): GenMidiResult? =
        wad?.lump("GENMIDI")?.data?.let { parse(it) }
}

// ---------------------------------------------------------------- synth core

/** Documented OPL multiplier table for MULT codes 0..15. */
object OplMath {
    val MULTIPLIERS = doubleArrayOf(
        0.5, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0,
        8.0, 9.0, 10.0, 10.0, 12.0, 12.0, 15.0, 15.0,
    )

    /**
     * Waveform shapes 0..7 from documentation, generated from math.
     * [phase] in cycles. 0 sine, 1 half-sine, 2 abs-sine,
     * 3 quarter-sine, 4 sine on even periods, 5 abs-sine on even
     * periods, 6 square, 7 derived square (exponential approx).
     */
    fun waveform(shape: Int, phase: Double): Double {
        val frac = phase - kotlin.math.floor(phase)
        val period = kotlin.math.floor(phase).toLong()
        val s = sin(2 * PI * frac)
        return when (shape and 7) {
            0 -> s
            1 -> if (frac < 0.5) s else 0.0
            2 -> abs(s)
            3 -> if (frac < 0.25) sin(2 * PI * frac) else 0.0
            4 -> if (period % 2L == 0L) s else 0.0
            5 -> if (period % 2L == 0L) abs(s) else 0.0
            6 -> if (frac < 0.5) 1.0 else -1.0
            else -> {
                // Derived square: exponential pulse train approx.
                val t = if (frac < 0.5) frac * 2 else (frac - 0.5) * 2
                val sign = if (frac < 0.5) 1.0 else -1.0
                sign * exp(-3.0 * t)
            }
        }
    }

    /** Total level: 0.75 dB per step, 0 = loudest (documented). */
    fun levelAmp(totalLevel: Int): Double =
        10.0.pow(-0.75 * totalLevel.coerceIn(0, 63) / 20.0)

    /** Sustain level: 3 dB per step; 15 = effectively silent. */
    fun sustainAmp(sustainLevel: Int): Double =
        if (sustainLevel >= 15) 0.0 else 10.0.pow(-3.0 * sustainLevel / 20.0)

    /** KSL fit: 0 / 1.5 / 3 / 6 dB per octave above middle C. */
    fun keyScaleAmp(ksl: Int, freqHz: Double): Double {
        val dbPerOctave = when (ksl and 3) { 0 -> 0.0; 1 -> 1.5; 2 -> 3.0; else -> 6.0 }
        if (dbPerOctave == 0.0 || freqHz <= 261.63) return 1.0
        return 10.0.pow(-dbPerOctave * log2(freqHz / 261.63) / 20.0)
    }

    /**
     * Envelope time constant (seconds) for a rate 0..15: documented
     * OPL rates roughly halve the time per step from ~2.8 s at rate 1
     * to near-instant at 15; rate 0 = no movement. Exponential fit,
     * labeled approximation.
     */
    fun rateTauSeconds(rate: Int): Double = when {
        rate <= 0 -> Double.POSITIVE_INFINITY
        rate >= 15 -> 0.0005
        else -> 2.8 * 2.0.pow(-(rate - 1).toDouble()) / 4.0
    }
}

/** Running operator: phase + ADSR envelope state. */
class OplOperatorState(val def: OplOperator, private val sampleRate: Int) {
    var phase: Double = 0.0 // cycles
    var envelope: Double = 0.0
    var stage: Int = STAGE_ATTACK; private set
    var ageSeconds: Double = 0.0; private set
    private var prevOut: Double = 0.0
    private var prevPrevOut: Double = 0.0

    fun keyOff() { if (stage != STAGE_DONE) stage = STAGE_RELEASE }
    val done: Boolean get() = stage == STAGE_DONE

    private fun coeff(rate: Int, note: Int): Double {
        var r = rate
        if (def.keyScaleRate && r in 1..14) {
            // KSR: higher notes envelope faster (documented direction;
            // magnitude is a labeled approximation).
            r = (r + (note - 60) / 24).coerceIn(1, 15)
        }
        val tau = OplMath.rateTauSeconds(r)
        return if (tau.isInfinite()) 0.0 else 1.0 - exp(-1.0 / (sampleRate * tau))
    }

    /** Advance envelope one sample; returns envelope amplitude 0..1. */
    fun advanceEnvelope(note: Int, held: Boolean): Double {
        ageSeconds += 1.0 / sampleRate
        when (stage) {
            STAGE_ATTACK -> {
                if (def.attackRate >= 15) envelope = 1.0
                else envelope += (1.0 - envelope) * coeff(def.attackRate, note)
                if (envelope >= 0.999) { envelope = 1.0; stage = STAGE_DECAY }
            }
            STAGE_DECAY -> {
                val target = OplMath.sustainAmp(def.sustainLevel)
                envelope += (target - envelope) * coeff(def.decayRate, note)
                if (abs(envelope - target) < 0.001) {
                    envelope = target
                    stage = if (def.sustainedEg && held) STAGE_SUSTAIN else STAGE_RELEASE
                }
            }
            STAGE_SUSTAIN -> if (!held) stage = STAGE_RELEASE
            STAGE_RELEASE -> {
                if (def.releaseRate <= 0) {
                    // Rate 0 release is near-frozen on chip; decay very
                    // slowly so voices still terminate (labeled).
                    envelope *= exp(-1.0 / (sampleRate * 8.0))
                } else {
                    envelope += (0.0 - envelope) * coeff(def.releaseRate, note)
                }
                if (envelope < 0.0005) { envelope = 0.0; stage = STAGE_DONE }
            }
        }
        return envelope
    }

    /**
     * One sample. [freqHz] base frequency before multiplier,
     * [phaseModCycles] external modulation in cycles (from modulator
     * operator output), [note] for KSR. Feedback applies the
     * documented self-modulation using the average of the last two
     * outputs, gain doubling per feedback step (nominal base).
     */
    fun sample(freqHz: Double, phaseModCycles: Double, note: Int, held: Boolean): Double {
        if (!freqHz.isFinite() || freqHz < 0.0 || sampleRate <= 0) return 0.0
        val env = advanceEnvelope(note, held)
        var mod = phaseModCycles
        if (def.feedback > 0) {
            val fbGain = PI * 2.0.pow(def.feedback - 8.0)
            mod += (prevOut + prevPrevOut) * 0.5 * fbGain / (2 * PI)
        }
        var tremoloGain = 1.0
        if (def.tremolo) {
            // Documented AM rate ~3.7 Hz; depth nominal (labeled).
            tremoloGain = 1.0 - 0.12 * (0.5 + 0.5 * sin(2 * PI * 3.7 * ageSeconds))
        }
        val out = OplMath.waveform(def.waveform, phase + mod) * env * tremoloGain *
            OplMath.levelAmp(def.totalLevel) *
            OplMath.keyScaleAmp(def.keyScaleLevel, freqHz)
        prevPrevOut = prevOut; prevOut = out
        var vibratoCents = 0.0
        if (def.vibrato) vibratoCents = 14.0 * sin(2 * PI * 6.4 * ageSeconds)
        val mult = OplMath.MULTIPLIERS[def.multiplierCode]
        phase += freqHz * mult * 2.0.pow(vibratoCents / 1200.0) / sampleRate
        if (phase > 1_000_000.0) phase %= 1.0
        return out
    }

    companion object {
        const val STAGE_ATTACK = 0
        const val STAGE_DECAY = 1
        const val STAGE_SUSTAIN = 2
        const val STAGE_RELEASE = 3
        const val STAGE_DONE = 4
    }
}

/** 2-operator FM voice (one GENMIDI voice). */
class OplVoiceState(
    val def: OplVoiceDef,
    private val sampleRate: Int,
    private val detuneCents: Double = 0.0,
) {
    val modulator = OplOperatorState(def.modulator, sampleRate)
    val carrier = OplOperatorState(def.carrier, sampleRate)
    var held: Boolean = true
    val done: Boolean get() = carrier.done && modulator.done

    fun keyOff() { held = false; modulator.keyOff(); carrier.keyOff() }

    /** One sample at [noteFreqHz] (before base offset/detune). */
    fun sample(noteFreqHz: Double, note: Int): Double {
        val freq = noteFreqHz *
            2.0.pow((def.baseNoteOffset * 100.0 + detuneCents) / 1200.0)
        val modOut = modulator.sample(freq, 0.0, note, held)
        return if (def.modulator.additive) {
            // Additive connection: both operators audible.
            (modOut + carrier.sample(freq, 0.0, note, held)) * 0.7
        } else {
            // FM: modulator output phase-modulates carrier. Index
            // scale nominal (labeled): full modulator swing ~ 2 cycles.
            carrier.sample(freq, modOut * 2.0, note, held)
        }
    }
}

/**
 * 4-operator basics (OPL3-style algorithms): serial chain,
 * two FM pairs in parallel, and all-additive. GENMIDI double-voice
 * instruments render as two 2-op voices in the bank (documented DMX
 * behavior); this chain is the engine's 4-op building block for
 * Sovereign/ID24 content.
 */
enum class OplFourOpAlgorithm { SERIAL, PARALLEL_PAIRS, ADDITIVE }

class OplFourOpVoice(
    defs: List<OplOperator>,
    val algorithm: OplFourOpAlgorithm,
    private val sampleRate: Int,
) {
    private val ops = defs.take(4).map { OplOperatorState(it, sampleRate) }
    var held: Boolean = true
    val done: Boolean get() = ops.all { it.done }
    fun keyOff() { held = false; ops.forEach { it.keyOff() } }

    fun sample(freqHz: Double, note: Int): Double {
        if (ops.size < 4) return 0.0
        return when (algorithm) {
            OplFourOpAlgorithm.SERIAL -> {
                var mod = 0.0
                var out = 0.0
                for (op in ops) { out = op.sample(freqHz, mod * 2.0, note, held); mod = out }
                out
            }
            OplFourOpAlgorithm.PARALLEL_PAIRS -> {
                val m1 = ops[0].sample(freqHz, 0.0, note, held)
                val c1 = ops[1].sample(freqHz, m1 * 2.0, note, held)
                val m2 = ops[2].sample(freqHz, 0.0, note, held)
                val c2 = ops[3].sample(freqHz, m2 * 2.0, note, held)
                (c1 + c2) * 0.7
            }
            OplFourOpAlgorithm.ADDITIVE ->
                ops.sumOf { it.sample(freqHz, 0.0, note, held) } * 0.5
        }
    }
}

/**
 * OPL rhythm mode basics (documented BD/SD/TT/HH/CYM operators):
 * bass drum and tom are pitched FM, snare/hat/cymbal add
 * deterministic noise. Standalone synth capability; DMX/GENMIDI
 * percussion in the bank uses melodic channels (documented), so the
 * bank does not route through rhythm mode.
 */
enum class OplRhythmInstrument { BASS_DRUM, SNARE, TOM, HI_HAT, CYMBAL }

class OplRhythmVoice(
    val instrument: OplRhythmInstrument,
    private val sampleRate: Int,
    seed: Int = 0x5EED,
) {
    private var phase = 0.0
    private var age = 0.0
    private var noiseState = seed
    val done: Boolean get() = age > 1.5

    fun sample(): Double {
        noiseState = noiseState * 1664525 + 1013904223
        val noise = ((noiseState ushr 9) and 0xFFFF) / 32768.0 - 1.0
        val t = age
        val out = when (instrument) {
            OplRhythmInstrument.BASS_DRUM ->
                sin(2 * PI * phase) * exp(-t * 18.0)
            OplRhythmInstrument.SNARE ->
                (noise * 0.7 + sin(2 * PI * phase) * 0.4) * exp(-t * 26.0)
            OplRhythmInstrument.TOM ->
                sin(2 * PI * phase) * exp(-t * 14.0)
            OplRhythmInstrument.HI_HAT -> noise * exp(-t * 70.0) * 0.5
            OplRhythmInstrument.CYMBAL -> noise * exp(-t * 7.0) * 0.45
        }
        val freq = when (instrument) {
            OplRhythmInstrument.BASS_DRUM -> 120.0 * exp(-t * 28.0) + 42.0
            OplRhythmInstrument.SNARE -> 185.0
            OplRhythmInstrument.TOM -> 140.0
            else -> 0.0
        }
        phase += freq / sampleRate
        age += 1.0 / sampleRate
        return out
    }
}

// ---------------------------------------------------------------- bank

/**
 * OPL+GENMIDI voice bank behind the M5 [MusicVoiceBank] interface.
 * Melodic channels use program instruments; channel 15 uses
 * GENMIDI percussion (128 + note-35) with fixed pitch where flagged.
 * Double-voice instruments render both voices (second detuned a
 * nominal 4 cents, labeled). Deterministic: same event sequence and
 * block sizes = identical floats; block size does not affect output
 * because voices advance per sample.
 */
class OplVoiceBank(
    private val genMidi: GenMidiBank,
    private val sampleRate: Int = AudioEngine.DEFAULT_SAMPLE_RATE,
) : MusicVoiceBank {
    override val name = "opl-genmidi (M6)"

    private class NoteVoice(
        val channel: Int, val note: Int, val velocity: Int,
        val instrument: GenMidiInstrument,
        val voices: List<OplVoiceState>,
        val playNote: Int,
    ) {
        var ageSeconds: Double = 0.0
        val done: Boolean get() = voices.all { it.done } || ageSeconds > 30.0
    }

    private val notes = mutableListOf<NoteVoice>()
    private val channelVolume = DoubleArray(16) { 0.85 }
    private val channelPan = DoubleArray(16) { 0.0 }
    private val channelBend = DoubleArray(16) { 0.0 }
    val activeNotes: Int get() = notes.size

    override fun noteOn(channel: Int, note: Int, velocity: Int, program: Int) {
        if (channel !in 0..15) return
        val note = note.coerceIn(0, 127)
        val velocity = velocity.coerceIn(0, 127)
        if (velocity <= 0) { noteOff(channel, note); return }
        val percussion = channel == 15
        val instrument = if (percussion) genMidi.percussion(note)
            else genMidi.melodic(program)
        notes.removeAll { it.channel == channel && it.note == note }
        if (notes.size >= MAX_NOTES) notes.removeAt(0)
        val playNote = if (instrument.fixedPitch)
            instrument.fixedNote.coerceIn(0, 127) else note
        val voices = if (instrument.doubleVoice) listOf(
            OplVoiceState(instrument.voice0, sampleRate),
            OplVoiceState(instrument.voice1, sampleRate, detuneCents = 4.0),
        ) else listOf(OplVoiceState(instrument.voice0, sampleRate))
        notes += NoteVoice(channel, note, velocity, instrument, voices, playNote)
    }

    override fun noteOff(channel: Int, note: Int) {
        notes.filter { it.channel == channel && it.note == note }
            .forEach { nv -> nv.voices.forEach { it.keyOff() } }
    }

    override fun control(channel: Int, controller: Int, value: Int) {
        if (channel !in 0..15) return
        val value = value.coerceIn(0, 127)
        when (controller) {
            7 -> channelVolume[channel] = value / 127.0
            10 -> channelPan[channel] = (value - 64) / 64.0
            120, 123 -> notes.removeAll { it.channel == channel }
        }
    }

    override fun pitchBend(channel: Int, value: Int) {
        if (channel !in 0..15) return
        channelBend[channel] = value.coerceIn(-8192, 8191) / 8192.0 * 2.0
    }

    override fun allNotesOff() = notes.clear()

    override fun renderInto(out: FloatArray, frames: Int, sampleRate: Int, gain: Double) {
        if (sampleRate <= 0) return
        val frames = frames.coerceIn(0, out.size / 2)
        val gain = if (gain.isFinite()) gain.coerceIn(0.0, 4.0) else 0.0
        val done = mutableListOf<NoteVoice>()
        for (nv in notes) {
            val pan = channelPan[nv.channel].coerceIn(-1.0, 1.0)
            val angle = (pan + 1) * PI / 4
            // Velocity attenuation approx: up to ~18 dB at vel 1.
            val velAmp = 10.0.pow(-18.0 * (127 - nv.velocity) / 127.0 / 20.0)
            val voiceScale = if (nv.voices.size > 1) 0.71 else 1.0
            val amp = gain * channelVolume[nv.channel] * velAmp * voiceScale * 0.55
            val gainL = (amp * cos(angle)).toFloat()
            val gainR = (amp * sin(angle)).toFloat()
            val fineCents = (nv.instrument.fineTune - 128) * 0.78125
            val freq = 440.0 * 2.0.pow(
                (nv.playNote - 69 + channelBend[nv.channel]) / 12.0 +
                    fineCents / 1200.0)
            for (f in 0 until frames) {
                var s = 0.0
                for (voice in nv.voices) s += voice.sample(freq, nv.playNote)
                out[f * 2] += (s * gainL).toFloat()
                out[f * 2 + 1] += (s * gainR).toFloat()
                nv.ageSeconds += 1.0 / sampleRate
            }
            if (nv.done) done += nv
        }
        notes.removeAll(done)
    }

    companion object { const val MAX_NOTES = 36 }
}
