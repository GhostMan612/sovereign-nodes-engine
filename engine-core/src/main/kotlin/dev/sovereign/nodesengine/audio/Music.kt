package dev.sovereign.nodesengine.audio

import dev.sovereign.nodesengine.wad.WadFile
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * M5 music (D3 = B): MUS + Standard MIDI sequencer feeding pluggable
 * [MusicVoiceBank] voices. M5 ships designed FM/wavetable voices
 * ([SimpleFmVoiceBank]); a clean-room OPL+GENMIDI bank plugs into the
 * same interface in a later milestone without sequencer changes.
 *
 * Formats from documentation only (source log M5): MUS event stream
 * (DMX) and SMF MIDI (Freedoom ships MIDI music lumps; commercial
 * IWADs ship MUS — both must play). Rendering is deterministic:
 * same score + same render block sizes = identical floats; block
 * size does not affect output (events are sample-scheduled).
 */

sealed interface ScoreEvent {
    val timeSeconds: Double
    data class NoteOn(override val timeSeconds: Double, val channel: Int,
                      val note: Int, val velocity: Int) : ScoreEvent
    data class NoteOff(override val timeSeconds: Double, val channel: Int,
                       val note: Int) : ScoreEvent
    data class Program(override val timeSeconds: Double, val channel: Int,
                       val program: Int) : ScoreEvent
    data class Control(override val timeSeconds: Double, val channel: Int,
                       val controller: Int, val value: Int) : ScoreEvent
    data class PitchBend(override val timeSeconds: Double, val channel: Int,
                         val value: Int) : ScoreEvent // -8192..8191
}

class Score(val events: List<ScoreEvent>, val durationSeconds: Double,
            val format: String, val channelsUsed: Int)

sealed interface ScoreError {
    data class TooSmall(val size: Int) : ScoreError
    data class BadMagic(val magic: String) : ScoreError
    data class Truncated(val at: Int, val size: Int) : ScoreError
    data class Unsupported(val what: String) : ScoreError
}

sealed interface ScoreResult {
    data class Ok(val score: Score) : ScoreResult
    data class Err(val error: ScoreError) : ScoreResult
}

object ScoreParser {
    fun parse(data: ByteArray): ScoreResult = when {
        data.size >= 4 && data[0] == 'M'.code.toByte() && data[1] == 'U'.code.toByte() &&
            data[2] == 'S'.code.toByte() -> MusParser.parse(data)
        data.size >= 4 && data.copyOfRange(0, 4).contentEquals("MThd".toByteArray()) ->
            MidiParser.parse(data)
        data.size < 4 -> ScoreResult.Err(ScoreError.TooSmall(data.size))
        else -> ScoreResult.Err(ScoreError.BadMagic(
            data.copyOfRange(0, 4).joinToString("") { (it.toInt() and 0xFF).toChar().toString() }))
    }
}

/**
 * MUS (documented DMX format): header "MUS\x1A", u16 score length,
 * u16 score start, u16 primary channels, u16 secondary channels,
 * u16 instrument count, u16 reserved, instrument list; then event
 * groups. Event byte: bit7 = last in group, bits6-4 type, bits3-0
 * channel (15 = percussion). Types: 0 release, 1 play (note, bit7 =
 * volume byte follows), 2 pitch bend, 3 system controller,
 * 4 controller+value, 5/6 end. After a group, a base-128 delay
 * (high bit = continue). Delay rate 140/sec (documented DMX rate;
 * labeled approximation). Controllers: 0 instrument, 3 volume,
 * 4 pan, others passed through.
 */
object MusParser {
    const val TICKS_PER_SECOND = 140.0

