package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.MapData

/**
 * Seam-host wiring (UltraDooM Round 17, lane 01): the production
 * host layer over [StitchBake] + [SeamCorridor.graft], which until
 * now had no caller outside tests. The host prepares a stitched
 * cluster exactly one of two ways, fail-closed:
 *
 *  - [SeamHostMode.GRAFTED]: the graft proved every internal seam
 *    and the walkable corridor geometry is in the lump. The player
 *    walks portal -> corridor -> portal; this session only observes
 *    position and surfaces the host duties the graft deliberately
 *    left behind (seam approach for automap masking, origin entry,
 *    key reset / checkpoint on first entry via a seam).
 *  - [SeamHostMode.VOID_AIRLOCK] / [SeamHostMode.MIXED] (R29):
 *    per-seam outcomes degrade GRAFTED -> VOID_AIRLOCK
 *    (host-assisted synthesized sector in the void, entered by
 *    teleport at the authored exit assembly, exited by teleport
 *    at destination entry, honestly labelled NOT grafted) ->
 *    HOST_DRIVEN_FALLBACK. Cluster mode aggregates the mix;
 *    graft denial reasons are retained for every non-grafted
 *    seam. Airlock entry requires the chosen exit assembly --
 *    no host shortcut bypasses exit gating.
 *  - [SeamHostMode.HOST_DRIVEN_FALLBACK]: the graft denied (or
 *    threw -- caught, never propagated into the host) and the
 *    input [BakedStitch] is used untouched, exactly as before this
 *    lane: authored exit lines are inert seam triggers, and
 *    approaching one surfaces a [SeamHostEvent.Kind.HOST_DRIVEN_CROSSING]
 *    carrying the destination origin's recorded entry point for
 *    the host to teleport to. Denial reasons are kept verbatim on
 *    [SeamHostSession.denialReasons] so the host can report why
 *    the corridor is not there instead of guessing.
 *
 * A bake denial is different from a graft denial: there is no lump
 * at all, so [prepareBaked] returns [SeamHostPrepareResult.Denied]
 * and the host must not silently fall back to a single map.
 *
 * Determinism: position observation is pure integer geometry over
 * bake/graft tables, iterated in spec/corridor order; no clock, no
 * RNG, no playsim state is touched here. Key reset and checkpoint
 * are *events* -- applying them (clearing simulator keys, writing
 * a checkpoint save) stays the platform host's job, which is what
 * keeps this layer testable on the JVM and the E1M1 anchor
 * untouched: nothing here runs unless a host prepares a cluster.
 *
 * Honest limits:
 *  - Fallback trigger detection is proximity to the inert trigger
 *    line (the authored wall is impassable, so the player can
 *    never cross it for a segment test to see), armed once per
 *    approach and re-armed only after leaving the trigger radius.
 *    A seam whose source origin authored no exit line, or whose
 *    destination has no entry point, can never fire: fail-closed,
 *    the host must place that trigger itself (bake notes say so).
 *  - Sector-special-11 damaging-exit sectors (R35) are trigger
 *    sectors: they fire fallback/airlock entry only inside the
 *    sector at health below 11 (the authored gating; [onPlayerAt]
 *    takes health, default full = never fires), and the host
 *    must suppress the playsim level-complete for
 *    [SeamHostSession.sectorExitSuppressed] sectors. Explicit
 *    host crossing never fires a sector trigger.
 *  - [MaskState] persistence, thinker dormancy, and sky/music
 *    crossfade remain host/save duties, unchanged.
 *
 * Clean-room: original code over the bake/graft contracts above.
 * No WAD/music payload, no import path: inputs are [MapData] the
 * caller already loaded from the personal baked pack.
 */

enum class SeamHostMode {
    GRAFTED, VOID_AIRLOCK, MIXED, HOST_DRIVEN_FALLBACK
}

