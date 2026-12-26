// Lane03 ArenaPad wiring, UltraDooM Round2 (design-level; parent integrates).
// Base: PR #11 31b1fb9, suite 263, FULL 10823, corpus 0/8, anchor 5eefbb22.
// Clean-room: no WAD/payload/community-map extraction in this file; the
// permission gate is fail-closed and the Dwango5 pad def ships with
// txtSha256 = null, so every bake denies until the verbatim author txt is
// captured + hashed bake-side. No BYO. No ID24-reserved linedef special;
// transit is engine connective state, pad geometry is ours (64x64 + rim),
// never inside the community map. Greenish-blue only, never red; reserved
// exclusively for community secrets. SOVEREIGN_EXTENDED only; VANILLA_STRICT
// and Classic are inert (playsim hash unchanged).
//
// Round2 changes vs the integrated Round1 prototype:
//  - duplicate PadProfile/PadMode deleted; real EngineProfile/CampaignMode
//    (core/Profiles.kt) are the gate inputs, mirroring Simulator.sovereignActive.
//  - thing numbers 3110/3111/3112 verified free at 31b1fb9 (Sovereign range
//    3100..3199 per Mbf21.kt; 3101-3108 genealogy demons, 3109 record pickup
//    per Sovereign.kt) + registerArenaPadThings() inert definitions.
//    Do NOT widen Simulator's `thing.type in 3101..3109` sovereignStatePresent
//    check to cover pads: a pad-only map must not wake sovereignTick.
//  - Director seam concretized as planArenaWaves() (pure, deterministic);
//    exit seam concretized as chooseExitSector() over an abstract sector
//    graph (host builds the graph bake-side from the baked map; no payload
//    here). Spawn placement (DM spawns + item alcoves, no in-sight, drops =
//    nothing) stays host-side; the planner emits counts only.
//  - permissionGate hardened (plaque completeness + sha256 format) and
//    bakeGate() added for the pack bake to call fail-closed.
//  - Dwango5 first pad as data (DWANGO5_PAD); co-op hold; save codec
//    (versioned + CRC32, fail-closed decode, never resurrects an inert pad).
//  - retreat also from RELIEF; OP_ENDED forfeits a DEAD_CORPSE trial.
package dev.sovereign.nodesengine.core

import java.util.zip.CRC32
import kotlin.math.abs

enum class PadPermission { UNKNOWN, PERSONAL_ONLY, DISTRIBUTE_UNMODIFIED_WITH_TXT, REUSE_WITH_CREDIT, CC_BY_NC_ND }
enum class BuildKind { PERSONAL, DISTRIBUTABLE }
enum class PadState { INERT, UNDISCOVERED, WHISPER, SIGIL, TRANSIT_IN, ARENA, RELIEF,
                      EXIT_FLARED, TRANSIT_OUT, COMPLETED, RETREATED, DEAD_CORPSE }
enum class PadEvent { SECRET_ENTERED, PAD_SEEN, STEP_ENTRY, ARRIVED_ARENA, WAVE_CLEARED,
                      RELIEF_DONE, STEP_EXIT, STEP_RETREAT, ARRIVED_HOST, PLAYER_DIED,
                      REENTER_PAD, OP_ENDED }

data class Plaque(val mapName: String, val author: String, val year: Int, val sourceWad: String,
                  val honourLine: String, val txtSha256: String?) // verbatim txt in pack, readable in-game
data class PadDef(val padId: String, val hostMap: String, val arenaMap: String, val plaque: Plaque,
                  val permission: PadPermission, val eraPool: List<String>,
                  val aliveCap: Int = 12, val hitscanCap: Int = 4,
                  val namedEliteAllowed: Boolean = false) // era-band: never

object PadThings { const val ENTRY = 3110; const val EXIT = 3111; const val PLAQUE = 3112
                  const val FOOTPRINT = 64; const val FRAMES = 4 // PLAYPAL green->blue, no custom palette
                  const val COOP_HOLD_TICS = 350; const val COOP_BUDGET_X = 1.6 }

