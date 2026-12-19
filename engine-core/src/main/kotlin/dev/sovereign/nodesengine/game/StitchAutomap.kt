package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData

/**
 * Automap rendering-path wiring for [StitchMask] (UltraDooM Round 3,
 * lane 02 E1M4+E1M5, lane 04 E1M6+E1M7). Attaching a binding to
 * [AutomapState.stitch] switches `Automap.draw` from the legacy
 * explored-sector test to per-line R1-R9 decisions; leaving it null
 * keeps the legacy path byte-identical (Classic / unstitched maps).
 *
 * Fail-closed contract, deliberate at every seam:
 * - A linedef with no [TaggedLine] never draws in stitched mode. The
 *   bake must tag every line of the merged lump; a missing tag is a
 *   bake bug and must hide, not leak through the legacy path.
 * - Legacy reveal inputs (`Simulator.automapRevealAll`, the
 *   `"automap"` computer-area-map powerup) do NOT bypass masking in
 *   stitched mode. The only bypass is [MaskState.iddt] (dev cheat,
 *   rejected in release by [ClusterPlan.validate]). The computer map
 *   reveals only the origin recorded by [onComputerMapPickup] at
 *   pickup time; `Automap.draw` never infers a pickup origin from
 *   where the player happens to stand when the map is opened, so
 *   backtracking before first opening the automap cannot re-scope
 *   the reveal to the wrong former map.
 * - Origin entry is the host/seam layer's call
 *   ([E1M4E1M5Cluster.enterCluster] / [MaskState.enterOrigin]):
 *   checkpoint arming and key reset ride on first entry, so the
 *   automap must not silently enter an origin first and steal that
 *   signal. Until the host enters an origin, its lines stay hidden
 *   (R1) even if sectors there somehow read as explored.
 * - [syncFromSim] only records knowledge the player legitimately
 *   earned by walking: lines bordering explored sectors of an
 *   *entered* origin become seen, explored secret sectors of an
 *   entered origin become entered secrets, and occupying a seam
 *   approach sector approaches that seam. Explored sectors of an
 *   unentered origin record nothing, so entering that origin later
 *   does not retroactively reveal geometry glimpsed (or leaked)
 *   beforehand -- the R9 vista rule applied to the sync path.
 *
 * Cosmetic only: nothing here touches playsim state or its hash.
 * [MaskState] persistence (SNSV) remains the save lane's bump; the
 * binding is rebuilt from bake tags + restored mask state.
 *
 * Clean-room: original code over the lane-06 masking rules; no map
 * payload, no BYO/import path -- tags are bake-time data supplied by
 * the caller, exactly as [StitchMask.tagOrigin] already requires.
 */