/** One host duty surfaced by [SeamHostSession.onPlayerAt]. */
data class SeamHostEvent(
    val kind: Kind,
    val seamId: String? = null,
    val origin: String? = null,
    /** ORIGIN_ENTERED only: first entry into [origin] this run. */
    val firstEntry: Boolean = false,
    /** ORIGIN_ENTERED only: host must clear held keys (seam rule). */
    val keyReset: Boolean = false,
    /** ORIGIN_ENTERED only: host must arm a checkpoint. */
    val checkpoint: Boolean = false,
    /** Teleport events only: landing (merged coords). */
    val landingX: Int? = null,
    val landingY: Int? = null,
    val landingAngle: Int? = null,
) {
    enum class Kind {
        SEAM_APPROACHED, CORRIDOR_ENTERED, ORIGIN_ENTERED,
        HOST_DRIVEN_CROSSING,
        /** R29: authored exit assembly reached; teleport into the
         *  void airlock west end (landing fields set). NOT a
         *  graft crossing and NOT origin entry: no key reset /
         *  checkpoint until destination entry. */
        VOID_AIRLOCK_ENTERED,
        /** R29: airlock east threshold crossed; teleport to the
         *  destination entry point (landing fields set). */
        VOID_AIRLOCK_EXITED,
    }
}

sealed interface SeamHostPrepareResult {
    data class Ready(val session: SeamHostSession) : SeamHostPrepareResult
    data class Denied(val reasons: List<String>) : SeamHostPrepareResult
}

object SeamHost {
    /**
     * Honest status surface (R22 lane02): one short HUD-safe line
     * per prepared cluster, in caller (campaign) order. No
     * prepared cluster is said out loud -- single-map -- never
     * rendered as blank, which would read as "grafted, nothing
     * to report". Pure formatting; no playsim/SNSV state read.
     */
    fun statusLines(sessions: Collection<SeamHostSession>): List<String> =
        if (sessions.isEmpty()) {
            listOf("SEAM: NO CLUSTER PREPARED - SINGLE-MAP")
        } else {
            sessions.map { it.statusLine() }
        }

    /**
     * Strip/readout form (R27 lane B): [statusLines] summary per
     * cluster plus, for fallback/inconsistent clusters, the
     * actual denial reason strings word-wrapped to the 76-char
     * strip width -- the device screenshot showed counts only
     * (REASONS=2), which cannot be acted on. Grafted clusters
     * stay one line. Callers cap how many lines their surface
     * fits; the full list is the debug readout + log contract.
     */
    fun detailLines(sessions: Collection<SeamHostSession>): List<String> =
        if (sessions.isEmpty()) {
            listOf("SEAM: NO CLUSTER PREPARED - SINGLE-MAP")
        } else {
            sessions.flatMap { it.detailLines() }
        }

    /** Full one-line-per-cluster log form of [statusLines]:
     *  grafted corridor seam ids, fallback denial reasons
     *  verbatim (newlines flattened so each cluster stays one
     *  log line). */
    fun logLines(sessions: Collection<SeamHostSession>): List<String> =
        if (sessions.isEmpty()) {
            listOf("SEAM: NO CLUSTER PREPARED - SINGLE-MAP")
        } else {
            sessions.map { it.logLine() }
        }

    /**
     * Bake [spec] from [maps] (keyed by origin name), then prepare
     * the seam host over the lump. Missing origin maps and bake
     * denials deny whole; graft denial is the fallback, not an error.
     */
    fun prepareBaked(
        spec: StitchClusterSpec,
        maps: Map<String, MapData>,
        options: SeamCorridorOptions = SeamCorridorOptions(),
        state: MaskState = MaskState(),
    ): SeamHostPrepareResult {
        val missing = spec.origins.filter { it !in maps }
        if (missing.isNotEmpty()) {
            return SeamHostPrepareResult.Denied(
                missing.map { "SEAM-HOST ${spec.name}: no map supplied for $it" },
            )
        }
        return when (val baked = StitchBake.bake(
            spec, spec.origins.map { maps.getValue(it) },
        )) {
            is StitchBakeResult.Denied ->
                SeamHostPrepareResult.Denied(baked.reasons)
            is StitchBakeResult.Ok ->
                SeamHostPrepareResult.Ready(prepare(baked.baked, options, state))
        }
    }

