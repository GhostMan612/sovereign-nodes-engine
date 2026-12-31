package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Id24Result
import dev.sovereign.nodesengine.core.JsonParser
import dev.sovereign.nodesengine.core.JsonValue
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.MapData

/**
 * Host routing for merged Operation lumps beyond Op1 (E9M2 =
 * E1M6+E1M7, E9M3 = E2M1..E2M4, E9M4 = E2M5+E2M6+E2M7, E9M5 =
 * E3M1+E3M2, E9M6 = E3M3..E3M7, E9M7 = E4M1..E4M6,
 * E9M8 = E4M7+E4M8, E9M9 = E5M1..E5M5,
 * E8M1 = E5M6+E5M7+E5M8, E8M2 = E6M1+E6M2+E6M3+E6M4;
 * E1M8/E2M8/E3M8 boss and E2M9/E3M9/E4M9/E5M9/E6M9
 * secret stay singletons. E4M8 is the one
 * boss finale co-resident in a merged lump).
 * Placements/sector ranges are the handoff coordinates for
 * those lumps; no map payload here.
 *
 * Each lump carries its own facts lump (OPSEAM2..OPSEAM11, same
 * format 2 as OPSEAMS) because a pack keeps only the last lump
 * of a name. The host activates merged routing only for a lump
 * whose facts parse and agree with the definition below -- a
 * bare merged map without them plays as a plain single map.
 *
 * Entry duties mirror Op1: first entry into each origin (by
 * merged sector range) clears held keys, arms the checkpoint
 * and reveals that origin on the automap; join sectors belong
 * to no origin. Campaign advance runs from the exit's origin:
 * the final origin's normal exit (E1M7 -> E1M8, E2M4 -> E9M4
 * via E2M5, E2M7 -> E2M8, E3M2 -> E9M6 via E3M3,
 * E3M7 -> E3M8, E4M6 -> E9M8 via E4M7, E4M8 -> E9M9
 * via E5M1 across the chapter boundary, E5M5 -> E8M1
 * via E5M6, E5M8 -> E8M2 via E6M1 across the chapter
 * boundary, E6M4 -> E6M5), or an internal secret exit
 * (E9M4: E2M5 ->
 * E2M9, return landing at E2M6's start inside the lump with
 * the snapshot restored, Op1 pattern; E9M6: E3M6 -> E3M9,
 * return landing at E3M7's start likewise; E9M7: E4M2 ->
 * E4M9, return landing at E4M3's start likewise;
 * E8M1: E5M6 -> E5M9, return landing at E5M7's start;
 * E8M2: E6M3 -> E6M9, return landing at E6M4's start --
 * the return origin is also the normal-exit origin).
 * E9M5's live exit is the four sides of one walk-over pad;
 * E9M8's is all eight sides of E4M8's exit pad;
 * E9M9's is all six sides of E5M5's exit pad;
 * E8M1's is all 27 sides of E5M8's exit pad, and its
 * secret exit all 12 sides of E5M6's secret pad.
 * E8M2's live exit is all five sides of E6M4's exit pad;
 * its secret exit is E6M3's single secret line.
 *
 * Boss-death advance (Op15 host prep, generic): a lump whose
 * final origin has no exit line at all (MAP30) declares
 * [Definition.bossDeathOrigin] instead of live normal-exit
 * lines. The marker carries the origin, so the gate never
 * depends on the facts lump's tag_base blocks: parseFacts
 * synthesizes the origin's boss region when tag_base is
 * absent, and the host hands [Definition.bossDeathGate] to
 * the simulator from the definition alone, so even a bare
 * lump without registered facts completes on the boss's
 * death (generic advance; the registered lump rebases from
 * the boss origin, e.g. MAP27 entry -> MAP30 finale -> the
 * next chapter). Fail-closed both ways: empty normal exits
 * without the marker, or any live normal exit with it, is
 * not a registered build. No boss-death definition is
 * registered yet -- Op15a's builder numbers land with its
 * bake; the mechanism and its tests are here first.
 */
object MergedOperationHost {

