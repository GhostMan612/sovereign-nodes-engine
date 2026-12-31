package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.BBox
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Node
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Vertex

/**
 * Seam-corridor graft geometry (UltraDooM Round 14, lane 03): the
 * walkable corridor [StitchBake] deliberately did not synthesise.
 * The bake shelf-packs origins across a void gap and leaves the
 * crossing host-driven (teleport/walk from an inert exit trigger
 * to the next origin's entry point). [graft] turns that crossing
 * into real geometry in the merged lump, or refuses whole.
 *
 * Per internal physical seam between shelf-adjacent origins, the
 * graft builds one straight rectangular corridor sector spanning
 * the void gap:
 *  1. The source portal is cut into the seam's recorded trigger
 *     line (the authored exit line the bake made inert): the line
 *     is split into stub / portal / stub, the portal segment
 *     becoming a two-sided opening between its authored sector
 *     and the corridor sector.
 *  2. The destination portal is cut the same way into a proven
 *     entry wall: a one-sided vertical line on the destination
 *     origin's west edge whose front sector is the sector
 *     containing that origin's entry point. No other wall is ever
 *     cut -- in particular never a secret sector's wall.
 *  3. Corridor north/south walls close the rectangle; its floor
 *     is the higher portal floor (step-up bounded by
 *     [SeamCorridorOptions.maxFloorStep]), ceiling the lower
 *     portal ceiling, flats/light/textures inherited from the
 *     source portal so nothing is invented that the pack does
 *     not already carry. Sector tag is in the 60000+ seam range.
 *  4. BSP: origin subtrees are kept verbatim (via the placement
 *     node ranges the bake now records) and re-joined, with the
 *     corridor subsectors, under a slab tree whose vertical
 *     partition planes are the origin/corridor boundaries. Those
 *     planes cut no authored geometry (origins lie strictly west
 *     / east, corridor walls span between them), so the slab
 *     tree is a valid BSP for the combined lump and
 *     `sectorIndexAt` resolves corridor points to the corridor
 *     sector. The bake's void-separator nodes are dropped.
 *  5. Segs: each split line's single authored seg is retargeted
 *     to the portal segment, so the opening renders from inside
 *     the origin; stub, portal-back, and corridor-wall segs live
 *     in the corridor subsector and render on corridor traversal.
 *  6. REJECT grows with the new sector (can-see only its two
 *     portal sectors and itself; blocked against everything
 *     else), BLOCKMAP is rebuilt by the bake's own rule, automap
 *     tags are extended (corridor lines seam-tagged, so R1-R9
 *     masking hides them until the seam is approached), and
 *     `seamTriggerLines` moves to the source portal line: the
 *     host still owns key reset / checkpoint / origin entry,
 *     now triggered by walking the portal instead of teleporting.
 *
 * Fail-closed per seam (R29): structural failures deny synthesis
 * whole with the input [BakedStitch] untouched; per-seam geometry
 * failures degrade that seam only, GRAFTED -> VOID_AIRLOCK
 * (host-assisted synthesized sector in the void, append-only,
 * REJECT-isolated, honestly labelled, never called grafted) ->
 * HOST_DRIVEN_FALLBACK. If no seam synthesizes, the result is
 * [SeamCorridorResult.Denied] with all reasons and the untouched
 * bake, exactly as before R29. Trigger lines are resolved as
 * proven assemblies (R30/R31: collinear-contiguous segments
 * with one sector common to the wall, one closed perimeter
 * with a shared front sector, or one open contiguous chain
 * turning a corner of a shared front sector; see
 * [TriggerAssemblies]) or by explicit spec choice -- never
 * nearest/longest. Choice -1 (R34) unifies all assemblies on
 * a seam into one airlock trigger set (every normal exit
 * leads to the same next map, firing on any segment); like a
 * multi-segment assembly it airlocks at best and never
 * true-grafts, with every gate applied to every segment and
 * front/back sector of every assembly, fail-closed. A
 * sector-special-11 damaging-exit sector (R35, the
 * RUST:MAP07>MAP08 shape: no exit linedef at all) is a
 * trigger sector, not a line: it likewise airlocks at best,
 * gated on the recorded sector still being the source
 * origin's special-11 sector, and fires only at the authored
 * gating -- health below 11 inside the sector.
 *
 * Airlock headroom (R38, final-4 lane): two distinct facts
 * were conflated in the pre-R38 per-sector gate. (1) The
 * synthesized void sector inherited the trigger front
 * floor/ceiling, so a low inheritance sector trapped the
 * player inside the airlock itself; that is fixed in the
 * void only -- the airlock ceiling is raised to at least
 * floor + minClearance (int16-capped, authored sectors
 * never mutated, walls one-sided/impassable, REJECT-
 * isolated, host teleport in/out, so no authored opening,
 * pegging, or sound path changes). (2) Trigger
 * reachability: the player must be able to stand at
 * every chosen trigger unit the host can fire on. A
 * trigger unit is one assembly (its segments are one
 * authored exit wall, so one standable segment front
 * proves that exit) or one sector-special-11 trigger
 * sector. Distinct assemblies under the unified choice
 * are distinct exits and each must prove a standable
 * front -- the R34 every-assembly gate is preserved, a
 * low second assembly still denies whole. If some unit
 * has no sector at/above player height (the final-4
 * mainline RED shape, pool min below 56 with per-unit max
 * still unproven), no standable trigger point is proven
 * for that exit unless the R77 adjacent-standable
 * switch-reach proof discharges it (recessed switch
 * alcove pressed from the standable neighbour, static
 * tag-0 alcove, one opening, depth + radius <= 48; see
 * adjacentReachProven -- airlock at best, never grafted):
 * a synthesized
 * ceiling cannot manufacture reachability, dynamic-sector
 * motion is not lump-proven here (R39 proof bound in
 * docs/phase01/AUTO-STITCH.md: mover inventory, no
 * competing mover, activation reachability, standable
 * window, entry path -- none discharged by current lump
 * facts, so door/lift shapes deny like any all-low
 * unit), and the seam stays HOST_DRIVEN_FALLBACK, never
 * GREEN/GRAFTED; a proven conversion would airlock at
 * best, labelled NOT GRAFTED.
 * The gates are the point:
 * a real authored exit is often a switch line, a non-vertical
 * wall, a wall not on the shelf edge, or a line the node builder
 * split into several segs; each of those denies rather than
 * guessing. Likewise a destination whose entry sector has no
 * west-edge wall aligned with the source portal (straight
 * corridor only; no bends are synthesised), a floor step too
 * tall to walk, or a ceiling too low to fit denies.
 *
 * Honest limits:
 *  - Straight, axis-aligned corridors only, cut only into the
 *    recorded trigger line and a proven entry wall. Clusters
 *    whose authored geometry does not line up stay host-driven.
 *  - The slab BSP resolves the whole void slab (including void
 *    above/below the corridor rectangle) to the corridor sector
 *    for `sectorIndexAt`; that void is unreachable (corridor
 *    walls + origin walls enclose the walkable space) and
 *    `originAt` still reports no origin there.
 *  - Stub segs render on corridor-subsector traversal rather
 *    than from the origin subsector they wall; solid-seg
 *    clipping keeps the picture correct, but a renderer that
 *    culls subsectors by bounding box could pop a stub. This
 *    engine's renderer does not box-cull (verified Round 14).
 *  - Thinker dormancy, sky/music crossfade, MaskState
 *    persistence: still host duties, unchanged.
 *
 * Clean-room: original code over documented map-format facts
 * (linedef flags, two-sided portals, BSP child refs as already
 * recorded in MapData.kt / StitchBake.kt). No WAD/music payload,
 * no BYO/import: input is a [BakedStitch] the caller baked from
 * the personal pack, output is an in-memory lump.
 */

