package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.BBox
import dev.sovereign.nodesengine.wad.Blockmap
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Node
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex

/**
 * Physical stitch lump bake (UltraDooM Round 12, lane 01): the real
 * merge the stitch plans have been waiting on. Until now
 * [StitchMask] / [StitchAutomapBinding] could *describe* a stitched
 * cluster (origin tags, R1-R9 masking, bake gates) but nothing in
 * the engine could *produce* the merged lump: the automap factories
 * tag former maps as if a shelf-packed lump existed, in list order,
 * and trust the caller that it does. This object is that bake.
 *
 * What [bake] does, per the Round-1 lane-02 PLAN geometry rules:
 *  1. Shelf-packs the former maps left-to-right in plan order,
 *     authored orientation preserved (never rotated or mirrored),
 *     each origin normalised to a common baseline with at least
 *     [VOID_GAP] units of void between origins, no shared vertices.
 *     The packed span and every translated coordinate must fit the
 *     int16 map-coordinate range or the bake is denied whole.
 *  2. Rebases every cross-reference: vertex / sidedef / sector /
 *     linedef / seg / subsector / node indices all shift by their
 *     origin's base offset. Sector and linedef tags renumber into
 *     per-origin blocks (tag 0 stays 0): each block is at least
 *     [TAG_BLOCK] wide and widens to fit that origin's largest
 *     authored tag (R32: official E2M2 authors tag 1044, which
 *     the old fixed +1000 block denied whole, so OP2-E2M1-E2M4
 *     never reached corridor planning). Blocks are cumulative
 *     and disjoint by construction -- origin i occupies
 *     [tagBase, tagBase + tagBlockSize) on its
 *     [OriginPlacement], and every nonzero authored tag lands
 *     strictly inside its own interval, so a line/sector tag
 *     pair can never match another origin's sector. A negative
 *     authored tag, or blocks whose cumulative width would
 *     exceed the 60000 seam-machinery floor, denies the bake
 *     instead of silently colliding.
 *  3. Joins the per-origin BSP trees under separator nodes whose
 *     partition lines sit in the void between origins, so the
 *     merged lump has one BSP with its root last (the invariant
 *     `MapData.sectorIndexAt` descends from) and a point in any
 *     origin resolves to that origin's own sector. No node builder
 *     is needed and no authored BSP is discarded.
 *  4. Rebuilds BLOCKMAP from the merged linedefs (128-unit cells,
 *     a line listed in every cell its bounding box touches --
 *     a conservative superset of the authored lists, safe for the
 *     collision candidate scan) and REJECT as: authored bits
 *     rebased within each origin, all-ones across origins (honest
 *     cross-origin REJECT: no sector sees or hears into the next
 *     former map; with no shared linedefs there is also no sound
 *     propagation path across the void).
 *  5. Makes authored exit lines in every origin that has an
 *     internal physical seam out of it inert (special -> 0, PLAN
 *     rule 5), so the host seam layer -- not the vanilla exit
 *     path -- owns the crossing: key reset, checkpoint,
 *     [MaskState] origin entry, teleport/walk to the destination
 *     origin's recorded entry point. Normal-exit lines (every
 *     special the engine registers EXIT_NORMAL: 11/52/197)
 *     are recorded as that seam's trigger lines; secret-exit
 *     lines (51/124/198) go inert too but are NOT seam triggers
 *     -- crossing at one must never land in the next origin, the
 *     secret leg is a host/campaign duty and the bake notes say
 *     so. (R27 lane B: the old {11, 51} set left walk-over exits
 *     52 live inside E2/E3 clusters and recorded no trigger at
 *     all, so those seams could neither graft nor cross
 *     host-driven.) Exit lines in the final origin stay live:
 *     they are the cluster's virtual out.
 *  6. Emits the bake tags the masking layer consumes: per-line
 *     [TaggedLine]s at merged indices (secret tags derived from
 *     sector specials via [StitchMask.tagOrigin], never ML_SECRET),
 *     sector-origin and secret-sector tables, and a ready
 *     [StitchAutomapBinding] over exactly those tags.
 *
 * Fail-closed throughout: any gate failure returns
 * [StitchBakeResult.Denied] with every reason found and no partial
 * lump. Plan gates are [ClusterPlan.validate] over the *actual*
 * linedef count and packed span (not census constants), plus
 * structural checks the plan layer cannot see: map/origin identity,
 * cross-reference bounds, tag-block escape, a player start in the
 * first origin, and exactly one physical internal seam per
 * adjacent origin pair (a graft the plan calls virtual, or a
 * missing graft, is a bake denial, never a silent singleton).
 *
 * Honest limits, by design:
 *  - No seam-corridor geometry is synthesised. Cutting a walkable
 *    corridor through authored walls needs authored exit/start
 *    sector surgery plus a node rebuild; inventing it here would
 *    be untested geometry in a personal bake. The lump is one
 *    physical [MapData]; the crossing itself is host-driven at
 *    the recorded trigger lines to the recorded entry points
 *    (the same seam-door contract the virtual seam already
 *    proves), and [BakedStitch.notes] says so on every bake.
 *    Round 14 lane 03 adds that synthesis as a separate,
 *    fail-closed post-bake step: [SeamCorridor.graft].
 *  - Thinker dormancy in unentered origins, per-origin sky/music
 *    crossfade, and MaskState persistence remain host/save-layer
 *    duties; the bake supplies the origin tables they key on.
 *  - Census counts are not re-asserted: synthetic fixtures and
 *    Freedoom stand-ins bake through the identical path. The
 *    integrator asserts census against a real bake.
 *
 * Clean-room: original code over documented map-format facts
 * (record layouts in MapData.kt, exit specials as registered
 * EXIT_NORMAL/EXIT_SECRET in VanillaContent/BoomContent). No
 * WAD/music payload: inputs are [MapData]
 * the caller already loaded from the personal baked pack, output
 * is an in-memory lump; nothing here reads files or imports maps.
 */

/** Activation kind of an authored normal-exit line, recorded at
 *  bake before the line is made inert (R29): switch 11, walk-over
 *  52, gun 197. UNKNOWN never groups with anything. */
enum class TriggerKind { SWITCH, WALK_OVER, GUN, UNKNOWN }

/** How a [TriggerAssembly]'s segments were proven to be one
 *  authored exit (R30, extended R31). A multi-segment assembly
 *  of any grouped kind may void-airlock; it can never
 *  true-graft -- a graft cuts exactly one authored portal
 *  line, so GREEN/grafted stays true-graft-only. */
enum class AssemblyGrouping {
    /** One recorded trigger line; no grouping proof needed. */
    SINGLE,

    /** Collinear contiguous segments, same special/kind, with
     *  one sector common to the whole wall: same back sector
     *  and front sectors may differ along it (R30 rule a, the
     *  E2M3>E2M4 shape), or (R31) same front sector and back
     *  sectors may differ behind it. A chain with neither a
     *  common front nor a common real back sector proves
     *  nothing and stays distinct assemblies. */
    COLLINEAR_CONTIGUOUS,

    /** Segments forming one closed simple perimeter, same
     *  special/kind and same front sector; back sectors may
     *  differ per side (R30 rule b same front/back pair, the
     *  E3M1>E3M2 shape; R31 common-front generalisation). The
     *  front is the player side, so common-front keeps one
     *  reachability; differing fronts around a shared back
     *  stay unproven for this shape. */
    CLOSED_PERIMETER,

    /** Segments forming one open contiguous chain (R31): a
     *  simple endpoint-connected path that turns at least one
     *  corner, same special/kind and same front sector, back
     *  sectors may differ. An exit wall authored around a
     *  corner of one sector is one exit surface; a branch, a
     *  spur, a crossing, a gap, or a differing front sector
     *  proves nothing. */
    CONTIGUOUS_CHAIN,
}

/**
 * One proven authored exit assembly (R29, grouping generalised
 * R30 on Glenn's choice A, extended R31): recorded trigger
 * lines that are the same authored exit authored as segments,
 * proven one of three ways -- (a) collinear and contiguous
 * (shared vertex or zero gap), same original special/kind,
 * one sector common to the whole wall (shared back with
 * fronts differing, or shared front with backs differing);
 * (b) one closed simple perimeter, same special/kind, same
 * front sector; or (c) one open contiguous chain turning a
 * corner, same special/kind, same front sector. Anything
 * else is a distinct assembly; choosing between
 * distinct assemblies is explicit spec data
 * ([StitchClusterSpec.triggerAssemblyChoices]), never an
 * algorithm's guess (nearest/longest/lowest-index is not proof).
 * Grouping never bypasses exit gating: the assembly lines are
 * inert at bake, only the chosen assembly can fire an airlock,
 * secret front/back sectors deny it, and hard-virtual seams
 * never graft or airlock.
 */