    /** One merged lump's host-side definition. */
    data class Definition(
        val mapName: String,
        val infoLump: String,
        val origins: List<String>,
        /** Merged sector ranges, first..last inclusive, per origin. */
        val sectorRanges: List<Pair<String, IntRange>>,
        /** Per-origin start inside the lump: (x, y, angle). */
        val starts: List<Triple<Int, Int, Int>>,
        /** Campaign position of the first origin. */
        val entryChapterIndex: Int,
        val entryMapIndex: Int,
        /** Final origin owning the lump's live normal exit. */
        val normalExitOrigin: String,
        /** Merged-lump linedef indices of that exit (one line,
         *  or every side of a walk-over exit pad). */
        val normalExitLines: List<Int>,
        /** Origin owning an internal secret exit, if any. */
        val secretExitOrigin: String? = null,
        /** Merged-lump linedef index of the secret exit. */
        val secretExitLine: Int? = null,
        /** Every side of it when it is a walk-over pad; the
         *  crossing names [secretExitLine]. */
        val secretExitLines: List<Int> =
            listOfNotNull(secretExitLine),
        /** Singleton secret map the secret exit lands on. */
        val secretMap: String? = null,
        /** Secret map's own start: (x, y, angle). */
        val secretLanding: Triple<Int, Int, Int>? = null,
        /** Origin the secret map's return exit lands back in. */
        val returnOrigin: String? = null,
        /** Return exit linedef index inside the secret map. */
        val returnFromLine: Int? = null,
        /** Return landing inside the lump: (x, y, angle). */
        val returnLanding: Triple<Int, Int, Int>? = null,
        /** Total linedefs in the registered build: the upper
         *  bound every facts line index must stay under. A
         *  rebuilt lump with a different count is a different
         *  build and fails closed until this is updated. */
        val totalLines: Int,
        /** Boss-death advance marker: the origin whose boss's
         *  death is the lump's normal exit, when that origin
         *  has no exit line (MAP30). Must equal
         *  [normalExitOrigin], be one of [origins], and come
         *  with [normalExitLines] empty; any other shape fails
         *  closed in [parseFacts] and yields no gate. Null =
         *  ordinary live-exit lump, [normalExitLines] non-empty. */
        val bossDeathOrigin: String? = null,
        /** Editor number of the boss whose last death inside
         *  [bossDeathOrigin] completes the lump (88 = Boss
         *  Brain). Meaningful only with the marker. */
        val bossDeathThingType: Int = 88,
    ) {
        /** First (usually only) live normal-exit linedef, or
         *  null on a boss-death lump (it has none). */
        val normalExitLine: Int? get() = normalExitLines.firstOrNull()

        /** The simulator gate this definition declares, or
         *  null when it declares none -- including a malformed
         *  marker, which must never arm a gate. The sector
         *  scope is the boss origin's merged range, taken from
         *  the definition, never from facts tag_base. */
        fun bossDeathGate(): Simulator.BossDeathGate? {
            val origin = bossDeathOrigin ?: return null
            if (normalExitLines.isNotEmpty()) return null
            if (origin != normalExitOrigin) return null
            if (origin !in origins) return null
            if (bossDeathThingType <= 0) return null
            val sectors = sectorRanges.firstOrNull {
                it.first == origin
            }?.second ?: return null
            return Simulator.BossDeathGate(
                originMap = origin,
                thingType = bossDeathThingType,
                sectors = sectors,
            )
        }

        val firstConnectiveSector: Int
            get() = sectorRanges.last().second.last + 1

        fun originForSector(sector: Int): String? =
            sectorRanges.firstOrNull { sector in it.second }?.first

        fun startFor(origin: String): Triple<Int, Int, Int>? =
            origins.indexOf(origin).takeIf { it >= 0 }
                ?.let { starts[it] }
    }

    val op2a = Definition(
        mapName = "E9M2",
        infoLump = "OPSEAM2",
        origins = listOf("E1M6", "E1M7"),
        sectorRanges = listOf(
            "E1M6" to 0..249,
            "E1M7" to 250..419,
        ),
        starts = listOf(
            Triple(32, -1376, 90), // E1M6
            Triple(-1888, 2416, 90), // E1M7
        ),
        entryChapterIndex = 0,
        entryMapIndex = 5,
        normalExitOrigin = "E1M7",
        normalExitLines = listOf(2162),
        totalLines = 2345,
    )

    val op2b = Definition(
        mapName = "E9M3",
        infoLump = "OPSEAM3",
        origins = listOf("E2M1", "E2M2", "E2M3", "E2M4"),
        sectorRanges = listOf(
            "E2M1" to 0..91,
            "E2M2" to 92..336,
            "E2M3" to 337..464,
            "E2M4" to 465..669,
        ),
        starts = listOf(
            Triple(0, 48, 90), // E2M1
            Triple(2144, -1312, 270), // E2M2
            Triple(1008, -5984, 180), // E2M3
            Triple(800, -7040, 270), // E2M4
        ),
        entryChapterIndex = 1,
        entryMapIndex = 0,
        normalExitOrigin = "E2M4",
        normalExitLines = listOf(3886),
        totalLines = 4101,
    )

    val op3a = Definition(
        mapName = "E9M4",
        infoLump = "OPSEAM4",
        origins = listOf("E2M5", "E2M6", "E2M7"),
        sectorRanges = listOf(
            "E2M5" to 0..240,
            "E2M6" to 241..421,
            "E2M7" to 422..744,
        ),
        starts = listOf(
            Triple(240, -2368, 0), // E2M5
            Triple(592, 400, 90), // E2M6
            Triple(2384, 1168, 0), // E2M7
        ),
        entryChapterIndex = 1,
        entryMapIndex = 4,
        normalExitOrigin = "E2M7",
        normalExitLines = listOf(3847),
        secretExitOrigin = "E2M5",
        secretExitLine = 1166,
        secretMap = "E2M9",
        secretLanding = Triple(64, -320, 90),
        returnOrigin = "E2M6",
        returnFromLine = 144,
        returnLanding = Triple(592, 400, 90),
        totalLines = 4324,
    )