/** Tunables for [SeamCorridor.graft]; defaults are the contract. */
data class SeamCorridorOptions(
    /** Portal opening width (and corridor width), map units. */
    val portalWidth: Int = 128,
    /** Minimum authored wall stub left at each portal end. */
    val minStub: Int = 32,
    /** Minimum void gap a corridor may span. */
    val minGap: Int = 256,
    /** Maximum walkable floor step between portal sectors. */
    val maxFloorStep: Int = 24,
    /**
     * Minimum corridor/airlock headroom (ceiling - floor).
     * Default is exactly [Simulator.PLAYER_HEIGHT] (56), the
     * playsim passability threshold: movement rejects headroom
     * strictly below player height (tryMove / lineBlocks /
     * bbox opening), so 56 fits and 55 does not. The camera
     * (view height 41 + max bob 8 = 49) stays below a 56
     * ceiling. The pre-R35 default 64 was player height + 8
     * with no geometry or physics consumer of the margin; it
     * held otherwise-proven seams (front headroom 56..63) RED.
     * Values below player height are invalid options (see
     * [SeamCorridor.graft]): a synthesized sector the player
     * cannot move in is an airlock soft-lock, never a choice.
     */
    val minClearance: Int = Simulator.PLAYER_HEIGHT,
)

/** Per-seam crossing outcome (R29), in degradation order. Only
 *  [GRAFTED] is a true physical graft; [VOID_AIRLOCK] is a
 *  host-assisted synthesized sector in the void and must never
 *  be labelled grafted/GREEN; [HOST_DRIVEN_FALLBACK] is the
 *  pre-R29 proximity teleport over the untouched bake. */
enum class SeamCrossing { GRAFTED, VOID_AIRLOCK, HOST_DRIVEN_FALLBACK }

/** One seam's outcome plus the exact reasons it did not graft
 *  (empty iff [SeamCrossing.GRAFTED]; airlock seams keep their
 *  graft denial reasons, fallback seams also keep the airlock
 *  denial reasons). */
data class SeamOutcome(
    val seamId: String,
    val crossing: SeamCrossing,
    val denialReasons: List<String> = emptyList(),
)

/** One synthesized corridor/airlock: where it is, what it connects. */
data class SeamCorridorInfo(
    val seamId: String,
    val srcOrigin: String,
    val dstOrigin: String,
    /** Merged sector index of the corridor sector. */
    val sectorIndex: Int,
    /** Merged sector indices the portals open into. */
    val srcSector: Int,
    val dstSector: Int,
    /** Merged linedef indices of the two portal openings. */
    val srcPortalLine: Int,
    val dstPortalLine: Int,
    /** Corridor rectangle in merged coordinates. */
    val rect: StitchMask.Extent,
    /** GRAFTED (portal lines cut) or VOID_AIRLOCK (no authored
     *  wall cut, portal line fields are -1). Never conflated. */
    val crossing: SeamCrossing = SeamCrossing.GRAFTED,
    /** Authored trigger assembly lines (airlock entry proof). */
    val triggerLines: List<Int> = emptyList(),
    /** Authored sector-special-11 trigger sectors (R35 airlock
     *  entry proof): the host fires this airlock when health
     *  drops below 11 inside one, exactly the authored gating.
     *  Non-empty means the seam could never true-graft. */
    val triggerSectors: List<Int> = emptyList(),
    /** R38: the void airlock ceiling was synthesized above
     *  the inherited trigger-front ceiling (raised to
     *  inherited floor + minClearance) because that front
     *  sector's headroom was below player height while
     *  another segment of the same assembly proved a
     *  standable trigger point. Void sector only; no
     *  authored sector was mutated and the seam is still
     *  VOID_AIRLOCK, never GRAFTED. False on grafts and on
     *  airlocks whose inherited ceiling already fit. */
    val synthesizedCeiling: Boolean = false,
    /** R38: synthesized airlock ceiling height when
     *  [synthesizedCeiling], else null. */
    val airlockCeilingHeight: Int? = null,
)

class GraftedStitch(
    val baked: BakedStitch,
    val corridors: List<SeamCorridorInfo>,
    /** Per-seam outcomes in shelf order (R29); includes fallback
     *  seams that synthesized nothing in a mixed cluster. */
    val outcomes: List<SeamOutcome> = emptyList(),
) {
    /** Every non-grafted seam's denial reasons, shelf order. */
    val denialReasons: List<String>
        get() = outcomes.flatMap { it.denialReasons }

    fun corridor(seamId: String): SeamCorridorInfo? =
        corridors.firstOrNull { it.seamId == seamId }

    /** Corridor whose rectangle contains the point, or null. */
    fun corridorAt(x: Int, y: Int): SeamCorridorInfo? =
        corridors.firstOrNull {
            x in it.rect.x1..it.rect.x2 && y in it.rect.y1..it.rect.y2
        }

    /** Automap binding over the grafted tags, with each corridor's
     *  source portal sector registered as its seam-approach sector
     *  so walking up to the portal reveals the connector lines. */
    fun binding(state: MaskState = MaskState()): StitchAutomapBinding =
        StitchAutomapBinding(
            lines = baked.taggedLines,
            state = state,
            sectorOrigins = baked.sectorOrigins,
            secretSectors = baked.secretSectors,
            seamApproachSectors = (
                corridors.map { it.srcSector to it.seamId } +
                    outcomes.filter {
                        it.crossing != SeamCrossing.GRAFTED
                    }.flatMap { outcome ->
                        baked.seamTriggerLines[outcome.seamId]
                            .orEmpty().mapNotNull { index ->
                                val line = baked.map.linedefs
                                    .getOrNull(index)
                                    ?: return@mapNotNull null
                                val sector = baked.map.sidedefs
                                    .getOrNull(line.side0)?.sector
                                    ?: return@mapNotNull null
                                sector to outcome.seamId
                            } +
                            baked.seamSectorExitTriggers[outcome.seamId]
                                .orEmpty().map { sector ->
                                    sector to outcome.seamId
                                }
                    }
                ).groupBy({ it.first }, { it.second })
                .mapValues { it.value.toSet() },
        )
}

sealed interface SeamCorridorResult {
    data class Ok(val grafted: GraftedStitch) : SeamCorridorResult
    data class Denied(val reasons: List<String>) : SeamCorridorResult
}

object SeamCorridor {
    private const val FLAG_IMPASSABLE = 0x0001
    private const val FLAG_TWOSIDED = 0x0004
    private const val FLAG_SOUNDBLOCK = 0x0040
    private const val FLAG_BLOCK_PLAYERS = 8192
    private const val SECRET_SPECIAL = 9
    /** Sector special 11: damaging exit sector (R35). */
    private const val SECTOR_SPECIAL_EXIT = 11

    private class Plan(
        val crossing: SeamCrossing,
        val assembly: TriggerAssembly?,
        val seam: ClusterSeam,
        val src: OriginPlacement,
        val dst: OriginPlacement,
        val srcLine: Int,
        val dstLine: Int,
        val srcSector: Int,
        val dstSector: Int,
        val xs: Int,
        val xd: Int,
        val y0: Int,
        val y1: Int,
        /** Every chosen assembly (R34: >1 only under the unified
         *  choice -1); [assembly] is the first, for inheritance. */
        val assemblies: List<TriggerAssembly> =
            listOfNotNull(assembly),
        /** Sector-special-11 trigger sectors (R35); airlock-only,
         *  [assembly] is null on a sector-only seam. */
        val triggerSectors: List<Int> = emptyList(),
        /** R38 airlock ceiling: max(inherited ceiling,
         *  inherited floor + minClearance), proven int16 in
         *  planAirlock. Null on graft plans. */
        val airlockCeilingHeight: Int? = null,
    )

