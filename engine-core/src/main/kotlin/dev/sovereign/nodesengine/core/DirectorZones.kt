package dev.sovereign.nodesengine.core

/**
 * Dormant zones + named elites for the spawn director (lane04
 * 2026-12-18; design source: ultradoom-master-plan/06-director-elites-roster.md
 * sections 2, 3, 5, 6, 8). Wired into Simulator production paths
 * (Round2 lane02): profile/mode-gated, recorded ZoneInput stream,
 * telegraphed spawns, snapshot/save replay. Glenn default: brutal
 * but fair -- high pressure inside hard fairness caps (DirectorFairness).
 *
 * A dormant zone holds a deterministic slice of the map's director budget
 * and spends nothing until its recorded activation input arrives. A named
 * elite is RESERVED, OFF-BUDGET (doc 06 section 6.2): its shadow cost is
 * ledgered for telemetry/balance but never deducted from spendable budget,
 * and it spawns on zone activation regardless of budget, mercy, or the
 * concurrency cap (it consumes a concurrency slot, so escort waves defer
 * around it instead of stacking on it).
 *
 * Determinism contract (doc 06 section 8): every output is a pure function
 * of (config, recorded ZoneInput stream). No wall clock, no playsim RNG
 * (PrototypeDirector's separate LCG is seeded per zone/wave from the
 * recorded seed), no hash-map iteration order (zones/elites are sorted by
 * id at construction). Inputs must arrive with non-decreasing tics; an
 * out-of-order input is rejected deterministically, never reordered.
 *
 * Profile gate: VANILLA_STRICT or a director-disabled CampaignMode
 * (Classic / Power Fantasy) is provably inert here -- onInput returns no
 * events and mutates no state, so stateHash() is unchanged by any input
 * stream. Invalid configuration also fails closed (inert + errors list),
 * never partially active.
 */

enum class ZoneState { DORMANT, ACTIVE, CLEARED, EXPIRED }

enum class ZoneActivation { AREA_ENTERED, KEY_ACQUIRED, KILL_FRACTION, TIMED }

enum class TrophyState { UNSEEN, SPAWNED, SLAIN, ESCAPED }

/** Anchor plus the fairness facts doc 06 section 3.2 needs. An anchor is
 *  usable only if it is not on a key/exit/secret trigger and is either out
 *  of player sight or telegraphed (teleport fog + sound). Sight/telegraph
 *  are authored overlay facts here; live LOS checks are a wiring gap. */
data class ZoneAnchor(
    val anchor: SpawnAnchor,
    val telegraphed: Boolean = false,
    val inPlayerSight: Boolean = false,
    val onKeyExitOrSecret: Boolean = false,
) {
    val usable: Boolean get() = !onKeyExitOrSecret && (!inPlayerSight || telegraphed)
}

/**
 * One dormant zone. [weightPermille] is relative (weights need not sum to
 * 1000; allocation normalizes). [waveFractionPermille] is the share of the
 * zone's REMAINING budget each wave tranche may spend (500 = half, then
 * half of what's left, ...; the final tranche is whatever remains once it
 * can no longer be split above the cheapest eligible monster).
 */
data class DormantZone(
    val id: String,
    val weightPermille: Int,
    val activation: ZoneActivation,
    val anchors: List<ZoneAnchor>,
    val sectorTags: Set<Int> = emptySet(),
    val killFractionPermille: Int = 0,
    val activateAtTic: Long = Long.MAX_VALUE,
    val maxConcurrent: Int = 6, // DirectorFairness.ZONE_MAX_CONCURRENT (lane B6)
    val waveFractionPermille: Int = 500,
    val cooldownTics: Long = 0,
)

/** Fixed registry definition, never a random promotion (doc 06 section 6.1).
 *  [eraBreakOneTier] is the Master-branch allowance: base species may come
 *  from one chapter past the host chapter. Names are original project data. */
data class NamedElite(
    val id: String,
    val name: String,
    val baseThing: ThingId,
    val graft: String,
    val zoneId: String,
    val anchor: ZoneAnchor,
    val eraBreakOneTier: Boolean = false,
    val epitaph: String = "",
)

/** One recorded director input. Everything the reducer may read arrives
 *  here, so a demo/save that records seed + this stream replays exactly.
 *  [value]: sector tag for AREA_ENTERED, permille for KILL_FRACTION. */
data class ZoneInput(
    val tic: Long,
    val kind: Kind,
    val zoneId: String = "",
    val value: Int = 0,
    val playerHp: Int = 100,
    val deathsOnMap: Int = 0,
    val liveDirectorMonsters: Int = 0,
) {
    enum class Kind {
        AREA_ENTERED, KEY_ACQUIRED, KILL_FRACTION, TICK,
        WAVE_CLEARED, NAMED_ELITE_SLAIN, MAP_EXIT,
    }
}

sealed interface ZoneEvent {
    val tic: Long
    data class Activated(override val tic: Long, val zoneId: String, val allocation: Int) : ZoneEvent
    data class WaveSpawned(
        override val tic: Long, val zoneId: String, val waveIndex: Int,
        val decisions: List<DirectorDecision>, val spent: Int, val remaining: Int,
        val mercyApplied: Boolean,
    ) : ZoneEvent
    data class WaveDeferred(override val tic: Long, val zoneId: String, val reason: String) : ZoneEvent
    data class NamedEliteSpawned(
        override val tic: Long, val eliteId: String, val name: String,
        val thing: ThingId, val grafts: List<String>, val anchor: SpawnAnchor,
        val shadowCost: Int, val hpScalePermille: Int,
    ) : ZoneEvent
    data class TrophyChanged(override val tic: Long, val eliteId: String, val state: TrophyState) : ZoneEvent
    data class ZoneCleared(override val tic: Long, val zoneId: String, val dustRemaining: Int) : ZoneEvent
    data class MapExitLedger(
        override val tic: Long, val unspent: Int, val carryToNextMap: Int,
        val escapedEliteIds: List<String>, val dormantZoneIds: List<String>,
    ) : ZoneEvent
    data class InputRejected(override val tic: Long, val reason: String) : ZoneEvent
}

