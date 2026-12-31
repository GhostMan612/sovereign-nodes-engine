package dev.sovereign.nodesengine.game

/**
 * Menu/campaign seam caller (UltraDooM Round 18, lane 01; Round 19
 * lane 01 extends preparation/routing to the E1M4+E1M5 rejoin
 * cluster; Round 21 lane 01 to the E1M6+E1M7 cluster, with E1M8
 * kept a boss singleton; Round 23 lane 02 to the E2M1-E2M4
 * cluster, with E2M5/E2M9/E2M8 kept singletons; Round 25 lane 01
 * to the E2M6+E2M7 Op3 graft, same singletons; Round 26 lane 01
 * to the E3M1+E3M2 Op3 final graft, E3M3/E3M8/E3M9 kept
 * single-map; Round 28 lane 01 adds the E3 continuation guard,
 * E3M3-E3M7 unassigned singletons, no new spec): the routing
 * decision between the
 * prepared stitched
 * clusters ([SeamHostSession], Round 17) and the existing
 * single-map start, plus the campaign position a cluster exit
 * advances from.
 *
 * Defaults (Phoenix-chosen under Glenn's "you choose"): a campaign
 * entry whose position is the first origin of a prepared cluster
 * routes through the stitch; anything else -- no prepared cluster,
 * a branch position, origins that are not the consecutive campaign
 * maps starting here -- fails closed to the single-map start, so
 * play is never blocked by the seam layer. A cluster exit advances
 * the campaign from the cluster's FINAL origin (the internal exits
 * were inert seam triggers; only the final origin's exit lines are
 * live), through the existing [CampaignAdvance] path: normal exit
 * lands on the map after the cluster, secret exit on the secret
 * target of the final origin (E1M3 -> E1M9), finale-ending cluster
 * crosses the chapter boundary with its usual carryover toll.
 *
 * Pure decision logic over [CampaignPosition]; no playsim, save, or
 * host state is touched here. Exactly-once advance is the shell's
 * latch (GameStateMachine.onLevelComplete); this object only says
 * where an exit advances FROM.
 */
object SeamCaller {

    sealed interface StartRoute {
        /** Start the prepared stitched cluster lump. */
        data class Stitch(val origins: List<String>) : StartRoute

        /** Existing single-map start; [reason] is for status/log. */
        data class SingleMap(val mapName: String, val reason: String) : StartRoute
    }

    /**
     * Route a campaign/menu entry at [position]. [preparedOrigins]
     * is the prepared seam-host session's spec origins, or null
     * when no cluster is prepared (pack without the maps, bake
     * denied): single-map, never an error.
     */
    fun routeStart(
        position: CampaignPosition,
        preparedOrigins: List<String>?,
    ): StartRoute {
        val single = position.mapLumpName()
        if (preparedOrigins.isNullOrEmpty()) {
            return StartRoute.SingleMap(single, "no stitch cluster prepared")
        }
        if (!isConsecutiveCluster(position, preparedOrigins)) {
            return StartRoute.SingleMap(
                single,
                "prepared cluster ${preparedOrigins.first()}.." +
                    "${preparedOrigins.last()} does not start at $single",
            )
        }
        return StartRoute.Stitch(preparedOrigins)
    }

