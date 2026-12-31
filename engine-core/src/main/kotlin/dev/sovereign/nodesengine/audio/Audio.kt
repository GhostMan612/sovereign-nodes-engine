package dev.sovereign.nodesengine.audio

import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CombatRole
import dev.sovereign.nodesengine.sim.DeterministicRng
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.WadFile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.tanh

/**
 * M5 audio core (D3 = B architecture, Glenn 14 Dec 2026): positional
 * SFX from DS* lumps, pluggable music voices (Music.kt), pure Kotlin,
 * no NDK. Audio is COSMETIC: it only reads simulator state/events and
 * uses its own RNG; playsim hashes are identical with audio on/off
 * (proven in AudioTest + tools-wad audio run).
 *
 * Clean-room source log: docs/clean-room/SOURCE-LOG.md (M5 section).
 * Fleet pin: true-peak ceiling -1.5 dBTP (Audio D2) enforced by
 * [Limiter] on every rendered frame before any sink sees it.
 */

/** Music voice bank selection (M6): B designed voices or OPL+GENMIDI. */
enum class MusicBankKind { SIMPLE_FM, OPL }

data class AudioSettings(
    val musicVolume: Double = 0.8,
    val sfxVolume: Double = 0.9,
    /** Mute: render silence but advance music/SFX (unmute must
     *  not burst stale sounds or resume the score mid-bar). */
    val muted: Boolean = false,
    /** Pause/focus-loss: render silence, freeze music position. */
    val paused: Boolean = false,
    /** M6: OPL falls back to SIMPLE_FM when the WAD has no GENMIDI. */
    val musicBank: MusicBankKind = MusicBankKind.SIMPLE_FM,
) {
    fun clamped(): AudioSettings = copy(
        // NaN coerceIn is NaN in Kotlin: non-finite volume must
        // fail closed to silence, never poison the limiter bus.
        musicVolume = if (musicVolume.isFinite())
            musicVolume.coerceIn(0.0, 1.0) else 0.0,
        sfxVolume = if (sfxVolume.isFinite())
            sfxVolume.coerceIn(0.0, 1.0) else 0.0,
    )
}

/** Host output. Implementations: WAV export (tools), AudioTrack
 *  (Android shell, code-complete M5), null sink (tests/headless). */
interface AudioSink {
    val sampleRate: Int
    /** Interleaved stereo float frames in [-1, 1], limiter applied. */
    fun write(interleaved: FloatArray)
}

class NullAudioSink(override val sampleRate: Int = AudioEngine.DEFAULT_SAMPLE_RATE) : AudioSink {
    var framesWritten: Long = 0; private set
    var peak: Float = 0f; private set
    override fun write(interleaved: FloatArray) {
        framesWritten += interleaved.size / 2
        for (v in interleaved) if (v.isFinite() && abs(v) > peak) peak = abs(v)
    }
}

/** Sample-peak soft limiter: |out| < [CEILING] always (tanh
 *  asymptote), identity slope at zero so quiet audio is
 *  uncolored. CEILING = 10^(-1.5/20) = 0.8414 (fleet Audio D2).
 *  Sample-peak only — intersample (true) peaks can exceed it;
 *  the engine bus therefore ends in [TruePeakLimiter], and this
 *  object remains the ceiling constant + standalone-mixer stage. */
object Limiter {
    const val CEILING_DBTP = -1.5
    const val CEILING = 0.8414f
    fun limit(x: Float): Float =
        if (x.isNaN()) 0f else CEILING * tanh(x / CEILING)
    fun peakDbfs(peak: Float): Double =
        if (!peak.isFinite() || peak <= 0f) Double.NEGATIVE_INFINITY
        else 20.0 * log10(peak.toDouble())
}

/**
 * True-peak bus limiter (round 5): lookahead gain reduction so
 * the -1.5 dBTP ceiling holds between samples, not only at
 * them. The main path is a pure [DELAY_FRAMES]-frame delay
 * (sample-exact when not limiting — no filter coloration); a
 * side chain interpolates the input 8x (polyphase windowed
 * sinc) to detect intersample peaks, and the applied gain is
 * capped at ceiling x [MARGIN] / (largest detected peak in the
 * lookahead window). Attack is a linear ramp that reaches any
 * target within the lookahead, so the gain is already at or
 * below the cap when the peak that demanded it leaves the
 * delay line, however large the transient; release is a slow
 * exponential toward the cap. [MARGIN] absorbs 8x-detection
 * peak-miss, interpolation-filter droop near Nyquist, and
 * gain-modulation sidebands (measured: loud white noise needs
 * ~0.93, sine/alternating cases pass at 0.97; 0.90 keeps
 * headroom across seeds at ~0.9 dB extra reduction only while
 * limiting). Verified on synthetic worst cases in SovereignOggTest
 * (near-Nyquist sines, alternating full-scale, loud noise)
 * against an independent 16x interpolation peak measurement —
 * an engineering bound, not a proof for arbitrary signals
 * (labeled ASSUMED beyond the synthetic set).
 *
 * Streaming state carries across render blocks, so output does
 * not depend on block size; latency is [DELAY_FRAMES] frames
 * (~2.2 ms at 44.1 kHz). [reset] clears history and gain so a
 * mute/pause cannot leak a delayed tail into resumed audio.
 * Deterministic: same input sequence = identical floats.
 * Clean-room: textbook windowed-sinc polyphase design, original
 * code, no DSP library source read or copied.
 */