data class ZoneDirectorConfig(
    val profile: EngineProfile,
    val mode: CampaignMode,
    val seed: Long,
    val chapterIndex: Int,
    val totalBudget: DirectorBudget,
    val zones: List<DormantZone>,
    val namedElites: List<NamedElite> = emptyList(),
    val roster: List<ThingDefinition>,
    val hellEscalates: Boolean = false,
    val dominantAmmo: AmmoType = AmmoType.NONE,
    val ngPlusTier: Int = 0,
    val globalMaxConcurrent: Int = 10, // DirectorFairness.GLOBAL_MAX_CONCURRENT (lane B6)
    val directorVersion: Int = 1,
)

/**
 * Brutal-but-fair defaults (Glenn, 18 Dec 2026). Brutal: a budget
 * floor so even a pistol-start map gets pressure, 65% tranches,
 * short cooldown, timed anti-camping zone, named elites guaranteed
 * off-budget. Fair: hard concurrency caps (global 12 / zone 8),
 * every production spawn telegraphed [TELEGRAPH_TICS] ahead, budget
 * capped at half the placed threat, mercy discount retained, no
 * anchor on key/exit/secret, at most one named elite per zone.
 * Caps are validation-enforced (fail closed), not advisory.
 */
object DirectorFairness {
    // Lane B6 balance sim (swarm-b/lane06-director/REPORT.md): fewer,
    // bigger waves with real breathing room; tighter concurrency.
    const val GLOBAL_MAX_CONCURRENT = 10
    const val ZONE_MAX_CONCURRENT = 6
    const val WAVE_FRACTION_PERMILLE = 700
    const val COOLDOWN_TICS = 210L // 6 s at 35 tics/s
    const val TELEGRAPH_TICS = 35 // 1 s warning before any spawn lands
    const val TIMED_ZONE_TIC = 3150L // 90 s anti-camping pressure
    const val KILL_FRACTION_PERMILLE = 500
    const val MIN_TRANCHE = 35 // a wave is a wave, not one Imp
    const val MIN_ZONE_ALLOCATION = 20 // below this a zone is dust; fold it
    const val MAX_AREA_ZONES = 3
    const val MERCY_PERMILLE = 500
    const val CARRY_CAP = 100

    /** Next-map carry consumption clamp (Round7 lane07): the exit
     *  ledger already caps at [CARRY_CAP]; every consumption seam
     *  re-clamps so a crafted/restored value can never inject more,
     *  and the -1 "exit not fed" sentinel consumes as zero. */
    fun carryInPoints(raw: Int): Int = raw.coerceIn(0, CARRY_CAP)
    const val NAMED_MIN_PLACED_COST = 300

    /** Director pressure by skill (was: skill-blind). Skill 5 already
     *  has fast/respawn placed monsters, so only +15% budget. */
    fun skillPermille(skill: Int): Int = when (skill) {
        1 -> 500; 2 -> 700; 3 -> 850; 5 -> 1150; else -> 1000
    }

    /** Named-elite base-cost cap. Was: highest era-legal cost, i.e. an
     *  off-budget Cyberdemon on every map incl. E1/tiny/skill 1
     *  (shadow up to 11.5x placed threat in sim). Chapter cap, shadow
     *  <= ~0.6x placed, Cyberdemon only on slaughter-scale maps
     *  (placed >= 4000), halved on skill 2, none on skill 1/tiny. */
    fun namedEliteCap(chapterIndex: Int, placedCost: Int, skill: Int): Int {
        if (placedCost < NAMED_MIN_PLACED_COST || skill <= 1) return 0
        var cap = when {
            chapterIndex >= 10 -> 240
            chapterIndex >= 8 -> 240
            chapterIndex >= 6 -> 220
            else -> 130
        }
        if (placedCost >= 4000) cap = maxOf(cap, placedCost / 8)
        cap = minOf(cap, placedCost * 6 / 25, 600)
        if (skill == 2) cap /= 2
        return cap
    }

    /**
     * Map budget frozen at arm time (after carryover, before tic 1
     * inputs) and recorded in the snapshot, so replay never depends
     * on playsim RNG state. Authored points win verbatim; otherwise
     * deficit x1.25 with a floor of placed/8 and a cap of
     * 2*placed+100 (sparse maps still field a wave; concurrency,
     * tranche and telegraph caps carry the fairness).
     * A map with no placed monsters gets no auto budget (nothing to
     * anchor fairness against); authored budget may still spend.
     */
    fun budgetPoints(
        power: PlayerPowerScore, placedMonsterCosts: List<Int>,
        authoredPoints: Int?,
        skill: Int = 4, ngPlusTier: Int = 0,
    ): Int {
        if (authoredPoints != null) return maxOf(0, authoredPoints)
        val placed = placedMonsterCosts.sum()
        if (placed <= 0) return 0
        val deficit = DirectorBudget.compute(
            power, DirectorMath.baselineThreat(placedMonsterCosts)).points
        // Floor placed/8 keeps pressure on authored maps, halved for a
        // pistol-start-power player (power < 100) the map was authored
        // for. Cap placed*2/3: was 2*placed+100 (2.77x on tiny maps).
        val floor = if (power.value < 100) placed / 16 else placed / 8
        val brutal = minOf(maxOf(deficit, floor), placed * 2 / 3)
        val skilled = brutal * skillPermille(skill) / 1000
        // NG+ was budget-flat (elite HP/graft only): +15%/tier, cap 3.
        return skilled * (100 + 15 * minOf(3, maxOf(0, ngPlusTier))) / 100
    }
}

