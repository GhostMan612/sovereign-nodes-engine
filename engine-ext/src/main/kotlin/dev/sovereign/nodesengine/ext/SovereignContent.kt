package dev.sovereign.nodesengine.ext

import dev.sovereign.nodesengine.core.*

/**
 * Sovereign roster: genealogy defects as demons, same registry/director.
 * Editor numbers in the 3100+ block are reserved Sovereign range (M0
 * allocation, ours to define). Roster kept by Glenn, 14 Dec 2026.
 * M10: full behaviors as registry data (simulator executes, gated on
 * SOVEREIGN_EXTENDED; VANILLA_STRICT inert).
 */
object SovereignContent {
    fun registerInto(r: EngineRegistries) {
        fun sovereign(
            id: Int, name: String, hp: Int, speed: Int, radius: Int,
            roles: Set<CombatRole>, cost: Int, attack: AttackKind,
            behavior: SovereignBehavior,
            melee: Int = 0, missile: Int = 0, missileSpeed: Int = 0,
            killable: Boolean = true, monster: Boolean = true,
            splitEditor: Int = -1, splitCount: Int = 0,
            anchorRadius: Int = 0, auraRadius: Int = 0, auraDamage: Int = 0,
            recordDrop: Int = -1,
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, hp, speed, radius, roles,
                directorCost = cost, killable = killable, monster = monster,
                painChance = 128, attackKind = attack, meleeDamage = melee,
                missileDamage = missile, missileSpeed = missileSpeed, solid = true,
                sovereignBehavior = behavior,
                splitEditor = splitEditor, splitCount = splitCount,
                anchorRadiusUnits = anchorRadius,
                auraRadiusUnits = auraRadius, auraDamage = auraDamage,
                recordDropEditor = recordDrop,
            )
        )
        // Missing birth: burrowed until approached, then melee rusher.
        sovereign(3101, "Graver", 150, 12, 24, setOf(CombatRole.RUSHER), 50,
            AttackKind.MELEE, SovereignBehavior.GRAVER, melee = 40)
        // Missing death: sonic wail area denial + projectile.
        sovereign(3102, "Obituary Wailer", 200, 8, 24, setOf(CombatRole.AREA_DENIAL), 70,
            AttackKind.PROJECTILE, SovereignBehavior.WAILER,
            missile = 32, missileSpeed = 12, auraRadius = 384, auraDamage = 24)
        // Date contradiction: two timelines, two attack patterns.
        sovereign(3103, "Contract Breacher", 400, 12, 24,
            setOf(CombatRole.SKIRMISHER, CombatRole.TANK), 120,
            AttackKind.PROJECTILE, SovereignBehavior.BREACHER,
            melee = 40, missile = 48, missileSpeed = 16)
        // Duplicate person: splits into two weaker copies on death.
        sovereign(3104, "Twin Shade", 120, 10, 20, setOf(CombatRole.SKIRMISHER), 60,
            AttackKind.PROJECTILE, SovereignBehavior.TWIN_SHADE,
            missile = 24, missileSpeed = 14, splitEditor = 3104, splitCount = 2)
        // Unproven link: straight-line charger, breaks formations.
        sovereign(3105, "Chainbreaker", 250, 16, 24, setOf(CombatRole.RUSHER), 80,
            AttackKind.CHARGE, SovereignBehavior.CHAINBREAKER, melee = 48)
        // Missing source: suppressor guarding record pickups; drops one.
        sovereign(3106, "Hollow Archivist", 500, 8, 32,
            setOf(CombatRole.ARTILLERY, CombatRole.TANK), 150,
            AttackKind.HITSCAN, SovereignBehavior.ARCHIVIST,
            missile = 15, recordDrop = 3109)
        // Sealed living node: consent as game mechanic — never a kill
        // target, never hostile; aura pushes the player around it.
        sovereign(3107, "Warden", 10_000, 0, 32, setOf(CombatRole.GUARDIAN), 0,
            AttackKind.NONE, SovereignBehavior.WARDEN,
            killable = false, monster = false, auraRadius = 128, auraDamage = 0)
        // Still-in-trust parcel: zone controller leashed to its parcel.
        sovereign(3108, "Trustbound", 1000, 8, 32,
            setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS), 240,
            AttackKind.PROJECTILE, SovereignBehavior.TRUSTBOUND,
            melee = 64, missile = 64, missileSpeed = 15, anchorRadius = 256)
        // Record pickup: what the Archivist guards. Taking it is the
        // "source found" beat; health-shaped sustain for now (labeled).
        r.things.register(
            ThingDefinition(
                ThingId(3109), "Record", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.HEALTH, pickupAmount = 25,
            )
        )
    }

    /** Elite behavior grafts (director promotion, one per elite). */
    val eliteGrafts: List<String> = ELITE_GRAFTS
}