    fun graft(
        baked: BakedStitch,
        options: SeamCorridorOptions = SeamCorridorOptions(),
    ): SeamCorridorResult {
        val map = baked.map
        val errs = mutableListOf<String>()
        if (options.portalWidth !in 64..256 || options.portalWidth % 2 != 0) {
            errs += "CORRIDOR: portalWidth ${options.portalWidth} " +
                "outside even 64..256"
        }
        if (options.minStub !in 8..256 || options.minGap < 1 ||
            options.maxFloorStep < 0 ||
            options.minClearance < Simulator.PLAYER_HEIGHT
        ) {
            errs += "CORRIDOR: invalid options $options"
        }
        val placements = baked.placements
        if (placements.size < 2) {
            errs += "CORRIDOR ${baked.spec.name}: single-origin lump " +
                "has no internal seam to graft"
        }
        // Placement BSP ranges must be bake-recorded and contiguous:
        // without them the origin subtrees cannot be re-joined.
        // rootChild -1 is the unrecorded sentinel; a subsector root
        // is negative under the 32-bit child encoding, not missing.
        var nodeCursor = 0
        for (p in placements) {
            if (p.nodeOffset != nodeCursor || p.rootChild == -1 ||
                p.subsectorOffset < 0
            ) {
                errs += "CORRIDOR ${baked.spec.name}: placement " +
                    "${p.origin} lacks bake-recorded BSP ranges " +
                    "(nodeOffset=${p.nodeOffset} rootChild=${p.rootChild})"
            }
            nodeCursor += p.nodeCount
        }
        if (nodeCursor > map.nodes.size) {
            errs += "CORRIDOR ${baked.spec.name}: origin node ranges " +
                "($nodeCursor) exceed lump nodes (${map.nodes.size})"
        }
        if (baked.taggedLines.map { it.index }.sorted() !=
            map.linedefs.indices.toList()
        ) {
            errs += "CORRIDOR ${baked.spec.name}: tagged lines do not " +
                "cover every merged linedef exactly once"
        }
        if (map.subsectors.size.toLong() + placements.size > Int.MAX_VALUE ||
            map.nodes.size.toLong() + 2L * placements.size > Int.MAX_VALUE
        ) {
            errs += "CORRIDOR ${baked.spec.name}: lump too large for " +
                "31-bit BSP child references after graft"
        }

        val internal = baked.spec.seams.filter {
            it.physical && it.src in baked.spec.origins &&
                it.dst in baked.spec.origins
        }
        // Structural failures (options, BSP ranges, tags, caps,
        // seam count) deny synthesis whole: no partial lump.
        // Per-seam geometry failures degrade that seam only:
        // GRAFTED -> VOID_AIRLOCK -> HOST_DRIVEN_FALLBACK (R29).
        val plans = mutableListOf<Plan?>()
        val outcomes = mutableListOf<SeamOutcome>()
        for (i in 0 until placements.size - 1) {
            val src = placements[i]
            val dst = placements[i + 1]
            val seams = internal.filter {
                it.src == src.origin && it.dst == dst.origin
            }
            if (seams.size != 1) {
                errs += "CORRIDOR ${baked.spec.name}: adjacent origins " +
                    "${src.origin}->${dst.origin} have ${seams.size} " +
                    "physical internal seams (want exactly 1)"
                plans += null
                continue
            }
            val (plan, outcome) =
                planSeamCrossing(baked, seams[0], src, dst, options)
            plans += plan
            outcomes += outcome
        }
        if (errs.isNotEmpty()) return SeamCorridorResult.Denied(errs)
        if (plans.all { it == null }) {
            // Nothing synthesized: input bake stays untouched and
            // the host-driven fallback is the whole story, exactly
            // as before R29.
            return SeamCorridorResult.Denied(
                outcomes.flatMap { it.denialReasons },
            )
        }
        return SeamCorridorResult.Ok(build(baked, plans, outcomes))
    }

    /** Chosen assemblies for one seam: exactly one under an
     *  index choice (or a lone proven assembly), every assembly
     *  under the unified choice -1 ([unified], R34), or the
     *  exact denial [error]. */
    private class Resolution(
        val assemblies: List<TriggerAssembly>,
        val unified: Boolean,
        val error: String?,
        /** Sector-special-11 trigger sectors (R35), ascending. */
        val triggerSectors: List<Int> = emptyList(),
    )

    /**
     * Resolve the chosen trigger assemblies for [seam], or the
     * exact denial reason. A single proven assembly clears the
     * count gate however many segments it has; distinct
     * assemblies need an explicit spec choice: an index picks
     * one, -1 unifies all of them into one airlock trigger set
     * (R34). An explicit choice below -1 or >= the assembly
     * count denies even on a single-assembly seam -- a spec
     * error is never silently ignored. Deterministic: assembly
     * order is the bake order (lowest line index first).
     *
     * Sector-special-11 trigger sectors (R35) join the trigger
     * set as their own authored exit: a sector-only seam (no
     * exit linedef at all) resolves with zero assemblies, and
     * assemblies plus sector triggers resolve together. An
     * explicit index choice does NOT cover sector triggers --
     * it names one line assembly and leaves the sector exit
     * unchosen -- so index choice plus sector triggers denies;
     * the unified choice -1 (every normal exit leads to the
     * same next map) covers both. Sector triggers are
     * airlock-at-best in every case (see [planSeam]).
     */
    private fun resolveAssemblies(
        baked: BakedStitch,
        seam: ClusterSeam,
    ): Resolution {
        val tag = "CORRIDOR ${seam.id}"
        val triggers = baked.seamTriggerLines[seam.id].orEmpty()
        val assemblies =
            baked.seamTriggerAssemblies[seam.id].orEmpty()
        val sectors = baked.seamSectorExitTriggers[seam.id]
            .orEmpty().sorted()
        val choice = baked.spec.triggerAssemblyChoices[seam.id]
        if (assemblies.isEmpty()) {
            if (sectors.isNotEmpty() && triggers.isEmpty()) {
                // Sector-only exit (R35): no choice needed; -1
                // is accepted as the trivial unification, any
                // index names an assembly that does not exist.
                return if (choice == null ||
                    choice == StitchClusterSpec.ALL_ASSEMBLIES
                ) {
                    Resolution(
                        emptyList(), unified = false, error = null,
                        triggerSectors = sectors,
                    )
                } else {
                    Resolution(
                        emptyList(), unified = false,
                        error = "$tag: spec trigger assembly " +
                            "choice $choice out of range for " +
                            "0 assemblies (sector-special-11 " +
                            "trigger sectors $sectors) fail closed",
                    )
                }
            }
            return Resolution(
                emptyList(), unified = false,
                error = if (triggers.isEmpty()) {
                    "$tag: want exactly 1 recorded trigger line " +
                        "assembly have 0 assemblies 0 lines host " +
                        "must place or choose the portal"
                } else {
                    "$tag: recorded trigger lines " +
                        "${triggers.size} have no proven " +
                        "assembly bake recorded no pre-inert " +
                        "trigger facts fail closed"
                },
            )
        }
        if (choice == StitchClusterSpec.ALL_ASSEMBLIES) {
            return Resolution(
                assemblies, unified = true, error = null,
                triggerSectors = sectors,
            )
        }
        if (choice != null && choice !in assemblies.indices) {
            return Resolution(
                emptyList(), unified = false,
                error = "$tag: spec trigger assembly choice " +
                    "$choice out of range for " +
                    "${assemblies.size} assemblies fail closed",
            )
        }
        if (assemblies.size == 1 && choice == null) {
            return Resolution(
                assemblies, unified = false, error = null,
                triggerSectors = sectors,
            )
        }
        if (choice == null) {
            return Resolution(
                emptyList(), unified = false,
                error = "$tag: want exactly 1 recorded " +
                    "trigger line assembly have " +
                    "${assemblies.size} assemblies " +
                    "${triggers.size} lines explicit spec " +
                    "choice required never nearest or longest",
            )
        }
        if (sectors.isNotEmpty()) {
            return Resolution(
                emptyList(), unified = false,
                error = "$tag: spec trigger assembly choice " +
                    "$choice does not cover sector-special-11 " +
                    "trigger sectors $sectors; unify all exits " +
                    "with choice -1 or fail closed",
            )
        }
        return Resolution(
            listOf(assemblies[choice]), unified = false, error = null,
        )
    }

    /** Plan one seam's crossing in degradation order. */
    private fun planSeamCrossing(
        baked: BakedStitch,
        seam: ClusterSeam,
        src: OriginPlacement,
        dst: OriginPlacement,
        options: SeamCorridorOptions,
    ): Pair<Plan?, SeamOutcome> {
        val resolution = resolveAssemblies(baked, seam)
        val resolutionError = resolution.error
        val graftErrs = mutableListOf<String>()
        if (resolutionError != null) {
            graftErrs += resolutionError
        } else {
            planSeam(
                baked, seam, src, dst, options,
                resolution.assemblies, resolution.unified,
                resolution.triggerSectors, graftErrs,
            )
                ?.let {
                    return it to SeamOutcome(
                        seam.id, SeamCrossing.GRAFTED,
                    )
                }
        }
        val airlockErrs = mutableListOf<String>()
        if (resolutionError != null) {
            airlockErrs += "CORRIDOR ${seam.id}: void airlock " +
                "denied: no chosen trigger assembly set"
        } else {
            planAirlock(
                baked, seam, src, dst, options,
                resolution.assemblies, resolution.triggerSectors,
                airlockErrs,
            )?.let {
                return it to SeamOutcome(
                    seam.id, SeamCrossing.VOID_AIRLOCK, graftErrs,
                )
            }
        }
        return null to SeamOutcome(
            seam.id, SeamCrossing.HOST_DRIVEN_FALLBACK,
            graftErrs + airlockErrs,
        )
    }