/**
 * Authored overlay handed to Simulator. Null fields derive
 * deterministically at arm time (seed from sim seed + chapter,
 * budget from [DirectorFairness.budgetPoints]); the derived values
 * are recorded in the snapshot header, never re-derived on load.
 */
data class ZoneDirectorOverlay(
    val zones: List<DormantZone>,
    val namedElites: List<NamedElite> = emptyList(),
    val totalBudgetPoints: Int? = null,
    val seed: Long? = null,
    val ngPlusTier: Int = 0,
    val globalMaxConcurrent: Int = DirectorFairness.GLOBAL_MAX_CONCURRENT,
    val directorVersion: Int = 1,
)

/** Canonical overlay fingerprint recorded in saves: restoring a
 *  zone-director snapshot into a sim built with a different overlay
 *  fails closed instead of replaying inputs against other zones. */
fun ZoneDirectorOverlay.fingerprint(): String {
    val sb = StringBuilder()
    sb.append("v").append(directorVersion).append('|').append(ngPlusTier)
        .append('|').append(globalMaxConcurrent)
    for (z in zones.sortedBy { it.id }) {
        sb.append("|z:").append(z.id).append(',').append(z.weightPermille)
            .append(',').append(z.activation).append(',')
            .append(z.sectorTags.sorted().joinToString("+")).append(',')
            .append(z.killFractionPermille).append(',').append(z.activateAtTic)
            .append(',').append(z.maxConcurrent).append(',')
            .append(z.waveFractionPermille).append(',').append(z.cooldownTics)
        for (a in z.anchors) {
            sb.append(",a:").append(a.anchor.x).append('/').append(a.anchor.y)
                .append('/').append(a.anchor.sectorTag).append('/')
                .append(if (a.telegraphed) 1 else 0)
                .append(if (a.inPlayerSight) 1 else 0)
                .append(if (a.onKeyExitOrSecret) 1 else 0)
        }
    }
    for (e in namedElites.sortedBy { it.id }) {
        sb.append("|e:").append(e.id).append(',').append(e.baseThing.editorNumber)
            .append(',').append(e.graft).append(',').append(e.zoneId)
            .append(',').append(e.anchor.anchor.x).append('/')
            .append(e.anchor.anchor.y).append(',')
            .append(if (e.eraBreakOneTier) 1 else 0)
    }
    var hash = -3750763034362895579L
    for (b in sb.toString().toByteArray(Charsets.UTF_8)) {
        hash = hash xor (b.toLong() and 0xFF)
        hash *= 1099511628211L
    }
    return "%016x".format(hash)
}

/**
 * Production default overlay derived from map facts only (placed
 * monster anchors with their sector tags): one AREA zone per tagged
 * sector that actually holds an anchor, plus KEY, KILL_FRACTION and
 * TIMED pressure zones over all anchors. Every anchor is
 * telegraphed (Simulator delays the spawn and emits the warning
 * event); none is marked key/exit/secret because anchors are placed
 * monster positions, and live sight is covered by the telegraph.
 * [namedEliteName] (finale champion / branch warden, from
 * CampaignPosition) adds one guaranteed elite on the KEY zone:
 * era-legal killable base with the highest director cost (ties by
 * lowest editor number), graft and anchor chosen deterministically
 * from [seed]. No name = no invented elite.
 */
