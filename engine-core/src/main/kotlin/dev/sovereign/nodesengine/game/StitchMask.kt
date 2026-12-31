package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.MapData

/**
 * Automap / secret masking for physically stitched clusters (UltraDooM
 * Round 2, lane 06: cluster E1M4+E1M5). Port of the Round-1 lane-02
 * reference prototype (`stitch_mask.py`, rules R1-R9) into engine-ready
 * Kotlin, extended with the E1M4+E1M5 census facts and the double-rejoin
 * entry semantics that cluster needs. Wired into [Automap] via
 * [StitchAutomapBinding] (Round 3 lane 02): attaching a binding to
 * `AutomapState.stitch` replaces the explored-sector test in
 * `Automap.draw` with [StitchMask.visible] per line, fail-closed.
 *
 * Why this exists: in a stitched lump several former maps share one
 * linedef array, so vanilla reveal scope (whole lump) leaks: a computer
 * area map picked up in one former map grey-reveals the next, authored
 * always-draw lines draw from spawn, vista sightings map the far side,
 * and zoom-to-fit bounds leak the unentered map's extent. Every line
 * therefore carries an origin tag (former-map id, or a seam id) plus
 * bake-derived secret tags, and drawing is decided by R1-R9 precedence.
 *
 * Census grounding (aggregate counts only, private vault DOOM.WAD,
 * lane census tool): E1M4 = 830 linedefs / 139 sectors / 3 secret
 * sectors, E1M5 = 825 / 143 / 9; cluster 1,655 linedefs, 12 secrets.
 * The only computer area map in the cluster is in E1M5. 60 lines carry
 * ML_SECRET but only 10 of them bound a secret sector (50 disguise
 * ordinary doors/passages), so secret tags MUST be derived from sector
 * specials at bake time, never from the flag. No line in either map
 * carries ML_MAPPED and no line bounds two secret sectors (that rule
 * is synthetic-tested for other clusters); 41 lines are secret-interior
 * (one-sided secret-sector walls) and 25 are secret boundary, so R4/R5
 * are both load-bearing in this cluster. Shelf-pack span with the 512-unit void is
 * 8,200 x 3,232 units, far inside the int16 coordinate span.
 *
 * Clean-room: original code; flag values are documented map-format
 * facts (same values as `Linedef` in MapData.kt). Cosmetic only:
 * masking never touches playsim state or its hash.
 */

/** Reveal state of one former map inside a stitched cluster. */
enum class OriginState { UNENTERED, ACTIVE, VISITED }

enum class DrawStyle { HIDDEN, WALL, TWO_SIDED, SECRET_DISGUISED, CONNECTOR, GREY, DEV }

data class MaskDecision(val draw: Boolean, val style: DrawStyle, val reason: String)

/**
 * One linedef of a stitched lump with its bake-time tags. [index] is the
 * index in the merged lump (stable across save/restore). [origin] is a
 * former-map id ("E1M4") or a seam id ("SEAM:E1M4>E1M5", [seam] = true).
 * [boundsSecrets] holds every secret-sector id ("E1M5:S42") this line
 * borders from exactly one side; [secretInteriors] every secret sector
 * it lies inside (both sides, or its only side). Sets, not single ids:
 * a line between two secret sectors must stay disguised until both are
 * entered, or its two-sided style announces the second secret.
 */
data class TaggedLine(
    val index: Int,
    val origin: String,
    val flags: Int = 0,
    val boundsSecrets: Set<String> = emptySet(),
    val secretInteriors: Set<String> = emptySet(),
    val seam: Boolean = false,
) {
    val twoSided: Boolean get() = flags and ML_TWOSIDED != 0
    val secretFlag: Boolean get() = flags and ML_SECRET != 0
    val dontDraw: Boolean get() = flags and ML_DONTDRAW != 0
    val alwaysDraw: Boolean get() = flags and ML_MAPPED != 0

    companion object {
        const val ML_TWOSIDED = 0x0004
        const val ML_SECRET = 0x0020
        const val ML_SOUNDBLOCK = 0x0040
        const val ML_DONTDRAW = 0x0080 // never on automap
        const val ML_MAPPED = 0x0100 // always on automap
    }
}

/** How a line was sighted. Vista sightings never map far-side geometry. */
enum class Sighting { WALK, SIGHT, VISTA }

/**
 * Everything the automap is allowed to know about a stitched cluster.
 * Persisted in the save (SNSV bump at wiring time). Reveal knowledge is
 * monotone within a run: [merge] unions, never un-reveals.
 */
class MaskState(
    val originState: MutableMap<String, OriginState> = mutableMapOf(),
    var currentOrigin: String = "",
    val computerMapOrigins: MutableSet<String> = mutableSetOf(),
    val secretsEntered: MutableSet<String> = mutableSetOf(),
    val secretsCredited: MutableSet<String> = mutableSetOf(),
    val seamsApproached: MutableSet<String> = mutableSetOf(),
    val seenLines: MutableSet<Int> = mutableSetOf(),
    val vistaSeenLines: MutableSet<Int> = mutableSetOf(),
    /** 0 off, 1 lines, 2 lines+things. Dev cheat; taints the run and is
     *  rejected in a release profile by [ClusterPlan.validate]. */
    var iddt: Int = 0,
) {
    fun entered(origin: String): Boolean =
        (originState[origin] ?: OriginState.UNENTERED) != OriginState.UNENTERED

    /** Cross a seam threshold into a former map. Returns true on first
     *  entry (checkpoint point); re-entry only re-activates. */
    fun enterOrigin(origin: String): Boolean {
        val first = !entered(origin)
        for ((o, s) in originState) {
            if (s == OriginState.ACTIVE && o != origin) {
                originState[o] = OriginState.VISITED
            }
        }
        originState[origin] = OriginState.ACTIVE
        currentOrigin = origin
        return first
    }

    /** Computer area map pickup: reveal scope is the origin it was
     *  picked up in, never the whole lump. Refused outside an entered
     *  origin (a seam-corridor pickup would have no scope). */
    fun pickupComputerMap(): Boolean {
        if (currentOrigin.isEmpty() || !entered(currentOrigin)) return false
        return computerMapOrigins.add(currentOrigin)
    }

    /** Enter a secret sector. Returns true exactly once (credit event),
     *  even across snapshot merges and backtracking. */
    fun enterSecret(secret: String): Boolean {
        secretsEntered += secret
        return secretsCredited.add(secret)
    }

    fun approachSeam(seamId: String) {
        seamsApproached += seamId
    }

    /**
     * Record a sighting (R9). A vista sighting of far-side or
     * secret-interior geometry records only [vistaSeenLines]; it never
     * sets the mapped bit, so entering that origin later does not
     * retroactively reveal what was glimpsed through the aperture.
     */
    fun markSeen(line: TaggedLine, via: Sighting) {
        if (via == Sighting.VISTA &&
            (line.origin != currentOrigin || line.secretInteriors.isNotEmpty())
        ) {
            vistaSeenLines += line.index
        } else {
            seenLines += line.index
        }
    }

    fun copy(): MaskState = MaskState(
        originState.toMutableMap(), currentOrigin,
        computerMapOrigins.toMutableSet(), secretsEntered.toMutableSet(),
        secretsCredited.toMutableSet(), seamsApproached.toMutableSet(),
        seenLines.toMutableSet(), vistaSeenLines.toMutableSet(), iddt,
    )

    /**
     * Monotone union for backtrack-snapshot restore: restoring an
     * earlier snapshot must never un-reveal visited geometry, and the
     * union can only reveal origins at least one side had entered.
     * Exactly one ACTIVE survives: [newer]'s current origin.
     */
    fun merge(newer: MaskState): MaskState {
        val rank = mapOf(
            OriginState.UNENTERED to 0, OriginState.VISITED to 1,
            OriginState.ACTIVE to 2,
        )
        val origins = mutableMapOf<String, OriginState>()
        for (o in originState.keys + newer.originState.keys) {
            val a = originState[o] ?: OriginState.UNENTERED
            val b = newer.originState[o] ?: OriginState.UNENTERED
            origins[o] = if (rank.getValue(a) >= rank.getValue(b)) a else b
        }
        for ((o, s) in origins) {
            if (s == OriginState.ACTIVE && o != newer.currentOrigin) {
                origins[o] = OriginState.VISITED
            }
        }
        return MaskState(
            origins, newer.currentOrigin,
            (computerMapOrigins + newer.computerMapOrigins).toMutableSet(),
            (secretsEntered + newer.secretsEntered).toMutableSet(),
            (secretsCredited + newer.secretsCredited).toMutableSet(),
            (seamsApproached + newer.seamsApproached).toMutableSet(),
            (seenLines + newer.seenLines).toMutableSet(),
            (vistaSeenLines + newer.vistaSeenLines).toMutableSet(),
            maxOf(iddt, newer.iddt),
        )
    }
}

object StitchMask {
    private fun hide(reason: String) = MaskDecision(false, DrawStyle.HIDDEN, reason)

    /**
     * Automap draw decision for one tagged line. Precedence R1-R9 is
     * the spec (Round-1 lane-02 PLAN.md section 3); first match wins.
     */
    fun visible(line: TaggedLine, state: MaskState): MaskDecision {
        // Dev cheat bypasses masking but is never a campaign state.
        if (state.iddt >= 1) return MaskDecision(true, DrawStyle.DEV, "iddt")

        // R1. Unentered former map: hide everything, no exceptions.
        // Beats always-draw flags, a computer map from another origin,
        // and any vista sighting. The load-bearing rule.
        if (!line.seam && !state.entered(line.origin)) return hide("origin-unentered")

        // R2. Seam connector geometry draws only once its threshold has
        // been approached; before that it announces the join early.
        if (line.seam) {
            if (line.origin !in state.seamsApproached) return hide("seam-not-approached")
            if (line.dontDraw) return hide("dontdraw")
            return MaskDecision(true, DrawStyle.CONNECTOR, "seam-approached")
        }

        // R3. Authored never-draw wins inside an entered map (17 such
        // lines in E1M5, none in E1M4; current Automap ignores the
        // flag, so wiring this is also a Classic-mode behaviour fix to
        // gate deliberately).
        if (line.dontDraw) return hide("dontdraw")

        // R4. Secret interior: hidden until every secret it lies in is
        // entered -- including against a computer area map (deliberate
        // divergence from vanilla grey-reveal; Classic unaffected).
        // 41 such lines in E1M4+E1M5 (15 + 26 per census), none of
        // them ML_SECRET-flagged: only sector-derived tags find them.
        if (line.secretInteriors.isNotEmpty() &&
            !state.secretsEntered.containsAll(line.secretInteriors)
        ) return hide("secret-interior-unentered")

        val computer = line.origin in state.computerMapOrigins
        val seen = line.index in state.seenLines

        // R5. Secret boundary before entry: disguised as a plain
        // one-sided wall, and only if the player could legitimately
        // know the wall exists. Never two-sided style. A line bounding
        // two secrets stays disguised until BOTH are entered.
        if (line.boundsSecrets.isNotEmpty() &&
            !state.secretsEntered.containsAll(line.boundsSecrets)
        ) {
            return if (seen || computer) {
                MaskDecision(true, DrawStyle.SECRET_DISGUISED, "secret-boundary")
            } else hide("secret-boundary-unseen")
        }

        // R6. Legitimately seen: normal draw, except authored
        // secret-flag lines keep the disguise. In E1M4+E1M5 most
        // ML_SECRET lines (50/60) bound no secret sector at all, so
        // they never normalise -- matching vanilla, where the flag
        // draws the line as a one-sided wall permanently.
        if (seen) {
            if (line.secretFlag &&
                (line.boundsSecrets.isEmpty() ||
                    !state.secretsEntered.containsAll(line.boundsSecrets))
            ) return MaskDecision(true, DrawStyle.SECRET_DISGUISED, "ml-secret")
            return MaskDecision(
                true,
                if (line.twoSided) DrawStyle.TWO_SIDED else DrawStyle.WALL,
                "seen",
            )
        }

        // R7. Computer area map: grey reveal scoped to its pickup
        // origin. R4/R5 above already kept secrets out of it.
        if (computer) {
            return if (line.secretFlag) {
                MaskDecision(true, DrawStyle.SECRET_DISGUISED, "computer+ml-secret")
            } else MaskDecision(true, DrawStyle.GREY, "computer-map-origin")
        }

        // R8. Authored always-draw, entered origins only (R1 masked it
        // elsewhere). No ML_MAPPED lines exist in E1M4+E1M5.
        if (line.alwaysDraw) return MaskDecision(true, DrawStyle.WALL, "ml-mapped-entered")

        // R9. Vista-only sighting is not knowledge.
        if (line.index in state.vistaSeenLines) return hide("vista-only")

        return hide("unseen")
    }