    fun parse(data: ByteArray): ScoreResult {
        if (data.size < 16) return ScoreResult.Err(ScoreError.TooSmall(data.size))
        fun u16(at: Int) = (data[at].toInt() and 0xFF) or ((data[at + 1].toInt() and 0xFF) shl 8)
        val scoreLen = u16(4); val scoreStart = u16(6)
        val primary = u16(8)
        if (scoreStart < 16 || scoreStart >= data.size)
            return ScoreResult.Err(ScoreError.Truncated(scoreStart, data.size))
        val end = minOf(data.size, scoreStart + scoreLen)
        val events = mutableListOf<ScoreEvent>()
        val volumes = IntArray(16) { 100 }
        var pos = scoreStart
        var tick = 0L
        var channelsUsed = 0
        fun time() = tick / TICKS_PER_SECOND
        while (pos < end) {
            var lastInGroup = false
            while (!lastInGroup) {
                if (pos >= end) break
                val b = data[pos++].toInt() and 0xFF
                lastInGroup = b and 0x80 != 0
                val type = (b shr 4) and 0x7
                val channel = b and 0xF
                channelsUsed = maxOf(channelsUsed, channel + 1)
                fun need(n: Int): Boolean = pos + n <= end
                when (type) {
                    0 -> { if (!need(1)) return ScoreResult.Err(ScoreError.Truncated(pos, end))
                        events += ScoreEvent.NoteOff(time(), channel, data[pos++].toInt() and 0x7F) }
                    1 -> { if (!need(1)) return ScoreResult.Err(ScoreError.Truncated(pos, end))
                        val noteByte = data[pos++].toInt() and 0xFF
                        if (noteByte and 0x80 != 0) {
                            if (!need(1)) return ScoreResult.Err(ScoreError.Truncated(pos, end))
                            volumes[channel] = data[pos++].toInt() and 0x7F
                        }
                        events += ScoreEvent.NoteOn(time(), channel, noteByte and 0x7F, volumes[channel]) }
                    2 -> { if (!need(1)) return ScoreResult.Err(ScoreError.Truncated(pos, end))
                        val v = data[pos++].toInt() and 0xFF
                        events += ScoreEvent.PitchBend(time(), channel, (v - 128) * 64) }
                    3 -> { if (!need(1)) return ScoreResult.Err(ScoreError.Truncated(pos, end))
                        val ctrl = data[pos++].toInt() and 0x7F
                        // System controllers: 10 = all sounds off (documented subset).
                        if (ctrl == 10) events += ScoreEvent.Control(time(), channel, 120, 0)
                    }
                    4 -> { if (!need(2)) return ScoreResult.Err(ScoreError.Truncated(pos, end))
                        val ctrl = data[pos++].toInt() and 0x7F
                        val value = data[pos++].toInt() and 0x7F
                        when (ctrl) {
                            0 -> events += ScoreEvent.Program(time(), channel, value)
                            3 -> events += ScoreEvent.Control(time(), channel, 7, value)
                            4 -> events += ScoreEvent.Control(time(), channel, 10, value)
                            else -> events += ScoreEvent.Control(time(), channel, ctrl, value)
                        } }
                    5, 6 -> { pos = end; lastInGroup = true }
                    else -> return ScoreResult.Err(ScoreError.Unsupported("MUS event type $type"))
                }
            }
            // Base-128 delay after the group. Cap bytes/value: an
            // unbounded shift wraps tick negative and events fire
            // out of order / at negative time.
            var delay = 0L
            var delayBytes = 0
            while (pos < end) {
                val b = data[pos++].toInt() and 0xFF
                delay = (delay shl 7) or (b and 0x7F).toLong()
                if (++delayBytes > 5 || delay > TICKS_PER_SECOND * 3600) {
                    return ScoreResult.Err(
                        ScoreError.Unsupported("MUS delay $delay"))
                }
                if (b and 0x80 == 0) break
            }
            tick += delay
        }
        return ScoreResult.Ok(Score(events, time(), "MUS",
            maxOf(minOf(primary, 16), channelsUsed)))
    }
}

/**
 * Standard MIDI File (documented SMF): MThd header, MTrk tracks,
 * VLQ deltas, running status, meta tempo (0x51). Format 0/1;
 * SMPTE division unsupported (typed error). Channel 9 = percussion
 * (MIDI convention), remapped to MUS-style channel 15 internally so
 * voice banks see one convention.
 */
