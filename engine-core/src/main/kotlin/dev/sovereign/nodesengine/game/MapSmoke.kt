package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Campaign
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadFile

/**
 * Headless campaign smoke gate (Round 28 lane B, Glenn-approved
 * adapted): boot every map of the locked 196-map roster that a
 * supplied pack actually contains, run [TICKS] idle tics (35 =
 * 1 second at the documented 35 tics/sec) through the real
 * [Simulator], and report -- grouped by root cause, never as a
 * raw per-map dump -- spawn/exit/crash findings plus the graft
 * status of every campaign cluster, with the exact audit rule
 * and verbatim reason for every real-pack graft denial, so the
 * next round can clear physical grafts in one pass.
 *
 * Roster arithmetic is the locked campaign data itself:
 * [Campaign.chapters] map counts sum to 175 and
 * [Campaign.secretBranches] adds 21 hidden Master Levels = 196.
 * A roster entry no supplied pack contains is NOT_PRESENT,
 * grouped by chapter -- absence is reported, never silently
 * counted as a pass and never a failure of the pack that was
 * supplied (Freedoom phase 1+2 covers 68 of 196 by design).
 *
 * Pack assignment: a chapter entry boots from the first pack
 * (caller order) carrying its map lump. Episode lumps are
 * chapter-unique by name (E2M1 exists once), but MAP01 exists
 * in five chapters, so an unbound MAP-style pack is claimed
 * exclusively by the first MAP chapter that boots from it
 * (roster order: DOOM2, NRFTL, PLUTONIA, TNT, RUST) and never
 * double-counted into the others; a caller binds a pack to a
 * chapter explicitly with a "CHAPTER:label" pack label (e.g.
 * "TNT:tnt.wad"). A secret-branch entry
 * boots only from a pack the caller labels with the branch's
 * WAD file name (e.g. "ATTACK.WAD"), taking that pack's map
 * markers in directory order, one per branch sharing the file
 * (TEETH.WAD hosts two). No lump name is invented for a branch.
 *
 * Fail-closed findings (status FAIL): map load error, no player
 * start (thing type 1), boot/tick crash, tic stall, spawn
 * sector unresolvable. Advisory findings (status stays PASS,
 * still grouped and printed): no exit line (boss-action
 * finales end without one), multiple player starts (voodoo
 * dolls are authored content), player dead after 35 idle tics.
 * Exit presence is read off the documented exit specials --
 * normal {11, 52, 197}, secret {51, 124, 198}, the same sets
 * the stitch bake treats as exits -- not off registry state,
 * so the gate works with any caller-supplied registries.
 *
 * Graft status reuses the production path verbatim:
 * [SeamCaller.campaignClusterSpecs] + [SeamHost.prepareBaked]
 * over the maps of the first pack containing every origin.
 * Denial reasons are never paraphrased: [Denial.verbatim] is
 * the exact string the bake/corridor/host produced, and
 * [Denial.rule] is its audit classification ([auditRule]).
 * An UNCLASSIFIED denial is itself a finding: it means a new
 * denial gate shipped without an audit rule.
 *
 * Pure and headless: no file IO, no rendering, no audio, packs
 * are read never written, and nothing here touches demo-sync
 * (parked, not closed), saves, or campaign progress. Real-pack
 * use is opt-in by the caller (env/arg in tests); CI runs this
 * over synthetic fixtures only -- no WAD payload enters git.
 */
object MapSmoke {

    /** Idle tics per map: 35 tics = 1 second of playsim. */
    const val TICKS = 35

    private val EXIT_NORMAL_SPECIALS = setOf(11, 52, 197)
    private val EXIT_SECRET_SPECIALS = setOf(51, 124, 198)

    /** One roster slot of the 196. [lump] is null for secret
     *  branches, whose lump is resolved from their own pack. */
    data class RosterEntry(
        val id: String,
        val chapter: String,
        val lump: String?,
        val branchWad: String? = null,
    )

    enum class Status { PASS, FAIL, NOT_PRESENT }

    data class MapResult(
        val entry: RosterEntry,
        val pack: String?,
        val lump: String?,
        val status: Status,
        /** Root-cause codes, e.g. NO_EXIT_LINE; FAIL codes are
         *  the ones in [FAIL_CODES] (prefix match). */
        val findings: List<String>,
        val facts: Map<String, String>,
    )

    /** One graft denial: audit [rule] + [verbatim] reason. */
    data class Denial(val rule: String, val verbatim: String)