data class TriggerAssembly(
    val seamId: String,
    /** Merged linedef indices, ascending. */
    val lineIndices: List<Int>,
    /** Original authored special, before bake inerting. */
    val special: Int,
    val kind: TriggerKind,
    /** Front (side0) sector of the lowest-index segment; -1 if
     *  unresolvable. Airlock inheritance keys on this sector;
     *  gating checks every sector in [allFrontSectors]. */
    val frontSector: Int,
    /** Back (side1) sector of the lowest-index segment; -1 if
     *  one-sided. Grouped assemblies may carry several back
     *  sectors when the front is the common sector (R31);
     *  gating checks every sector in [allBackSectors]. */
    val backSector: Int,
    /** Distinct front sectors over all segments, in segment
     *  order. Empty only on hand-built assemblies. */
    val frontSectors: List<Int> = emptyList(),
    /** Distinct back sectors over all segments, in segment
     *  order. Empty only on hand-built assemblies. */
    val backSectors: List<Int> = emptyList(),
    val grouping: AssemblyGrouping = AssemblyGrouping.SINGLE,
) {
    /** Every front sector the gating checks must cover. */
    val allFrontSectors: List<Int>
        get() = frontSectors.ifEmpty { listOf(frontSector) }

    /** Every back sector the gating checks must cover. */
    val allBackSectors: List<Int>
        get() = backSectors.ifEmpty { listOf(backSector) }
}

/** Deterministic, fail-closed trigger-assembly grouping (R29). */
object TriggerAssemblies {

    /** One recorded trigger line with its pre-inert facts. */
    data class Candidate(
        val lineIndex: Int,
        val special: Int,
        val frontSector: Int,
        val backSector: Int,
        val ax: Int, val ay: Int, val bx: Int, val by: Int,
    )

    fun kindOf(special: Int): TriggerKind = when (special) {
        11 -> TriggerKind.SWITCH
        52 -> TriggerKind.WALK_OVER
        197 -> TriggerKind.GUN
        else -> TriggerKind.UNKNOWN
    }

    /**
     * Group [candidates] into assemblies, ordered by lowest line
     * index (the order spec choices index into). Three proofs,
     * all fail-closed; anything unproven stays a distinct
     * assembly:
     *
     *  (a) Collinear-contiguous (R29, generalised R30/R31):
     *      same special/kind, both non-degenerate, collinear,
     *      and contiguous along that line (projection intervals
     *      overlap or touch), with one sector common to the
     *      whole chain -- same back sector (real, >= 0) with
     *      front sectors differing along the wall, or same
     *      front sector with back sectors differing behind it
     *      (one-sided backs included). Pairwise joins merge
     *      transitively, but a merged chain with neither a
     *      common front nor a common real back sector is not
     *      one proven exit: it falls back to distinct
     *      assemblies, never a partial guess.
     *  (b) Closed perimeter (R30, common-front R31): a whole
     *      endpoint-connected component of same-special,
     *      same-front-sector segments (backs may differ) that
     *      is one closed simple polygon -- at least 3 segments,
     *      every vertex degree exactly 2, distinct edges,
     *      non-zero area, no segment crossing or touching a
     *      non-adjacent segment, adjacent segments meeting
     *      only at their shared vertex (a split side, collinear
     *      continuing straight, is allowed). A spur, a shared
     *      corner between two loops, a bowtie, or a backtracked
     *      edge proves nothing: the component falls through to
     *      rules (c)/(a) / distinct assemblies, never a partial
     *      perimeter guess.
     *  (c) Contiguous chain (R31): a whole endpoint-connected
     *      component of same-special, same-front-sector
     *      segments (backs may differ) that is one simple open
     *      path turning at least one corner -- at least 2
     *      segments, exactly two degree-1 vertices and the rest
     *      degree 2, distinct edges, no non-adjacent touch,
     *      adjacent segments meeting only at their shared
     *      vertex. All-collinear components belong to rule (a),
     *      not here. A branch/spur (a degree-3 vertex), a
     *      crossing, a gap, or a differing front sector proves
     *      nothing.
     *
     * Perimeter components are claimed first, then chains; the
     * remaining candidates group by rule (a). A perimeter or
     * chain plus a disjoint extra exit stays two assemblies
     * and needs a spec choice.
     */
    fun group(
        seamId: String,
        candidates: List<Candidate>,
    ): List<TriggerAssembly> {
        val sorted = candidates.sortedBy { it.lineIndex }
        val claimed = BooleanArray(sorted.size)
        val assemblies = mutableListOf<TriggerAssembly>()

        fun assembly(
            members: List<Int>,
            grouping: AssemblyGrouping,
        ): TriggerAssembly {
            val lines = members.map { sorted[it] }
            val first = lines.first()
            return TriggerAssembly(
                seamId = seamId,
                lineIndices = lines.map { it.lineIndex },
                special = first.special,
                kind = kindOf(first.special),
                frontSector = first.frontSector,
                backSector = first.backSector,
                frontSectors = lines.map { it.frontSector }
                    .distinct(),
                backSectors = lines.map { it.backSector }
                    .distinct(),
                grouping = grouping,
            )
        }

        // Rules (b)/(c): closed perimeters, then open chains,
        // per (special, front) partition -- the front is the
        // player side, so a common front keeps one
        // reachability while backs may differ per segment
        // (R31). Components are endpoint-connected sets; only
        // a whole component can prove either shape.
        val partitions = sorted.indices.groupBy {
            val c = sorted[it]
            c.special to c.frontSector
        }
        for ((key, members) in partitions) {
            val (special, front) = key
            if (kindOf(special) == TriggerKind.UNKNOWN ||
                front < 0 || members.size < 2
            ) {
                continue
            }
            for (component in endpointComponents(sorted, members)) {
                if (component.size >= 3 &&
                    isClosedPerimeter(sorted, component)
                ) {
                    component.forEach { claimed[it] = true }
                    assemblies += assembly(
                        component.sortedBy { sorted[it].lineIndex },
                        AssemblyGrouping.CLOSED_PERIMETER,
                    )
                }
            }
        }
        for ((key, members) in partitions) {
            val (special, front) = key
            if (kindOf(special) == TriggerKind.UNKNOWN ||
                front < 0 || members.size < 2
            ) {
                continue
            }
            val rest = members.filter { !claimed[it] }
            for (component in endpointComponents(sorted, rest)) {
                if (component.size >= 2 &&
                    isContiguousChain(sorted, component)
                ) {
                    component.forEach { claimed[it] = true }
                    assemblies += assembly(
                        component.sortedBy { sorted[it].lineIndex },
                        AssemblyGrouping.CONTIGUOUS_CHAIN,
                    )
                }
            }
        }

        // Rule (a): collinear-contiguous union-find over the rest.
        val rest = sorted.indices.filter { !claimed[it] }
        val parent = IntArray(sorted.size) { it }
        fun find(i: Int): Int {
            var r = i
            while (parent[r] != r) r = parent[r]
            var c = i
            while (parent[c] != r) {
                val next = parent[c]; parent[c] = r; c = next
            }
            return r
        }
        for (x in rest.indices) {
            for (y in x + 1 until rest.size) {
                val i = rest[x]; val j = rest[y]
                if (joins(sorted[i], sorted[j])) {
                    val ri = find(i); val rj = find(j)
                    if (ri != rj) {
                        parent[maxOf(ri, rj)] = minOf(ri, rj)
                    }
                }
            }
        }
        for (members in rest.groupBy { find(it) }.values) {
            val ordered = members.sortedBy { sorted[it].lineIndex }
            // Whole-chain proof (R31): one sector common to
            // every segment -- a common front, or a common
            // real back. A pairwise-joined chain with neither
            // (fronts and backs both changing along the wall)
            // is not one proven exit; fail closed to distinct
            // assemblies rather than guessing a split point.
            val commonFront = ordered
                .map { sorted[it].frontSector }.distinct().size == 1
            val backs = ordered.map { sorted[it].backSector }
                .distinct()
            val commonBack = backs.size == 1 && backs[0] >= 0
            if (ordered.size > 1 && !commonFront && !commonBack) {
                for (member in ordered) {
                    assemblies += assembly(
                        listOf(member), AssemblyGrouping.SINGLE,
                    )
                }
                continue
            }
            assemblies += assembly(
                ordered,
                if (ordered.size == 1) {
                    AssemblyGrouping.SINGLE
                } else {
                    AssemblyGrouping.COLLINEAR_CONTIGUOUS
                },
            )
        }
        return assemblies.sortedBy { it.lineIndices.first() }
    }