    /**
     * Validate a host-assisted void airlock for one seam (R29):
     * a synthesized sector entirely in the void slab between the
     * origins, append-only, REJECT-isolated, entered by host
     * teleport at the authored exit assembly and exited by host
     * teleport at the destination entry point. No authored wall
     * is cut and no authored index moves. Every gate fails
     * closed to host-driven fallback; the airlock is never
     * labelled grafted.
     */
    private fun planAirlock(
        baked: BakedStitch,
        seam: ClusterSeam,
        src: OriginPlacement,
        dst: OriginPlacement,
        options: SeamCorridorOptions,
        assemblies: List<TriggerAssembly>,
        triggerSectors: List<Int>,
        errs: MutableList<String>,
    ): Plan? {
        val map = baked.map
        var ok = true
        fun fail(reason: String) {
            errs += "CORRIDOR ${seam.id}: void airlock denied: $reason"
            ok = false
        }
        if (seam.kind != "mainline" || !seam.physical) {
            fail(
                "seam kind ${seam.kind} physical=${seam.physical} " +
                    "is hard-virtual; never airlocked",
            )
        }
        val xs = src.bounds.x2
        val xd = dst.bounds.x1
        if (xd - xs < options.minGap) {
            fail("void gap ${xd - xs} < minGap ${options.minGap}")
        }
        if (src.bounds.x1 >= xs || dst.bounds.x2 <= xd) {
            fail("placements not shelf-ordered west->east")
        }
        // Every chosen assembly is gated (R34 unified choice
        // -1 included): every segment line must be inert, and
        // gating covers every sector every assembly touches
        // (R30): a collinear wall may front several sectors and
        // a perimeter backs onto its pad sector. Any secret or
        // unresolvable front/back sector in ANY assembly
        // denies the whole airlock -- neither grouping nor
        // unification must smuggle a gated sector past the
        // single-sector checks. Headroom is the one
        // per-trigger-unit existence gate (R38, below): one
        // standable segment front proves that assembly's
        // exit wall, but every chosen assembly / sector-11
        // trigger sector must prove its own. Inheritance
        // still keys
        // on the first assembly's lowest-index segment front
        // sector, with the void ceiling synthesized up to
        // floor + minClearance when that sector is low.
        for (assembly in assemblies) {
            for (index in assembly.lineIndices) {
                val line = map.linedefs.getOrNull(index)
                if (line == null) {
                    fail("assembly line $index out of bounds")
                } else if (line.special != 0) {
                    fail(
                        "assembly line $index special " +
                            "${line.special} not inert",
                    )
                }
            }
        }
        // Sector-special-11 trigger sectors (R35) are gated
        // like assembly front sectors, plus proof the recorded
        // sector is still the authored damaging-exit sector of
        // the source origin: special 11 in the lump (the host
        // suppresses its level-complete firing; a sector whose
        // special was changed is not the recorded trigger),
        // owned by the source origin, and a front sidedef to
        // inherit airlock wall textures from. Standability
        // joins the R38 per-unit headroom gate below (each
        // trigger sector is its own unit; low denies). Any
        // other failure denies the whole
        // airlock, fail closed.
        for (sector in triggerSectors) {
            if (sector !in map.sectors.indices) {
                fail("sector trigger sector $sector unresolvable")
                continue
            }
            val sec = map.sectors[sector]
            if (sec.special != SECTOR_SPECIAL_EXIT) {
                fail(
                    "sector trigger sector $sector special " +
                        "${sec.special} is not 11; recorded " +
                        "damaging-exit trigger not intact",
                )
            }
            if (baked.sectorOrigins[sector] != src.origin) {
                fail(
                    "sector trigger sector $sector origin " +
                        "${baked.sectorOrigins[sector]} is not " +
                        "source origin ${src.origin}",
                )
            }
            if (map.sidedefs.none { it.sector == sector }) {
                fail(
                    "sector trigger sector $sector has no " +
                        "sidedef to inherit airlock walls from",
                )
            }
        }
        val srcSector = assemblies.firstOrNull()?.frontSector
            ?: triggerSectors.firstOrNull() ?: -1
        if (srcSector !in map.sectors.indices) {
            fail("assembly front sector $srcSector unresolvable")
            return null
        }
        for (sector in assemblies.flatMap { it.allFrontSectors }) {
            if (sector !in map.sectors.indices) {
                fail("assembly front sector $sector unresolvable")
                continue
            }
            val sec = map.sectors[sector]
            if (sec.special == SECRET_SPECIAL) {
                fail(
                    "assembly front sector $sector is secret " +
                        "(special 9)",
                )
            }
        }
        // R38 headroom / reachability gate, per trigger
        // unit. A unit is one chosen assembly (segments =
        // one authored exit wall; one standable segment
        // front proves that exit) or one sector-11 trigger
        // sector. Every unit must contain a sector with
        // headroom >= minClearance (= player height), the
        // same standability proxy the pre-R38 gate applied
        // to every sector -- so a low second assembly under
        // the unified choice still denies whole (R34), and
        // a low sector-11 trigger sector still denies
        // (R35). A unit whose sectors are all below player
        // height (final-4 shape: pool min below 56) proves no
        // standable trigger point for that exit: the
        // synthesized void ceiling below fixes only the
        // airlock interior and must never manufacture
        // trigger reachability, and dynamic-sector motion
        // (door/lift/crusher raising headroom at trigger
        // time) is not lump-proven, so it denies here
        // rather than assuming it.
        // R77 adjacent-standable switch-reach: a low assembly
        // unit may alternatively prove the recessed alcove
        // shape (switch pressed from the standable neighbour;
        // see adjacentReachProven). Sector-11 units never do.
        val triggerUnits: List<Triple<String, List<Int>, Boolean>> =
            assemblies.mapIndexed { i, assembly ->
                Triple(
                    "assembly $i front sectors " +
                        "${assembly.allFrontSectors}",
                    assembly.allFrontSectors,
                    adjacentReachProven(map, assembly, options),
                )
            } + triggerSectors.map { sector ->
                Triple(
                    "sector trigger sector $sector",
                    listOf(sector), false,
                )
            }
        for ((unit, sectors, adjacent) in triggerUnits) {
            val headrooms = sectors
                .filter { it in map.sectors.indices }
                .map {
                    map.sectors[it].ceilingHeight -
                        map.sectors[it].floorHeight
                }
            val unitMax = headrooms.maxOrNull()
            val unitMin = headrooms.minOrNull()
            if ((unitMax == null ||
                    unitMax < options.minClearance) && !adjacent
            ) {
                fail(
                    "airlock headroom sector trigger/front " +
                        "unit $unit max ${unitMax ?: -1} " +
                        "(min ${unitMin ?: -1}) " +
                        "< minClearance " +
                        "${options.minClearance} (player " +
                        "height); no standable trigger " +
                        "front/trigger sector proven for " +
                        "this exit -- synthesized ceiling " +
                        "fixes only the void airlock sector, " +
                        "never trigger reachability; " +
                        "host-driven fallback, never " +
                        "GREEN/GRAFTED",
                )
            }
        }
        // R38 synthesized ceiling: inheritance floor/flats/
        // light from srcSector, ceiling raised in the void
        // only to floor + minClearance when the inherited
        // ceiling would trap the player. int16-capped: a
        // raised ceiling outside the lump height range
        // denies, never wraps/clamps into a low airlock.
        val srcSec = map.sectors[srcSector]
        val raisedCeiling = srcSec.floorHeight.toLong() +
            options.minClearance.toLong()
        val airlockCeiling = maxOf(
            srcSec.ceilingHeight.toLong(), raisedCeiling,
        )
        if (airlockCeiling > 32_767L || airlockCeiling < -32_768L) {
            fail(
                "synthesized airlock ceiling $airlockCeiling " +
                    "(inherited floor ${srcSec.floorHeight} + " +
                    "minClearance ${options.minClearance}) " +
                    "exceeds int16 height range; fail closed",
            )
        }
        for (sector in assemblies.flatMap { it.allBackSectors }) {
            if (sector < 0) continue // one-sided: no back sector
            if (sector !in map.sectors.indices) {
                fail("assembly back sector $sector unresolvable")
            } else if (map.sectors[sector].special ==
                SECRET_SPECIAL
            ) {
                fail(
                    "assembly back sector $sector is secret " +
                        "(special 9)",
                )
            }
        }
        val entry = dst.entryPoint
        if (entry == null) {
            fail("${dst.origin} has no entry point for airlock exit")
            return null
        }
        if (entry.x !in dst.bounds.x1..dst.bounds.x2 ||
            entry.y !in dst.bounds.y1..dst.bounds.y2
        ) {
            fail("${dst.origin} entry point outside its bounds")
        }
        val entrySector = map.sectorIndexAt(entry.x, entry.y)
        if (entrySector == null) {
            fail("${dst.origin} entry point resolves to no sector")
            return null
        }
        if (map.sectors[entrySector].special == SECRET_SPECIAL) {
            fail("destination entry sector is secret (special 9)")
        }
        // Rectangle centred on destination entry y, clamped to
        // int16; deterministic, no authored geometry touched.
        val half = options.portalWidth / 2
        val y0 = (entry.y - half).coerceIn(-32_768, 32_767 - 2 * half)
        val y1 = y0 + 2 * half
        if (xs !in -32_768..32_767 || xd !in -32_768..32_767) {
            fail("airlock rectangle outside int16 coordinates")
        }
        for (thing in map.things) {
            if (thing.x in (xs + 1) until xd &&
                thing.y in (y0 + 1) until y1
            ) {
                fail("thing type ${thing.type} inside airlock rectangle")
                break
            }
        }
        if (!ok) return null
        return Plan(
            SeamCrossing.VOID_AIRLOCK, assemblies.firstOrNull(),
            seam, src, dst,
            assemblies = assemblies,
            triggerSectors = triggerSectors,
            srcLine = -1, dstLine = -1,
            srcSector = srcSector, dstSector = entrySector,
            xs = xs, xd = xd, y0 = y0, y1 = y1,
            airlockCeilingHeight = airlockCeiling.toInt(),
        )
    }