/** Host gate: mirrors Simulator.sovereignActive (SOVEREIGN_EXTENDED only)
 *  plus Classic inertness. POWER_FANTASY keeps the pad (assumed — director
 *  is off there, waves use the fixed plan; Glenn call, see lane REPORT). */
fun arenaPadActive(profile: EngineProfile, mode: CampaignMode): Boolean =
    profile == EngineProfile.SOVEREIGN_EXTENDED && mode != CampaignMode.CLASSIC

/** Inert registry definitions for the pad things: never director-spawned
 *  (directorCost 0), not monsters, not pickups, not solid. Registration
 *  throws on duplicate editor number (Registry.require) — fail-closed if
 *  3110-3112 are ever taken by other content. Host registers only when
 *  [arenaPadActive]; in VANILLA_STRICT the numbers stay unregistered and
 *  any such thing in a map is inert unknown content. */
fun registerArenaPadThings(registries: EngineRegistries) {
    fun padThing(editor: Int, name: String) = ThingDefinition(
        ThingId(editor), name, hitPoints = 1, speed = 0, radius = 32,
        roles = emptySet(), directorCost = 0, monster = false, solid = false,
        pickupKind = PickupKind.NONE,
    )
    registries.things.register(padThing(PadThings.ENTRY, "ArenaPad entry (green-blue)"))
    registries.things.register(padThing(PadThings.EXIT, "ArenaPad exit (green-blue)"))
    registries.things.register(padThing(PadThings.PLAQUE, "ArenaPad plaque"))
}

private val SHA256_RE = Regex("^[0-9a-f]{64}$")

/** Fail-closed. Extraction = modification/reuse; only REUSE_WITH_CREDIT
 *  passes distributable extraction. Personal bake still needs the verbatim
 *  txt hashed + a complete plaque. Never strip credit, never sell. */
fun permissionGate(pad: PadDef, build: BuildKind, extractsMap: Boolean = true): Pair<Boolean, String> {
    val p = pad.plaque
    if (p.mapName.isBlank() || p.author.isBlank() || p.sourceWad.isBlank() ||
        p.honourLine.isBlank() || p.year <= 0)
        return false to "plaque incomplete"
    // Unchosen arena map (data placeholder) can never bake, even with a
    // hashed txt: arena selection is a design call, not a bake-time
    // default. (GothicDM arena was chosen in R5; this branch stays as the
    // fail-closed guard for any future TBD pad.)
    if (pad.arenaMap.endsWith("_TBD") || p.mapName.contains("TBD"))
        return false to "arena map unchosen (TBD)"
    if (p.txtSha256 == null || !SHA256_RE.matches(p.txtSha256))
        return false to "verbatim author txt missing/unhashed"
    if (build == BuildKind.PERSONAL) return true to "personal build; plaque+txt preserved, never shared"
    return when (pad.permission) {
        PadPermission.UNKNOWN, PadPermission.PERSONAL_ONLY ->
            false to "no reuse permission — personal only"
        PadPermission.DISTRIBUTE_UNMODIFIED_WITH_TXT ->
            if (extractsMap) false to "unmodified-distribution does not cover map extraction"
            else true to "distribute whole, unmodified, with txt"
        PadPermission.CC_BY_NC_ND ->
            if (extractsMap) false to "CC BY-NC-ND bars modified/extracted distribution"
            else true to "whole/unmodified, non-commercial, with credit"
        PadPermission.REUSE_WITH_CREDIT -> true to "reuse-with-credit; plaque+txt ship"
    }
}

/** Bake-side fail-closed check: denial reasons, empty = bake may proceed.
 *  No pads declared = no denials (pad-free packs unaffected). The pack bake
 *  (scripts/bake-pack.sh) must call this for every pad in the pack manifest
 *  and abort on any denial; until that hook lands, no pad may be baked. */
fun bakeGate(pads: List<PadDef>, build: BuildKind): List<String> =
    pads.mapNotNull { pad ->
        val (ok, why) = permissionGate(pad, build, extractsMap = true)
        if (ok) null else "${pad.padId}: $why"
    }

