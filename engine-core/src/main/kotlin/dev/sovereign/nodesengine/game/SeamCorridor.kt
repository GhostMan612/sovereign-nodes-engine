package dev.sovereign.nodesengine.game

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
 * Fail-closed, all-or-nothing: every seam is validated before any
 * geometry is touched, and any failure returns
 * [SeamCorridorResult.Denied] with all reasons and the input
 * [BakedStitch] untouched -- the host-driven crossing remains the
 * fallback, exactly as before this lane. The gates are the point:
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
    /** Minimum corridor headroom (ceiling - floor). */
    val minClearance: Int = 64,
)

/** One grafted corridor: where it is and what it connects. */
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
)

class GraftedStitch(
    val baked: BakedStitch,
    val corridors: List<SeamCorridorInfo>,
) {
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
            seamApproachSectors = corridors.groupBy(
                { it.srcSector }, { it.seamId },
            ).mapValues { it.value.toSet() },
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

    private class Plan(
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
            options.maxFloorStep < 0 || options.minClearance < 1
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
        var nodeCursor = 0
        for (p in placements) {
            if (p.nodeOffset != nodeCursor || p.rootChild < 0 ||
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
        if (map.subsectors.size + placements.size >= 0x8000 ||
            map.nodes.size + 2 * placements.size >= 0x8000
        ) {
            errs += "CORRIDOR ${baked.spec.name}: lump too large for " +
                "u15 BSP child references after graft"
        }

        val internal = baked.spec.seams.filter {
            it.physical && it.src in baked.spec.origins &&
                it.dst in baked.spec.origins
        }
        val plans = mutableListOf<Plan>()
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
                continue
            }
            planSeam(baked, seams[0], src, dst, options, errs)
                ?.let { plans += it }
        }
        if (errs.isNotEmpty()) return SeamCorridorResult.Denied(errs)
        return SeamCorridorResult.Ok(build(baked, plans))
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

        val triggers = baked.seamTriggerLines[seam.id].orEmpty()
        if (triggers.size != 1) {
            fail(
                "want exactly 1 recorded trigger line, have " +
                    "${triggers.size} (host must place/choose the portal)",
            )
            return null
        }
        val srcLineIdx = triggers[0]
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
            seam, src, dst, srcLineIdx, bestLine,
            srcSector, entrySector, xs, xd, y0, y1,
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
    private fun build(baked: BakedStitch, plans: List<Plan>): GraftedStitch {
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

        for ((n, plan) in plans.withIndex()) {
            val srcSec = sectors[plan.srcSector]
            val dstSec = sectors[plan.dstSector]
            val corridorSector = sectors.size
            sectors += Sector(
                floorHeight = maxOf(srcSec.floorHeight, dstSec.floorHeight),
                ceilingHeight = minOf(srcSec.ceilingHeight, dstSec.ceilingHeight),
                floorFlat = srcSec.floorFlat,
                ceilingFlat = srcSec.ceilingFlat,
                lightLevel = (srcSec.lightLevel + dstSec.lightLevel) / 2,
                special = 0,
                tag = StitchBake.SEAM_TAG_FLOOR + n,
            )
            val corridorSegs = mutableListOf<Seg>()
            val srcPortal = splitPortal(plan, plan.srcLine, corridorSector, corridorSegs)
            val dstPortal = splitPortal(plan, plan.dstLine, corridorSector, corridorSegs)

            // Corridor side walls. Front side is the right of the
            // direction: north wall runs east (front = south =
            // corridor), south wall runs west (front = north).
            val srcFront = sidedefs[map.linedefs[plan.srcLine].side0]
            val nw0 = addVertex(plan.xs, plan.y1)
            val nw1 = addVertex(plan.xd, plan.y1)
            val sw0 = addVertex(plan.xd, plan.y0)
            val sw1 = addVertex(plan.xs, plan.y0)
            val wallFlags = FLAG_IMPASSABLE or
                if (plan.seam.soundBlocked) FLAG_SOUNDBLOCK else 0
            linedefs += Linedef(
                nw0, nw1, wallFlags, 0, 0,
                addSidedef(srcFront, corridorSector, srcFront.middleTexture), -1,
            )
            val northIdx = linedefs.size - 1
            linedefs += Linedef(
                sw0, sw1, wallFlags, 0, 0,
                addSidedef(srcFront, corridorSector, srcFront.middleTexture), -1,
            )
            val southIdx = linedefs.size - 1
            // North/south wall segs lead the corridor subsector:
            // sectorIndexAt resolves a subsector by its FIRST seg's
            // front sector, so that seg must front the corridor,
            // not a portal stub fronting an origin sector.
            val wallSegs = listOf(
                Seg(nw0, nw1, 0, northIdx, 0, 0),
                Seg(sw0, sw1, 0, southIdx, 0, 0),
            )
            for (idx in listOf(northIdx, southIdx)) {
                tagged += TaggedLine(
                    index = idx, origin = plan.seam.id,
                    flags = wallFlags, seam = true,
                )
            }

            val allCorridorSegs = wallSegs + corridorSegs
            subsectors += Subsector(allCorridorSegs.size, segs.size)
            corridorSubsectors += subsectors.size - 1
            segs += allCorridorSegs

            seamTriggers[plan.seam.id] = listOf(srcPortal)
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
            if (i < corridors.size) {
                val r = corridors[i].rect
                slabs += Slab(
                    r.x1, r.x2, BBox(r.y2, r.y1, r.x1, r.x2),
                    Node.SUBSECTOR_FLAG or corridorSubsectors[i],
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
                    corridor == null || other !in setOf(
                        corridor.sectorIndex,
                        corridor.srcSector,
                        corridor.dstSector,
                    )
                }
                if (blocked) setBit(a, b)
            }
        }

        val notes = baked.notes.filterNot {
            it.contains("seam corridor geometry not synthesised")
        } + corridors.map {
            "seam corridor grafted ${it.seamId}: sector ${it.sectorIndex} " +
                "rect ${it.rect} portals ${it.srcPortalLine}/${it.dstPortalLine}; " +
                "host still owns key reset/checkpoint/origin entry at the portal"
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
            ),
            corridors = corridors,
        )
    }
}