    /** Automap things exist only under IDDT-2, and even then stay
     *  origin/secret masked in a campaign profile. */
    fun thingVisible(origin: String, secret: String?, state: MaskState): Boolean {
        if (state.iddt < 2) return false
        if (!state.entered(origin)) return false
        if (secret != null && secret !in state.secretsEntered) return false
        return true
    }

    data class Extent(val x1: Int, val y1: Int, val x2: Int, val y2: Int)

    /**
     * Zoom/pan bounds from *revealed* lines only. Bounds from the whole
     * lump would leak the unentered former map's extent and direction
     * as empty space. Null when nothing is revealed (caller keeps the
     * follow-mode default scale).
     */
    fun automapBounds(
        lines: List<TaggedLine>,
        extents: Map<Int, Extent>,
        state: MaskState,
        margin: Int = 256,
    ): Extent? {
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE; var maxY = Int.MIN_VALUE
        var any = false
        for (line in lines) {
            if (!visible(line, state).draw) continue
            val e = extents[line.index] ?: continue
            any = true
            minX = minOf(minX, e.x1, e.x2); maxX = maxOf(maxX, e.x1, e.x2)
            minY = minOf(minY, e.y1, e.y2); maxY = maxOf(maxY, e.y1, e.y2)
        }
        if (!any) return null
        return Extent(minX - margin, minY - margin, maxX + margin, maxY + margin)
    }

    /**
     * Bake-time origin/secret tagging for one former map. Secret
     * sectors are supplied by the caller (vanilla special 9, plus Boom
     * generalized secret when active -- same test as
     * `Simulator.totalSecrets`); tags are derived from which sectors a
     * line borders, never from ML_SECRET. [indexOffset] is the line's
     * base index in the merged lump.
     */
    fun tagOrigin(
        map: MapData,
        origin: String,
        indexOffset: Int = 0,
        secretSectors: Set<Int> = map.sectors.indices
            .filter { map.sectors[it].special == 9 }.toSet(),
    ): List<TaggedLine> {
        fun sectorOf(side: Int): Int =
            map.sidedefs.getOrNull(side)?.sector ?: -1
        return map.linedefs.mapIndexed { i, def ->
            val a = sectorOf(def.side0)
            val b = if (def.side1 >= 0) sectorOf(def.side1) else -1
            val inA = a in secretSectors
            val inB = b in secretSectors
            val bounds = mutableSetOf<String>()
            val interiors = mutableSetOf<String>()
            when {
                inA && inB && a != b -> {
                    bounds += "$origin:S$a"; bounds += "$origin:S$b"
                }
                inA && inB -> interiors += "$origin:S$a"
                // One-sided line whose only side is the secret sector
                // is interior, not boundary (Round-1 spec section 3).
                inA && def.side1 < 0 -> interiors += "$origin:S$a"
                inA -> bounds += "$origin:S$a"
                inB -> bounds += "$origin:S$b"
            }
            TaggedLine(
                index = indexOffset + i, origin = origin, flags = def.flags,
                boundsSecrets = bounds, secretInteriors = interiors,
            )
        }
    }
}

/** A seam into, inside, or out of a cluster, as the bake must honour it. */
data class ClusterSeam(
    val src: String,
    val dst: String,
    /** mainline | secret | secret-return | skip | chapter | bridge */
    val kind: String,
    val physical: Boolean,
    val vista: Boolean = false,
    /** sky-landmark | secret | master | community */
    val vistaTarget: String = "sky-landmark",
    val soundBlocked: Boolean = true,
    val rejectHonest: Boolean = true,
    val keyReset: Boolean = true,
    val checkpoint: Boolean = true,
    val spawnInSeam: Boolean = false,
) {
    val id: String get() = "SEAM:$src>$dst"
}

/**
 * The E1M1+E1M2+E1M3 cluster plan (Round 7 lane 04: the Op1 opening
 * cluster). This is the proven physical-stitch prototype (merged /
 * vista proven, Round-1 lane-02 PLAN section 2) finally expressed in
 * the same Kotlin plan form as every later cluster -- until now it
 * existed only as prose the E1M4+E1M5 plan referenced, with no
 * entry/crossing semantics, no automap factory, and no bake gates.
 *
 * Op1 route shape: spawn in E1M1 (no inbound seam -- this cluster is
 * the Operation entry), two physical grafts E1M1->E1M2->E1M3 (atlas
 * score 89 each, vista apertures to sky-landmark silhouette only,
 * R9), then TWO virtual exits out of E1M3 and no third: the skip
 * seam E1M3->E1M4 (vista sky-glimpse, the same seam object the
 * E1M4+E1M5 double rejoin enters through) and the secret seam
 * E1M3->E1M9 (no vista, never previewed, the same seam object the
 * E1M9 singleton enters through; its return E1M9->E1M4 rejoins the
 * next cluster). E1M9 is never co-resident with this cluster and
 * neither exit may be grafted: [validate] rejects both, and
 * [exitEligible] fails closed unless the player is actually in
 * E1M3, so no state earned earlier in the cluster (or leaked from
 * a foreign cluster's [MaskState]) can arm an exit early.
 *
 * Census grounding (aggregate counts only, plan_op1_op3.json, no
 * payload): E1M1 = 486 linedefs / 88 sectors, E1M2 = 1,033 / 200,
 * E1M3 = 1,026 / 177; cluster 2,545 linedefs, 465 sectors. NOT in
 * the available metadata, therefore NOT asserted: per-origin secret
 * counts ([secretSectorsByOrigin] null = UNVERIFIED, so the Op1
 * secret denominator stays open in [Op1StitchPlan] rather than
 * being back-derived), computer-area-map placement, flag census,
 * key placement, and shelf extents (span 0 = unmeasured, span gate
 * inert until bake). Secret tags must still be derived from sector
 * specials at bake time, never from ML_SECRET.
 */
object E1M1E1M3Cluster {
    val origins = listOf("E1M1", "E1M2", "E1M3")
    const val LINEDEFS = 2545 // 486 + 1033 + 1026, census
    const val SECTORS = 465 // 88 + 200 + 177
    val linedefsByOrigin = mapOf("E1M1" to 486, "E1M2" to 1033, "E1M3" to 1026)
    val sectorsByOrigin = mapOf("E1M1" to 88, "E1M2" to 200, "E1M3" to 177)
    /** Per-origin secret census UNVERIFIED in available metadata:
     *  null, not empty/zero -- zero would assert "no secrets". */
    val secretSectorsByOrigin: Map<String, Int>? = null
    /** Computer-map placement UNVERIFIED: null, not empty. */
    val computerMapOrigins: Set<String>? = null
    /** Shelf span UNVERIFIED (prototype extents not in metadata). */
    const val SHELF_SPAN_X = 0
    const val SHELF_SPAN_Y = 0