/** Dwango5 MAP01 — first real pad, design-level data only.
 *  Host: Doom II MAP01 Entryway secret (Op9 band's only pad; Ops10-14 none).
 *  Arena: Dwango5 MAP01 (1995, Various/DWANGO team, Top-100). Era pool
 *  MAP01-02 band — no chaingunner/revenant, no named elite, alive cap 12,
 *  hitscan cap 4, reward sustain+shells at exit (host-side, post-toll;
 *  never key/weapon-debut/campaign-critical). Music bed is the host's
 *  existing deck choice; no borrowed-track claim. Permission: no permission
 *  section in the author txt -> PERSONAL_ONLY; distributable denied.
 *  txtSha256 = null on purpose: the gate fails even the personal bake until
 *  the verbatim txt is captured + hashed from the release zip at bake time. */
val DWANGO5_PAD = PadDef(
    padId = "dwango5-map01",
    hostMap = "MAP01",
    arenaMap = "DWANGO5_MAP01",
    plaque = Plaque(
        mapName = "Dwango5 MAP01",
        author = "Various / DWANGO team",
        year = 1995,
        sourceWad = "DWANGO5.WAD",
        honourLine = "Top-100 WAD — community secret, not id Software",
        txtSha256 = null,
    ),
    permission = PadPermission.PERSONAL_ONLY,
    eraPool = listOf("zombieman", "shotgunner", "imp", "demon", "spectre"),
    aliveCap = 12,
    hitscanCap = 4,
    namedEliteAllowed = false,
)

/** GothicDM arena — second pad, next beyond Dwango5 (Plutonia band,
 *  Ops15-19 section 6; one community pad per era band). Data only: no
 *  community WAD payload, geometry, or txt in this repo; nothing extracted.
 *  Host [R4 decision, default]: Plutonia MAP24 (supersedes the R3 MAP22
 *  Impossible Mission proposal; Glenn may still override); pad geometry is
 *  ours, in an annex off an existing secret, host lump unedited. The host
 *  decision alone does not arm the pad: see the txt gate below.
 *  Arena [R5 decision, default; Glenn may override]: GothicDM MAP05
 *  "Father, For I Have Sinned" by Anthony Czerwonka (Adelusion)
 *  (1997, Top-100). Chosen on aggregate stats only (no payload read):
 *  11 deathmatch starts — most of any named, single-author,
 *  non-special-slot GothicDM map sampled — and 858 vertices, so the
 *  alive-14 wave cap has the most no-in-sight spawn anchors to draw
 *  on; MAP05 carries no vanilla slot semantics (unlike MAP07 666/667,
 *  MAP15 secret-exit, MAP30/31/32 boss/secret slots). Runners-up:
 *  MAP01 "Yesterday's Void" (Adelusion opener, 10 starts, 670 v) and
 *  MAP15 "Of Ashes and Wormwood" (Dixon, 9 starts, 1,401 v, built-in
 *  demo map, but secret-exit slot). The gate above still denies every
 *  bake: txtSha256 stays null until lane03 captures + hashes the
 *  verbatim author txt bake-side. Permission: diffuse 1997
 *  team authorship, no reuse permission on record -> PERSONAL_ONLY;
 *  distributable extraction denied even after txt hashing. Plaque is
 *  preserved verbatim in the pack and readable in-game; never strip
 *  credit, never sell. Era pool is the Plutonia band pool priced in
 *  ERA_COSTS (chaingunner/revenant era-legal here, unlike Dwango5);
 *  Hell Escalates trio excluded until director pricing lands (assumed).
 *  Caps alive 14 / hitscan 4 carried over from the R3 MAP22/Op18 pricing
 *  unchanged for the MAP24 host (assumed, retune is a Glenn call);
 *  no named elite (era-band pad rule);
 *  reward sustain + era heavy-ammo at exit, host-side post-toll, never
 *  key/weapon-debut/campaign-critical. Clean-room, no BYO: personal bake
 *  only, straight from the baked pack, no import/picker path. */