    val op3b = Definition(
        mapName = "E9M5",
        infoLump = "OPSEAM5",
        origins = listOf("E3M1", "E3M2"),
        sectorRanges = listOf(
            "E3M1" to 0..38,
            "E3M2" to 39..106,
        ),
        starts = listOf(
            Triple(288, -1568, 90), // E3M1
            Triple(-800, 2496, 90), // E3M2
        ),
        entryChapterIndex = 2,
        entryMapIndex = 0,
        normalExitOrigin = "E3M2",
        // The four sides of E3M2's walk-over exit pad.
        normalExitLines = listOf(641, 642, 643, 644),
        totalLines = 706,
    )

    val op4 = Definition(
        mapName = "E9M6",
        infoLump = "OPSEAM6",
        origins = listOf("E3M3", "E3M4", "E3M5", "E3M6", "E3M7"),
        sectorRanges = listOf(
            "E3M3" to 0..191,
            "E3M4" to 192..377,
            "E3M5" to 378..645,
            "E3M6" to 646..770,
            "E3M7" to 771..936,
        ),
        starts = listOf(
            Triple(-160, -1248, 90), // E3M3
            Triple(368, 1840, 90), // E3M4
            Triple(-1904, 2016, 180), // E3M5
            Triple(-5584, 4032, 135), // E3M6
            Triple(-9104, 6128, 180), // E3M7
        ),
        entryChapterIndex = 2,
        entryMapIndex = 2,
        normalExitOrigin = "E3M7",
        normalExitLines = listOf(5301),
        secretExitOrigin = "E3M6",
        secretExitLine = 4279,
        secretMap = "E3M9",
        secretLanding = Triple(416, -1568, 90),
        returnOrigin = "E3M7",
        returnFromLine = 289,
        returnLanding = Triple(-9104, 6128, 180),
        totalLines = 5424,
    )

    val op5 = Definition(
        mapName = "E9M7",
        infoLump = "OPSEAM7",
        origins = listOf(
            "E4M1", "E4M2", "E4M3", "E4M4", "E4M5", "E4M6"),
        sectorRanges = listOf(
            "E4M1" to 0..80,
            "E4M2" to 81..202,
            "E4M3" to 203..358,
            "E4M4" to 359..481,
            "E4M5" to 482..651,
            "E4M6" to 652..875,
        ),
        starts = listOf(
            Triple(928, -4832, 180), // E4M1
            Triple(800, -3360, 90), // E4M2
            Triple(320, 352, 180), // E4M3
            Triple(2160, -752, 0), // E4M4
            Triple(3360, 1568, 270), // E4M5
            Triple(4768, 352, 180), // E4M6
        ),
        entryChapterIndex = 3,
        entryMapIndex = 0,
        normalExitOrigin = "E4M6",
        normalExitLines = listOf(5020),
        secretExitOrigin = "E4M2",
        secretExitLine = 1145,
        secretMap = "E4M9",
        secretLanding = Triple(128, 384, 270),
        returnOrigin = "E4M3",
        returnFromLine = 1622,
        returnLanding = Triple(320, 352, 180),
        totalLines = 5193,
    )

    val op6 = Definition(
        mapName = "E9M8",
        infoLump = "OPSEAM8",
        origins = listOf("E4M7", "E4M8"),
        sectorRanges = listOf(
            "E4M7" to 0..287,
            "E4M8" to 288..510,
        ),
        starts = listOf(
            Triple(0, -192, 90), // E4M7
            Triple(32, 2592, 90), // E4M8
        ),
        entryChapterIndex = 3,
        entryMapIndex = 6,
        normalExitOrigin = "E4M8",
        // All eight sides of E4M8's walk-over exit pad.
        normalExitLines = listOf(
            2248, 2249, 2250, 2251, 2252, 2253, 2254, 2255),
        totalLines = 2680,
    )

    val op7 = Definition(
        mapName = "E9M9",
        infoLump = "OPSEAM9",
        origins = listOf(
            "E5M1", "E5M2", "E5M3", "E5M4", "E5M5"),
        sectorRanges = listOf(
            "E5M1" to 0..295,
            "E5M2" to 296..585,
            "E5M3" to 586..833,
            "E5M4" to 834..1412,
            "E5M5" to 1413..1698,
        ),
        starts = listOf(
            Triple(-192, 168, 270), // E5M1
            Triple(2480, -96, 0), // E5M2
            Triple(2912, -1920, 270), // E5M3
            Triple(2336, -4664, 270), // E5M4
            Triple(3328, -9920, 315), // E5M5
        ),
        entryChapterIndex = 4,
        entryMapIndex = 0,
        normalExitOrigin = "E5M5",
        // All six sides of E5M5's walk-over exit pad.
        normalExitLines = listOf(
            12517, 12520, 12521, 12522, 12523, 12524),
        totalLines = 12744,
    )