    val internalSeams = listOf(
        ClusterSeam("E1M1", "E1M2", kind = "mainline", physical = true, vista = true),
        ClusterSeam("E1M2", "E1M3", kind = "mainline", physical = true, vista = true),
    )
    /** Skip exit: same seam object [E1M4E1M5Cluster] enters through,
     *  so the two plans cannot drift. Virtual, sky vista only. */
    val skipExitSeam = E1M4E1M5Cluster.entrySeams.first { it.kind == "skip" }
    /** Secret exit: same seam object the E1M9 singleton enters
     *  through. Virtual, NO vista -- a secret is never previewed. */
    val secretExitSeam = E1M8E1M9Plan.E1M9Secret.entrySeam
    val exitSeams = listOf(skipExitSeam, secretExitSeam)
    val seams = internalSeams + exitSeams

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry/crossing, first or repeat. At
         *  spawn entry this is the Operation-start reset. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint. */
        val checkpointArmed: Boolean,
    )

    /**
     * Spawn entry into the Operation (no inbound seam exists).
     * The caller supplies a FRESH [MaskState]; a state carrying any
     * foreign origin/computer-map/secret knowledge (e.g. a previous
     * Operation's or the E1M9 singleton's state passed by mistake)
     * is refused whole -- returns null and mutates nothing -- rather
     * than silently importing reveal state across a hard break.
     * Idempotent on repeat entry (death-restore to Op entry):
     * reveal state and the original checkpoint are preserved, keys
     * still reset.
     */
    fun enterCluster(
        state: MaskState,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        val foreign = state.originState.keys.any { it !in origins } ||
            (state.currentOrigin.isNotEmpty() && state.currentOrigin !in origins) ||
            state.computerMapOrigins.any { it !in origins } ||
            state.secretsEntered.any { it.substringBefore(':') !in origins } ||
            state.secretsCredited.any { it.substringBefore(':') !in origins }
        if (foreign) return null
        val first = state.enterOrigin("E1M1")
        return EntryResult(
            firstEntry = first,
            keyReset = true,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * Cross one internal graft seam. Legal only from an entered
     * source origin, so E1M3 reveal state can never be armed from
     * E1M1 by skipping E1M2 (R1 keeps it hidden until its own
     * crossing). Keys reset on every crossing; destination
     * checkpoint arms only on first entry to that origin.
     * Backtracking is a plain [MaskState.enterOrigin] by the host.
     * Returns null for a non-internal seam or an unentered source.
     */
    fun crossInternalSeam(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via !in internalSeams) return null
        if (!state.entered(via.src)) return null
        state.approachSeam(via.id)
        val first = state.enterOrigin(via.dst)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * May the player leave the cluster through [via] right now?
     * Both exits live in E1M3, so eligibility requires E1M3 entered
     * AND current: having visited E1M3 and backtracked to E1M2 does
     * not arm either exit, and no other seam (internal, chapter,
     * a grafted variant of either exit) is ever eligible. Pure
     * query -- entering the destination is the destination plan's
     * call on ITS fresh/cluster state ([E1M4E1M5Cluster.enterCluster]
     * double rejoin, [E1M8E1M9Plan.enterSingleton] for E1M9), so
     * this cluster's reveal state cannot leak across either seam.
     */
    fun exitEligible(state: MaskState, via: ClusterSeam): Boolean =
        via in exitSeams && state.currentOrigin == "E1M3" && state.entered("E1M3")

    /** Bake gates for this cluster as planned. Empty = may bake
     *  (span gate inert while extents are unmeasured, see above). */
    fun validate(): List<String> = ClusterPlan.validate(
        origins = origins, linedefs = LINEDEFS,
        shelfSpanX = SHELF_SPAN_X, shelfSpanY = SHELF_SPAN_Y,
        seams = seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )
}

/**
 * The E1M4+E1M5 cluster plan (first new cluster beyond the proven
 * E1M1+E1M2+E1M3 prototype). Entry is a double rejoin: the skip seam
 * E1M3->E1M4 and the secret return E1M9->E1M4 are both virtual, both
 * reset keys, and both arm the same entry checkpoint idempotently --
 * whichever path the player took, cluster reveal state starts identical
 * and neither entry clobbers the other's checkpoint. The internal seam
 * E1M4->E1M5 is the physical graft (atlas score 89); E1M5->E1M6 is a
 * chapter break, virtual out. Both former maps hold blue and yellow
 * keys, so key reset on the internal seam is load-bearing, not ritual.
 */
object E1M4E1M5Cluster {
    val origins = listOf("E1M4", "E1M5")
    const val LINEDEFS = 1655 // 830 + 825, census-verified
    const val SECTORS = 282 // 139 + 143
    const val SECRET_SECTORS = 12 // 3 (E1M4) + 9 (E1M5): credit denominator
    const val SHELF_SPAN_X = 8200 // widths + 512 void, census extents
    const val SHELF_SPAN_Y = 3232
    /** Census: the cluster's only computer area map sits in E1M5, so
     *  R7 scoping is felt as "reveals E1M5, not the E1M4 remainder". */
    val computerMapOrigins = setOf("E1M5")

    val entrySeams = listOf(
        ClusterSeam("E1M3", "E1M4", kind = "skip", physical = false, vista = true),
        ClusterSeam("E1M9", "E1M4", kind = "secret-return", physical = false, vista = false),
    )
    val internalSeam =
        ClusterSeam("E1M4", "E1M5", kind = "mainline", physical = true, vista = true)
    val exitSeam =
        ClusterSeam("E1M5", "E1M6", kind = "chapter", physical = false, vista = true)
    val seams = entrySeams + internalSeam + exitSeam

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint; a repeat
         *  entry must not clobber the snapshot already taken. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter the cluster via either rejoin seam. Idempotent: a repeat
     * entry (backtrack, death-restore re-entry) preserves all reveal
     * state and the original checkpoint, but still resets keys.
     * Returns null for a seam that is not a legal entry.
     */
    fun enterCluster(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via !in entrySeams) return null
        val first = state.enterOrigin("E1M4")
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Bake gates for this cluster as planned. Empty = may bake. */
    fun validate(): List<String> = ClusterPlan.validate(
        origins = origins, linedefs = LINEDEFS,
        shelfSpanX = SHELF_SPAN_X, shelfSpanY = SHELF_SPAN_Y,
        seams = seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )
}

/**
 * The E1M6+E1M7 cluster plan (Round 3 lane 04: next physical cluster
 * beyond E1M4+E1M5, plan-driven from the Round-1 Op1 seam table).
 * Entry is a single chapter seam E1M5->E1M6, virtual with a vista
 * (sky-landmark preview of the next chapter, maps nothing: R9). The
 * internal seam E1M6->E1M7 is the physical graft (atlas score 89,
 * vista aperture). Exit E1M7->E1M8 is a boss-exit break: virtual,
 * NO vista -- the boss arena is never grafted and never previewed
 * ([ClusterPlan.validate] rejects both).
 *
 * Census grounding (aggregate counts only, private vault, lane census
 * tool): E1M6 = 1,352 linedefs / 250 sectors / 4 secret sectors,
 * E1M7 = 958 / 170 / 4; cluster 2,310 linedefs, 420 sectors, 8
 * secrets (credit denominator). Shelf span with the 512-unit void is
 * 10,320 x 4,768, far inside the int16 span. Unlike E1M4+E1M5, BOTH
 * origins hold a computer area map, so R7 origin scoping is
 * load-bearing in both directions and the two pickups accumulate
 * independently. Both origins also hold all three card keys, so key
 * reset on the internal seam is what stops E1M6 keys trivialising
 * every E1M7 lock. 51 lines carry ML_SECRET but only 6 bound a secret
 * sector (45 disguise ordinary doors/passages, 0 on an interior), so
 * secret tags again MUST come from sector specials: 20 boundary and
 * 26 interior lines are invisible to flag-based tagging. ML_DONTDRAW
 * exists in both origins (9 + 11); ML_MAPPED in neither; no line
 * bounds two secret sectors. Max authored tag is 15 (E1M6) / 14
 * (E1M7), so +1000 renumber blocks cannot collide.
 */
object E1M6E1M7Cluster {
    val origins = listOf("E1M6", "E1M7")
    const val LINEDEFS = 2310 // 1352 + 958, census-verified
    const val SECTORS = 420 // 250 + 170
    const val SECRET_SECTORS = 8 // 4 (E1M6) + 4 (E1M7): credit denominator
    const val SHELF_SPAN_X = 10320 // widths + 512 void, census extents
    const val SHELF_SPAN_Y = 4768
    /** Census: one computer area map in EACH origin (unlike the
     *  E1M5-only cluster before it), so neither pickup may grey-reveal
     *  the other origin and both pickups are independently scoped. */
    val computerMapOrigins = setOf("E1M6", "E1M7")

    val entrySeam =
        ClusterSeam("E1M5", "E1M6", kind = "chapter", physical = false, vista = true)
    val internalSeam =
        ClusterSeam("E1M6", "E1M7", kind = "mainline", physical = true, vista = true)
    /** Boss-exit break: virtual, no vista. E1M8 is never in [origins]. */
    val exitSeam =
        ClusterSeam("E1M7", "E1M8", kind = "boss-exit", physical = false, vista = false)
    val seams = listOf(entrySeam, internalSeam, exitSeam)

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint; a repeat
         *  entry must not clobber the snapshot already taken. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter the cluster via the chapter seam. The caller supplies a
     * FRESH [MaskState] for the new cluster: reveal state, computer-map
     * scope, and secret credit from E1M4+E1M5 must not carry across a
     * chapter break. Idempotent on repeat entry (backtrack,
     * death-restore): reveal state and the original checkpoint are
     * preserved, keys still reset. Returns null for any seam that is
     * not the legal entry (internal seam, boss exit, secret seams).
     */
    fun enterCluster(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via != entrySeam) return null
        val first = state.enterOrigin("E1M6")
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }
}

/**
 * The E1M8 + E1M9 plan (Round 4 lane 06). Deliberately NOT a physical
 * cluster: the two maps are the two hard-break archetypes of the Op1/Op2
 * plan and grafting them to anything -- including each other -- is a
 * bake-gate failure, not a cluster option.
 *
 * - E1M9 is the secret map: VIRTUAL-ONLY, never present in a stitched
 *   lump (Round-1 lane-02 PLAN section 2). Entry E1M3->E1M9 (secret)
 *   and return E1M9->E1M4 (secret-return) are both virtual, neither
 *   carries a vista (a secret is never previewed), and the return arms
 *   the E1M4+E1M5 double-rejoin checkpoint idempotently via
 *   [E1M4E1M5Cluster.enterCluster]. Masking still applies inside the
 *   singleton lump: its 2 secret sectors are R4/R5-masked, and a
 *   computer area map picked up there (presence UNVERIFIED in the
 *   available metadata) would scope to E1M9 only, never to E1M3/E1M4.
 * - E1M8 is the boss singleton: boss-death exit, no exit line, inbound
 *   graft demoted to a virtual chamber (decision D2 default; the
 *   maximal E1M7->E1M8 graft stays a Glenn call, not this lane's).
 *   Entry is the existing [E1M6E1M7Cluster.exitSeam] (boss-exit,
 *   virtual, no vista -- the arena is never previewed); exit
 *   E1M8->E2M1 is the bridge airlock (virtual, vista to next-world
 *   sky-landmark only, maps nothing: R9). Its 1 secret sector is
 *   R4/R5-masked like any other; boss-death progression never depends
 *   on automap state (masking is cosmetic, playsim untouched).
 *
 * Census grounding (aggregate counts only, Ops01-08 census table /
 * plan_op1_op3.json, no payload): E1M8 = 333 linedefs / 74 sectors /
 * 1 secret sector / no keys; E1M9 = 653 / 147 / 2 secret sectors /
 * blue+red+yellow cards (so key reset on BOTH E1M9 seams is
 * load-bearing: E1M9 keys must not carry into E1M4, whose locks they
 * would trivialise, and E1M3 keys must not carry in). Flag-level
 * census (ML_SECRET / ML_DONTDRAW / ML_MAPPED counts, boundary vs
 * interior split, computer-map presence, shelf extents) is NOT in the
 * available vault metadata for these two maps and is therefore not
 * asserted here; Freedoom1 E1M8/E1M9 are different authored maps
 * (930/97 and 1,935/297) and their counts must not be substituted.
 * Singleton lumps need no shelf span; span constants stay 0 until a
 * bake measures extents, and [validate] passes 0-span singletons.
 */
object E1M8E1M9Plan {
    /** The two origins are never co-resident; this list is the roster
     *  of hard-break singletons, not a cluster's origin list. */
    val singletonOrigins = listOf("E1M8", "E1M9")

    object E1M9Secret {
        val origins = listOf("E1M9")
        const val LINEDEFS = 653
        const val SECTORS = 147
        const val SECRET_SECTORS = 2 // credit denominator contribution
        val entrySeam = ClusterSeam(
            "E1M3", "E1M9", kind = "secret", physical = false, vista = false,
        )
        val exitSeam = ClusterSeam(
            "E1M9", "E1M4", kind = "secret-return", physical = false, vista = false,
        )
        val seams = listOf(entrySeam, exitSeam)
    }

