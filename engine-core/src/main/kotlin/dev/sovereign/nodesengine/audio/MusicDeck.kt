package dev.sovereign.nodesengine.audio

import kotlin.math.cos
import kotlin.math.sin

/**
 * Lane07 prototype (18 Dec 2026), wired rounds 1-2; boss/heavy
 * host feed lane03 round 3 (19 Dec 2026): Director wave weight +
 * named-elite latch in [IntensityTracker], authored-boss derivation
 * in AudioEngine.deckOnTic(sim), EngineHost feeds it per tic.
 *
 * Dual-deck music state/crossfade trigger logic only. No audio
 * payload, no decoder, no simulator reference: the host feeds
 * read-only intensity samples + trigger calls and executes the
 * returned [DeckCommand]s. Deck A = Aubrey Hodges PSX ambience
 * (normal/exploration), Deck B = classic map track (metal,
 * punches in on hard waves) [LOCKED direction, Ops docs].
 *
 * Determinism contract (cosmetic-only):
 *  - All controller state is integer (mix in permille, tic counts).
 *    Gains are derived floats, computed at render, never stored.
 *  - No RNG, no wall clock, no playsim reads/writes. Same sample
 *    sequence => same command/gain sequence on every device.
 *  - Nothing here may enter Simulator.stateHash(), saves, or demos.
 *    (Existing ID24 currentMusicLump IS hashed — that stays as-is;
 *    this controller is a host-side derivative of it, never a
 *    feedback path into the sim.)
 *  - Audio off / muted / paused: host simply does not call onTic;
 *    playsim is untouched either way.
 */

enum class DeckId { HODGES_A, CLASSIC_B }

/** Intensity tier; ordinal order is load-bearing for floor/ceiling. */
enum class MusicTier(val mixPermille: Int) {
    CALM(20),     // Hodges bed, classic at faint bleed (gainB ~0.03)
    NORMAL(80),   // exploration: Hodges full, classic headphone bleed (~0.13)
    HARD(920),    // hard wave: classic full, Hodges ducked (~0.13)
    BOSS(980),    // finale floor: classic full, Hodges near-gone (~0.03)
}

enum class DeckMode {
    /** Continuous/Arcade: Hodges normal, classic hard waves. */
    DUAL,
    /** Classic mode / VANILLA_STRICT: classic only, deck inert. */
    CLASSIC_ONLY,
    /** Hodges only (candidate default some modes; Glenn call). */
    HODGES_ONLY,
}

/**
 * Per-map assignment from bake manifest / Ops music tables.
 * Names only — payload is baked at build time, never in git.
 * [floorTier]/[ceilingTier] are the Ops "CALM floor / BOSS floor /
 * spike ceiling" biases.
 */
data class DeckAssignment(
    val mapName: String,
    val hodgesLump: String?,
    val classicLump: String?,
    val floorTier: MusicTier = MusicTier.NORMAL,
    val ceilingTier: MusicTier = MusicTier.BOSS,
)

/** One tic of host-observed intensity. All counts, no floats. */
data class IntensitySample(
    val awakeCount: Int = 0,
    /** PlayerPain events in the last second (event carries no amount). */
    val painEventsLastSecond: Int = 0,
    val killsLastSecond: Int = 0,
    /** DirectorWave event fired this tic. */
    val directorWave: Boolean = false,
    /** Authored boss / finale fight active (host/map data). */
    val bossActive: Boolean = false,
)

sealed interface DeckCommand {
    /** Start [lump] on [deck]. Host must not restart if already playing it. */
    data class StartDeck(val deck: DeckId, val lump: String, val loop: Boolean) : DeckCommand
    data class StopDeck(val deck: DeckId) : DeckCommand
}

/** Per-tic output: render gains + commands for the host to execute. */
data class DeckFrame(
    val tier: MusicTier,
    val mixPermille: Int,
    val targetPermille: Int,
    val gainA: Double,
    val gainB: Double,
    val commands: List<DeckCommand> = emptyList(),
)