object MidiParser {
    fun parse(data: ByteArray): ScoreResult {
        if (data.size < 14) return ScoreResult.Err(ScoreError.TooSmall(data.size))
        fun u32(at: Int): Long { var v = 0L; for (i in 0..3) v = (v shl 8) or (data[at + i].toLong() and 0xFF); return v }
        fun u16(at: Int) = ((data[at].toInt() and 0xFF) shl 8) or (data[at + 1].toInt() and 0xFF)
        val headerLenLong = u32(4)
        if (headerLenLong < 6 || headerLenLong > data.size - 8) {
            return ScoreResult.Err(ScoreError.Truncated(8, data.size))
        }
        val headerLen = headerLenLong.toInt()
        val format = u16(8); val trackCount = u16(10); val division = u16(12)
        if (format !in 0..1) return ScoreResult.Err(ScoreError.Unsupported("MIDI format $format"))
        if (division and 0x8000 != 0) return ScoreResult.Err(ScoreError.Unsupported("SMPTE division"))
        if (division == 0) return ScoreResult.Err(ScoreError.Unsupported("zero division"))
        var pos = 8 + headerLen
        // Collect raw (tick, event) across tracks, tempo map applied after.
        data class Raw(val tick: Long, val make: (Double) -> ScoreEvent)
        val raw = mutableListOf<Raw>()
        val tempos = mutableListOf(0L to 500_000L) // tick -> microseconds per quarter
        var channelsUsed = 0
        repeat(trackCount) {
            if (pos < 0 || pos + 8 > data.size) return ScoreResult.Err(ScoreError.Truncated(pos, data.size))
            val trackLenLong = u32(pos + 4)
            if (trackLenLong > data.size - (pos + 8)) {
                return ScoreResult.Err(ScoreError.Truncated(pos, data.size))
            }
            val trackLen = trackLenLong.toInt()
            var p = pos + 8
            val trackEnd = p + trackLen
            pos = trackEnd
            var tick = 0L
            var running = -1
            // SMF VLQs are at most 4 bytes (28 bits). Longer runs
            // wrap tick/length negative; a negative meta length
            // would move p backwards and loop forever. -1 = bad.
            fun vlq(): Long {
                var v = 0L
                var bytes = 0
                while (p < trackEnd) {
                    val b = data[p++].toInt() and 0xFF
                    if (++bytes > 4) return -1L
                    v = (v shl 7) or (b and 0x7F).toLong()
                    if (b and 0x80 == 0) return v
                }
                return -1L // unterminated at track end
            }
            while (p < trackEnd) {
                val delta = vlq()
                if (delta < 0) return ScoreResult.Err(
                    ScoreError.Truncated(p, trackEnd))
                tick += delta
                if (p >= trackEnd) break
                var status = data[p].toInt() and 0xFF
                if (status < 0x80) {
                    if (running < 0) return ScoreResult.Err(ScoreError.Unsupported("running status without status"))
                    status = running
                } else { p++; if (status < 0xF0) running = status }
                when {
                    status == 0xFF -> { // meta
                        if (p >= trackEnd) return ScoreResult.Err(
                            ScoreError.Truncated(p, trackEnd))
                        val type = data[p++].toInt() and 0xFF
                        val lenLong = vlq()
                        if (lenLong < 0 || lenLong > trackEnd - p) {
                            return ScoreResult.Err(
                                ScoreError.Truncated(p, trackEnd))
                        }
                        val len = lenLong.toInt()
                        if (type == 0x51 && len == 3) {
                            val us = ((data[p].toInt() and 0xFF) shl 16) or
                                ((data[p + 1].toInt() and 0xFF) shl 8) or (data[p + 2].toInt() and 0xFF)
                            if (us <= 0) return ScoreResult.Err(
                                ScoreError.Unsupported("zero tempo"))
                            tempos += tick to us.toLong()
                        }
                        p += len
                    }
                    status == 0xF0 || status == 0xF7 -> {
                        val lenLong = vlq()
                        if (lenLong < 0 || lenLong > trackEnd - p) {
                            return ScoreResult.Err(
                                ScoreError.Truncated(p, trackEnd))
                        }
                        p += lenLong.toInt()
                    }
                    status in 0x80..0xEF -> {
                        val kind = status and 0xF0
                        val channel0 = status and 0xF
                        val channel = if (channel0 == 9) 15 else channel0
                        channelsUsed = maxOf(channelsUsed, channel + 1)
                        // Missing/high-bit data bytes are malformed,
                        // not a fabricated note at velocity 0.
                        if (p >= trackEnd) return ScoreResult.Err(
                            ScoreError.Truncated(p, trackEnd))
                        val d1raw = data[p++].toInt() and 0xFF
                        if (d1raw >= 0x80) return ScoreResult.Err(
                            ScoreError.Unsupported("MIDI data byte $d1raw"))
                        val d1 = d1raw
                        var d2 = 0
                        if (kind != 0xC0 && kind != 0xD0) {
                            if (p >= trackEnd) return ScoreResult.Err(
                                ScoreError.Truncated(p, trackEnd))
                            val d2raw = data[p++].toInt() and 0xFF
                            if (d2raw >= 0x80) return ScoreResult.Err(
                                ScoreError.Unsupported("MIDI data byte $d2raw"))
                            d2 = d2raw
                        }
                        val t = tick
                        when (kind) {
                            0x90 -> if (d2 > 0) raw += Raw(t) { s -> ScoreEvent.NoteOn(s, channel, d1, d2) }
                                else raw += Raw(t) { s -> ScoreEvent.NoteOff(s, channel, d1) }
                            0x80 -> raw += Raw(t) { s -> ScoreEvent.NoteOff(s, channel, d1) }
                            0xC0 -> raw += Raw(t) { s -> ScoreEvent.Program(s, channel, d1) }
                            0xB0 -> raw += Raw(t) { s -> ScoreEvent.Control(s, channel, d1, d2) }
                            0xE0 -> { val v = ((d2 shl 7) or d1) - 8192
                                raw += Raw(t) { s -> ScoreEvent.PitchBend(s, channel, v) } }
                            else -> Unit // aftertouch etc: skipped, documented subset
                        }
                    }
                    else -> return ScoreResult.Err(ScoreError.Unsupported("MIDI status $status"))
                }
            }
        }
        // Tempo map: tick -> seconds.
        val sortedTempos = tempos.sortedBy { it.first }
        fun secondsAt(tick: Long): Double {
            var seconds = 0.0; var lastTick = 0L; var usPerQuarter = 500_000L
            for ((tempoTick, us) in sortedTempos) {
                if (tempoTick > tick) break
                seconds += (tempoTick - lastTick).toDouble() / division * usPerQuarter / 1_000_000.0
                lastTick = tempoTick; usPerQuarter = us
            }
            seconds += (tick - lastTick).toDouble() / division * usPerQuarter / 1_000_000.0
            return seconds
        }
        val events = raw.sortedBy { it.tick }.map { it.make(secondsAt(it.tick)) }
        val duration = events.maxOfOrNull { it.timeSeconds } ?: 0.0
        return ScoreResult.Ok(Score(events, duration, "MIDI", channelsUsed))
    }
}

