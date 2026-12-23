package dev.sovereign.nodesengine.game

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