    /**
     * Every campaign cluster the host prepares at pack install, in
     * route order (Round 19; E1M6+E1M7 added Round 21;
     * E2M1-E2M4 added Round 23; E2M6+E2M7 added Round 25;
     * E3M1+E3M2 added Round 26): the
     * Op1 opening E1M1+E1M2+E1M3, the rejoin E1M4+E1M5
     * (R49: plan definition merged to the E1M1-E1M5 mainline
     * cluster, H-SKIP lifted; runtime preparation stays on
     * the two sub-units until the hallway bake proof, so
     * E1M9 secret routing E1M3->E1M9->E1M4 is unchanged), the Op2
     * E1M6+E1M7 and E2M1+E2M2+E2M3+E2M4 grafts, and the Op3
     * E2M6+E2M7 and E3M1+E3M2 grafts. The hard-break singletons
     * are deliberately
     * absent: E1M9 is entered by secret exit as a single map and
     * returns to E1M4, where the rejoin cluster then routes;
     * E1M8 is the boss singleton entered by the virtual boss-exit
     * break from E1M7 as a single map, and its bridge exit lands
     * on E2M1, where the E2M1-E2M4 cluster then routes; that
     * cluster's exit lands on E2M5, the secret-host singleton,
     * whose normal exit lands on E2M6, where the E2M6+E2M7 graft
     * then routes (the plan's secret leg E2M5->E2M9->E2M6 is
     * declared in [E2M5E2M8E2M9Plan] and routed by the campaign
     * advance leg table since Round 26); E2M9 (secret) and E2M8 (boss, entered by
     * the E2M6+E2M7 boss-exit break, bridge exit to E3M1)
     * likewise start as single maps -- none is ever walked into
     * as a corridor or co-resident with a cluster. The E2M8
     * bridge exit lands on E3M1, where the E3M1+E3M2 graft then
     * routes; its chapter-break exit lands on E3M3, which the
     * stitch plan does not assign to any cluster (the Op1-Op3
     * roster ends at E3M2), so E3M3 starts as the single map,
     * as do the E3M8 boss finale and E3M9 secret map -- the
     * verified E3 secret leg E3M6->E3M9->E3M7 (Round 61,
     * [E3ContinuationPlan]) is routed by the campaign advance
     * leg table as single maps, never walked into as a
     * corridor. Round 28 adds no
     * seventh spec: E3M3-E3M7 stay unassigned singletons under
     * [E3ContinuationPlan] (no census/seam data to bake from),
     * and [isConsecutiveCluster] refuses any prepared cluster
     * starting there. Each spec
     * prepares independently fail-closed; one denied cluster
     * never unprepares the others.
     */
    fun campaignClusterSpecs(): List<StitchClusterSpec> = listOf(
        StitchBake.op1OpeningSpec(),
        StitchBake.op1RejoinSpec(),
        StitchBake.op2E1M6E1M7Spec(),
        StitchBake.op2E2M1E2M4Spec(),
        StitchBake.op3E2M6E2M7Spec(),
        StitchBake.op3E3M1E3M2Spec(),
    )

    /**
     * The campaign cluster spec starting exactly at [position], or
     * null when no cluster starts here (mid-cluster, secret map,
     * branch, later chapter): the host prepares this spec on
     * demand and otherwise starts the single map.
     */
    fun specForPosition(
        position: CampaignPosition,
        specs: List<StitchClusterSpec> = campaignClusterSpecs(),
    ): StitchClusterSpec? = specs.firstOrNull {
        isConsecutiveCluster(position, it.origins)
    }

    /**
     * Route over every prepared cluster (Round 19): stitch only
     * when some prepared origins are exactly the consecutive
     * campaign maps starting at [position]. Non-matching prepared
     * clusters (the opening cluster while standing at E1M4, say)
     * are ignored, never force-fit; no exact match fails closed
     * to the single-map start. If several exact matches are
     * prepared (a prefix cluster and the full cluster), the
     * longest wins deterministically -- two distinct exact matches
     * of equal length cannot exist, they would be identical.
     */
    fun routeStartPrepared(
        position: CampaignPosition,
        preparedClusters: Collection<List<String>>,
    ): StartRoute {
        val match = preparedClusters
            .filter { isConsecutiveCluster(position, it) }
            .maxByOrNull { it.size }
        if (match != null) return StartRoute.Stitch(match)
        val single = position.mapLumpName()
        return StartRoute.SingleMap(
            single,
            if (preparedClusters.isEmpty()) {
                "no stitch cluster prepared"
            } else {
                "no prepared cluster starts at $single"
            },
        )
    }