    /**
     * R77 adjacent-standable switch-reach proof (final-4
     * alcove shape), fail closed on any gap. The authored
     * exit is a recessed switch alcove: front sector static
     * below player height, player never enters it, they
     * press the S1 switch from the standable neighbour --
     * which is how the airlock actually fires (SeamHost
     * proximity <= 48 to the trigger line; use range 64).
     * The R39 dynamic-sector premise is disproven on the
     * final-4 lumps (tag 0, no movers, headroom never
     * rises), so no mover window is assumed here either:
     *  1. trigger kind is switch-press only;
     *  2. exactly one front (alcove) sector, tag 0, no
     *     bounding special lines (trigger lines are inert
     *     at bake), non-secret;
     *  3. exactly one opening line-set to exactly one
     *     neighbour: two-sided, special 0, not impassable,
     *     total width >= 32, laterally overlapping the
     *     switch segment, neighbour headroom >=
     *     minClearance, non-secret, and no competing mover
     *     (lines targeting the neighbour tag must all be
     *     teleport specials -- a teleport landing sector is
     *     not a mover; unknown specials deny);
     *  4. reach arithmetic: alcove depth (opening plane to
     *     switch line) + player radius 16 <= 48 host
     *     proximity and <= 64 use range.
     * Entry path to the neighbour is a census obligation
     * (schema /9 entry_path), not an engine one: at runtime
     * the player standing in the neighbour is the proof of
     * arrival. Conversion is VOID_AIRLOCK at best, never
     * GRAFTED/GREEN.
     */
    private fun adjacentReachProven(
        map: MapData,
        assembly: TriggerAssembly,
        options: SeamCorridorOptions,
    ): Boolean {
        if (assembly.kind != TriggerKind.SWITCH) return false
        val fronts = assembly.allFrontSectors.distinct()
        if (fronts.size != 1) return false
        val alcove = fronts.single()
        if (alcove !in map.sectors.indices) return false
        val alcoveSec = map.sectors[alcove]
        if (alcoveSec.tag != 0 ||
            alcoveSec.special == SECRET_SPECIAL
        ) return false
        fun sectorOf(line: Linedef, side: Int): Int {
            val sd = if (side == 0) line.side0 else line.side1
            return if (sd in map.sidedefs.indices) {
                map.sidedefs[sd].sector
            } else -1
        }
        val triggerLines = assembly.lineIndices.toSet()
        val openings = mutableListOf<Int>()
        var neighbour = -1
        for ((index, line) in map.linedefs.withIndex()) {
            val a = sectorOf(line, 0)
            val b = sectorOf(line, 1)
            if (alcove != a && alcove != b) continue
            if (index in triggerLines) continue
            if (line.special != 0) return false
            val other = if (a == alcove) b else a
            if (other < 0 || other == alcove) continue
            if (line.impassable) return false
            if (neighbour == -1) neighbour = other
            if (other != neighbour) return false
            openings += index
        }
        if (neighbour !in map.sectors.indices ||
            openings.isEmpty()
        ) return false
        val neighSec = map.sectors[neighbour]
        if (neighSec.special == SECRET_SPECIAL ||
            neighSec.ceilingHeight - neighSec.floorHeight <
            options.minClearance
        ) return false
        // No competing mover on the neighbour: every line
        // targeting its tag must be a teleport special.
        if (neighSec.tag != 0) {
            val teleports = setOf(
                39, 97, 125, 126, 174, 195, 207, 208, 209, 210,
            )
            if (map.linedefs.any {
                    it.tag == neighSec.tag && it.special != 0 &&
                        it.special !in teleports
                }
            ) return false
        }
        fun vertex(index: Int): Vertex? =
            map.vertexes.getOrNull(index)
        var openingWidth = 0.0
        val openingPoints = mutableListOf<Vertex>()
        for (index in openings) {
            val line = map.linedefs[index]
            val p = vertex(line.v1) ?: return false
            val q = vertex(line.v2) ?: return false
            openingWidth += kotlin.math.hypot(
                (q.x - p.x).toDouble(), (q.y - p.y).toDouble(),
            )
            openingPoints += p
            openingPoints += q
        }
        if (openingWidth < 32.0) return false
        // Depth + lateral alignment against each switch
        // segment: some segment must laterally overlap the
        // opening and sit within reach of the opening plane.
        var proven = false
        for (index in assembly.lineIndices) {
            val line = map.linedefs.getOrNull(index) ?: continue
            val p = vertex(line.v1) ?: continue
            val q = vertex(line.v2) ?: continue
            val dx = (q.x - p.x).toDouble()
            val dy = (q.y - p.y).toDouble()
            val len = kotlin.math.hypot(dx, dy)
            if (len == 0.0) continue
            val projections = openingPoints.map {
                ((it.x - p.x) * dx + (it.y - p.y) * dy) / len
            }
            val overlap = minOf(len, projections.max()) -
                maxOf(0.0, projections.min())
            if (overlap <= 0.0) continue
            val depth = openingPoints.minOf { point ->
                val t = (((point.x - p.x) * dx +
                    (point.y - p.y) * dy) / (len * len))
                    .coerceIn(0.0, 1.0)
                kotlin.math.hypot(
                    point.x - (p.x + t * dx),
                    point.y - (p.y + t * dy),
                )
            }
            if (depth + Simulator.PLAYER_RADIUS <= 48.0 &&
                depth + Simulator.PLAYER_RADIUS <=
                Simulator.USE_RANGE.toDouble()
            ) proven = true
        }
        return proven
    }