val GOTHICDM_PAD = PadDef(
    padId = "gothicdm-arena",
    hostMap = "PLUTONIA_MAP24",
    arenaMap = "GOTHICDM_MAP05",
    plaque = Plaque(
        mapName = "GothicDM MAP05: Father, For I Have Sinned",
        author = "Anthony Czerwonka (Adelusion) / GothicDM team",
        year = 1997,
        sourceWad = "GOTHICDM.WAD",
        honourLine = "Top-100 WAD — community secret, not id Software",
        txtSha256 = null,
    ),
    permission = PadPermission.PERSONAL_ONLY,
    eraPool = listOf("zombieman", "shotgunner", "imp", "demon", "spectre",
                     "chaingunner", "revenant"),
    aliveCap = 14,
    hitscanCap = 4,
    namedEliteAllowed = false,
)

/** Brit11 MAP01 — third pad, next beyond GothicDM (TNT band: campaign
 *  order ... Plutonia -> TNT -> Legacy of Rust; one community pad per era
 *  band). Chosen over Greenwar (larger, diffuse mapset) as the documented
 *  top pick: Brit11 (British WADpack Season 11, 1997, British Doom
 *  League) is a small vanilla Doom II DM set — five DM maps plus an
 *  author room (MAP06, never an arena) — and MAP01 "Erazer: Seek &
 *  Destroy" by Danny Lancashire (DemonSlayer) gives a precise plaque.
 *  Data only: no community WAD payload, geometry, or txt in this repo;
 *  nothing extracted, no BYO/import path.
 *  Host [default chosen, Glenn may move]: TNT MAP11 Storage Facility
 *  secret annex (2 official secrets; mid-early TNT, no Master-Level
 *  branch host — TNT branches sit on MAP20/MAP27 — and no secret exit;
 *  pad geometry is ours, in an annex off an existing secret, host lump
 *  unedited). Permission: no reuse permission on record and the author
 *  txt is unread in-lane -> PERSONAL_ONLY; distributable extraction
 *  denied even after txt hashing. txtSha256 = null on purpose: the gate
 *  fails even the personal bake until the verbatim txt is captured +
 *  hashed from the release zip at bake time and preserved verbatim in
 *  the pack, readable in-game; never strip credit, never sell.
 *  Era pool is the TNT band pool priced in ERA_COSTS (chaingunner/
 *  revenant era-legal, as on GothicDM); Hell Escalates trio excluded
 *  until director pricing lands (assumed). Alive cap 12 (small duel
 *  arena; no-in-sight spawn anchors are the constraint, tuning assumed),
 *  hitscan cap 4; no named elite (era-band pad rule); reward sustain +
 *  era heavy-ammo at exit, host-side post-toll, never key/weapon-debut/
 *  campaign-critical. Music bed is the host's existing deck choice; no
 *  borrowed-track claim. */
val BRIT11_PAD = PadDef(
    padId = "brit11-map01",
    hostMap = "TNT_MAP11",
    arenaMap = "BRIT11_MAP01",
    plaque = Plaque(
        mapName = "Brit11 MAP01: Erazer: Seek & Destroy",
        author = "Danny Lancashire (DemonSlayer) / British Doom League",
        year = 1997,
        sourceWad = "BRIT11.WAD",
        honourLine = "British Doom League classic — community secret, not id Software",
        txtSha256 = null,
    ),
    permission = PadPermission.PERSONAL_ONLY,
    eraPool = listOf("zombieman", "shotgunner", "imp", "demon", "spectre",
                     "chaingunner", "revenant"),
    aliveCap = 12,
    hitscanCap = 4,
    namedEliteAllowed = false,
)