    /** Endpoint-connected components of [members] (shared exact
     *  vertex coordinates connect; near misses do not). */
    private fun endpointComponents(
        sorted: List<Candidate>,
        members: List<Int>,
    ): List<List<Int>> {
        val byVertex = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()
        for (i in members) {
            val c = sorted[i]
            byVertex.getOrPut(c.ax to c.ay) { mutableListOf() } += i
            byVertex.getOrPut(c.bx to c.by) { mutableListOf() } += i
        }
        val seen = mutableSetOf<Int>()
        val components = mutableListOf<List<Int>>()
        for (start in members) {
            if (start in seen) continue
            val component = mutableListOf<Int>()
            val stack = mutableListOf(start)
            seen += start
            while (stack.isNotEmpty()) {
                val i = stack.removeAt(stack.size - 1)
                component += i
                val c = sorted[i]
                for (vertex in listOf(c.ax to c.ay, c.bx to c.by)) {
                    for (next in byVertex[vertex].orEmpty()) {
                        if (seen.add(next)) stack += next
                    }
                }
            }
            components += component
        }
        return components
    }

    /**
     * Closed simple-perimeter proof for one endpoint-connected
     * component: a single cycle (every vertex degree 2, as many
     * vertices as segments, distinct non-degenerate edges) with
     * non-zero signed area and no improper segment contact.
     * Exact integer arithmetic throughout; coordinates are map
     * units, cross products fit comfortably in Long.
     */
    private fun isClosedPerimeter(
        sorted: List<Candidate>,
        component: List<Int>,
    ): Boolean {
        val lines = component.map { sorted[it] }
        val degree = mutableMapOf<Pair<Int, Int>, Int>()
        val edges = mutableSetOf<Set<Pair<Int, Int>>>()
        for (c in lines) {
            val a = c.ax to c.ay
            val b = c.bx to c.by
            if (a == b) return false // degenerate segment
            if (!edges.add(setOf(a, b))) return false // duplicate
            degree[a] = (degree[a] ?: 0) + 1
            degree[b] = (degree[b] ?: 0) + 1
        }
        if (degree.size != lines.size) return false
        if (degree.values.any { it != 2 }) return false
        // Walk the cycle for the signed area; degree 2 everywhere
        // plus one component means the walk closes over all edges.
        val adjacency = mutableMapOf<
            Pair<Int, Int>, MutableList<Pair<Int, Int>>>()
        for (c in lines) {
            val a = c.ax to c.ay
            val b = c.bx to c.by
            adjacency.getOrPut(a) { mutableListOf() } += b
            adjacency.getOrPut(b) { mutableListOf() } += a
        }
        val start = adjacency.keys.first()
        var prev: Pair<Int, Int>? = null
        var at = start
        var area2 = 0L
        repeat(lines.size) {
            val next = adjacency.getValue(at)
                .firstOrNull { it != prev } ?: return false
            area2 += at.first.toLong() * next.second -
                next.first.toLong() * at.second
            prev = at
            at = next
        }
        if (at != start || area2 == 0L) return false
        return simpleContact(lines)
    }

    /**
     * Open contiguous-chain proof for one endpoint-connected
     * component (R31): a single simple path (exactly two
     * degree-1 vertices, the rest degree 2, one more vertex
     * than segments, distinct non-degenerate edges) turning at
     * least one corner, with no improper segment contact.
     * All-collinear components are rule (a)'s, not a chain.
     */
    private fun isContiguousChain(
        sorted: List<Candidate>,
        component: List<Int>,
    ): Boolean {
        val lines = component.map { sorted[it] }
        val degree = mutableMapOf<Pair<Int, Int>, Int>()
        val edges = mutableSetOf<Set<Pair<Int, Int>>>()
        for (c in lines) {
            val a = c.ax to c.ay
            val b = c.bx to c.by
            if (a == b) return false // degenerate segment
            if (!edges.add(setOf(a, b))) return false // duplicate
            degree[a] = (degree[a] ?: 0) + 1
            degree[b] = (degree[b] ?: 0) + 1
        }
        if (degree.size != lines.size + 1) return false
        if (degree.values.count { it == 1 } != 2 ||
            degree.values.any { it > 2 }
        ) return false
        // At least one corner: some segment not parallel to the
        // first. A straight run is collinear-contiguous (a).
        val first = lines[0]
        val fdx = (first.bx - first.ax).toLong()
        val fdy = (first.by - first.ay).toLong()
        val turns = lines.any { c ->
            fdx * (c.by - c.ay) - fdy * (c.bx - c.ax) != 0L
        }
        if (!turns) return false
        return simpleContact(lines)
    }

    /** Simple-shape contact proof shared by perimeter/chain:
     *  non-adjacent segments must not touch at all; adjacent
     *  segments only at their shared vertex (a collinear split
     *  side continuing straight passes, a backtrack overlapping
     *  its neighbour fails). */
    private fun simpleContact(lines: List<Candidate>): Boolean {
        for (i in lines.indices) {
            for (j in i + 1 until lines.size) {
                val a = lines[i]; val b = lines[j]
                val shared = listOf(a.ax to a.ay, a.bx to a.by)
                    .intersect(listOf(b.ax to b.ay, b.bx to b.by))
                if (shared.isEmpty()) {
                    if (segmentsTouch(a, b)) return false
                } else if (shared.size == 1) {
                    val v = shared.single()
                    val aOther = if (v == (a.ax to a.ay)) {
                        a.bx to a.by
                    } else {
                        a.ax to a.ay
                    }
                    val bOther = if (v == (b.ax to b.ay)) {
                        b.bx to b.by
                    } else {
                        b.ax to b.ay
                    }
                    // Overlap past the shared vertex: the other
                    // endpoints collinear with v on the same side.
                    val adx = (aOther.first - v.first).toLong()
                    val ady = (aOther.second - v.second).toLong()
                    val bdx = (bOther.first - v.first).toLong()
                    val bdy = (bOther.second - v.second).toLong()
                    if (adx * bdy - ady * bdx == 0L &&
                        adx * bdx + ady * bdy > 0L
                    ) {
                        return false
                    }
                } else {
                    return false // duplicate edge, already excluded
                }
            }
        }
        return true
    }

    /** Exact segment intersection/touch test (inclusive). */
    private fun segmentsTouch(a: Candidate, b: Candidate): Boolean {
        fun cross(
            ox: Int, oy: Int, px: Int, py: Int, qx: Int, qy: Int,
        ): Long = (px - ox).toLong() * (qy - oy) -
            (py - oy).toLong() * (qx - ox)
        fun onSegment(
            px: Int, py: Int, qx: Int, qy: Int, rx: Int, ry: Int,
        ): Boolean = qx in minOf(px, rx)..maxOf(px, rx) &&
            qy in minOf(py, ry)..maxOf(py, ry)
        val d1 = cross(b.ax, b.ay, b.bx, b.by, a.ax, a.ay)
        val d2 = cross(b.ax, b.ay, b.bx, b.by, a.bx, a.by)
        val d3 = cross(a.ax, a.ay, a.bx, a.by, b.ax, b.ay)
        val d4 = cross(a.ax, a.ay, a.bx, a.by, b.bx, b.by)
        if (((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) &&
            ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))
        ) {
            return true
        }
        return (d1 == 0L && onSegment(b.ax, b.ay, a.ax, a.ay, b.bx, b.by)) ||
            (d2 == 0L && onSegment(b.ax, b.ay, a.bx, a.by, b.bx, b.by)) ||
            (d3 == 0L && onSegment(a.ax, a.ay, b.ax, b.ay, a.bx, a.by)) ||
            (d4 == 0L && onSegment(a.ax, a.ay, b.bx, b.by, a.bx, a.by))
    }

    private fun joins(a: Candidate, b: Candidate): Boolean {
        if (a.special != b.special || kindOf(a.special) ==
            TriggerKind.UNKNOWN
        ) return false
        // One sector common to the pair (R31): same front
        // sector (backs may differ, one-sided included -- the
        // player side is one sector, one reachability), or
        // same real back sector with fronts differing (R30).
        // A shared one-sided void (back -1) proves nothing
        // about two different front sectors being one exit.
        if (a.frontSector < 0 || b.frontSector < 0 ||
            (a.frontSector != b.frontSector &&
                (a.backSector != b.backSector || a.backSector < 0))
        ) return false
        val adx = (a.bx - a.ax).toLong(); val ady = (a.by - a.ay).toLong()
        val bdx = (b.bx - b.ax).toLong(); val bdy = (b.by - b.ay).toLong()
        if ((adx == 0L && ady == 0L) || (bdx == 0L && bdy == 0L)) {
            return false
        }
        // Parallel directions and b's start on a's line: collinear.
        if (adx * bdy - ady * bdx != 0L) return false
        if ((b.ax - a.ax).toLong() * ady -
            (b.ay - a.ay).toLong() * adx != 0L
        ) return false
        // Contiguous: projection intervals on a's direction
        // overlap or touch (zero gap). A gap, however small,
        // keeps the assemblies distinct -- fail closed.
        fun proj(x: Int, y: Int): Long =
            (x - a.ax).toLong() * adx + (y - a.ay).toLong() * ady
        val aLo = minOf(0L, proj(a.bx, a.by))
        val aHi = maxOf(0L, proj(a.bx, a.by))
        val bLo = minOf(proj(b.ax, b.ay), proj(b.bx, b.by))
        val bHi = maxOf(proj(b.ax, b.ay), proj(b.bx, b.by))
        return bLo <= aHi && aLo <= bHi
    }
}