fun autoZoneOverlay(
    anchors: List<SpawnAnchor>,
    roster: List<ThingDefinition>,
    chapterIndex: Int,
    seed: Long,
    namedEliteName: String? = null,
    ngPlusTier: Int = 0,
    hellEscalates: Boolean = false,
    placedCost: Int = 0,
    skill: Int = 4,
): ZoneDirectorOverlay {
    if (anchors.isEmpty()) return ZoneDirectorOverlay(emptyList(), ngPlusTier = ngPlusTier)
    fun zoneAnchors(list: List<SpawnAnchor>) =
        list.map { ZoneAnchor(it, telegraphed = true) }
    fun brutal(
        id: String, weight: Int, activation: ZoneActivation,
        zoneAnchorList: List<SpawnAnchor>, tags: Set<Int> = emptySet(),
        killFraction: Int = 0, atTic: Long = Long.MAX_VALUE,
    ) = DormantZone(
        id = id, weightPermille = weight, activation = activation,
        anchors = zoneAnchors(zoneAnchorList), sectorTags = tags,
        killFractionPermille = killFraction, activateAtTic = atTic,
        maxConcurrent = DirectorFairness.ZONE_MAX_CONCURRENT,
        waveFractionPermille = DirectorFairness.WAVE_FRACTION_PERMILLE,
        cooldownTics = DirectorFairness.COOLDOWN_TICS,
    )
    val zones = mutableListOf<DormantZone>()
    val tags = anchors.map { it.sectorTag }.filter { it != 0 }.distinct().sorted()
    // Cap area zones (lane B6): one zone per tagged sector fragmented
    // the budget into dust allocations (< cheapest monster) on
    // many-tag maps. Extra tags merge into the capped groups.
    val groups = if (tags.isEmpty()) emptyList() else {
        val per = (tags.size + DirectorFairness.MAX_AREA_ZONES - 1) /
            DirectorFairness.MAX_AREA_ZONES
        tags.chunked(per)
    }
    for (group in groups) {
        zones += brutal(
            "area-" + group.joinToString("-"), 200 / maxOf(1, groups.size),
            ZoneActivation.AREA_ENTERED,
            anchors.filter { it.sectorTag in group }, tags = group.toSet(),
        )
    }
    zones += brutal("key", 350, ZoneActivation.KEY_ACQUIRED, anchors)
    zones += brutal(
        "kill", 300, ZoneActivation.KILL_FRACTION, anchors,
        killFraction = DirectorFairness.KILL_FRACTION_PERMILLE,
    )
    zones += brutal(
        "timed", 150, ZoneActivation.TIMED, anchors,
        atTic = DirectorFairness.TIMED_ZONE_TIC,
    )
    val elites = mutableListOf<NamedElite>()
    val namedCap = DirectorFairness.namedEliteCap(chapterIndex, placedCost, skill)
    if (namedEliteName != null && namedCap > 0) {
        val base = roster
            .filter {
                // Capped base (see namedEliteCap); no SUMMONER base
                // (Arch-vile/Pain Elemental spawn off-ledger bodies),
                // no Sovereign-range species as a Doom chapter champion.
                it.monster && it.killable && it.directorCost in 1..namedCap &&
                    CombatRole.SUMMONER !in it.roles &&
                    it.id.editorNumber !in 3100..3199 &&
                    (it.directorFromChapter <= chapterIndex ||
                        (hellEscalates && it.directorFromChapter == 10 &&
                            chapterIndex >= 8))
            }
            .sortedWith(
                compareByDescending<ThingDefinition> { it.directorCost }
                    .thenBy { it.id.editorNumber }
            )
            .firstOrNull()
        if (base != null) {
            val sortedAnchors = anchors.sortedWith(
                compareBy<SpawnAnchor> { it.x }.thenBy { it.y }.thenBy { it.sectorTag })
            val anchor = sortedAnchors[
                ((seed ushr 17) % sortedAnchors.size).toInt().let {
                    if (it < 0) -it else it
                }]
            elites += NamedElite(
                id = "named-elite", name = namedEliteName,
                baseThing = base.id,
                graft = ELITE_GRAFTS[
                    ((seed ushr 29) % ELITE_GRAFTS.size).toInt().let {
                        if (it < 0) -it else it
                    }],
                zoneId = "key",
                anchor = ZoneAnchor(anchor, telegraphed = true),
                epitaph = "$namedEliteName — slain",
            )
        }
    }
    return ZoneDirectorOverlay(zones, elites, ngPlusTier = ngPlusTier)
}

/** Ledger snapshot. Invariant: spent + remaining + unallocated == total.
 *  [reservedNamedShadow] is deliberately OUTSIDE that equation (off-budget). */
data class ZoneLedger(
    val total: Int, val allocated: Int, val unallocated: Int,
    val spent: Int, val remaining: Int,
    val reservedNamedShadow: Int, val namedElitesSpawned: Int,
)

class DormantZoneDirector(private val config: ZoneDirectorConfig) {

    private val zones: List<DormantZone> = config.zones.sortedBy { it.id }
    private val elites: List<NamedElite> = config.namedElites.sortedBy { it.id }
    private val rosterById: Map<ThingId, ThingDefinition> =
        config.roster.associateBy { it.id }

    val validationErrors: List<String> = validate()

    /** Profile/mode gate, same shape as Simulator.directorActive, plus
     *  fail-closed on invalid config. */
    val enabled: Boolean =
        config.profile == EngineProfile.SOVEREIGN_EXTENDED &&
            config.mode.directorEnabled && validationErrors.isEmpty()

    // Deterministic largest-remainder split: sum(allocations) == total
    // exactly whenever zones exist, ties broken by sorted zone id.
    private val allocation: Map<String, Int> = allocate()
    private val remaining: MutableMap<String, Int> = allocation.toMutableMap()
    private val state: MutableMap<String, ZoneState> =
        zones.associate { it.id to ZoneState.DORMANT }.toMutableMap()
    private val waveIndex: MutableMap<String, Int> =
        zones.associate { it.id to 0 }.toMutableMap()
    private val aliveInZone: MutableMap<String, Int> =
        zones.associate { it.id to 0 }.toMutableMap()
    private val pendingWave: MutableSet<String> = mutableSetOf()
    private val nextWaveReadyTic: MutableMap<String, Long> =
        zones.associate { it.id to 0L }.toMutableMap()
    private val trophy: MutableMap<String, TrophyState> =
        elites.associate { it.id to TrophyState.UNSEEN }.toMutableMap()
    private var spentTotal = 0
    // Spawns already committed by THIS input: the recorded
    // liveDirectorMonsters snapshot is stale across zones activating
    // on one input, which let each zone fill to its cap independently
    // (4 zones x 8 = 32 vs global 12). Count them as we commit.
    private var liveBoostThisInput = 0
    private var reservedShadowTotal = 0
    private var lastTic = Long.MIN_VALUE
    private var exited = false

