package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Id24Result
import dev.sovereign.nodesengine.core.JsonParser
import dev.sovereign.nodesengine.core.JsonValue
import dev.sovereign.nodesengine.wad.MapData

/**
 * Host routing for merged Operation lumps beyond Op1 (E9M2 =
 * E1M6+E1M7, E9M3 = E2M1..E2M4; E1M8 singleton between them,
 * no secret exits in either lump). Placements/sector ranges are
 * the handoff coordinates for those lumps; no map payload here.
 *
 * Each lump carries its own facts lump (OPSEAM2 / OPSEAM3, same
 * format 2 as OPSEAMS) because a pack keeps only the last lump
 * of a name. The host activates merged routing only for a lump
 * whose facts parse and agree with the definition below -- a
 * bare E9M2/E9M3 map without them plays as a plain single map.
 *
 * Entry duties mirror Op1: first entry into each origin (by
 * merged sector range) clears held keys, arms the checkpoint
 * and reveals that origin on the automap; join sectors belong
 * to no origin. The lump's one live exit is its final origin's
 * normal exit, so campaign advance runs from the final origin
 * (E1M7 -> E1M8, E2M4 -> E2M5) via the generic cluster exit.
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
        /** Merged-lump linedef index of that exit. */
        val normalExitLine: Int,
    ) {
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
        normalExitLine = 2162,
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
        normalExitLine = 3886,
    )

    val definitions: List<Definition> = listOf(op2a, op2b)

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
     * order, the live normal exit differing, or any secret exit
     * or crossing (these lumps have none -- one appearing means
     * the lump is not the registered build).
     */
    fun parseFacts(bytes: ByteArray, definition: Definition): Spec? {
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
        }
        val joinEntries = arr(root.fields["joins"]) ?: return null
        if (joinEntries.size != definition.origins.size - 1) return null
        val joins = mutableListOf<JoinSpec>()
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
        }
        val exits = arr(root.fields["exits"]) ?: return null
        if (exits.size != 1) return null
        val exit = obj(exits[0]) ?: return null
        if (str(exit.fields["map"]) != definition.normalExitOrigin ||
            int(exit.fields["merged_line"]) != definition.normalExitLine ||
            str(exit.fields["kind"]) != "normal"
        ) return null
        val crossings = arr(root.fields["crossings"]) ?: return null
        if (crossings.isNotEmpty()) return null
        return Spec(definition, lineRanges, joins)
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
    }
}
