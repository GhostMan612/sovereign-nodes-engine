package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Id24Result
import dev.sovereign.nodesengine.core.JsonParser
import dev.sovereign.nodesengine.core.JsonValue
import dev.sovereign.nodesengine.wad.MapData

/**
 * Host routing for the merged Operation 1 lump (E1M1..E1M5 in one
 * map, E1M9 singleton virtual in/out). Placements/sector ranges are
 * the handoff coordinates for that lump; no map payload lives here.
 *
 * Rules:
 *  - Secret exit advances FROM E1M3 (campaign position still names
 *    E1M1 while the merged lump runs), landing on E1M9's own start.
 *  - E1M9 return restores the merged-lump snapshot taken at the
 *    secret exit, then places the player at the E1M4 start
 *    (2256, 4512) facing 0 -- exactly one physical arrival into
 *    E1M4 (the hallway)
 *    plus this virtual return, never a second co-resident copy.
 *  - Normal exit advances FROM E1M5, landing on E1M6.
 *  - First entry into each origin (by merged sector range) clears
 *    held keys; hall/airlock sectors belong to no origin, so the
 *    player stays in the origin they left while inside one.
 */
object Op1MergedHost {
    val origins = listOf("E1M1", "E1M2", "E1M3", "E1M4", "E1M5")

    /** Merged sector ranges, first..last inclusive, per origin. */
    val sectorRanges: List<Pair<String, IntRange>> = listOf(
        "E1M1" to 0..87,
        "E1M2" to 88..287,
        "E1M3" to 288..464,
        "E1M4" to 465..603,
        "E1M5" to 604..746,
    )

    /** First connective (hall/airlock/stair) sector; >= this = no origin. */
    const val FIRST_CONNECTIVE_SECTOR = 747

    const val SECRET_EXIT_ORIGIN = "E1M3"
    const val NORMAL_EXIT_ORIGIN = "E1M5"

    /** Merged-lump linedef indices of the live exits. */
    const val SECRET_EXIT_LINE = 2304
    const val NORMAL_EXIT_LINE = 3784

    /** Per-origin start inside the merged lump: (x, y, angle). */
    val starts: List<Triple<Int, Int, Int>> = listOf(
        Triple(2784, -2144, 270), // E1M1
        Triple(-32, -240, 90), // E1M2
        Triple(-128, 2992, 90), // E1M3
        Triple(2256, 4512, 0), // E1M4
        Triple(6032, 3744, 0), // E1M5
    )

    fun startFor(origin: String): Triple<Int, Int, Int>? =
        origins.indexOf(origin).takeIf { it >= 0 }?.let { starts[it] }

    /** E1M9's own start (secret-exit landing). */
    const val SECRET_LANDING_X = 96
    const val SECRET_LANDING_Y = -272
    const val SECRET_LANDING_ANGLE = 0

    /** E1M4 start inside the merged lump (secret-return landing). */
    const val RETURN_LANDING_X = 2256
    const val RETURN_LANDING_Y = 4512
    const val RETURN_LANDING_ANGLE = 0

    fun isMergedCluster(clusterOrigins: List<String>?): Boolean =
        clusterOrigins == origins

    /** Lump name of the merged map in the baked pack. A pack
     *  starting at E1M1 would stitch the origins itself; no
     *  authored map is E9M1, so a new game starts straight in
     *  the merged lump and the originals stay as they are. */
    const val MERGED_MAP_NAME = "E9M1"

    /** One join's connective sectors (belong to no origin). */
    data class JoinSpec(val name: String, val sectors: IntRange) {
        /** Automap seam id for this join's connector lines. */
        val seamId: String get() = "SEAM:$name"
    }

    /**
     * Validated OPSEAMS (format 2) registration for the merged
     * lump: per-origin line/sector ranges and the joins. The
     * host activates merged routing only for a lump whose
     * OPSEAMS parses and agrees with the placements above --
     * a bare E9M1 map without it plays as a plain single map.
     */
    data class Spec(
        val mapName: String,
        /** Origin -> merged linedef range, first..last inclusive. */
        val lineRanges: List<Pair<String, IntRange>>,
        val joins: List<JoinSpec>,
    ) {
        fun originForLine(line: Int): String? =
            lineRanges.firstOrNull { line in it.second }?.first

        /** First connective linedef; >= this = join geometry. */
        val firstJoinLine: Int get() = lineRanges.last().second.last + 1
    }