/** Greenwar II MAP09 "Ascensio" — fourth pad, next beyond Brit11
 *  (Legacy of Rust band, Ops25-27; one community pad per era band;
 *  campaign order ... TNT -> Legacy of Rust). Chosen over UDMX as the
 *  best-documented Legacy candidate: Greenwar II (2009, Team Hellbent,
 *  36 DM maps) is documented Boom-compatible, and MAP09's layout AND
 *  detailing are both Jason Root (Hellbent) — a single named author
 *  for the plaque and any future permission ask (the community doc
 *  lists Hellbent among living/active, askable authors), where UDMX
 *  MAP01 is co-authored and its port requirement is still flagged
 *  verify-in-txt. Data only: no community WAD payload, geometry, or
 *  txt in this repo; nothing extracted, no BYO/import path.
 *  Host [default chosen, Glenn may move]: Legacy of Rust MAP05
 *  Creeping Hate secret annex (4 documented secrets; no secret exit —
 *  those sit on MAP02/MAP10 — not a secret map MAP15/MAP16, and not
 *  MAP06, whose calamity-blade debut must never sit behind/near a
 *  pad; pad geometry is ours, in an annex off an existing secret,
 *  host lump unedited). Permission: author txt unread in-lane, no
 *  reuse permission on record -> PERSONAL_ONLY; distributable
 *  extraction denied even after txt hashing, and a future ask to the
 *  author is Glenn's call, not assumed granted. txtSha256 = null on
 *  purpose: the gate fails even the personal bake until the verbatim
 *  txt is captured + hashed from the release zip at bake time and
 *  preserved verbatim in the pack, readable in-game; never strip
 *  credit, never sell. Source filename unverified in-lane, so
 *  sourceWad names the WAD, not an invented .WAD filename — bake
 *  verifies the exact filename alongside the txt hash.
 *  Era pool is the late-band pool priced in ERA_COSTS (chaingunner/
 *  revenant era-legal, as on GothicDM/Brit11); Legacy's own new
 *  monsters are excluded until director pricing lands (assumed).
 *  Alive cap 14 (late-band arrival power, as GothicDM), hitscan
 *  cap 4; no named elite (era-band pad rule — Master-Trials pads
 *  only); reward sustain + era heavy-ammo at exit, host-side
 *  post-toll, never key/weapon-debut/campaign-critical. Music bed
 *  is the host's existing deck choice; no borrowed-track claim
 *  (MAP09's authored track is not extracted or claimed). */
val GREENWAR2_PAD = PadDef(
    padId = "greenwar2-map09",
    hostMap = "LEGACY_MAP05",
    arenaMap = "GREENWAR2_MAP09",
    plaque = Plaque(
        mapName = "Greenwar II MAP09: Ascensio",
        author = "Jason Root (Hellbent) / Team Hellbent",
        year = 2009,
        sourceWad = "Greenwar II",
        honourLine = "Team Hellbent DM classic — community secret, not id Software",
        txtSha256 = null,
    ),
    permission = PadPermission.PERSONAL_ONLY,
    eraPool = listOf("zombieman", "shotgunner", "imp", "demon", "spectre",
                     "chaingunner", "revenant"),
    aliveCap = 14,
    hitscanCap = 4,
    namedEliteAllowed = false,
)

/** Every community pad declared as data, in campaign order. Bake manifest
 *  must declare a subset of this catalogue; bakeGate() over the declared
 *  pads is fail-closed (all four deny today: txt unhashed — neither the
 *  R4 MAP24 host decision nor the R5 MAP05 arena decision opens the gate;
 *  GothicDM MAP05 + lane03 captured txt = personal pass by design,
 *  distributable still denied PERSONAL_ONLY). Duplicate padIds are a data bug. */
val ALL_ARENA_PADS: List<PadDef> =
    listOf(DWANGO5_PAD, GOTHICDM_PAD, BRIT11_PAD, GREENWAR2_PAD)
    .also { pads -> require(pads.distinctBy { it.padId }.size == pads.size) {
        "duplicate arena padId in catalogue" } }

/** Catalogue lookup for save/manifest restore; unknown id = null
 *  (fail-closed: host must not invent a pad for an unrecognised id). */
fun arenaPadById(padId: String): PadDef? =
    ALL_ARENA_PADS.firstOrNull { it.padId == padId }