data class MusicDeckConfig(
    val mode: DeckMode = DeckMode.DUAL,
    /** Score at/above which HARD is entered (sustained, see below). */
    val hardEnterScore: Int = 60,
    /** Score at/below which HARD may exit — hysteresis gap is the point. */
    val hardExitScore: Int = 25,
    /** Tics score must stay >= enter before HARD (35 Hz: 18 ~ 0.5 s).
     *  Director waves and boss bypass this: punch-in is immediate. */
    val enterSustainTics: Int = 18,
    /** Tics score must stay <= exit before dropping to NORMAL (3 s). */
    val exitSustainTics: Int = 105,
    /** Minimum tics in HARD once entered (5 s) — no flapping. */
    val hardMinDwellTics: Int = 175,
    /** Mix slew toward classic, permille/tic: 40 => full punch ~0.6 s. */
    val attackPermillePerTic: Int = 40,
    /** Mix slew back toward Hodges: 8 => full release ~3.3 s. */
    val releasePermillePerTic: Int = 8,
    /** Seam duck slew (B to bleed, A breathes): ~1.4 s. */
    val seamPermillePerTic: Int = 20,
    val seamMixPermille: Int = MusicTier.CALM.mixPermille,
    /** Vista swell: temporary ceiling on mix while looking through. */
    val vistaMixPermille: Int = 40,
    val vistaHoldTics: Int = 140,
)