    val op8 = Definition(
        mapName = "E8M1",
        infoLump = "OPSEAM10",
        origins = listOf("E5M6", "E5M7", "E5M8"),
        sectorRanges = listOf(
            "E5M6" to 0..537,
            "E5M7" to 538..1374,
            "E5M8" to 1375..1677,
        ),
        starts = listOf(
            Triple(-64, -240, 270), // E5M6
            Triple(-32, -2208, 270), // E5M7
            Triple(-2488, -3168, 0), // E5M8
        ),
        entryChapterIndex = 4,
        entryMapIndex = 5,
        normalExitOrigin = "E5M8",
        // All 27 sides of E5M8's walk-over exit pad.
        normalExitLines = listOf(
            12076, 12077, 12078, 12081, 12082, 12083, 12086,
            12087, 12088, 12089, 12090, 12093, 12094, 12095,
            12096, 12099, 12100, 12101, 12102, 12103, 12110,
            12111, 12112, 12113, 12114, 12115, 12116),
        secretExitOrigin = "E5M6",
        secretExitLine = 4794,
        // All 12 sides of E5M6's secret pad.
        secretExitLines = listOf(
            4794, 4795, 4796, 4797, 4798, 4799,
            4800, 4801, 4802, 4803, 4804, 4805),
        secretMap = "E5M9",
        secretLanding = Triple(-448, -216, 90),
        returnOrigin = "E5M7",
        returnFromLine = 1567,
        returnLanding = Triple(-32, -2208, 270),
        totalLines = 12768,
    )

    val op9 = Definition(
        mapName = "E8M2",
        infoLump = "OPSEAM11",
        origins = listOf("E6M1", "E6M2", "E6M3", "E6M4"),
        sectorRanges = listOf(
            "E6M1" to 0..401,
            "E6M2" to 402..625,
            "E6M3" to 626..845,
            "E6M4" to 846..1328,
        ),
        starts = listOf(
            Triple(-24, 8, 225), // E6M1
            Triple(-1856, -704, 270), // E6M2
            Triple(1776, -3016, 0), // E6M3
            Triple(5208, -3168, 0), // E6M4
        ),
        entryChapterIndex = 5,
        entryMapIndex = 0,
        normalExitOrigin = "E6M4",
        // All five sides of E6M4's walk-over exit pad.
        normalExitLines = listOf(12141, 12142, 12143, 12144, 12145),
        secretExitOrigin = "E6M3",
        secretExitLine = 8478,
        secretExitLines = listOf(8478),
        secretMap = "E6M9",
        secretLanding = Triple(96, -216, 90),
        returnOrigin = "E6M4",
        returnFromLine = 1719,
        returnLanding = Triple(5208, -3168, 0),
        totalLines = 13374,
    )

    val definitions: List<Definition> =
        listOf(op2a, op2b, op3a, op3b, op4, op5, op6, op7, op8, op9)

    fun definitionForMap(mapName: String): Definition? =
        definitions.firstOrNull {
            it.mapName.equals(mapName, ignoreCase = true)
        }

    fun definitionForOrigins(origins: List<String>?): Definition? =
        definitions.firstOrNull { it.origins == origins }

    /** Lump whose first origin is [mapName] (E1M6 -> E9M2,
     *  E2M1 -> E9M3): a campaign boundary landing there enters
     *  the merged lump instead of the single map, when the pack
     *  carries it registered. */
    fun definitionForFirstOrigin(mapName: String): Definition? =
        definitions.firstOrNull {
            it.origins.first().equals(mapName, ignoreCase = true)
        }

    /** Lump whose secret return lands in origin [mapName]
     *  (E2M6 -> E9M4): a campaign boundary landing there from
     *  the secret singleton re-enters the merged lump instead
     *  of the single map, when the pack carries it registered.
     *  Boss/secret singletons themselves (E2M8, E2M9) match no
     *  definition and always play as single maps. */
    fun definitionForReturnOrigin(mapName: String): Definition? =
        definitions.firstOrNull {
            it.returnOrigin?.equals(mapName, ignoreCase = true) == true
        }