// ---- Wave planner (Director seam) ------------------------------------------
// Costs echo DirectorZonesTest scale (Imp 25 / Demon 40); tuning numbers are
// placeholders (assumed, Glenn call). Deterministic: seed = run + pad, so
// demos/saves replay exactly. Arrival power is DirectorMath.powerScore of
// the post-toll carryover (pistol start ~55), priced at pad entry like seam
// transit. Relief before the final pulse is structural in ArenaTrial.
private data class EraCost(val cost: Int, val hitscan: Boolean)
private val ERA_COSTS = mapOf(
    "zombieman" to EraCost(10, true), "shotgunner" to EraCost(15, true),
    "imp" to EraCost(25, false), "demon" to EraCost(40, false),
    "spectre" to EraCost(40, false), "chaingunner" to EraCost(35, true),
    "revenant" to EraCost(60, false),
)
private const val PISTOL_POWER = 55

data class WavePlan(val waves: List<List<String>>) {
    val waveCount: Int get() = waves.size
}

fun planArenaWaves(pad: PadDef, arrivalPower: Int, runSeed: Long, coop: Boolean = false): WavePlan {
    require(!pad.namedEliteAllowed) { "named elite forbidden on era-band pad" }
    require(pad.eraPool.isNotEmpty()) { "empty era pool" }
    require(pad.eraPool.all { it in ERA_COSTS }) { "unknown era-pool monsters: ${pad.eraPool}" }
    require(pad.aliveCap > 0 && pad.hitscanCap >= 0) { "bad caps" }
    // Pistol arrival = honour-guard minimum (2 waves); scales with power, cap 5.
    val waveCount = maxOf(2, minOf(5, 2 + maxOf(0, arrivalPower - PISTOL_POWER) / 60))
    val pointsPerWave = ((60 + maxOf(0, arrivalPower) / 2) *
        (if (coop) PadThings.COOP_BUDGET_X else 1.0)).toInt()
    val crc = CRC32().apply { update(pad.padId.toByteArray(Charsets.UTF_8)) }
    var rngState = ((runSeed xor crc.value) and 0x7FFFFFFF).let { if (it == 0L) 1L else it }
    fun nextRand(): Long {
        rngState = (rngState * 1103515245 + 12345) and 0x7FFFFFFF
        return rngState
    }
    val waves = List(waveCount) {
        val wave = mutableListOf<String>()
        var hitscan = 0
        var points = pointsPerWave
        while (points > 0 && wave.size < pad.aliveCap) {
            val affordable = pad.eraPool.filter { m ->
                val c = ERA_COSTS.getValue(m)
                c.cost <= points && !(c.hitscan && hitscan >= pad.hitscanCap)
            }
            if (affordable.isEmpty()) break
            val pick = affordable[(nextRand() % affordable.size).toInt()]
            wave += pick
            points -= ERA_COSTS.getValue(pick).cost
            if (ERA_COSTS.getValue(pick).hitscan) hitscan++
        }
        wave.toList()
    }
    return WavePlan(waves)
}

// ---- Exit-point selection (abstract sector graph; no payload) -------------
data class SectorNode(
    val sectorId: Int,
    val damaging: Boolean = false,
    val keyDependent: Boolean = false, // reachable only via a key/switch dep
    val losToEntry: Boolean = false,
    val floorDelta: Int = 0,           // |floor - entry floor|, map units
    val centrality: Int = 0,           // lower = more peripheral
)

/** Authored exit wins if present + reachable + legal (switch inerted by
 *  overlay, lump unedited). Else BFS-farthest reachable point; ties:
 *  centrality-low, LOS-false, |floorDelta|-low. Damaging/key-dependent
 *  sectors excluded. Null = no legal exit (validator failure; pad must not
 *  ship). Host builds the graph bake-side; corpse-reachability is the same
 *  BFS from the arena entry and must be validated there. */