    /** True while a deferred wave or an un-fired TIMED zone still
     *  needs periodic TICK inputs from the host (bounded: 1/second). */
    fun hasPendingWork(): Boolean = enabled && !exited &&
        (pendingWave.isNotEmpty() || zones.any {
            it.activation == ZoneActivation.TIMED &&
                state[it.id] == ZoneState.DORMANT
        })

    fun zoneState(zoneId: String): ZoneState? = state[zoneId]
    fun trophyState(eliteId: String): TrophyState? = trophy[eliteId]
    fun zoneRemaining(zoneId: String): Int = remaining[zoneId] ?: 0
    fun zoneAllocation(zoneId: String): Int = allocation[zoneId] ?: 0

    fun ledger(): ZoneLedger {
        val allocated = allocation.values.sum()
        return ZoneLedger(
            total = config.totalBudget.points,
            allocated = allocated,
            unallocated = config.totalBudget.points - allocated,
            spent = spentTotal,
            remaining = remaining.values.sum(),
            reservedNamedShadow = reservedShadowTotal,
            namedElitesSpawned = trophy.values.count { it != TrophyState.UNSEEN },
        )
    }

    /** Canonical FNV-1a hash of all mutable state; replay equality check. */
    fun stateHash(): String {
        val sb = StringBuilder()
        sb.append("v").append(config.directorVersion).append('|').append(enabled)
        for (z in zones) {
            sb.append('|').append(z.id).append(':').append(state[z.id])
                .append(':').append(allocation[z.id]).append(':').append(remaining[z.id])
                .append(':').append(waveIndex[z.id]).append(':').append(aliveInZone[z.id])
                .append(':').append(if (z.id in pendingWave) 1 else 0)
        }
        for (e in elites) sb.append('|').append(e.id).append(':').append(trophy[e.id])
        sb.append('|').append(spentTotal).append(':').append(reservedShadowTotal)
            .append(':').append(lastTic).append(':').append(exited)
        var hash = -3750763034362895579L // FNV-1a 64 offset basis
        for (b in sb.toString().toByteArray(Charsets.UTF_8)) {
            hash = hash xor (b.toLong() and 0xFF)
            hash *= 1099511628211L // FNV prime; overflow wrap is intended
        }
        return "%016x".format(hash)
    }

    fun onInput(input: ZoneInput): List<ZoneEvent> {
        if (!enabled) return emptyList() // inert: no events, no mutation
        if (exited) return listOf(ZoneEvent.InputRejected(input.tic, "after-map-exit"))
        if (input.tic < lastTic) {
            return listOf(ZoneEvent.InputRejected(input.tic, "out-of-order-tic"))
        }
        lastTic = input.tic
        liveBoostThisInput = 0
        val events = mutableListOf<ZoneEvent>()
        when (input.kind) {
            ZoneInput.Kind.AREA_ENTERED -> zones
                .filter { it.activation == ZoneActivation.AREA_ENTERED && input.value in it.sectorTags }
                .forEach { activate(it, input, events) }
            ZoneInput.Kind.KEY_ACQUIRED -> zones
                .filter { it.activation == ZoneActivation.KEY_ACQUIRED }
                .forEach { activate(it, input, events) }
            ZoneInput.Kind.KILL_FRACTION -> zones
                .filter {
                    it.activation == ZoneActivation.KILL_FRACTION &&
                        input.value >= it.killFractionPermille
                }
                .forEach { activate(it, input, events) }
            ZoneInput.Kind.TICK -> {
                zones.filter {
                    it.activation == ZoneActivation.TIMED && input.tic >= it.activateAtTic
                }.forEach { activate(it, input, events) }
                retryPending(input, events)
            }
            ZoneInput.Kind.WAVE_CLEARED -> {
                val zone = zones.firstOrNull { it.id == input.zoneId }
                if (zone == null || state[zone.id] != ZoneState.ACTIVE) {
                    events += ZoneEvent.InputRejected(input.tic, "wave-cleared-not-active:${input.zoneId}")
                } else {
                    // Authored/director bodies in this zone are gone; a
                    // still-living named elite keeps its slot (tracked via
                    // trophy state, re-added below).
                    aliveInZone[zone.id] = elites.count {
                        it.zoneId == zone.id && trophy[it.id] == TrophyState.SPAWNED
                    }
                    pendingWave += zone.id
                    trySpendWave(zone, input, events)
                }
            }
            ZoneInput.Kind.NAMED_ELITE_SLAIN -> {
                val elite = elites.firstOrNull { it.id == input.zoneId }
                if (elite == null || trophy[elite.id] != TrophyState.SPAWNED) {
                    // Idempotent: duplicate/unknown slain reports change nothing.
                    events += ZoneEvent.InputRejected(input.tic, "elite-not-spawned:${input.zoneId}")
                } else {
                    trophy[elite.id] = TrophyState.SLAIN
                    aliveInZone[elite.zoneId] =
                        maxOf(0, (aliveInZone[elite.zoneId] ?: 0) - 1)
                    events += ZoneEvent.TrophyChanged(input.tic, elite.id, TrophyState.SLAIN)
                    val zone = zones.first { it.id == elite.zoneId }
                    if (state[zone.id] == ZoneState.ACTIVE && zone.id in pendingWave) {
                        trySpendWave(zone, input, events)
                    }
                }
            }
            ZoneInput.Kind.MAP_EXIT -> {
                exited = true
                val escaped = elites.filter { trophy[it.id] == TrophyState.SPAWNED }
                for (e in escaped) {
                    trophy[e.id] = TrophyState.ESCAPED
                    events += ZoneEvent.TrophyChanged(input.tic, e.id, TrophyState.ESCAPED)
                }
                val dormant = zones.filter { state[it.id] == ZoneState.DORMANT }
                for (z in zones) {
                    if (state[z.id] == ZoneState.DORMANT || state[z.id] == ZoneState.ACTIVE) {
                        state[z.id] = ZoneState.EXPIRED
                    }
                }
                pendingWave.clear()
                val unspent = remaining.values.sum() +
                    (config.totalBudget.points - allocation.values.sum())
                // Doc 06 section 2.2: 25% of unspent carries ("Hell
                // remembers"), the rest decays. Exits are never gated:
                // this fires whenever the player leaves, budget or not.
                events += ZoneEvent.MapExitLedger(
                    tic = input.tic, unspent = unspent,
                    carryToNextMap = minOf(unspent / 4, DirectorFairness.CARRY_CAP),
                    escapedEliteIds = escaped.map { it.id },
                    dormantZoneIds = dormant.map { it.id },
                )
            }
        }
        return events
    }

