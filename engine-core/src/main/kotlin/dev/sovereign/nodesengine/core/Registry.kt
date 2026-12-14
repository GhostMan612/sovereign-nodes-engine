package dev.sovereign.nodesengine.core

/** ID24-shaped registries: vanilla content registers through the same API
 *  Sovereign content uses. Definitions are data, never code forks. */

@JvmInline value class ThingId(val editorNumber: Int)
@JvmInline value class StateId(val name: String)
@JvmInline value class WeaponId(val name: String)

enum class CombatRole { FODDER, RUSHER, SKIRMISHER, GUNNER, ARTILLERY, TANK, SUMMONER, AREA_DENIAL, BOSS, GUARDIAN }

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
)

data class WeaponDefinition(val id: WeaponId, val name: String, val slot: Int)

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