    /**
     * May a campaign/menu entry stitch [origins] when the baked
     * pack declares [manifestMap] as its entry map? A fresh entry
     * (campaign start position) honours the manifest: stitch only
     * the cluster the manifest starts in. A continuation position
     * (E1M4 after the opening cluster or the E1M9 secret return,
     * E1M6 after the rejoin cluster, E2M1 after the E1M8 bridge,
     * E2M6 after the E2M5 host exit, E3M1 after the E2M8 bridge)
     * is authoritative campaign state -- the manifest entry map
     * must not drag it back to E1M1 or block the rejoin /
     * E1M6+E1M7 / E2M1-E2M4 / E2M6+E2M7 / E3M1+E3M2 stitch.
     */
    fun mayStitchEntry(
        position: CampaignPosition,
        origins: List<String>,
        manifestMap: String?,
    ): Boolean {
        if (!isConsecutiveCluster(position, origins)) return false
        if (manifestMap == null) return true
        if (manifestMap == origins.first()) return true
        return !isFreshEntry(position)
    }

    /**
     * Single-map fallback for a campaign/menu entry: the manifest
     * entry map only for a fresh entry that declares one,
     * otherwise the campaign position's own map -- an unprepared
     * or denied E1M4+E1M5 cluster falls back to E1M4 single,
     * E1M6+E1M7 to E1M6 single, E2M1-E2M4 to E2M1 single,
     * E2M6+E2M7 to E2M6 single, and E3M1+E3M2 to E3M1 single,
     * never back to the manifest's E1M1.
     */
    fun entrySingleMap(
        position: CampaignPosition,
        manifestMap: String?,
    ): String =
        if (manifestMap != null && isFreshEntry(position)) {
            manifestMap
        } else {
            position.mapLumpName()
        }

    private fun isFreshEntry(position: CampaignPosition): Boolean =
        position.branch == null && position.chapterIndex == 0 &&
            position.mapIndex == 0

    /**
     * True iff [origins] are exactly the consecutive campaign maps
     * starting at [position], all inside the normal (non-secret)
     * span of the chapter. A cluster reaching past the finale into
     * the secret map (E1M8+E1M9 shape) is refused: the secret map
     * is entered by secret exit, never walked into as a corridor.
     * In an episode (E#) chapter a cluster reaching the finale
     * itself is also refused (Round 21): E#M8 is the boss
     * singleton hard break ([E1M8E1M9Plan]), never co-resident
     * with E1M7 or bound as a one-origin cluster -- it starts and
     * exits as the single map, mirroring the bake gate that
     * denies a boss-exit map in any multi-origin lump. MAP-style
     * chapters keep the plain finale bound (no boss-singleton
     * plan exists for them here). Branch positions never stitch
     * (branch lumps are host-loaded single maps). A cluster
     * starting at an unassigned E3 continuation origin
     * (E3M3-E3M7, Round 28) is also refused: the stitch plan
     * roster ends at E3M2 with no E3M3+ census/seam/cluster
     * assignment in-repo ([E3ContinuationPlan]), so those maps
     * start as single maps until a later plan round assigns
     * them -- a prepared E3M3+E3M4 lump would be an invented
     * graft, and routing fails closed instead. The E3M1+E3M2
     * cluster itself is unaffected (it starts at E3M1).
     */
    fun isConsecutiveCluster(
        position: CampaignPosition,
        origins: List<String>,
    ): Boolean {
        if (position.branch != null || origins.isEmpty()) return false
        if (E3ContinuationPlan.isUnassigned(position.mapLumpName())) {
            return false
        }
        if (origins.distinct().size != origins.size) return false
        val finalIndex = position.mapIndex + origins.size - 1
        if (finalIndex > position.normalFinaleIndex) return false
        if (position.chapter.id.startsWith("E") &&
            finalIndex >= position.normalFinaleIndex
        ) return false
        return origins.indices.all { i ->
            origins[i] == CampaignMaps.mapName(
                position.chapter.id, position.mapIndex + i,
            )
        }
    }

    /**
     * The position a cluster exit advances from: [position] rebased
     * to the cluster's final origin, trophies/branches/NG+ intact.
     * Null when [origins] is not a consecutive cluster at
     * [position] -- the caller then advances from [position]
     * itself (legacy single-step), never guessing a rebase.
     */
    fun clusterExitPosition(
        position: CampaignPosition,
        origins: List<String>,
    ): CampaignPosition? {
        if (!isConsecutiveCluster(position, origins)) return null
        return position.copy(mapIndex = position.mapIndex + origins.size - 1)
    }
}
