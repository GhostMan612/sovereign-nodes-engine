package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.*

/**
 * Vanilla + ID24 thing/weapon definitions as data, registered through the
 * same API Sovereign content uses. Stats are documented gameplay values
 * (DoomWiki monster/weapon tables); see docs/clean-room/SOURCE-LOG.md.
 * M0 seeds a representative subset; full tables land with playsim (M3),
 * script-generated and verified, never hand-typed wholesale.
 */
object VanillaContent {
    fun registerInto(r: EngineRegistries) {
        // Doom I roster (documented editor numbers / hit points)
        r.things.register(ThingDefinition(ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER, CombatRole.GUNNER), directorCost = 10))
        r.things.register(ThingDefinition(ThingId(9), "Shotgun Guy", 30, 8, 20, setOf(CombatRole.FODDER, CombatRole.GUNNER), directorCost = 15))
        r.things.register(ThingDefinition(ThingId(3001), "Imp", 60, 8, 20, setOf(CombatRole.SKIRMISHER), directorCost = 25))
        r.things.register(ThingDefinition(ThingId(3002), "Demon", 150, 10, 30, setOf(CombatRole.RUSHER), directorCost = 40))
        r.things.register(ThingDefinition(ThingId(3006), "Lost Soul", 100, 8, 16, setOf(CombatRole.RUSHER), directorCost = 30))
        r.things.register(ThingDefinition(ThingId(3005), "Cacodemon", 400, 8, 31, setOf(CombatRole.SKIRMISHER, CombatRole.TANK), directorCost = 90))
        r.things.register(ThingDefinition(ThingId(3003), "Baron of Hell", 1000, 8, 24, setOf(CombatRole.TANK, CombatRole.BOSS), directorCost = 200))
        // Doom II additions (director from Doom II chapter, index 6)
        r.things.register(ThingDefinition(ThingId(65), "Chaingunner", 70, 8, 20, setOf(CombatRole.GUNNER), directorCost = 45, directorFromChapter = 6))
        r.things.register(ThingDefinition(ThingId(64), "Arch-vile", 700, 15, 20, setOf(CombatRole.SUMMONER, CombatRole.TANK), directorCost = 220, directorFromChapter = 6))
        r.things.register(ThingDefinition(ThingId(66), "Revenant", 300, 10, 20, setOf(CombatRole.SKIRMISHER), directorCost = 80, directorFromChapter = 6))
        // ID24 / Legacy of Rust roster (documented editor numbers 3007-3014;
        // canonical in Rust chapter index 10, Hell Escalates pools earlier)
        r.things.register(ThingDefinition(ThingId(3007), "Ghoul", 50, 10, 16, setOf(CombatRole.SKIRMISHER), directorCost = 35, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3008), "Banshee", 100, 10, 20, setOf(CombatRole.AREA_DENIAL, CombatRole.RUSHER), directorCost = 40, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3009), "Mindweaver", 500, 8, 40, setOf(CombatRole.ARTILLERY, CombatRole.TANK), directorCost = 150, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3010), "Shocktrooper", 100, 8, 20, setOf(CombatRole.GUNNER), directorCost = 55, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3011), "Vassago", 1000, 8, 32, setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS), directorCost = 240, directorFromChapter = 10))
        r.things.register(ThingDefinition(ThingId(3012), "Tyrant", 1000, 8, 32, setOf(CombatRole.TANK, CombatRole.BOSS), directorCost = 240, directorFromChapter = 10))

        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3))
        r.weapons.register(WeaponDefinition(WeaponId("super-shotgun"), "Super Shotgun", 3))
        r.weapons.register(WeaponDefinition(WeaponId("chaingun"), "Chaingun", 4))
        r.weapons.register(WeaponDefinition(WeaponId("rocket-launcher"), "Rocket Launcher", 5))
        r.weapons.register(WeaponDefinition(WeaponId("plasma-gun"), "Plasma Gun", 6))
        r.weapons.register(WeaponDefinition(WeaponId("bfg9000"), "BFG9000", 7))
        r.weapons.register(WeaponDefinition(WeaponId("chainsaw"), "Chainsaw", 1))
        // Legacy of Rust weapons; NG+ carry-back decided 14 Dec 2026.
        r.weapons.register(WeaponDefinition(WeaponId("flamethrower"), "Flamethrower", 6))
        r.weapons.register(WeaponDefinition(WeaponId("calamity-blade"), "Calamity Blade", 1))
    }
}