    private fun activate(zone: DormantZone, input: ZoneInput, events: MutableList<ZoneEvent>) {
        if (state[zone.id] != ZoneState.DORMANT) return // idempotent re-entry
        state[zone.id] = ZoneState.ACTIVE
        events += ZoneEvent.Activated(input.tic, zone.id, allocation[zone.id] ?: 0)
        // Named elites first: guaranteed, off-budget, cap-exempt.
        for (elite in elites.filter { it.zoneId == zone.id && trophy[it.id] == TrophyState.UNSEEN }) {
            spawnNamedElite(elite, input, events)
        }
        pendingWave += zone.id
        trySpendWave(zone, input, events)
    }

    private fun spawnNamedElite(elite: NamedElite, input: ZoneInput, events: MutableList<ZoneEvent>) {
        val base = rosterById.getValue(elite.baseThing)
        val shadow = shadowCost(base.directorCost)
        reservedShadowTotal += shadow
        liveBoostThisInput += 1
        trophy[elite.id] = TrophyState.SPAWNED
        aliveInZone[elite.zoneId] = (aliveInZone[elite.zoneId] ?: 0) + 1
        events += ZoneEvent.NamedEliteSpawned(
            tic = input.tic, eliteId = elite.id, name = elite.name,
            thing = elite.baseThing, grafts = graftsFor(elite),
            anchor = elite.anchor.anchor, shadowCost = shadow,
            // Doc 06 section 7: NG+ named elites +50% HP (tier>=1, flat).
            hpScalePermille = if (config.ngPlusTier >= 1) 1500 else 1000,
        )
        events += ZoneEvent.TrophyChanged(input.tic, elite.id, TrophyState.SPAWNED)
    }

    /** Doc 06 section 2.1: elite promotion x2.5 base, min +6. NOTE: this
     *  deliberately differs from PrototypeDirector's in-wave surcharge
     *  (cost/2); reconciling the two scales is a WO-05 feel-pass gap. */
    private fun shadowCost(baseCost: Int): Int =
        maxOf(baseCost + 6, (baseCost * 5 + 1) / 2)

    /** One graft normally; NG+2 stacks a second, deterministic from
     *  seed+elite id, never a repeat, never Volatile+Summoner (doc 06 s5). */
    private fun graftsFor(elite: NamedElite): List<String> {
        if (config.ngPlusTier < 2) return listOf(elite.graft)
        val forbidden = setOf(elite.graft) +
            if (elite.graft == "Volatile") setOf("Summoner")
            else if (elite.graft == "Summoner") setOf("Volatile") else emptySet()
        val pool = ELITE_GRAFTS.filter { it !in forbidden }
        var h = config.seed xor elite.id.hashCode().toLong()
        h = h * 6364136223846793005L + 1442695040888963407L
        val second = pool[((h ushr 33) % pool.size).toInt()]
        return listOf(elite.graft, second)
    }

    private fun retryPending(input: ZoneInput, events: MutableList<ZoneEvent>) {
        for (zone in zones) {
            if (zone.id in pendingWave && state[zone.id] == ZoneState.ACTIVE) {
                trySpendWave(zone, input, events)
            }
        }
    }