// ---------------------------------------------------------------- voices

/**
 * Pluggable voice bank (D3 architecture). Channel 15 = percussion.
 * Implementations render additively into interleaved stereo float
 * buffers; the engine limits after summing. OPL bank lands later
 * behind this same interface.
 */
interface MusicVoiceBank {
    val name: String
    fun noteOn(channel: Int, note: Int, velocity: Int, program: Int)
    fun noteOff(channel: Int, note: Int)
    fun control(channel: Int, controller: Int, value: Int)
    fun pitchBend(channel: Int, value: Int)
    fun allNotesOff()
    fun renderInto(out: FloatArray, frames: Int, sampleRate: Int, gain: Double)
}

/**
 * Designed FM voices (original parameters, no GENMIDI): program
 * family selects modulator ratio/index and envelope decay; channel
 * volume/pan honored. Percussion synthesized: kick (pitch-drop
 * sine), snare/hat (deterministic LCG noise + body), tom, cymbal.
 */
class SimpleFmVoiceBank : MusicVoiceBank {
    override val name = "simple-fm (B voices)"
    private class Voice(
        val channel: Int, val note: Int, val velocity: Int, val program: Int,
        val drum: Boolean, val seed: Int,
    ) {
        var phase = 0.0; var modPhase = 0.0; var age = 0.0
        var releasing = false; var releaseAge = 0.0
        var noiseState = seed
    }
    private val voices = mutableListOf<Voice>()
    private val channelVolume = DoubleArray(16) { 0.85 }
    private val channelPan = DoubleArray(16) { 0.0 }
    private val channelBend = DoubleArray(16) { 0.0 }
    private var noteCounter = 0