    /** Validate one seam and, if it can be grafted, return its plan.
     *  Every failure appends a reason and returns null; nothing is
     *  mutated here. */
    private fun planSeam(
        baked: BakedStitch,
        seam: ClusterSeam,
        src: OriginPlacement,
        dst: OriginPlacement,
        options: SeamCorridorOptions,
        assemblies: List<TriggerAssembly>,
        unified: Boolean,
        triggerSectors: List<Int>,
        errs: MutableList<String>,
    ): Plan? {
        val map = baked.map
        val tag = "CORRIDOR ${seam.id}"
        var ok = true
        fun fail(reason: String) {
            errs += "$tag: $reason"
            ok = false
        }

        val xs = src.bounds.x2
        val xd = dst.bounds.x1
        if (xd - xs < options.minGap) {
            fail("void gap ${xd - xs} < minGap ${options.minGap}")
        }
        if (src.bounds.x1 >= xs || dst.bounds.x2 <= xd) {
            fail("placements not shelf-ordered west->east")
        }

        if (seam.kind != "mainline" || !seam.physical) {
            fail(
                "seam kind ${seam.kind} physical=${seam.physical} " +
                    "is hard-virtual; never grafted",
            )
            return null
        }
        // Sector-special-11 trigger sectors (R35) have no
        // authored portal line to cut -- the exit is standing
        // in the damaging sector until health drops below 11.
        // A seam carrying one (sector-only, or beside a line
        // assembly) airlocks at best; grafting the line portal
        // while stranding the sector exit would invent a
        // crossing the authored gating does not prove, and
        // GREEN/GRAFTED stays true-graft-only.
        if (triggerSectors.isNotEmpty()) {
            fail(
                "sector-special-11 trigger sectors " +
                    "$triggerSectors: damaging-exit sector has " +
                    "no authored portal line to cut; true graft " +
                    "cuts a single authored portal line only, " +
                    "sector triggers airlock at best",
            )
            return null
        }
        val assembly = assemblies.firstOrNull()
        if (assembly == null) {
            fail("no trigger assembly and no sector trigger")
            return null
        }
        // Assembly proof cleared the count gate; a true graft
        // still cuts exactly one authored portal line. A
        // segmented exit wall or closed perimeter (R30 unified
        // assemblies included) is an airlock candidate, never a
        // graft -- never silently pick one segment to cut, and
        // GREEN/GRAFTED stays true-graft-only. The R34 unified
        // choice -1 is airlock-only by construction, even when
        // it happens to cover a single assembly/segment.
        if (unified) {
            val segments = assemblies.sumOf { it.lineIndices.size }
            fail(
                "trigger assembly has $segments unified " +
                    "segments across ${assemblies.size} " +
                    "assemblies (spec choice -1 = ALL); true " +
                    "graft cuts a single authored portal line " +
                    "only, unified sets airlock at best",
            )
            return null
        }
        if (assembly.lineIndices.size != 1) {
            fail(
                "trigger assembly has ${assembly.lineIndices.size} " +
                    "segments ${assembly.lineIndices} " +
                    "grouping=${assembly.grouping}; true graft " +
                    "cuts a single authored portal line only",
            )
            return null
        }
        val srcLineIdx = assembly.lineIndices[0]
        val srcLine = map.linedefs.getOrNull(srcLineIdx)
        if (srcLine == null) {
            fail("trigger line $srcLineIdx out of bounds")
            return null
        }
        val srcSpan = verticalSpan(map, srcLine, xs)
        if (srcSpan == null) {
            fail(
                "trigger line $srcLineIdx is not a one-sided vertical " +
                    "wall on the source east edge x=$xs",
            )
            return null
        }
        if (srcLine.special != 0) {
            fail("trigger line special ${srcLine.special} not inert")
        }
        val srcSector = map.sidedefs.getOrNull(srcLine.side0)?.sector
        if (srcSector == null || srcSector !in map.sectors.indices) {
            fail("trigger line front sector unresolvable")
            return null
        }

        val entry = dst.entryPoint
        if (entry == null) {
            fail("${dst.origin} has no entry point to prove entry sector")
            return null
        }
        val entrySector = map.sectorIndexAt(entry.x, entry.y)
        if (entrySector == null) {
            fail("${dst.origin} entry point resolves to no sector")
            return null
        }
        // Destination portal candidates: one-sided vertical walls on
        // the west edge fronting the entry sector, aligned enough
        // with the source wall for a straight portal. Deterministic
        // choice: greatest y-overlap, then lowest linedef index.
        val need = options.portalWidth + 2 * options.minStub
        var bestLine = -1
        var bestOverlap = -1
        var bestLo = 0
        var bestHi = 0
        for ((idx, line) in map.linedefs.withIndex()) {
            val span = verticalSpan(map, line, xd) ?: continue
            if (map.sidedefs.getOrNull(line.side0)?.sector != entrySector) {
                continue
            }
            val lo = maxOf(span.first, srcSpan.first)
            val hi = minOf(span.last, srcSpan.last)
            if (hi - lo >= need && hi - lo > bestOverlap) {
                bestLine = idx; bestOverlap = hi - lo; bestLo = lo; bestHi = hi
            }
        }
        if (bestLine < 0) {
            fail(
                "no one-sided west-edge wall of ${dst.origin} entry " +
                    "sector $entrySector aligns with the source portal " +
                    "wall for a straight ${options.portalWidth}-wide " +
                    "corridor (need y-overlap >= $need)",
            )
            return null
        }
        val centre = (bestLo + bestHi) / 2
        val y0 = centre - options.portalWidth / 2
        val y1 = y0 + options.portalWidth
        val midY = (y0 + y1) / 2

        // Prove the portal sectors are really the sectors west /
        // east of the openings, not just sidedef claims.
        if (map.sectorIndexAt(xs - 32, midY) != srcSector) {
            fail("sector west of source portal is not $srcSector")
        }
        if (map.sectorIndexAt(xd + 32, midY) != entrySector) {
            fail("sector east of destination portal is not $entrySector")
        }
        val srcSec = map.sectors[srcSector]
        val dstSec = map.sectors[entrySector]
        if (srcSec.special == SECRET_SPECIAL ||
            dstSec.special == SECRET_SPECIAL
        ) {
            fail("portal sector is secret (special 9); never cut")
        }
        if (kotlin.math.abs(srcSec.floorHeight - dstSec.floorHeight) >
            options.maxFloorStep
        ) {
            fail(
                "floor step ${srcSec.floorHeight}->${dstSec.floorHeight} " +
                    "exceeds maxFloorStep ${options.maxFloorStep}",
            )
        }
        val corridorFloor = maxOf(srcSec.floorHeight, dstSec.floorHeight)
        val corridorCeil = minOf(srcSec.ceilingHeight, dstSec.ceilingHeight)
        if (corridorCeil - corridorFloor < options.minClearance) {
            fail(
                "corridor headroom ${corridorCeil - corridorFloor} < " +
                    "minClearance ${options.minClearance}",
            )
        }
        for (thing in map.things) {
            if (thing.x in (xs + 1) until xd && thing.y in (y0 + 1) until y1) {
                fail("thing type ${thing.type} inside corridor rectangle")
                break
            }
        }
        // Each split line must own exactly one unsplit seg, so the
        // portal opening can take over its render slot.
        for ((label, idx) in listOf("source" to srcLineIdx, "destination" to bestLine)) {
            val line = map.linedefs[idx]
            val segs = map.segs.filter { it.linedef == idx }
            if (segs.size != 1 || segs[0].side != 0 ||
                segs[0].v1 != line.v1 || segs[0].v2 != line.v2
            ) {
                fail(
                    "$label portal line $idx has ${segs.size} segs " +
                        "(want exactly 1 unsplit side-0 seg)",
                )
            }
        }
        if (!ok) return null
        return Plan(
            SeamCrossing.GRAFTED, assembly, seam, src, dst,
            srcLineIdx, bestLine, srcSector, entrySector, xs, xd, y0, y1,
        )
    }

    /** Y-span of [line] if it is a one-sided vertical wall at x=[x],
     *  else null. */
    private fun verticalSpan(map: MapData, line: Linedef, x: Int): IntRange? {
        if (line.side1 >= 0) return null
        val a = map.vertexes.getOrNull(line.v1) ?: return null
        val b = map.vertexes.getOrNull(line.v2) ?: return null
        if (a.x != x || b.x != x || a.y == b.y) return null
        return minOf(a.y, b.y)..maxOf(a.y, b.y)
    }

