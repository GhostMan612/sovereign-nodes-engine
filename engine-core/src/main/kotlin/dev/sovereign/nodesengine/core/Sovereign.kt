package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex

/**
 * M10 Sovereign content: genealogy defects as demons, node-data
 * ingestion, genealogy-driven director spending, deterministic
 * Sovereign chapter fixture.
 *
 * Design (Glenn, 13-14 Dec 2026): missing birth -> Graver, missing
 * death -> Obituary Wailer, date contradiction -> Contract Breacher,
 * duplicate person -> Twin Shade, unproven link -> Chainbreaker,
 * missing source -> Hollow Archivist, sealed living node -> Warden
 * (non-hostile, non-killable, routed around: consent as mechanic),
 * still-in-trust parcel -> Trustbound (anchored to its parcel).
 *
 * Ingestion shape is concordance-bundle-shaped JSON (the WO-RV
 * contract shape): identifier kinds are never merged across kinds,
 * provenance tiers are carried, sealed living subjects are counted
 * and never named, URL-bearing bundles are refused, size cap 4 MiB.
 * This engine only ever ingests synthetic/operator-supplied node
 * data; no real family data ships in the repo, and Mantle is not
 * touched (data crosses by hand, per Glenn's standalone route).
 *
 * Every parser is total: malformed input yields a typed
 * [SovereignError], never an exception (fuzz-verified).
 */

enum class GenealogyGap(val editorNumber: Int, val demon: String) {
    MISSING_BIRTH(3101, "Graver"),
    MISSING_DEATH(3102, "Obituary Wailer"),
    DATE_CONTRADICTION(3103, "Contract Breacher"),
    DUPLICATE_PERSON(3104, "Twin Shade"),
    UNPROVEN_LINK(3105, "Chainbreaker"),
    MISSING_SOURCE(3106, "Hollow Archivist"),
    SEALED_LIVING(3107, "Warden"),
    STILL_IN_TRUST(3108, "Trustbound"),
}

/** Provenance tier carried from node data; never upgraded here. */
enum class ProvenanceTier { UNVERIFIED, WEAK, ATTESTED, VERIFIED }

sealed interface SovereignError {
    data class TooLarge(val size: Int, val cap: Int) : SovereignError
    data class Json(val message: String, val position: Int) : SovereignError
    data class Schema(val field: String, val why: String) : SovereignError
    data class Refused(val why: String) : SovereignError
}

sealed interface SovereignResult<out T> {
    data class Ok<T>(val value: T) : SovereignResult<T>
    data class Err(val error: SovereignError) : SovereignResult<Nothing>
}

/** One ingested node. Sealed living nodes never reach this shape:
 *  they are counted in [GenealogyState.sealedCount] and dropped. */
data class GenealogyNode(
    val id: String,
    val gaps: List<GenealogyGap>,
    val tier: ProvenanceTier,
    /** Identifier kind -> values. Kinds are never merged: an
     *  original-allotment number is not a WELSA issue number. */
    val identifiers: Map<String, List<String>>,
)

data class GenealogyState(
    val nodes: List<GenealogyNode>,
    /** Sealed living subjects: counted only, never named. */
    val sealedCount: Int,
    /** Nodes refused (malformed entries), counted. */
    val refusedCount: Int,
) {
    fun gapCounts(): Map<GenealogyGap, Int> {
        val counts = LinkedHashMap<GenealogyGap, Int>()
        for (node in nodes) for (gap in node.gaps) {
            counts[gap] = (counts[gap] ?: 0) + 1
        }
        if (sealedCount > 0) counts[GenealogyGap.SEALED_LIVING] = sealedCount
        return counts
    }

    /** Director budget from genealogy state: each open gap is threat
     *  the director may spend; verified nodes spend less (the record
     *  is settled), unverified spend full. Sealed nodes spend zero:
     *  consent is not a budget. */
    fun directorBudget(): DirectorBudget {
        var points = 0
        for (node in nodes) {
            val perGap = when (node.tier) {
                ProvenanceTier.VERIFIED -> 10
                ProvenanceTier.ATTESTED -> 20
                ProvenanceTier.WEAK -> 35
                ProvenanceTier.UNVERIFIED -> 50
            }
            points += perGap * node.gaps.size
        }
        return DirectorBudget(points)
    }
}

