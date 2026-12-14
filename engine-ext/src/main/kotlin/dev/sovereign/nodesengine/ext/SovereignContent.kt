package dev.sovereign.nodesengine.ext

import dev.sovereign.nodesengine.core.*

/**
 * Sovereign roster: genealogy defects as demons, same registry/director.
 * Editor numbers in the 3100+ block are reserved Sovereign range (M0
 * allocation, ours to define). Roster kept by Glenn, 14 Dec 2026.
 * M3: combat definitions (behavior basics; Warden non-hostile proof).
 */
object SovereignContent {
    fun registerInto(r: EngineRegistries) {
        fun sovereign(
            id: Int, name: String, hp: Int, speed: Int, radius: Int,
            roles: Set<CombatRole>, cost: Int, attack: AttackKind,
            melee: Int = 0, missile: Int = 0, missileSpeed: Int = 0,
            killable: Boolean = true, monster: Boolean = true,
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, hp, speed, radius, roles,
                directorCost = cost, killable = killable, monster = monster,
                painChance = 128, attackKind = attack, meleeDamage = melee,
                missileDamage = missile, missileSpeed = missileSpeed, solid = true,
            )
        )
        sovereign(3101, "Graver", 150, 12, 24, setOf(CombatRole.RUSHER), 50, AttackKind.MELEE, melee = 40)
        sovereign(3102, "Obituary Wailer", 200, 8, 24, setOf(CombatRole.AREA_DENIAL), 70,
            AttackKind.PROJECTILE, missile = 32, missileSpeed = 12)
        sovereign(3103, "Contract Breacher", 400, 12, 24, setOf(CombatRole.SKIRMISHER, CombatRole.TANK), 120,
            AttackKind.PROJECTILE, melee = 40, missile = 48, missileSpeed = 16)
        sovereign(3104, "Twin Shade", 120, 10, 20, setOf(CombatRole.SKIRMISHER), 60,
            AttackKind.PROJECTILE, missile = 24, missileSpeed = 14)
        sovereign(3105, "Chainbreaker", 250, 16, 24, setOf(CombatRole.RUSHER), 80, AttackKind.CHARGE, melee = 48)
        sovereign(3106, "Hollow Archivist", 500, 8, 32, setOf(CombatRole.ARTILLERY, CombatRole.TANK), 150,
            AttackKind.HITSCAN, missile = 15)
        // Sealed living node: consent as game mechanic — never a kill target,
        // never hostile. monster=false + killable=false is the proof shape.
        sovereign(3107, "Warden", 10_000, 0, 32, setOf(CombatRole.GUARDIAN), 0,
            AttackKind.NONE, killable = false, monster = false)
        sovereign(3108, "Trustbound", 1000, 8, 32, setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS), 240,
            AttackKind.PROJECTILE, melee = 64, missile = 64, missileSpeed = 15)
    }

    /** Elite behavior grafts (director promotion, one per elite). */
    val eliteGrafts: List<String> = ELITE_GRAFTS
}