class TruePeakLimiter {
    private val proto = DoubleArray(TAPS) { i ->
        val x = (i - (TAPS - 1) / 2.0) / OVERSAMPLE
        val sinc = if (abs(x) < 1e-12) 1.0 else sin(PI * x) / (PI * x)
        // Blackman window.
        val w = 0.42 - 0.5 * cos(2.0 * PI * i / (TAPS - 1)) +
            0.08 * cos(4.0 * PI * i / (TAPS - 1))
        sinc * w
    }.also { h ->
        val scale = OVERSAMPLE / h.sum()
        for (i in h.indices) h[i] *= scale
    }
    private val inHist = Array(2) { DoubleArray(TAPS / OVERSAMPLE) }
    private val delay = DoubleArray(DELAY_FRAMES * 2)
    private var delayAt = 0
    /** Detected intersample peak per recent input frame. */
    private val peaks = DoubleArray(DELAY_FRAMES)
    private var peaksAt = 0
    private var gain = 1.0

    fun reset() {
        inHist.forEach { it.fill(0.0) }
        delay.fill(0.0)
        peaks.fill(0.0)
        delayAt = 0
        peaksAt = 0
        gain = 1.0
    }

    /** Limit [frames] interleaved stereo frames in place. */
    fun process(interleaved: FloatArray, frames: Int) {
        // Caller frames beyond the buffer must not crash the bus;
        // non-finite samples are silenced before history/delay so
        // Inf*0 gain can never emit NaN past the ceiling.
        val frames = frames.coerceIn(0, interleaved.size / 2)
        val ceiling = Limiter.CEILING * MARGIN
        // Linear attack reaching any target inside the lookahead
        // (detection lags input by ~TAPS/OVERSAMPLE/2 frames).
        val attackRate = 1.0 / (DELAY_FRAMES - TAPS / OVERSAMPLE / 2)
        for (f in 0 until frames) {
            var peak = 0.0
            for (ch in 0..1) {
                val hist = inHist[ch]
                hist.copyInto(hist, 1, 0, hist.size - 1)
                val raw = interleaved[f * 2 + ch]
                hist[0] = if (raw.isFinite()) raw.toDouble() else 0.0
                for (phase in 0 until OVERSAMPLE) {
                    var y = 0.0
                    var tap = phase
                    for (k in hist.indices) {
                        y += hist[k] * proto[tap]
                        tap += OVERSAMPLE
                    }
                    val a = abs(y)
                    if (a > peak) peak = a
                }
            }
            peaks[peaksAt] = peak
            peaksAt = (peaksAt + 1) % DELAY_FRAMES
            var windowPeak = 0.0
            for (p in peaks) if (p > windowPeak) windowPeak = p
            val target = if (windowPeak <= ceiling) 1.0
                else ceiling / windowPeak
            gain = if (target < gain) {
                maxOf(target, gain - attackRate)
            } else {
                // Slow release (~200 ms at 44.1 kHz), never above cap.
                minOf(target, gain + (target - gain) * RELEASE_COEFF)
            }
            for (ch in 0..1) {
                val slot = delayAt * 2 + ch
                val delayed = delay[slot]
                val raw = interleaved[f * 2 + ch]
                delay[slot] = if (raw.isFinite()) raw.toDouble() else 0.0
                interleaved[f * 2 + ch] = (delayed * gain).toFloat()
                    .coerceIn(-Limiter.CEILING, Limiter.CEILING)
            }
            delayAt = (delayAt + 1) % DELAY_FRAMES
        }
    }

    companion object {
        const val OVERSAMPLE = 8
        const val TAPS = 256
        const val DELAY_FRAMES = 96
        /** Detection-domain ceiling factor (peak-miss headroom). */
        const val MARGIN = 0.90
        private const val RELEASE_COEFF = 0.000113
    }
}

/** 16-bit PCM stereo WAV encoding (verification renders, tools). */
object WavEncoder {
    fun encode(interleaved: FloatArray, sampleRate: Int): ByteArray {
        val sampleRate = sampleRate.coerceIn(1, 384_000)
        val dataBytes = interleaved.size * 2
        val out = ByteArray(44 + dataBytes)
        fun ascii(at: Int, s: String) { s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() } }
        fun u32(at: Int, v: Int) { for (i in 0..3) out[at + i] = (v ushr (8 * i)).toByte() }
        fun u16(at: Int, v: Int) { for (i in 0..1) out[at + i] = (v ushr (8 * i)).toByte() }
        ascii(0, "RIFF"); u32(4, 36 + dataBytes); ascii(8, "WAVE")
        ascii(12, "fmt "); u32(16, 16); u16(20, 1); u16(22, 2)
        u32(24, sampleRate); u32(28, sampleRate * 4); u16(32, 4); u16(34, 16)
        ascii(36, "data"); u32(40, dataBytes)
        interleaved.forEachIndexed { i, v ->
            val s = (v.coerceIn(-1f, 1f) * 32767f).toInt()
            out[44 + i * 2] = s.toByte(); out[45 + i * 2] = (s shr 8).toByte()
        }
        return out
    }
}

// ---------------------------------------------------------------- SFX lumps