    data class ClusterResult(
        val specName: String,
        val origins: List<String>,
        val pack: String?,
        /** GRAFTED / VOID_AIRLOCK / MIXED /
         *  HOST_DRIVEN_FALLBACK / BAKE_DENIED / NOT_PRESENT,
         *  mirroring the production mode names. VOID_AIRLOCK is
         *  host-assisted and never reported as grafted. */
        val mode: String,
        val denials: List<Denial>,
        /** Per-seam outcomes, e.g. "SEAM:E1M1>E1M2=VOID_AIRLOCK"
         *  (R29); empty when no session was prepared. */
        val seamModes: List<String> = emptyList(),
    )

    data class Report(
        val maps: List<MapResult>,
        val clusters: List<ClusterResult>,
    ) {
        val failures: List<MapResult>
            get() = maps.filter { it.status == Status.FAIL }
        val unclassifiedDenials: List<Denial>
            get() = clusters.flatMap { it.denials }
                .filter { it.rule == RULE_UNCLASSIFIED }

        /**
         * Grouped root-cause table: counts first, then every
         * finding/denial grouped under its code/rule with the
         * affected maps/clusters and verbatim reasons. This is
         * the one-pass work list for the next round.
         */
        fun groupedTable(): String {
            val out = StringBuilder()
            val pass = maps.count { it.status == Status.PASS }
            val fail = maps.count { it.status == Status.FAIL }
            val absent = maps.count { it.status == Status.NOT_PRESENT }
            out.appendLine(
                "SMOKE roster=${maps.size} pass=$pass fail=$fail " +
                    "notPresent=$absent ticks=$TICKS",
            )
            // Absence grouped by chapter, never per-map noise.
            maps.filter { it.status == Status.NOT_PRESENT }
                .groupBy { it.entry.chapter }
                .forEach { (chapter, rows) ->
                    out.appendLine(
                        "SMOKE NOT_PRESENT chapter=$chapter " +
                            "count=${rows.size} maps=" +
                            rows.joinToString(",") { it.entry.id },
                    )
                }
            // Findings grouped by root-cause code.
            val byCode = sortedMapOf<String, MutableList<MapResult>>()
            for (row in maps) {
                for (finding in row.findings) {
                    byCode.getOrPut(finding.substringBefore(':')) {
                        mutableListOf()
                    } += row
                }
            }
            for ((code, rows) in byCode) {
                out.appendLine(
                    "SMOKE FINDING $code count=${rows.size} maps=" +
                        rows.joinToString(",") { it.entry.id },
                )
                for (row in rows) {
                    row.findings
                        .filter { it.substringBefore(':') == code }
                        .forEach {
                            out.appendLine("SMOKE   ${row.entry.id} $it")
                        }
                }
            }
            for (cluster in clusters) {
                out.appendLine(
                    "SMOKE CLUSTER ${cluster.specName} " +
                        "origins=${cluster.origins.joinToString("+")} " +
                        "pack=${cluster.pack ?: "none"} " +
                        "mode=${cluster.mode} " +
                        "denials=${cluster.denials.size}" +
                        if (cluster.seamModes.isEmpty()) "" else
                            " seams=" +
                                cluster.seamModes.joinToString(","),
                )
            }
            // Denials grouped by audit rule, verbatim under each.
            val byRule = sortedMapOf<String, MutableList<Pair<String, Denial>>>()
            for (cluster in clusters) {
                for (denial in cluster.denials) {
                    byRule.getOrPut(denial.rule) { mutableListOf() } +=
                        cluster.specName to denial
                }
            }
            for ((rule, rows) in byRule) {
                out.appendLine(
                    "SMOKE DENIAL-RULE $rule count=${rows.size} " +
                        "clusters=" +
                        rows.map { it.first }.distinct().joinToString(","),
                )
                for ((spec, denial) in rows) {
                    out.appendLine("SMOKE   [$spec] ${denial.verbatim}")
                }
            }
            return out.toString().trimEnd()
        }
    }

    const val RULE_UNCLASSIFIED = "UNCLASSIFIED"

    private val FAIL_CODES = setOf(
        "LOAD_ERROR", "NO_PLAYER_START", "BOOT_CRASH",
        "TICK_CRASH", "TIC_STALL", "SPAWN_SECTOR_INVALID",
    )