    private fun trySpendWave(zone: DormantZone, input: ZoneInput, events: MutableList<ZoneEvent>) {
        if (zone.id !in pendingWave) return
        val left = remaining[zone.id] ?: 0
        val cheapest = cheapestEligibleCost()
        if (cheapest == null) {
            events += ZoneEvent.WaveDeferred(input.tic, zone.id, "no-eligible-roster")
            return // budget retained, pending kept
        }
        if (left < cheapest) {
            // Dust: cannot field even the cheapest monster. Zone is done;
            // dust stays in remaining and feeds the 25% exit carry.
            pendingWave -= zone.id
            state[zone.id] = ZoneState.CLEARED
            events += ZoneEvent.ZoneCleared(input.tic, zone.id, left)
            return
        }
        if (input.tic < (nextWaveReadyTic[zone.id] ?: 0L)) {
            events += ZoneEvent.WaveDeferred(input.tic, zone.id, "cooldown")
            return
        }
        val alive = aliveInZone[zone.id] ?: 0
        if (alive >= zone.maxConcurrent ||
            input.liveDirectorMonsters + liveBoostThisInput >= config.globalMaxConcurrent
        ) {
            events += ZoneEvent.WaveDeferred(input.tic, zone.id, "concurrency-cap")
            return // pending retained; a later TICK/WAVE_CLEARED retries
        }
        // Tranche: fraction of remaining, rolled up so a wave can always
        // field at least the cheapest monster while budget allows.
        var tranche = maxOf(
            cheapest, left * zone.waveFractionPermille / 1000,
            DirectorFairness.MIN_TRANCHE)
        tranche = minOf(left, tranche)
        // Mercy (doc 06 section 3.3, tuned lane B6): HP<30 or >=2
        // deaths -> tranche x0.5 and promotions suspended. Half the
        // discount is burned below (forgiven, not deferred); the rest
        // stays in remaining. Named elites exempt (spawned above).
        val mercy = input.playerHp < 30 || input.deathsOnMap >= 2
        val fullTranche = tranche
        if (mercy) tranche = maxOf(1, tranche * DirectorFairness.MERCY_PERMILLE / 1000)
        if (tranche < cheapest) {
            events += ZoneEvent.WaveDeferred(input.tic, zone.id, "mercy-below-cheapest")
            return
        }
        val anchors = zone.anchors.filter { it.usable }.map { it.anchor }
        val director = PrototypeDirector(
            hellEscalates = config.hellEscalates, dominantAmmo = config.dominantAmmo,
        )
        val waveSeed = config.seed xor
            (zone.id.hashCode().toLong() shl 32) xor
            (waveIndex[zone.id] ?: 0).toLong()
        var decisions = director.plan(
            waveSeed, DirectorBudget(tranche), config.chapterIndex, config.roster, anchors,
        )
        if (mercy) decisions = decisions.map { it.copy(eliteGraft = null) }
        // Concurrency headroom trims the wave tail; unspawned decisions
        // cost nothing (spent is recomputed from what actually spawns).
        val headroom = minOf(
            zone.maxConcurrent - alive,
            config.globalMaxConcurrent - input.liveDirectorMonsters - liveBoostThisInput,
        )
        if (decisions.size > headroom) decisions = decisions.take(headroom)
        if (decisions.isEmpty()) {
            events += ZoneEvent.WaveDeferred(input.tic, zone.id, "empty-plan")
            return
        }
        val spent = decisions.sumOf { decisionCost(it) }
        check(spent <= tranche) { "director overspent tranche: $spent > $tranche" }
        // Mercy forgives half the discount (burned, ledgered as spent)
        // instead of merely deferring the full wave to a healed player.
        val burn = if (mercy) minOf(left - spent, (fullTranche - tranche) / 2) else 0
        remaining[zone.id] = left - spent - burn
        spentTotal += spent + burn
        liveBoostThisInput += decisions.size
        aliveInZone[zone.id] = alive + decisions.size
        val idx = waveIndex[zone.id] ?: 0
        waveIndex[zone.id] = idx + 1
        nextWaveReadyTic[zone.id] = input.tic + zone.cooldownTics
        pendingWave -= zone.id
        events += ZoneEvent.WaveSpawned(
            tic = input.tic, zoneId = zone.id, waveIndex = idx,
            decisions = decisions.map {
                it.copy(trigger = when (zone.activation) {
                    ZoneActivation.AREA_ENTERED -> DirectorTrigger.AREA_ENTERED
                    ZoneActivation.KEY_ACQUIRED -> DirectorTrigger.KEY_ACQUIRED
                    ZoneActivation.KILL_FRACTION -> DirectorTrigger.KILL_FRACTION
                    ZoneActivation.TIMED -> DirectorTrigger.AREA_ENTERED
                })
            },
            spent = spent, remaining = remaining[zone.id] ?: 0, mercyApplied = mercy,
        )
    }

    /** Actual ledger cost of a spawned decision, mirroring
     *  PrototypeDirector's surcharge (cost*3/4, lane B6). */
    private fun decisionCost(decision: DirectorDecision): Int {
        val base = rosterById[decision.thing]?.directorCost ?: 0
        return base + if (decision.eliteGraft != null) base * 3 / 4 else 0
    }

    private fun eraLegal(def: ThingDefinition): Boolean =
        def.directorFromChapter <= config.chapterIndex ||
            (config.hellEscalates && def.directorFromChapter == 10 && config.chapterIndex >= 8)

    private fun cheapestEligibleCost(): Int? = config.roster
        // Same pool predicate as PrototypeDirector.plan: a Sovereign-
        // only roster is no-eligible-roster, not an empty-plan loop.
        .filter {
            directorWaveEligible(it, config.chapterIndex, config.hellEscalates)
        }
        .minOfOrNull { it.directorCost }

    private fun allocate(): Map<String, Int> {
        if (zones.isEmpty() || config.totalBudget.points <= 0) {
            return zones.associate { it.id to 0 }
        }
        val totalWeight = zones.sumOf { maxOf(0, it.weightPermille) }
        if (totalWeight <= 0) return zones.associate { it.id to 0 }
        val total = config.totalBudget.points
        val base = zones.associate {
            it.id to (total.toLong() * maxOf(0, it.weightPermille) / totalWeight).toInt()
        }.toMutableMap()
        var leftover = total - base.values.sum()
        // Largest fractional remainder first; id order breaks ties.
        val order = zones.sortedWith(
            compareByDescending<DormantZone> {
                (total.toLong() * maxOf(0, it.weightPermille)) % totalWeight
            }.thenBy { it.id }
        )
        var i = 0
        while (leftover > 0 && order.isNotEmpty()) {
            val id = order[i % order.size].id
            base[id] = (base[id] ?: 0) + 1
            leftover--; i++
        }
        // Dust fold: a zone allocated less than MIN_ZONE_ALLOCATION can
        // field at most one fodder and then clears; fold it into the
        // largest zone so the budget lands as real waves.
        val largest = base.maxByOrNull { it.value }?.key
        if (largest != null) {
            for (z in zones) {
                val alloc = base[z.id] ?: 0
                if (z.id != largest && alloc in 1 until DirectorFairness.MIN_ZONE_ALLOCATION) {
                    base[largest] = (base[largest] ?: 0) + alloc
                    base[z.id] = 0
                }
            }
        }
        return base
    }