class MusicDeckController(
    config: MusicDeckConfig = MusicDeckConfig(),
) {
    // Sanitize host config: negative slew rates would drift the
    // mix out of 0..1000 forever; seam/vista targets are permille.
    private var config: MusicDeckConfig = config.copy(
        enterSustainTics = config.enterSustainTics.coerceAtLeast(0),
        exitSustainTics = config.exitSustainTics.coerceAtLeast(0),
        hardMinDwellTics = config.hardMinDwellTics.coerceAtLeast(0),
        attackPermillePerTic = config.attackPermillePerTic.coerceAtLeast(0),
        releasePermillePerTic = config.releasePermillePerTic.coerceAtLeast(0),
        seamPermillePerTic = config.seamPermillePerTic.coerceAtLeast(0),
        seamMixPermille = config.seamMixPermille.coerceIn(0, 1000),
        vistaMixPermille = config.vistaMixPermille.coerceIn(0, 1000),
        vistaHoldTics = config.vistaHoldTics.coerceAtLeast(0),
    )
    var assignment: DeckAssignment? = null; private set
    var tier: MusicTier = MusicTier.NORMAL; private set
    var mixPermille: Int = MusicTier.NORMAL.mixPermille; private set

    private var hodgesAvailable = false
    private var classicAvailable = false
    private var playingA: String? = null
    private var playingB: String? = null
    private var loopA = true
    private var loopB = true

    private var tic = 0
    private var tierSinceTic = 0
    private var aboveEnterTics = 0
    private var belowExitTics = 0
    private var inSeam = false
    private var seamPunchArmed = false
    private var vistaUntilTic = -1

    /** Integer intensity score. Awake dominates; pain/kills confirm. */
    fun scoreOf(s: IntensitySample): Int =
        // Negative counts clamp to 0 first: Int.MIN_VALUE * 10
        // would overflow-wrap into a huge positive score.
        s.awakeCount.coerceIn(0, 12) * 10 +
            s.painEventsLastSecond.coerceIn(0, 4) * 8 +
            s.killsLastSecond.coerceIn(0, 6) * 6

    /**
     * Map start / seam arrival on a new map. Emits StartDeck for any
     * deck whose lump changed; same lump continues with NO restart
     * (Ops: E4 reuse maps). Availability is host bake-manifest truth:
     * a missing deck is never started and the mix falls back to the
     * surviving deck instead of bleed-into-silence.
     */
    fun onMapStart(
        assignment: DeckAssignment,
        hodgesAvailable: Boolean,
        classicAvailable: Boolean,
    ): List<DeckCommand> {
        this.assignment = assignment
        this.hodgesAvailable = hodgesAvailable && assignment.hodgesLump != null
        this.classicAvailable = classicAvailable && assignment.classicLump != null
        inSeam = false; seamPunchArmed = false; vistaUntilTic = -1
        aboveEnterTics = 0; belowExitTics = 0
        tier = clampTier(MusicTier.NORMAL)
        tierSinceTic = tic
        val cmds = mutableListOf<DeckCommand>()
        cmds += ensureDeck(DeckId.HODGES_A, assignment.hodgesLump, loop = true)
        cmds += ensureDeck(DeckId.CLASSIC_B, assignment.classicLump, loop = true)
        return cmds
    }

    fun setMode(mode: DeckMode) {
        config = config.copy(mode = mode)
    }

    /** Host learned a deck cannot play (e.g. stream decoder error
     *  after map start): mix falls back to the surviving deck. */
    fun setAvailability(hodges: Boolean, classic: Boolean) {
        hodgesAvailable = hodges && assignment?.hodgesLump != null
        classicAvailable = classic && assignment?.classicLump != null
    }

    /** Host stopped both players externally (menu/title/pack swap):
     *  next map start must re-emit StartDeck even for the same lump. */
    fun forgetPlaying() {
        playingA = null; playingB = null
    }

    /** One deck's player failed/stopped externally: next ensure
     *  for that deck re-emits StartDeck even for the same lump
     *  (per-map retry after a stream/classic failure). */
    fun forgetDeck(deck: DeckId) {
        if (deck == DeckId.HODGES_A) playingA = null else playingB = null
    }

    // ---- triggers -------------------------------------------------

    /** Enter seam chamber: B ducks to bleed, A breathes. Tier held. */
    fun onSeamEnter() { inSeam = true }

    /**
     * Cross far threshold. [punchIn] = authored/director fight on the
     * far side: classic punches in immediately (HARD, dwell armed).
     * Without it, intensity scoring resumes control.
     */
    fun onSeamExit(punchIn: Boolean) {
        inSeam = false
        if (punchIn) seamPunchArmed = true
    }

    /** Vista aperture: Deck A swell for [MusicDeckConfig.vistaHoldTics]. */
    fun onVista() { vistaUntilTic = tic + config.vistaHoldTics }

    /**
     * ID24 music-change line fired (specials 2057-2068, 2087-2098).
     * Routing by catalog name: D_PSX/D_FIN prefixed (Hodges catalog) -> A,
     * anything else -> B. [resetToDefault] restores assignment lumps.
     * Direction awareness lives in the sim (which lump name is
     * selected front/back); by the time it reaches here it is just
     * a lump + loop flag. Same lump => no restart command.
     */
    fun onId24MusicLine(
        lump: String?, loop: Boolean, resetToDefault: Boolean,
    ): List<DeckCommand> {
        val a = assignment ?: return emptyList()
        if (resetToDefault || lump == null) {
            return ensureDeck(DeckId.HODGES_A, a.hodgesLump, true) +
                ensureDeck(DeckId.CLASSIC_B, a.classicLump, true)
        }
        val deck = if (isHodgesLump(lump)) DeckId.HODGES_A else DeckId.CLASSIC_B
        // Availability unknown for off-assignment lumps: host resolves
        // against bake manifest; a missing lump fails soft host-side
        // (current deck keeps playing), never fatal, never sim-visible.
        return ensureDeck(deck, lump, loop, forceAvailable = true)
    }

    fun isHodgesLump(lump: String): Boolean {
        val n = lump.uppercase()
        return n.startsWith("D_PSX") || n.startsWith("D_FIN") ||
            n in setOf("D_CLUBD", "D_CRDTS", "D_PSEND1", "D_PSEND2")
    }

    // ---- per-tic --------------------------------------------------

    fun onTic(sample: IntensitySample): DeckFrame {
        tic++
        updateTier(sample)
        val target = targetPermille()
        val rate = when {
            inSeam -> config.seamPermillePerTic
            target > mixPermille -> config.attackPermillePerTic
            else -> config.releasePermillePerTic
        }
        mixPermille = when {
            mixPermille < target -> minOf(target, mixPermille + rate)
            mixPermille > target -> maxOf(target, mixPermille - rate)
            else -> mixPermille
        }
        val (gA, gB) = gains(mixPermille)
        return DeckFrame(tier, mixPermille, target, gA, gB)
    }

    private fun updateTier(s: IntensitySample) {
        if (config.mode != DeckMode.DUAL) return
        val score = scoreOf(s)
        aboveEnterTics = if (score >= config.hardEnterScore) aboveEnterTics + 1 else 0
        belowExitTics = if (score <= config.hardExitScore) belowExitTics + 1 else 0

        val wanted: MusicTier = when {
            s.bossActive -> MusicTier.BOSS
            tier == MusicTier.BOSS && belowExitTics < config.exitSustainTics ->
                MusicTier.BOSS // boss floor holds until fight truly over
            s.directorWave || seamPunchArmed -> MusicTier.HARD
            aboveEnterTics >= config.enterSustainTics -> MusicTier.HARD
            (tier == MusicTier.HARD || tier == MusicTier.BOSS) &&
                (tic - tierSinceTic < config.hardMinDwellTics ||
                    belowExitTics < config.exitSustainTics) -> tier // hysteresis hold
            else -> MusicTier.NORMAL
        }
        seamPunchArmed = false
        val clamped = clampTier(wanted)
        if (clamped != tier) {
            tier = clamped
            tierSinceTic = tic
        }
    }

    private fun clampTier(t: MusicTier): MusicTier {
        val a = assignment ?: return t
        // Inverted floor/ceiling (host data bug) must not throw
        // from coerceIn(min > max) on map start.
        val lo = minOf(a.floorTier.ordinal, a.ceilingTier.ordinal)
        val hi = maxOf(a.floorTier.ordinal, a.ceilingTier.ordinal)
        return MusicTier.entries[t.ordinal.coerceIn(lo, hi)]
    }

    private fun targetPermille(): Int {
        // Missing-deck fallback beats every bias: never bleed into silence.
        if (config.mode == DeckMode.CLASSIC_ONLY) return 1000
        if (config.mode == DeckMode.HODGES_ONLY) return 0
        if (!hodgesAvailable && classicAvailable) return 1000
        if (!classicAvailable && hodgesAvailable) return 0
        if (!hodgesAvailable && !classicAvailable) return mixPermille // silent, hold
        if (inSeam) return config.seamMixPermille
        var target = tier.mixPermille
        if (tic <= vistaUntilTic && tier.ordinal < MusicTier.HARD.ordinal) {
            target = minOf(target, config.vistaMixPermille)
        }
        return target
    }

    private fun ensureDeck(
        deck: DeckId, lump: String?, loop: Boolean,
        forceAvailable: Boolean = false,
    ): List<DeckCommand> {
        val available = forceAvailable || when (deck) {
            DeckId.HODGES_A -> hodgesAvailable
            DeckId.CLASSIC_B -> classicAvailable
        }
        val playing = if (deck == DeckId.HODGES_A) playingA else playingB
        val playingLoop = if (deck == DeckId.HODGES_A) loopA else loopB
        if (lump == null || !available) {
            if (playing == null) return emptyList()
            if (deck == DeckId.HODGES_A) playingA = null else playingB = null
            return listOf(DeckCommand.StopDeck(deck))
        }
        if (playing == lump && playingLoop == loop) return emptyList() // no restart
        if (deck == DeckId.HODGES_A) { playingA = lump; loopA = loop }
        else { playingB = lump; loopB = loop }
        return listOf(DeckCommand.StartDeck(deck, lump, loop))
    }

    companion object {
        /**
         * Equal-power crossfade: gainA^2 + gainB^2 = 1 for every mix,
         * so mid-fade does not sum +3 dB into the single -1.5 dBTP
         * limiter bus. Mix 0 = Hodges only, 1000 = classic only.
         */
        fun gains(mixPermille: Int): Pair<Double, Double> {
            val m = mixPermille.coerceIn(0, 1000)
            if (m == 0) return 1.0 to 0.0
            if (m == 1000) return 0.0 to 1.0
            val angle = m / 1000.0 * Math.PI / 2.0
            return cos(angle) to sin(angle)
        }
    }
}