    override fun noteOn(channel: Int, note: Int, velocity: Int, program: Int) {
        if (channel !in 0..15) return
        val note = note.coerceIn(0, 127)
        val velocity = velocity.coerceIn(0, 127)
        val program = program.coerceIn(0, 127)
        voices.removeAll { it.channel == channel && it.note == note && !it.drum }
        if (voices.size >= MAX_VOICES) voices.removeAt(0)
        voices += Voice(channel, note, velocity, program, channel == 15,
            seed = 0x2545F491 + (++noteCounter) * 0x9E3779B9.toInt())
    }
    override fun noteOff(channel: Int, note: Int) {
        voices.filter { it.channel == channel && it.note == note && !it.drum }
            .forEach { it.releasing = true }
    }
    override fun control(channel: Int, controller: Int, value: Int) {
        if (channel !in 0..15) return
        val value = value.coerceIn(0, 127)
        when (controller) {
            7 -> channelVolume[channel] = value / 127.0
            10 -> channelPan[channel] = (value - 64) / 64.0
            120, 123 -> voices.removeAll { it.channel == channel }
        }
    }
    override fun pitchBend(channel: Int, value: Int) {
        if (channel !in 0..15) return
        channelBend[channel] = value.coerceIn(-8192, 8191) / 8192.0 * 2.0
    }
    override fun allNotesOff() = voices.clear()

    private fun familyParams(program: Int): Triple<Double, Double, Double> = when (program / 8) {
        0 -> Triple(1.0, 2.5, 1.8)    // piano-ish: fast decay
        1 -> Triple(2.0, 1.5, 0.8)    // chromatic perc
        2 -> Triple(1.0, 1.2, 0.25)   // organ: sustained
        3 -> Triple(3.0, 2.0, 1.2)    // guitar-ish
        4 -> Triple(1.0, 3.5, 0.9)    // bass
        5 -> Triple(2.0, 1.0, 0.35)   // strings sustained
        6 -> Triple(1.0, 1.4, 0.4)    // ensemble
        7 -> Triple(1.0, 2.8, 0.5)    // brass
        8 -> Triple(1.0, 2.2, 0.45)   // reed
        9 -> Triple(1.0, 1.6, 0.4)    // pipe
        10 -> Triple(2.0, 3.0, 0.7)   // synth lead
        11 -> Triple(1.0, 1.8, 0.3)   // synth pad
        else -> Triple(2.0, 2.0, 1.0)  // fx / ethnic / percussive / sfx
    }

    override fun renderInto(out: FloatArray, frames: Int, sampleRate: Int, gain: Double) {
        if (sampleRate <= 0) return
        val frames = frames.coerceIn(0, out.size / 2)
        val gain = if (gain.isFinite()) gain.coerceIn(0.0, 4.0) else 0.0
        val done = mutableListOf<Voice>()
        for (voice in voices) {
            val pan = channelPan[voice.channel].coerceIn(-1.0, 1.0)
            val angle = (pan + 1) * PI / 4
            val gainL = (gain * channelVolume[voice.channel] * kotlin.math.cos(angle)).toFloat()
            val gainR = (gain * channelVolume[voice.channel] * kotlin.math.sin(angle)).toFloat()
            val vel = voice.velocity / 127.0
            if (voice.drum) renderDrum(voice, out, frames, sampleRate, gainL, gainR, vel)
            else renderTone(voice, out, frames, sampleRate, gainL, gainR, vel)
            if (voice.releasing && voice.releaseAge > 0.35) done += voice
            if (voice.drum && voice.age > 1.2) done += voice
        }
        voices.removeAll(done)
    }

    private fun renderTone(v: Voice, out: FloatArray, frames: Int, sampleRate: Int,
                           gainL: Float, gainR: Float, vel: Double) {
        val (ratio, index, decay) = familyParams(v.program)
        val baseFreq = 440.0 * 2.0.pow((v.note - 69 + channelBend[v.channel]) / 12.0)
        for (f in 0 until frames) {
            val attack = minOf(1.0, v.age / 0.005)
            val sustain = 0.35 + 0.65 * kotlin.math.exp(-v.age * decay)
            val release = if (v.releasing) kotlin.math.exp(-v.releaseAge * 14.0) else 1.0
            val env = attack * sustain * release * vel * 0.30
            val mod = sin(v.modPhase) * index * kotlin.math.exp(-v.age * decay * 1.4)
            val s = (sin(v.phase + mod) * env).toFloat()
            out[f * 2] += s * gainL; out[f * 2 + 1] += s * gainR
            v.phase += 2 * PI * baseFreq / sampleRate
            v.modPhase += 2 * PI * baseFreq * ratio / sampleRate
            v.age += 1.0 / sampleRate
            if (v.releasing) v.releaseAge += 1.0 / sampleRate
        }
    }

