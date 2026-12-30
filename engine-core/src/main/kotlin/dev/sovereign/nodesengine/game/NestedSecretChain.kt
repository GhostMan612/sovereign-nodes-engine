package dev.sovereign.nodesengine.game

/**
 * Generic nested secret snapshot chain for merged-lump host
 * routing (Op13: MAP15 secret -> MAP31, MAP31 secret -> MAP32,
 * both normal exits return to MAP16).
 *
 * Only the root frame carries a snapshot: the merged lump's
 * state at its secret exit, plus the origins entered by then
 * (return seeding / key-clear stays exact). Nested secret
 * singletons hold no snapshot of their own -- their return
 * target is the same lump origin, never the intermediate
 * secret map -- so descending pushes a marker frame that
 * guards the root snapshot's lifetime across the nested leg:
 * it must not be taken, cleared, or overwritten by singleton
 * state on the way through. Whichever return lands on the
 * shared return origin (depth-1 normal return, or depth-2
 * nested return) unwinds the whole chain and hands the root
 * frame back exactly once.
 *
 * Fail-closed throughout, never partial:
 *  - [pushRoot] on a live chain refuses (no clobber of the
 *    held snapshot by a repeated or re-armed secret exit).
 *  - [descend] with no root (direct start in the intermediate
 *    secret map), at [maxDepth] (overflow), or toward a
 *    different return origin refuses without mutation; the
 *    campaign advance itself is untouched, so the player
 *    still routes and the return falls back to a fresh lump.
 *  - [pop] / [unwindForReturn] on an empty chain (underflow)
 *    or toward a mismatched return origin return null
 *    without mutation.
 *
 * Single-secret lumps (Op3-Op8 shape) use only the root frame:
 * push at the secret exit, unwind at the return -- identical
 * observable behaviour to the previous take-once vault.
 */
class NestedSecretSnapshotChain<T>(val maxDepth: Int = 2) {

    init {
        require(maxDepth >= 1) { "maxDepth must be >= 1, was $maxDepth" }
    }

    /**
     * One chain frame. The root frame's [snapshot] is the
     * merged lump state; nested marker frames carry null.
     * [returnMap] is the shared return origin every frame in
     * the chain unwinds to. [enteredOrigins] is meaningful on
     * the root frame only.
     */
    data class Frame<T>(
        val snapshot: T?,
        val returnMap: String,
        val enteredOrigins: List<String> = emptyList(),
    )

    private val frames = mutableListOf<Frame<T>>()

    /** Current chain depth: 0 = no detour, 1 = in the secret
     *  singleton, 2 = in the nested secret singleton. */
    val depth: Int get() = frames.size

    /** True while a root snapshot is held, at any depth. */
    val hasSnapshot: Boolean get() = frames.firstOrNull()?.snapshot != null

    /**
     * Push the root frame at the merged lump's secret exit.
     * Refuses (false, no mutation) when a chain is already
     * live: the held snapshot is never overwritten.
     */
    fun pushRoot(
        snapshot: T,
        returnMap: String,
        enteredOrigins: List<String> = emptyList(),
    ): Boolean {
        if (frames.isNotEmpty()) return false
        frames += Frame(snapshot, returnMap, enteredOrigins.toList())
        return true
    }

    /**
     * Descend one nested secret leg (MAP31 -> MAP32): push a
     * marker frame so the root snapshot survives the crossing
     * untouched. Refuses (false, no mutation) on underflow
     * (no root held), overflow (already at [maxDepth]), or a
     * return origin that differs from the root's.
     */
    fun descend(returnMap: String): Boolean {
        val root = frames.firstOrNull() ?: return false
        if (frames.size >= maxDepth) return false
        if (!root.returnMap.equals(returnMap, ignoreCase = true)) {
            return false
        }
        frames += Frame(snapshot = null, returnMap = root.returnMap)
        return true
    }

    /**
     * Pop the top frame, or null on underflow. Host return
     * handling uses [unwindForReturn]; this is the stack
     * primitive underneath it.
     */
    fun pop(): Frame<T>? =
        if (frames.isEmpty()) null else frames.removeAt(frames.lastIndex)

    /**
     * Peek without consuming: true iff a root snapshot is held
     * for a return landing on [returnMap]. A failed map build
     * on the return boundary must not consume the snapshot,
     * so seeding decisions peek and only the successful
     * re-entry unwinds.
     */
    fun hasSnapshotForReturn(returnMap: String): Boolean {
        val root = frames.firstOrNull() ?: return false
        return root.snapshot != null &&
            root.returnMap.equals(returnMap, ignoreCase = true)
    }

    /** Origins entered at the root secret exit, for return
     *  seeding; empty when no snapshot is held for [returnMap]. */
    fun enteredOriginsForReturn(returnMap: String): List<String> =
        if (hasSnapshotForReturn(returnMap)) {
            frames.first().enteredOrigins
        } else {
            emptyList()
        }

    /**
     * Unwind the whole chain for a return landing on
     * [returnMap], returning the root frame (snapshot +
     * entered origins) exactly once, at any depth: the
     * depth-1 normal return and the depth-2 nested return
     * land on the same origin and restore the same snapshot.
     * Null without mutation on underflow or return mismatch.
     */
    fun unwindForReturn(returnMap: String): Frame<T>? {
        val root = frames.firstOrNull() ?: return null
        if (!root.returnMap.equals(returnMap, ignoreCase = true)) {
            return null
        }
        frames.clear()
        return root
    }

    /** Drop the whole chain (pack install, direct map start,
     *  save load, or a lump normal exit with a live chain --
     *  a state that must never carry into the next lump). */
    fun clear() {
        frames.clear()
    }
}

/**
 * Pure routing decision for the nested leg, shared by the
 * host and its tests: given the campaign [position] whose
 * secret exit just fired and the live chain [depth], the
 * return origin a descend would guard, or null when this
 * secret exit is not a nested crossing of a held snapshot.
 *
 * Null (no descend, campaign advance untouched) when:
 *  - no root snapshot is held ([depth] 0: direct start in
 *    the intermediate secret map -- the return then enters
 *    the lump fresh, the documented fallback);
 *  - the chain is already at [maxDepth] (overflow);
 *  - a branch overlay is active or hosted here (branch entry
 *    takes precedence in [CampaignAdvance], so this secret
 *    exit does not take the in-chapter leg at all);
 *  - [position] hosts no secret leg, or its secret target
 *    has no listed return (fail-closed leg table).
 *
 * The return origin is the nested secret map's own return
 * target from the same leg table that routes the advance
 * (MAP32 -> MAP16), so descend/unwind cannot drift from
 * campaign routing.
 */
object NestedSecretRouting {
    fun nestedReturnMap(
        position: CampaignPosition,
        depth: Int,
        maxDepth: Int,
    ): String? {
        if (depth < 1 || depth >= maxDepth) return null
        if (position.branch != null) return null
        if (position.branchesHere().isNotEmpty()) return null
        val chapterId = position.chapter.id
        val secretIndex = CampaignMaps.secretExitTarget(
            chapterId, position.mapIndex) ?: return null
        val returnIndex = CampaignMaps.secretReturnTarget(
            chapterId, secretIndex) ?: return null
        return CampaignMaps.mapName(chapterId, returnIndex)
    }
}