    /**
     * Prepare the seam host over an already-baked lump: graft
     * fail-closed, host-driven fallback preserved on any denial.
     * Never throws for a graft failure.
     */
    fun prepare(
        baked: BakedStitch,
        options: SeamCorridorOptions = SeamCorridorOptions(),
        state: MaskState = MaskState(),
    ): SeamHostSession {
        val result = try {
            SeamCorridor.graft(baked, options)
        } catch (e: Exception) {
            // Fail closed: a graft bug must degrade to the proven
            // host-driven crossing, never crash the host or leave a
            // half-grafted lump. Class name only -- messages may
            // carry coordinates and are not a stable contract.
            SeamCorridorResult.Denied(
                listOf(
                    "CORRIDOR ${baked.spec.name}: graft threw " +
                        "${e.javaClass.simpleName}; host-driven fallback",
                ),
            )
        }
        return when (result) {
            is SeamCorridorResult.Ok -> {
                val outcomes = result.grafted.outcomes
                val kinds = outcomes.map { it.crossing }.toSet()
                val mode = when {
                    kinds == setOf(SeamCrossing.GRAFTED) ->
                        SeamHostMode.GRAFTED
                    kinds == setOf(SeamCrossing.VOID_AIRLOCK) ->
                        SeamHostMode.VOID_AIRLOCK
                    else -> SeamHostMode.MIXED
                }
                SeamHostSession(
                    mode = mode,
                    baked = result.grafted.baked,
                    grafted = result.grafted,
                    denialReasons = result.grafted.denialReasons,
                    binding = result.grafted.binding(state),
                    seamOutcomes = outcomes,
                )
            }
            is SeamCorridorResult.Denied -> SeamHostSession(
                mode = SeamHostMode.HOST_DRIVEN_FALLBACK,
                baked = baked,
                grafted = null,
                denialReasons = result.reasons,
                binding = fallbackBinding(baked, state),
                seamOutcomes = baked.spec.seams.filter {
                    it.physical && it.src in baked.spec.origins &&
                        it.dst in baked.spec.origins
                }.map {
                    SeamOutcome(
                        it.id, SeamCrossing.HOST_DRIVEN_FALLBACK,
                    )
                },
            )
        }
    }

    /** Fallback automap binding: bake tags plus seam-approach
     *  sectors derived from the inert trigger lines' front sectors,
     *  so connector masking behaves the same in both modes. */
    private fun fallbackBinding(
        baked: BakedStitch,
        state: MaskState,
    ): StitchAutomapBinding {
        val approach = mutableMapOf<Int, MutableSet<String>>()
        for ((seamId, lines) in baked.seamTriggerLines) {
            for (index in lines) {
                val line = baked.map.linedefs.getOrNull(index) ?: continue
                val sector = baked.map.sidedefs.getOrNull(line.side0)
                    ?.sector ?: continue
                approach.getOrPut(sector) { mutableSetOf() } += seamId
            }
        }
        for ((seamId, sectors) in baked.seamSectorExitTriggers) {
            for (sector in sectors) {
                approach.getOrPut(sector) { mutableSetOf() } += seamId
            }
        }
        return StitchAutomapBinding(
            lines = baked.taggedLines,
            state = state,
            sectorOrigins = baked.sectorOrigins,
            secretSectors = baked.secretSectors,
            seamApproachSectors = approach.mapValues { it.value.toSet() },
        )
    }
}

/**
 * One prepared cluster as the host plays it. Call [onPlayerAt]
 * once per tic with the player position in merged coordinates;
 * apply the returned events (teleport on HOST_DRIVEN_CROSSING,
 * clear keys / arm checkpoint on ORIGIN_ENTERED). Attach
 * [binding] to the automap only while the simulator is running
 * [baked]'s lump -- its line indices are merged-lump indices.
 */