    private fun renderDrum(v: Voice, out: FloatArray, frames: Int, sampleRate: Int,
                           gainL: Float, gainR: Float, vel: Double) {
        // General MIDI percussion map (documented note numbers).
        val kind = when (v.note) {
            35, 36 -> 0 // kick
            38, 40 -> 1 // snare
            42, 44 -> 2 // closed hat
            46 -> 3     // open hat
            41, 43, 45, 47, 48, 50 -> 4 // toms
            49, 51, 52, 53, 55, 57, 59 -> 5 // cymbals
            else -> 1
        }
        val tomFreq = 90.0 + (v.note - 41) * 14.0
        for (f in 0 until frames) {
            v.noiseState = v.noiseState * 1664525 + 1013904223
            val noise = ((v.noiseState ushr 9) and 0xFFFF) / 32768.0 - 1.0
            val t = v.age
            val s = when (kind) {
                0 -> sin(v.phase) * kotlin.math.exp(-t * 22.0)
                1 -> (noise * 0.7 + sin(v.phase) * 0.4) * kotlin.math.exp(-t * 28.0)
                2 -> noise * kotlin.math.exp(-t * 90.0) * 0.5
                3 -> noise * kotlin.math.exp(-t * 14.0) * 0.5
                4 -> sin(v.phase) * kotlin.math.exp(-t * 16.0)
                else -> noise * kotlin.math.exp(-t * 8.0) * 0.45
            } * vel * 0.5
            out[f * 2] += s.toFloat() * gainL; out[f * 2 + 1] += s.toFloat() * gainR
            val freq = when (kind) {
                0 -> 130.0 * kotlin.math.exp(-t * 30.0) + 45.0
                1 -> 190.0
                4 -> tomFreq
                else -> 0.0
            }
            v.phase += 2 * PI * freq / sampleRate
            v.age += 1.0 / sampleRate
        }
    }

    companion object { const val MAX_VOICES = 48 }
}

// ---------------------------------------------------------------- player

/**
 * Sample-scheduled sequencer: events fire at exact sample offsets
 * regardless of render block size; score loops (loop point = start;
 * MUSINFO loop points are a later refinement, labeled).
 */
class MusicPlayer(
    val sampleRate: Int = AudioEngine.DEFAULT_SAMPLE_RATE,
    var voiceBank: MusicVoiceBank = SimpleFmVoiceBank(),
) {
    var score: Score? = null; private set
    var lumpName: String? = null; private set
    var playing: Boolean = false; private set
    var loops: Int = 0; private set
    /** ID24 play-once classes clear this: stop at score end. */
    var loopEnabled: Boolean = true
    private var eventIndex = 0
    private var samplePos: Long = 0
    private val programs = IntArray(16)

    fun load(wad: WadFile?, lump: String): Boolean {
        val data = wad?.lump(lump)?.data ?: return false
        return when (val r = ScoreParser.parse(data)) {
            is ScoreResult.Err -> false
            is ScoreResult.Ok -> { start(r.score, lump); true }
        }
    }

    fun start(score: Score, lump: String? = null) {
        this.score = score; lumpName = lump
        eventIndex = 0; samplePos = 0; loops = 0
        programs.fill(0); voiceBank.allNotesOff()
        playing = true
    }

    fun stop() { playing = false; voiceBank.allNotesOff() }
    val positionSeconds: Double get() = samplePos.toDouble() / sampleRate

    fun renderInto(out: FloatArray, frames: Int, gain: Double) {
        if (sampleRate <= 0) return
        val frames = frames.coerceIn(0, out.size / 2)
        val gain = if (gain.isFinite()) gain else 0.0
        val current = score ?: return
        // Gain 0 still advances position: a ducked/bleed deck must
        // stay in sync so punch-in lands mid-track, not at bar one.
        if (!playing) return
        var rendered = 0
        while (rendered < frames) {
            // Fire all events due at current position.
            fun eventSample(t: Double): Long =
                if (t.isFinite() && t > 0) (t * sampleRate).toLong() else 0L
            while (eventIndex < current.events.size &&
                eventSample(current.events[eventIndex].timeSeconds) <= samplePos) {
                dispatch(current.events[eventIndex++])
            }
            val nextEventSample = if (eventIndex < current.events.size)
                eventSample(current.events[eventIndex].timeSeconds)
            else eventSample(current.durationSeconds)
            val untilNext = (nextEventSample - samplePos).coerceIn(1, (frames - rendered).toLong()).toInt()
            val slice = FloatArray(untilNext * 2)
            voiceBank.renderInto(slice, untilNext, sampleRate, gain)
            for (i in slice.indices) out[rendered * 2 + i] += slice[i]
            rendered += untilNext
            samplePos += untilNext
            if (eventIndex >= current.events.size &&
                samplePos >= eventSample(current.durationSeconds)) {
                if (!loopEnabled) {
                    playing = false
                    voiceBank.allNotesOff()
                    break
                }
                // Loop: restart score (documented behavior).
                eventIndex = 0; samplePos = 0; loops++
                voiceBank.allNotesOff()
            }
        }
    }

    private fun dispatch(event: ScoreEvent) {
        // Parsers guarantee 0..15; a hand-built Score must not
        // crash the sequencer with an out-of-range channel.
        val channel = when (event) {
            is ScoreEvent.NoteOn -> event.channel
            is ScoreEvent.NoteOff -> event.channel
            is ScoreEvent.Program -> event.channel
            is ScoreEvent.Control -> event.channel
            is ScoreEvent.PitchBend -> event.channel
        }
        if (channel !in 0..15) return
        when (event) {
            is ScoreEvent.NoteOn -> voiceBank.noteOn(
                event.channel, event.note, event.velocity, programs[event.channel])
            is ScoreEvent.NoteOff -> voiceBank.noteOff(event.channel, event.note)
            is ScoreEvent.Program -> programs[event.channel] = event.program
            is ScoreEvent.Control -> voiceBank.control(event.channel, event.controller, event.value)
            is ScoreEvent.PitchBend -> voiceBank.pitchBend(event.channel, event.value)
        }
    }
}

