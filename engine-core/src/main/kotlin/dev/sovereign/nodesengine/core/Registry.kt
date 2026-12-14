package dev.sovereign.nodesengine.core

/** ID24-shaped registries: vanilla content registers through the same API
 *  Sovereign content uses. Definitions are data, never code forks. */

@JvmInline value class ThingId(val editorNumber: Int)
@JvmInline value class StateId(val name: String)
@JvmInline value class WeaponId(val name: String)

enum class CombatRole { FODDER, RUSHER, SKIRMISHER, GUNNER, ARTILLERY, TANK, SUMMONER, AREA_DENIAL, BOSS, GUARDIAN }

/** How a monster definition attacks (M3). Behavior lives in the
 *  simulator; the kind + numbers are registry data. */
enum class AttackKind {
    NONE, MELEE, HITSCAN, PROJECTILE, CHARGE, ARCHVILE, PAIN_SPAWN,
    ICON_SPAWN, EXPLODE,
}

enum class AmmoType { NONE, BULLETS, SHELLS, ROCKETS, CELLS, FUEL }

enum class PickupKind { NONE, HEALTH, ARMOR, AMMO, WEAPON, KEY, POWERUP, BACKPACK }

data class ThingDefinition(
    val id: ThingId,
    val name: String,
    val hitPoints: Int,
    val speed: Int,
    val radius: Int,
    val roles: Set<CombatRole>,
    /** Director budget cost; 0 = never director-spawned. */
    val directorCost: Int = 0,
    /** First chapter index where the director may field this thing. */
    val directorFromChapter: Int = 0,
    /** False for sealed-living guardians (Warden): routed around, not killed. */
    val killable: Boolean = true,
    // ---- M3 combat fields (documented stats; see source log) ----
    val height: Int = 56,
    val monster: Boolean = false,
    val flying: Boolean = false,
    /** Pain chance 0..255 (documented byte scale). */
    val painChance: Int = 0,
    val attackKind: AttackKind = AttackKind.NONE,
    /** Max melee damage; rolled 1..max in documented dice bands. */
    val meleeDamage: Int = 0,
    /** Max missile/hitscan damage per hit. */
    val missileDamage: Int = 0,
    /** Missile speed, map units per tic (0 = hitscan/melee only). */
    val missileSpeed: Int = 0,
    /** Tics between attack decisions; reaction delay after waking. */
    val reactionTics: Int = 8,
    val pickupKind: PickupKind = PickupKind.NONE,
    val pickupAmount: Int = 0,
    val pickupAmmo: AmmoType = AmmoType.NONE,
    /** WeaponId granted when pickupKind == WEAPON. */
    val pickupWeapon: String? = null,
    val pickupKey: KeyColor? = null,
    /** Powerup name when pickupKind == POWERUP. */
    val pickupPowerup: String? = null,
    /** Solid even when not a monster (barrels, decorations). */
    val solid: Boolean = false,
    /** Explodes on death (barrel; Banshee uses EXPLODE attack). */
    val explodesOnDeath: Boolean = false,
    val explosionDamage: Int = 0,
    val explosionRadius: Int = 0,
)

data class WeaponDefinition(
    val id: WeaponId, val name: String, val slot: Int,
    val ammoType: AmmoType = AmmoType.NONE,
    val ammoPerShot: Int = 0,
    val pellets: Int = 1,
    /** Max damage per pellet/hit; rolled in documented bands. */
    val damageMax: Int = 0,
    /** Horizontal spread, hundredths of a degree (total cone). */
    val spreadX100: Int = 0,
    val refireTics: Int = 10,
    /** >0 = projectile weapon, units/tic. 0 = hitscan or melee. */
    val projectileSpeed: Int = 0,
    val splashRadius: Int = 0,
    val splashDamage: Int = 0,
    /** >0 = melee weapon reach in map units. */
    val meleeRange: Int = 0,
    /** BFG tracer count (0 = not a BFG). */
    val tracers: Int = 0,
)

/** How a linedef special is triggered (documented W/S/D/G prefixes). */
enum class SpecialTrigger { USE, WALK, SHOOT, PUSH }

/** What a linedef special does; behavior lives in the simulator, the
 *  number->behavior mapping is registry data (vanilla or Sovereign). */
enum class SpecialKind {
    DOOR, LIFT, FLOOR_MOVE, CEILING_MOVE, STAIRS, CRUSHER, TELEPORT,
    EXIT_NORMAL, EXIT_SECRET, LIGHT_SET, SCROLL, NONE,
}

enum class KeyColor { BLUE, YELLOW, RED }

/** Target-height rule for floor/ceiling movers (documented descriptions). */
enum class MoveTarget {
    LOWEST_NEIGHBOR_FLOOR, HIGHEST_NEIGHBOR_FLOOR, NEXT_HIGHER_FLOOR,
    LOWEST_NEIGHBOR_CEILING, HIGHEST_NEIGHBOR_CEILING,
    FLOOR_PLUS, CEILING_MINUS, ABOVE_HIGHEST_FLOOR, BELOW_LOWEST_CEILING,
    SHORTEST_LOWER_TEXTURE,
}

data class LinedefSpecial(
    val number: Int,
    val name: String,
    val id24: Boolean = false,
    val trigger: SpecialTrigger = SpecialTrigger.USE,
    val kind: SpecialKind = SpecialKind.NONE,
    val repeatable: Boolean = true,
    val key: KeyColor? = null,
    /** Mover speed, map units per tic (fixed-point raw). */
    val speedRaw: Int = 2 shl 16,
    /** Wait at destination before returning; -1 = stay. */
    val waitTics: Int = -1,
    val target: MoveTarget = MoveTarget.LOWEST_NEIGHBOR_FLOOR,
    /** Height delta for FLOOR_PLUS / CEILING_MINUS / offsets, map units. */
    val amount: Int = 0,
    /** True: target sectors are those with the line's tag; false: the
     *  sector behind the line (manual doors). */
    val tagged: Boolean = true,
    val monstersOnly: Boolean = false,
)
data class SectorSpecial(val number: Int, val name: String)

class Registry<T, K>(private val key: (T) -> K) {
    private val entries = LinkedHashMap<K, T>()
    fun register(definition: T) {
        val k = key(definition)
        require(k !in entries) { "duplicate registration: $k" }
        entries[k] = definition
    }
    operator fun get(k: K): T? = entries[k]
    fun all(): List<T> = entries.values.toList()
    val size: Int get() = entries.size
}

class EngineRegistries {
    val things = Registry<ThingDefinition, ThingId> { it.id }
    val weapons = Registry<WeaponDefinition, WeaponId> { it.id }
    val linedefSpecials = Registry<LinedefSpecial, Int> { it.number }
    val sectorSpecials = Registry<SectorSpecial, Int> { it.number }
}