fun chooseExitSector(
    entry: Int,
    nodes: Map<Int, SectorNode>,
    edges: Map<Int, List<Int>>,
    authoredExit: Int? = null,
): Int? {
    val dist = mutableMapOf(entry to 0)
    val queue = ArrayDeque(listOf(entry))
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        for (nxt in edges[cur].orEmpty()) {
            if (nxt !in dist && nxt in nodes) {
                dist[nxt] = dist.getValue(cur) + 1
                queue.addLast(nxt)
            }
        }
    }
    fun legal(sid: Int) = sid in dist && !nodes.getValue(sid).damaging &&
        !nodes.getValue(sid).keyDependent
    if (authoredExit != null && legal(authoredExit)) return authoredExit
    val candidates = dist.keys.filter { it != entry && legal(it) }
    return candidates.maxWithOrNull(
        compareBy<Int> { dist.getValue(it) }
            .thenBy { -nodes.getValue(it).centrality }
            .thenBy { if (nodes.getValue(it).losToEntry) 0 else 1 }
            .thenBy { -abs(nodes.getValue(it).floorDelta) }
    )
}

// ---- Co-op pad hold ---------------------------------------------------------
/** Pad holds transit until every player stands on it or 350 tics pass.
 *  Co-op budget x1.6 is applied in planArenaWaves; corpse is per-player
 *  (one ArenaTrial per player). DM unlock after discovery: spec only. */
class CoopPadHold(playerIds: Set<Int>) {
    private val players = playerIds.toSet()
    private val arrived = mutableSetOf<Int>()
    var ticsWaited = 0
        private set

    fun arrive(playerId: Int) { if (playerId in players) arrived += playerId }

    /** Advance one tic; true when transit may fire. */
    fun tick(): Boolean {
        if (arrived.containsAll(players)) return true
        ticsWaited++
        return ticsWaited >= PadThings.COOP_HOLD_TICS
    }
}

// ---- State machine ----------------------------------------------------------
class ArenaTrial(val pad: PadDef, profile: EngineProfile, mode: CampaignMode) {
    var state: PadState = if (arenaPadActive(profile, mode)) PadState.UNDISCOVERED
        else PadState.INERT // Classic/strict: pad absent, playsim hash unchanged
        private set
    var discovered = false; private set   // automap green-blue diamond only after secret entered
    var scar = false; private set         // permanent brighter core after completion
    var trophy = false; private set       // once per author
    var rewardPaid = false; private set   // sustain + heavy-ammo top-up, post-toll; never key/weapon debut
    var corpseInArena = false; private set
    var segmentTimerDormant = false; private set
    var waveSeed: Long? = null; private set
    val secretDenominatorDelta = 0        // community tick separate; never inflates authored counts
    val exitPadLit get() = state == PadState.EXIT_FLARED // dormant-dim until final wave breaks
    private var pendingComplete = false
    private var waveIdx = 0; private var waveCount = 0