    /** The locked 196-map roster, campaign order, branches last. */
    fun roster(): List<RosterEntry> {
        val entries = mutableListOf<RosterEntry>()
        for (chapter in Campaign.chapters) {
            for (i in 0 until chapter.mapCount) {
                val lump = CampaignMaps.mapName(chapter.id, i)
                entries += RosterEntry(
                    id = "${chapter.id}:$lump",
                    chapter = chapter.id,
                    lump = lump,
                )
            }
        }
        for (branch in Campaign.secretBranches) {
            entries += RosterEntry(
                id = "BRANCH:${branch.masterLevel}",
                chapter = branch.hostChapter,
                lump = null,
                branchWad = branch.wadFile,
            )
        }
        return entries
    }

    /**
     * Run the gate over [packs] (label to parsed pack, caller
     * order = assignment priority). [registries] is injected so
     * engine-core stays content-free; hosts/tests pass the real
     * vanilla/extended registries.
     */
    fun run(
        packs: List<Pair<String, WadFile>>,
        registries: EngineRegistries,
        ticks: Int = TICKS,
    ): Report {
        // Branch packs: label == branch WAD file; markers are
        // consumed in order per file (TEETH.WAD hosts two).
        val branchMarkers = packs.associate { (label, wad) ->
            label.uppercase() to wad.mapMarkers().toMutableList()
        }
        // MAP-style packs claimed by one chapter (see class doc):
        // pack index -> chapter id. Episode packs never claim.
        val mapClaim = mutableMapOf<Int, String>()
        fun boundChapter(label: String): String? =
            label.substringBefore(':', "")
                .takeIf { prefix ->
                    Campaign.chapters.any { it.id == prefix }
                }
        val maps = roster().map { entry ->
            val branchWad = entry.branchWad
            if (branchWad != null) {
                val pack = packs.firstOrNull {
                    it.first.equals(branchWad, ignoreCase = true)
                }
                val lump = pack?.let {
                    branchMarkers[it.first.uppercase()]
                        ?.removeFirstOrNull()
                }
                if (pack == null || lump == null) {
                    notPresent(entry)
                } else {
                    smokeMap(entry, pack.first, pack.second, lump,
                        registries, ticks)
                }
            } else {
                val episode = entry.chapter.startsWith("E")
                val packIndex = packs.indices.firstOrNull { i ->
                    val (label, wad) = packs[i]
                    entry.lump in wad.mapMarkers() &&
                        (boundChapter(label) == entry.chapter ||
                            (boundChapter(label) == null &&
                                (episode ||
                                    mapClaim[i] in
                                    listOf(null, entry.chapter))))
                }
                if (packIndex == null) {
                    notPresent(entry)
                } else {
                    if (!episode) mapClaim[packIndex] = entry.chapter
                    val pack = packs[packIndex]
                    smokeMap(entry, pack.first, pack.second,
                        entry.lump!!, registries, ticks)
                }
            }
        }
        return Report(maps, smokeClusters(packs))
    }

    private fun notPresent(entry: RosterEntry) = MapResult(
        entry, pack = null, lump = entry.lump,
        status = Status.NOT_PRESENT,
        findings = emptyList(), facts = emptyMap(),
    )