/** One bake unit: origins in shelf order plus every seam touching it. */
data class StitchClusterSpec(
    val name: String,
    val origins: List<String>,
    val seams: List<ClusterSeam>,
    val secretMaps: Set<String> = emptySet(),
    val bossExitMaps: Set<String> = emptySet(),
    /** Explicit reviewed choice between distinct proven trigger
     *  assemblies (R29): seam id -> index into that seam's
     *  [BakedStitch.seamTriggerAssemblies] list (ordered by lowest
     *  line index). Absent = no choice; a seam with several
     *  distinct assemblies and no choice can neither graft nor
     *  airlock. Unchosen assemblies stay inert and are noted.
     *  The explicit value [ALL_ASSEMBLIES] (-1, R34) instead
     *  unifies EVERY assembly on the seam into one trigger set:
     *  every normal exit on the seam leads to the same next map
     *  and the void airlock fires on any segment of any assembly.
     *  A unified set never true-grafts (GREEN stays true-graft
     *  only); every airlock gate applies to every segment and
     *  every front/back sector of every assembly, fail-closed.
     *  Any other value below -1, or an index >= the assembly
     *  count, is invalid and denies graft and airlock alike. */
    val triggerAssemblyChoices: Map<String, Int> = emptyMap(),
) {
    companion object {
        /** Choice value unifying all assemblies on a seam (R34). */
        const val ALL_ASSEMBLIES: Int = -1
    }
}

/** Where one former map landed in the merged lump. */
data class OriginPlacement(
    val origin: String,
    /** Translation applied to authored coordinates. */
    val dx: Int,
    val dy: Int,
    val vertexOffset: Int,
    val lineOffset: Int,
    val sidedefOffset: Int,
    val sectorOffset: Int,
    val thingOffset: Int,
    /** BSP bookkeeping (Round 14 lane 03, seam-corridor graft):
     *  this origin's nodes/subsectors/segs occupy contiguous ranges
     *  starting here, and [rootChild] is the BSP child reference
     *  (node index, or SUBSECTOR_FLAG|subsector) of its tree root.
     *  -1/0 only for hand-built placements that never went through
     *  [StitchBake.bake]; consumers must fail closed on those. */
    val nodeOffset: Int = -1,
    val nodeCount: Int = 0,
    val subsectorOffset: Int = -1,
    val segOffset: Int = -1,
    val rootChild: Int = -1,
    /** Merged-coordinate bounds of the origin's vertexes. */
    val bounds: StitchMask.Extent,
    /** First player-start thing (type 1) in merged coordinates:
     *  the seam-door landing point for this origin. */
    val entryPoint: Thing?,
    /** Tag renumber interval for this origin (R32): nonzero
     *  authored line/sector tags land in
     *  [tagBase, tagBase + tagBlockSize), disjoint from every
     *  other origin and below [StitchBake.SEAM_TAG_FLOOR].
     *  -1/0 only for hand-built placements that never went
     *  through [StitchBake.bake]; consumers must fail closed
     *  on those. */
    val tagBase: Int = -1,
    val tagBlockSize: Int = 0,
)

/** A merged lump plus every table the host/masking layers key on. */
class BakedStitch(
    val spec: StitchClusterSpec,
    val map: MapData,
    val placements: List<OriginPlacement>,
    val taggedLines: List<TaggedLine>,
    /** Merged sector index -> former-map id. */
    val sectorOrigins: Map<Int, String>,
    /** Merged sector index -> secret id ("E1M5:S42", authored index). */
    val secretSectors: Map<Int, String>,
    /** Internal seam id -> merged indices of its (now inert)
     *  authored exit lines in the source origin. Empty list means
     *  the source origin authored no exit line: the host must
     *  place the seam trigger itself, it is not invented here. */
    val seamTriggerLines: Map<String, List<Int>>,
    val spanX: Int,
    val spanY: Int,
    /** Non-fatal bake facts the integrator must not lose. */
    val notes: List<String>,
    /** Internal seam id -> proven trigger assemblies (R29),
     *  ordered by lowest line index. Empty for hand-built bakes
     *  that never recorded pre-inert trigger facts; consumers
     *  must fail closed (no assembly proof) on those. */
    val seamTriggerAssemblies: Map<String, List<TriggerAssembly>> =
        emptyMap(),
    /** Internal seam id -> merged sector indices of its authored
     *  sector-special-11 damaging-exit sectors in the source
     *  origin (R35: the RUST:MAP07>MAP08 shape, no exit linedef
     *  at all). The sector keeps special 11 in the lump, so the
     *  playsim damage/health-floor gating is exactly as
     *  authored; the host suppresses the level-complete firing
     *  for these sectors (Simulator.sectorExitSuppressed) and
     *  fires the seam crossing/airlock when health drops below
     *  11 inside one. A sector trigger never true-grafts (there
     *  is no authored portal line to cut): airlock at best.
     *  Empty for hand-built bakes; consumers fail closed. */
    val seamSectorExitTriggers: Map<String, List<Int>> = emptyMap(),
) {
    val secretCount: Int get() = secretSectors.size

    fun placement(origin: String): OriginPlacement? =
        placements.firstOrNull { it.origin == origin }

    /** Origin whose packed bounds contain the point, or null in the
     *  void / outside the lump. Bounds are vertex extents, so this
     *  is a host convenience, not a sector test. */
    fun originAt(x: Int, y: Int): String? = placements.firstOrNull {
        x in it.bounds.x1..it.bounds.x2 && y in it.bounds.y1..it.bounds.y2
    }?.origin

    /** Automap binding over the bake tags, indices already merged.
     *  Fresh [MaskState] unless the host restores one; origin entry
     *  stays the host's call (see [StitchAutomapBinding]). */
    fun binding(state: MaskState = MaskState()): StitchAutomapBinding =
        StitchAutomapBinding(
            lines = taggedLines,
            state = state,
            sectorOrigins = sectorOrigins,
            secretSectors = secretSectors,
        )
}

sealed interface StitchBakeResult {
    data class Ok(val baked: BakedStitch) : StitchBakeResult
    data class Denied(val reasons: List<String>) : StitchBakeResult
}

object StitchBake {
    /** Void between shelf-packed origins (PLAN geometry rule 1). */
    const val VOID_GAP = 512
    /** Minimum tag renumber block per origin (PLAN geometry
     *  rule 2); a block widens past this when its origin
     *  authors a larger tag (R32). Clusters whose authored
     *  tags all fit keep the historical +1000 bases exactly. */
    const val TAG_BLOCK = 1000
    /** Seam-machinery tag floor; renumbered tags must stay below. */
    const val SEAM_TAG_FLOOR = 60_000
    private const val COORD_MIN = -32_768
    private const val COORD_MAX = 32_767
    // Every linedef special the engine registers as an exit
    // (VanillaContent EXIT_NORMAL 11/52, EXIT_SECRET 51/124;
    // BoomContent gun exits 197/198). Internal-origin lines with
    // any of these must go inert at bake or the vanilla exit path
    // fires inside the merged lump.
    private val EXIT_NORMAL_SPECIALS = setOf(11, 52, 197)
    private val EXIT_SECRET_SPECIALS = setOf(51, 124, 198)

    // ---- E1 cluster specs (the continuation this lane bakes) ----