// ---------------------------------------------------------------- catalog

/**
 * Map -> music lump mapping as data (MUSINFO-shaped: callers may
 * override per map). Episode maps follow the documented D_E#M#
 * pattern; Doom II names are the documented D_ lump table.
 */
object MusicCatalog {
    private val DOOM2 = listOf(
        "D_RUNNIN", "D_STALKS", "D_COUNTD", "D_BETWEE", "D_DOOM", "D_THE_DA",
        "D_SHAWN", "D_DDTBLU", "D_IN_CIT", "D_DEAD", "D_STLKS2", "D_THEDA2",
        "D_DOOM2", "D_DDTBL2", "D_RUNNI2", "D_DEAD2", "D_STLKS3", "D_ROMERO",
        "D_SHAWN2", "D_MESSAG", "D_COUNT2", "D_DDTBL3", "D_AMPIE", "D_THEDA3",
        "D_ADRIAN", "D_MESSG2", "D_ROMER2", "D_TENSE", "D_SHAWN3", "D_OPENIN",
        "D_EVIL", "D_ULTIMA",
    )
    const val TITLE_DOOM1 = "D_INTRO"
    const val TITLE_DOOM2 = "D_DM2TTL"
    const val INTERMISSION_DOOM1 = "D_INTER"
    const val INTERMISSION_DOOM2 = "D_DM2INT"

    fun lumpForMap(mapName: String, overrides: Map<String, String> = emptyMap()): String? {
        overrides[mapName.uppercase()]?.let { return it }
        val name = mapName.uppercase()
        if (Regex("E[1-9]M[1-9]").matches(name)) return "D_$name"
        if (Regex("MAP[0-9]{2}").matches(name)) {
            val n = name.substring(3).toInt()
            if (n in 1..32) return DOOM2[n - 1]
        }
        return null
    }
}

// ---------------------------------------------------------------- MUSINFO

/**
 * MUSINFO control lump (M7 full): map sections associating numbers
 * 1-64 with music lumps; music-changer things 14100+number placed in
 * a sector switch music when the player enters that sector, after a
 * documented 30-tic delay; 14100 returns to the map default.
 * Format from DoomWiki MUSINFO article (prose). Typed errors, fuzz-safe.
 */
sealed interface MusInfoError {
    data class Malformed(val line: Int, val text: String, val why: String) : MusInfoError
    data class TooLarge(val size: Int) : MusInfoError
}

sealed interface MusInfoResult {
    data class Ok(val info: MusInfo) : MusInfoResult
    data class Err(val error: MusInfoError) : MusInfoResult
}