/** Mono sample, floats in [-1, 1]. */
class SoundSample(val sampleRate: Int, val samples: FloatArray) {
    val durationSeconds: Double get() = samples.size.toDouble() / sampleRate
}

sealed interface SoundError {
    data class TooSmall(val size: Int) : SoundError
    data class BadFormat(val format: Int) : SoundError
    data class BadSampleRate(val rate: Int) : SoundError
    data class Truncated(val declared: Long, val available: Int) : SoundError
}

sealed interface SoundResult {
    data class Ok(val sample: SoundSample) : SoundResult
    data class Err(val error: SoundError) : SoundResult
}

/**
 * DMX sound lump (documented format): u16 format (=3), u16 sample
 * rate, u32 sample count, then unsigned 8-bit mono samples centered
 * at 128. Bounds-checked; typed errors, never throws on bad data.
 */
object DmxSoundParser {
    fun parse(data: ByteArray): SoundResult {
        if (data.size < 8) return SoundResult.Err(SoundError.TooSmall(data.size))
        fun u16(at: Int) = (data[at].toInt() and 0xFF) or ((data[at + 1].toInt() and 0xFF) shl 8)
        fun u32(at: Int): Long {
            var v = 0L; for (i in 0..3) v = v or ((data[at + i].toLong() and 0xFF) shl (8 * i)); return v
        }
        val format = u16(0)
        if (format != 3) return SoundResult.Err(SoundError.BadFormat(format))
        val rate = u16(2)
        if (rate !in 4000..48000) return SoundResult.Err(SoundError.BadSampleRate(rate))
        val count = u32(4)
        val available = data.size - 8
        if (count > available) return SoundResult.Err(SoundError.Truncated(count, available))
        val n = count.toInt()
        val samples = FloatArray(n) { ((data[8 + it].toInt() and 0xFF) - 128) / 128f }
        return SoundResult.Ok(SoundSample(rate, samples))
    }
}

/** Logical sound -> lump mapping as data (registry pattern). */
data class SoundDefinition(
    val logical: String,
    val lump: String,
    val fallbacks: List<String> = emptyList(),
    /** Higher wins channel stealing; 0..127. */
    val priority: Int = 64,
    /** One instance per source at a time (e.g. chainsaw loop-ish). */
    val singular: Boolean = false,
    /** Cosmetic pitch variation fraction, e.g. 0.05 = +/-5%. */
    val pitchVariation: Double = 0.0,
)

/** DS* samples parsed from a WAD + logical definitions. Missing
 *  lumps are silent (logged by the engine), never fatal: PWADs and
 *  shareware subsets legitimately lack sounds. */
class SoundBank(private val wad: WadFile?) {
    private val definitions = LinkedHashMap<String, SoundDefinition>()
    private val parsed = HashMap<String, SoundSample?>()

    init { DEFAULTS.forEach { definitions[it.logical] = it } }

    fun register(definition: SoundDefinition) { definitions[definition.logical] = definition }
    fun definition(logical: String): SoundDefinition? = definitions[logical]
    fun logicalNames(): List<String> = definitions.keys.toList()

    fun sample(lump: String): SoundSample? {
        if (lump in parsed) return parsed[lump]
        val data = wad?.lump(lump)?.data
        val sample = data?.let { (DmxSoundParser.parse(it) as? SoundResult.Ok)?.sample }
        // Bound the cache: arbitrary lump names must not grow it
        // without limit (definitions are ~60; 1024 is generous).
        if (parsed.size < 1024) parsed[lump] = sample
        return sample
    }

    fun sampleFor(logical: String): SoundSample? {
        val def = definitions[logical] ?: return null
        return sample(def.lump) ?: def.fallbacks.firstNotNullOfOrNull { sample(it) }
    }

    /** Count of DS* lumps present / parseable (verification report). */
    fun census(): Pair<Int, Int> {
        val ds = wad?.lumps?.filter { it.name.startsWith("DS") } ?: emptyList()
        val ok = ds.count { DmxSoundParser.parse(it.data) is SoundResult.Ok }
        return ds.size to ok
    }

