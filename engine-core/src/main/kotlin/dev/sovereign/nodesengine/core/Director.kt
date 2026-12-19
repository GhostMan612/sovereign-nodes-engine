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

/** Elite behavior grafts (one per elite; roster doc 14 Dec 2026). */
val ELITE_GRAFTS: List<String> = listOf("Frenzied", "Volatile", "Summoner", "Bulwark", "Sniper")

/**
 * Director prototype (M3-7): deterministic budget spending.
 * Same seed + budget + roster + anchors => same decisions, so a replay
 * stream that records the seed reproduces every wave exactly.
 * Counter-composition: roles are weighted against the player's dominant
 * ammo stock (cell hoarders meet rushers/skirmishers, rocket stockpiles
 * meet close rushers) — simplified prototype, labeled.
 */
class PrototypeDirector(
    private val hellEscalates: Boolean = false,
    private val dominantAmmo: AmmoType = AmmoType.NONE,
) : Director {
    override fun plan(
        seed: Long,
        budget: DirectorBudget,
        chapterIndex: Int,
        roster: List<ThingDefinition>,
        anchors: List<SpawnAnchor>,
    ): List<DirectorDecision> {
        if (budget.points <= 0 || anchors.isEmpty()) return emptyList()
        // Hell Escalates: ID24 pool (directorFromChapter 10) may field
        // from Plutonia (chapter 8) in Continuous; otherwise chapter gate.
        val eligible = roster.filter { def ->
            def.monster && def.killable && def.directorCost in 1..budget.points &&
                (def.directorFromChapter <= chapterIndex ||
                    (hellEscalates && def.directorFromChapter == 10 && chapterIndex >= 8))
        }
        if (eligible.isEmpty()) return emptyList()
        var state = (seed xor (seed ushr 32)).toInt().let { if (it == 0) 0x2545F491 else it }
        fun next(bound: Int): Int {
            state = state * 1664525 + 1013904223
            return ((state.toLong() and 0xFFFFFFFFL) % bound).toInt()
        }
        fun weight(def: ThingDefinition): Int {
            var w = 10
            when (dominantAmmo) {
                AmmoType.CELLS ->
                    if (CombatRole.RUSHER in def.roles || CombatRole.SKIRMISHER in def.roles) w += 10
                AmmoType.ROCKETS ->
                    if (CombatRole.RUSHER in def.roles) w += 10
                AmmoType.SHELLS ->
                    if (CombatRole.GUNNER in def.roles || CombatRole.ARTILLERY in def.roles) w += 10
                else -> Unit
            }
            return w
        }
        val decisions = mutableListOf<DirectorDecision>()
        var remaining = budget.points
        var guard = 0
        while (remaining > 0 && guard++ < 64) {
            val affordable = eligible.filter { it.directorCost <= remaining }
            if (affordable.isEmpty()) break
            val totalWeight = affordable.sumOf { weight(it) }
            var roll = next(totalWeight)
            var chosen = affordable.last()
            for (def in affordable) {
                roll -= weight(def)
                if (roll < 0) { chosen = def; break }
            }
            val anchor = anchors[next(anchors.size)]
            // Roughly one in four director spawns is promoted elite when
            // the budget can pay the promotion surcharge (half cost).
            val surcharge = chosen.directorCost / 2
            val elite = if (next(4) == 0 && remaining >= chosen.directorCost + surcharge) {
                ELITE_GRAFTS[next(ELITE_GRAFTS.size)]
            } else null
            remaining -= chosen.directorCost + if (elite != null) surcharge else 0
            decisions += DirectorDecision(
                trigger = DirectorTrigger.KEY_ACQUIRED,
                thing = chosen.id,
                anchor = anchor,
                eliteGraft = elite,
            )
        }
        return decisions
    }
}

object DirectorMath {
    /**
     * Player Power Score (prototype): health/armor, owned weapons and
     * ammo stock converted to director points. Pistol start (100hp,
     * pistol, 50 bullets) scores ~55; authored-map baseline is the sum
     * of placed monsters' director costs scaled down, so a pistol-start
     * player on an authored map gets ~zero budget (map plays as authored)
     * while a carried-over arsenal creates a deficit to spend.
     */
    fun powerScore(
        health: Int, armor: Int, weaponCount: Int,
        ammo: Map<AmmoType, Int>, backpack: Boolean,
    ): PlayerPowerScore {
        var score = health / 4 + armor / 4 + weaponCount * 15
        score += (ammo[AmmoType.BULLETS] ?: 0) / 10
        score += (ammo[AmmoType.SHELLS] ?: 0) / 2
        score += (ammo[AmmoType.ROCKETS] ?: 0) * 2
        score += (ammo[AmmoType.CELLS] ?: 0) / 5
        if (backpack) score += 20
        return PlayerPowerScore(score)
    }

    fun baselineThreat(placedMonsterCosts: List<Int>): MapBaselineThreat =
        MapBaselineThreat(placedMonsterCosts.sum() / 4)
}
