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

/**
 * Campaign wave-pool eligibility (Round7 lane07 call, Q32): Sovereign
 * species (reserved editor range 3100-3199) are genealogy/authored
 * content, never random campaign wave filler -- in E1 or any chapter.
 * Their registry default directorFromChapter=0 put 50-150-cost,
 * 150-500hp genealogy demons into the E1 pool by accident; the auto
 * named-elite overlay already excluded them as Doom chapter champion.
 * GenealogyDirector and authored named elites/placements are separate
 * paths and unaffected. One shared predicate so wave planning and
 * zone tranche sizing can never disagree about the pool.
 */
fun directorWaveEligible(
    def: ThingDefinition, chapterIndex: Int, hellEscalates: Boolean,
): Boolean =
    def.monster && def.killable && CombatRole.BOSS !in def.roles &&
        def.directorCost > 0 &&
        def.id.editorNumber !in 3100..3199 &&
        (def.directorFromChapter <= chapterIndex ||
            (hellEscalates && def.directorFromChapter == 10 &&
                chapterIndex >= 8))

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
            // Bosses are the named-elite slot, never random wave filler
            // (lane B6 sim: 16/7000 current runs fielded a wave boss);
            // Sovereign species are genealogy-only (directorWaveEligible).
            directorWaveEligible(def, chapterIndex, hellEscalates) &&
                def.directorCost <= budget.points
        }
        if (eligible.isEmpty()) return emptyList()
        var state = (seed xor (seed ushr 32)).toInt().let { if (it == 0) 0x2545F491 else it }
        fun next(bound: Int): Int {
            state = state * 1664525 + 1013904223
            return ((state.toLong() and 0xFFFFFFFFL) % bound).toInt()
        }
        fun weight(def: ThingDefinition): Int {
            // Inverse-cost composition (lane B6): uniform type picks made
            // 1.2-monster trickle waves; 480/(cost+20) fields fodder-led
            // waves (~5/wave at tranche 200) with heavies as punctuation.
            var w = maxOf(3, 480 / (def.directorCost + 20))
            val counter = when (dominantAmmo) {
                AmmoType.CELLS ->
                    CombatRole.RUSHER in def.roles || CombatRole.SKIRMISHER in def.roles
                AmmoType.ROCKETS -> CombatRole.RUSHER in def.roles
                AmmoType.SHELLS ->
                    CombatRole.GUNNER in def.roles || CombatRole.ARTILLERY in def.roles
                else -> false
            }
            if (counter) w = w * 3 / 2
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
            var anchor = anchors[next(anchors.size)]
            // Spread a wave across anchors instead of stacking one closet.
            if (anchors.size > 1) {
                val used = decisions.map { it.anchor }.toSet()
                var tries = 0
                while (anchor in used && used.size < anchors.size && tries < anchors.size) {
                    anchor = anchors[(anchors.indexOf(anchor) + 1) % anchors.size]
                    tries++
                }
            }
            // One in five promoted, surcharge 3/4 cost (lane B6: HP x1.5
            // plus graft was underpriced at cost/2; Bulwark frontal is
            // ~3x effective HP). decisionCost in DirectorZones mirrors.
            val surcharge = chosen.directorCost * 3 / 4
            val elite = if (next(5) == 0 && remaining >= chosen.directorCost + surcharge) {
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