    /** Apply validated plans. Only called with zero errors. */
    private fun build(
        baked: BakedStitch,
        plans: List<Plan?>,
        outcomes: List<SeamOutcome>,
    ): GraftedStitch {
        val map = baked.map
        val vertexes = map.vertexes.toMutableList()
        val linedefs = map.linedefs.toMutableList()
        val sidedefs = map.sidedefs.toMutableList()
        val sectors = map.sectors.toMutableList()
        val segs = map.segs.toMutableList()
        val subsectors = map.subsectors.toMutableList()
        val tagged = baked.taggedLines.toMutableList()
        val seamTriggers = baked.seamTriggerLines
            .mapValues { it.value.toList() }.toMutableMap()
        val corridors = mutableListOf<SeamCorridorInfo>()
        val corridorSubsectors = mutableListOf<Int>()

        fun addVertex(x: Int, y: Int): Int {
            vertexes += Vertex(x, y)
            return vertexes.size - 1
        }
        fun addSidedef(from: Sidedef, sector: Int, middle: String): Int {
            sidedefs += from.copy(sector = sector, middleTexture = middle)
            return sidedefs.size - 1
        }

        // Split one portal wall into stub/portal/stub. Returns the
        // portal linedef index; corridor-subsector segs are appended
        // to [corridorSegs]. The authored seg is retargeted to the
        // portal segment in place.
        fun splitPortal(
            plan: Plan,
            lineIdx: Int,
            corridorSector: Int,
            corridorSegs: MutableList<Seg>,
        ): Int {
            val line = linedefs[lineIdx]
            val a = vertexes[line.v1]
            val b = vertexes[line.v2]
            val north = b.y > a.y
            val q0 = addVertex(a.x, if (north) plan.y0 else plan.y1)
            val q1 = addVertex(a.x, if (north) plan.y1 else plan.y0)
            val front = sidedefs[line.side0]
            // Stub 1 keeps the authored index/flags; stub 2 is a copy.
            linedefs[lineIdx] = line.copy(v2 = q0)
            linedefs += line.copy(v1 = q1)
            val stub2Idx = linedefs.size - 1
            var flags = line.flags and FLAG_IMPASSABLE.inv() and
                FLAG_BLOCK_PLAYERS.inv()
            flags = flags or FLAG_TWOSIDED
            if (plan.seam.soundBlocked) flags = flags or FLAG_SOUNDBLOCK
            linedefs += Linedef(
                v1 = q0, v2 = q1, flags = flags, special = 0, tag = 0,
                side0 = addSidedef(front, front.sector, "-"),
                side1 = addSidedef(front, corridorSector, "-"),
            )
            val portalIdx = linedefs.size - 1
            val segIdx = segs.indexOfFirst { it.linedef == lineIdx }
            segs[segIdx] = segs[segIdx].copy(
                v1 = q0, v2 = q1, linedef = portalIdx, side = 0,
            )
            corridorSegs += Seg(line.v1, q0, 0, lineIdx, 0, 0)
            corridorSegs += Seg(q1, line.v2, 0, stub2Idx, 0, 0)
            corridorSegs += Seg(q1, q0, 0, portalIdx, 1, 0)
            // Automap tags: stub 2 inherits the authored line's tag;
            // the portal is seam-tagged (hidden until approached).
            baked.taggedLines.firstOrNull { it.index == lineIdx }?.let {
                tagged += it.copy(index = stub2Idx)
            }
            tagged += TaggedLine(
                index = portalIdx, origin = plan.seam.id,
                flags = flags, seam = true,
            )
            return portalIdx
        }

        // Corridor index per adjacent pair, -1 for fallback seams
        // (no geometry synthesized for those; slab BSP partitions
        // origin-to-origin there).
        val corridorOfPlan = IntArray(plans.size) { -1 }
        for ((n, maybePlan) in plans.withIndex()) {
            val plan = maybePlan ?: continue
            corridorOfPlan[n] = corridors.size
            val srcSec = sectors[plan.srcSector]
            val dstSec = sectors[plan.dstSector]
            val airlock = plan.crossing == SeamCrossing.VOID_AIRLOCK
            val corridorSector = sectors.size
            sectors += if (airlock) {
                // Inherited floor/flats/light from the trigger
                // front sector; ceiling is planAirlock's
                // proven height (R38: inherited, or synthesized
                // up to floor + minClearance in the void only
                // when the inheritance sector was below player
                // height -- authored sectors never mutated).
                Sector(
                    floorHeight = srcSec.floorHeight,
                    ceilingHeight = plan.airlockCeilingHeight
                        ?: srcSec.ceilingHeight,
                    floorFlat = srcSec.floorFlat,
                    ceilingFlat = srcSec.ceilingFlat,
                    lightLevel = srcSec.lightLevel,
                    special = 0,
                    tag = StitchBake.SEAM_TAG_FLOOR + n,
                )
            } else {
                Sector(
                    floorHeight = maxOf(srcSec.floorHeight, dstSec.floorHeight),
                    ceilingHeight = minOf(srcSec.ceilingHeight, dstSec.ceilingHeight),
                    floorFlat = srcSec.floorFlat,
                    ceilingFlat = srcSec.ceilingFlat,
                    lightLevel = (srcSec.lightLevel + dstSec.lightLevel) / 2,
                    special = 0,
                    tag = StitchBake.SEAM_TAG_FLOOR + n,
                )
            }
            val corridorSegs = mutableListOf<Seg>()
            var srcPortal = -1
            var dstPortal = -1
            if (!airlock) {
                srcPortal = splitPortal(plan, plan.srcLine, corridorSector, corridorSegs)
                dstPortal = splitPortal(plan, plan.dstLine, corridorSector, corridorSegs)
            }

            // Rectangle walls, front side = corridor. Graft: north
            // + south only (portals close east/west). Airlock: all
            // four walls one-sided and impassable -- the sector is
            // enclosed in the void, entered/exited only by host
            // teleport, append-only (no authored wall cut).
            val triggerLine = plan.assembly?.lineIndices?.firstOrNull()
                ?.let { map.linedefs.getOrNull(it) }
            val srcFront = sidedefs[
                if (!airlock) {
                    map.linedefs[plan.srcLine].side0
                } else if (triggerLine != null) {
                    triggerLine.side0
                } else {
                    // Sector-only airlock (R35): inherit from
                    // the lowest-index sidedef fronting the
                    // trigger sector; planAirlock proved one
                    // exists.
                    sidedefs.indexOfFirst {
                        it.sector == plan.triggerSectors.first()
                    }
                }
            ]
            val nw0 = addVertex(plan.xs, plan.y1)
            val nw1 = addVertex(plan.xd, plan.y1)
            val sw0 = addVertex(plan.xd, plan.y0)
            val sw1 = addVertex(plan.xs, plan.y0)
            val wallFlags = FLAG_IMPASSABLE or
                if (airlock || plan.seam.soundBlocked) {
                    FLAG_SOUNDBLOCK
                } else 0
            fun addWall(v1: Int, v2: Int): Int {
                linedefs += Linedef(
                    v1, v2, wallFlags, 0, 0,
                    addSidedef(
                        srcFront, corridorSector,
                        srcFront.middleTexture,
                    ), -1,
                )
                val idx = linedefs.size - 1
                tagged += TaggedLine(
                    index = idx, origin = plan.seam.id,
                    flags = wallFlags, seam = true,
                )
                return idx
            }
            // Front is right of direction: north wall eastbound,
            // south westbound, west wall southbound, east northbound.
            val northIdx = addWall(nw0, nw1)
            val southIdx = addWall(sw0, sw1)
            val wallSegs = mutableListOf(
                Seg(nw0, nw1, 0, northIdx, 0, 0),
                Seg(sw0, sw1, 0, southIdx, 0, 0),
            )
            if (airlock) {
                val westIdx = addWall(nw0, sw1)
                val eastIdx = addWall(sw0, nw1)
                wallSegs += Seg(nw0, sw1, 0, westIdx, 0, 0)
                wallSegs += Seg(sw0, nw1, 0, eastIdx, 0, 0)
            }

            val allCorridorSegs = wallSegs + corridorSegs
            subsectors += Subsector(allCorridorSegs.size, segs.size)
            corridorSubsectors += subsectors.size - 1
            segs += allCorridorSegs

            if (!airlock) seamTriggers[plan.seam.id] = listOf(srcPortal)
            corridors += SeamCorridorInfo(
                seamId = plan.seam.id,
                srcOrigin = plan.src.origin,
                dstOrigin = plan.dst.origin,
                sectorIndex = corridorSector,
                srcSector = plan.srcSector,
                dstSector = plan.dstSector,
                srcPortalLine = srcPortal,
                dstPortalLine = dstPortal,
                rect = StitchMask.Extent(plan.xs, plan.y0, plan.xd, plan.y1),
                crossing = plan.crossing,
                // Unified choice -1: every assembly's segments
                // fire the one airlock (R34), ascending.
                triggerLines = plan.assemblies
                    .flatMap { it.lineIndices }.sorted(),
                triggerSectors = plan.triggerSectors,
                synthesizedCeiling = airlock &&
                    (plan.airlockCeilingHeight ?: srcSec.ceilingHeight) >
                    srcSec.ceilingHeight,
                airlockCeilingHeight = if (
                    airlock &&
                    (plan.airlockCeilingHeight ?: srcSec.ceilingHeight) >
                    srcSec.ceilingHeight
                ) {
                    plan.airlockCeilingHeight
                } else {
                    null
                },
            )
        }

        // Slab BSP over [origin, corridor, origin, ...]: origin
        // subtrees verbatim (node prefix), separators dropped.
        val originNodeTotal = baked.placements.sumOf { it.nodeCount }
        val nodes = map.nodes.take(originNodeTotal).toMutableList()
        data class Slab(val x1: Int, val x2: Int, val box: BBox, val child: Int)
        val slabs = mutableListOf<Slab>()
        for ((i, p) in baked.placements.withIndex()) {
            slabs += Slab(
                p.bounds.x1, p.bounds.x2,
                BBox(p.bounds.y2, p.bounds.y1, p.bounds.x1, p.bounds.x2),
                p.rootChild,
            )
            if (i < corridorOfPlan.size && corridorOfPlan[i] >= 0) {
                val ci = corridorOfPlan[i]
                val r = corridors[ci].rect
                slabs += Slab(
                    r.x1, r.x2, BBox(r.y2, r.y1, r.x1, r.x2),
                    Node.SUBSECTOR_FLAG or corridorSubsectors[ci],
                )
            }
        }
        fun groupBox(range: IntRange): BBox {
            var top = Int.MIN_VALUE; var bottom = Int.MAX_VALUE
            var left = Int.MAX_VALUE; var right = Int.MIN_VALUE
            for (i in range) {
                val b = slabs[i].box
                top = maxOf(top, b.top); bottom = minOf(bottom, b.bottom)
                left = minOf(left, b.left); right = maxOf(right, b.right)
            }
            return BBox(top, bottom, left, right)
        }
        fun buildSlab(range: IntRange): Int {
            if (range.first == range.last) return slabs[range.first].child
            val mid = (range.first + range.last) / 2
            val west = range.first..mid
            val east = (mid + 1)..range.last
            val leftChild = buildSlab(west)
            val rightChild = buildSlab(east)
            // Partition on the boundary plane x = west.x2 (= east.x1
            // at origin/corridor joins): under MapData's side test
            // (dx=0, dy=1) points east take the right child.
            nodes += Node(
                x = slabs[mid].x2, y = 0, dx = 0, dy = 1,
                rightBox = groupBox(east), leftBox = groupBox(west),
                rightChild = rightChild, leftChild = leftChild,
            )
            return nodes.size - 1
        }
        buildSlab(slabs.indices)

        // REJECT: authored bits preserved at the new stride; each
        // corridor sector can-see only itself + its portal sectors.
        val oldTotal = map.sectors.size
        val total = sectors.size
        val reject = ByteArray((total.toLong() * total + 7).toInt() / 8)
        fun setBit(a: Int, b: Int) {
            val idx = a.toLong() * total + b
            reject[(idx / 8).toInt()] =
                (reject[(idx / 8).toInt()].toInt() or
                    (1 shl (idx % 8).toInt())).toByte()
        }
        for (a in 0 until total) {
            for (b in 0 until total) {
                val blocked = if (a < oldTotal && b < oldTotal) {
                    val srcIdx = a * oldTotal + b
                    val byte = map.reject.getOrNull(srcIdx / 8)
                    byte != null && byte.toInt() and (1 shl (srcIdx % 8)) != 0
                } else {
                    val corridor = corridors.firstOrNull {
                        it.sectorIndex == a || it.sectorIndex == b
                    }
                    val other = if (corridor?.sectorIndex == a) b else a
                    // Grafted corridor can-see its portal sectors;
                    // void airlock is REJECT-isolated (itself only):
                    // no monster/sound path into either origin.
                    corridor == null || other !in if (
                        corridor.crossing == SeamCrossing.VOID_AIRLOCK
                    ) {
                        setOf(corridor.sectorIndex)
                    } else {
                        setOf(
                            corridor.sectorIndex,
                            corridor.srcSector,
                            corridor.dstSector,
                        )
                    }
                }
                if (blocked) setBit(a, b)
            }
        }

        val notes = baked.notes.filterNot {
            it.contains("seam corridor geometry not synthesised")
        } + corridors.map {
            if (it.crossing == SeamCrossing.VOID_AIRLOCK) {
                "seam void airlock (host-assisted, NOT grafted) " +
                    "${it.seamId}: sector ${it.sectorIndex} rect " +
                    "${it.rect} trigger assembly lines " +
                    "${it.triggerLines}" +
                    if (baked.spec.triggerAssemblyChoices[it.seamId] ==
                        StitchClusterSpec.ALL_ASSEMBLIES
                    ) {
                        " (unified choice -1: all assemblies, " +
                            "any segment fires)"
                    } else {
                        ""
                    } +
                    "; host teleports in at the " +
                    "authored exit and out at destination entry; " +
                    "one-way, REJECT-isolated" +
                    if (it.triggerSectors.isNotEmpty()) {
                        "; sector-special-11 trigger sectors " +
                            "${it.triggerSectors} fire at health " +
                            "below 11 inside the sector " +
                            "(authored gating, host-suppressed " +
                            "playsim exit)"
                    } else {
                        ""
                    } +
                    if (it.synthesizedCeiling) {
                        "; synthesized ceiling raised " +
                            "${sectors[it.srcSector].ceilingHeight}" +
                            "->${it.airlockCeilingHeight} " +
                            "(inherited floor + minClearance, " +
                            "void sector only, authored sectors " +
                            "unchanged; standable segment front " +
                            "proven in the same assembly, " +
                            "still NOT GRAFTED)"
                    } else {
                        ""
                    }
            } else {
                "seam corridor grafted ${it.seamId}: sector " +
                    "${it.sectorIndex} rect ${it.rect} portals " +
                    "${it.srcPortalLine}/${it.dstPortalLine}; host " +
                    "still owns key reset/checkpoint/origin entry " +
                    "at the portal"
            }
        } + outcomes.filter {
            it.crossing == SeamCrossing.HOST_DRIVEN_FALLBACK
        }.map {
            "seam ${it.seamId} host-driven fallback in mixed " +
                "cluster: ${it.denialReasons.joinToString("; ")}"
        }
        val graftedMap = MapData(
            name = map.name,
            things = map.things,
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = vertexes,
            segs = segs,
            subsectors = subsectors,
            nodes = nodes,
            sectors = sectors,
            rejectSize = reject.size,
            blockmap = StitchBake.buildBlockmap(vertexes, linedefs),
            reject = reject,
        )
        return GraftedStitch(
            baked = BakedStitch(
                spec = baked.spec,
                map = graftedMap,
                placements = baked.placements,
                taggedLines = tagged.sortedBy { it.index },
                sectorOrigins = baked.sectorOrigins,
                secretSectors = baked.secretSectors,
                seamTriggerLines = seamTriggers,
                spanX = baked.spanX,
                spanY = baked.spanY,
                notes = notes,
                seamTriggerAssemblies = baked.seamTriggerAssemblies,
                seamSectorExitTriggers = baked.seamSectorExitTriggers,
            ),
            corridors = corridors,
            outcomes = outcomes,
        )
    }
}