object NodeIngestion {
    const val MAX_BYTES = 4 * 1024 * 1024
    const val MAX_NODES = 10_000
    private val IDENTIFIER_KINDS = setOf(
        "original_allotment", "additional_allotment", "census_allotment",
        "census_annuity", "welsa_issue", "glo_accession",
        "familysearch_id", "ark",
    )
    private val GAP_NAMES = mapOf(
        "missing_birth" to GenealogyGap.MISSING_BIRTH,
        "missing_death" to GenealogyGap.MISSING_DEATH,
        "date_contradiction" to GenealogyGap.DATE_CONTRADICTION,
        "duplicate_person" to GenealogyGap.DUPLICATE_PERSON,
        "unproven_link" to GenealogyGap.UNPROVEN_LINK,
        "missing_source" to GenealogyGap.MISSING_SOURCE,
        "sealed_living" to GenealogyGap.SEALED_LIVING,
        "still_in_trust" to GenealogyGap.STILL_IN_TRUST,
    )

    /**
     * Parse concordance-bundle-shaped node JSON:
     * `{type:"sovereign_nodes/genealogy_state/1", nodes:[{id, gaps:[],
     * tier, sealed?, identifiers:{kind:[values]}}]}`.
     * Refuses URL-bearing bundles wholesale (bundle contract);
     * sealed entries are counted and their ids/names dropped before
     * any other processing; unknown gap/tier/kind entries refuse the
     * node, counted, never fatal.
     */
    fun parse(bytes: ByteArray): SovereignResult<GenealogyState> {
        if (bytes.size > MAX_BYTES) {
            return SovereignResult.Err(SovereignError.TooLarge(bytes.size, MAX_BYTES))
        }
        val text = String(bytes, Charsets.UTF_8)
        if (text.contains("http://") || text.contains("https://")) {
            return SovereignResult.Err(
                SovereignError.Refused("URL-bearing bundle refused (concordance contract)")
            )
        }
        val root = when (val parsed = JsonParser.parse(text)) {
            is Id24Result.Ok -> parsed.value
            is Id24Result.Err -> return SovereignResult.Err(
                when (val e = parsed.error) {
                    is Id24Error.Json -> SovereignError.Json(e.message, e.position)
                    is Id24Error.TooLarge -> SovereignError.TooLarge(e.size, e.cap)
                    else -> SovereignError.Schema("json", e.toString())
                }
            )
        }
        val obj = root as? JsonValue.Obj
            ?: return SovereignResult.Err(SovereignError.Schema("root", "must be an object"))
        val type = (obj.fields["type"] as? JsonValue.Str)?.value
        if (type != "sovereign_nodes/genealogy_state/1") {
            return SovereignResult.Err(
                SovereignError.Schema("type", "expected sovereign_nodes/genealogy_state/1")
            )
        }
        val nodeArr = obj.fields["nodes"] as? JsonValue.Arr
            ?: return SovereignResult.Err(SovereignError.Schema("nodes", "must be an array"))
        if (nodeArr.items.size > MAX_NODES) {
            return SovereignResult.Err(
                SovereignError.TooLarge(nodeArr.items.size, MAX_NODES)
            )
        }
        val nodes = mutableListOf<GenealogyNode>()
        var sealed = 0
        var refused = 0
        for (item in nodeArr.items) {
            val entry = item as? JsonValue.Obj
            if (entry == null) { refused++; continue }
            val isSealed = (entry.fields["sealed"] as? JsonValue.Bool)?.value == true
            val gapNames = (entry.fields["gaps"] as? JsonValue.Arr)?.items
                ?.mapNotNull { (it as? JsonValue.Str)?.value }
            if (isSealed || gapNames?.contains("sealed_living") == true) {
                // Counted only. Id/name never read into state.
                sealed++
                continue
            }
            val id = (entry.fields["id"] as? JsonValue.Str)?.value
            if (id.isNullOrBlank() || gapNames == null) { refused++; continue }
            val gaps = gapNames.map { GAP_NAMES[it] }
            if (gaps.any { it == null }) { refused++; continue }
            val tier = when ((entry.fields["tier"] as? JsonValue.Str)?.value) {
                null, "unverified" -> ProvenanceTier.UNVERIFIED
                "weak" -> ProvenanceTier.WEAK
                "attested" -> ProvenanceTier.ATTESTED
                "verified" -> ProvenanceTier.VERIFIED
                else -> { refused++; continue }
            }
            val identifiers = LinkedHashMap<String, List<String>>()
            var badKind = false
            val idObj = entry.fields["identifiers"] as? JsonValue.Obj
            if (idObj != null) {
                for ((kind, values) in idObj.fields) {
                    if (kind !in IDENTIFIER_KINDS) { badKind = true; break }
                    val list = (values as? JsonValue.Arr)?.items
                        ?.mapNotNull { (it as? JsonValue.Str)?.value }
                    if (list == null) { badKind = true; break }
                    identifiers[kind] = list
                }
            }
            if (badKind) { refused++; continue }
            nodes += GenealogyNode(id, gaps.filterNotNull(), tier, identifiers)
        }
        return SovereignResult.Ok(GenealogyState(nodes, sealed, refused))
    }
}