    /**
     * Parse + validate an OPSEAMS lump. Null (fail closed, host
     * stays inert) on any disagreement: format other than 2,
     * map other than [MERGED_MAP_NAME], origins other than
     * E1M1..E1M5 in order, sector ranges or starts differing
     * from the placements above, non-contiguous line ranges,
     * joins not covering the connective sectors in order, or
     * exit/crossing landings differing from the host list.
     */
    fun parseOpseams(bytes: ByteArray): Spec? {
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
        if (str(root.fields["map"]) != MERGED_MAP_NAME) return null
        val maps = arr(root.fields["maps"]) ?: return null
        if (maps.size != origins.size) return null
        val lineRanges = mutableListOf<Pair<String, IntRange>>()
        var nextLine = 0
        for ((i, entry) in maps.withIndex()) {
            val m = obj(entry) ?: return null
            if (str(m.fields["map"]) != origins[i]) return null
            val (secLo, secHi) = pair(m.fields["sectors"]) ?: return null
            if (secLo..(secHi - 1) != sectorRanges[i].second) return null
            val start = arr(m.fields["start"]) ?: return null
            if (start.size != 3) return null
            val sx = int(start[0]) ?: return null
            val sy = int(start[1]) ?: return null
            val sa = int(start[2]) ?: return null
            if (Triple(sx, sy, sa) != starts[i]) return null
            val (lineLo, lineHi) = pair(m.fields["lines"]) ?: return null
            if (lineLo != nextLine || lineHi <= lineLo) return null
            nextLine = lineHi
            lineRanges += origins[i] to (lineLo..(lineHi - 1))
        }
        val joinEntries = arr(root.fields["joins"]) ?: return null
        if (joinEntries.size != origins.size - 1) return null
        val joins = mutableListOf<JoinSpec>()
        var nextSector = FIRST_CONNECTIVE_SECTOR
        for ((i, entry) in joinEntries.withIndex()) {
            val j = obj(entry) ?: return null
            val name = "${origins[i]}-${origins[i + 1]}"
            if (str(j.fields["name"]) != name) return null
            val (lo, hi) = pair(j.fields["sectors"]) ?: return null
            if (lo != nextSector || hi <= lo) return null
            nextSector = hi
            joins += JoinSpec(name, lo..(hi - 1))
        }
        val exits = arr(root.fields["exits"]) ?: return null
        fun exitOk(map: String, line: Int, kind: String): Boolean =
            exits.any { e ->
                val o = obj(e)
                o != null && str(o.fields["map"]) == map &&
                    int(o.fields["merged_line"]) == line &&
                    str(o.fields["kind"]) == kind
            }
        if (!exitOk(SECRET_EXIT_ORIGIN, SECRET_EXIT_LINE, "secret")) return null
        if (!exitOk(NORMAL_EXIT_ORIGIN, NORMAL_EXIT_LINE, "normal")) return null
        val crossings = arr(root.fields["crossings"]) ?: return null
        fun landingOk(toMap: String, x: Int, y: Int, angle: Int): Boolean =
            crossings.any { c ->
                val to = obj(obj(c)?.fields?.get("to"))
                val land = to?.let { arr(it.fields["land"]) }
                to != null && str(to.fields["map"]) == toMap &&
                    land != null && land.size == 3 &&
                    int(land[0]) == x && int(land[1]) == y &&
                    int(land[2]) == angle
            }
        if (!landingOk(
                "E1M9", SECRET_LANDING_X, SECRET_LANDING_Y,
                SECRET_LANDING_ANGLE)) return null
        if (!landingOk(
                "E1M4", RETURN_LANDING_X, RETURN_LANDING_Y,
                RETURN_LANDING_ANGLE)) return null
        return Spec(MERGED_MAP_NAME, lineRanges, joins)
    }

