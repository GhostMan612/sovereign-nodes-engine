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

data class LinedefSpecial(val number: Int, val name: String, val id24: Boolean = false)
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