    companion object {
        private fun d(logical: String, lump: String, priority: Int = 64,
                      fallbacks: List<String> = emptyList(), pitch: Double = 0.0,
                      singular: Boolean = false) =
            SoundDefinition(logical, lump, fallbacks, priority, singular, pitch)

        val DEFAULTS: List<SoundDefinition> = listOf(
            d("weapon.fist", "DSPUNCH", 80),
            d("weapon.chainsaw", "DSSAWHIT", 80, listOf("DSSAWFUL"), singular = true),
            d("weapon.pistol", "DSPISTOL", 90),
            d("weapon.shotgun", "DSSHOTGN", 92),
            d("weapon.super-shotgun", "DSDSHTGN", 94, listOf("DSSHOTGN")),
            d("weapon.chaingun", "DSPISTOL", 88),
            d("weapon.rocket-launcher", "DSRLAUNC", 94),
            d("weapon.plasma-gun", "DSPLASMA", 90),
            d("weapon.bfg9000", "DSBFG", 96),
            d("weapon.flamethrower", "DSFLAME", 88, listOf("DSPLASMA"), singular = true),
            d("weapon.calamity-blade", "DSSKESWG", 90, listOf("DSPUNCH")),
            d("pickup.item", "DSITEMUP", 70),
            d("pickup.weapon", "DSWPNUP", 78),
            d("pickup.powerup", "DSGETPOW", 82, listOf("DSITEMUP")),
            d("player.death", "DSPLDETH", 110),
            d("player.pain", "DSPLPAIN", 100, pitch = 0.04),
            d("player.teleport", "DSTELEPT", 85),
            d("door.open", "DSDOROPN", 60),
            d("door.close", "DSDORCLS", 55),
            d("door.locked", "DSNOWAY", 75),
            d("switch", "DSSWTCHN", 65),
            d("secret", "DSSECRET", 95, listOf("DSSWTCHX")),
            d("level.complete", "DSSWTCHX", 95),
            d("explosion", "DSBAREXP", 93, listOf("DSRXPLOD")),
            d("monster.sight.zombie", "DSPOSIT1", 72, listOf("DSPOSIT2", "DSPOSIT3"), pitch = 0.06),
            d("monster.sight.imp", "DSBGSIT1", 72, listOf("DSBGSIT2"), pitch = 0.06),
            d("monster.sight.demon", "DSSGTSIT", 74, pitch = 0.05),
            d("monster.sight.baron", "DSBRSSIT", 84),
            d("monster.sight.caco", "DSCACSIT", 76),
            d("monster.sight.cyber", "DSCYBSIT", 90),
            d("monster.sight.spider", "DSSPISIT", 90),
            d("monster.sight.generic", "DSPOSIT2", 70, listOf("DSBGSIT1"), pitch = 0.06),
            d("monster.death.zombie", "DSPODTH1", 73, listOf("DSPODTH2", "DSPODTH3"), pitch = 0.06),
            d("monster.death.imp", "DSBGDTH1", 73, listOf("DSBGDTH2"), pitch = 0.06),
            d("monster.death.demon", "DSSGTDTH", 75),
            d("monster.death.baron", "DSBRSDTH", 85),
            d("monster.death.caco", "DSCACDTH", 77),
            d("monster.death.cyber", "DSCYBDTH", 95),
            d("monster.death.spider", "DSSPIDTH", 95),
            d("monster.death.generic", "DSPODTH2", 71, listOf("DSBGDTH1"), pitch = 0.06),
            d("director.wave", "DSTELEPT", 80),
            // M6 door/platform/pain/active (documented lump names;
            // generic fallbacks where a group has no own lump).
            d("door.blaze-open", "DSBDOPN", 62, listOf("DSDOROPN")),
            d("door.blaze-close", "DSBDCLS", 57, listOf("DSDORCLS")),
            d("platform.start", "DSPSTART", 58),
            d("platform.move", "DSSTNMOV", 52, singular = true),
            d("monster.pain.zombie", "DSPOPAIN", 74, pitch = 0.05),
            d("monster.pain.imp", "DSDMPAIN", 74, listOf("DSPOPAIN"), pitch = 0.05),
            d("monster.pain.demon", "DSDMPAIN", 75, pitch = 0.04),
            d("monster.pain.generic", "DSPOPAIN", 72, pitch = 0.05),
            d("monster.active.zombie", "DSPOSACT", 66, pitch = 0.06),
            d("monster.active.imp", "DSBGACT", 66, pitch = 0.06),
            d("monster.active.demon", "DSDMACT", 67, pitch = 0.05),
            d("monster.active.generic", "DSPOSACT", 64, listOf("DSBGACT"), pitch = 0.06),
            d("monster.pain.baron", "DSDMPAIN", 76, listOf("DSPOPAIN")),
            d("monster.pain.caco", "DSDMPAIN", 74, listOf("DSPOPAIN")),
            d("monster.pain.cyber", "DSDMPAIN", 80, listOf("DSPOPAIN")),
            d("monster.pain.spider", "DSDMPAIN", 80, listOf("DSPOPAIN")),
            d("monster.active.baron", "DSDMACT", 70, listOf("DSPOSACT")),
            d("monster.active.caco", "DSBGACT", 68, listOf("DSPOSACT")),
            d("monster.active.cyber", "DSDMACT", 74, listOf("DSPOSACT")),
            d("monster.active.spider", "DSDMACT", 74, listOf("DSPOSACT")),
        )
    }
}

// ---------------------------------------------------------------- mixer

/**
 * Voice mixer: linear-resample mono samples to the output rate,
 * per-voice gain/pan/pitch, priority channel stealing, singular
 * replacement. Output always passes [Limiter]. Deterministic: same
 * play sequence + render calls = identical floats.
 */
class Mixer(val sampleRate: Int = AudioEngine.DEFAULT_SAMPLE_RATE, val maxVoices: Int = 32) {
    private class Voice(
        val sample: SoundSample, var gain: Float, val pan: Float,
        val pitch: Double, val priority: Int, val singularKey: String?,
        val startedAt: Long,
    ) { var pos: Double = 0.0 }

    private val voices = mutableListOf<Voice>()
    private var clock: Long = 0
    val activeVoices: Int get() = voices.size
    var stolenVoices: Int = 0; private set
    var droppedVoices: Int = 0; private set