class MusInfo(val byMap: Map<String, Map<Int, String>>) {
    fun lumpFor(mapName: String, number: Int): String? =
        byMap[mapName.uppercase()]?.get(number)
    val mapCount: Int get() = byMap.size
    val entryCount: Int get() = byMap.values.sumOf { it.size }

    companion object {
        const val CHANGER_BASE = 14100
        const val MAX_NUMBER = 64
        const val DELAY_TICS = 30

        fun parse(bytes: ByteArray): MusInfoResult {
            if (bytes.size > 1024 * 1024) {
                return MusInfoResult.Err(MusInfoError.TooLarge(bytes.size))
            }
            return parse(String(bytes, Charsets.ISO_8859_1))
        }

        fun parse(text: String): MusInfoResult {
            val byMap = LinkedHashMap<String, MutableMap<Int, String>>()
            var current: MutableMap<Int, String>? = null
            val lines = text.split('\n')
            for ((index, rawLine) in lines.withIndex()) {
                val line = rawLine.trim().trimEnd('\r')
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue
                val parts = line.split(Regex("\\s+"))
                val number = parts[0].toIntOrNull()
                if (number == null) {
                    if (parts.size != 1) {
                        return MusInfoResult.Err(
                            MusInfoError.Malformed(index + 1, line, "expected map name or number lump")
                        )
                    }
                    current = byMap.getOrPut(parts[0].uppercase()) { LinkedHashMap() }
                } else {
                    val map = current ?: return MusInfoResult.Err(
                        MusInfoError.Malformed(index + 1, line, "entry before any map section")
                    )
                    if (parts.size != 2) {
                        return MusInfoResult.Err(
                            MusInfoError.Malformed(index + 1, line, "expected '<number> <lump>'")
                        )
                    }
                    if (number !in 0..MAX_NUMBER) {
                        return MusInfoResult.Err(
                            MusInfoError.Malformed(index + 1, line, "number out of 0..64")
                        )
                    }
                    map[number] = parts[1].uppercase()
                }
            }
            return MusInfoResult.Ok(MusInfo(byMap))
        }

        fun fromWad(wad: WadFile?): MusInfoResult? {
            val lump = wad?.lump("MUSINFO") ?: return null
            return parse(lump.data)
        }
    }
}

/**
 * Music-changer state machine (cosmetic; never touches playsim).
 * Host feeds the player's current sector each tic plus the changer
 * things per sector; a pending change fires after [MusInfo.DELAY_TICS]
 * tics in the sector, per documented behavior.
 */
class MusicChanger(
    val info: MusInfo?,
    val mapName: String,
    val defaultLump: String?,
    /** sector index -> changer number (thing type - 14100). */
    val changersBySector: Map<Int, Int>,
) {
    var currentLump: String? = defaultLump; private set
    private var pendingLump: String? = null
    private var pendingSinceTic: Int = -1
    private var lastSector: Int = Int.MIN_VALUE

    /** Returns the lump to start now, or null when no change fires. */
    fun onTic(tic: Int, playerSector: Int): String? {
        if (playerSector != lastSector) {
            lastSector = playerSector
            val number = changersBySector[playerSector]
            if (number != null) {
                val target = if (number == 0) defaultLump
                    else info?.lumpFor(mapName, number)
                if (target != null && target != currentLump) {
                    pendingLump = target
                    pendingSinceTic = tic
                } else {
                    pendingLump = null
                }
            }
        }
        val pending = pendingLump
        // Backwards tic (map/timeline reset): restart the delay
        // from now instead of waiting for the old timeline.
        if (pending != null && tic < pendingSinceTic) pendingSinceTic = tic
        if (pending != null && tic - pendingSinceTic >= MusInfo.DELAY_TICS) {
            pendingLump = null
            currentLump = pending
            return pending
        }
        return null
    }

    companion object {
        /** Build from map things: types 14100..14164 in sectors. */
        fun fromThings(
            info: MusInfo?, mapName: String, defaultLump: String?,
            things: List<Pair<Int, Int>>, // thing type to sector index
        ): MusicChanger {
            val bySector = LinkedHashMap<Int, Int>()
            for ((type, sector) in things) {
                if (type in MusInfo.CHANGER_BASE..MusInfo.CHANGER_BASE + MusInfo.MAX_NUMBER &&
                    sector >= 0
                ) {
                    bySector[sector] = type - MusInfo.CHANGER_BASE
                }
            }
            return MusicChanger(info, mapName, defaultLump, bySector)
        }
    }
}
