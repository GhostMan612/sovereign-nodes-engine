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

/** Sovereign roster behavior (M10): genealogy-defect demons. Behavior
 *  lives in the simulator, gated on SOVEREIGN_EXTENDED; NONE = every
 *  vanilla/Boom/MBF21/ID24 definition, inert by construction. */
enum class SovereignBehavior {
    NONE, GRAVER, WAILER, BREACHER, TWIN_SHADE, CHAINBREAKER,
    ARCHIVIST, WARDEN, TRUSTBOUND,
}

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
    /** D5: chase-state frame duration in tics; monster moves
     *  [speed] units per chase frame (documented units/sec =
     *  speed*35/chaseFrameTics). 0 = legacy continuous scaling
     *  (Sovereign/extension content tuned before D5 round 2). */
    val chaseFrameTics: Int = 0,
    /** D5 round 14: idle (spawn/look) frame duration in tics.
     *  Documented idle loop is the first two walking frames
     *  (DoomWiki monster behavior prose); most monsters idle on
     *  10-tic frames, the cacodemon on a single slower frame
     *  (data table: idling 1 frame) taken as 15 tics, labeled
     *  approximation. Look checks run on frame expiry. */
    val idleFrameTics: Int = 10,
    /** D5 round 3: documented pain-state duration in tics
     *  (DoomWiki monster data tables: imp/demon 4, zombie 6,
     *  pain elemental 12, arch-vile/revenant 10, cyberdemon 10...).
     *  Default 6 = labeled approximation for extension content. */
    val painTimeTics: Int = 6,
    /** D5 round 3: attack-state timing as data. Windup = tics from
     *  attack decision to damage/projectile; total = full attack
     *  state. Derived from documented attack frame counts;
     *  per-frame tic values are labeled approximations (source log).
     *  Replaces invented attack-cooldown dice. */
    val meleeWindupTics: Int = 6,
    val meleeTotalTics: Int = 16,
    val missileWindupTics: Int = 10,
    val missileTotalTics: Int = 24,
    /** Documented continuous fire: chaingunner/spiderdemon keep
     *  firing while the target stays in sight, no step-counter
     *  decision between bursts. */
    val continuousFire: Boolean = false,
    /** D5 round 19: thing has a defined active (roaming) sound.
     *  Documented: 3/256 chance per Chase call (Eternity Wiki
     *  DeHackEd/BEX Thing Block, Action sound field); per-monster
     *  active-sound presence from DoomWiki monster data tables.
     *  Only such things roll the playsim draw (assumed form:
     *  byte < 3, no-sound things do not roll). */
    val activeSound: Boolean = false,
    val pickupKind: PickupKind = PickupKind.NONE,
    val pickupAmount: Int = 0,
    val pickupAmmo: AmmoType = AmmoType.NONE,
    /** WeaponId granted when pickupKind == WEAPON. */
    val pickupWeapon: String? = null,
    val pickupKey: KeyColor? = null,
    /** Card vs skull (M8-7 split; vanilla doors accept either). */
    val pickupKeyKind: KeyKind = KeyKind.CARD,
    /** Powerup name when pickupKind == POWERUP. */
    val pickupPowerup: String? = null,
    /** Solid even when not a monster (barrels, decorations). */
    val solid: Boolean = false,
    /** Explodes on death (barrel; Banshee uses EXPLODE attack). */
    val explodesOnDeath: Boolean = false,
    val explosionDamage: Int = 0,
    val explosionRadius: Int = 0,
    // ---- M8 MBF21/DEHEXTRA fields (defaults = inert vanilla shape;
    // behavior gated on mbf21FeaturesActive in the simulator) ----
    /** MBF21 thing bits (see Mbf21ThingBits); 0 = vanilla. */
    val mbf21Bits: Int = 0,
    /** Thing groups (MBF21): 0 = ungrouped. Same infighting group
     *  never infights; same projectile group is immune to each
     *  other's projectiles (negative = harms species); same splash
     *  group takes no radius damage from each other. */
    val infightingGroup: Int = 0,
    val projectileGroup: Int = 0,
    val splashGroup: Int = 0,
    /** MBF friendly monster: fights hostiles, never the player. */
    val friendly: Boolean = false,
    /** Melee reach override in map units; 0 = default radius+48. */
    val meleeRange: Int = 0,
    /** Fast (Nightmare) projectile speed; 0 = use missileSpeed. */
    val fastSpeed: Int = 0,
    /** DeHackEd thing number this definition answers to; -1 = none.
     *  SpawnObject/MonsterProjectile args address things by this. */
    val dehNumber: Int = -1,
    /** Frame-state machine entry points (DeHackEd frame numbers);
     *  -1 = behavior-table AI (vanilla shape). Executed only when
     *  MBF21 features are active and the frame is defined. */
    val initialFrame: Int = -1,
    val firstMovingFrame: Int = -1,
    val injuryFrame: Int = -1,
    val closeAttackFrame: Int = -1,
    val farAttackFrame: Int = -1,
    val deathFrame: Int = -1,
    val explodingFrame: Int = -1,
    val respawnFrame: Int = -1,
    // ---- M9 ID24 fields (defaults = inert vanilla shape; behavior
    // gated on id24FeaturesActive in the simulator) ----
    /** Documented sprite prefix (e.g. GHUL); "" = renderer table. */
    val spritePrefix: String = "",
    /** Missile volley size per attack decision (Mancubus/Cyber 3,
     *  Shocktrooper plasma burst); 1 = single. */
    val burstCount: Int = 1,
    /** Hitscan pellets per attack (shotgun/chaingunner/Mindweaver). */
    val hitscanPellets: Int = 1,
    /** Projectile splash (Tyrant/Cyber rockets, Vassago fireballs). */
    val projectileSplashRadius: Int = 0,
    val projectileSplashDamage: Int = 0,
    /** Homing projectile (Revenant tracer shape). */
    val homingProjectile: Boolean = false,
    /** Projectile ignites target: burn damage tics (Vassago). */
    val projectileBurnTics: Int = 0,
    /** Editor number dropped on death; -1 = none (ID24HACKED
     *  dropped-item thing index, resolved to editor number). */
    val dropThingEditor: Int = -1,
    /** ID24HACKED pickup item type; -1 = none. SBARDEF item
     *  conditions address pickups by this type. */
    val pickupItemType: Int = -1,
    /** ID24HACKED self-damage factor, percent (100 = full). */
    val selfDamageFactorPercent: Int = 100,
    /** ID24HACKED respawn behavior: 0 default, 1 never, 2 always. */
    val respawnBehavior: Int = 0,
    /** ID24 thing bits as data (ID24HACKED); stored, behavior per bit
     *  lands as documented. */
    val id24Bits: Int = 0,
    /** Ambient sound lump for ID24 ambient-sound things; "" = none. */
    val ambientSound: String = "",
    /** Pickup ammo category (ID24HACKED); -1 = pickupAmmo rules. */
    val pickupAmmoCategory: Int = -1,
    // ---- M10 Sovereign fields (defaults = inert; behavior gated on
    // SOVEREIGN_EXTENDED in the simulator) ----
    val sovereignBehavior: SovereignBehavior = SovereignBehavior.NONE,
    /** Twin Shade: editor number spawned on death, count, HP percent. */
    val splitEditor: Int = -1,
    val splitCount: Int = 0,
    val splitHealthPercent: Int = 50,
    /** Trustbound: leash radius around spawn (parcel sector), units. */
    val anchorRadiusUnits: Int = 0,
    /** Wailer/Warden aura radius + max aura damage (Warden: 0). */
    val auraRadiusUnits: Int = 0,
    val auraDamage: Int = 0,
    /** Archivist: editor number dropped on death (record pickup). */
    val recordDropEditor: Int = -1,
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
    // ---- M8 MBF21 weapon fields (gated like thing fields) ----
    /** MBF21 weapon bits (see Mbf21WeaponBits); 0 = vanilla. */
    val mbf21Bits: Int = 0,
    /** DeHackEd weapon index 0..8; -1 = not DEH-addressable. */
    val dehIndex: Int = -1,
    /** Weapon frame chain entry points; -1 = table-driven fire. */
    val bobbingFrame: Int = -1,
    val selectFrame: Int = -1,
    val deselectFrame: Int = -1,
    val shootingFrame: Int = -1,
    val flashFrame: Int = -1,
    // ---- M9 ID24 weapon fields (flamethrower / Calamity Blade) ----
    /** Projectile ignites target for this many burn tics. */
    val burnTics: Int = 0,
    /** Projectile lifetime cap in tics; 0 = until impact. The
     *  flamethrower stream is short-ranged by lifetime. */
    val projectileLifeTics: Int = 0,
    /** Melee arc: hits every killable thing in front within range
     *  (Calamity Blade sweep), not only the nearest. */
    val meleeArc: Boolean = false,
    /** Energy-wave projectile speed fired with the melee swing;
     *  0 = none (Calamity Blade). */
    val waveProjectileSpeed: Int = 0,
    val waveDamageMax: Int = 0,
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
    // M9 ID24 kinds (2048-2098 reserved range; profile+compat gated).
    FLOOR_CEIL_TRANSFORM, MUSIC_CHANGE, EXIT_RESET, SECTOR_TINT,
    SCROLL_BOTH_SIDES,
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
    /** MBF21-only special (scrollers 1024-1026): inert below MBF21. */
    val mbf21: Boolean = false,
)

