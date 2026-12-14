package dev.sovereign.nodesengine.ext

import dev.sovereign.nodesengine.core.*

/**
 * Sovereign roster: genealogy defects as demons, same registry/director.
 * Editor numbers in the 3100+ block are reserved Sovereign range (M0
 * allocation, ours to define). Roster kept by Glenn, 14 Dec 2026.
 */
object SovereignContent {
    fun registerInto(r: EngineRegistries) {
        r.things.register(ThingDefinition(ThingId(3101), "Graver", 150, 12, 24, setOf(CombatRole.RUSHER), directorCost = 50))
        r.things.register(ThingDefinition(ThingId(3102), "Obituary Wailer", 200, 8, 24, setOf(CombatRole.AREA_DENIAL), directorCost = 70))
        r.things.register(ThingDefinition(ThingId(3103), "Contract Breacher", 400, 12, 24, setOf(CombatRole.SKIRMISHER, CombatRole.TANK), directorCost = 120))
        r.things.register(ThingDefinition(ThingId(3104), "Twin Shade", 120, 10, 20, setOf(CombatRole.SKIRMISHER), directorCost = 60))
        r.things.register(ThingDefinition(ThingId(3105), "Chainbreaker", 250, 16, 24, setOf(CombatRole.RUSHER), directorCost = 80))
        r.things.register(ThingDefinition(ThingId(3106), "Hollow Archivist", 500, 8, 32, setOf(CombatRole.ARTILLERY, CombatRole.TANK), directorCost = 150))
        // Sealed living node: consent as game mechanic — never a kill target.
        r.things.register(ThingDefinition(ThingId(3107), "Warden", 10_000, 0, 32, setOf(CombatRole.GUARDIAN), directorCost = 0, killable = false))
        r.things.register(ThingDefinition(ThingId(3108), "Trustbound", 1000, 8, 32, setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS), directorCost = 240))
    }

    /** Elite behavior grafts (director promotion, one per elite). */
    val eliteGrafts: List<String> = listOf("Frenzied", "Volatile", "Summoner", "Bulwark", "Sniper")
}