    /**
     * Automap masking binding for the merged lump, from the
     * OPSEAMS ranges: origin lines hide until that origin is
     * entered (host first-entry duty), join connector lines
     * hide until their join is approached, secret sectors are
     * sector-special-9 within each origin's range. Join lines
     * take the seam of the join sector they border; a join line
     * bordering no join sector falls back to the first join
     * whose sectors it does not precede -- in practice the
     * opened exit/entry wall pieces, approached with their join.
     */
    fun automapBinding(
        map: MapData,
        spec: Spec,
        enteredOrigins: Collection<String> = emptyList(),
    ): StitchAutomapBinding {
        val sectorOrigins = HashMap<Int, String>()
        for ((origin, range) in sectorRanges) {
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
            val origin = spec.originForLine(i)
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
            if (origin in origins) state.enterOrigin(origin)
        }
        return StitchAutomapBinding(
            lines = lines,
            state = state,
            sectorOrigins = sectorOrigins,
            secretSectors = secretSectors,
            seamApproachSectors = approach,
        )
    }

    /** Origin owning [sector], or null for hall/airlock/out-of-range. */
    fun originForSector(sector: Int): String? =
        sectorRanges.firstOrNull { sector in it.second }?.first

    /**
     * Campaign position a merged-lump exit advances from, or null
     * when [position]/[clusterOrigins] is not the merged Op1 lump
     * at its first origin (caller keeps legacy cluster advance).
     * Secret exit rebases to E1M3, normal exit to E1M5.
     */
    fun exitAdvancePosition(
        position: CampaignPosition,
        clusterOrigins: List<String>?,
        secretExit: Boolean,
    ): CampaignPosition? {
        if (!isMergedCluster(clusterOrigins)) return null
        // Position names E1M1 on first entry, E1M4 after the E1M9
        // secret return re-enters the same lump; either way the
        // exit origin's absolute index is what advance needs.
        if (position.mapIndex != 0 &&
            position.mapIndex != origins.indexOf("E1M4")) return null
        val base = position.copy(mapIndex = 0)
        if (!SeamCaller.isConsecutiveCluster(base, origins)) return null
        val exitOrigin = if (secretExit) SECRET_EXIT_ORIGIN else NORMAL_EXIT_ORIGIN
        return position.copy(mapIndex = origins.indexOf(exitOrigin))
    }

    /** One first-entry duty surfaced by [Tracker.onSector]. */
    data class EntryEvent(
        val origin: String,
        val firstEntry: Boolean,
        /** Host must clear held keys (first entry only). */
        val keyClear: Boolean,
        /** Host may arm checkpoint / automap reveal (first entry). */
        val checkpoint: Boolean,
    )

    /**
     * Tracks which origin the player is in by merged sector.
     * Hall sectors (no origin) keep the previous origin. Key-clear
     * fires exactly once per origin, on first entry; re-entry
     * (including the E1M9 return into an already-entered E1M4, or
     * a first E1M4 entry via return) follows the same rule.
     */
    class Tracker {
        var currentOrigin: String? = null
            private set
        private val entered = mutableSetOf<String>()

        fun entered(origin: String): Boolean = origin in entered

        /** Observe the player's merged sector; null = no change/duty. */
        fun onSector(sector: Int): EntryEvent? {
            val origin = originForSector(sector) ?: return null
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

        /** Seed entered origins (snapshot restore / secret return). */
        fun markEntered(vararg originsToMark: String) {
            entered += originsToMark.filter { it in origins }
        }
    }

    /**
     * Holds the merged-lump snapshot across the E1M9 detour.
     * Store once at the secret exit; [take] restores exactly once
     * (a second take is null -- fail-closed, host starts fresh
     * rather than restoring a stale lump twice).
     */
    class SnapshotVault<T> {
        private var held: T? = null
        val hasSnapshot: Boolean get() = held != null

        fun store(snapshot: T) {
            held = snapshot
        }

        fun take(): T? {
            val snapshot = held
            held = null
            return snapshot
        }

        fun clear() {
            held = null
        }
    }
}