/**
 * Host-side rolling intensity tracker. Derives samples purely from
 * already-emitted sim events + awake/boss counts the host reads; it
 * writes nothing back. PlayerPain carries no damage amount in the
 * current event set, so pain is counted, not weighed (gap, SPEC.md).
 *
 * Director/boss feed (lane03 round 3, deterministic cosmetic only —
 * integers/booleans, no RNG, no clock, never sim/save/demo state):
 *  - A Director wave punches classic in immediately only when HEAVY:
 *    >= [HEAVY_WAVE_SPAWNED] spawns inside one rolling window
 *    (single tranche or summed tranches). Light waves stay on the
 *    Hodges default unless the awake/pain/kill score sustains HARD
 *    on its own. Threshold is ASSUMED tuning: half the Director
 *    global concurrency cap (12), 3/4 of the zone cap (8).
 *  - A named elite is boss-tier for music: spawn latches bossActive
 *    until every latched elite is slain (counted, floor 0), then the
 *    controller's normal boss-exit hysteresis releases to Hodges.
 *  - Authored bosses arrive via the sample's bossActive argument
 *    (host-derived); either source holds the BOSS tier, still
 *    clamped by the assignment ceiling.
 *  - [reset] on map start / stop-all: no latch, pending wave, or
 *    pain/kill window leaks across maps.
 */