    object E1M8Boss {
        val origins = listOf("E1M8")
        const val LINEDEFS = 333
        const val SECTORS = 74
        const val SECRET_SECTORS = 1
        /** Same seam object the E1M6+E1M7 cluster exits through: one
         *  definition, so the two plans cannot drift apart. */
        val entrySeam = E1M6E1M7Cluster.exitSeam
        val exitSeam = ClusterSeam(
            "E1M8", "E2M1", kind = "bridge", physical = false, vista = true,
        )
        val seams = listOf(entrySeam, exitSeam)
    }

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter a hard-break singleton via its legal entry seam. The
     * caller supplies a FRESH [MaskState]: reveal/computer-map/secret
     * state from the host cluster (E1M1-E1M3 for E1M9, E1M6+E1M7 for
     * E1M8) must not carry across a virtual seam, and nothing earned
     * inside may leak back out (the E1M9->E1M4 return re-enters
     * through [E1M4E1M5Cluster.enterCluster] on that cluster's state).
     * Idempotent on repeat entry. Returns null for any other seam --
     * in particular there is no legal E1M8<->E1M9 seam in either
     * direction, physical or virtual.
     */
    fun enterSingleton(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        val origin = when (via) {
            E1M9Secret.entrySeam -> "E1M9"
            E1M8Boss.entrySeam -> "E1M8"
            else -> return null
        }
        val first = state.enterOrigin(origin)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Bake gates for both singletons as planned. Empty = may bake. */
    fun validate(): List<String> =
        ClusterPlan.validate(
            origins = E1M9Secret.origins, linedefs = E1M9Secret.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0, seams = E1M9Secret.seams,
            secretMaps = setOf("E1M9"), bossExitMaps = setOf("E1M8"),
        ) + ClusterPlan.validate(
            origins = E1M8Boss.origins, linedefs = E1M8Boss.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0, seams = E1M8Boss.seams,
            secretMaps = setOf("E1M9"), bossExitMaps = setOf("E1M8"),
        )
}


/**
 * The merged Op1 mainline cluster (Round 49; Glenn 22 Dec 2026
 * lifted H-SKIP): E1M1+E1M2+E1M3+E1M4+E1M5 in one cluster,
 * joined by the E1M3->E1M4 skip hallway (exit switch wall cut,
 * blast door, descending stairs -- hallway geometry measured
 * 22 Dec 2026: 64u horizontal exit wall, headroom 72, floor
 * 144->0, 6 stair rects at 24). The secret leg stays virtual:
 * E1M3->E1M9 secret exit and E1M9->E1M4 secret return are
 * hard breaks, E1M9 is a singleton never co-resident, and the
 * return arrival into E1M4 is virtual so E1M4 has exactly one
 * physical arrival (the hallway) -- no double-arrival.
 * Secret advance stays once-only through the campaign leg
 * table (E1M3 secret -> E1M9 -> E1M4; normal E1M3 -> E1M4
 * hallway); [enterViaSecretReturn] is idempotent and arms
 * the E1M4 checkpoint at most once however the player
 * arrived first.
 *
 * Census grounding (aggregate counts only, sums of the two
 * sub-cluster censuses): 2,545 + 1,655 = 4,200 linedefs,
 * 465 + 282 = 747 sectors before connective geometry.
 * E1M4+E1M5 secret sectors 12 census-verified; E1M1-E1M3
 * secret census still UNVERIFIED ([secretSectorsByOrigin]
 * null). Shelf span unmeasured for the merged lump in
 * this repo (row width 23,848u incl. 4x512 gaps; Glenn
 * 22 Dec 18:09 CST, Claude-verified on its own copy:
 * BLOCKMAP ~25,400 words five maps one row before
 * hallways, no folded layout needed) -- span stays
 * 0 = unmeasured here, never asserted.
 *
 * Honest limit / division of labor (Glenn 22 Dec 18:09
 * CST): this is the cluster/routing definition only.
 * Claude builds the actual merged map on its own copy;
 * no geometry bake or merged-map payload in this repo,
 * hallway placements come later to copy in. Mid-cluster
 * secret-exit machinery (an internal origin's secret
 * exit must stay live as a virtual seam trigger instead
 * of going inert) is part of that proof.
 * Until then runtime preparation still bakes/routes the
 * [E1M1E1M3Cluster] + [E1M4E1M5Cluster] sub-units, whose
 * plans remain valid; routing play into a merged lump
 * before that proof would destroy the secret route.
 */
object E1M1E1M5Cluster {
    val origins = listOf("E1M1", "E1M2", "E1M3", "E1M4", "E1M5")
    const val LINEDEFS = 4200 // 2545 + 1655, census sums
    const val SECTORS = 747 // 465 + 282
    /** Census-verified secret sectors (E1M4+E1M5 only). */
    const val KNOWN_SECRET_SECTORS = 12
    val secretSectorsByOrigin: Map<String, Int>? = null
    const val SHELF_SPAN_X = 0 // unmeasured, see above
    const val SHELF_SPAN_Y = 0

    /** Skip hallway: physical mainline join (R49). Distinct
     *  from the sub-unit plans' virtual skip entry object,
     *  which stays correct for the unmerged bake. */
    val skipSeam = ClusterSeam(
        "E1M3", "E1M4", kind = "skip", physical = true, vista = true,
    )
    val internalSeams = E1M1E1M3Cluster.internalSeams +
        listOf(skipSeam, E1M4E1M5Cluster.internalSeam)
    /** Secret exit: virtual, NO vista, never previewed. */
    val secretExitSeam = E1M8E1M9Plan.E1M9Secret.entrySeam
    /** Secret return: virtual arrival into E1M4. */
    val secretReturnSeam = E1M8E1M9Plan.E1M9Secret.exitSeam
    val exitSeam = E1M4E1M5Cluster.exitSeam
    val seams = internalSeams +
        listOf(secretExitSeam, secretReturnSeam, exitSeam)

    data class EntryResult(
        val firstEntry: Boolean,
        val keyReset: Boolean,
        val checkpointArmed: Boolean,
    )

    private fun foreign(state: MaskState): Boolean =
        state.originState.keys.any { it !in origins } ||
            (state.currentOrigin.isNotEmpty() &&
                state.currentOrigin !in origins) ||
            state.computerMapOrigins.any { it !in origins } ||
            state.secretsEntered.any {
                it.substringBefore(':') !in origins
            } ||
            state.secretsCredited.any {
                it.substringBefore(':') !in origins
            }

    /** Spawn entry into the Operation. Foreign state (incl.
     *  any E1M9 singleton state) is refused whole. */
    fun enterCluster(
        state: MaskState,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (foreign(state)) return null
        val first = state.enterOrigin("E1M1")
        return EntryResult(
            firstEntry = first,
            keyReset = true,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Cross one internal seam (incl. the skip hallway).
     *  Sequential: legal only from an entered source. */
    fun crossInternalSeam(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via !in internalSeams) return null
        if (!state.entered(via.src)) return null
        state.approachSeam(via.id)
        val first = state.enterOrigin(via.dst)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Secret exit arms only while actually in E1M3. */
    fun secretExitEligible(state: MaskState): Boolean =
        state.currentOrigin == "E1M3" && state.entered("E1M3")

    /**
     * Virtual return arrival into E1M4 after E1M9. The
     * caller passes THIS cluster's state (never the E1M9
     * singleton's -- foreign state is refused). Idempotent:
     * if E1M4 was already entered via the hallway, reveal
     * state and the original checkpoint stand, keys still
     * reset -- exactly one E1M4 checkpoint however the
     * player arrived, no double-arrival.
     */
    fun enterViaSecretReturn(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via != secretReturnSeam) return null
        if (foreign(state)) return null
        val first = state.enterOrigin("E1M4")
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Chapter exit arms only while actually in E1M5. */
    fun chapterExitEligible(state: MaskState): Boolean =
        state.currentOrigin == "E1M5" && state.entered("E1M5")

    /** Bake gates for the merged cluster as planned. Empty
     *  = plan-valid; the lump bake itself is not claimed. */
    fun validate(): List<String> = ClusterPlan.validate(
        origins = origins, linedefs = LINEDEFS,
        shelfSpanX = SHELF_SPAN_X, shelfSpanY = SHELF_SPAN_Y,
        seams = seams,
        secretMaps = setOf("E1M9"),
        bossExitMaps = setOf("E1M8"),
    )
}

/**
 * The whole Op1 stitch plan (Round 7 lane 04; Round 49 merged
 * mainline): Operation 1 is the [E1M1E1M5Cluster] mainline
 * E1M1->E1M2->E1M3->E1M4->E1M5 (skip hallway physical, H-SKIP
 * lifted by Glenn 22 Dec 2026) plus the E1M9 secret singleton
 * (virtual-only, never co-resident; secret leg E1M3->E1M9 and
 * return E1M9->E1M4 hard breaks), chapter out E1M5->E1M6 into
 * Op2. Two units. Runtime bake still prepares the opening +
 * rejoin sub-units until the hallway bake proof (see
 * [E1M1E1M5Cluster]); this object is the aggregate gate the
 * per-cluster plans cannot express alone: roster exactness (every
 * Op1 map in exactly one unit, E1M6/E1M8 not smuggled in), route
 * continuity (each leg of the route is a seam some unit declares,
 * object-identical where two units share a seam), and secret
 * denominator honesty (E1M4+E1M5 12 + E1M9 2 are census-verified;
 * E1M1-E1M3 is UNVERIFIED, so [secretDenominator] is null rather
 * than a back-derived total presented as census).
 */
object Op1StitchPlan {
    /** Bake units in route order; each is one merged lump (or the
     *  virtual-only singleton lump). */
    val units: List<List<String>> = listOf(
        E1M1E1M5Cluster.origins,
        E1M8E1M9Plan.E1M9Secret.origins,
    )
    /** Every map Op1 touches, route order (secret branch inline). */
    val roster = listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5")
    /** Route legs in play order; shared seams are the same objects
     *  the neighbouring units declare (asserted in tests). */
    val routeSeams: List<ClusterSeam> =
        E1M1E1M5Cluster.internalSeams +
            listOf(
                E1M1E1M5Cluster.secretExitSeam,
                E1M1E1M5Cluster.secretReturnSeam,
                E1M1E1M5Cluster.exitSeam,
            )
    /** Census-verified secret sectors: E1M4+E1M5 (12) + E1M9 (2). */
    const val KNOWN_SECRET_SECTORS = 14
    /** Origins whose secret census is UNVERIFIED; denominator open. */
    val unverifiedSecretOrigins = E1M1E1M3Cluster.origins
    /** Full Op1 secret denominator: null until E1M1-E1M3 is censused
     *  from the vault. Never back-derive it from a remembered total. */
    val secretDenominator: Int? = null

    /**
     * Aggregate plan gates. Empty = Op1 plan-valid as merged
     * mainline + secret singleton (lump bake not claimed).
     * Fails closed on: any unit gate, a roster map missing or in
     * two units, a foreign map in any unit, a route leg no unit
     * declares, a physical or vista-bearing secret leg, or a
     * physical chapter leg. A physical skip leg is the R49
     * hallway and is allowed.
     */
    fun validate(): List<String> {
        val errs = mutableListOf<String>()
        errs += E1M1E1M5Cluster.validate()
        // Only the E1M9 half of the hard-break plan belongs to Op1;
        // E1M8 is Op2's boss singleton and must not enter this gate.
        errs += ClusterPlan.validate(
            origins = E1M8E1M9Plan.E1M9Secret.origins,
            linedefs = E1M8E1M9Plan.E1M9Secret.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = E1M8E1M9Plan.E1M9Secret.seams,
            secretMaps = setOf("E1M9"), bossExitMaps = setOf("E1M8"),
        )
        val flat = units.flatten()
        for (map in roster) {
            val n = flat.count { it == map }
            if (n != 1) errs += "OP1: roster map $map in $n bake units (want 1)"
        }
        for (map in flat) {
            if (map !in roster) errs += "OP1: foreign map $map in a bake unit"
        }
        val declared = (
            E1M1E1M5Cluster.seams + E1M8E1M9Plan.E1M9Secret.seams
            ).toSet()
        for (leg in routeSeams) {
            if (leg !in declared) {
                errs += "OP1: route leg ${leg.src}->${leg.dst} declared by no unit"
            }
            if (leg.kind in setOf("secret", "secret-return") &&
                (leg.physical || leg.vista)
            ) {
                errs += "OP1: secret leg ${leg.src}->${leg.dst} physical/vista"
            }
            if (leg.kind == "chapter" && leg.physical) {
                errs += "OP1: ${leg.kind} leg ${leg.src}->${leg.dst} grafted"
            }
        }
        return errs
    }
}

/**
 * The E2M1+E2M2+E2M3+E2M4 cluster plan (Round 5 lane 05: next Op2
 * cluster, Ops01-08 Op2 cluster B). Op2 is the bridge Operation
 * E1M6->E1M7->E1M8->E2M1->E2M2->E2M3->E2M4; its first half is
 * already planned (E1M6+E1M7 graft, E1M8 boss singleton), so this
 * four-origin graft is the remaining Op2 stitch work. It is the
 * first cluster with more than two origins and more than one
 * internal seam, which is what [crossInternalSeam] exists for:
 * internal crossings are sequential (a seam may only be crossed
 * from an entered source origin), so reveal state can never skip
 * an origin, while backtracking into a visited origin stays a
 * plain [MaskState.enterOrigin] by the host.
 *
 * Seams (Ops01-08 seam table / plan_op1_op3.json): entry
 * E1M8->E2M1 is the bridge airlock, virtual with the widest vista
 * (next-world sky-landmark, maps nothing: R9) -- the same seam
 * object [E1M8E1M9Plan.E1M8Boss] exits through, so the boss plan
 * and this cluster cannot drift. The three internal seams are
 * physical grafts (atlas score 81 each, blast-door, vista slit to
 * sky/landmark silhouette only; demote to virtual chamber on gate
 * failure, per Ops). Exit E2M4->E2M5 is a chapter break into Op3,
 * virtual with a sky-landmark vista: E2M5 is the secret *host*,
 * not a secret map, but the vista still shows sky only and never
 * previews its secret route (E2M5->E2M9 stays virtual, no vista,
 * in the Op3 plan). No secret map exists anywhere in Op2, and
 * neither E2M9 (secret) nor E2M8 (boss) is adjacent to this
 * cluster; [validate] passes both as hard-break guards anyway.
 *
 * Census grounding (aggregate counts only, Ops01-08 per-map table,
 * no payload): E2M1 = 415 linedefs / 92 sectors / 4 secret
 * sectors, E2M2 = 1,610 / 245 / 12, E2M3 = 953 / 128 / 6,
 * E2M4 = 1,117 / 205 / 10; cluster 4,095 linedefs, 670 sectors,
 * 32 secrets. With E1M6+E1M7+E1M8 (4+4+1) that is the Op2 secret
 * denominator 41, all in-map secrets. Keys: blue card in EVERY
 * origin (E2M1 blue+red, E2M2 blue+red+yellow, E2M3 blue,
 * E2M4 blue+yellow), so key reset on every internal seam is
 * load-bearing, not ritual -- carried blue would trivialise the
 * next origin's locks three times over.
 *
 * Not in the available metadata, therefore NOT asserted here:
 * flag-level census (ML_SECRET / ML_DONTDRAW / ML_MAPPED counts,
 * secret boundary-vs-interior split), computer-area-map presence
 * per origin ([computerMapOrigins] is null = UNVERIFIED, not
 * "none"; R7 scoping is correct for any placement), shelf-pack
 * extents (span constants stay 0 until a bake measures them, and
 * [validate] passes a 0 span), and max authored tag. Secret tags
 * must still be derived from sector specials at bake time, never
 * from ML_SECRET, exactly as in the E1 clusters.
 */
object E2M1E2M4Cluster {
    val origins = listOf("E2M1", "E2M2", "E2M3", "E2M4")
    const val LINEDEFS = 4095 // 415 + 1610 + 953 + 1117, census
    const val SECTORS = 670 // 92 + 245 + 128 + 205
    const val SECRET_SECTORS = 32 // 4 + 12 + 6 + 10: Op2 share of /41
    val linedefsByOrigin = mapOf(
        "E2M1" to 415, "E2M2" to 1610, "E2M3" to 953, "E2M4" to 1117,
    )
    val sectorsByOrigin = mapOf(
        "E2M1" to 92, "E2M2" to 245, "E2M3" to 128, "E2M4" to 205,
    )
    val secretSectorsByOrigin = mapOf(
        "E2M1" to 4, "E2M2" to 12, "E2M3" to 6, "E2M4" to 10,
    )
    /** Shelf span UNVERIFIED (no extents in available metadata);
     *  0 = unmeasured, the int16 span gate stays inert until bake. */
    const val SHELF_SPAN_X = 0
    const val SHELF_SPAN_Y = 0
    /** Computer-map placement UNVERIFIED in available metadata:
     *  null, not empty -- empty would assert "none present". */
    val computerMapOrigins: Set<String>? = null

    /** Same seam object the E1M8 boss singleton exits through. */
    val entrySeam = E1M8E1M9Plan.E1M8Boss.exitSeam
    val internalSeams = listOf(
        ClusterSeam("E2M1", "E2M2", kind = "mainline", physical = true, vista = true),
        ClusterSeam("E2M2", "E2M3", kind = "mainline", physical = true, vista = true),
        ClusterSeam("E2M3", "E2M4", kind = "mainline", physical = true, vista = true),
    )
    /** Chapter break into Op3 (E2M5 secret host): virtual, vista
     *  to sky-landmark only, never the secret route. */
    val exitSeam =
        ClusterSeam("E2M4", "E2M5", kind = "chapter", physical = false, vista = true)
    val seams = listOf(entrySeam) + internalSeams + exitSeam

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry/crossing, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint; a repeat
         *  entry must not clobber the snapshot already taken. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter the cluster via the bridge seam. The caller supplies a
     * FRESH [MaskState]: reveal/computer-map/secret state from
     * E1M8 (and the whole E1 half of Op2) must not carry across
     * the bridge airlock. Idempotent on repeat entry (backtrack,
     * death-restore): reveal state and the original checkpoint
     * are preserved, keys still reset. Returns null for any seam
     * that is not the legal entry (internal seams, chapter exit,
     * a physical bridge graft).
     */
    fun enterCluster(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via != entrySeam) return null
        val first = state.enterOrigin("E2M1")
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * Cross one internal graft seam into the next origin. Legal
     * only from an entered source origin, so origins are revealed
     * strictly in cluster order and no crossing can skip E2M2/E2M3
     * reveal state (R1 keeps every later origin hidden until its
     * own crossing). Approaching the threshold is recorded here
     * (R2 connector lines draw from the crossing on; the host may
     * approach earlier via seam-approach sectors). Keys reset on
     * every crossing, repeat included; the destination checkpoint
     * arms only on first entry to that origin. Backtracking into
     * a visited origin is not a seam crossing: the host calls
     * [MaskState.enterOrigin] directly and no key reset fires.
     * Returns null for a non-internal seam or an unentered source.
     */
    fun crossInternalSeam(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via !in internalSeams) return null
        if (!state.entered(via.src)) return null
        state.approachSeam(via.id)
        val first = state.enterOrigin(via.dst)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Bake gates for this cluster as planned. Empty = may bake
     *  (span gate inert while extents are unmeasured, see above). */
    fun validate(): List<String> = ClusterPlan.validate(
        origins = origins, linedefs = LINEDEFS,
        shelfSpanX = SHELF_SPAN_X, shelfSpanY = SHELF_SPAN_Y,
        seams = seams,
        secretMaps = setOf("E1M9", "E2M9"),
        bossExitMaps = setOf("E1M8", "E2M8"),
    )
}

/**
 * The E2M6+E2M7 cluster plan (Round 25 lane 01: the Op3 graft,
 * stitch plan CLUSTER E2M6+E2M7). Op3 route shape: E2M5 secret-host
 * singleton -> (skip E2M5->E2M6, or secret E2M5->E2M9 then
 * secret-return E2M9->E2M6) -> this graft -> boss-exit break
 * E2M7->E2M8 -> E2M8 boss singleton. E2M5 alone is structural, not
 * a demotion (stitch PLAN): both its exits are virtual, so there
 * is nothing legal to graft it to, and clustering E2M5+E2M6+E2M7
 * would make its authored secret exit inert at bake and destroy
 * the E2M9 route. Entry is therefore a double rejoin exactly like
 * [E1M4E1M5Cluster]: skip seam virtual with a sky-landmark vista,
 * secret-return virtual with NO vista, both key-reset, both arming
 * the same entry checkpoint idempotently. The internal seam
 * E2M6->E2M7 is the physical graft (atlas score 81, vista slit to
 * sky/landmark only; demote to virtual chamber on gate failure,
 * per Ops). Exit E2M7->E2M8 is a boss-exit break: virtual, NO
 * vista -- the boss arena is never grafted and never previewed
 * ([ClusterPlan.validate] rejects both), mirroring E1M7->E1M8.
 *
 * Census grounding (aggregate counts only, plan_op1_op3.json /
 * stitch PLAN, no payload): E2M6 = 1,094 linedefs / 181 sectors,
 * E2M7 = 1,764 / 323; cluster 2,858 linedefs, 504 sectors. NOT in
 * the available metadata, therefore NOT asserted here: per-origin
 * secret-sector counts ([secretSectorsByOrigin] null = UNVERIFIED,
 * not zero), computer-area-map placement ([computerMapOrigins]
 * null), flag census, key placement, shelf extents (span 0 =
 * unmeasured, span gate inert until bake), and max authored tag.
 * Secret tags must still be derived from sector specials at bake
 * time, never from ML_SECRET, exactly as in the E1/E2M1-E2M4
 * clusters.
 */
object E2M6E2M7Cluster {
    val origins = listOf("E2M6", "E2M7")
    const val LINEDEFS = 2858 // 1094 + 1764, census
    const val SECTORS = 504 // 181 + 323
    val linedefsByOrigin = mapOf("E2M6" to 1094, "E2M7" to 1764)
    val sectorsByOrigin = mapOf("E2M6" to 181, "E2M7" to 323)
    /** Per-origin secret census UNVERIFIED in available metadata:
     *  null, not empty/zero -- zero would assert "no secrets". */
    val secretSectorsByOrigin: Map<String, Int>? = null
    /** Computer-map placement UNVERIFIED: null, not empty. */
    val computerMapOrigins: Set<String>? = null
    /** Shelf span UNVERIFIED (no extents in available metadata);
     *  0 = unmeasured, the int16 span gate stays inert until bake. */
    const val SHELF_SPAN_X = 0
    const val SHELF_SPAN_Y = 0

    /** Double-rejoin entry: skip (vista sky-glimpse) and
     *  secret-return (no vista). Same seam objects the E2M5 host
     *  and E2M9 secret singletons exit through
     *  ([E2M5E2M8E2M9Plan]), so the plans cannot drift. */
    val entrySeams = listOf(
        ClusterSeam("E2M5", "E2M6", kind = "skip", physical = false, vista = true),
        ClusterSeam("E2M9", "E2M6", kind = "secret-return", physical = false, vista = false),
    )
    val internalSeam =
        ClusterSeam("E2M6", "E2M7", kind = "mainline", physical = true, vista = true)
    /** Boss-exit break: virtual, no vista. E2M8 is never in [origins]. */
    val exitSeam =
        ClusterSeam("E2M7", "E2M8", kind = "boss-exit", physical = false, vista = false)
    val seams = entrySeams + internalSeam + exitSeam

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry/crossing, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint; a repeat
         *  entry must not clobber the snapshot already taken. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter the cluster via either rejoin seam. The caller supplies
     * a FRESH [MaskState]: reveal/computer-map/secret state from
     * the E2M5 host or E2M9 secret singleton must not carry across
     * either virtual seam. Idempotent on repeat entry (backtrack,
     * death-restore): reveal state and the original checkpoint are
     * preserved, keys still reset. Returns null for any seam that
     * is not a legal entry (internal seam, boss exit, the secret
     * seam into E2M9).
     */
    fun enterCluster(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via !in entrySeams) return null
        val first = state.enterOrigin("E2M6")
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * Cross the internal graft seam into E2M7. Legal only from an
     * entered E2M6, so E2M7 reveal state can never be armed by
     * skipping the first origin. Keys reset on every crossing,
     * repeat included; the E2M7 checkpoint arms only on first
     * entry. Backtracking into E2M6 is not a seam crossing: the
     * host calls [MaskState.enterOrigin] directly and no key
     * reset fires. Returns null for a non-internal seam or an
     * unentered source.
     */
    fun crossInternalSeam(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via != internalSeam) return null
        if (!state.entered(via.src)) return null
        state.approachSeam(via.id)
        val first = state.enterOrigin(via.dst)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * May the player leave through the boss-exit break right now?
     * Eligibility requires E2M7 entered AND current: having visited
     * E2M7 and backtracked to E2M6 does not arm the exit, and no
     * other seam (entry, internal, a grafted/vista variant of the
     * boss exit) is ever eligible. Pure query -- entering E2M8 is
     * the boss singleton plan's call on ITS fresh state
     * ([E2M5E2M8E2M9Plan.enterSingleton]), so this cluster's reveal
     * state cannot leak into the arena.
     */
    fun exitEligible(state: MaskState, via: ClusterSeam): Boolean =
        via == exitSeam && state.currentOrigin == "E2M7" &&
            state.entered("E2M7")

    /** Bake gates for this cluster as planned. Empty = may bake
     *  (span gate inert while extents are unmeasured, see above).
     *  Hard-break guards name both episodes' secret/boss pairs,
     *  exactly as [E2M1E2M4Cluster.validate] passes them. */
    fun validate(): List<String> = ClusterPlan.validate(
        origins = origins, linedefs = LINEDEFS,
        shelfSpanX = SHELF_SPAN_X, shelfSpanY = SHELF_SPAN_Y,
        seams = seams,
        secretMaps = setOf("E1M9", "E2M9"),
        bossExitMaps = setOf("E1M8", "E2M8"),
    )
}

/**
 * The E2M5 + E2M9 + E2M8 hard-break plan (Round 25 lane 01).
 * Deliberately NOT a physical cluster: the three maps are the
 * three hard-break archetypes around the Op3 graft and grafting
 * any of them to anything -- including each other, or E2M5 into
 * [E2M6E2M7Cluster] -- is a bake-gate failure, not a cluster
 * option.
 *
 * - E2M5 is the secret host singleton: entered by the chapter
 *   break E2M4->E2M5 (the same seam object [E2M1E2M4Cluster]
 *   exits through), exited by TWO virtual seams and no third:
 *   the skip E2M5->E2M6 (vista sky-glimpse) and the secret
 *   E2M5->E2M9 (no vista, never previewed). Both outs virtual is
 *   why it stands alone (stitch PLAN).
 * - E2M9 is the secret map: VIRTUAL-ONLY, never present in a
 *   stitched lump. Entry E2M5->E2M9 (secret) and return
 *   E2M9->E2M6 (secret-return) are both virtual, neither carries
 *   a vista, and the return arms the [E2M6E2M7Cluster] double-
 *   rejoin checkpoint idempotently via its enterCluster.
 * - E2M8 is the boss singleton: boss-death exit, inbound graft
 *   demoted to a virtual chamber (decision D2 default, as E1M8).
 *   Entry is the existing [E2M6E2M7Cluster.exitSeam] (boss-exit,
 *   virtual, no vista); exit E2M8->E3M1 is the bridge airlock
 *   (virtual, vista to next-world sky-landmark only, maps
 *   nothing: R9).
 *
 * Census grounding (aggregate counts only, plan_op1_op3.json /
 * stitch PLAN, no payload): E2M5 = 1,353 linedefs / 241 sectors,
 * E2M9 = 166 / 19, E2M8 = 218 / 27. Per-map secret-sector counts,
 * flag census, computer-map placement, key placement, and shelf
 * extents are NOT in the available metadata and are therefore not
 * asserted here (null = UNVERIFIED, never zero/none). Singleton
 * lumps need no shelf span; span stays 0 in [validate].
 *
 * The live campaign advance table ([CampaignMaps.secretExitTarget]
 * / [CampaignMaps.secretReturnTarget]) routes this leg since
 * Round 26: E2M5 secret exit enters E2M9, E2M9 normal (or
 * secret-flagged) exit returns to E2M6, and no other E2 map
 * invents the secret map. The plan seams remain the stitch
 * authority; the leg table is their campaign-advance mirror.
 */
object E2M5E2M8E2M9Plan {
    /** The three origins are never co-resident; this list is the
     *  roster of hard-break singletons, not a cluster's origins. */
    val singletonOrigins = listOf("E2M5", "E2M9", "E2M8")

    object E2M5Host {
        val origins = listOf("E2M5")
        const val LINEDEFS = 1353
        const val SECTORS = 241
        /** Secret census UNVERIFIED: null, not zero. */
        val secretSectors: Int? = null
        /** Same seam object the E2M1-E2M4 cluster exits through. */
        val entrySeam = E2M1E2M4Cluster.exitSeam
        /** Skip out: same seam object [E2M6E2M7Cluster] enters
         *  through on the normal path. */
        val skipExitSeam =
            E2M6E2M7Cluster.entrySeams.first { it.kind == "skip" }
        /** Secret out: same seam object the E2M9 singleton enters
         *  through. Virtual, NO vista. */
        val secretExitSeam = E2M9Secret.entrySeam
        val exitSeams = listOf(skipExitSeam, secretExitSeam)
        val seams = listOf(entrySeam) + exitSeams
    }

    object E2M9Secret {
        val origins = listOf("E2M9")
        const val LINEDEFS = 166
        const val SECTORS = 19
        /** Secret census UNVERIFIED: null, not zero. */
        val secretSectors: Int? = null
        val entrySeam = ClusterSeam(
            "E2M5", "E2M9", kind = "secret", physical = false, vista = false,
        )
        /** Return: same seam object [E2M6E2M7Cluster] enters
         *  through on the secret path. */
        val exitSeam = E2M6E2M7Cluster.entrySeams
            .first { it.kind == "secret-return" }
        val seams = listOf(entrySeam, exitSeam)
    }

    object E2M8Boss {
        val origins = listOf("E2M8")
        const val LINEDEFS = 218
        const val SECTORS = 27
        /** Secret census UNVERIFIED: null, not zero. */
        val secretSectors: Int? = null
        /** Same seam object the E2M6+E2M7 cluster exits through:
         *  one definition, so the two plans cannot drift apart. */
        val entrySeam = E2M6E2M7Cluster.exitSeam
        val exitSeam = ClusterSeam(
            "E2M8", "E3M1", kind = "bridge", physical = false, vista = true,
        )
        val seams = listOf(entrySeam, exitSeam)
    }

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter a hard-break singleton via its legal entry seam. The
     * caller supplies a FRESH [MaskState]: reveal/computer-map/
     * secret state from the neighbouring cluster or singleton
     * must not carry across a virtual seam, and nothing earned
     * inside may leak back out (the E2M9->E2M6 return re-enters
     * through [E2M6E2M7Cluster.enterCluster] on that cluster's
     * state). Idempotent on repeat entry. Returns null for any
     * other seam -- in particular there is no legal seam between
     * the singletons except the declared E2M5->E2M9 secret leg,
     * and no E2M8<->E2M9 seam in either direction.
     */
    fun enterSingleton(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        val origin = when (via) {
            E2M5Host.entrySeam -> "E2M5"
            E2M9Secret.entrySeam -> "E2M9"
            E2M8Boss.entrySeam -> "E2M8"
            else -> return null
        }
        val first = state.enterOrigin(origin)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /** Bake gates for all three singletons as planned. Empty =
     *  may bake as three virtual-only singleton lumps. */
    fun validate(): List<String> =
        ClusterPlan.validate(
            origins = E2M5Host.origins, linedefs = E2M5Host.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0, seams = E2M5Host.seams,
            secretMaps = setOf("E1M9", "E2M9"),
            bossExitMaps = setOf("E1M8", "E2M8"),
        ) + ClusterPlan.validate(
            origins = E2M9Secret.origins, linedefs = E2M9Secret.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0, seams = E2M9Secret.seams,
            secretMaps = setOf("E1M9", "E2M9"),
            bossExitMaps = setOf("E1M8", "E2M8"),
        ) + ClusterPlan.validate(
            origins = E2M8Boss.origins, linedefs = E2M8Boss.LINEDEFS,
            shelfSpanX = 0, shelfSpanY = 0, seams = E2M8Boss.seams,
            secretMaps = setOf("E1M9", "E2M9"),
            bossExitMaps = setOf("E1M8", "E2M8"),
        )
}

/**
 * The E3M1+E3M2 cluster plan (Round 26 lane 01: sixth physical
 * cluster, stitch plan CLUSTER E3M1+E3M2 -- the last cluster in
 * the Op1-Op3 planner output, plan_op1_op3.json / PLAN section 2).
 * The plan shape is TWO origins, not E3M1-E3M3: the planner
 * roster ends at E3M2 (no E3M3 census, seam score, or cluster
 * assignment exists in the in-repo plan), so E3M3 is NOT grafted
 * here -- extending the lump to it would invent census/seam
 * facts. E3M3 starts as the single map after this cluster's
 * exit until a later plan round assigns it.
 *
 * Route shape: entered by the bridge airlock E2M8->E3M1 (the
 * same seam object [E2M5E2M8E2M9Plan.E2M8Boss] exits through,
 * virtual with next-world sky-landmark vista), internal graft
 * E3M1->E3M2 physical (atlas score 77 in the plan, above the
 * 70 graft floor; vista slit to sky/landmark only; demote to
 * virtual chamber on gate failure, per Ops). Exit E3M2->E3M3
 * has NO seam in the plan JSON (the roster ends at E3M2); it is
 * declared here as a chapter break -- virtual, vista to
 * sky-landmark only -- mirroring the two existing chapter
 * breaks (E1M5->E1M6, E2M4->E2M5), and is labelled
 * pattern-inferred, not a plan fact. It is never physical: a
 * graft into unplanned E3M3 would preview a map no plan has
 * assigned.
 *
 * Hard breaks around E3, as far as in-repo data verifies them:
 * E3M8 is the boss finale (boss-exit trigger documented in
 * Simulator/Mbf21 and the clean-room source log; campaign
 * normal finale index 7 for E chapters), so [validate] guards
 * it exactly like E1M8/E2M8 and the routing guard already
 * refuses any E-chapter cluster reaching the finale. E3M9 is
 * the secret map by the same episode shape as E1M9/E2M9 and is
 * guarded as a secret map. Its host is E3M6 (Round 61: secret
 * exit measured on E3M6, Glenn approved 24 Dec 2026;
 * E3M6->E3M9, return E3M7, skip E3M6->E3M7 -- declared in
 * [E3ContinuationPlan] and routed by the per-chapter
 * `secretLegs` table in CampaignProgress; E3M8 hosts
 * nothing). This cluster is safe under that table: internal
 * origin E3M1's authored exit lines (incl. any
 * secret exit) go inert as seam triggers at bake, and final
 * origin E3M2 (index 1) has no secret-exit target in the
 * campaign table, so the cluster exit advances to single-map
 * E3M3 either way and can never invent E3M9.
 *
 * Census grounding (aggregate counts only, plan_op1_op3.json /
 * stitch PLAN, no payload): E3M1 = 208 linedefs / 39 sectors,
 * E3M2 = 494 / 68; cluster 702 linedefs, 107 sectors -- the
 * smallest cluster yet. NOT in the available metadata,
 * therefore NOT asserted here: per-origin secret-sector counts
 * ([secretSectorsByOrigin] null = UNVERIFIED, not zero),
 * computer-area-map placement ([computerMapOrigins] null),
 * flag census, key placement, shelf extents (span 0 =
 * unmeasured, span gate inert until bake), and max authored
 * tag. Secret tags must still be derived from sector specials
 * at bake time, never from ML_SECRET, exactly as in the
 * earlier clusters.
 */
object E3M1E3M2Cluster {
    val origins = listOf("E3M1", "E3M2")
    const val LINEDEFS = 702 // 208 + 494, census
    const val SECTORS = 107 // 39 + 68
    val linedefsByOrigin = mapOf("E3M1" to 208, "E3M2" to 494)
    val sectorsByOrigin = mapOf("E3M1" to 39, "E3M2" to 68)
    /** Per-origin secret census UNVERIFIED in available metadata:
     *  null, not empty/zero -- zero would assert "no secrets". */
    val secretSectorsByOrigin: Map<String, Int>? = null
    /** Computer-map placement UNVERIFIED: null, not empty. */
    val computerMapOrigins: Set<String>? = null
    /** Shelf span UNVERIFIED (no extents in available metadata);
     *  0 = unmeasured, the int16 span gate stays inert until bake. */
    const val SHELF_SPAN_X = 0
    const val SHELF_SPAN_Y = 0

    /** Same seam object the E2M8 boss singleton exits through:
     *  one definition, so the two plans cannot drift apart. */
    val entrySeam = E2M5E2M8E2M9Plan.E2M8Boss.exitSeam
    val internalSeam =
        ClusterSeam("E3M1", "E3M2", kind = "mainline", physical = true, vista = true)
    /** Chapter break into unplanned E3M3: virtual, vista to
     *  sky-landmark only. Pattern-inferred (no E3M2 seam in the
     *  plan JSON; see class doc) -- never physical, E3M3 is
     *  never in [origins]. */
    val exitSeam =
        ClusterSeam("E3M2", "E3M3", kind = "chapter", physical = false, vista = true)
    val seams = listOf(entrySeam, internalSeam, exitSeam)

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry/crossing, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint; a repeat
         *  entry must not clobber the snapshot already taken. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter the cluster via the bridge seam. The caller supplies
     * a FRESH [MaskState]: reveal/computer-map/secret state from
     * E2M8 (and the whole E2 half of Op3) must not carry across
     * the bridge airlock. Idempotent on repeat entry (backtrack,
     * death-restore): reveal state and the original checkpoint
     * are preserved, keys still reset. Returns null for any seam
     * that is not the legal entry (internal seam, chapter exit,
     * a physical bridge graft).
     */
    fun enterCluster(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via != entrySeam) return null
        val first = state.enterOrigin("E3M1")
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * Cross the internal graft seam into E3M2. Legal only from an
     * entered E3M1, so E3M2 reveal state can never be armed by
     * skipping the first origin. Keys reset on every crossing,
     * repeat included; the E3M2 checkpoint arms only on first
     * entry. Backtracking into E3M1 is not a seam crossing: the
     * host calls [MaskState.enterOrigin] directly and no key
     * reset fires. Returns null for a non-internal seam or an
     * unentered source.
     */
    fun crossInternalSeam(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        if (via != internalSeam) return null
        if (!state.entered(via.src)) return null
        state.approachSeam(via.id)
        val first = state.enterOrigin(via.dst)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * May the player leave through the chapter break right now?
     * Eligibility requires E3M2 entered AND current: having
     * visited E3M2 and backtracked to E3M1 does not arm the
     * exit, and no other seam (entry, internal, a grafted
     * variant of the chapter break) is ever eligible. Pure
     * query -- entering E3M3 is the single-map start's call on
     * fresh state, so this cluster's reveal state cannot leak
     * into the unplanned next map.
     */
    fun exitEligible(state: MaskState, via: ClusterSeam): Boolean =
        via == exitSeam && state.currentOrigin == "E3M2" &&
            state.entered("E3M2")

    /** Bake gates for this cluster as planned. Empty = may bake
     *  (span gate inert while extents are unmeasured, see above).
     *  Hard-break guards name all three episodes' secret/boss
     *  pairs: E3M9/E3M8 join the E1/E2 pairs the earlier
     *  clusters pass, so a spec smuggling any of them in denies. */
    fun validate(): List<String> = ClusterPlan.validate(
        origins = origins, linedefs = LINEDEFS,
        shelfSpanX = SHELF_SPAN_X, shelfSpanY = SHELF_SPAN_Y,
        seams = seams,
        secretMaps = setOf("E1M9", "E2M9", "E3M9"),
        bossExitMaps = setOf("E1M8", "E2M8", "E3M8"),
    )
}

/**
 * The E3 continuation plan (Round 28 lane 01: E3M3 onward,
 * plan-shape only). The Op1-Op3 stitch plan roster ends at
 * E3M2 (see [E3M1E3M2Cluster]): there is NO E3M3+ census, seam
 * score, or cluster assignment in-repo, so this plan assigns
 * NOTHING to a physical cluster. E3M3-E3M7 are unassigned
 * single-map origins in campaign order (chapter E3, map
 * indices 2-6 in [Campaign]/[CampaignMaps]); normal campaign
 * advance walks them one map at a time and no mainline stitch
 * seam between them is declared here -- declaring sequential
 * seam shapes would invent legs no plan has scored. (The
 * verified E3 secret leg below is the exception: hard-break
 * routing facts, not a cluster assignment.) A later plan
 * round with census/seam data may assign clusters; until then
 * [SeamCaller.isConsecutiveCluster] refuses any prepared
 * cluster starting at an unassigned origin, fail-closed to the
 * single-map start, so a hypothetical E3M3+E3M4 lump can never
 * be walked into on invented facts.
 *
 * Hard breaks, as far as in-repo data verifies them:
 * - E3M8 is the boss finale singleton (boss-exit trigger
 *   documented in Simulator/Mbf21; E-chapter finale index 7).
 *   Entry E3M7->E3M8 is a boss-exit break -- virtual, NO vista
 *   -- mirroring E1M7->E1M8 / E2M7->E2M8. Exit E3M8->E4M1 is
 *   the bridge airlock -- virtual, vista to next-world
 *   sky-landmark only -- mirroring E1M8->E2M1 / E2M8->E3M1;
 *   the destination is the next campaign chapter's first map
 *   ([Campaign] chapter order E3 -> E4). Both seam shapes are
 *   pattern-inferred from those two documented pairs, labelled
 *   as such, never physical.
 * - E3M9 is the secret map and is guarded as a secret map.
 *   Its host is E3M6 (Round 61: secret exit measured on
 *   E3M6, Glenn approved 24 Dec 2026 -- the leg the earlier
 *   plan data could not verify, and NOT E3M8, which has no
 *   exit line): [secretEntrySeam] E3M6->E3M9 (secret,
 *   virtual, NO vista) and [secretReturnSeam] E3M9->E3M7
 *   (secret-return, virtual, NO vista) are hard breaks,
 *   E3M9 never co-resident, and [skipSeam] E3M6->E3M7 (skip,
 *   virtual, sky-landmark vista) is the normal exit past
 *   the secret, mirroring the E2M5/E2M9/E2M6 shape. The
 *   per-chapter `secretLegs` table in CampaignProgress
 *   routes the same leg (host index 5, secret 8, return 6),
 *   so plan and campaign advance cannot drift. No cluster
 *   assignment is made here: E3M6/E3M7 stay unassigned
 *   singletons until a later plan round assigns the lump.
 *
 * Census grounding: NONE for E3M3-E3M9 in the available
 * metadata, therefore none asserted: [linedefsByOrigin],
 * [sectorsByOrigin], [secretSectorsByOrigin], and
 * [computerMapOrigins] are null = UNVERIFIED, never zero/empty
 * and never back-derived from E1/E2. [validate] passes
 * linedefs = 0 to [ClusterPlan.validate] only because that
 * gate is inert for single-origin lumps; 0 is not a census.
 * Entry into the continuation reuses the exact seam object
 * [E3M1E3M2Cluster] exits through (E3M2->E3M3 chapter break),
 * so the two plans cannot drift apart.
 */
object E3ContinuationPlan {
    /** Unassigned single-map origins, campaign order. Never
     *  co-resident with each other or with any cluster. */
    val unassignedOrigins =
        listOf("E3M3", "E3M4", "E3M5", "E3M6", "E3M7")
    /** Boss finale singleton; never grafted (arena reveal). */
    const val BOSS_ORIGIN = "E3M8"
    /** Secret map singleton; guarded, host E3M6 (below). */
    const val SECRET_ORIGIN = "E3M9"
    /** Every E3M3-onward origin this plan covers. Roster
     *  order, not play order: in play E3M9 sits inline after
     *  its host E3M6, before the E3M7 return. */
    val singletonOrigins = unassignedOrigins + BOSS_ORIGIN + SECRET_ORIGIN

    /** Census UNVERIFIED for every continuation origin: null,
     *  not empty/zero -- zero would assert "no linedefs". */
    val linedefsByOrigin: Map<String, Int>? = null
    val sectorsByOrigin: Map<String, Int>? = null
    val secretSectorsByOrigin: Map<String, Int>? = null
    /** Computer-map placement UNVERIFIED: null, not empty. */
    val computerMapOrigins: Set<String>? = null
    /** Secret host (R61, measured + Glenn approved): E3M6.
     *  E3M8 hosts nothing -- it has no exit line. */
    const val secretHost = "E3M6"
    /** Secret exit into E3M9: virtual, NO vista -- a secret
     *  is never previewed (mirrors E2M5->E2M9). */
    val secretEntrySeam = ClusterSeam(
        secretHost, SECRET_ORIGIN, kind = "secret",
        physical = false, vista = false,
    )
    /** Secret return to E3M7: virtual, NO vista (mirrors
     *  E2M9->E2M6). Arrival is virtual, so E3M7 keeps exactly
     *  one physical arrival however it is later clustered. */
    val secretReturnSeam = ClusterSeam(
        SECRET_ORIGIN, "E3M7", kind = "secret-return",
        physical = false, vista = false,
    )
    /** Skip: the host's normal exit past the secret map.
     *  Virtual with sky-landmark vista in this plan (no
     *  cluster assignment yet; mirrors the E2M5->E2M6 skip
     *  entry seam). A later lump assignment may graft it
     *  like any mainline seam (R49), never the secret leg. */
    val skipSeam = ClusterSeam(
        secretHost, "E3M7", kind = "skip",
        physical = false, vista = true,
    )

    /** Same seam object the E3M1+E3M2 cluster exits through:
     *  one definition, so the two plans cannot drift apart. */
    val entrySeam = E3M1E3M2Cluster.exitSeam
    /** Boss-exit break into the finale: virtual, NO vista
     *  (pattern-inferred from E1M7->E1M8 / E2M7->E2M8). */
    val bossEntrySeam = ClusterSeam(
        "E3M7", "E3M8", kind = "boss-exit",
        physical = false, vista = false,
    )
    /** Bridge airlock out of the finale into E4: virtual,
     *  vista to next-world sky-landmark only, maps nothing
     *  (pattern-inferred from E1M8->E2M1 / E2M8->E3M1). */
    val bossExitSeam = ClusterSeam(
        "E3M8", "E4M1", kind = "bridge",
        physical = false, vista = true,
    )
    /**
     * Every seam this plan declares. Deliberately NOT a
     * continuous route: between [entrySeam] (into E3M3) and
     * [secretEntrySeam]/[skipSeam] (out of E3M6) the campaign
     * advances E3M3->...->E3M6 as single maps with no stitch
     * seam declared; the only seams touching [SECRET_ORIGIN]
     * are the verified secret leg and its return.
     */
    val declaredSeams = listOf(
        entrySeam, secretEntrySeam, secretReturnSeam, skipSeam,
        bossEntrySeam, bossExitSeam,
    )

    /** True iff [origin] is an unassigned E3M3-E3M7 singleton
     *  no prepared cluster may start at (see class doc). */
    fun isUnassigned(origin: String): Boolean =
        origin in unassignedOrigins

    data class EntryResult(
        val firstEntry: Boolean,
        /** Keys reset on EVERY entry, first or repeat. */
        val keyReset: Boolean,
        /** True only when this entry armed the checkpoint. */
        val checkpointArmed: Boolean,
    )

    /**
     * Enter a continuation singleton via its legal entry seam:
     * E3M3 via the shared chapter break, E3M9 via the secret
     * entry, E3M7 via either rejoin seam ([skipSeam] or
     * [secretReturnSeam] -- the double rejoin the E1M4+E1M5 /
     * E2M6+E2M7 clusters accept on their entry, here on the
     * return singleton itself since no E3M7 cluster is
     * assigned yet; both reset keys and arm the same E3M7
     * checkpoint idempotently, whichever path the player
     * took), and E3M8 via the boss-exit break. The caller
     * supplies a FRESH [MaskState]: reveal state from the
     * neighbouring cluster/map must not carry across a
     * virtual seam. Idempotent on repeat entry. Returns null
     * for any other seam -- in particular no wrong-host leg
     * into E3M9 (E3M8 or any other host), no grafted/vista
     * variant of the secret leg or return, none between the
     * other unassigned singletons, and no E3M8<->E3M9 seam in
     * either direction. E3M4-E3M6 are entered by normal
     * single-map campaign advance, not here.
     */
    fun enterSingleton(
        state: MaskState,
        via: ClusterSeam,
        checkpointAlreadyArmed: Boolean,
    ): EntryResult? {
        val origin = when (via) {
            entrySeam -> "E3M3"
            secretEntrySeam -> SECRET_ORIGIN
            skipSeam, secretReturnSeam -> "E3M7"
            bossEntrySeam -> BOSS_ORIGIN
            else -> return null
        }
        val first = state.enterOrigin(origin)
        return EntryResult(
            firstEntry = first,
            keyReset = via.keyReset,
            checkpointArmed = first && !checkpointAlreadyArmed,
        )
    }

    /**
     * May the player leave the boss finale through the bridge
     * right now? Eligibility requires E3M8 entered AND current:
     * having visited E3M8 and backtracked does not arm the
     * exit, and no other seam (entry, boss-exit break, a
     * grafted variant of the bridge) is ever eligible. Pure
     * query -- entering E4M1 is the next chapter's call on
     * fresh state, so finale reveal state cannot leak into E4.
     */
    fun bossExitEligible(state: MaskState, via: ClusterSeam): Boolean =
        via == bossExitSeam && state.currentOrigin == BOSS_ORIGIN &&
            state.entered(BOSS_ORIGIN)

    /**
     * Bake gates for every continuation singleton as planned.
     * Empty = may bake as seven virtual-only singleton lumps
     * (never one lump, never co-resident). Guards name all
     * three episodes' secret/boss pairs, exactly as
     * [E3M1E3M2Cluster.validate] passes them, so a spec
     * smuggling any of them into a multi-origin lump denies.
     * The linedefs argument is 0 only because the cap gate is
     * inert for singletons; census stays null (class doc).
     */
    fun validate(): List<String> = singletonOrigins.flatMap { origin ->
        ClusterPlan.validate(
            origins = listOf(origin), linedefs = 0,
            shelfSpanX = 0, shelfSpanY = 0,
            seams = when (origin) {
                "E3M3" -> listOf(entrySeam)
                // Host exits: secret leg + skip.
                secretHost -> listOf(secretEntrySeam, skipSeam)
                // Return singleton: both rejoins in, boss-exit out.
                "E3M7" -> listOf(
                    skipSeam, secretReturnSeam, bossEntrySeam,
                )
                SECRET_ORIGIN -> listOf(
                    secretEntrySeam, secretReturnSeam,
                )
                BOSS_ORIGIN -> listOf(bossEntrySeam, bossExitSeam)
                else -> emptyList()
            },
            secretMaps = setOf("E1M9", "E2M9", "E3M9"),
            bossExitMaps = setOf("E1M8", "E2M8", "E3M8"),
        )
    }
}

/** Bake gates for a cluster plan. Empty result = plan may be baked. */
object ClusterPlan {
    /**
     * Measured cluster linedef ceiling (R36 cap lane; replaces the
     * Round-1 assumed 10,000, which was never a code limit).
     * Inventory: every in-memory index is Int (linedef/vertex/
     * sidedef/sector/seg, 31-bit node children since R32), the
     * baked lump is never serialised back to WAD lumps, BLOCKMAP
     * is rebuilt as IntArray lists, and collision scans blockmap
     * cells, not the whole lump. The remaining O(linedefs) scans
     * (line-of-sight, hitscan, render copy, automap) are linear
     * and already paid by cap-exempt singletons (RUST MAP13:
     * 32,993 subsectors, loads/boots/ticks R32). Synthetic
     * two-origin bakes at census ratio (~6 linedefs/sector)
     * measured on the VM at the RUST MAP13>MAP14 join size
     * 42,718 and at this ceiling: bake, Simulator init/ticks,
     * LOS and render copy all scale linearly with no cliff
     * (numbers in the R36 lane REPORT). The ceiling itself is
     * the documented u16 linedef-index limit of the seg and
     * BLOCKMAP lump fields (0xFFFF is the blockmap terminator /
     * no-sidedef sentinel): a cluster at or under it keeps every
     * merged linedef index representable in those fields, and
     * anything over it denies fail-closed instead of relying on
     * unmeasured device headroom. Device timing at this size is
     * UNTESTED; the shelf-span, tag-range and per-lump loader
     * caps still gate independently. Singletons stay exempt:
     * an authored map is bounded by the loader, not this gate.
     */
    const val MAX_CLUSTER_LINEDEFS = 65_535
    const val COORD_SPAN_LIMIT = 65_536 // int16 coordinate span

    // R49 (Glenn 22 Dec 2026 lifted H-SKIP): "skip" -- the
    // normal exit of a verified secret host past its secret
    // map -- is mainline and may graft/cluster-join like any
    // mainline seam (geometry/caps still gate the bake).
    // Secret, secret-return, bridge, boss-exit, master,
    // community and chapter stay hard breaks: never grafted,
    // never co-resident.
    private val HARD_VIRTUAL = setOf(
        "secret", "secret-return", "bridge", "boss-exit",
        "master", "community", "chapter",
    )

    fun validate(
        origins: List<String>,
        linedefs: Int,
        shelfSpanX: Int,
        shelfSpanY: Int,
        seams: List<ClusterSeam>,
        secretMaps: Set<String> = emptySet(),
        bossExitMaps: Set<String> = emptySet(),
        iddtInRelease: Boolean = false,
    ): List<String> {
        val errs = mutableListOf<String>()
        if (iddtInRelease) errs += "MASK: IDDT enabled in release profile"
        if (origins.size > 1 && linedefs > MAX_CLUSTER_LINEDEFS) {
            errs += "CLUSTER $origins: $linedefs linedefs over $MAX_CLUSTER_LINEDEFS measured cap"
        }
        if (shelfSpanX > COORD_SPAN_LIMIT || shelfSpanY > COORD_SPAN_LIMIT) {
            errs += "CLUSTER $origins: shelf span ${shelfSpanX}x$shelfSpanY " +
                "exceeds int16 coordinate span $COORD_SPAN_LIMIT"
        }
        for (o in origins) {
            // A secret map as its own singleton lump is the plan
            // (E1M9 virtual-only); leakage is co-residence with any
            // other origin. Same size guard as boss-exit below.
            if (o in secretMaps && origins.size > 1) {
                errs += "CLUSTER $origins: secret map $o physically present (leakage)"
            }
            if (o in bossExitMaps && origins.size > 1) {
                errs += "CLUSTER $origins: boss-exit map $o grafted (arena reveal)"
            }
        }
        // Tag renumber blocks (minimum +1000 per former map,
        // widened per origin at bake since R32; seam machinery
        // 60000+) must not reach the seam range. This plan-level
        // check is the minimum-width lower bound; StitchBake
        // enforces the actual cumulative width.
        if (origins.isNotEmpty() && (origins.size - 1) * 1000 + 999 >= 60_000) {
            errs += "CLUSTER $origins: tag blocks reach seam range"
        }
        for (s in seams) {
            val grafted = s.physical && s.src in origins && s.dst in origins
            if (grafted && s.kind in HARD_VIRTUAL) {
                errs += "SEAM ${s.src}->${s.dst}: grafted but kind ${s.kind} is a hard break"
            }
            if (s.kind in setOf("secret", "secret-return", "master", "community", "boss-exit") && s.vista) {
                errs += "SEAM ${s.src}->${s.dst}: vista on ${s.kind} seam (never previewed)"
            }
            if (s.vista && s.vistaTarget in setOf("secret", "master", "community", "boss")) {
                errs += "SEAM ${s.src}->${s.dst}: vista targets ${s.vistaTarget}"
            }
            if (grafted && !s.soundBlocked) {
                errs += "SEAM ${s.src}->${s.dst}: no sound-block pair (wakes next map)"
            }
            if (grafted && !s.rejectHonest) {
                errs += "SEAM ${s.src}->${s.dst}: REJECT not honest across origins"
            }
            if (!s.keyReset) errs += "SEAM ${s.src}->${s.dst}: keys not reset"
            if (!s.checkpoint) errs += "SEAM ${s.src}->${s.dst}: no destination checkpoint"
            if (s.spawnInSeam) errs += "SEAM ${s.src}->${s.dst}: director spawn in seam"
        }
        return errs
    }
}