    private fun smokeMap(
        entry: RosterEntry,
        packLabel: String,
        wad: WadFile,
        lump: String,
        registries: EngineRegistries,
        ticks: Int,
    ): MapResult {
        val findings = mutableListOf<String>()
        val facts = linkedMapOf<String, String>()
        fun result() = MapResult(
            entry, packLabel, lump,
            status = if (findings.any {
                    it.substringBefore(':') in FAIL_CODES
                }) Status.FAIL else Status.PASS,
            findings = findings.toList(), facts = facts.toMap(),
        )
        val map = when (val loaded = MapLoader.load(wad, lump)) {
            is MapResult.Err -> {
                findings += "LOAD_ERROR:${loaded.error}"
                return result()
            }
            is MapResult.Ok -> loaded.map
        }
        facts["things"] = map.things.size.toString()
        facts["lines"] = map.linedefs.size.toString()
        facts["sectors"] = map.sectors.size.toString()
        val starts = map.things.count { it.type == 1 }
        facts["playerStarts"] = starts.toString()
        if (starts == 0) findings += "NO_PLAYER_START"
        if (starts > 1) findings += "MULTI_PLAYER_START:$starts"
        val exitNormal = map.linedefs.count {
            it.special in EXIT_NORMAL_SPECIALS
        }
        val exitSecret = map.linedefs.count {
            it.special in EXIT_SECRET_SPECIALS
        }
        facts["exitNormal"] = exitNormal.toString()
        facts["exitSecret"] = exitSecret.toString()
        val sectorExit = map.sectors.count { it.special == 11 }
        facts["sectorSpecial11"] = sectorExit.toString()
        // A sector-special-11 damaging-exit sector is an exit
        // with no exit linedef (R35); only flag maps with
        // neither.
        if (exitNormal + exitSecret + sectorExit == 0) {
            findings += "NO_EXIT_LINE"
        }

        val sim = try {
            Simulator(map, registries, seed = 1, skill = 4)
        } catch (e: Throwable) {
            findings += "BOOT_CRASH:${e.javaClass.simpleName}:${e.message}"
            return result()
        }
        var crashedAt = -1
        try {
            repeat(ticks) { tic ->
                crashedAt = tic
                sim.tick(TicCmd.EMPTY)
            }
        } catch (e: Throwable) {
            findings += "TICK_CRASH:tic=$crashedAt:" +
                "${e.javaClass.simpleName}:${e.message}"
            return result()
        }
        facts["tic"] = sim.tic.toString()
        facts["health"] = sim.health.toString()
        facts["levelComplete"] = sim.levelComplete.toString()
        if (sim.tic != ticks && !sim.levelComplete) {
            findings += "TIC_STALL:tic=${sim.tic} want=$ticks"
        }
        if (sim.playerSector !in map.sectors.indices) {
            findings += "SPAWN_SECTOR_INVALID:${sim.playerSector}"
        }
        if (sim.playerDead) findings += "PLAYER_DIED_IDLE"
        return result()
    }

    private fun smokeClusters(
        packs: List<Pair<String, WadFile>>,
    ): List<ClusterResult> =
        SeamCaller.campaignClusterSpecs().map { spec ->
            val pack = packs.firstOrNull { (_, wad) ->
                spec.origins.all { it in wad.mapMarkers() }
            } ?: return@map ClusterResult(
                spec.name, spec.origins, pack = null,
                mode = "NOT_PRESENT", denials = emptyList(),
            )
            val maps = spec.origins.associateWith { origin ->
                (MapLoader.load(pack.second, origin)
                    as? MapResult.Ok)?.map
            }
            if (maps.values.any { it == null }) {
                val missing = maps.filterValues { it == null }.keys
                return@map ClusterResult(
                    spec.name, spec.origins, pack.first,
                    mode = "BAKE_DENIED",
                    denials = missing.map {
                        Denial(
                            "HOST-MAP-LOAD",
                            "SMOKE ${spec.name}: origin $it marker " +
                                "present but map load failed",
                        )
                    },
                )
            }
            @Suppress("UNCHECKED_CAST")
            val loaded = maps as Map<String,
                dev.sovereign.nodesengine.wad.MapData>
            when (val r = SeamHost.prepareBaked(spec, loaded)) {
                is SeamHostPrepareResult.Denied -> ClusterResult(
                    spec.name, spec.origins, pack.first,
                    mode = "BAKE_DENIED",
                    denials = r.reasons.map {
                        Denial(auditRule(it), it)
                    },
                )
                is SeamHostPrepareResult.Ready -> ClusterResult(
                    spec.name, spec.origins, pack.first,
                    mode = r.session.mode.name,
                    denials = r.session.denialReasons.map {
                        Denial(auditRule(it), it)
                    },
                    seamModes = r.session.seamOutcomes.map {
                        "${it.seamId}=${it.crossing}"
                    },
                )
            }
        }