class SeamHostSession internal constructor(
    val mode: SeamHostMode,
    /** Effective lump: grafted geometry, or the untouched bake. */
    val baked: BakedStitch,
    val grafted: GraftedStitch?,
    /** Graft denial reasons; empty iff [mode] is GRAFTED. */
    val denialReasons: List<String>,
    val binding: StitchAutomapBinding,
    /** Fallback trigger proximity radius, map units. */
    val triggerRadius: Int = 48,
    /** Per-seam crossing outcomes (R29), shelf order. */
    val seamOutcomes: List<SeamOutcome> = emptyList(),
) {
    fun outcome(seamId: String): SeamCrossing? =
        seamOutcomes.firstOrNull { it.seamId == seamId }?.crossing
            ?: corridors.firstOrNull { it.seamId == seamId }?.crossing

    val corridors: List<SeamCorridorInfo> get() = grafted?.corridors.orEmpty()
    val state: MaskState get() = binding.state

    /** Merged sector indices whose authored sector-special-11
     *  exit is a seam trigger owned by this host (R35). The
     *  platform host must pass this to the simulator running
     *  [baked]'s lump (Simulator.sectorExitSuppressed) so the
     *  playsim level-complete does not fire inside the cluster;
     *  damage/health-floor gating stays authored-exact and
     *  this session fires the crossing at health below 11. */
    val sectorExitSuppressed: Set<Int>
        get() = baked.seamSectorExitTriggers.values
            .flatMap { it }.toSet()

    /**
     * Short status line for menu/debug-HUD surfaces (R22 lane02;
     * until now [mode] reached only `EngineHost.status`, which
     * no UI/log rendered outside the fatal-pack screen).
     * Uppercase TinyFont charset, at most 76 chars (320-wide
     * frame at 4px/char from x=8). Fail-closed wording: a
     * session whose fields contradict its mode (GRAFTED with
     * denial reasons / no graft / no corridors, fallback with
     * a graft attached) never claims GRAFTED -- it reports
     * INCONSISTENT and says to treat it as fallback.
     */
    fun statusLine(): String {
        val name = baked.spec.name.uppercase().map { ch ->
            if (ch in 'A'..'Z' || ch in '0'..'9' || ch == '-') ch else '-'
        }.joinToString("")
        val graftedCount = corridors.count {
            it.crossing == SeamCrossing.GRAFTED
        }
        val airlockCount = corridors.count {
            it.crossing == SeamCrossing.VOID_AIRLOCK
        }
        val fallbackCount = seamOutcomes.count {
            it.crossing == SeamCrossing.HOST_DRIVEN_FALLBACK
        }
        val line = when {
            mode == SeamHostMode.GRAFTED && grafted != null &&
                corridors.isNotEmpty() && airlockCount == 0 &&
                fallbackCount == 0 && denialReasons.isEmpty() ->
                "SEAM $name: GRAFTED CORRIDORS=${corridors.size}"
            mode == SeamHostMode.VOID_AIRLOCK && grafted != null &&
                airlockCount > 0 && graftedCount == 0 &&
                fallbackCount == 0 ->
                "SEAM $name: VOID AIRLOCK SEAMS=$airlockCount" +
                    " NOT GRAFTED"
            mode == SeamHostMode.MIXED && grafted != null &&
                corridors.isNotEmpty() ->
                "SEAM $name: MIXED GRAFTED=$graftedCount" +
                    " AIRLOCK=$airlockCount FALLBACK=$fallbackCount"
            mode == SeamHostMode.HOST_DRIVEN_FALLBACK &&
                grafted == null && denialReasons.isNotEmpty() ->
                "SEAM $name: HOST-DRIVEN FALLBACK - GRAFT DENIED" +
                    " REASONS=${denialReasons.size}"
            mode == SeamHostMode.HOST_DRIVEN_FALLBACK &&
                grafted == null ->
                "SEAM $name: HOST-DRIVEN FALLBACK - NO DENIAL REASON"
            else ->
                "SEAM $name: INCONSISTENT STATE - TREAT AS FALLBACK"
        }
        return line.take(76)
    }

    /**
     * [statusLine] plus each denial reason verbatim (sanitised
     * to the TinyFont charset, word-wrapped at 76 chars with a
     * DENY marker), for menu/pause strips and the debug readout.
     * A grafted session is just its summary; a fallback with no
     * recorded reason says so in the summary and adds nothing --
     * never an invented reason. Fail-closed wording is inherited
     * from [statusLine]: inconsistent state never reads GRAFTED.
     */
    fun detailLines(): List<String> {
        val graftedOk = mode == SeamHostMode.GRAFTED &&
            grafted != null && corridors.isNotEmpty() &&
            corridors.all { it.crossing == SeamCrossing.GRAFTED } &&
            denialReasons.isEmpty()
        if (graftedOk || denialReasons.isEmpty()) {
            return listOf(statusLine())
        }
        return listOf(statusLine()) + denialReasons.flatMap { reason ->
            wrapStrip("DENY " + stripSafe(reason))
        }
    }

    /** Uppercase TinyFont-safe form: A-Z 0-9 and " -:=+>/" kept,
     *  everything else (parens, commas, underscores) becomes a
     *  space, runs collapsed. Reason text stays readable and
     *  recognisable against the verbatim log line. */
    private fun stripSafe(text: String): String =
        text.uppercase().map { ch ->
            if (ch in 'A'..'Z' || ch in '0'..'9' || ch in " -:=+>/") {
                ch
            } else {
                ' '
            }
        }.joinToString("").replace(Regex(" +"), " ").trim()

    /** Word-wrap at 76 chars; continuation lines indent under
     *  the DENY marker. A single over-long word is hard-split. */
    private fun wrapStrip(text: String): List<String> {
        val lines = mutableListOf<String>()
        var rest = text
        var first = true
        while (rest.isNotEmpty()) {
            val indent = if (first) "  " else "       "
            val room = 76 - indent.length
            if (rest.length <= room) {
                lines += indent + rest
                break
            }
            var cut = rest.lastIndexOf(' ', room)
            if (cut <= 0) cut = room
            lines += indent + rest.substring(0, cut).trimEnd()
            rest = rest.substring(cut).trimStart()
            first = false
        }
        return lines
    }

    /** [statusLine] plus the evidence behind it, for the host
     *  log: corridor seam ids when grafted, denial reasons
     *  verbatim when fallback/inconsistent. One physical line. */
    fun logLine(): String {
        val seamDetail = if (seamOutcomes.isNotEmpty()) {
            " seams=" + seamOutcomes.joinToString(",") {
                "${it.seamId}=${it.crossing}"
            }
        } else if (corridors.isNotEmpty()) {
            " seams=" + corridors.joinToString(",") {
                "${it.seamId}=${it.crossing}"
            }
        } else ""
        val detail = when {
            mode == SeamHostMode.GRAFTED && grafted != null &&
                corridors.isNotEmpty() && denialReasons.isEmpty() ->
                seamDetail
            denialReasons.isNotEmpty() ->
                seamDetail + " denial: " +
                    denialReasons.joinToString("; ") {
                        it.replace(Regex("\\s+"), " ").trim()
                    }
            else -> seamDetail + " mode=$mode" +
                " corridors=${corridors.size}" +
                " grafted=${grafted != null}"
        }
        return statusLine() + detail
    }

    /** Origin the player was last observed inside, if any. */
    var currentOrigin: String? = null
        private set
    /** Corridor the player is currently inside, if any. */
    var currentCorridor: SeamCorridorInfo? = null
        private set

    private var pendingSeamId: String? = null
    private val armedTriggers = mutableSetOf<String>()

    private fun seam(id: String?): ClusterSeam? =
        id?.let { wanted -> baked.spec.seams.firstOrNull { it.id == wanted } }

    /**
     * Observe the player at merged ([x], [y]) with [health].
     * Returns host-duty events in deterministic order: approach,
     * corridor, origin entry, fallback crossing. Idempotent at
     * a fixed position: standing still never re-fires an event.
     * [health] gates sector-special-11 trigger sectors (R35):
     * they fire only below 11, the authored gating. The
     * default (full health) never fires a sector trigger --
     * a caller that does not supply health fails closed, it
     * does not bypass the drain.
     */
    fun onPlayerAt(
        x: Int,
        y: Int,
        health: Int = Int.MAX_VALUE,
    ): List<SeamHostEvent> {
        val events = mutableListOf<SeamHostEvent>()
        val sector = baked.map.sectorIndexAt(x, y)

        // Seam approach (automap connector reveal), all modes:
        // grafted portal sectors plus trigger front sectors for
        // airlock/fallback seams (binding carries both).
        if (sector != null) {
            val approached = (
                corridors.filter {
                    sector == it.srcSector || sector == it.dstSector
                }.map { it.seamId } +
                    binding.seamApproachSectors[sector]
                        .orEmpty().sorted()
                ).distinct()
            for (seamId in approached) {
                if (seamId !in state.seamsApproached) {
                    state.approachSeam(seamId)
                    events += SeamHostEvent(
                        SeamHostEvent.Kind.SEAM_APPROACHED, seamId = seamId,
                    )
                }
            }
        }

        // Corridor/airlock occupancy. Grafted: walked in through
        // a portal. Airlock: enclosed void sector, reachable
        // only by the host teleport at the authored exit (or a
        // save restored inside it) -- occupancy alone never
        // credits origin entry, key reset, or checkpoint.
        val corridor = grafted?.corridorAt(x, y)
        if (corridor != currentCorridor) {
            if (corridor != null) {
                pendingSeamId = corridor.seamId
                if (corridor.seamId !in state.seamsApproached) {
                    state.approachSeam(corridor.seamId)
                    events += SeamHostEvent(
                        SeamHostEvent.Kind.SEAM_APPROACHED,
                        seamId = corridor.seamId,
                    )
                }
                if (corridor.crossing == SeamCrossing.GRAFTED) {
                    events += SeamHostEvent(
                        SeamHostEvent.Kind.CORRIDOR_ENTERED,
                        seamId = corridor.seamId,
                    )
                }
            }
            currentCorridor = corridor
        }

        // Airlock east threshold: walk to the east end, host
        // teleports to destination entry. One-way by design
        // (like fallback); west wall is impassable, no backtrack
        // teleport is invented. Armed once per airlock entry.
        val airlock = corridor?.takeIf {
            it.crossing == SeamCrossing.VOID_AIRLOCK
        }
        if (airlock != null && x >= airlock.rect.x2 - triggerRadius) {
            val exitKey = airlock.seamId + ":airlock-exit"
            if (armedTriggers.add(exitKey)) {
                val seam = seam(airlock.seamId)
                val entry = seam?.let {
                    baked.placement(it.dst)?.entryPoint
                }
                if (seam != null && entry != null) {
                    pendingSeamId = seam.id
                    events += SeamHostEvent(
                        kind = SeamHostEvent.Kind.VOID_AIRLOCK_EXITED,
                        seamId = seam.id,
                        origin = seam.dst,
                        landingX = entry.x,
                        landingY = entry.y,
                        landingAngle = entry.angle,
                    )
                }
            }
        }

        // Origin entry: spawn, corridor exit, fallback landing,
        // and backtracking all land here exactly once per change.
        val origin = baked.originAt(x, y)
        if (origin != null && origin != currentOrigin) {
            val via = seam(pendingSeamId)?.takeIf {
                (it.src == currentOrigin && it.dst == origin) ||
                    (it.dst == currentOrigin && it.src == origin)
            }
            val first = state.enterOrigin(origin)
            events += SeamHostEvent(
                kind = SeamHostEvent.Kind.ORIGIN_ENTERED,
                seamId = via?.id,
                origin = origin,
                firstEntry = first,
                keyReset = first && via?.keyReset == true,
                checkpoint = first && via?.checkpoint == true,
            )
            currentOrigin = origin
            pendingSeamId = null
            armedTriggers.clear()
        }

        // A pending fallback crossing the host never applied (the
        // player walked away from the trigger) must not credit a
        // later, unrelated origin change to this seam.
        if (pendingSeamId != null &&
            outcome(pendingSeamId!!) != SeamCrossing.GRAFTED &&
            corridor == null &&
            origin == seam(pendingSeamId)?.src &&
            triggerDistance(pendingSeamId!!, x, y) > triggerRadius * 2 &&
            !sectorTriggerActive(pendingSeamId!!, sector, health)
        ) {
            pendingSeamId = null
        }

        if (origin != null) {
            triggerCrossing(origin, x, y, sector, health)
                ?.let { events += it }
        }
        return events
    }

    /**
     * Explicit host-driven crossing (use-key at the seam door).
     * Grafted sessions refuse: the corridor is walkable, there is
     * nothing to teleport. Unknown seam, wrong source origin, or
     * a destination with no entry point all refuse whole.
     */
    fun crossHostDriven(seamId: String): SeamHostEvent? {
        // Explicit teleport is fallback-only: grafted seams are
        // walkable, airlock seams enter at the authored exit
        // assembly (proximity), never by a host shortcut that
        // would bypass exit gating.
        if (outcome(seamId) != SeamCrossing.HOST_DRIVEN_FALLBACK) {
            return null
        }
        val seam = seam(seamId) ?: return null
        if (!seam.physical || seam.src != currentOrigin) return null
        return crossingEvent(seam)
    }

    /** Sector-special-11 trigger condition (R35): player sector
     *  is a recorded trigger sector of [seamId] and health is
     *  below 11 -- the authored gating, never mere entry. */
    private fun sectorTriggerActive(
        seamId: String,
        sector: Int?,
        health: Int,
    ): Boolean = health in 1..10 && sector != null &&
        sector in baked.seamSectorExitTriggers[seamId].orEmpty()

    /**
     * Trigger-proximity crossing per seam outcome: fallback
     * seams teleport straight to destination entry (pre-R29);
     * airlock seams teleport into the void airlock west end,
     * facing east, and only the east threshold + destination
     * entry complete the crossing. Proximity is to the chosen
     * assembly lines only for airlock seams -- an unchosen
     * assembly or secret exit nearby never fires it. (Known
     * fidelity gap, unchanged from fallback: proximity stands in
     * for switch-press / walk-cross / gun activation; the
     * recorded assembly kind is on the bake for a later round.)
     * Sector-special-11 trigger sectors (R35) fire on the
     * authored condition instead -- inside the sector at
     * health below 11 -- for fallback and airlock seams alike;
     * for airlock seams only the corridor's gated trigger
     * sectors count, never an ungated recorded sector.
     */
    private fun triggerCrossing(
        origin: String,
        x: Int,
        y: Int,
        sector: Int?,
        health: Int,
    ): SeamHostEvent? {
        for (seam in baked.spec.seams) {
            if (!seam.physical || seam.src != origin) continue
            if (seam.dst !in baked.spec.origins) continue
            val crossing = outcome(seam.id)
                ?: SeamCrossing.HOST_DRIVEN_FALLBACK
            if (crossing == SeamCrossing.GRAFTED) continue
            val corridor = corridors.firstOrNull {
                it.seamId == seam.id
            }
            val lines = if (crossing == SeamCrossing.VOID_AIRLOCK) {
                corridor?.triggerLines.orEmpty()
            } else {
                baked.seamTriggerLines[seam.id].orEmpty()
            }
            val sectorSectors =
                if (crossing == SeamCrossing.VOID_AIRLOCK) {
                    corridor?.triggerSectors.orEmpty()
                } else {
                    baked.seamSectorExitTriggers[seam.id].orEmpty()
                }
            if (lines.isEmpty() && sectorSectors.isEmpty()) continue
            val near = lines.isNotEmpty() &&
                lines.minOf { lineDistance(it, x, y) } <= triggerRadius
            val sectorFired = health in 1..10 && sector != null &&
                sector in sectorSectors
            if (!near && !sectorFired) {
                armedTriggers.remove(seam.id)
                continue
            }
            if (!armedTriggers.add(seam.id)) continue // already fired
            return if (crossing == SeamCrossing.VOID_AIRLOCK) {
                airlockEntryEvent(seam)
            } else {
                crossingEvent(seam, viaSectorTrigger = sectorFired)
            }
        }
        return null
    }

    private fun airlockEntryEvent(seam: ClusterSeam): SeamHostEvent? {
        val airlock = corridors.firstOrNull {
            it.seamId == seam.id &&
                it.crossing == SeamCrossing.VOID_AIRLOCK
        } ?: return null
        pendingSeamId = seam.id
        if (seam.id !in state.seamsApproached) state.approachSeam(seam.id)
        return SeamHostEvent(
            kind = SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED,
            seamId = seam.id,
            origin = seam.dst,
            landingX = airlock.rect.x1 + 64,
            landingY = (airlock.rect.y1 + airlock.rect.y2) / 2,
            landingAngle = 0, // facing east, down the airlock
        )
    }

    private fun crossingEvent(
        seam: ClusterSeam,
        viaSectorTrigger: Boolean = false,
    ): SeamHostEvent? {
        val entry = baked.placement(seam.dst)?.entryPoint ?: return null
        // Explicit host crossing (use-key) requires a recorded
        // exit line; a sector-special-11 trigger crosses only
        // via its authored health gating in triggerCrossing,
        // never by host shortcut (R35, no gating bypass).
        if (!viaSectorTrigger &&
            baked.seamTriggerLines[seam.id].isNullOrEmpty()
        ) return null
        pendingSeamId = seam.id
        if (seam.id !in state.seamsApproached) state.approachSeam(seam.id)
        return SeamHostEvent(
            kind = SeamHostEvent.Kind.HOST_DRIVEN_CROSSING,
            seamId = seam.id,
            origin = seam.dst,
            landingX = entry.x,
            landingY = entry.y,
            landingAngle = entry.angle,
        )
    }

    /** Distance to the nearest recorded trigger line of [seamId];
     *  [Int.MAX_VALUE] when the seam has no trigger line. */
    private fun triggerDistance(seamId: String, x: Int, y: Int): Int {
        var best = Int.MAX_VALUE
        for (index in baked.seamTriggerLines[seamId].orEmpty()) {
            best = minOf(best, lineDistance(index, x, y))
        }
        return best
    }

    private fun lineDistance(index: Int, x: Int, y: Int): Int {
        val line = baked.map.linedefs.getOrNull(index)
            ?: return Int.MAX_VALUE
        val a = baked.map.vertexes.getOrNull(line.v1)
            ?: return Int.MAX_VALUE
        val b = baked.map.vertexes.getOrNull(line.v2)
            ?: return Int.MAX_VALUE
        return pointSegmentDistance(x, y, a.x, a.y, b.x, b.y)
    }

    /** Integer point-to-segment distance (floor); deterministic. */
    private fun pointSegmentDistance(
        px: Int, py: Int, ax: Int, ay: Int, bx: Int, by: Int,
    ): Int {
        val dx = (bx - ax).toLong()
        val dy = (by - ay).toLong()
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq == 0L) 0.0 else (
            ((px - ax).toLong() * dx + (py - ay).toLong() * dy)
                .toDouble() / lenSq.toDouble()
            ).coerceIn(0.0, 1.0)
        val cx = ax + t * dx
        val cy = ay + t * dy
        return kotlin.math.hypot(px - cx, py - cy).toInt()
    }
}