    /**
     * True iff [definition]'s origins are the consecutive
     * campaign maps starting at its entry position in
     * [position]'s chapter, ending at or before the chapter
     * finale: every registered lump ends before it except
     * E9M8, which ends on E4M8 itself (its exit then crosses
     * the chapter boundary to E5M1). Ending past the finale
     * is refused. Deliberately
     * not [SeamCaller.isConsecutiveCluster]: that guard also
     * refuses stitch-plan-unassigned maps (E3M3..E3M7), which
     * is right for prepared stitch grafts but would refuse
     * the registered E9M6 merged lump itself.
     */
    fun isConsecutive(
        definition: Definition,
        position: CampaignPosition,
    ): Boolean {
        if (position.branch != null) return false
        if (position.chapterIndex != definition.entryChapterIndex) {
            return false
        }
        val finalIndex =
            definition.entryMapIndex + definition.origins.size - 1
        if (finalIndex > position.normalFinaleIndex) return false
        return definition.origins.indices.all { i ->
            definition.origins[i] == CampaignMaps.mapName(
                position.chapter.id, definition.entryMapIndex + i)
        }
    }

    /**
     * Campaign position a merged-lump exit advances from, or
     * null when [position]/[clusterOrigins] is not a registered
     * merged lump at its entry (or secret-return) position --
     * caller keeps the generic cluster advance. Secret exit
     * rebases to the secret origin (E2M5 -> E2M9); normal exit
     * to the final origin -- a boss-death completion is a
     * normal exit, so it rebases to the boss origin (MAP30,
     * the finale) and the campaign advance crosses the chapter
     * boundary from there. A secret exit in a lump with none
     * registered returns null (legacy behaviour untouched).
     */
    fun exitAdvancePosition(
        position: CampaignPosition,
        clusterOrigins: List<String>?,
        secretExit: Boolean,
    ): CampaignPosition? = definitionForOrigins(clusterOrigins)
        ?.let { exitAdvancePosition(position, it, secretExit) }

    /** [exitAdvancePosition] for a known [definition] (the
     *  registered-lump path above resolves it from origins). */
    fun exitAdvancePosition(
        position: CampaignPosition,
        definition: Definition,
        secretExit: Boolean,
    ): CampaignPosition? {
        if (position.chapterIndex != definition.entryChapterIndex) {
            return null
        }
        // Only a lump with a registered secret return has a
        // second valid position. Without one, entryMapIndex - 1
        // (the map before the lump) must not pass as a "return"
        // position via a -1 index.
        val returnIndex = definition.returnOrigin
            ?.let { definition.origins.indexOf(it) } ?: -1
        val atEntry = position.mapIndex == definition.entryMapIndex
        val atReturn = returnIndex >= 0 &&
            position.mapIndex ==
                definition.entryMapIndex + returnIndex
        if (!atEntry && !atReturn) return null
        if (!isConsecutive(definition, position)) return null
        val exitOrigin = if (secretExit) {
            definition.secretExitOrigin ?: return null
        } else {
            definition.normalExitOrigin
        }
        val exitIndex = definition.origins.indexOf(exitOrigin)
        if (exitIndex < 0) return null
        return position.copy(
            mapIndex = definition.entryMapIndex + exitIndex)
    }

    /** One join's connective sectors (belong to no origin). */
    data class JoinSpec(val name: String, val sectors: IntRange) {
        val seamId: String get() = "SEAM:$name"
    }

    /** Validated facts-lump registration for one merged lump. */
    data class Spec(
        val definition: Definition,
        /** Origin -> merged linedef range, first..last inclusive. */
        val lineRanges: List<Pair<String, IntRange>>,
        val joins: List<JoinSpec>,
        /** Cut-wall pieces past the origins' line ranges ->
         *  the origin whose wall they were cut from (automap
         *  draws them with that origin, not with the join). */
        val pieceOrigins: Map<Int, String> = emptyMap(),
        /** The original maps' rooms and number blocks, for the
         *  boss levels ([Simulator.bossRegions]). Empty when the
         *  facts name no number blocks -- except a boss-death
         *  lump, whose boss origin's region is synthesized from
         *  the definition when its tag_base is absent, so the
         *  gate can never silently softlock on omitted facts. */
        val bossRegions: List<Simulator.BossRegion> = emptyList(),
    ) {
        val mapName: String get() = definition.mapName

        fun originForLine(line: Int): String? =
            lineRanges.firstOrNull { line in it.second }?.first

        /** First connective linedef; >= this = join geometry. */
        val firstJoinLine: Int get() = lineRanges.last().second.last + 1
    }