    /**
     * Audit rule for one verbatim denial reason. Ordered
     * substring table over the exact strings StitchBake /
     * SeamCorridor / SeamHost / cluster-plan validation emit;
     * anything unmatched is [RULE_UNCLASSIFIED] so a new gate
     * cannot hide inside an old rule. Rule ids are stable:
     * R29 groups its fix list by them.
     */
    fun auditRule(reason: String): String {
        // Seam-corridor per-seam gates (planSeam), most specific.
        val corridorSeam = listOf(
            "void airlock denied" to "AIRLOCK-DENIED",
            "trigger assembly has" to "CORRIDOR-TRIGGER-ASSEMBLY",
            "trigger assembly choice" to
                "CORRIDOR-TRIGGER-ASSEMBLY-CHOICE",
            "no proven assembly" to "CORRIDOR-TRIGGER-ASSEMBLY",
            "hard-virtual; never" to "CORRIDOR-HARD-VIRTUAL",
            "void gap" to "CORRIDOR-GAP",
            "placements not shelf-ordered" to "CORRIDOR-SHELF-ORDER",
            "recorded trigger line" to "CORRIDOR-TRIGGER-COUNT",
            "trigger line" to "CORRIDOR-TRIGGER-LINE",
            "has no entry point" to "CORRIDOR-ENTRY-MISSING",
            "entry point resolves to no sector" to
                "CORRIDOR-ENTRY-SECTOR",
            "no one-sided west-edge wall" to
                "CORRIDOR-DST-WEST-WALL-ALIGN",
            "sector west of source portal" to
                "CORRIDOR-PORTAL-SECTOR-WEST",
            "sector east of destination portal" to
                "CORRIDOR-PORTAL-SECTOR-EAST",
            "portal sector is secret" to "CORRIDOR-PORTAL-SECRET",
            "floor step" to "CORRIDOR-FLOOR-STEP",
            "corridor headroom" to "CORRIDOR-HEADROOM",
            "inside corridor rectangle" to
                "CORRIDOR-THING-IN-CORRIDOR",
            "portal line" to "CORRIDOR-PORTAL-SEGS",
        )
        // Whole-lump / bake / host / plan gates.
        val whole = listOf(
            "no map supplied for" to "HOST-MISSING-MAP",
            "graft threw" to "CORRIDOR-GRAFT-THREW",
            "portalWidth" to "CORRIDOR-OPTIONS",
            "invalid options" to "CORRIDOR-OPTIONS",
            "single-origin lump" to "CORRIDOR-SINGLE-ORIGIN",
            "lacks bake-recorded BSP ranges" to "CORRIDOR-BSP-RANGES",
            "origin node ranges" to "CORRIDOR-NODE-RANGE",
            "tagged lines do not cover" to "CORRIDOR-TAGGED-LINES",
            "u15 BSP child references" to "CORRIDOR-U15-CAP",
            "physical internal seams (want exactly 1)" to
                "CLUSTER-SEAM-COUNT",
            "no origins" to "BAKE-NO-ORIGINS",
            "duplicate origins" to "BAKE-DUPLICATE-ORIGINS",
            "maps for" to "BAKE-MAP-COUNT",
            "identity must be exact" to "BAKE-MAP-IDENTITY",
            "empty geometry" to "BAKE-EMPTY-GEOMETRY",
            "linedef tag" to "BAKE-LINE-TAG-ESCAPE",
            "sector tag" to "BAKE-SECTOR-TAG-ESCAPE",
            "has no player start" to "BAKE-NO-PLAYER-START",
            "is physical but leaves the cluster" to
                "BAKE-SEAM-LEAVES-CLUSTER",
            "inside the cluster but virtual" to
                "BAKE-SEAM-VIRTUAL-INSIDE",
            "packed outside int16" to "BAKE-INT16-PACK",
            "thing type" to "BAKE-INT16-PACK",
            "out of bounds" to "BAKE-INDEX-BOUNDS",
            "bake units (want 1)" to "PLAN-ROSTER-UNIT",
            "foreign map" to "PLAN-FOREIGN-MAP",
            "declared by no unit" to "PLAN-ROUTE-LEG",
            "secret leg" to "PLAN-SECRET-LEG",
            "hard break" to "PLAN-HARD-BREAK",
            "IDDT enabled" to "MASK-IDDT-RELEASE",
            "measured cap" to "CLUSTER-LINEDEF-CAP",
            "shelf span" to "CLUSTER-SHELF-SPAN",
            "secret map" to "CLUSTER-SECRET-LEAK",
            "boss-exit map" to "CLUSTER-BOSS-GRAFTED",
            "tag blocks reach" to "CLUSTER-TAG-RANGE",
            "vista on" to "SEAM-VISTA-KIND",
            "vista targets" to "SEAM-VISTA-TARGET",
            "no sound-block pair" to "SEAM-SOUND-BLOCK",
            "REJECT not honest" to "SEAM-REJECT",
            "keys not reset" to "SEAM-KEY-RESET",
        )
        for ((needle, rule) in corridorSeam + whole) {
            if (needle in reason) return rule
        }
        return RULE_UNCLASSIFIED
    }
}