    private fun validate(): List<String> {
        val errors = mutableListOf<String>()
        val idPattern = Regex("[A-Za-z0-9_-]+")
        if (config.totalBudget.points < 0) errors += "negative-budget"
        if (config.globalMaxConcurrent < 1) errors += "global-max-concurrent<1"
        // Fairness caps are hard: an overlay asking for more fails
        // closed instead of silently stacking the map.
        if (config.globalMaxConcurrent > DirectorFairness.GLOBAL_MAX_CONCURRENT) {
            errors += "global-max-concurrent>fairness-cap"
        }
        val elitesPerZone = elites.groupingBy { it.zoneId }.eachCount()
        for ((zoneId, count) in elitesPerZone) {
            if (count > 1) errors += "named-elites-per-zone>1:$zoneId"
        }
        if (zones.map { it.id }.distinct().size != zones.size) errors += "duplicate-zone-id"
        if (elites.map { it.id }.distinct().size != elites.size) errors += "duplicate-elite-id"
        for (z in zones) {
            if (!idPattern.matches(z.id)) errors += "bad-zone-id:${z.id}"
            if (z.weightPermille <= 0) errors += "zone-weight<=0:${z.id}"
            if (z.waveFractionPermille !in 1..1000) errors += "zone-wave-fraction:${z.id}"
            if (z.maxConcurrent < 1) errors += "zone-max-concurrent<1:${z.id}"
            if (z.maxConcurrent > DirectorFairness.GLOBAL_MAX_CONCURRENT) {
                errors += "zone-max-concurrent>fairness-cap:${z.id}"
            }
            if (z.anchors.none { it.usable }) errors += "zone-no-usable-anchor:${z.id}"
            if (z.activation == ZoneActivation.AREA_ENTERED && z.sectorTags.isEmpty()) {
                errors += "zone-area-no-tags:${z.id}"
            }
            if (z.activation == ZoneActivation.KILL_FRACTION &&
                z.killFractionPermille !in 1..1000
            ) errors += "zone-kill-fraction:${z.id}"
        }
        val zoneIds = zones.map { it.id }.toSet()
        for (e in elites) {
            if (!idPattern.matches(e.id)) errors += "bad-elite-id:${e.id}"
            if (e.zoneId !in zoneIds) errors += "elite-unknown-zone:${e.id}"
            if (e.graft !in ELITE_GRAFTS) errors += "elite-bad-graft:${e.id}"
            if (!e.anchor.usable) errors += "elite-anchor-unusable:${e.id}"
            val base = rosterById[e.baseThing]
            if (base == null) {
                errors += "elite-base-not-in-roster:${e.id}"
            } else {
                if (!base.monster || !base.killable) errors += "elite-base-not-killable-monster:${e.id}"
                val eraOk = eraLegal(base) ||
                    (e.eraBreakOneTier && base.directorFromChapter <= config.chapterIndex + 1)
                if (!eraOk) errors += "elite-era-illegal:${e.id}"
            }
        }
        return errors.sorted()
    }

    companion object {
        /** Replay a recorded stream from scratch; must equal incremental. */
        fun replay(
            config: ZoneDirectorConfig, inputs: List<ZoneInput>,
        ): Pair<DormantZoneDirector, List<ZoneEvent>> {
            val director = DormantZoneDirector(config)
            val events = inputs.flatMap { director.onInput(it) }
            return director to events
        }

        /** Canonical recorded-input encoding for demo/save headers.
         *  Format: dz<version>;<seed>;<tic,KIND,zoneId,value,hp,deaths,live>|...
         *  Zone ids are restricted to [A-Za-z0-9_-] by validation. */
        fun encodeInputs(config: ZoneDirectorConfig, inputs: List<ZoneInput>): String =
            buildString {
                append("dz").append(config.directorVersion).append(';').append(config.seed).append(';')
                inputs.joinTo(this, "|") {
                    "${it.tic},${it.kind.name},${it.zoneId},${it.value}," +
                        "${it.playerHp},${it.deathsOnMap},${it.liveDirectorMonsters}"
                }
            }

        /** Decode; refuses a director-version mismatch instead of silently
         *  diverging (doc 06 section 1.1). Returns seed to inputs. */
        fun decodeInputs(encoded: String, expectedVersion: Int): Pair<Long, List<ZoneInput>> {
            val parts = encoded.split(";", limit = 3)
            require(parts.size == 3 && parts[0] == "dz$expectedVersion") {
                "director version mismatch: ${parts.firstOrNull()} != dz$expectedVersion"
            }
            val seed = parts[1].toLong()
            if (parts[2].isEmpty()) return seed to emptyList()
            val inputs = parts[2].split("|").map { row ->
                val f = row.split(",")
                require(f.size == 7) { "bad recorded input row: $row" }
                ZoneInput(
                    tic = f[0].toLong(), kind = ZoneInput.Kind.valueOf(f[1]),
                    zoneId = f[2], value = f[3].toInt(), playerHp = f[4].toInt(),
                    deathsOnMap = f[5].toInt(), liveDirectorMonsters = f[6].toInt(),
                )
            }
            return seed to inputs
        }
    }
}