    /**
     * Parse + validate a format-2 facts lump against [definition].
     * Null (fail closed, host stays inert) on any disagreement:
     * format other than 2, map other than the definition's,
     * origins/sector ranges/starts differing, non-contiguous
     * line ranges, joins not covering the connective sectors in
     * order, live exits differing from the definition's exact
     * set (normal pad lines, plus the secret exit when the
     * definition registers one; a boss-death lump's set has no
     * normal exit at all, so any normal exit entry -- a
     * surviving pad the player could leave through without
     * killing the boss -- fails closed, as does empty normal
     * exits on a lump with no boss-death marker), crossings
     * differing from the registered secret/return pair (any
     * crossing at all in a
     * lump with no secret exit), or cut-wall pieces whose
     * parent line belongs to no origin. An opened/cuts field
     * that is present but not an array is malformed, not
     * absent. A piece line must lie past the origins' ranges,
     * under the registered build's total line count, and must
     * not collide with a join line the facts name (switch /
     * exit / entry / also-switch / trip) or a live exit line,
     * nor be claimed twice.
     */
    fun parseFacts(bytes: ByteArray, definition: Definition): Spec? {
        // Definition shape first: a malformed definition (above
        // all a boss-death marker that does not line up with
        // the exit lines) never registers, whatever the facts
        // say -- and never throws on the way to null.
        if (definition.origins.isEmpty() ||
            definition.origins.distinct().size !=
                definition.origins.size ||
            definition.sectorRanges.size != definition.origins.size ||
            definition.starts.size != definition.origins.size ||
            definition.sectorRanges.indices.any {
                definition.sectorRanges[it].first !=
                    definition.origins[it]
            } ||
            definition.totalLines <= 0 ||
            definition.normalExitOrigin !in definition.origins
        ) return null
        if (definition.bossDeathOrigin != null) {
            if (definition.bossDeathGate() == null) return null
        } else if (definition.normalExitLines.isEmpty()) {
            return null
        }
        val liveExitLines = definition.normalExitLines +
            definition.secretExitLines
        if (liveExitLines.distinct().size != liveExitLines.size ||
            liveExitLines.any { it !in 0 until definition.totalLines }
        ) return null
        if (definition.secretExitOrigin == null) {
            if (definition.secretExitLines.isNotEmpty()) return null
        } else if (definition.secretExitOrigin !in definition.origins ||
            definition.secretExitLines.isEmpty() ||
            definition.secretExitLine !in definition.secretExitLines
        ) return null
        val root = (JsonParser.parse(bytes) as? Id24Result.Ok)?.value
            as? JsonValue.Obj ?: return null
        fun obj(v: JsonValue?) = v as? JsonValue.Obj
        fun arr(v: JsonValue?) = (v as? JsonValue.Arr)?.items
        fun str(v: JsonValue?) = (v as? JsonValue.Str)?.value
        fun int(v: JsonValue?): Int? {
            val n = (v as? JsonValue.Num)?.value ?: return null
            return if (n == n.toInt().toDouble()) n.toInt() else null
        }
        fun pair(v: JsonValue?): Pair<Int, Int>? {
            val items = arr(v) ?: return null
            if (items.size != 2) return null
            val a = int(items[0]) ?: return null
            val b = int(items[1]) ?: return null
            return a to b
        }
        if (int(root.fields["format"]) != 2) return null
        if (str(root.fields["map"]) != definition.mapName) return null
        val maps = arr(root.fields["maps"]) ?: return null
        if (maps.size != definition.origins.size) return null
        val lineRanges = mutableListOf<Pair<String, IntRange>>()
        val bossRegions = mutableListOf<Simulator.BossRegion>()
        var nextLine = 0
        for ((i, entry) in maps.withIndex()) {
            val m = obj(entry) ?: return null
            if (str(m.fields["map"]) != definition.origins[i]) return null
            val (secLo, secHi) = pair(m.fields["sectors"]) ?: return null
            if (secLo..(secHi - 1) != definition.sectorRanges[i].second) {
                return null
            }
            val start = arr(m.fields["start"]) ?: return null
            if (start.size != 3) return null
            val sx = int(start[0]) ?: return null
            val sy = int(start[1]) ?: return null
            val sa = int(start[2]) ?: return null
            if (Triple(sx, sy, sa) != definition.starts[i]) return null
            val (lineLo, lineHi) = pair(m.fields["lines"]) ?: return null
            if (lineLo != nextLine || lineHi <= lineLo) return null
            nextLine = lineHi
            lineRanges += definition.origins[i] to (lineLo..(lineHi - 1))
            m.fields["tag_base"]?.let { raw ->
                bossRegions += Simulator.BossRegion(
                    definition.origins[i], secLo..(secHi - 1),
                    int(raw) ?: return null)
            }
        }
        if (nextLine > definition.totalLines) return null
        // Boss-death region synthesis (marker-carried origin,
        // option (b) in the Op15 prep): the gate must not
        // depend on the facts carrying tag_base for the boss
        // origin. Tag base 0 is safe -- the gate ends the
        // level, it never fires a tagged special. A tag_base
        // the facts do carry for that origin wins.
        definition.bossDeathOrigin?.let { bossOrigin ->
            if (bossRegions.none { it.map == bossOrigin }) {
                val sectors = definition.sectorRanges.first {
                    it.first == bossOrigin
                }.second
                bossRegions += Simulator.BossRegion(
                    bossOrigin, sectors, tagBase = 0)
                bossRegions.sortBy { it.sectors.first }
            }
        }
        val joinEntries = arr(root.fields["joins"]) ?: return null
        if (joinEntries.size != definition.origins.size - 1) return null
        // Lines a cut-wall piece may never claim: the live exits
        // and every join line the facts name. Present-but-
        // malformed join fields fail closed, like opened/cuts.
        val reservedLines = mutableSetOf<Int>()
        reservedLines += definition.normalExitLines
        reservedLines += definition.secretExitLines
        for (entry in joinEntries) {
            val j = obj(entry) ?: return null
            for (key in listOf(
                "switch_line", "exit_line", "entry_line")) {
                val raw = j.fields[key] ?: continue
                reservedLines += int(raw) ?: return null
            }
            j.fields["also_switch_lines"]?.let { raw ->
                for (v in arr(raw) ?: return null) {
                    reservedLines += int(v) ?: return null
                }
            }
            j.fields["trips"]?.let { raw ->
                for (v in arr(raw) ?: return null) {
                    val trip = obj(v) ?: return null
                    reservedLines +=
                        int(trip.fields["line"]) ?: return null
                }
            }
        }
        val joins = mutableListOf<JoinSpec>()
        val pieceOrigins = mutableMapOf<Int, String>()
        var nextSector = definition.firstConnectiveSector
        for ((i, entry) in joinEntries.withIndex()) {
            val j = obj(entry) ?: return null
            val name =
                "${definition.origins[i]}-${definition.origins[i + 1]}"
            if (str(j.fields["name"]) != name) return null
            val (lo, hi) = pair(j.fields["sectors"]) ?: return null
            if (lo != nextSector || hi <= lo) return null
            nextSector = hi
            joins += JoinSpec(name, lo..(hi - 1))
            // Cut-wall pieces (opened door walls, tunnel cuts):
            // each belongs to its parent line's origin.
            for (key in listOf("opened", "cuts")) {
                // Present but not an array = malformed facts,
                // not an absent field: fail closed.
                val raw = j.fields[key] ?: continue
                val entries = arr(raw) ?: return null
                for (pieceEntry in entries) {
                    val pe = obj(pieceEntry) ?: return null
                    val parent = int(pe.fields["line"]) ?: return null
                    val origin = lineRanges.firstOrNull {
                        parent in it.second
                    }?.first ?: return null
                    val pieces = arr(pe.fields["pieces"])
                        ?: return null
                    for (piece in pieces) {
                        val line = int(piece) ?: return null
                        if (line < nextLine ||
                            line >= definition.totalLines ||
                            line in reservedLines) return null
                        if (pieceOrigins.put(line, origin) != null) {
                            return null // claimed twice
                        }
                    }
                }
            }
        }
        // Live exits must be exactly the registered set: every
        // normal-exit line (a walk-over pad lists all its
        // sides) plus the secret exit when one is registered.
        // A boss-death lump registers no normal lines, so its
        // facts must carry exits: [] (plus the secret set when
        // it has one) -- any normal entry fails closed here.
        val exits = arr(root.fields["exits"]) ?: return null
        val expectedExits = definition.normalExitLines.map {
            Triple(definition.normalExitOrigin, it, "normal")
        } + (definition.secretExitOrigin?.let { origin ->
            definition.secretExitLines.map { line ->
                Triple(origin, line, "secret")
            }
        } ?: emptyList())
        val actualExits = exits.map { entry ->
            val e = obj(entry) ?: return null
            val map = str(e.fields["map"]) ?: return null
            val line = int(e.fields["merged_line"]) ?: return null
            val kind = str(e.fields["kind"]) ?: return null
            Triple(map, line, kind)
        }
        if (actualExits.sortedBy { it.second } !=
            expectedExits.sortedBy { it.second }) return null
        // Crossings: exactly the registered secret/return pair
        // with its landings, or none in a lump without a secret.
        val crossings = arr(root.fields["crossings"]) ?: return null
        if (definition.secretExitOrigin == null) {
            if (crossings.isNotEmpty()) return null
        } else {
            if (crossings.size != 2) return null
            fun crossingOk(
                fromMap: String, fromLine: Int,
                toMap: String, land: Triple<Int, Int, Int>,
            ): Boolean = crossings.any { c ->
                val co = obj(c) ?: return@any false
                val from = obj(co.fields["from"])
                val to = obj(co.fields["to"])
                val landArr = to?.let { arr(it.fields["land"]) }
                // The registered line is the merged-lump index.
                // A crossing out of the lump carries it as
                // merged_line (E9M6's secret exit is E3M6 line
                // 662, merged 4279); a crossing back in from
                // the secret singleton has only its own line.
                // A present-but-malformed merged_line fails
                // closed instead of falling back to line.
                val fromLineActual = from?.let {
                    if ("merged_line" in it.fields) {
                        int(it.fields["merged_line"])
                    } else {
                        int(it.fields["line"])
                    }
                }
                from != null && to != null &&
                    str(from.fields["map"]) == fromMap &&
                    fromLineActual == fromLine &&
                    str(to.fields["map"]) == toMap &&
                    landArr != null && landArr.size == 3 &&
                    int(landArr[0]) == land.first &&
                    int(landArr[1]) == land.second &&
                    int(landArr[2]) == land.third
            }
            val secretMap = definition.secretMap ?: return null
            val secretLanding = definition.secretLanding ?: return null
            val returnOrigin = definition.returnOrigin ?: return null
            val returnFromLine = definition.returnFromLine
                ?: return null
            val returnLanding = definition.returnLanding ?: return null
            if (!crossingOk(
                    definition.secretExitOrigin,
                    definition.secretExitLine ?: return null,
                    secretMap, secretLanding)) return null
            if (!crossingOk(
                    secretMap, returnFromLine,
                    returnOrigin, returnLanding)) return null
        }
        return Spec(definition, lineRanges, joins, pieceOrigins, bossRegions)
    }