/**
 * Genealogy -> director: the same budget/anchor/determinism machinery
 * as campaign balance, spent on Sovereign demons. Each gap fields its
 * demon at an anchor; budget caps the wave; sealed Wardens are placed
 * as guardians, never director-spawned combatants, and cost no
 * budget. Same seed + state + anchors => same decisions, so
 * demos/saves replay exactly.
 */
object GenealogyDirector {
    fun plan(
        seed: Long,
        state: GenealogyState,
        anchors: List<SpawnAnchor>,
        roster: List<ThingDefinition>,
    ): List<DirectorDecision> {
        if (anchors.isEmpty()) return emptyList()
        val costByEditor = roster.associate { it.id.editorNumber to it.directorCost }
        var s = (seed xor (seed ushr 32)).toInt()
            .let { if (it == 0) 0x2545F491 else it }
        fun next(bound: Int): Int {
            s = s * 1664525 + 1013904223
            return ((s.toLong() and 0xFFFFFFFFL) % bound).toInt()
        }
        val gaps = mutableListOf<GenealogyGap>()
        for (node in state.nodes) gaps += node.gaps
        for (i in gaps.indices.reversed()) {
            val j = next(i + 1)
            val tmp = gaps[i]; gaps[i] = gaps[j]; gaps[j] = tmp
        }
        var remaining = state.directorBudget().points
        val decisions = mutableListOf<DirectorDecision>()
        for (gap in gaps) {
            val cost = costByEditor[gap.editorNumber] ?: continue
            if (cost <= 0 || cost > remaining) continue
            remaining -= cost
            val surcharge = cost / 2
            val elite = if (next(4) == 0 && remaining >= surcharge) {
                remaining -= surcharge
                ELITE_GRAFTS[next(ELITE_GRAFTS.size)]
            } else null
            decisions += DirectorDecision(
                trigger = DirectorTrigger.AREA_ENTERED,
                thing = ThingId(gap.editorNumber),
                anchor = anchors[next(anchors.size)],
                eliteGraft = elite,
            )
        }
        repeat(state.sealedCount) {
            decisions += DirectorDecision(
                trigger = DirectorTrigger.AREA_ENTERED,
                thing = ThingId(GenealogyGap.SEALED_LIVING.editorNumber),
                anchor = anchors[next(anchors.size)],
                eliteGraft = null,
            )
        }
        return decisions
    }
}