    fun fire(ev: PadEvent, planWaves: () -> Int = { 0 }, seed: Long? = null): PadState {
        if (state == PadState.INERT) return state
        state = when (state to ev) {
            PadState.UNDISCOVERED to PadEvent.SECRET_ENTERED -> { discovered = true; PadState.WHISPER }
            PadState.WHISPER to PadEvent.PAD_SEEN -> PadState.SIGIL
            PadState.SIGIL to PadEvent.STEP_ENTRY,
            PadState.COMPLETED to PadEvent.STEP_ENTRY,
            PadState.RETREATED to PadEvent.STEP_ENTRY -> beginTrial(planWaves, seed)
            PadState.DEAD_CORPSE to PadEvent.REENTER_PAD ->
                { segmentTimerDormant = false; beginTrial(planWaves, seed) }
            PadState.TRANSIT_IN to PadEvent.ARRIVED_ARENA -> PadState.ARENA
            PadState.ARENA to PadEvent.WAVE_CLEARED ->
                if (waveIdx >= waveCount - 1) PadState.EXIT_FLARED
                else if (waveIdx == waveCount - 2) PadState.RELIEF
                else { waveIdx++; PadState.ARENA }
            PadState.RELIEF to PadEvent.RELIEF_DONE -> { waveIdx++; PadState.ARENA }
            // Retreat always available pre-flare; no reward, no punishment,
            // waves reset on re-entry.
            PadState.ARENA to PadEvent.STEP_RETREAT,
            PadState.RELIEF to PadEvent.STEP_RETREAT ->
                { pendingComplete = false; PadState.TRANSIT_OUT }
            PadState.EXIT_FLARED to PadEvent.STEP_EXIT -> { pendingComplete = true; PadState.TRANSIT_OUT }
            PadState.TRANSIT_OUT to PadEvent.ARRIVED_HOST ->
                if (pendingComplete) { if (!rewardPaid) { rewardPaid = true; scar = true; trophy = true }
                                       PadState.COMPLETED } else PadState.RETREATED
            PadState.ARENA to PadEvent.PLAYER_DIED,
            PadState.RELIEF to PadEvent.PLAYER_DIED,
            PadState.EXIT_FLARED to PadEvent.PLAYER_DIED ->
                { corpseInArena = true; segmentTimerDormant = true; PadState.DEAD_CORPSE } // keys never drop
            // Forfeit at Op end (+1 warning is host UI); no reward.
            PadState.DEAD_CORPSE to PadEvent.OP_ENDED ->
                { corpseInArena = false; segmentTimerDormant = false; PadState.RETREATED }
            else -> error("Illegal pad transition: $state + $ev")
        }
        return state
    }

    private fun beginTrial(planWaves: () -> Int, seed: Long?): PadState {
        waveCount = planWaves(); waveIdx = 0
        pendingComplete = false; waveSeed = seed
        return PadState.TRANSIT_IN
    }

    // Save codec: versioned + CRC32 (SeamCheckpointCodec shape). Host stores
    // the string in the SNSV save alongside scar/trophy/discovered; fog/hum
    // stay on cosmetic RNG streams, never in the save or the playsim hash.
    fun encodeSave(): String {
        fun b(v: Boolean) = if (v) "1" else "0"
        val body = listOf(
            "APAD1", pad.padId, state.name, b(discovered), b(scar), b(trophy),
            b(rewardPaid), b(corpseInArena), b(segmentTimerDormant),
            waveIdx.toString(), waveCount.toString(), waveSeed?.toString() ?: "",
        ).joinToString("|")
        val crc = CRC32().apply { update(body.toByteArray(Charsets.UTF_8)) }
        return "$body|${crc.value.toString(16).padStart(8, '0')}"
    }

    companion object {
        /** Fail-closed: corruption/mismatch returns null (host falls back to
         *  a fresh trial; never guesses state). An inert profile/mode never
         *  resurrects a saved pad. */
        fun decodeSave(text: String, pad: PadDef, profile: EngineProfile,
                       mode: CampaignMode): ArenaTrial? {
            val cut = text.lastIndexOf('|')
            if (cut < 0) return null
            val body = text.substring(0, cut)
            val crc = CRC32().apply { update(body.toByteArray(Charsets.UTF_8)) }
            if (crc.value.toString(16).padStart(8, '0') != text.substring(cut + 1)) return null
            val f = body.split("|")
            if (f.size != 12 || f[0] != "APAD1" || f[1] != pad.padId) return null
            val trial = ArenaTrial(pad, profile, mode)
            if (trial.state == PadState.INERT) return trial
            val restored = PadState.values().firstOrNull { it.name == f[2] } ?: return null
            if (restored == PadState.INERT) return null
            trial.state = restored
            trial.discovered = f[3] == "1"; trial.scar = f[4] == "1"
            trial.trophy = f[5] == "1"; trial.rewardPaid = f[6] == "1"
            trial.corpseInArena = f[7] == "1"; trial.segmentTimerDormant = f[8] == "1"
            trial.waveIdx = f[9].toIntOrNull() ?: return null
            trial.waveCount = f[10].toIntOrNull() ?: return null
            trial.waveSeed = if (f[11].isEmpty()) null else f[11].toLongOrNull() ?: return null
            return trial
        }
    }
}