    /** Op1 unit 1: E1M1+E1M2+E1M3 graft; skip/secret exits virtual. */
    fun op1OpeningSpec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP1-E1M1-E1M3",
        origins = E1M1E1M3Cluster.origins,
        seams = E1M1E1M3Cluster.seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )

    /** Op1 secret singleton: E1M9 alone, never co-resident. */
    fun op1SecretSpec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP1-E1M9",
        origins = E1M8E1M9Plan.E1M9Secret.origins,
        seams = E1M8E1M9Plan.E1M9Secret.seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )

    /** Op1 unit 3: E1M4+E1M5 graft (double-rejoin entry). */
    fun op1RejoinSpec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP1-E1M4-E1M5",
        origins = E1M4E1M5Cluster.origins,
        seams = E1M4E1M5Cluster.seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )

    /**
     * Op2 first unit (Round 21 lane 01): E1M6+E1M7 graft, entered
     * by the virtual chapter seam E1M5->E1M6 and exited by the
     * virtual boss-exit break E1M7->E1M8 ([E1M6E1M7Cluster] plan).
     * E1M8 is the boss singleton ([E1M8E1M9Plan.E1M8Boss]): never
     * co-resident, never grafted, never previewed -- it has no
     * cluster spec here and starts as the single map; only the
     * hard-break guards name it (and the E1M9 secret map), so a
     * spec that tried to smuggle either in would deny at bake.
     */
    fun op2E1M6E1M7Spec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP2-E1M6-E1M7",
        origins = E1M6E1M7Cluster.origins,
        seams = E1M6E1M7Cluster.seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )

    /**
     * Op2 second unit (Round 23 lane 02): E2M1+E2M2+E2M3+E2M4
     * graft, entered by the virtual bridge airlock E1M8->E2M1
     * (the same seam object the E1M8 boss singleton exits
     * through) and exited by the virtual chapter break
     * E2M4->E2M5 into Op3 ([E2M1E2M4Cluster] plan). E2M5 is the
     * secret host singleton and E2M9 the secret map / E2M8 the
     * boss singleton: none is co-resident, grafted, or previewed
     * -- none has a cluster spec here and each starts as the
     * single map; only the hard-break guards name the secret /
     * boss maps (both episodes' pairs, exactly as
     * [E2M1E2M4Cluster.validate] passes them), so a spec that
     * tried to smuggle any of them in would deny at bake.
     * Internal origins' authored exit lines (incl. any secret
     * exit in E2M3) go inert as seam triggers at bake; only the
     * final origin E2M4's exit lines stay live, and E2M4 has no
     * secret-exit target in the campaign table, so the cluster
     * exit advances to single-map E2M5 either way.
     */
    fun op2E2M1E2M4Spec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP2-E2M1-E2M4",
        origins = E2M1E2M4Cluster.origins,
        seams = E2M1E2M4Cluster.seams,
        secretMaps = setOf("E1M9", "E2M9"),
        bossExitMaps = setOf("E1M8", "E2M8"),
    )

    /**
     * Op3 graft (Round 25 lane 01): E2M6+E2M7, entered by the
     * double-rejoin seams (skip E2M5->E2M6 virtual+vista from the
     * secret-host singleton, secret-return E2M9->E2M6 virtual
     * no-vista from the secret singleton) and exited by the
     * virtual boss-exit break E2M7->E2M8 ([E2M6E2M7Cluster]
     * plan). E2M5 (secret host), E2M9 (secret), and E2M8 (boss)
     * are hard-break singletons ([E2M5E2M8E2M9Plan]): none is
     * co-resident, grafted, or previewed -- none has a cluster
     * spec here and each starts as the single map; only the
     * hard-break guards name the secret/boss maps (both episodes'
     * pairs, exactly as [E2M6E2M7Cluster.validate] passes them),
     * so a spec that tried to smuggle any of them in would deny
     * at bake. E2M5 in particular must never join this lump: its
     * authored secret exit would go inert as an internal seam
     * trigger and the E2M9 route would be destroyed. Internal
     * origin E2M6's authored exit lines go inert as seam
     * triggers at bake; only final origin E2M7's exit lines stay
     * live, and E2M7 has no secret-exit target in the campaign
     * table, so the cluster exit advances to single-map E2M8
     * either way.
     */
    fun op3E2M6E2M7Spec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP3-E2M6-E2M7",
        origins = E2M6E2M7Cluster.origins,
        seams = E2M6E2M7Cluster.seams,
        secretMaps = setOf("E1M9", "E2M9"),
        bossExitMaps = setOf("E1M8", "E2M8"),
    )

    /**
     * Op3 final unit (Round 26 lane 01): E3M1+E3M2, the sixth
     * physical cluster and the last in the Op1-Op3 planner
     * output ([E3M1E3M2Cluster] plan), entered by the bridge
     * airlock E2M8->E3M1 (the same seam object the E2M8 boss
     * singleton exits through) and exited by the chapter break
     * E3M2->E3M3 into the unplanned single map. Two origins
     * only: the plan roster ends at E3M2, so E3M3 is never
     * co-resident, grafted, or previewed. Hard-break guards
     * name all three episodes' secret/boss pairs (E3M9/E3M8
     * join, exactly as [E3M1E3M2Cluster.validate] passes them),
     * so a spec that tried to smuggle any of them in would deny
     * at bake. Internal origin E3M1's authored exit lines go
     * inert as seam triggers at bake; only final origin E3M2's
     * exit lines stay live, and E3M2 has no secret-exit target
     * in the campaign table, so the cluster exit advances to
     * single-map E3M3 either way -- the verified E3 secret
     * host is E3M6 (Round 61), never this cluster.
     */
    fun op3E3M1E3M2Spec(): StitchClusterSpec = StitchClusterSpec(
        name = "OP3-E3M1-E3M2",
        origins = E3M1E3M2Cluster.origins,
        seams = E3M1E3M2Cluster.seams,
        secretMaps = setOf("E1M9", "E2M9", "E3M9"),
        bossExitMaps = setOf("E1M8", "E2M8", "E3M8"),
    )

    /**
     * Bake Op1 as its three runtime sub-units, in route order
     * (R49: the plan definition is now the merged
     * [E1M1E1M5Cluster] mainline + E1M9 singleton, but the
     * merged lump is not baked until the hallway corridor +
     * mid-cluster secret-exit proof; opening/rejoin sub-units
     * remain the runtime bake so the secret route is never
     * destroyed by an unproven lump). The
     * aggregate [Op1StitchPlan] gate runs first; if it fails, every
     * unit is denied with those reasons and nothing is baked.
     * Maps are looked up by origin name in [maps]; a missing origin
     * denies only its own unit.
     */
    fun bakeOp1(maps: Map<String, MapData>): List<StitchBakeResult> {
        val planErrs = Op1StitchPlan.validate()
        if (planErrs.isNotEmpty()) {
            return listOf(
                op1OpeningSpec(), op1SecretSpec(), op1RejoinSpec(),
            ).map { StitchBakeResult.Denied(planErrs) }
        }
        return listOf(op1OpeningSpec(), op1SecretSpec(), op1RejoinSpec())
            .map { spec ->
                val missing = spec.origins.filter { it !in maps }
                if (missing.isNotEmpty()) {
                    StitchBakeResult.Denied(
                        missing.map { "BAKE ${spec.name}: no map supplied for $it" },
                    )
                } else {
                    bake(spec, spec.origins.map { maps.getValue(it) })
                }
            }
    }

    // ---- The bake ----

    fun bake(spec: StitchClusterSpec, maps: List<MapData>): StitchBakeResult {
        val errs = mutableListOf<String>()
        if (spec.origins.isEmpty()) errs += "BAKE ${spec.name}: no origins"
        if (spec.origins.distinct().size != spec.origins.size) {
            errs += "BAKE ${spec.name}: duplicate origins ${spec.origins}"
        }
        if (maps.size != spec.origins.size) {
            errs += "BAKE ${spec.name}: ${maps.size} maps for " +
                "${spec.origins.size} origins"
            return StitchBakeResult.Denied(errs)
        }
        for ((origin, map) in spec.origins.zip(maps)) {
            if (!map.name.equals(origin, ignoreCase = true)) {
                errs += "BAKE ${spec.name}: map '${map.name}' supplied " +
                    "for origin $origin (identity must be exact)"
            }
            if (map.vertexes.isEmpty() || map.sectors.isEmpty() ||
                map.linedefs.isEmpty() || map.segs.isEmpty() ||
                map.subsectors.isEmpty()
            ) {
                errs += "BAKE ${spec.name}: $origin has empty geometry " +
                    "(v=${map.vertexes.size} sectors=${map.sectors.size} " +
                    "lines=${map.linedefs.size} segs=${map.segs.size} " +
                    "subsectors=${map.subsectors.size})"
            }
            errs += crossRefErrors(spec, origin, map)
            // R32: large authored tags widen the origin's block
            // (below); only a negative tag can never be isolated
            // (tag 0 is the shared no-target value, and a negative
            // renumber could land on another origin's interval).
            for (line in map.linedefs) {
                if (line.tag < 0) {
                    errs += "BAKE ${spec.name}: $origin linedef tag " +
                        "${line.tag} is negative and cannot be " +
                        "block-isolated"
                    break
                }
            }
            for (sector in map.sectors) {
                if (sector.tag < 0) {
                    errs += "BAKE ${spec.name}: $origin sector tag " +
                        "${sector.tag} is negative and cannot be " +
                        "block-isolated"
                    break
                }
            }
        }
        if (maps.isNotEmpty() && maps[0].things.none { it.type == 1 }) {
            errs += "BAKE ${spec.name}: first origin ${spec.origins[0]} " +
                "has no player start (thing type 1)"
        }
        // Exactly one physical internal seam per adjacent pair; a
        // physical seam leaving the cluster is a graft the plan
        // forbids, whatever kind it claims.
        val internal = spec.seams.filter {
            it.src in spec.origins && it.dst in spec.origins
        }
        for (i in 0 until spec.origins.size - 1) {
            val a = spec.origins[i]; val b = spec.origins[i + 1]
            val grafts = internal.filter { it.src == a && it.dst == b && it.physical }
            if (grafts.size != 1) {
                errs += "BAKE ${spec.name}: adjacent origins $a->$b have " +
                    "${grafts.size} physical internal seams (want exactly 1)"
            }
        }
        for (seam in spec.seams) {
            val touches = seam.src in spec.origins || seam.dst in spec.origins
            val inside = seam.src in spec.origins && seam.dst in spec.origins
            if (touches && !inside && seam.physical) {
                errs += "BAKE ${spec.name}: seam ${seam.src}->${seam.dst} " +
                    "is physical but leaves the cluster (must be virtual)"
            }
            if (inside && !seam.physical) {
                errs += "BAKE ${spec.name}: seam ${seam.src}->${seam.dst} " +
                    "is inside the cluster but virtual (origins would " +
                    "be co-resident with no graft)"
            }
        }
        if (errs.isNotEmpty()) return StitchBakeResult.Denied(errs)

        // Shelf-pack: baseline y = 0 for every origin's min vertex,
        // x cursor advances past each origin plus the void gap.
        val extents = maps.map { map ->
            StitchMask.Extent(
                map.vertexes.minOf { it.x }, map.vertexes.minOf { it.y },
                map.vertexes.maxOf { it.x }, map.vertexes.maxOf { it.y },
            )
        }
        val dxs = IntArray(maps.size); val dys = IntArray(maps.size)
        var cursorX = 0
        var spanY = 0
        for (i in maps.indices) {
            dxs[i] = cursorX - extents[i].x1
            dys[i] = -extents[i].y1
            cursorX += (extents[i].x2 - extents[i].x1) + VOID_GAP
            spanY = maxOf(spanY, extents[i].y2 - extents[i].y1)
        }
        val spanX = if (maps.isEmpty()) 0 else cursorX - VOID_GAP
        // Centre the packed span on x=0 so both int16 rails get
        // equal headroom; y already baselines at 0.
        val centreShift = -spanX / 2
        for (i in maps.indices) dxs[i] += centreShift

        val totalLines = maps.sumOf { it.linedefs.size }
        errs += ClusterPlan.validate(
            origins = spec.origins, linedefs = totalLines,
            shelfSpanX = spanX, shelfSpanY = spanY,
            seams = spec.seams,
            secretMaps = spec.secretMaps,
            bossExitMaps = spec.bossExitMaps,
        )
        for (i in maps.indices) {
            val placed = listOf(
                extents[i].x1 + dxs[i], extents[i].x2 + dxs[i],
                extents[i].y1 + dys[i], extents[i].y2 + dys[i],
            )
            if (placed.any { it !in COORD_MIN..COORD_MAX }) {
                errs += "BAKE ${spec.name}: ${spec.origins[i]} packed " +
                    "outside int16 coordinates ($placed)"
            }
            for (thing in maps[i].things) {
                if (thing.x + dxs[i] !in COORD_MIN..COORD_MAX ||
                    thing.y + dys[i] !in COORD_MIN..COORD_MAX
                ) {
                    errs += "BAKE ${spec.name}: ${spec.origins[i]} thing " +
                        "type ${thing.type} packed outside int16 coordinates"
                    break
                }
            }
        }
        if (errs.isNotEmpty()) return StitchBakeResult.Denied(errs)

        // Tag block sizing (R32): each origin's block is at
        // least TAG_BLOCK wide and widens to its largest
        // authored line/sector tag + 1, so every nonzero tag
        // renumbers strictly inside [base, base + size) and
        // intervals are disjoint by cumulative construction.
        // Long arithmetic: a hand-built Int.MAX_VALUE tag must
        // deny, not overflow into a small block. Cumulative
        // width exceeding the seam-machinery floor denies whole
        // (fail closed, no partial lump).
        val tagSizesLong = LongArray(maps.size)
        var tagCursor = 0L
        for (i in maps.indices) {
            val maxTag = maxOf(
                maps[i].linedefs.maxOfOrNull { it.tag } ?: 0,
                maps[i].sectors.maxOfOrNull { it.tag } ?: 0,
            )
            tagSizesLong[i] =
                maxOf(TAG_BLOCK.toLong(), maxTag.toLong() + 1L)
            tagCursor += tagSizesLong[i]
        }
        if (tagCursor > SEAM_TAG_FLOOR) {
            return StitchBakeResult.Denied(
                listOf(
                    "BAKE ${spec.name}: tag blocks reach seam range " +
                        "$SEAM_TAG_FLOOR (cumulative width $tagCursor " +
                        "for origins ${spec.origins})",
                ),
            )
        }
        // Cumulative width fits the seam floor, so every base
        // and size now fits Int exactly.
        val tagBlockSizes = IntArray(maps.size) {
            tagSizesLong[it].toInt()
        }
        val tagBases = IntArray(maps.size)
        for (i in 1 until maps.size) {
            tagBases[i] = tagBases[i - 1] + tagBlockSizes[i - 1]
        }

        // Merge, origin by origin, in shelf order. Index offsets in
        // this order are the contract StitchAutomapBinding.forOrigins
        // already assumes; the bake now makes it true.
        val vertexes = mutableListOf<Vertex>()
        val things = mutableListOf<Thing>()
        val sectors = mutableListOf<Sector>()
        val sidedefs = mutableListOf<Sidedef>()
        val linedefs = mutableListOf<Linedef>()
        val segs = mutableListOf<Seg>()
        val subsectors = mutableListOf<Subsector>()
        val nodes = mutableListOf<Node>()
        val placements = mutableListOf<OriginPlacement>()
        val tagged = mutableListOf<TaggedLine>()
        val sectorOrigins = HashMap<Int, String>()
        val secretSectors = HashMap<Int, String>()
        val seamTriggers = LinkedHashMap<String, MutableList<Int>>()
        // R29: pre-inert trigger facts per seam, grouped into
        // proven assemblies after the merge (kind/sector proof
        // would be lost once specials are zeroed).
        val seamCandidates = LinkedHashMap<
            String, MutableList<TriggerAssemblies.Candidate>>()
        // R35: authored sector-special-11 damaging-exit sectors
        // per internal seam (merged indices, ascending by
        // construction). Recorded, not inerted: special 11
        // stays in the lump so damage/health-floor gating is
        // authored-exact; the host suppresses the playsim
        // level-complete firing for exactly these sectors.
        val seamSectorTriggers =
            LinkedHashMap<String, MutableList<Int>>()
        val notes = mutableListOf<String>()
        val originRoots = IntArray(maps.size) // BSP child ref per origin

        for (i in maps.indices) {
            val origin = spec.origins[i]
            val map = maps[i]
            val dx = dxs[i]; val dy = dys[i]
            val vOff = vertexes.size; val tOff = things.size
            val secOff = sectors.size; val sideOff = sidedefs.size
            val lineOff = linedefs.size; val segOff = segs.size
            val ssOff = subsectors.size; val nodeOff = nodes.size
            val tagBase = tagBases[i]
            if (tagBlockSizes[i] > TAG_BLOCK) {
                notes += "$origin tag block enlarged to " +
                    "${tagBlockSizes[i]} (authored max tag " +
                    "${tagBlockSizes[i] - 1} exceeds minimum " +
                    "$TAG_BLOCK); renumber interval " +
                    "[$tagBase, ${tagBase + tagBlockSizes[i]}) " +
                    "below seam range $SEAM_TAG_FLOOR"
            }
            // Internal seam out of this origin, if any: its authored
            // exit lines become inert seam triggers (PLAN rule 5).
            val seamOut = internal.firstOrNull { it.src == origin && it.physical }
            if (seamOut != null) seamTriggers[seamOut.id] = mutableListOf()

            map.vertexes.forEach { vertexes += Vertex(it.x + dx, it.y + dy) }
            map.things.forEach { things += it.copy(x = it.x + dx, y = it.y + dy) }
            map.sectors.forEachIndexed { s, sector ->
                sectors += sector.copy(
                    tag = if (sector.tag == 0) 0 else sector.tag + tagBase,
                )
                sectorOrigins[secOff + s] = origin
                if (sector.special == 9) secretSectors[secOff + s] = "$origin:S$s"
                // R35: only an origin with a physical internal
                // seam out records its special-11 sectors as
                // seam triggers. A last/boss origin's special
                // 11 is the genuine level exit and stays
                // playsim-owned, unrecorded.
                if (seamOut != null && sector.special == 11) {
                    seamSectorTriggers.getOrPut(seamOut.id) {
                        mutableListOf()
                    } += secOff + s
                }
            }
            map.sidedefs.forEach {
                sidedefs += it.copy(sector = it.sector + secOff)
            }
            var secretExitLines = 0
            map.linedefs.forEachIndexed { l, line ->
                var special = line.special
                if (seamOut != null && special in EXIT_NORMAL_SPECIALS) {
                    seamTriggers.getValue(seamOut.id) += lineOff + l
                    fun sectorOf(side: Int): Int =
                        map.sidedefs.getOrNull(side)?.sector
                            ?.plus(secOff) ?: -1
                    val va = map.vertexes[line.v1]
                    val vb = map.vertexes[line.v2]
                    seamCandidates.getOrPut(seamOut.id) { mutableListOf() } +=
                        TriggerAssemblies.Candidate(
                            lineIndex = lineOff + l,
                            special = special,
                            frontSector = sectorOf(line.side0),
                            backSector = if (line.side1 < 0) -1
                            else sectorOf(line.side1),
                            ax = va.x + dx, ay = va.y + dy,
                            bx = vb.x + dx, by = vb.y + dy,
                        )
                    special = 0
                } else if (seamOut != null &&
                    special in EXIT_SECRET_SPECIALS
                ) {
                    // Inert, never a seam trigger: the secret leg
                    // does not land in the next origin.
                    secretExitLines++
                    special = 0
                }
                linedefs += line.copy(
                    v1 = line.v1 + vOff, v2 = line.v2 + vOff,
                    special = special,
                    tag = if (line.tag == 0) 0 else line.tag + tagBase,
                    side0 = if (line.side0 < 0) -1 else line.side0 + sideOff,
                    side1 = if (line.side1 < 0) -1 else line.side1 + sideOff,
                )
            }
            map.segs.forEach {
                segs += it.copy(
                    v1 = it.v1 + vOff, v2 = it.v2 + vOff,
                    linedef = it.linedef + lineOff,
                )
            }
            map.subsectors.forEach {
                subsectors += it.copy(firstSeg = it.firstSeg + segOff)
            }
            map.nodes.forEach { node ->
                nodes += node.copy(
                    x = node.x + dx, y = node.y + dy,
                    rightBox = node.rightBox.shifted(dx, dy),
                    leftBox = node.leftBox.shifted(dx, dy),
                    rightChild = rebaseChild(node.rightChild, nodeOff, ssOff),
                    leftChild = rebaseChild(node.leftChild, nodeOff, ssOff),
                )
            }
            originRoots[i] = if (map.nodes.isEmpty()) {
                Node.SUBSECTOR_FLAG or ssOff // single-subsector origin
            } else {
                nodeOff + map.nodes.size - 1
            }
            tagged += StitchMask.tagOrigin(map, origin, indexOffset = lineOff)
            placements += OriginPlacement(
                origin = origin, dx = dx, dy = dy,
                vertexOffset = vOff, lineOffset = lineOff,
                sidedefOffset = sideOff, sectorOffset = secOff,
                thingOffset = tOff,
                nodeOffset = nodeOff, nodeCount = map.nodes.size,
                subsectorOffset = ssOff, segOffset = segOff,
                rootChild = originRoots[i],
                bounds = StitchMask.Extent(
                    extents[i].x1 + dx, extents[i].y1 + dy,
                    extents[i].x2 + dx, extents[i].y2 + dy,
                ),
                entryPoint = things.drop(tOff).firstOrNull { it.type == 1 },
                tagBase = tagBase,
                tagBlockSize = tagBlockSizes[i],
            )
            if (seamOut != null &&
                seamTriggers.getValue(seamOut.id).isEmpty() &&
                seamSectorTriggers[seamOut.id].isNullOrEmpty()
            ) {
                notes += "$origin authors no exit line for seam " +
                    "${seamOut.id}: host must place the seam trigger"
            }
            if (seamOut != null &&
                !seamSectorTriggers[seamOut.id].isNullOrEmpty()
            ) {
                notes += "$origin sector-special-11 damaging-exit " +
                    "sector(s) ${seamSectorTriggers[seamOut.id]} " +
                    "recorded as seam triggers for ${seamOut.id}: " +
                    "special 11 kept in lump (damage/health-floor " +
                    "gating authored-exact), host must suppress " +
                    "playsim level-complete for these sectors and " +
                    "fire the seam at health below 11; sector " +
                    "triggers airlock at best, never true-graft"
            }
            if (secretExitLines > 0) {
                notes += "$origin secret exit line(s) x$secretExitLines " +
                    "made inert at bake, not seam triggers: secret " +
                    "leg is a host/campaign duty"
            }
            if (placements.last().entryPoint == null && i > 0) {
                notes += "$origin has no player start: seam-door " +
                    "landing point must be host-supplied"
            }
        }

        // R29/R30: proven trigger assemblies per seam. Several
        // distinct assemblies with no explicit spec choice is a
        // noted fact, not a bake denial: graft/airlock fail
        // closed on that seam, host-driven fallback remains. A
        // unified multi-segment assembly is noted too, so the
        // grouping proof is visible on every bake that uses it.
        val seamAssemblies = seamCandidates.mapValues { (seamId, cands) ->
            TriggerAssemblies.group(seamId, cands)
        }
        for ((seamId, assemblies) in seamAssemblies) {
            for (assembly in assemblies) {
                if (assembly.lineIndices.size > 1) {
                    notes += "$seamId unified trigger assembly " +
                        "lines=${assembly.lineIndices} " +
                        "grouping=${assembly.grouping} " +
                        "kind=${assembly.kind} " +
                        "frontSectors=${assembly.allFrontSectors} " +
                        "backSectors=${assembly.allBackSectors}; " +
                        "multi-segment assemblies airlock at " +
                        "best, never true-graft"
                }
            }
            val choice = spec.triggerAssemblyChoices[seamId]
            if (assemblies.size > 1) {
                notes += "$seamId has ${assemblies.size} distinct " +
                    "proven trigger assemblies " +
                    assemblies.joinToString(" ") {
                        "[${it.lineIndices.joinToString(",")}" +
                            " kind=${it.kind}" +
                            " grouping=${it.grouping}" +
                            " sectors=${it.allFrontSectors}]"
                    } + when {
                    choice == StitchClusterSpec.ALL_ASSEMBLIES ->
                        "; spec choice -1 unifies ALL assemblies " +
                            "into one airlock trigger set, every " +
                            "normal exit leads to the same next " +
                            "map; unified sets airlock at best, " +
                            "never true-graft"
                    choice != null ->
                        "; spec chooses assembly $choice, " +
                            "unchosen assemblies stay inert"
                    else ->
                        "; no spec choice recorded, graft/" +
                            "airlock fail closed on this seam"
                }
            } else if (choice != null &&
                choice != StitchClusterSpec.ALL_ASSEMBLIES &&
                choice !in assemblies.indices
            ) {
                // An out-of-range explicit choice is a spec error
                // even on a single-assembly seam: noted here,
                // denied at corridor planning, never ignored.
                notes += "$seamId spec trigger assembly choice " +
                    "$choice out of range for " +
                    "${assemblies.size} assemblies; graft/" +
                    "airlock fail closed on this seam"
            }
        }

        // Join origin BSPs under void separators; root ends last.
        if (maps.size > 1) {
            joinBsps(placements, originRoots, nodes)
        }

        val reject = buildReject(maps, placements, sectors.size)
        val blockmap = buildBlockmap(vertexes, linedefs)
        notes += "seam corridor geometry not synthesised: crossing is " +
            "host-driven at seamTriggerLines to each origin entryPoint"
        notes += "unentered-origin thinker dormancy and sky/music " +
            "crossfade remain host duties keyed on placements"

        val merged = MapData(
            name = spec.name,
            things = things, linedefs = linedefs, sidedefs = sidedefs,
            vertexes = vertexes, segs = segs, subsectors = subsectors,
            nodes = nodes, sectors = sectors,
            rejectSize = reject.size, blockmap = blockmap, reject = reject,
        )
        return StitchBakeResult.Ok(
            BakedStitch(
                spec = spec, map = merged, placements = placements,
                taggedLines = tagged, sectorOrigins = sectorOrigins,
                secretSectors = secretSectors,
                seamTriggerLines = seamTriggers.mapValues { it.value.toList() },
                spanX = spanX, spanY = spanY, notes = notes,
                seamTriggerAssemblies = seamAssemblies,
                seamSectorExitTriggers = seamSectorTriggers
                    .mapValues { it.value.toList() },
            ),
        )
    }

    private fun BBox.shifted(dx: Int, dy: Int): BBox =
        BBox(top + dy, bottom + dy, left + dx, right + dx)

    private fun rebaseChild(child: Int, nodeOff: Int, ssOff: Int): Int =
        if (child and Node.SUBSECTOR_FLAG != 0) {
            Node.SUBSECTOR_FLAG or ((child and Node.SUBSECTOR_MASK) + ssOff)
        } else {
            child + nodeOff
        }

    /**
     * Recursive separator join over shelf order. Partition line is
     * vertical (dx=0, dy=1) at the void midpoint between the two
     * origin groups; under MapData's side test
     * (dx*(y-ny) - dy*(x-nx), negative = right) points east of the
     * line take the right child, so right = east group, left = west.
     * Parent nodes append after their children, root last.
     */
    private fun joinBsps(
        placements: List<OriginPlacement>,
        originRoots: IntArray,
        nodes: MutableList<Node>,
    ): Int {
        fun groupBox(range: IntRange): BBox {
            var top = Int.MIN_VALUE; var bottom = Int.MAX_VALUE
            var left = Int.MAX_VALUE; var right = Int.MIN_VALUE
            for (i in range) {
                val b = placements[i].bounds
                top = maxOf(top, b.y2); bottom = minOf(bottom, b.y1)
                left = minOf(left, b.x1); right = maxOf(right, b.x2)
            }
            return BBox(top, bottom, left, right)
        }
        fun build(range: IntRange): Int {
            if (range.first == range.last) return originRoots[range.first]
            val mid = (range.first + range.last) / 2
            val west = range.first..mid
            val east = (mid + 1)..range.last
            val leftChild = build(west)
            val rightChild = build(east)
            val sepX = (placements[mid].bounds.x2 +
                placements[mid + 1].bounds.x1) / 2
            nodes += Node(
                x = sepX, y = 0, dx = 0, dy = 1,
                rightBox = groupBox(east), leftBox = groupBox(west),
                rightChild = rightChild, leftChild = leftChild,
            )
            return nodes.size - 1
        }
        return build(placements.indices)
    }

    /** REJECT: authored bits rebased per origin, cross-origin all
     *  blocked. Bit index sectorA * total + sectorB, LSB first --
     *  the layout Simulator.rejectBlocks reads. An origin whose
     *  authored REJECT is absent/short contributes zeros within
     *  itself (can-see, the loader's own fallback), never across. */
    private fun buildReject(
        maps: List<MapData>,
        placements: List<OriginPlacement>,
        totalSectors: Int,
    ): ByteArray {
        val bits = totalSectors.toLong() * totalSectors
        val out = ByteArray(((bits + 7) / 8).toInt())
        fun set(a: Int, b: Int) {
            val idx = a.toLong() * totalSectors + b
            out[(idx / 8).toInt()] =
                (out[(idx / 8).toInt()].toInt() or (1 shl (idx % 8).toInt())).toByte()
        }
        for (a in 0 until totalSectors) {
            for (b in 0 until totalSectors) {
                val oa = placements.indexOfLast { a >= it.sectorOffset }
                val ob = placements.indexOfLast { b >= it.sectorOffset }
                if (oa != ob) {
                    set(a, b)
                } else {
                    val map = maps[oa]
                    val la = a - placements[oa].sectorOffset
                    val lb = b - placements[oa].sectorOffset
                    val srcIdx = la * map.sectors.size + lb
                    val byte = map.reject.getOrNull(srcIdx / 8)
                    if (byte != null &&
                        byte.toInt() and (1 shl (srcIdx % 8)) != 0
                    ) set(a, b)
                }
            }
        }
        return out
    }

    /** BLOCKMAP over merged linedefs: 128-unit cells from the lump
     *  bounds, each line in every cell its bounding box touches,
     *  indices ascending per cell. Conservative superset of an
     *  authored blockmap; candidate order within a cell is the
     *  only ordering the collision scan can observe from us. */
    /** Internal (not private) so the seam-corridor graft rebuilds
     *  BLOCKMAP with the identical conservative rule. */
    internal fun buildBlockmap(
        vertexes: List<Vertex>,
        linedefs: List<Linedef>,
    ): Blockmap {
        val minX = vertexes.minOf { it.x }; val maxX = vertexes.maxOf { it.x }
        val minY = vertexes.minOf { it.y }; val maxY = vertexes.maxOf { it.y }
        val originX = minX and 127.inv()
        val originY = minY and 127.inv()
        val cols = ((maxX - originX) shr 7) + 1
        val rows = ((maxY - originY) shr 7) + 1
        val cells = Array(cols * rows) { mutableListOf<Int>() }
        for ((index, line) in linedefs.withIndex()) {
            val a = vertexes[line.v1]; val b = vertexes[line.v2]
            val c0 = (minOf(a.x, b.x) - originX) shr 7
            val c1 = (maxOf(a.x, b.x) - originX) shr 7
            val r0 = (minOf(a.y, b.y) - originY) shr 7
            val r1 = (maxOf(a.y, b.y) - originY) shr 7
            for (r in r0..r1) for (c in c0..c1) {
                cells[r * cols + c] += index
            }
        }
        return Blockmap(
            originX, originY, cols, rows,
            cells.map { it.toIntArray() },
        )
    }

    /** Cross-reference bounds, mirroring MapLoader's checks so a
     *  hand-built or corrupted MapData denies instead of crashing
     *  the merge halfway. */
    private fun crossRefErrors(
        spec: StitchClusterSpec,
        origin: String,
        map: MapData,
    ): List<String> {
        val errs = mutableListOf<String>()
        fun bad(what: String) {
            errs += "BAKE ${spec.name}: $origin $what out of bounds"
        }
        for (line in map.linedefs) {
            if (line.v1 !in map.vertexes.indices ||
                line.v2 !in map.vertexes.indices
            ) { bad("linedef vertex"); break }
        }
        for (line in map.linedefs) {
            if (line.side0 !in map.sidedefs.indices ||
                (line.side1 >= 0 && line.side1 !in map.sidedefs.indices)
            ) { bad("linedef sidedef"); break }
        }
        for (side in map.sidedefs) {
            if (side.sector !in map.sectors.indices) {
                bad("sidedef sector"); break
            }
        }
        for (seg in map.segs) {
            if (seg.v1 !in map.vertexes.indices ||
                seg.v2 !in map.vertexes.indices ||
                seg.linedef !in map.linedefs.indices || seg.side !in 0..1
            ) { bad("seg reference"); break }
        }
        for (ss in map.subsectors) {
            if (ss.firstSeg < 0 || ss.segCount < 0 ||
                ss.firstSeg + ss.segCount > map.segs.size
            ) { bad("subsector segs"); break }
        }
        for (node in map.nodes) {
            for (child in listOf(node.rightChild, node.leftChild)) {
                val ok = if (child and Node.SUBSECTOR_FLAG != 0) {
                    (child and Node.SUBSECTOR_MASK) in map.subsectors.indices
                } else {
                    child in map.nodes.indices
                }
                if (!ok) { bad("node child"); break }
            }
        }
        return errs
    }
}