enum class KeyColor { BLUE, YELLOW, RED }

/** Keycard vs skull key (M8-7). Vanilla locked doors accept either
 *  kind of the color; Boom generalized locks distinguish them unless
 *  the skull-equals-card bit is set. */
enum class KeyKind { CARD, SKULL }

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
) {
    companion object {
        /** [amount] of a DOOR that shuts first, waits [waitTics] and
         *  opens again (specials 16 and 76). */
        const val CLOSE_WAIT_OPEN = -9997
    }
}
data class SectorSpecial(val number: Int, val name: String)

/** Boom generalized sector special decode (documented bitfields):
 *  bits 0-4 lighting code, bits 5-6 damage (5/10/20), bit 7 secret,
 *  bit 8 friction enable, bit 9 pusher/puller enable. MBF21 adds
 *  bit 12 alternate (instant-death) damage mode — bits 5-6 then mean
 *  00 kill unless radsuit/invuln, 01 kill regardless, 10 kill+exit
 *  normal, 11 kill+exit secret — and bit 13 instant grounded-monster
 *  death. Values below 32 are the vanilla sector types and decode to
 *  lighting-only here; callers keep vanilla handling for those. The
 *  MBF21 bits are decoded always but only acted on at MBF21 compat. */
data class BoomSectorSpecial(
    val lighting: Int, val damagePercent: Int, val secret: Boolean,
    val friction: Boolean, val pusher: Boolean,
    val alternateDamage: Boolean = false,
    val killGroundedMonsters: Boolean = false,
) {
    /** Alternate-damage sub-mode 0..3 (bits 5-6), valid when
     *  [alternateDamage] is set. */
    val alternateMode: Int get() = when (damagePercent) {
        5 -> 1; 10 -> 2; 20 -> 3; else -> 0
    }
    companion object {
        fun decode(special: Int): BoomSectorSpecial = BoomSectorSpecial(
            lighting = special and 0x1F,
            damagePercent = when ((special shr 5) and 0x3) {
                1 -> 5; 2 -> 10; 3 -> 20; else -> 0
            },
            secret = special and 0x80 != 0,
            friction = special and 0x100 != 0,
            pusher = special and 0x200 != 0,
            alternateDamage = special and 4096 != 0,
            killGroundedMonsters = special and 8192 != 0,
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
    // ---- M8 frame machine data (built by DEH application; executed
    // only when MBF21 features are active) ----
    /** Frame number -> executable frame definition. */
    val frameDefs = LinkedHashMap<Int, FrameDef>()
    /** DeHackEd thing number -> Args1..8 defaults from its block. */
    val thingArgs = LinkedHashMap<Int, IntArray>()
    /** DeHackEd weapon index -> Args1..8 defaults from its block. */
    val weaponArgs = LinkedHashMap<Int, IntArray>()
    // ---- M9 ID24HACKED data (applied only at ID24 compat) ----
    /** USER_ mnemonic -> block index (ID24HACKED full-range indices). */
    val userMnemonics = LinkedHashMap<String, Int>()
    /** Editor numbers whose ID # fell in a modify-only / impl-defined
     *  ID24 range and were refused creation (counted, never fatal). */
    var id24RangeViolations: Int = 0
}

class EngineRegistries {
    val things = Registry<ThingDefinition, ThingId> { it.id }
    val weapons = Registry<WeaponDefinition, WeaponId> { it.id }
    val linedefSpecials = Registry<LinedefSpecial, Int> { it.number }
    val sectorSpecials = Registry<SectorSpecial, Int> { it.number }
    /** Frame codepointers by mnemonic (M8). MBF21 defaults register
     *  here; Sovereign content adds its own through the same API —
     *  the frame machine dispatches through this registry, never a
     *  hardcoded switch. */
    val actions = Registry<ActionDefinition, String> { it.name }
    val dehacked = DehackedData()
    /** ID24 JSON/UMAPINFO lump data (M9); null fields = lump absent.
     *  Populated by [Id24Lumps.loadInto]; consumed only when ID24
     *  features are active. */
    val id24 = Id24Data()
    /** Boom ANIMATED/SWITCHES lump data (Round7 lane06); empty =
     *  lumps absent. Populated by [BoomLumps.loadInto]; consumed
     *  only when Boom features are active. */
    val boomLumps = BoomLumpData()

    init {
        Mbf21Actions.registerInto(actions)
    }
}
