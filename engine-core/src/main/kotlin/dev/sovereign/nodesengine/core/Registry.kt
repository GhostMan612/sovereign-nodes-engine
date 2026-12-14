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
    // M7 Boom kinds (profile+compat gated in the simulator).
    ELEVATOR, DONUT, TEXTURE_CHANGE, TOGGLE_FLOOR, LIFT_STOP,
    TELEPORT_SILENT, TELEPORT_LINE, STATIC_TRANSFER, STATIC_SCROLL,
    STATIC_PUSHER, SKY_TRANSFER, TRANSLUCENT,
}

/** Boom generalized/extended parameters as registry data (M7).
 *  Decoded from documented bitfields / extended type table; behavior
 *  lives in the simulator. All defaults = inert vanilla shape. */
data class BoomParams(
    /** Generalized/extended type came from Boom (or MBF sky) range. */
    val boom: Boolean = true,
    /** Monsters may activate (generalized monster bit / extended). */
    val monsterActivate: Boolean = false,
    /** Mover crushes occupants (generalized crush bit). */
    val crush: Boolean = false,
    /** Silent crusher / silent teleport (no fog/sound event shape). */
    val silent: Boolean = false,
    /** Texture/type change mode: 0 none, 1 zero type, 2 texture only,
     *  3 texture+type (documented generalized change field). */
    val changeMode: Int = 0,
    /** Model sector: false = trigger front sector, true = numeric. */
    val numericModel: Boolean = false,
    /** Door kind: 0 open-delay-close, 1 open stay, 2 close-delay-open,
     *  3 close stay (documented generalized door kind). */
    val doorKind: Int = 0,
    /** Locked-door lock: 0 any, 1 red card, 2 blue card, 3 yellow card,
     *  4 red skull, 5 blue skull, 6 yellow skull, 7 all keys. */
    val lockKind: Int = -1,
    /** Skull keys count as cards (generalized sk=ck bit). */
    val skullEqualsCard: Boolean = true,
    /** Motion opposite the normal direction is instant (generalized
     *  floor/ceiling direction rule; direction encoded in target). */
    val instantIfOpposite: Boolean = false,
    /** Normal direction is up (generalized direct bit). */
    val directionUp: Boolean = false,
    /** Stairs ignore texture change when building. */
    val ignoreTexture: Boolean = false,
    /** Static transfer/scroll/pusher sub-kind name (see BoomContent). */
    val staticKind: String = "",
    /** Teleport preserves angle/momentum (silent/line teleports). */
    val preserve: Boolean = false,
    /** Line teleport reversed orientation. */
    val reversed: Boolean = false,
    /** Elevator target: 0 higher, 1 lower, 2 current floor. */
    val elevatorTarget: Int = 0,
)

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
    /** M7 Boom parameters; null = vanilla special. */
    val boom: BoomParams? = null,
)
data class SectorSpecial(val number: Int, val name: String)

/** Boom generalized sector special decode (documented bitfields):
 *  bits 0-4 lighting code, bits 5-6 damage (5/10/20), bit 7 secret,
 *  bit 8 friction enable, bit 9 pusher/puller enable. Values below 32
 *  are the vanilla sector types and decode to lighting-only here;
 *  callers keep vanilla handling for those. */
data class BoomSectorSpecial(
    val lighting: Int, val damagePercent: Int, val secret: Boolean,
    val friction: Boolean, val pusher: Boolean,
) {
    companion object {
        fun decode(special: Int): BoomSectorSpecial = BoomSectorSpecial(
            lighting = special and 0x1F,
            damagePercent = when ((special shr 5) and 0x3) {
                1 -> 5; 2 -> 10; 3 -> 20; else -> 0
            },
            secret = special and 0x80 != 0,
            friction = special and 0x100 != 0,
            pusher = special and 0x200 != 0,
        )
        fun isGeneralized(special: Int): Boolean = special >= 32
    }
}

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
    /** Replace an existing definition in place (DEHACKED application,
     *  M7). Returns false when the key was not registered. */
    fun replace(definition: T): Boolean {
        val k = key(definition)
        if (k !in entries) return false
        entries[k] = definition
        return true
    }
    fun remove(k: K): Boolean = entries.remove(k) != null
}

/** DEHACKED/BEX patch data applied into registries (M7). Thing/weapon
 *  numeric edits land directly on definitions via [Registry.replace];
 *  the rest is stored here as data for HUD/audio/intermission layers.
 *  Frame/sound/sprite tables are overrides keyed by documented
 *  DeHackEd numbers; full frame-state machine is M8 territory. */
class DehackedData {
    val strings = LinkedHashMap<String, String>()
    /** Par seconds by map name (E1M1 / MAP01 shape). */
    val pars = LinkedHashMap<String, Int>()
    val misc = LinkedHashMap<String, Int>()
    val cheats = LinkedHashMap<String, String>()
    /** Frame number -> field map (sprite, subnumber, duration, next...). */
    val frames = LinkedHashMap<Int, MutableMap<String, Int>>()
    /** Frame number -> codepointer mnemonic ([CODEPTR] / Pointer). */
    val codePointers = LinkedHashMap<Int, String>()
    val sounds = LinkedHashMap<Int, MutableMap<String, Int>>()
    val sprites = LinkedHashMap<Int, String>()
    val soundNames = LinkedHashMap<Int, String>()
    val musicNames = LinkedHashMap<Int, String>()
    /** Ammo index (0 bullets,1 shells,2 cells,3 rockets) -> max/per. */
    val ammoMax = LinkedHashMap<Int, Int>()
    val ammoPer = LinkedHashMap<Int, Int>()
    var appliedPatches: Int = 0
}

class EngineRegistries {
    val things = Registry<ThingDefinition, ThingId> { it.id }
    val weapons = Registry<WeaponDefinition, WeaponId> { it.id }
    val linedefSpecials = Registry<LinedefSpecial, Int> { it.number }
    val sectorSpecials = Registry<SectorSpecial, Int> { it.number }
    val dehacked = DehackedData()
}