    /**
     * Automap masking binding for a merged lump, from the facts
     * ranges: origin lines hide until that origin is entered,
     * join connector lines hide until their join is approached,
     * secret sectors are sector-special-9 within each origin.
     * Same rules as the Op1 binding.
     */
    fun automapBinding(
        map: MapData,
        spec: Spec,
        enteredOrigins: Collection<String> = emptyList(),
    ): StitchAutomapBinding {
        val definition = spec.definition
        val sectorOrigins = HashMap<Int, String>()
        for ((origin, range) in definition.sectorRanges) {
            for (s in range) sectorOrigins[s] = origin
        }
        val secretSectors = HashMap<Int, String>()
        map.sectors.forEachIndexed { i, sector ->
            val origin = sectorOrigins[i]
            if (origin != null && sector.special == 9) {
                secretSectors[i] = "$origin:S$i"
            }
        }
        fun sectorOf(side: Int): Int =
            map.sidedefs.getOrNull(side)?.sector ?: -1
        val lines = map.linedefs.mapIndexed { i, def ->
            val a = sectorOf(def.side0)
            val b = if (def.side1 >= 0) sectorOf(def.side1) else -1
            val origin = spec.pieceOrigins[i]
                ?: spec.originForLine(i)
            if (origin == null) {
                val join = spec.joins.firstOrNull {
                    a in it.sectors || b in it.sectors
                } ?: spec.joins.last()
                TaggedLine(
                    index = i, origin = join.seamId,
                    flags = def.flags, seam = true,
                )
            } else {
                val bounds = mutableSetOf<String>()
                val interiors = mutableSetOf<String>()
                val secretA = secretSectors[a]
                val secretB = secretSectors[b]
                when {
                    secretA != null && secretB != null && a != b -> {
                        bounds += secretA; bounds += secretB
                    }
                    secretA != null && secretB != null ->
                        interiors += secretA
                    secretA != null && def.side1 < 0 ->
                        interiors += secretA
                    secretA != null -> bounds += secretA
                    secretB != null -> bounds += secretB
                }
                TaggedLine(
                    index = i, origin = origin, flags = def.flags,
                    boundsSecrets = bounds, secretInteriors = interiors,
                )
            }
        }
        val approach = HashMap<Int, Set<String>>()
        for (join in spec.joins) {
            for (s in join.sectors) approach[s] = setOf(join.seamId)
        }
        val state = MaskState()
        for (origin in enteredOrigins) {
            if (origin in definition.origins) state.enterOrigin(origin)
        }
        return StitchAutomapBinding(
            lines = lines,
            state = state,
            sectorOrigins = sectorOrigins,
            secretSectors = secretSectors,
            seamApproachSectors = approach,
        )
    }