    fun play(sample: SoundSample, gain: Double = 1.0, pan: Double = 0.0,
             pitch: Double = 1.0, priority: Int = 64, singularKey: String? = null): Boolean {
        // Fail closed: NaN gain/pan/pitch (coerceIn keeps NaN) would
        // make an immortal NaN voice; a bad-rate/empty sample would
        // step backwards or never finish. Reject, count as dropped.
        if (!gain.isFinite() || !pan.isFinite() || !pitch.isFinite() ||
            sample.sampleRate !in 4000..48000 || sample.samples.size < 2 ||
            maxVoices <= 0) {
            droppedVoices++; return false
        }
        if (singularKey != null) voices.removeAll { it.singularKey == singularKey }
        if (voices.size >= maxVoices) {
            val victim = voices.minWithOrNull(
                compareBy<Voice> { it.priority }.thenBy { it.startedAt })!!
            if (priority < victim.priority) { droppedVoices++; return false }
            voices.remove(victim); stolenVoices++
        }
        voices += Voice(sample, gain.coerceIn(0.0, 4.0).toFloat(),
            pan.coerceIn(-1.0, 1.0).toFloat(),
            pitch.coerceIn(0.25, 4.0), priority, singularKey, clock)
        return true
    }

    fun stopAll() = voices.clear()

    /** Render [frames] stereo frames (interleaved), limiter applied. */
    fun render(frames: Int): FloatArray {
        val frames = frames.coerceAtLeast(0)
        val out = FloatArray(frames * 2)
        renderInto(out, frames)
        for (i in out.indices) out[i] = Limiter.limit(out[i])
        return out
    }

    /** Mix without limiting (engine sums music first, limits once). */
    fun renderInto(out: FloatArray, frames: Int) {
        val frames = frames.coerceIn(0, out.size / 2)
        clock += frames
        val done = mutableListOf<Voice>()
        for (voice in voices) {
            // Equal-power pan law.
            val angle = (voice.pan + 1f) * (PI / 4).toFloat()
            val gainL = voice.gain * cos(angle.toDouble()).toFloat()
            val gainR = voice.gain * sin(angle.toDouble()).toFloat()
            val step = voice.pitch * voice.sample.sampleRate / sampleRate
            val data = voice.sample.samples
            var pos = voice.pos
            for (f in 0 until frames) {
                val idx = pos.toInt()
                if (idx >= data.size - 1) { pos = data.size.toDouble(); break }
                val frac = (pos - idx).toFloat()
                val s = data[idx] + (data[idx + 1] - data[idx]) * frac
                if (s.isFinite()) {
                    out[f * 2] += s * gainL
                    out[f * 2 + 1] += s * gainR
                }
                pos += step
            }
            voice.pos = pos
            if (pos >= data.size - 1) done += voice
        }
        voices.removeAll(done)
    }
}

// ---------------------------------------------------------------- positional

data class Listener(val x: Double, val y: Double, val angleDegrees: Double)

/**
 * Positional model (documented approximation, labeled): full volume
 * within [FULL_RADIUS] units, linear falloff to silence at
 * [MAX_RADIUS]; stereo pan from relative bearing (equal-power in
 * mixer). Sector/door muffling: caller may pass [muffle] 0..1 for
 * sounds behind closed doors — approximated as gain reduction only,
 * no filtering (M5 label).
 */
object Positional {
    const val FULL_RADIUS = 160.0
    const val MAX_RADIUS = 1200.0

    fun gainPan(listener: Listener, x: Double, y: Double, muffle: Double = 0.0): Pair<Double, Double> {
        // Non-finite geometry fails closed to silence; an infinite
        // or huge listener angle must never spin a normalize loop.
        if (!listener.x.isFinite() || !listener.y.isFinite() ||
            !listener.angleDegrees.isFinite() || !x.isFinite() ||
            !y.isFinite() || !muffle.isFinite()) return 0.0 to 0.0
        val dx = x - listener.x; val dy = y - listener.y
        val dist = hypot(dx, dy)
        val gain = when {
            dist <= FULL_RADIUS -> 1.0
            dist >= MAX_RADIUS -> 0.0
            else -> 1.0 - (dist - FULL_RADIUS) / (MAX_RADIUS - FULL_RADIUS)
        } * (1.0 - muffle.coerceIn(0.0, 1.0) * 0.7)
        if (dist < 1.0) return gain to 0.0
        var rel = (Math.toDegrees(atan2(dy, dx)) - listener.angleDegrees) % 360.0
        if (rel > 180) rel -= 360 else if (rel < -180) rel += 360
        // Right is negative bearing in map coords (angle CCW from east).
        val pan = -sin(Math.toRadians(rel)).coerceIn(-1.0, 1.0)
        return gain to pan
    }
}

// ---------------------------------------------------------------- engine

data class SoundEvent(
    val tic: Int, val logical: String, val gain: Double, val pan: Double,
    val missing: Boolean = false,
)

/**
 * Ties bank + mixer + music player together and translates simulator
 * events into sounds. Reads sim state only; never writes it.
 */