class IntensityTracker(windowTics: Int = 35) {
    private val windowTics: Int = windowTics.coerceAtLeast(1)
    /** Highest tic ever seen: a backwards tic (timeline reset)
     *  must not resurrect aged-out pain/kill/wave signals. */
    private var lastTic: Int = Int.MIN_VALUE
    private fun effectiveTic(tic: Int): Int {
        if (tic > lastTic) lastTic = tic
        return lastTic
    }
    private val painTics = ArrayDeque<Int>()
    private val killTics = ArrayDeque<Int>()
    /** (tic, spawned) per Director wave inside the rolling window. */
    private val waveSpawns = ArrayDeque<Pair<Int, Int>>()
    private var heavyWavePending = false
    private var namedElitesActive = 0

    fun onPain(tic: Int) {
        effectiveTic(tic)
        if (painTics.size < MAX_WINDOW_EVENTS) painTics.addLast(tic)
    }
    fun onKill(tic: Int) {
        effectiveTic(tic)
        if (killTics.size < MAX_WINDOW_EVENTS) killTics.addLast(tic)
    }

    /** Director wave of [spawned] monsters landing/telegraphed at
     *  [tic]. Heavy (summed in-window) arms the immediate HARD
     *  punch-in for the next sample; light waves arm nothing. */
    fun onDirectorWave(spawned: Int, tic: Int) {
        if (spawned <= 0) return
        pruneWaves(effectiveTic(tic))
        // Only the heavy threshold matters: cap each tranche so
        // the window sum can never overflow-wrap negative.
        if (waveSpawns.size < MAX_WINDOW_EVENTS) {
            waveSpawns.addLast(tic to minOf(spawned, HEAVY_WAVE_SPAWNED))
        }
        if (waveSpawns.sumOf { it.second } >= HEAVY_WAVE_SPAWNED) {
            heavyWavePending = true
        }
    }

    /** Host-asserted heavy wave (no spawn count available): punch
     *  in immediately. Kept for hosts/tests that know the weight. */
    fun onDirectorWave() { heavyWavePending = true }

    fun onNamedEliteSpawned() { namedElitesActive++ }
    fun onNamedEliteSlain() {
        if (namedElitesActive > 0) namedElitesActive--
    }

    /** Map start / stop-all: drop every latched/pending signal. */
    fun reset() {
        painTics.clear(); killTics.clear(); waveSpawns.clear()
        heavyWavePending = false
        namedElitesActive = 0
        lastTic = Int.MIN_VALUE
    }

    private fun pruneWaves(tic: Int) {
        while (waveSpawns.isNotEmpty() &&
            tic - waveSpawns.first().first >= windowTics) {
            waveSpawns.removeFirst()
        }
    }

    fun sample(tic: Int, awakeCount: Int, bossActive: Boolean = false): IntensitySample {
        val tic = effectiveTic(tic)
        while (painTics.isNotEmpty() && tic - painTics.first() >= windowTics) painTics.removeFirst()
        while (killTics.isNotEmpty() && tic - killTics.first() >= windowTics) killTics.removeFirst()
        pruneWaves(tic)
        val wave = heavyWavePending
        heavyWavePending = false
        return IntensitySample(
            awakeCount = awakeCount.coerceAtLeast(0),
            painEventsLastSecond = painTics.size,
            killsLastSecond = killTics.size,
            directorWave = wave,
            bossActive = bossActive || namedElitesActive > 0,
        )
    }

    companion object {
        /** Spawns in one window that make a Director wave heavy. */
        const val HEAVY_WAVE_SPAWNED = 6
        /** Bound window deques if sample() is never called. */
        private const val MAX_WINDOW_EVENTS = 1024
    }
}
