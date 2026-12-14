package dev.sovereign.nodesengine.core

/**
 * Spawn director: built into engine-core, profile-gated (off in
 * VANILLA_STRICT). Same budget/anchor/determinism machinery serves Doom
 * campaign balance and Sovereign genealogy-driven spawning.
 * Every decision is derived from a recorded seed so demos/saves replay
 * exactly. M0: interfaces + budget math only; spawning lands with playsim.
 */
data class PlayerPowerScore(val value: Int)
data class MapBaselineThreat(val value: Int)

data class DirectorBudget(val points: Int) {
    companion object {
        /** Deficit of authored threat vs player power becomes budget.
         *  Pistol-start players get ~zero: the map plays as authored. */
        fun compute(power: PlayerPowerScore, baseline: MapBaselineThreat): DirectorBudget =
            DirectorBudget(maxOf(0, power.value - baseline.value))
    }
}

/** A legal reinforcement spawn point: existing monster position, closet,
 *  or out-of-sight sector. Never key/trigger-critical, never exit-blocking. */
data class SpawnAnchor(val mapName: String, val x: Int, val y: Int, val sectorTag: Int = 0)

enum class DirectorTrigger { KEY_ACQUIRED, KILL_FRACTION, AREA_ENTERED }

data class DirectorDecision(
    val trigger: DirectorTrigger,
    val thing: ThingId,
    val anchor: SpawnAnchor,
    val eliteGraft: String? = null,
)

interface Director {
    /** Deterministic: same seed + inputs => same decisions, recorded in demo/save. */
    fun plan(
        seed: Long,
        budget: DirectorBudget,
        chapterIndex: Int,
        roster: List<ThingDefinition>,
        anchors: List<SpawnAnchor>,
    ): List<DirectorDecision>
}