class AudioEngine(
    private val wad: WadFile?,
    var settings: AudioSettings = AudioSettings(),
    val sampleRate: Int = DEFAULT_SAMPLE_RATE,
    seed: Int = 0xA0D10,
) {
    val bank = SoundBank(wad)
    val mixer = Mixer(sampleRate)
    val music = MusicPlayer(sampleRate)
    /** M6: parsed GENMIDI if the WAD carries one (typed error kept). */
    val genMidi: GenMidiResult? = GenMidiParser.fromWad(wad)
    val oplAvailable: Boolean get() = genMidi is GenMidiResult.Ok
    private var activeBankKind: MusicBankKind = MusicBankKind.SIMPLE_FM
    val activeMusicBankName: String get() = music.voiceBank.name

    /** Apply settings.musicBank; OPL without GENMIDI falls back to
     *  B voices (never silent-by-accident). Switching stops current
     *  notes (documented) but keeps score position. */
    fun applyMusicBankSelection() {
        val wanted = if (settings.musicBank == MusicBankKind.OPL && oplAvailable)
            MusicBankKind.OPL else MusicBankKind.SIMPLE_FM
        if (wanted == activeBankKind) return
        music.voiceBank.allNotesOff()
        music.voiceBank = when (wanted) {
            MusicBankKind.OPL -> OplVoiceBank(
                (genMidi as GenMidiResult.Ok).bank, sampleRate)
            MusicBankKind.SIMPLE_FM -> SimpleFmVoiceBank()
        }
        activeBankKind = wanted
    }
    /** Dual-deck route (round 2): null = legacy single classic deck,
     *  byte-identical behavior. Host attaches only when a baked
     *  Hodges catalog exists; see DeckRoute.kt. */
    var deckRouter: DeckRouter? = null; private set

    /** Attach the Deck A (Hodges OGG) player — sovereign pull
     *  deck in production, summed on-bus by [render]; classic
     *  sink is this engine's MusicPlayer. Detach with null
     *  (stops both decks). */
    fun attachStreamDeck(
        player: StreamDeckPlayer?,
        mode: DeckMode = DeckMode.DUAL,
        streamLumpAvailable: (String) -> Boolean = { true },
    ) {
        deckRouter?.stopAll()
        deckRouter = player?.let {
            DeckRouter(it, classicDeckSink, MusicDeckController(
                MusicDeckConfig(mode = mode)), streamLumpAvailable)
        }
        // Output state (mute/pause/volume) applies from attach,
        // not from the first render block.
        val s = settings.clamped()
        deckRouter?.setOutput(s.muted, s.paused, s.musicVolume)
    }

    private val classicDeckSink = object : ClassicDeckSink {
        override fun start(lump: String, loop: Boolean): Boolean {
            applyMusicBankSelection()
            music.loopEnabled = loop
            return music.load(wad, lump)
        }
        override fun stop() = music.stop()
    }

    fun startDeckMap(
        assignment: DeckAssignment,
        hodgesAvailable: Boolean,
        classicAvailable: Boolean,
    ) {
        deckRouter?.setOutput(settings.muted, settings.paused, settings.musicVolume)
        deckRouter?.onMapStart(assignment, hodgesAvailable, classicAvailable)
    }

    /** Per tic after consumeSimEvents: intensity -> crossfade gains. */
    fun deckOnTic(tic: Int, awakeCount: Int, bossActive: Boolean = false): DeckFrame? =
        deckRouter?.onTic(tic, awakeCount, bossActive)

    /**
     * Host feed (lane03 round 3): derive awake + authored-boss
     * signals read-only from the sim and advance the deck one tic.
     * Awake = alive monster in CHASE/PAIN (ThingState.alerted is
     * ambush-heard only, not awake). Boss = an awake monster whose
     * roster definition carries CombatRole.BOSS (Baron/Cyberdemon/
     * Spider/Boss Brain/Vassago/Tyrant/Trustbound — roster data is
     * the boss-tier truth, no hardcoded editor numbers), or a live
     * Icon spawner (attackKind ICON_SPAWN never chases; its arena
     * is the finale). Named elites latch boss tier via events in
     * [consumeSimEvents]. Cosmetic only: reads sim, writes nothing.
     */
    fun deckOnTic(sim: Simulator): DeckFrame? =
        deckOnTic(sim.tic, awakeCountIn(sim), bossActiveIn(sim))

    fun awakeCountIn(sim: Simulator): Int = sim.things.count {
        it.isMonster && it.alive && isAwake(it)
    }

    fun bossActiveIn(sim: Simulator): Boolean = sim.things.any {
        it.alive && it.definition?.let { def ->
            CombatRole.BOSS in def.roles &&
                (isAwake(it) ||
                    def.attackKind ==
                        AttackKind.ICON_SPAWN)
        } == true
    }

    private fun isAwake(t: Simulator.ThingState): Boolean =
        t.phase == Simulator.ThingPhase.CHASE ||
            t.phase == Simulator.ThingPhase.PAIN

    /** MUSINFO / host lump: routed to its deck when attached. */
    fun routeMusicLump(lump: String, loop: Boolean = true) {
        val router = deckRouter
        if (router != null) router.onMusicLine(lump, loop, resetToDefault = false)
        else startMusic(wad, lump)
    }

    fun stopDecks() = deckRouter?.stopAll()

    private val rng = DeterministicRng(seed) // cosmetic only, never sim
    val eventLog = mutableListOf<SoundEvent>()
    private var drainedEvents = 0

    fun play(logical: String, tic: Int = 0, gain: Double = 1.0, pan: Double = 0.0,
             sourceId: Int = -1): Boolean {
        val def = bank.definition(logical)
        val sample = bank.sampleFor(logical)
        if (def == null || sample == null) {
            eventLog += SoundEvent(tic, logical, 0.0, pan, missing = true)
            return false
        }
        val pitch = if (def.pitchVariation > 0)
            1.0 + (rng.nextInt(2001) - 1000) / 1000.0 * def.pitchVariation else 1.0
        val played = mixer.play(sample, gain, pan, pitch, def.priority,
            if (def.singular) "$logical:$sourceId" else null)
        eventLog += SoundEvent(tic, logical, gain, pan)
        return played
    }

    fun playAt(logical: String, tic: Int, listener: Listener, x: Double, y: Double,
               sourceId: Int = -1, muffle: Double = 0.0): Boolean {
        val (gain, pan) = Positional.gainPan(listener, x, y, muffle)
        if (gain <= 0.0) { eventLog += SoundEvent(tic, logical, 0.0, pan); return false }
        return play(logical, tic, gain, pan, sourceId)
    }

    /** Drain new simulator events into sounds (positional where the
     *  event carries a thing). Call once per tic after sim.tick. */
    fun consumeSimEvents(sim: Simulator) {
        // A reset/replaced event list shorter than the drain cursor
        // (new map/sim) must not mute every later event forever.
        if (drainedEvents > sim.events.size) drainedEvents = 0
        val listener = Listener(sim.xUnits, sim.yUnits, sim.angleDegrees)
        while (drainedEvents < sim.events.size) {
            when (val e = sim.events[drainedEvents++]) {
                is Simulator.Event.WeaponFired ->
                    play("weapon.${e.weapon}", sim.tic)
                is Simulator.Event.MonsterWoke -> thingPos(sim, e.thingId)?.let { (x, y) ->
                    playAt("monster.sight.${monsterGroup(e.type)}", sim.tic, listener, x, y, e.thingId)
                }
                is Simulator.Event.MonsterKilled -> {
                    deckRouter?.onKill(sim.tic)
                    thingPos(sim, e.thingId)?.let { (x, y) ->
                        playAt("monster.death.${monsterGroup(e.type)}", sim.tic, listener, x, y, e.thingId)
                    }
                }
                is Simulator.Event.PickupTaken ->
                    play(if (e.name.contains("weapon", true)) "pickup.weapon" else "pickup.item", sim.tic)
                is Simulator.Event.PlayerDied -> play("player.death", sim.tic)
                is Simulator.Event.PlayerRespawned -> play("player.teleport", sim.tic)
                is Simulator.Event.Teleported -> play("player.teleport", sim.tic)
                is Simulator.Event.LockedDoor -> play("door.locked", sim.tic)
                is Simulator.Event.SpecialActivated -> play("switch", sim.tic)
                is Simulator.Event.SecretFound -> play("secret", sim.tic)
                is Simulator.Event.LevelComplete -> play("level.complete", sim.tic)
                is Simulator.Event.DirectorWave -> {
                    // Spawn count is the wave weight: heavy waves
                    // punch classic in, light waves keep Hodges.
                    deckRouter?.onDirectorWave(e.spawned, sim.tic)
                    play("director.wave", sim.tic)
                }
                // Fairness telegraph is audible + positional: the
                // warning is part of the contract, not decoration.
                is Simulator.Event.DirectorTelegraph -> playAt(
                    "director.telegraph", sim.tic, listener,
                    e.x.toDouble(), e.y.toDouble())
                is Simulator.Event.NamedEliteSpawned -> {
                    // Named elite is boss-tier music until slain.
                    deckRouter?.onNamedEliteSpawned()
                    play("director.wave", sim.tic)
                }
                is Simulator.Event.NamedEliteSlain -> {
                    deckRouter?.onNamedEliteSlain()
                    play("secret", sim.tic)
                }
                is Simulator.Event.DoorMoving -> {
                    val logical = when {
                        e.blaze && e.opening -> "door.blaze-open"
                        e.blaze -> "door.blaze-close"
                        e.opening -> "door.open"
                        else -> "door.close"
                    }
                    val center = sim.sectorCenterUnits(e.sector)
                    if (center != null) playAt(logical, sim.tic, listener,
                        center.first, center.second, sourceId = e.sector)
                    else play(logical, sim.tic, gain = 0.8)
                }
                is Simulator.Event.PlatformMoving -> {
                    val center = sim.sectorCenterUnits(e.sector)
                    if (center != null) {
                        playAt("platform.start", sim.tic, listener,
                            center.first, center.second, sourceId = e.sector)
                        playAt("platform.move", sim.tic, listener,
                            center.first, center.second, sourceId = e.sector)
                    } else play("platform.start", sim.tic, gain = 0.8)
                }
                is Simulator.Event.MonsterPain -> thingPos(sim, e.thingId)?.let { (x, y) ->
                    playAt("monster.pain.${monsterGroup(e.type)}", sim.tic, listener, x, y, e.thingId)
                }
                is Simulator.Event.MonsterActive -> thingPos(sim, e.thingId)?.let { (x, y) ->
                    playAt("monster.active.${monsterGroup(e.type)}", sim.tic, listener, x, y, e.thingId)
                }
                is Simulator.Event.PlayerPain -> {
                    deckRouter?.onPain(sim.tic)
                    play("player.pain", sim.tic)
                }
                // M9 ID24: music-change specials switch the score
                // immediately (no MUSINFO delay); ambient emitters
                // play their lump positionally when present.
                // M10 Sovereign: emergence/wail positional, split quiet.
                is Simulator.Event.SovereignEmerged -> thingPos(sim, e.thingId)?.let { (x, y) ->
                    playAt("monster.sight.${monsterGroup(e.type)}", sim.tic, listener, x, y, e.thingId)
                }
                is Simulator.Event.SovereignWail -> thingPos(sim, e.thingId)?.let { (x, y) ->
                    playAt("monster.active.sovereign", sim.tic, listener, x, y, e.thingId)
                }
                is Simulator.Event.SovereignSplit -> Unit
                is Simulator.Event.MusicChange -> {
                    val router = deckRouter
                    if (router != null) {
                        router.onMusicLine(e.lump, e.loop, e.resetToDefault)
                    } else {
                        e.lump?.let { startMusic(wad, it) }
                    }
                }
                is Simulator.Event.AmbientSound -> {
                    val emitter = sim.ambientEmitters
                        .firstOrNull { it.id == e.emitterId }
                    val sample = bank.sample(e.lump)
                    if (emitter != null && sample != null) {
                        val (gain, pan) = Positional.gainPan(
                            listener, emitter.xRaw / 65536.0,
                            emitter.yRaw / 65536.0)
                        if (gain > 0.0) mixer.play(sample, gain, pan)
                    }
                }
            }
        }
    }

    private fun thingPos(sim: Simulator, id: Int): Pair<Double, Double>? =
        sim.things.firstOrNull { it.id == id }?.let { it.xRaw / 65536.0 to it.yRaw / 65536.0 }

    /** Editor number -> sound group (documented roster; subset with
     *  generic fallback for ID24/Sovereign types). */
    private fun monsterGroup(type: Int): String = when (type) {
        // pain/active definitions exist for zombie/imp/demon/generic;
        // other groups fall back through SoundBank definitions below.
        3004, 9, 84 -> "zombie"          // former human/sergeant/chaingunner
        3001 -> "imp"
        3002, 58 -> "demon"              // demon/spectre
        3003, 69 -> "baron"              // baron/hell knight
        3005 -> "caco"
        16 -> "cyber"
        7 -> "spider"
        36864, 36865, 36866, 36867, 36868, 36869, 36870, 36871 -> "generic"
        else -> "generic"
    }

    fun startMusic(wad: WadFile?, lump: String): Boolean {
        applyMusicBankSelection()
        music.loopEnabled = true
        return music.load(wad, lump)
    }
    fun stopMusic() {
        music.stop()
        deckRouter?.stopAll()
    }

    /** True-peak stage ending the render bus (round 5). */
    val truePeakLimiter = TruePeakLimiter()

    /**
     * Render one block: classic music (Deck B) + sovereign OGG
     * Deck A (pull deck, when attached) + SFX summed on ONE bus,
     * volumes applied, true-peak limiter last — the -1.5 dBTP
     * ceiling covers every source. Paused = silence, music/deck
     * frozen, limiter history cleared. Muted = exact silence but
     * music (gain 0), pull Deck A (streamRenderGain 0) and SFX
     * voices advance (lane08 r5 merged with lane01: mute != pause,
     * unmute must not burst stale SFX); limiter history cleared
     * so no delayed tail leaks into resumed audio.
     *
     * Fail-closed deck handling: a pull deck whose sample rate
     * does not match the engine is never summed (the sovereign
     * deck refuses such a track at start; this is the belt to
     * that braces for any other pull implementation), and a
     * mid-track decode failure forwards to
     * [DeckRouter.markStreamFailed] so the mix slews to
     * classic-full from the next block instead of bleeding into
     * silence. Natural end-of-track is not a failure.
     */
    fun render(frames: Int): FloatArray {
        if (frames <= 0) return FloatArray(0)
        applyMusicBankSelection()
        val s = settings.clamped()
        // Mute/pause/volume must reach Deck A even though this
        // render returns silence (host phase pauses ride the same
        // router output state).
        deckRouter?.setOutput(s.muted, s.paused, s.musicVolume)
        if (s.paused) {
            truePeakLimiter.reset()
            return FloatArray(frames * 2)
        }
        val out = FloatArray(frames * 2)
        // Gain 0 still advances music position (Music.renderInto).
        music.renderInto(out, frames,
            if (s.muted) 0.0 else s.musicVolume * (deckRouter?.gainB ?: 1.0))
        val router = deckRouter
        val pull = router?.pullDeck
        if (router != null && pull != null) {
            if (pull.playing && pull.sampleRate != sampleRate) {
                // Wrong-rate PCM is never summed at wrong pitch;
                // fail closed to classic-full instead of bleed.
                router.markStreamFailed()
            } else {
                pull.renderInto(out, frames, router.streamRenderGain)
                if (pull.failed) router.markStreamFailed()
            }
        }
        val sfx = FloatArray(frames * 2)
        mixer.renderInto(sfx, frames)
        if (s.muted) {
            truePeakLimiter.reset()
            return FloatArray(frames * 2)
        }
        for (i in out.indices) out[i] += sfx[i] * s.sfxVolume.toFloat()
        truePeakLimiter.process(out, frames)
        return out
    }

    fun renderToSink(frames: Int, sink: AudioSink) {
        require(sink.sampleRate == sampleRate) { "sink rate ${sink.sampleRate} != engine $sampleRate" }
        sink.write(render(frames))
    }

    companion object { const val DEFAULT_SAMPLE_RATE = 44100 }
}