    /** One first-entry duty surfaced by [Tracker.onSector]. */
    data class EntryEvent(
        val origin: String,
        val firstEntry: Boolean,
        val keyClear: Boolean,
        val checkpoint: Boolean,
    )

    /**
     * Tracks which origin the player is in by merged sector.
     * Join sectors (no origin) keep the previous origin.
     * Key-clear fires exactly once per origin, on first entry.
     */
    class Tracker(val definition: Definition) {
        var currentOrigin: String? = null
            private set
        private val entered = mutableSetOf<String>()

        fun entered(origin: String): Boolean = origin in entered

        fun onSector(sector: Int): EntryEvent? {
            val origin = definition.originForSector(sector) ?: return null
            if (origin == currentOrigin) return null
            currentOrigin = origin
            val first = entered.add(origin)
            return EntryEvent(
                origin = origin,
                firstEntry = first,
                keyClear = first,
                checkpoint = first,
            )
        }

        fun reset() {
            currentOrigin = null
            entered.clear()
        }

        /** Seed entered origins (mid-lump save load). */
        fun markEntered(vararg originsToMark: String) {
            entered += originsToMark.filter { it in definition.origins }
        }

        /** Origins entered so far, in lump order (held across
         *  a secret detour so the return seeding is exact). */
        fun enteredOrigins(): List<String> =
            definition.origins.filter { it in entered }
    }
}