/**
 * Deterministic Sovereign chapter fixture: a synthetic arena map
 * generated from genealogy state (seeded layout, gap demons placed,
 * Warden guarding the east approach, record pickup under Archivist
 * guard). Same state + seed => identical map: a replayable
 * acceptance corpus. Synthetic data only.
 */
object SovereignChapterFixture {
    const val MAP_NAME = "SOV01"

    fun generate(state: GenealogyState, seed: Long): MapData {
        var s = (seed xor (seed ushr 32)).toInt()
            .let { if (it == 0) 0x2545F491 else it }
        fun next(bound: Int): Int {
            s = s * 1664525 + 1013904223
            return ((s.toLong() and 0xFFFFFFFFL) % bound).toInt()
        }
        val half = 512
        val vertexes = listOf(
            Vertex(-half, half), Vertex(half, half),
            Vertex(half, -half), Vertex(-half, -half),
        )
        val sidedefs = List(4) { Sidedef(0, 0, "-", "-", "WALLTEX", 0) }
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 0, 0, -1),
            Linedef(1, 2, 1, 0, 0, 1, -1),
            Linedef(2, 3, 1, 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1),
        )
        val sectors = listOf(Sector(0, 192, "FLOOR1", "CEIL1", 200, 0, 0))
        val things = mutableListOf(Thing(-384, 0, 0, 1, 7))
        val gaps = mutableListOf<GenealogyGap>()
        for (node in state.nodes) gaps += node.gaps
        gaps.forEachIndexed { index, gap ->
            val angleStep = if (gaps.isEmpty()) 0 else 360 / maxOf(1, gaps.size)
            val jitter = next(65) - 32
            val radius = 192 + next(4) * 64
            val rad = Math.toRadians((index * angleStep + jitter).toDouble())
            val x = (Math.cos(rad) * radius).toInt().coerceIn(-448, 448)
            val y = (Math.sin(rad) * radius).toInt().coerceIn(-448, 448)
            things += Thing(x, y, 180, gap.editorNumber, 7)
            if (gap == GenealogyGap.MISSING_SOURCE) {
                things += Thing(x + 48, y, 0, 3109, 7)
            }
        }
        repeat(state.sealedCount) { i ->
            things += Thing(320, (i - state.sealedCount / 2) * 128, 180,
                GenealogyGap.SEALED_LIVING.editorNumber, 7)
        }
        return MapData(
            name = MAP_NAME,
            things = things,
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = vertexes,
            segs = emptyList(),
            subsectors = emptyList(),
            nodes = emptyList(),
            sectors = sectors,
            rejectSize = 0,
            blockmap = null,
        )
    }

    /** Synthetic node state for tests/fixtures. No real people. */
    fun syntheticState(): GenealogyState = GenealogyState(
        nodes = listOf(
            GenealogyNode("synthetic-a", listOf(GenealogyGap.MISSING_BIRTH),
                ProvenanceTier.UNVERIFIED, mapOf("original_allotment" to listOf("O-0001"))),
            GenealogyNode("synthetic-b", listOf(GenealogyGap.MISSING_DEATH),
                ProvenanceTier.WEAK, emptyMap()),
            GenealogyNode("synthetic-c", listOf(GenealogyGap.DATE_CONTRADICTION),
                ProvenanceTier.UNVERIFIED, emptyMap()),
            GenealogyNode("synthetic-d", listOf(GenealogyGap.DUPLICATE_PERSON),
                ProvenanceTier.ATTESTED, emptyMap()),
            GenealogyNode("synthetic-e", listOf(GenealogyGap.UNPROVEN_LINK),
                ProvenanceTier.UNVERIFIED, emptyMap()),
            GenealogyNode("synthetic-f", listOf(GenealogyGap.MISSING_SOURCE),
                ProvenanceTier.WEAK, emptyMap()),
            GenealogyNode("synthetic-g", listOf(GenealogyGap.STILL_IN_TRUST),
                ProvenanceTier.VERIFIED,
                mapOf("welsa_issue" to listOf("F000000000"))),
        ),
        sealedCount = 1,
        refusedCount = 0,
    )
}