class StitchAutomapBinding(
    lines: List<TaggedLine>,
    val state: MaskState = MaskState(),
    /** Merged-lump sector index -> former-map id ("E1M4"). */
    val sectorOrigins: Map<Int, String> = emptyMap(),
    /** Merged-lump sector index -> secret id ("E1M5:S42"). */
    val secretSectors: Map<Int, String> = emptyMap(),
    /** Merged-lump sector index -> seam ids approached from it. */
    val seamApproachSectors: Map<Int, Set<String>> = emptyMap(),
) {
    private val byIndex: Map<Int, TaggedLine>

    init {
        require(lines.all { it.index >= 0 }) { "tagged line index must be >= 0" }
        require(lines.distinctBy { it.index }.size == lines.size) {
            "duplicate tagged line index: bake tags must be unique per merged lump"
        }
        byIndex = lines.associateBy { it.index }
    }

    /** All bake tags, for bounds/zoom-to-fit and integrator checks. */
    val lines: List<TaggedLine> get() = byIndex.values.toList()

    fun tagged(index: Int): TaggedLine? = byIndex[index]

    /**
     * R1-R9 decision for merged-lump linedef [index]. Untagged lines
     * are hidden (fail-closed), never legacy-drawn.
     */
    fun decision(index: Int): MaskDecision {
        val line = byIndex[index]
            ?: return MaskDecision(false, DrawStyle.HIDDEN, "untagged-line")
        return StitchMask.visible(line, state)
    }

    /**
     * Record walked knowledge from [sim] into [state]. Idempotent and
     * monotone; called by `Automap.draw` before deciding lines, and
     * safe for the host to call per tic. Never enters an origin,
     * never scopes a computer map, never credits campaign secrets
     * (the simulator's own secret count is untouched).
     */
    fun syncFromSim(sim: Simulator) {
        val explored = sim.exploredSectors
        if (explored.isNotEmpty()) {
            for ((index, def) in sim.map.linedefs.withIndex()) {
                val line = byIndex[index] ?: continue
                if (!line.seam && !state.entered(line.origin)) continue
                val front = sim.map.sidedefs.getOrNull(def.side0)?.sector ?: -1
                val back = sim.map.sidedefs.getOrNull(def.side1)?.sector ?: -1
                if (front in explored || back in explored) {
                    state.markSeen(line, Sighting.WALK)
                }
            }
            for (sector in explored) {
                val secret = secretSectors[sector] ?: continue
                val origin = secret.substringBefore(':')
                if (state.entered(origin)) state.enterSecret(secret)
            }
        }
        val here = sim.playerSector
        if (here >= 0) {
            seamApproachSectors[here]?.forEach { state.approachSeam(it) }
        }
    }

    /**
     * Host hook for the computer-area-map pickup event: scopes the
     * grey reveal to the origin the player is in *now*. Returns false
     * (and reveals nothing) outside an entered origin.
     */
    fun onComputerMapPickup(): Boolean = state.pickupComputerMap()

    /**
     * Palette index for a draw decision. SECRET_DISGUISED overrides
     * the legacy special-line yellow: a secret boundary with a linedef
     * special must read as a plain one-sided wall, or the colour
     * announces the door the disguise exists to hide.
     */
    fun colorFor(decision: MaskDecision, def: Linedef): Int = when (decision.style) {
        DrawStyle.HIDDEN -> 0
        DrawStyle.SECRET_DISGUISED -> Hud.RED
        DrawStyle.GREY -> Hud.BAR_BG
        DrawStyle.CONNECTOR -> Hud.GREEN
        DrawStyle.DEV -> Hud.GREEN
        DrawStyle.WALL -> if (def.special != 0) Hud.YELLOW else Hud.RED
        DrawStyle.TWO_SIDED -> if (def.special != 0) Hud.YELLOW else Hud.DIM
    }

    /**
     * Zoom/pan bounds from revealed lines only (see
     * [StitchMask.automapBounds]): the unentered former map's extent
     * must not leak as empty space. Null when nothing is revealed.
     */
    fun bounds(map: MapData, margin: Int = 256): StitchMask.Extent? {
        val extents = HashMap<Int, StitchMask.Extent>()
        for ((index, def) in map.linedefs.withIndex()) {
            if (index !in byIndex) continue
            val a = map.vertexes.getOrNull(def.v1) ?: continue
            val b = map.vertexes.getOrNull(def.v2) ?: continue
            extents[index] = StitchMask.Extent(a.x, a.y, b.x, b.y)
        }
        return StitchMask.automapBounds(lines, extents, state, margin)
    }

    companion object {
        /**
         * Bake-side factory for the E1M4+E1M5 cluster: tags both
         * former maps (E1M5 line/sector indices offset past E1M4's,
         * matching a shelf-packed merged lump in that order) and
         * derives sector origin/secret tables from sector specials.
         * Secret sectors are vanilla special 9, the same test
         * [StitchMask.tagOrigin] defaults to; Boom generalized
         * secrets are out of scope for this vanilla cluster.
         *
         * [seamLines] are the physical graft's connector lines; each
         * must be tagged seam=true with the internal seam id, at its
         * merged-lump index. [seamApproachSectors] maps merged sector
         * indices on the E1M4 side of the graft to that seam id.
         * Census counts (830+825 lines, 12 secrets) are bake facts
         * asserted by the integrator, not re-required here, so
         * synthetic fixtures bind through the same path.
         */
        fun forE1M4E1M5(
            e1m4: MapData,
            e1m5: MapData,
            seamLines: List<TaggedLine> = emptyList(),
            seamApproachSectors: Map<Int, Set<String>> = emptyMap(),
            state: MaskState = MaskState(),
        ): StitchAutomapBinding = forCluster(
            "E1M4", e1m4, "E1M5", e1m5,
            E1M4E1M5Cluster.internalSeam.id, seamLines, seamApproachSectors, state,
        )

        /** E1M6+E1M7 (Round 3 lane 04) through the same wiring as
         *  E1M4+E1M5 (lane 02): fresh [MaskState] per cluster is the
         *  caller's chapter-break contract; both origins hold a
         *  computer map, scoped per origin by [onComputerMapPickup]. */
        fun forE1M6E1M7(
            e1m6: MapData,
            e1m7: MapData,
            seamLines: List<TaggedLine> = emptyList(),
            seamApproachSectors: Map<Int, Set<String>> = emptyMap(),
            state: MaskState = MaskState(),
        ): StitchAutomapBinding = forCluster(
            "E1M6", e1m6, "E1M7", e1m7,
            E1M6E1M7Cluster.internalSeam.id, seamLines, seamApproachSectors, state,
        )

        /** E1M9 secret singleton (Round 4 lane 06): virtual-only map,
         *  masked through the same R1-R9 path; fresh [MaskState] is
         *  the caller's hard-break contract (see [E1M8E1M9Plan]). */
        fun forE1M9(
            e1m9: MapData,
            state: MaskState = MaskState(),
        ): StitchAutomapBinding = forSingleton("E1M9", e1m9, state)

        /** E1M8 boss singleton (Round 4 lane 06): arena unrevealed
         *  until the boss-exit seam is crossed; fresh [MaskState]. */
        fun forE1M8(
            e1m8: MapData,
            state: MaskState = MaskState(),
        ): StitchAutomapBinding = forSingleton("E1M8", e1m8, state)

        /** Single-origin factory for hard-break singletons (secret /
         *  boss maps that are never grafted). No seam lines: a
         *  singleton lump contains no connector geometry, so any
         *  seam-tagged line here would be a bake bug. */
        fun forSingleton(
            originId: String,
            map: MapData,
            state: MaskState = MaskState(),
        ): StitchAutomapBinding {
            require(originId.isNotBlank()) { "singleton origin must be non-blank" }
            val sectorOrigins = HashMap<Int, String>()
            map.sectors.indices.forEach { sectorOrigins[it] = originId }
            val secretSectors = HashMap<Int, String>()
            map.sectors.forEachIndexed { i, s ->
                if (s.special == 9) secretSectors[i] = "$originId:S$i"
            }
            return StitchAutomapBinding(
                lines = StitchMask.tagOrigin(map, originId),
                state = state,
                sectorOrigins = sectorOrigins,
                secretSectors = secretSectors,
            )
        }

        /** Shared two-origin shelf-pack factory (integrator, R3:
         *  lane02 wiring + lane04 cluster must not fork). Second
         *  origin line/sector indices offset past the first. */
        fun forCluster(
            firstId: String,
            first: MapData,
            secondId: String,
            second: MapData,
            internalSeamId: String,
            seamLines: List<TaggedLine> = emptyList(),
            seamApproachSectors: Map<Int, Set<String>> = emptyMap(),
            state: MaskState = MaskState(),
        ): StitchAutomapBinding {
            require(firstId.isNotBlank() && secondId.isNotBlank() && firstId != secondId) {
                "cluster origins must be distinct non-blank ids"
            }
            require(seamLines.all { it.seam && it.origin == internalSeamId }) {
                "seam lines must be tagged seam=true, origin=$internalSeamId"
            }
            val lineOffset = first.linedefs.size
            val sectorOffset = first.sectors.size
            val sectorOrigins = HashMap<Int, String>()
            first.sectors.indices.forEach { sectorOrigins[it] = firstId }
            second.sectors.indices.forEach { sectorOrigins[sectorOffset + it] = secondId }
            val secretSectors = HashMap<Int, String>()
            first.sectors.forEachIndexed { i, s ->
                if (s.special == 9) secretSectors[i] = "$firstId:S$i"
            }
            second.sectors.forEachIndexed { i, s ->
                if (s.special == 9) secretSectors[sectorOffset + i] = "$secondId:S$i"
            }
            return StitchAutomapBinding(
                lines = StitchMask.tagOrigin(first, firstId) +
                    StitchMask.tagOrigin(second, secondId, indexOffset = lineOffset) +
                    seamLines,
                state = state,
                sectorOrigins = sectorOrigins,
                secretSectors = secretSectors,
                seamApproachSectors = seamApproachSectors,
            )
        }
    }
}
