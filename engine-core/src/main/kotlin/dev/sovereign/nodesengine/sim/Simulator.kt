package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.DirectorDecision
import dev.sovereign.nodesengine.core.DirectorMath
import dev.sovereign.nodesengine.core.DirectorTrigger
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.PickupKind
import dev.sovereign.nodesengine.core.PrototypeDirector
import dev.sovereign.nodesengine.core.SpawnAnchor
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.MoveTarget
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.math.Angles
import dev.sovereign.nodesengine.math.Fixed
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Thing
import java.security.MessageDigest

/**
 * Deterministic playsim (M2 walkable + M3 combat): 35 tics/sec,
 * fixed-point player physics, BLOCKMAP collision, registry-driven line
 * specials, sector animation, thing simulation/AI, weapons, pickups,
 * projectiles/hitscan, and the profile-gated director prototype.
 * Combat stats are documented values in registry data; AI cadence,
 * damage dice bands, and reaction timing are labeled approximations.
 *
 * Clean-room: behavior constants are documented gameplay values where
 * documentation gives them (player radius 16 / height 56 / view 41 /
 * step 24, walk-run ticcmd ranges, door wait, linedef/sector special
 * meanings — DoomWiki + Unofficial Doom Specs prose/tables). Friction
 * and thrust are tuned to the documented terminal speeds (~8.3 walk,
 * ~16.7 run units/tic) and labeled approximations; exact demo-sync
 * constants are Glenn's D5 decision, testable via TicStream replay.
 * No Doom source was consulted. Source log: docs/clean-room/SOURCE-LOG.md.
 *
 * No floats in playsim state. Head bob is cosmetic and excluded from
 * the state hash.
 */
class Simulator(
    val map: MapData,
    private val registries: EngineRegistries,
    val seed: Int = 1,
    val skill: Int = 4,
    val profile: EngineProfile = EngineProfile.VANILLA_STRICT,
    val settings: CampaignSettings = CampaignSettings(),
    val chapterIndex: Int = 0,
) {
    companion object {
        const val TICS_PER_SECOND = 35
        const val PLAYER_RADIUS = 16
        const val PLAYER_HEIGHT = 56
        const val VIEW_HEIGHT = 41
        const val STEP_HEIGHT = 24
        const val USE_RANGE = 64
        private const val FRICTION_RAW = 59392 // 0.90625, tuned (see header)
        private const val THRUST_PER_UNIT_RAW = 2294 // ~0.035 u/tic^2 per ticcmd unit
        private const val GRAVITY_RAW = 1 shl 16 // 1 unit/tic^2, documented approx
        private const val MAX_MOM_RAW = 30 shl 16
    }

    sealed interface Event {
        data class SpecialActivated(val line: Int, val special: Int) : Event
        data class LockedDoor(val key: KeyColor) : Event
        data object Teleported : Event
        data class LevelComplete(val secret: Boolean) : Event
        data class MonsterWoke(val thingId: Int, val type: Int) : Event
        data class MonsterKilled(val thingId: Int, val type: Int) : Event
        data class PickupTaken(val type: Int, val name: String) : Event
        data class WeaponFired(val weapon: String) : Event
        data object PlayerDied : Event
        data object PlayerRespawned : Event
        data class DirectorWave(val trigger: DirectorTrigger, val spawned: Int) : Event
        data class SecretFound(val sector: Int) : Event
        // M6 cosmetic sound events (never read by playsim; not in
        // state hash): door/platform movement, pain, active sounds.
        data class DoorMoving(val sector: Int, val opening: Boolean, val blaze: Boolean) : Event
        data class PlatformMoving(val sector: Int) : Event
        data class MonsterPain(val thingId: Int, val type: Int) : Event
        data class MonsterActive(val thingId: Int, val type: Int) : Event
        data object PlayerPain : Event
    }

    enum class ThingPhase { IDLE, CHASE, PAIN, DEAD, REMOVED, PROJECTILE }

    class SectorState(
        var floorRaw: Int, var ceilRaw: Int,
        var floorFlat: String, var ceilFlat: String,
        var light: Int, val baseLight: Int,
        val special: Int, val tag: Int,
    )

    class SideState(
        var xOffset: Int, var yOffset: Int,
        var upper: String, var lower: String, var middle: String,
        val sector: Int,
    )

    class ThingState(
        val id: Int,
        var xRaw: Int, var yRaw: Int, var angleDegrees: Int,
        val type: Int, val flags: Int, val radius: Int, var solid: Boolean,
        val definition: ThingDefinition? = null,
    ) {
        var zRaw: Int = 0
        var momXRaw: Int = 0; var momYRaw: Int = 0; var momZRaw: Int = 0
        var health: Int = definition?.hitPoints ?: 1
        var phase: ThingPhase = ThingPhase.IDLE
        /** -2 = player, -1 = none, >=0 = thing id. */
        var targetId: Int = -1
        var lastKnownXRaw: Int = 0; var lastKnownYRaw: Int = 0
        var reactionTics: Int = 0
        var attackCooldown: Int = 0
        var painTics: Int = 0
        var stateTics: Int = 0
        var eliteGraft: String? = null
        var splitDone: Boolean = false
        // Projectile payload (phase == PROJECTILE).
        var projDamage: Int = 0
        var projSplashRadius: Int = 0
        var projSplashDamage: Int = 0
        var projOwnerId: Int = -1
        var projHoming: Boolean = false
        var projBfgTracers: Int = 0
        var projLifeTics: Int = 0
        val alive: Boolean get() = phase != ThingPhase.DEAD && phase != ThingPhase.REMOVED
        val isMonster: Boolean get() = definition?.monster == true
    }

    private class Mover(
        val sector: Int, val ceiling: Boolean,
        var targetRaw: Int, val speedRaw: Int,
        var waitTics: Int, var returnRaw: Int?,
        val repeat: Boolean = false,
        var waiting: Int = 0,
        val isDoor: Boolean = false,
    )

    val sectors: List<SectorState> = map.sectors.map {
        SectorState(
            it.floorHeight shl 16, it.ceilingHeight shl 16,
            it.floorFlat, it.ceilingFlat, it.lightLevel, it.lightLevel,
            it.special, it.tag,
        )
    }
    val sides: List<SideState> = map.sidedefs.map {
        SideState(it.xOffset, it.yOffset, it.upperTexture, it.lowerTexture, it.middleTexture, it.sector)
    }
    private val lineSpecials = IntArray(map.linedefs.size) { map.linedefs[it].special }

    val things: MutableList<ThingState> = mutableListOf()
    private var nextThingId: Int = 0
    /** Original monster spawn anchors for the director (M3-7). */
    private val directorAnchors = mutableListOf<SpawnAnchor>()
    private var placedMonsterCosts: List<Int> = emptyList()

    init {
        for (thing in map.things) {
            if (thing.type in setOf(1, 2, 3, 4, 11)) continue
            if (thing.flags and 0x10 != 0) continue // not in single player
            val skillBit = when (skill) { 1, 2 -> 0x01; 3 -> 0x02; else -> 0x04 }
            if (!(thing.flags and skillBit != 0 || thing.flags and 0x07 == 0)) continue
            val def = registries.things[ThingId(thing.type)]
            val radius = def?.radius ?: solidRadius(thing.type)
            val state = ThingState(
                nextThingId++, thing.x shl 16, thing.y shl 16, thing.angle,
                thing.type, thing.flags, radius,
                solid = def?.solid == true || def?.monster == true || (def == null && radius > 0),
                definition = def,
            )
            val sector = sectorIndexAt(state.xRaw, state.yRaw)
            state.zRaw = if (sector >= 0) sectors[sector].floorRaw else 0
            if (def?.flying == true) state.zRaw += 24 shl 16
            things += state
            if (def?.monster == true) {
                directorAnchors += SpawnAnchor(map.name, thing.x, thing.y)
            }
        }
        placedMonsterCosts = things.mapNotNull {
            it.definition?.takeIf { d -> d.monster }?.directorCost
        }
    }

    var tic: Int = 0
        private set
    val rngPlaysim = DeterministicRng(seed)
    val rngCosmetic = DeterministicRng(seed xor 0x5DEECE66)
    val events = mutableListOf<Event>()
    val keysHeld = mutableSetOf<KeyColor>()
    // ---- M3 player combat state ----
    var health: Int = 100; private set
    var armor: Int = 0; private set
    var armorType: Int = 0; private set // 0 none, 1 green (1/3), 2 blue (1/2)
    var backpack: Boolean = false; private set
    val ammo: MutableMap<AmmoType, Int> = mutableMapOf(
        AmmoType.BULLETS to 50, AmmoType.SHELLS to 0, AmmoType.ROCKETS to 0,
        AmmoType.CELLS to 0, AmmoType.FUEL to 0,
    )
    val ownedWeapons: MutableSet<String> = mutableSetOf("fist", "pistol")
    var currentWeapon: String = "pistol"; private set
    var weaponCooldown: Int = 0; private set
    var weaponRaiseTics: Int = 0; private set
    var muzzleFlashTics: Int = 0; private set
    var playerDead: Boolean = false; private set
    private var deadTics: Int = 0
    val powerupTics: MutableMap<String, Int> = mutableMapOf()
    var killCount: Int = 0; private set
    var itemCount: Int = 0; private set
    var secretCount: Int = 0; private set
    val totalMonsters: Int get() = things.count { it.isMonster && it.eliteGraft == null && it.id < initialThingCount }
    val totalItems: Int get() = initialItemCount
    val totalSecrets: Int get() = sectors.count { it.special == 9 }
    private var initialThingCount: Int = 0
    private var initialItemCount: Int = 0
    val directorDecisions = mutableListOf<DirectorDecision>()
    private val directorTriggersFired = mutableSetOf<String>()
    private var lastPlayerSector: Int = -1
    private val secretsFound = mutableSetOf<Int>()
    private var noiseSector: Int = -1
    private var noiseTic: Int = -1000
    var levelComplete: Boolean = false
        private set
    var secretExit: Boolean = false
        private set
    // ---- M4 HUD/automap state (cosmetic; excluded from state hash) ----
    var damageFlashTics: Int = 0; private set
    var pickupFlashTics: Int = 0; private set
    var hudMessage: String = ""; private set
    var hudMessageTics: Int = 0; private set
    /** Sectors the player has occupied; automap explored-lines source. */
    val exploredSectors = mutableSetOf<Int>()
    var automapRevealAll: Boolean = false // debug/console cheat only (M4-3)

    // Player state, 16.16 fixed-point raw.
    var xRaw: Int; var yRaw: Int; var zRaw: Int
    var momXRaw: Int = 0; var momYRaw: Int = 0; var momZRaw: Int = 0
    var angle: Int // binary angle, 0 = east, CCW
    var onGround: Boolean = true
        private set
    private var bobPhaseRaw: Int = 0
    private var prevUse: Boolean = false
    private val movers = mutableListOf<Mover>()
    private val scrollLines: List<Int> = map.linedefs.indices.filter {
        registries.linedefSpecials[map.linedefs[it].special]?.kind == SpecialKind.SCROLL
    }

    init {
        val start = map.things.firstOrNull { it.type == 1 }
            ?: Thing(0, 0, 0, 1, 7)
        xRaw = start.x shl 16; yRaw = start.y shl 16
        angle = Angles.fromDegrees(start.angle.toDouble())
        val sector = sectorIndexAt(xRaw, yRaw)
        zRaw = if (sector >= 0) sectors[sector].floorRaw else 0
        initialThingCount = things.size
        initialItemCount = things.count { it.definition?.pickupKind?.let { k -> k != PickupKind.NONE } == true }
        lastPlayerSector = sector
    }

    val xUnits: Double get() = xRaw / 65536.0
    val yUnits: Double get() = yRaw / 65536.0
    val zUnits: Double get() = zRaw / 65536.0
    val angleDegrees: Double get() = Angles.toDegrees(angle)
    val playerSector: Int get() = sectorIndexAt(xRaw, yRaw)

    /** Documented damaging-floor percentages; damage itself is M3. */
    val playerSectorDamagePercent: Int
        get() = when (sectors.getOrNull(playerSector)?.special) {
            5 -> 10; 7 -> 5; 4, 11, 16 -> 20; else -> 0
        }

    fun viewZRaw(): Int {
        val speedRaw = isqrt(
            (momXRaw.toLong() * momXRaw + momYRaw.toLong() * momYRaw) shr 16
        ).toInt() // ~speed in raw units
        val bobAmount = minOf(speedRaw / 2, 8 shl 16)
        val bob = if (onGround) (Angles.sin(bobPhaseRaw).raw.toLong() * bobAmount shr 16).toInt() else 0
        return zRaw + (VIEW_HEIGHT shl 16) + bob
    }

    fun camera(): Camera = Camera(xUnits, yUnits, angleDegrees, viewZRaw() / 65536.0)

    fun tick(rawCmd: TicCmd) {
        if (levelComplete) return
        val cmd = rawCmd.clamped()
        tic++
        if (playerDead) {
            deadTics++
            updateThings()
            updateMovers()
            if (deadTics >= 70) respawnPlayer()
            return
        }
        // Turn: hundredths of a degree -> binary angle.
        angle += (cmd.turn.toLong() * 119305L).toInt() // 2^32 / 36000 hundredths

        // Thrust along facing/right, fixed-point trig.
        val cos = Angles.cos(angle).raw.toLong()
        val sin = Angles.sin(angle).raw.toLong()
        val thrustScale = if (onGround) 1L else 8L // limited air control, approx
        val fwdThrust = cmd.forward.toLong() * THRUST_PER_UNIT_RAW / thrustScale
        val sideThrust = cmd.side.toLong() * THRUST_PER_UNIT_RAW / thrustScale
        // right vector = (sin, -cos)
        momXRaw += ((fwdThrust * cos + sideThrust * sin) shr 16).toInt()
        momYRaw += ((fwdThrust * sin - sideThrust * cos) shr 16).toInt()
        if (onGround) {
            momXRaw = (momXRaw.toLong() * FRICTION_RAW shr 16).toInt()
            momYRaw = (momYRaw.toLong() * FRICTION_RAW shr 16).toInt()
        }
        momXRaw = momXRaw.coerceIn(-MAX_MOM_RAW, MAX_MOM_RAW)
        momYRaw = momYRaw.coerceIn(-MAX_MOM_RAW, MAX_MOM_RAW)

        movePlayer()
        bobPhaseRaw += (kotlin.math.abs(momXRaw) + kotlin.math.abs(momYRaw)) / 16

        if (cmd.use && !prevUse) tryUse()
        prevUse = cmd.use
        updateWeapon(cmd)
        updateThings()
        updatePickups()
        updatePowerupsAndFloor()
        checkDirectorTriggers()

        updateMovers()
        updateSectorLights()
        updateAnimation()
        updateVertical()
        if (damageFlashTics > 0) damageFlashTics--
        if (pickupFlashTics > 0) pickupFlashTics--
        if (hudMessageTics > 0) hudMessageTics--
        val here = playerSector
        if (here >= 0) exploredSectors += here
    }

    private fun movePlayer() {
        val oldX = xRaw; val oldY = yRaw
        val nx = xRaw + momXRaw; val ny = yRaw + momYRaw
        when {
            tryMove(nx, ny) -> { xRaw = nx; yRaw = ny }
            tryMove(nx, yRaw) -> { xRaw = nx; momYRaw = 0 }
            tryMove(xRaw, ny) -> { yRaw = ny; momXRaw = 0 }
            else -> { momXRaw = 0; momYRaw = 0; return }
        }
        // Walk-over triggers on crossed linedefs.
        for (lineIndex in linesNear(oldX, oldY, xRaw, yRaw)) {
            val special = lineSpecials[lineIndex]
            if (special == 0) continue
            val def = registries.linedefSpecials[special] ?: continue
            if (def.trigger != SpecialTrigger.WALK || def.monstersOnly) continue
            if (segmentsCross(oldX, oldY, xRaw, yRaw, lineIndex)) {
                activate(lineIndex, def)
            }
        }
    }

    private fun tryMove(nx: Int, ny: Int): Boolean {
        val sectorIndex = sectorIndexAt(nx, ny)
        if (sectorIndex < 0) return false
        val sector = sectors[sectorIndex]
        if (sector.ceilRaw - sector.floorRaw < PLAYER_HEIGHT shl 16) return false
        if (sector.floorRaw - zRaw > STEP_HEIGHT shl 16) return false
        if (sector.ceilRaw - zRaw < PLAYER_HEIGHT shl 16 && zRaw <= sector.floorRaw + (STEP_HEIGHT shl 16)) {
            // Ceiling too low to stand under (door slab etc.), unless we
            // are falling past it from above.
            if (sector.floorRaw - zRaw <= STEP_HEIGHT shl 16) return false
        }
        for (lineIndex in linesNear(nx, ny, nx, ny)) {
            if (lineBlocks(lineIndex, nx, ny)) return false
        }
        for (thing in things) {
            if (!thing.solid || !thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            val dx = (nx - thing.xRaw).toLong() shr 16
            val dy = (ny - thing.yRaw).toLong() shr 16
            val r = (PLAYER_RADIUS + thing.radius).toLong()
            if (dx * dx + dy * dy < r * r) return false
        }
        return true
    }

    private fun lineBlocks(lineIndex: Int, px: Int, py: Int): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        val radiusRaw = PLAYER_RADIUS shl 16
        // Bounding-box reject (expanded by radius).
        if (px < (minOf(v1.x, v2.x) shl 16) - radiusRaw) return false
        if (px > (maxOf(v1.x, v2.x) shl 16) + radiusRaw) return false
        if (py < (minOf(v1.y, v2.y) shl 16) - radiusRaw) return false
        if (py > (maxOf(v1.y, v2.y) shl 16) + radiusRaw) return false
        if (distanceToSegmentRaw(px, py, v1.x, v1.y, v2.x, v2.y) >= radiusRaw) return false
        if (line.impassable) return true
        if (!line.twoSided) return true
        val a = sectors[sides[line.side0].sector]
        val b = sectors[sides[line.side1].sector]
        val openingFloor = maxOf(a.floorRaw, b.floorRaw)
        val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
        if (openingCeil - openingFloor < PLAYER_HEIGHT shl 16) return true
        if (openingFloor - zRaw > STEP_HEIGHT shl 16) return true
        if (openingCeil - zRaw < PLAYER_HEIGHT shl 16) return true
        return false
    }

    /** Distance from fixed-point point to segment (unit coords), raw. */
    private fun distanceToSegmentRaw(px: Int, py: Int, x1: Int, y1: Int, x2: Int, y2: Int): Int {
        val dx = (x2 - x1).toLong(); val dy = (y2 - y1).toLong()
        val lengthSq = dx * dx + dy * dy
        if (lengthSq == 0L) return endpointDistance(px, py, x1, y1)
        // Projection parameter numerator in raw*units.
        val dot = (px - (x1 shl 16)).toLong() * dx + (py - (y1 shl 16)).toLong() * dy
        if (dot <= 0) return endpointDistance(px, py, x1, y1)
        if (dot >= lengthSq shl 16) return endpointDistance(px, py, x2, y2)
        val cross = dx * (py - (y1 shl 16)).toLong() - dy * (px - (x1 shl 16)).toLong()
        val length = isqrt(lengthSq)
        return (kotlin.math.abs(cross) / length).toInt()
    }

    private fun endpointDistance(px: Int, py: Int, x: Int, y: Int): Int {
        val dx = ((px - (x shl 16)).toLong() shr 16)
        val dy = ((py - (y shl 16)).toLong() shr 16)
        if (kotlin.math.abs(dx) > 64 || kotlin.math.abs(dy) > 64) return Int.MAX_VALUE
        return (isqrt(dx * dx + dy * dy) shl 16).toInt()
    }

    private fun segmentsCross(ax: Int, ay: Int, bx: Int, by: Int, lineIndex: Int): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        fun orient(px: Long, py: Long, qx: Long, qy: Long, rx: Long, ry: Long): Long =
            (qx - px) * (ry - py) - (qy - py) * (rx - px)
        val a = orient(ax.toLong(), ay.toLong(), bx.toLong(), by.toLong(), v1.x.toLong() shl 16, v1.y.toLong() shl 16)
        val b = orient(ax.toLong(), ay.toLong(), bx.toLong(), by.toLong(), v2.x.toLong() shl 16, v2.y.toLong() shl 16)
        val c = orient(v1.x.toLong() shl 16, v1.y.toLong() shl 16, v2.x.toLong() shl 16, v2.y.toLong() shl 16, ax.toLong(), ay.toLong())
        val d = orient(v1.x.toLong() shl 16, v1.y.toLong() shl 16, v2.x.toLong() shl 16, v2.y.toLong() shl 16, bx.toLong(), by.toLong())
        return ((a > 0) != (b > 0)) && ((c > 0) != (d > 0))
    }

    /** Linedef indices near a movement segment, via BLOCKMAP if present. */
    private fun linesNear(ax: Int, ay: Int, bx: Int, by: Int): List<Int> {
        val blockmap = map.blockmap
        if (blockmap == null || blockmap.lists.isEmpty()) return map.linedefs.indices.toList()
        val pad = PLAYER_RADIUS + 1
        val minX = (minOf(ax, bx) shr 16) - pad; val maxX = (maxOf(ax, bx) shr 16) + pad
        val minY = (minOf(ay, by) shr 16) - pad; val maxY = (maxOf(ay, by) shr 16) + pad
        val seen = LinkedHashSet<Int>()
        var cy = minY
        while (cy <= maxY) {
            var cx = minX
            while (cx <= maxX) {
                val cell = blockmap.cellIndex(cx, cy)
                if (cell >= 0) blockmap.lists.getOrNull(cell)?.forEach { seen += it }
                cx += 128
            }
            cy += 128
        }
        // Edge cells at the far boundary.
        val cell = blockmap.cellIndex(maxX, maxY)
        if (cell >= 0) blockmap.lists.getOrNull(cell)?.forEach { seen += it }
        return seen.toList()
    }

    fun sectorIndexAt(xRawPos: Int, yRawPos: Int): Int =
        map.sectorIndexAt(xRawPos shr 16, yRawPos shr 16) ?: -1

    private fun tryUse() {
        val facingX = Angles.cos(angle).raw.toLong()
        val facingY = Angles.sin(angle).raw.toLong()
        var bestLine = -1; var bestDist = Int.MAX_VALUE
        var bestDef: LinedefSpecial? = null
        for (lineIndex in linesNear(xRaw - (USE_RANGE shl 16), yRaw - (USE_RANGE shl 16), xRaw + (USE_RANGE shl 16), yRaw + (USE_RANGE shl 16))) {
            val special = lineSpecials[lineIndex]
            if (special == 0) continue
            val def = registries.linedefSpecials[special] ?: continue
            if (def.trigger != SpecialTrigger.USE && def.trigger != SpecialTrigger.PUSH) continue
            val line = map.linedefs[lineIndex]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val dist = distanceToSegmentRaw(xRaw, yRaw, v1.x, v1.y, v2.x, v2.y)
            if (dist > USE_RANGE shl 16 || dist >= bestDist) continue
            val midX = ((v1.x + v2.x) / 2 shl 16) - xRaw
            val midY = ((v1.y + v2.y) / 2 shl 16) - yRaw
            if (midX.toLong() * facingX + midY.toLong() * facingY <= 0) continue
            bestLine = lineIndex; bestDist = dist; bestDef = def
        }
        if (bestLine >= 0 && bestDef != null) activate(bestLine, bestDef)
    }

    private fun activate(lineIndex: Int, def: LinedefSpecial) {
        val line = map.linedefs[lineIndex]
        if (def.key != null && def.key !in keysHeld) {
            events += Event.LockedDoor(def.key)
            return
        }
        val targets: List<Int> = if (def.tagged) {
            if (line.tag == 0) emptyList()
            else sectors.indices.filter { sectors[it].tag == line.tag }
        } else {
            val back = if (line.side1 >= 0) sides[line.side1].sector else sides[line.side0].sector
            listOf(back)
        }
        var acted = false
        when (def.kind) {
            SpecialKind.DOOR -> for (sector in targets) { startDoor(sector, def); acted = true }
            SpecialKind.LIFT -> for (sector in targets) { startLift(sector, def); acted = true }
            SpecialKind.FLOOR_MOVE -> for (sector in targets) {
                val target = moveTarget(sector, def, ceiling = false)
                addMover(Mover(sector, false, target, def.speedRaw, def.waitTics,
                    if (def.waitTics >= 0) sectors[sector].floorRaw else null,
                    repeat = def.amount == Markers.PERPETUAL))
                acted = true
            }
            SpecialKind.CEILING_MOVE -> for (sector in targets) {
                val target = moveTarget(sector, def, ceiling = true)
                addMover(Mover(sector, true, target, def.speedRaw, def.waitTics,
                    if (def.waitTics >= 0) sectors[sector].ceilRaw else null))
                acted = true
            }
            SpecialKind.STAIRS -> for (sector in targets) {
                addMover(Mover(sector, false, sectors[sector].floorRaw + (def.amount shl 16),
                    def.speedRaw, -1, null))
                acted = true
            }
            SpecialKind.CRUSHER -> {
                if (def.amount == Markers.STOP) {
                    movers.removeAll { it.repeat && it.ceiling && it.sector in targets }
                } else for (sector in targets) {
                    addMover(Mover(sector, true, sectors[sector].floorRaw + (8 shl 16),
                        def.speedRaw, 0, sectors[sector].ceilRaw, repeat = true))
                }
                acted = true
            }
            SpecialKind.TELEPORT -> {
                val dest = map.things.firstOrNull { thing ->
                    thing.type == 14 &&
                        (map.sectorIndexAt(thing.x, thing.y)?.let { sectors[it].tag } == line.tag)
                }
                if (dest != null) {
                    xRaw = dest.x shl 16; yRaw = dest.y shl 16
                    angle = Angles.fromDegrees(dest.angle.toDouble())
                    momXRaw = 0; momYRaw = 0; momZRaw = 0
                    zRaw = sectors.getOrNull(playerSector)?.floorRaw ?: zRaw
                    events += Event.Teleported
                    acted = true
                }
            }
            SpecialKind.EXIT_NORMAL, SpecialKind.EXIT_SECRET -> {
                levelComplete = true
                secretExit = def.kind == SpecialKind.EXIT_SECRET
                events += Event.LevelComplete(secretExit)
                acted = true
            }
            SpecialKind.LIGHT_SET -> for (sector in targets) {
                sectors[sector].light = when (def.amount) {
                    -1 -> neighborLights(sector).maxOrNull() ?: sectors[sector].baseLight
                    -2 -> neighborLights(sector).minOrNull() ?: sectors[sector].baseLight
                    else -> def.amount
                }
                acted = true
            }
            SpecialKind.SCROLL, SpecialKind.NONE -> Unit
        }
        if (acted) {
            events += Event.SpecialActivated(lineIndex, def.number)
            if (!def.repeatable) lineSpecials[lineIndex] = 0
        }
    }

    private fun startDoor(sector: Int, def: LinedefSpecial) {
        val state = sectors[sector]
        val lowestNeighborCeil = neighborSectors(sector)
            .minOfOrNull { sectors[it].ceilRaw } ?: state.ceilRaw
        val openTarget = lowestNeighborCeil - (4 shl 16)
        val existing = movers.firstOrNull { it.sector == sector && it.ceiling }
        if (existing != null) {
            // Re-trigger while moving: reopen (documented door behavior).
            existing.targetRaw = openTarget
            existing.waiting = 0
            existing.waitTics = def.waitTics
            existing.returnRaw = if (def.waitTics >= 0) state.floorRaw else null
            events += Event.DoorMoving(sector, opening = true, blaze = def.speedRaw >= (4 shl 16))
            return
        }
        if (def.waitTics < 0 && state.ceilRaw >= openTarget) return // already open, stays
        addMover(Mover(sector, true, openTarget, def.speedRaw, def.waitTics,
            if (def.waitTics >= 0) state.floorRaw else null, isDoor = true))
        events += Event.DoorMoving(sector, opening = true, blaze = def.speedRaw >= (4 shl 16))
    }

    private fun startLift(sector: Int, def: LinedefSpecial) {
        val state = sectors[sector]
        if (movers.any { it.sector == sector && !it.ceiling }) return
        val lowestNeighborFloor = neighborSectors(sector)
            .minOfOrNull { sectors[it].floorRaw } ?: state.floorRaw
        addMover(Mover(sector, false, lowestNeighborFloor, def.speedRaw,
            if (def.waitTics >= 0) def.waitTics else 105, state.floorRaw))
        events += Event.PlatformMoving(sector)
    }

    private fun moveTarget(sector: Int, def: LinedefSpecial, ceiling: Boolean): Int {
        val state = sectors[sector]
        val neighbors = neighborSectors(sector).map { sectors[it] }
        return when (def.target) {
            MoveTarget.LOWEST_NEIGHBOR_FLOOR ->
                (neighbors.minOfOrNull { it.floorRaw } ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.HIGHEST_NEIGHBOR_FLOOR ->
                (neighbors.maxOfOrNull { it.floorRaw } ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.NEXT_HIGHER_FLOOR ->
                (neighbors.map { it.floorRaw }.filter { it > state.floorRaw }.minOrNull()
                    ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.LOWEST_NEIGHBOR_CEILING ->
                (neighbors.minOfOrNull { it.ceilRaw } ?: state.ceilRaw) + (def.amount shl 16)
            MoveTarget.HIGHEST_NEIGHBOR_CEILING ->
                (neighbors.maxOfOrNull { it.ceilRaw } ?: state.ceilRaw) + (def.amount shl 16)
            MoveTarget.FLOOR_PLUS -> state.floorRaw + (def.amount shl 16)
            MoveTarget.CEILING_MINUS -> state.ceilRaw - (def.amount shl 16)
            MoveTarget.ABOVE_HIGHEST_FLOOR ->
                (neighbors.maxOfOrNull { it.floorRaw } ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.BELOW_LOWEST_CEILING ->
                (neighbors.minOfOrNull { it.ceilRaw } ?: state.ceilRaw) - (def.amount shl 16)
            MoveTarget.SHORTEST_LOWER_TEXTURE -> state.floorRaw + (def.amount shl 16)
        }
    }

    private fun neighborSectors(sector: Int): List<Int> = map.neighborSectors(sector)

    private val sectorCenters = HashMap<Int, Pair<Double, Double>?>()
    /** Vertex centroid of a sector in map units (cosmetic audio
     *  positioning for door/platform sounds; labeled approximation). */
    fun sectorCenterUnits(sector: Int): Pair<Double, Double>? =
        sectorCenters.getOrPut(sector) {
            var sx = 0.0; var sy = 0.0; var n = 0
            for (line in map.linedefs) {
                val touches = listOf(line.side0, line.side1).any { side ->
                    side >= 0 && map.sidedefs.getOrNull(side)?.sector == sector
                }
                if (!touches) continue
                for (v in listOf(line.v1, line.v2)) {
                    map.vertexes.getOrNull(v)?.let { sx += it.x; sy += it.y; n++ }
                }
            }
            if (n == 0) null else (sx / n) to (sy / n)
        }
    private fun neighborLights(sector: Int): List<Int> =
        neighborSectors(sector).map { sectors[it].baseLight }

    private fun addMover(mover: Mover) {
        movers.removeAll { it.sector == mover.sector && it.ceiling == mover.ceiling }
        movers += mover
    }

    private fun updateMovers() {
        val iterator = movers.iterator()
        while (iterator.hasNext()) {
            val mover = iterator.next()
            val state = sectors[mover.sector]
            if (mover.waiting > 0) {
                mover.waiting--
                if (mover.waiting == 0) {
                    val back = mover.returnRaw
                    if (back == null) iterator.remove()
                    else {
                        mover.returnRaw = if (mover.repeat) mover.targetRaw else null
                        val wasTarget = mover.targetRaw
                        mover.targetRaw = back
                        mover.waitTics = if (mover.repeat) 0 else -1
                        if (mover.isDoor) events += Event.DoorMoving(
                            mover.sector, opening = back > wasTarget,
                            blaze = mover.speedRaw >= (4 shl 16))
                        else if (!mover.ceiling) events += Event.PlatformMoving(mover.sector)
                    }
                }
                continue
            }
            val current = if (mover.ceiling) state.ceilRaw else state.floorRaw
            val delta = mover.targetRaw - current
            if (delta == 0) {
                if (mover.waitTics > 0) mover.waiting = mover.waitTics
                else if (mover.returnRaw != null) mover.waiting = 1
                else iterator.remove()
                continue
            }
            val step = delta.coerceIn(-mover.speedRaw, mover.speedRaw)
            val next = current + step
            // A closing door reopens on the player instead of crushing (M2).
            if (mover.isDoor && step < 0 && playerSector == mover.sector &&
                next - zRaw < PLAYER_HEIGHT shl 16
            ) {
                val lowestNeighborCeil = neighborSectors(mover.sector)
                    .minOfOrNull { sectors[it].ceilRaw } ?: state.ceilRaw
                mover.targetRaw = lowestNeighborCeil - (4 shl 16)
                mover.waitTics = 150
                mover.returnRaw = state.floorRaw
                events += Event.DoorMoving(mover.sector, opening = true,
                    blaze = mover.speedRaw >= (4 shl 16))
                continue
            }
            if (mover.ceiling) state.ceilRaw = next else state.floorRaw = next
        }
    }

    private fun updateVertical() {
        val sector = sectors.getOrNull(playerSector) ?: return
        if (zRaw > sector.floorRaw) {
            momZRaw -= GRAVITY_RAW
            zRaw += momZRaw
            if (zRaw <= sector.floorRaw) {
                zRaw = sector.floorRaw; momZRaw = 0; onGround = true
            } else onGround = false
        } else {
            zRaw = sector.floorRaw; momZRaw = 0; onGround = true
        }
        val maxZ = sector.ceilRaw - (PLAYER_HEIGHT shl 16)
        if (zRaw > maxZ && sector.ceilRaw - sector.floorRaw >= PLAYER_HEIGHT shl 16) zRaw = maxZ
    }

    private fun updateSectorLights() {
        for (state in sectors) {
            state.light = when (state.special) {
                1, 17 -> if (rngPlaysim.nextByte() < 64) state.baseLight / 2 else state.baseLight
                2, 4, 12 -> if ((tic / 17) % 2 == 0) state.baseLight else state.baseLight / 2
                3, 13 -> if ((tic / 35) % 2 == 0) state.baseLight else state.baseLight / 2
                8 -> {
                    val phase = tic % 70
                    val tri = if (phase < 35) phase else 70 - phase
                    state.baseLight / 2 + state.baseLight / 2 * tri / 35
                }
                else -> state.light
            }
        }
    }

    private fun updateAnimation() {
        val frame = tic / 8 // documented ~8 tics per animation frame
        for (state in sectors) {
            state.floorFlat = animatedName(state.floorFlat, frame)
            state.ceilFlat = animatedName(state.ceilFlat, frame)
        }
        for (side in sides) {
            side.upper = animatedName(side.upper, frame)
            side.lower = animatedName(side.lower, frame)
            side.middle = animatedName(side.middle, frame)
        }
        for (lineIndex in scrollLines) {
            val line = map.linedefs[lineIndex]
            sides[line.side0].xOffset -= 1
            if (line.side1 >= 0) sides[line.side1].xOffset -= 1
        }
    }

    private fun animatedName(name: String, frame: Int): String {
        val sequence = Markers.ANIMATIONS[name.uppercase()] ?: return name
        return sequence[frame % sequence.size]
    }

    /** Current world as a renderable MapData copy (renderer unchanged). */
    fun toMapData(): MapData = MapData(
        map.name,
        things.filter { it.phase != ThingPhase.REMOVED && it.phase != ThingPhase.PROJECTILE }
            .map { Thing(it.xRaw shr 16, it.yRaw shr 16, it.angleDegrees, it.type, it.flags) },
        map.linedefs,
        sides.mapIndexed { i, side ->
            Sidedef(side.xOffset, side.yOffset, side.upper, side.lower, side.middle, side.sector)
        },
        map.vertexes, map.segs, map.subsectors, map.nodes,
        sectors.map {
            Sector(it.floorRaw shr 16, it.ceilRaw shr 16, it.floorFlat, it.ceilFlat,
                it.light, it.special, it.tag)
        },
        map.rejectSize, map.blockmap, map.reject,
    )


    // ================= M4 snapshot / carryover =================
    /** Full playsim snapshot for save/load (M4-5). Cosmetic state
     *  (bob, flashes, messages) excluded; everything hash-relevant kept. */
    data class ThingSnap(
        val id: Int, val type: Int, val flags: Int, val radius: Int, val solid: Boolean,
        val xRaw: Int, val yRaw: Int, val zRaw: Int, val angleDegrees: Int,
        val momXRaw: Int, val momYRaw: Int, val momZRaw: Int, val health: Int,
        val phase: Int, val targetId: Int, val lastKnownXRaw: Int, val lastKnownYRaw: Int,
        val reactionTics: Int, val attackCooldown: Int, val painTics: Int, val stateTics: Int,
        val eliteGraft: String?, val splitDone: Boolean,
        val projDamage: Int, val projSplashRadius: Int, val projSplashDamage: Int,
        val projOwnerId: Int, val projHoming: Boolean, val projBfgTracers: Int, val projLifeTics: Int,
    )
    data class MoverSnap(
        val sector: Int, val ceiling: Boolean, val targetRaw: Int, val speedRaw: Int,
        val waitTics: Int, val returnRaw: Int?, val repeat: Boolean, val waiting: Int, val isDoor: Boolean,
    )
    data class Snapshot(
        val tic: Int, val rngState: Int, val xRaw: Int, val yRaw: Int, val zRaw: Int,
        val momXRaw: Int, val momYRaw: Int, val momZRaw: Int, val angle: Int,
        val health: Int, val armor: Int, val armorType: Int, val backpack: Boolean,
        val ammo: Map<AmmoType, Int>, val ownedWeapons: Set<String>, val currentWeapon: String,
        val weaponCooldown: Int, val weaponRaiseTics: Int, val keysHeld: Set<KeyColor>,
        val powerupTics: Map<String, Int>, val killCount: Int, val itemCount: Int, val secretCount: Int,
        val playerDead: Boolean, val levelComplete: Boolean, val secretExit: Boolean,
        val sectorFloorRaw: List<Int>, val sectorCeilRaw: List<Int>, val sectorLight: List<Int>,
        val sectorFloorFlat: List<String>, val sectorCeilFlat: List<String>,
        val sideXOffset: List<Int>, val sideYOffset: List<Int>,
        val sideUpper: List<String>, val sideLower: List<String>, val sideMiddle: List<String>,
        val lineSpecials: List<Int>, val things: List<ThingSnap>, val movers: List<MoverSnap>,
        val directorDecisions: List<DirectorDecision>, val directorTriggersFired: Set<String>,
        val secretsFound: Set<Int>, val exploredSectors: Set<Int>, val nextThingId: Int,
        val deadTics: Int = 0, val prevUse: Boolean = false,
        val noiseSector: Int = -1, val noiseTic: Int = -1000,
        val muzzleFlashTics: Int = 0, val onGround: Boolean = true,
    )

    fun snapshot(): Snapshot = Snapshot(
        tic, rngPlaysim.state, xRaw, yRaw, zRaw, momXRaw, momYRaw, momZRaw, angle,
        health, armor, armorType, backpack, ammo.toMap(), ownedWeapons.toSet(), currentWeapon,
        weaponCooldown, weaponRaiseTics, keysHeld.toSet(), powerupTics.toMap(),
        killCount, itemCount, secretCount, playerDead, levelComplete, secretExit,
        sectors.map { it.floorRaw }, sectors.map { it.ceilRaw }, sectors.map { it.light },
        sectors.map { it.floorFlat }, sectors.map { it.ceilFlat },
        sides.map { it.xOffset }, sides.map { it.yOffset },
        sides.map { it.upper }, sides.map { it.lower }, sides.map { it.middle },
        lineSpecials.toList(),
        things.map { t -> ThingSnap(t.id, t.type, t.flags, t.radius, t.solid, t.xRaw, t.yRaw, t.zRaw,
            t.angleDegrees, t.momXRaw, t.momYRaw, t.momZRaw, t.health, t.phase.ordinal, t.targetId,
            t.lastKnownXRaw, t.lastKnownYRaw, t.reactionTics, t.attackCooldown, t.painTics, t.stateTics,
            t.eliteGraft, t.splitDone, t.projDamage, t.projSplashRadius, t.projSplashDamage,
            t.projOwnerId, t.projHoming, t.projBfgTracers, t.projLifeTics) },
        movers.map { MoverSnap(it.sector, it.ceiling, it.targetRaw, it.speedRaw, it.waitTics,
            it.returnRaw, it.repeat, it.waiting, it.isDoor) },
        directorDecisions.toList(), directorTriggersFired.toSet(), secretsFound.toSet(),
        exploredSectors.toSet(), nextThingId,
        deadTics, prevUse, noiseSector, noiseTic, muzzleFlashTics, onGround,
    )

    /** Restore into a fresh Simulator built from the same map/registries/
     *  seed/skill/profile. Returns false on shape mismatch (typed at save layer). */
    fun restore(snap: Snapshot): Boolean {
        if (snap.sectorFloorRaw.size != sectors.size || snap.sideXOffset.size != sides.size ||
            snap.lineSpecials.size != lineSpecials.size) return false
        tic = snap.tic; rngPlaysim.restoreState(snap.rngState)
        xRaw = snap.xRaw; yRaw = snap.yRaw; zRaw = snap.zRaw
        momXRaw = snap.momXRaw; momYRaw = snap.momYRaw; momZRaw = snap.momZRaw; angle = snap.angle
        health = snap.health; armor = snap.armor; armorType = snap.armorType; backpack = snap.backpack
        ammo.clear(); ammo.putAll(snap.ammo)
        ownedWeapons.clear(); ownedWeapons += snap.ownedWeapons
        currentWeapon = snap.currentWeapon; weaponCooldown = snap.weaponCooldown
        weaponRaiseTics = snap.weaponRaiseTics
        keysHeld.clear(); keysHeld += snap.keysHeld
        powerupTics.clear(); powerupTics.putAll(snap.powerupTics)
        killCount = snap.killCount; itemCount = snap.itemCount; secretCount = snap.secretCount
        playerDead = snap.playerDead; levelComplete = snap.levelComplete; secretExit = snap.secretExit
        sectors.forEachIndexed { i, st ->
            st.floorRaw = snap.sectorFloorRaw[i]; st.ceilRaw = snap.sectorCeilRaw[i]
            st.light = snap.sectorLight[i]; st.floorFlat = snap.sectorFloorFlat[i]; st.ceilFlat = snap.sectorCeilFlat[i]
        }
        sides.forEachIndexed { i, sd ->
            sd.xOffset = snap.sideXOffset[i]; sd.yOffset = snap.sideYOffset[i]
            sd.upper = snap.sideUpper[i]; sd.lower = snap.sideLower[i]; sd.middle = snap.sideMiddle[i]
        }
        snap.lineSpecials.forEachIndexed { i, v -> lineSpecials[i] = v }
        things.clear()
        for (t in snap.things) {
            val def = registries.things[ThingId(t.type)]
            val state = ThingState(t.id, t.xRaw, t.yRaw, t.angleDegrees, t.type, t.flags, t.radius, t.solid, def)
            state.zRaw = t.zRaw; state.momXRaw = t.momXRaw; state.momYRaw = t.momYRaw; state.momZRaw = t.momZRaw
            state.health = t.health
            state.phase = ThingPhase.entries.getOrElse(t.phase) { ThingPhase.IDLE }
            state.targetId = t.targetId; state.lastKnownXRaw = t.lastKnownXRaw; state.lastKnownYRaw = t.lastKnownYRaw
            state.reactionTics = t.reactionTics; state.attackCooldown = t.attackCooldown
            state.painTics = t.painTics; state.stateTics = t.stateTics
            state.eliteGraft = t.eliteGraft; state.splitDone = t.splitDone
            state.projDamage = t.projDamage; state.projSplashRadius = t.projSplashRadius
            state.projSplashDamage = t.projSplashDamage; state.projOwnerId = t.projOwnerId
            state.projHoming = t.projHoming; state.projBfgTracers = t.projBfgTracers; state.projLifeTics = t.projLifeTics
            things += state
        }
        movers.clear()
        for (m in snap.movers) movers += Mover(m.sector, m.ceiling, m.targetRaw, m.speedRaw,
            m.waitTics, m.returnRaw, m.repeat, m.waiting, m.isDoor)
        directorDecisions.clear(); directorDecisions += snap.directorDecisions
        directorTriggersFired.clear(); directorTriggersFired += snap.directorTriggersFired
        secretsFound.clear(); secretsFound += snap.secretsFound
        exploredSectors.clear(); exploredSectors += snap.exploredSectors
        nextThingId = snap.nextThingId
        deadTics = snap.deadTics; prevUse = snap.prevUse
        noiseSector = snap.noiseSector; noiseTic = snap.noiseTic
        muzzleFlashTics = snap.muzzleFlashTics; onGround = snap.onGround
        lastPlayerSector = playerSector
        return true
    }

    /** Apply campaign carryover at map start (M4-6). Keys/powerups never carry. */
    fun applyCarryover(
        newHealth: Int, newArmor: Int, newArmorType: Int, newBackpack: Boolean,
        newAmmo: Map<AmmoType, Int>, newWeapons: Set<String>, newCurrentWeapon: String,
    ) {
        health = newHealth.coerceIn(1, 200); armor = newArmor.coerceIn(0, 200)
        armorType = if (armor == 0) 0 else newArmorType.coerceIn(1, 2)
        backpack = newBackpack
        for (type in AmmoType.entries) ammo[type] = (newAmmo[type] ?: 0).coerceAtLeast(0)
        ownedWeapons.clear(); ownedWeapons += newWeapons.ifEmpty { setOf("fist", "pistol") }
        currentWeapon = if (newCurrentWeapon in ownedWeapons) newCurrentWeapon else "pistol"
        keysHeld.clear(); powerupTics.clear()
    }

    /** Deterministic hash of simulation state (bob/cosmetic excluded). */
    fun stateHash(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun put(value: Int) {
            digest.update((value and 0xFF).toByte())
            digest.update(((value shr 8) and 0xFF).toByte())
            digest.update(((value shr 16) and 0xFF).toByte())
            digest.update(((value shr 24) and 0xFF).toByte())
        }
        put(tic); put(xRaw); put(yRaw); put(zRaw)
        put(momXRaw); put(momYRaw); put(momZRaw); put(angle)
        put(rngPlaysim.state)
        put(if (levelComplete) 1 else 0)
        put(health); put(armor); put(armorType)
        put(currentWeapon.hashCode()); put(weaponCooldown); put(weaponRaiseTics)
        for (type in AmmoType.entries) put(ammo[type] ?: 0)
        put(killCount); put(itemCount); put(secretCount)
        put(if (playerDead) 1 else 0); put(directorDecisions.size)
        for (thing in things) {
            put(thing.id); put(thing.type); put(thing.xRaw); put(thing.yRaw); put(thing.zRaw)
            put(thing.momXRaw); put(thing.momYRaw); put(thing.health)
            put(thing.phase.ordinal); put(thing.targetId); put(thing.attackCooldown)
            put(thing.eliteGraft?.hashCode() ?: 0)
        }
        for (sector in sectors) { put(sector.floorRaw); put(sector.ceilRaw); put(sector.light) }
        for (mover in movers) { put(mover.sector); put(mover.targetRaw); put(mover.waiting) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    // ================= M3 combat =================
    // Documented behavior shapes (DoomWiki monster/weapon/damage
    // articles); cadence and dice-band details are approximations
    // labeled here and in docs/clean-room/SOURCE-LOG.md.

    private fun rollDamage(maxDamage: Int): Int {
        if (maxDamage <= 0) return 0
        // Documented dice bands: bullet 3-15 (1d5*3), most others 1d8*n.
        return if (maxDamage <= 15) (1 + rngPlaysim.nextInt(5)) * 3
        else (1 + rngPlaysim.nextInt(8)) * (maxDamage / 8).coerceAtLeast(1)
    }

    private fun distRaw(ax: Int, ay: Int, bx: Int, by: Int): Int {
        val dx = ((ax - bx).toLong() shr 16); val dy = ((ay - by).toLong() shr 16)
        return (isqrt(dx * dx + dy * dy) shl 16).toInt()
    }

    /** REJECT quick-reject: bit set => sectors cannot see each other. */
    private fun rejectBlocks(sectorA: Int, sectorB: Int): Boolean {
        if (map.reject.isEmpty() || sectorA < 0 || sectorB < 0) return false
        val index = sectorA * sectors.size + sectorB
        val byte = map.reject.getOrNull(index / 8) ?: return false
        return byte.toInt() and (1 shl (index % 8)) != 0
    }

    /** Geometric line of sight between two eye points (raw coords). */
    fun lineOfSight(ax: Int, ay: Int, az: Int, bx: Int, by: Int, bz: Int): Boolean {
        if (rejectBlocks(sectorIndexAt(ax, ay), sectorIndexAt(bx, by))) return false
        for (line in map.linedefs) {
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val hit = segmentIntersectParam(
                ax, ay, bx, by, v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
            ) ?: continue
            if (!line.twoSided) return false
            val a = sectors[sides[line.side0].sector]
            val b = sectors[sides[line.side1].sector]
            val openingFloor = maxOf(a.floorRaw, b.floorRaw)
            val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
            val sightZ = az + ((bz - az).toLong() * hit shr 16).toInt()
            if (sightZ < openingFloor || sightZ > openingCeil) return false
        }
        return true
    }

    /** Intersection parameter t (16.16, 0..1) of segment AB with CD, or null. */
    private fun segmentIntersectParam(
        ax: Int, ay: Int, bx: Int, by: Int,
        cx: Int, cy: Int, dx: Int, dy: Int,
    ): Int? {
        val rX = (bx - ax).toLong(); val rY = (by - ay).toLong()
        val sX = (dx - cx).toLong(); val sY = (dy - cy).toLong()
        val denom = rX * sY - rY * sX
        if (denom == 0L) return null
        val qpx = (cx - ax).toLong(); val qpy = (cy - ay).toLong()
        // t = (qp x s) / (r x s), u = (qp x r) / (r x s); fixed-point safe
        // via scaling down by 2^16 before division.
        val tNum = (qpx * sY - qpy * sX) shr 16
        val uNum = (qpx * rY - qpy * rX) shr 16
        val den = denom shr 16
        if (den == 0L) return null
        val t = (tNum shl 16) / den
        val u = (uNum shl 16) / den
        if (t in 1..65535 && u in 0..65536) return t.toInt()
        return null
    }

    /** Sectors reachable by sound from [from] (sound-block lines stop it). */
    private fun soundSectors(from: Int): Set<Int> {
        if (from < 0) return emptySet()
        val seen = mutableSetOf(from)
        val queue = ArrayDeque<Int>(); queue += from
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (line in map.linedefs) {
                if (!line.twoSided || line.soundBlock) continue
                val a = sides[line.side0].sector; val b = sides[line.side1].sector
                val next = when (current) { a -> b; b -> a; else -> continue }
                if (seen.add(next)) queue += next
            }
        }
        return seen
    }

    private fun makeNoise() {
        noiseSector = playerSector
        noiseTic = tic
    }

    private fun wakeThing(thing: ThingState, targetId: Int) {
        if (!thing.isMonster || !thing.alive) return
        if (thing.phase == ThingPhase.IDLE) {
            thing.phase = ThingPhase.CHASE
            thing.reactionTics = thing.definition?.reactionTics ?: 8
            events += Event.MonsterWoke(thing.id, thing.type)
        }
        if (thing.targetId == -1) thing.targetId = targetId
    }

    private fun targetPos(targetId: Int): Triple<Int, Int, Int>? = when {
        targetId == -2 -> Triple(xRaw, yRaw, zRaw)
        targetId >= 0 -> things.firstOrNull { it.id == targetId && it.alive }
            ?.let { Triple(it.xRaw, it.yRaw, it.zRaw) }
        else -> null
    }

    private fun updateThings() {
        // Snapshot: spawning during iteration appends to `things`.
        for (thing in things.toList()) {
            when (thing.phase) {
                ThingPhase.REMOVED, ThingPhase.DEAD -> continue
                ThingPhase.PROJECTILE -> updateProjectile(thing)
                else -> if (thing.isMonster) updateMonster(thing)
            }
        }
        // Sound waking: gunfire propagates through connected sectors;
        // ambush-flagged monsters (0x08) ignore sound (documented).
        if (noiseTic == tic && noiseSector >= 0) {
            val heard = soundSectors(noiseSector)
            for (thing in things) {
                if (!thing.isMonster || thing.flags and 0x08 != 0) continue
                if (sectorIndexAt(thing.xRaw, thing.yRaw) in heard) wakeThing(thing, -2)
            }
        }
    }

    private fun updateMonster(thing: ThingState) {
        val def = thing.definition ?: return
        if (thing.attackCooldown > 0) thing.attackCooldown--
        if (thing.reactionTics > 0) thing.reactionTics--
        if (thing.phase == ThingPhase.PAIN) {
            if (--thing.painTics <= 0) thing.phase = ThingPhase.CHASE
            applyThingMomentum(thing)
            return
        }
        // Sight waking, staggered by id for tic cost.
        if (thing.phase == ThingPhase.IDLE) {
            if ((tic + thing.id) % 4 == 0 && !playerDead &&
                canSeePlayer(thing, ignoreFacing = def.attackKind == AttackKind.ICON_SPAWN)
            ) {
                wakeThing(thing, -2)
            } else {
                applyThingMomentum(thing)
                return
            }
        }
        // Summoner elite graft: periodic Lost Soul (capped, deterministic).
        if (thing.eliteGraft == "Summoner" && tic % 175 == 0 && thing.targetId == -2) {
            spawnMonster(3006, thing.xRaw, thing.yRaw, elite = null, split = true)
        }
        // M6 active sound: deterministic stagger (~every 8s per
        // monster while chasing), no playsim RNG consumed.
        if (thing.phase == ThingPhase.CHASE && thing.targetId != -1 &&
            (tic + thing.id * 37) % 280 == 0) {
            events += Event.MonsterActive(thing.id, thing.type)
        }
        val target = targetPos(thing.targetId)
        if (target == null) {
            // Target died/gone: fall back to player if visible, else idle.
            thing.targetId = -1
            if (!playerDead && canSeePlayer(thing)) thing.targetId = -2
            else { thing.phase = ThingPhase.IDLE; applyThingMomentum(thing); return }
        }
        val (tx, ty, tz) = targetPos(thing.targetId) ?: return
        val dist = distRaw(thing.xRaw, thing.yRaw, tx, ty)
        val eyeZ = thing.zRaw + ((def.height - 8) shl 16)
        val targetEyeZ = tz + (41 shl 16)
        val sees = lineOfSight(thing.xRaw, thing.yRaw, eyeZ, tx, ty, targetEyeZ)
        if (sees) { thing.lastKnownXRaw = tx; thing.lastKnownYRaw = ty }
        val meleeReach = (thing.radius + 48) shl 16
        val canAttack = thing.reactionTics <= 0 && thing.attackCooldown <= 0

        // Arch-vile: resurrect a nearby corpse before attacking.
        if (def.attackKind == AttackKind.ARCHVILE && canAttack) {
            val corpse = things.firstOrNull {
                it.phase == ThingPhase.DEAD && it.isMonster && it.type != 64 &&
                    distRaw(thing.xRaw, thing.yRaw, it.xRaw, it.yRaw) < (192 shl 16)
            }
            if (corpse != null) {
                corpse.health = corpse.definition?.hitPoints ?: 1
                corpse.phase = ThingPhase.CHASE
                corpse.solid = true
                corpse.targetId = thing.targetId
                thing.attackCooldown = 35
                return
            }
        }
        if (canAttack && sees) {
            when (def.attackKind) {
                AttackKind.MELEE, AttackKind.EXPLODE -> {
                    if (dist <= meleeReach) {
                        monsterMelee(thing, def)
                        thing.attackCooldown = 18 + rngPlaysim.nextInt(12)
                        return
                    }
                }
                AttackKind.CHARGE -> {
                    if (dist <= meleeReach) {
                        monsterMelee(thing, def)
                        thing.attackCooldown = 24
                        return
                    }
                    if (dist < (512 shl 16) && rngPlaysim.nextInt(64) < 20) {
                        chargeAt(thing, tx, ty, tz)
                        thing.attackCooldown = 35
                        return
                    }
                }
                AttackKind.HITSCAN -> {
                    if (dist <= meleeReach && def.meleeDamage > 0) {
                        monsterMelee(thing, def); thing.attackCooldown = 18; return
                    }
                    if (rngPlaysim.nextInt(64) < 24) {
                        monsterHitscan(thing, def)
                        thing.attackCooldown = 30 + rngPlaysim.nextInt(20)
                        return
                    }
                }
                AttackKind.PROJECTILE, AttackKind.PAIN_SPAWN, AttackKind.ARCHVILE -> {
                    if (dist <= meleeReach && def.meleeDamage > 0) {
                        monsterMelee(thing, def); thing.attackCooldown = 18; return
                    }
                    if (rngPlaysim.nextInt(64) < 20) {
                        monsterMissile(thing, def, tx, ty, tz)
                        thing.attackCooldown = 26 + rngPlaysim.nextInt(18)
                        return
                    }
                }
                AttackKind.ICON_SPAWN -> {
                    if (tic % 35 == 0) iconSpawn(thing)
                    return
                }
                AttackKind.NONE -> Unit
            }
        }
        // Chase last known position.
        val goalX = if (sees) tx else thing.lastKnownXRaw
        val goalY = if (sees) ty else thing.lastKnownYRaw
        moveMonsterToward(thing, def, goalX, goalY, tz)
        applyThingMomentum(thing)
    }

    private fun canSeePlayer(thing: ThingState, ignoreFacing: Boolean = false): Boolean {
        val def = thing.definition ?: return false
        val dist = distRaw(thing.xRaw, thing.yRaw, xRaw, yRaw)
        if (dist > (2048 shl 16)) return false
        if (powerupTics.containsKey("invisibility") && dist > (256 shl 16) &&
            rngPlaysim.nextInt(4) != 0
        ) return false
        // Facing check unless close (documented sight behavior, approx).
        if (!ignoreFacing && dist > (64 shl 16)) {
            val facing = Angles.fromDegrees(thing.angleDegrees.toDouble())
            val dx = (xRaw - thing.xRaw).toLong(); val dy = (yRaw - thing.yRaw).toLong()
            val dot = dx * Angles.cos(facing).raw + dy * Angles.sin(facing).raw
            if (dot <= 0) return false
        }
        val eyeZ = thing.zRaw + ((def.height - 8) shl 16)
        return lineOfSight(thing.xRaw, thing.yRaw, eyeZ, xRaw, yRaw, zRaw + (41 shl 16))
    }

    private fun moveMonsterToward(thing: ThingState, def: ThingDefinition, gx: Int, gy: Int, gz: Int) {
        val dx = (gx - thing.xRaw).toLong(); val dy = (gy - thing.yRaw).toLong()
        val distUnits = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16))
        if (distUnits <= (thing.radius + 24)) return
        // Documented speed values scaled to units/tic (approximation):
        // speed 8 -> 2.8 u/tic, 15 -> 5.25, 16 -> 5.6.
        var speedRaw = def.speed * 22937 // ~0.35 * 65536
        if (thing.eliteGraft == "Frenzied") speedRaw = speedRaw * 3 / 2
        val stepX = (dx / distUnits * speedRaw / 65536).toInt()
        val stepY = (dy / distUnits * speedRaw / 65536).toInt()
        thing.angleDegrees = Math.toDegrees(
            kotlin.math.atan2(dy.toDouble(), dx.toDouble())
        ).toInt().let { if (it < 0) it + 360 else it }
        val nx = thing.xRaw + stepX; val ny = thing.yRaw + stepY
        when {
            tryMoveEntity(nx, ny, thing) -> { thing.xRaw = nx; thing.yRaw = ny }
            tryMoveEntity(nx, thing.yRaw, thing) -> thing.xRaw = nx
            tryMoveEntity(thing.xRaw, ny, thing) -> thing.yRaw = ny
            else -> {
                // Blocked: sidestep deterministically (doorway shuffle).
                val side = if ((tic / 8 + thing.id) % 2 == 0) 1 else -1
                val sx = thing.xRaw - stepY * side; val sy = thing.yRaw + stepX * side
                if (tryMoveEntity(sx, sy, thing)) { thing.xRaw = sx; thing.yRaw = sy }
            }
        }
        // Vertical: flying things drift toward target height; others floor.
        val sector = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw))
        if (sector != null) {
            if (def.flying) {
                val want = (gz + (24 shl 16)).coerceIn(sector.floorRaw, sector.ceilRaw - (def.height shl 16))
                thing.zRaw += (want - thing.zRaw).coerceIn(-(4 shl 16), 4 shl 16)
            } else {
                thing.zRaw = sector.floorRaw
            }
        }
    }

    private fun tryMoveEntity(nx: Int, ny: Int, self: ThingState): Boolean {
        val def = self.definition
        val height = def?.height ?: 56
        val sectorIndex = sectorIndexAt(nx, ny)
        if (sectorIndex < 0) return false
        val sector = sectors[sectorIndex]
        if (sector.ceilRaw - sector.floorRaw < height shl 16) return false
        if (def?.flying != true && sector.floorRaw - self.zRaw > STEP_HEIGHT shl 16) return false
        for (lineIndex in linesNear(nx, ny, nx, ny)) {
            val line = map.linedefs[lineIndex]
            if (line.blockMonsters) {
                val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
                if (distanceToSegmentRaw(nx, ny, v1.x, v1.y, v2.x, v2.y) < self.radius shl 16) return false
            }
            if (entityLineBlocks(lineIndex, nx, ny, self)) return false
        }
        for (other in things) {
            if (other === self || !other.solid || !other.alive) continue
            if (other.phase == ThingPhase.PROJECTILE) continue
            val ddx = (nx - other.xRaw).toLong() shr 16
            val ddy = (ny - other.yRaw).toLong() shr 16
            val r = (self.radius + other.radius).toLong()
            if (ddx * ddx + ddy * ddy < r * r) return false
        }
        // Player blocks monsters (and vice versa handled in tryMove).
        val pdx = (nx - xRaw).toLong() shr 16; val pdy = (ny - yRaw).toLong() shr 16
        val pr = (self.radius + PLAYER_RADIUS).toLong()
        if (pdx * pdx + pdy * pdy < pr * pr) return false
        return true
    }

    private fun entityLineBlocks(lineIndex: Int, px: Int, py: Int, self: ThingState): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        val radiusRaw = self.radius shl 16
        if (px < (minOf(v1.x, v2.x) shl 16) - radiusRaw) return false
        if (px > (maxOf(v1.x, v2.x) shl 16) + radiusRaw) return false
        if (py < (minOf(v1.y, v2.y) shl 16) - radiusRaw) return false
        if (py > (maxOf(v1.y, v2.y) shl 16) + radiusRaw) return false
        if (distanceToSegmentRaw(px, py, v1.x, v1.y, v2.x, v2.y) >= radiusRaw) return false
        if (line.impassable || !line.twoSided) return true
        val height = self.definition?.height ?: 56
        val a = sectors[sides[line.side0].sector]
        val b = sectors[sides[line.side1].sector]
        val openingFloor = maxOf(a.floorRaw, b.floorRaw)
        val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
        if (openingCeil - openingFloor < height shl 16) return true
        if (self.definition?.flying != true && openingFloor - self.zRaw > STEP_HEIGHT shl 16) return true
        return false
    }

    private fun applyThingMomentum(thing: ThingState) {
        if (thing.momXRaw == 0 && thing.momYRaw == 0 && thing.momZRaw == 0) return
        val nx = thing.xRaw + thing.momXRaw; val ny = thing.yRaw + thing.momYRaw
        if (tryMoveEntity(nx, ny, thing)) { thing.xRaw = nx; thing.yRaw = ny }
        else { thing.momXRaw = 0; thing.momYRaw = 0 }
        thing.momXRaw = (thing.momXRaw.toLong() * 59392 shr 16).toInt()
        thing.momYRaw = (thing.momYRaw.toLong() * 59392 shr 16).toInt()
        val sector = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw)) ?: return
        if (thing.definition?.flying != true) {
            thing.zRaw = maxOf(sector.floorRaw, thing.zRaw + thing.momZRaw)
            if (thing.zRaw <= sector.floorRaw) thing.momZRaw = 0 else thing.momZRaw -= GRAVITY_RAW
        }
    }

    private fun chargeAt(thing: ThingState, tx: Int, ty: Int, tz: Int) {
        val dx = (tx - thing.xRaw).toLong(); val dy = (ty - thing.yRaw).toLong()
        val dist = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
        val speed = 20 shl 16 // documented lost-soul charge, approx
        thing.momXRaw = (dx / dist * speed / 65536).toInt()
        thing.momYRaw = (dy / dist * speed / 65536).toInt()
        thing.momZRaw = (((tz - thing.zRaw).toLong() / dist) * 20).toInt()
    }

    private fun monsterMelee(thing: ThingState, def: ThingDefinition) {
        val damage = rollDamage(def.meleeDamage)
        if (def.attackKind == AttackKind.EXPLODE) {
            explodeAt(thing.xRaw, thing.yRaw, thing.zRaw, 96, def.meleeDamage, thing.id)
            killThing(thing, thing.id, gib = true)
            return
        }
        damageTarget(thing.targetId, damage, thing.id)
    }

    private fun monsterHitscan(thing: ThingState, def: ThingDefinition) {
        val (tx, ty, _) = targetPos(thing.targetId) ?: return
        val dist = distRaw(thing.xRaw, thing.yRaw, tx, ty) shr 16
        // Accuracy falls with distance (documented behavior, approx).
        // Shotgun/chaingunner fire pellet bursts (3 pellets, documented).
        val pellets = if (thing.type == 9 || thing.type == 65) 3 else 1
        val perPellet = maxOf(5, def.missileDamage / pellets)
        val hitChance = (115 - dist / 5).coerceIn(20, 125)
        repeat(pellets) {
            if (rngPlaysim.nextByte() < hitChance) {
                damageTarget(thing.targetId, rollDamage(perPellet), thing.id)
            }
        }
    }

    private fun monsterMissile(thing: ThingState, def: ThingDefinition, tx: Int, ty: Int, tz: Int) {
        when (def.attackKind) {
            AttackKind.PAIN_SPAWN -> {
                spawnMonster(3006, thing.xRaw, thing.yRaw, elite = null, split = true)
                    ?.also { it.targetId = thing.targetId; it.phase = ThingPhase.CHASE }
            }
            AttackKind.ARCHVILE -> {
                // Flame attack: heavy damage if still in sight (approx:
                // instant, documented 20 + splash band).
                damageTarget(thing.targetId, 20 + rollDamage(70), thing.id)
            }
            else -> {
                val count = if (thing.type == 67) 3 else if (thing.type == 16) 3 else 1
                for (i in 0 until count) {
                    val spread = (i - (count - 1) / 2) * 8 // degrees, mancubus/cyber spread
                    spawnProjectile(
                        fromX = thing.xRaw, fromY = thing.yRaw,
                        fromZ = thing.zRaw + ((def.height - 16) shl 16),
                        targetX = tx, targetY = ty, targetZ = tz + (32 shl 16),
                        speedUnits = def.missileSpeed.coerceAtLeast(1),
                        damage = rollDamage(def.missileDamage),
                        ownerId = thing.id,
                        splashRadius = if (thing.type == 16 || thing.type == 3012) 128 else 0,
                        splashDamage = if (thing.type == 16 || thing.type == 3012) 128 else 0,
                        homing = thing.type == 66,
                        spreadDegrees = spread,
                    )
                }
            }
        }
    }

    private fun iconSpawn(icon: ThingState) {
        val pool = listOf(3004, 9, 3001, 3002, 3006, 3005, 69, 65, 66, 67, 68, 71, 64)
            .filter { registries.things[ThingId(it)] != null }
        if (pool.isEmpty()) return
        val type = pool[rngPlaysim.nextInt(pool.size)]
        val anchors = map.things.filter { it.type == 89 }
        val anchor = anchors.getOrNull(rngPlaysim.nextInt(anchors.size.coerceAtLeast(1)))
        val sx = anchor?.let { it.x shl 16 } ?: icon.xRaw
        val sy = anchor?.let { it.y shl 16 } ?: icon.yRaw
        spawnMonster(type, sx, sy, elite = null, split = true)?.also {
            it.targetId = -2; it.phase = ThingPhase.CHASE
        }
    }

    fun spawnMonster(type: Int, xRawPos: Int, yRawPos: Int, elite: String?, split: Boolean): ThingState? {
        val def = registries.things[ThingId(type)] ?: return null
        val thing = ThingState(
            nextThingId++, xRawPos, yRawPos, 0, type, 7, def.radius,
            solid = true, definition = def,
        )
        val sector = sectorIndexAt(xRawPos, yRawPos)
        thing.zRaw = if (sector >= 0) sectors[sector].floorRaw else 0
        if (def.flying) thing.zRaw += 24 shl 16
        thing.eliteGraft = elite
        thing.splitDone = split
        if (elite != null) thing.health = def.hitPoints * 3 / 2
        things += thing
        return thing
    }

    private fun spawnProjectile(
        fromX: Int, fromY: Int, fromZ: Int,
        targetX: Int, targetY: Int, targetZ: Int,
        speedUnits: Int, damage: Int, ownerId: Int,
        splashRadius: Int = 0, splashDamage: Int = 0,
        homing: Boolean = false, spreadDegrees: Int = 0, bfgTracers: Int = 0,
    ): ThingState {
        val proj = ThingState(
            nextThingId++, fromX, fromY, 0, -1, 0, 6, solid = false, definition = null,
        )
        proj.phase = ThingPhase.PROJECTILE
        proj.zRaw = fromZ
        val dx = (targetX - fromX).toLong(); val dy = (targetY - fromY).toLong()
        val dz = (targetZ - fromZ).toLong()
        val dist = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
        var momX = dx / dist * speedUnits
        var momY = dy / dist * speedUnits
        if (spreadDegrees != 0) {
            val a = Angles.fromDegrees(spreadDegrees.toDouble())
            val cos = Angles.cos(a).raw.toLong(); val sin = Angles.sin(a).raw.toLong()
            val rx = (momX * cos - momY * sin) shr 16
            val ry = (momX * sin + momY * cos) shr 16
            momX = rx; momY = ry
        }
        proj.momXRaw = momX.toInt(); proj.momYRaw = momY.toInt()
        proj.momZRaw = (dz / dist * speedUnits).toInt()
        proj.projDamage = damage
        proj.projSplashRadius = splashRadius
        proj.projSplashDamage = splashDamage
        proj.projOwnerId = ownerId
        proj.projHoming = homing
        proj.projBfgTracers = bfgTracers
        proj.projLifeTics = 35 * 10
        things += proj
        return proj
    }

    private fun updateProjectile(proj: ThingState) {
        if (--proj.projLifeTics <= 0) { proj.phase = ThingPhase.REMOVED; return }
        if (proj.projHoming) {
            // Revenant tracer steering (approx): bend toward player.
            val dx = (xRaw - proj.xRaw).toLong(); val dy = (yRaw - proj.yRaw).toLong()
            val dist = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
            val wantX = (dx / dist * 10).toInt(); val wantY = (dy / dist * 10).toInt()
            proj.momXRaw += (wantX - proj.momXRaw) / 8
            proj.momYRaw += (wantY - proj.momYRaw) / 8
        }
        // Sub-step so fast projectiles cannot tunnel (M3-6 fuzz).
        val steps = 4
        repeat(steps) {
            if (proj.phase != ThingPhase.PROJECTILE) return
            val nx = proj.xRaw + proj.momXRaw / steps
            val ny = proj.yRaw + proj.momYRaw / steps
            val nz = proj.zRaw + proj.momZRaw / steps
            // Thing hit?
            for (other in things) {
                if (other === proj || !other.alive || other.phase == ThingPhase.PROJECTILE) continue
                if (other.id == proj.projOwnerId) continue
                if (other.definition?.pickupKind?.let { it != PickupKind.NONE } == true) continue
                val ddx = (nx - other.xRaw).toLong() shr 16
                val ddy = (ny - other.yRaw).toLong() shr 16
                val r = (other.radius + 6).toLong()
                if (ddx * ddx + ddy * ddy < r * r &&
                    nz >= other.zRaw && nz <= other.zRaw + ((other.definition?.height ?: 56) shl 16)
                ) {
                    projectileImpact(proj, other.id)
                    return
                }
            }
            // Player hit?
            if (proj.projOwnerId != -2 && !playerDead) {
                val ddx = (nx - xRaw).toLong() shr 16
                val ddy = (ny - yRaw).toLong() shr 16
                val r = (PLAYER_RADIUS + 6).toLong()
                if (ddx * ddx + ddy * ddy < r * r && nz >= zRaw && nz <= zRaw + (PLAYER_HEIGHT shl 16)) {
                    projectileImpact(proj, -2)
                    return
                }
            }
            // Wall/floor/ceiling hit?
            val sector = sectors.getOrNull(sectorIndexAt(nx, ny))
            if (sector == null || nz < sector.floorRaw || nz > sector.ceilRaw ||
                projectileLineBlocks(proj, nx, ny)
            ) {
                proj.xRaw = nx; proj.yRaw = ny; proj.zRaw = nz
                projectileImpact(proj, -1)
                return
            }
            proj.xRaw = nx; proj.yRaw = ny; proj.zRaw = nz
        }
    }

    private fun projectileLineBlocks(proj: ThingState, nx: Int, ny: Int): Boolean {
        for (lineIndex in linesNear(nx, ny, nx, ny)) {
            val line = map.linedefs[lineIndex]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            if (segmentIntersectParam(
                    proj.xRaw, proj.yRaw, nx, ny,
                    v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
                ) == null
            ) continue
            if (!line.twoSided || line.impassable) return true
            val a = sectors[sides[line.side0].sector]
            val b = sectors[sides[line.side1].sector]
            val openingFloor = maxOf(a.floorRaw, b.floorRaw)
            val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
            if (proj.zRaw < openingFloor || proj.zRaw > openingCeil) return true
        }
        return false
    }

    private fun projectileImpact(proj: ThingState, hitTargetId: Int) {
        proj.phase = ThingPhase.REMOVED
        if (hitTargetId != -1) damageTarget(hitTargetId, proj.projDamage, proj.projOwnerId)
        if (proj.projSplashRadius > 0) {
            explodeAt(proj.xRaw, proj.yRaw, proj.zRaw, proj.projSplashRadius, proj.projSplashDamage, proj.projOwnerId)
        }
        if (proj.projBfgTracers > 0) bfgTracers(proj.projBfgTracers)
    }

    /** BFG tracers: rays fanning from the player on ball impact
     *  (documented mechanic, damage band approximated). */
    private fun bfgTracers(count: Int) {
        for (i in 0 until count) {
            val offsetDeg = -45.0 + 90.0 * i / count.coerceAtLeast(1)
            val dir = angle + Angles.fromDegrees(offsetDeg)
            hitscanFromPlayer(dir, rollDamage(128), maxRange = 1024)
        }
    }

    private fun explodeAt(cx: Int, cy: Int, cz: Int, radius: Int, maxDamage: Int, sourceId: Int) {
        for (thing in things.toList()) {
            if (!thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            if (thing.definition?.pickupKind?.let { it != PickupKind.NONE } == true) continue
            val dist = distRaw(cx, cy, thing.xRaw, thing.yRaw) shr 16
            if (dist < radius) {
                val damage = maxDamage * (radius - dist) / radius
                if (damage > 0) damageTarget(thing.id, damage, sourceId)
            }
        }
        val pDist = distRaw(cx, cy, xRaw, yRaw) shr 16
        if (pDist < radius && !playerDead) {
            damagePlayer(maxDamage * (radius - pDist) / radius, sourceId)
        }
    }

    private fun damageTarget(targetId: Int, damage: Int, attackerId: Int) {
        if (damage <= 0) return
        if (targetId == -2) { damagePlayer(damage, attackerId); return }
        val thing = things.firstOrNull { it.id == targetId } ?: return
        damageThing(thing, damage, attackerId)
    }

    fun damageThing(thing: ThingState, damage: Int, attackerId: Int) {
        if (!thing.alive || damage <= 0) return
        val def = thing.definition
        if (def != null && !def.killable) return // Warden: never a kill target
        var dealt = damage
        if (thing.eliteGraft == "Bulwark" && attackerId == -2) {
            // Frontal reduction: attacker in front of facing.
            val facing = Angles.fromDegrees(thing.angleDegrees.toDouble())
            val dx = (xRaw - thing.xRaw).toLong(); val dy = (yRaw - thing.yRaw).toLong()
            if (dx * Angles.cos(facing).raw + dy * Angles.sin(facing).raw > 0) dealt /= 2
        }
        thing.health -= dealt
        if (thing.health <= 0) {
            killThing(thing, attackerId, gib = thing.health < -(def?.hitPoints ?: 1))
            return
        }
        if (thing.isMonster) {
            // Wake + infight retarget (documented; arch-vile keeps target
            // approx: only retargets to player).
            val wasIdle = thing.phase == ThingPhase.IDLE
            wakeThing(thing, attackerId)
            if (!wasIdle && attackerId >= 0 && thing.type != 64) thing.targetId = attackerId
            if (attackerId == -2) thing.targetId = -2
            val painChance = if (thing.eliteGraft == "Frenzied") 0 else (def?.painChance ?: 0)
            if (rngPlaysim.nextByte() < painChance) {
                thing.phase = ThingPhase.PAIN
                thing.painTics = 6
                events += Event.MonsterPain(thing.id, thing.type)
            }
        }
    }

    private fun killThing(thing: ThingState, attackerId: Int, gib: Boolean) {
        val def = thing.definition
        thing.phase = ThingPhase.DEAD
        thing.solid = false
        thing.health = minOf(thing.health, 0)
        if (thing.isMonster) {
            killCount++
            events += Event.MonsterKilled(thing.id, thing.type)
        }
        if (def?.explodesOnDeath == true || thing.eliteGraft == "Volatile" ||
            def?.attackKind == AttackKind.EXPLODE
        ) {
            explodeAt(
                thing.xRaw, thing.yRaw, thing.zRaw,
                def?.explosionRadius?.takeIf { it > 0 } ?: 96,
                def?.explosionDamage?.takeIf { it > 0 } ?: 64,
                thing.id,
            )
        }
        // Twin Shade splits once into two weaker copies.
        if (thing.type == 3104 && !thing.splitDone) {
            repeat(2) { i ->
                spawnMonster(
                    3104, thing.xRaw + ((i * 48 - 24) shl 16), thing.yRaw,
                    elite = null, split = true,
                )?.also {
                    it.health = (def?.hitPoints ?: 120) / 2
                    it.targetId = -2; it.phase = ThingPhase.CHASE
                }
            }
        }
        // Dropped ammo from former humans (documented).
        when (thing.type) {
            3004, 84 -> dropPickup(2007, thing)
            9 -> dropPickup(2001, thing)
            65 -> dropPickup(2002, thing)
        }
    }

    private fun dropPickup(type: Int, from: ThingState) {
        val def = registries.things[ThingId(type)] ?: return
        val drop = ThingState(
            nextThingId++, from.xRaw, from.yRaw, 0, type, 7, def.radius,
            solid = false, definition = def,
        )
        drop.zRaw = from.zRaw
        things += drop
    }

    fun damagePlayer(damage: Int, sourceId: Int) {
        if (playerDead || damage <= 0) return
        if (powerupTics.containsKey("invulnerability")) return
        var dealt = damage
        if (armor > 0 && armorType > 0) {
            val absorbed = if (armorType == 2) dealt / 2 else dealt / 3
            val used = minOf(absorbed, armor)
            armor -= used
            dealt -= used
            if (armor <= 0) armorType = 0
        }
        health -= dealt
        damageFlashTics = minOf(18, 4 + dealt / 4)
        if (dealt > 0 && health > 0) events += Event.PlayerPain
        if (health <= 0) {
            health = 0
            playerDead = true
            deadTics = 0
            events += Event.PlayerDied
        }
    }

    private fun respawnPlayer() {
        val start = map.things.firstOrNull { it.type == 1 }
        if (start != null) {
            xRaw = start.x shl 16; yRaw = start.y shl 16
            angle = Angles.fromDegrees(start.angle.toDouble())
        }
        momXRaw = 0; momYRaw = 0; momZRaw = 0
        zRaw = sectors.getOrNull(playerSector)?.floorRaw ?: zRaw
        health = 100; armor = 0; armorType = 0
        ownedWeapons.clear(); ownedWeapons += setOf("fist", "pistol")
        currentWeapon = "pistol"
        ammo[AmmoType.BULLETS] = 50; ammo[AmmoType.SHELLS] = 0
        ammo[AmmoType.ROCKETS] = 0; ammo[AmmoType.CELLS] = 0
        powerupTics.clear()
        playerDead = false
        events += Event.PlayerRespawned
    }

    // ---- Weapons ----
    private fun updateWeapon(cmd: TicCmd) {
        if (weaponCooldown > 0) weaponCooldown--
        if (muzzleFlashTics > 0) muzzleFlashTics--
        val slot = cmd.weaponSlot
        if (slot in 1..7) {
            val candidates = registries.weapons.all()
                .filter { it.slot == slot && it.id.name in ownedWeapons }
                .sortedBy { it.id.name }
            // Repeated slot press cycles (shotgun <-> super, fist <-> saw).
            val next = candidates.firstOrNull { it.id.name != currentWeapon }
                ?: candidates.firstOrNull()
            if (next != null && next.id.name != currentWeapon) {
                currentWeapon = next.id.name
                weaponRaiseTics = 7
            }
        }
        if (weaponRaiseTics > 0) { weaponRaiseTics--; return }
        if (!cmd.fire || weaponCooldown > 0) return
        val weapon = registries.weapons.all().firstOrNull { it.id.name == currentWeapon } ?: return
        if (weapon.ammoType != AmmoType.NONE &&
            (ammo[weapon.ammoType] ?: 0) < weapon.ammoPerShot
        ) {
            // Auto-switch to a usable weapon (documented behavior, approx).
            val fallback = listOf("chaingun", "shotgun", "pistol", "fist")
                .firstOrNull { id ->
                    id in ownedWeapons && registries.weapons.all().any {
                        it.id.name == id &&
                            (it.ammoType == AmmoType.NONE || (ammo[it.ammoType] ?: 0) >= it.ammoPerShot)
                    }
                }
            if (fallback != null && fallback != currentWeapon) {
                currentWeapon = fallback; weaponRaiseTics = 7
            }
            return
        }
        fireWeapon(weapon)
    }

    private fun fireWeapon(weapon: WeaponDefinition) {
        if (weapon.ammoType != AmmoType.NONE) {
            ammo[weapon.ammoType] = (ammo[weapon.ammoType] ?: 0) - weapon.ammoPerShot
        }
        weaponCooldown = weapon.refireTics
        muzzleFlashTics = 3
        makeNoise()
        events += Event.WeaponFired(weapon.id.name)
        val eyeZ = zRaw + (41 shl 16)
        when {
            weapon.meleeRange > 0 -> {
                val target = things
                    .filter { it.alive && it.phase != ThingPhase.PROJECTILE && it.definition?.killable != false }
                    .filter { distRaw(xRaw, yRaw, it.xRaw, it.yRaw) <= (weapon.meleeRange + it.radius) shl 16 }
                    .minByOrNull { distRaw(xRaw, yRaw, it.xRaw, it.yRaw) }
                if (target != null) {
                    var damage = rollDamage(weapon.damageMax)
                    if (weapon.id.name == "fist" && powerupTics.containsKey("berserk")) damage *= 10
                    damageThing(target, damage, -2)
                }
            }
            weapon.projectileSpeed > 0 -> {
                val range = 2048 shl 16
                val tx = xRaw + (Angles.cos(angle).raw.toLong() * range shr 16).toInt()
                val ty = yRaw + (Angles.sin(angle).raw.toLong() * range shr 16).toInt()
                spawnProjectile(
                    xRaw, yRaw, eyeZ, tx, ty, eyeZ,
                    speedUnits = weapon.projectileSpeed,
                    damage = rollDamage(weapon.damageMax),
                    ownerId = -2,
                    splashRadius = weapon.splashRadius,
                    splashDamage = weapon.splashDamage,
                    bfgTracers = weapon.tracers,
                )
            }
            else -> {
                repeat(weapon.pellets) {
                    val spread = if (weapon.spreadX100 > 0) {
                        rngPlaysim.nextInt(weapon.spreadX100) - weapon.spreadX100 / 2
                    } else 0
                    val dir = angle + (spread.toLong() * 119305L).toInt()
                    hitscanFromPlayer(dir, rollDamage(weapon.damageMax), maxRange = 2048)
                }
            }
        }
    }

    /** Hitscan ray from player; nearest thing vs wall decides. */
    private fun hitscanFromPlayer(dirAngle: Int, damage: Int, maxRange: Int) {
        val cos = Angles.cos(dirAngle).raw.toLong()
        val sin = Angles.sin(dirAngle).raw.toLong()
        val endX = xRaw + (cos * (maxRange shl 16) shr 16).toInt()
        val endY = yRaw + (sin * (maxRange shl 16) shr 16).toInt()
        var wallT = Int.MAX_VALUE
        for (line in map.linedefs) {
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val t = segmentIntersectParam(
                xRaw, yRaw, endX, endY, v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
            ) ?: continue
            if (!line.twoSided || line.impassable) {
                if (t < wallT) wallT = t
            } else {
                val a = sectors[sides[line.side0].sector]
                val b = sectors[sides[line.side1].sector]
                val openingFloor = maxOf(a.floorRaw, b.floorRaw)
                val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
                val eyeZ = zRaw + (41 shl 16)
                if (eyeZ < openingFloor || eyeZ > openingCeil) {
                    if (t < wallT) wallT = t
                }
            }
        }
        var bestThing: ThingState? = null
        var bestDist = Int.MAX_VALUE
        for (thing in things.toList()) {
            if (!thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            if (thing.definition?.pickupKind?.let { it != PickupKind.NONE } == true) continue
            val relX = (thing.xRaw - xRaw).toLong(); val relY = (thing.yRaw - yRaw).toLong()
            val along = (relX * cos + relY * sin) shr 16 // raw distance along ray
            if (along <= 0) continue
            val lateral = kotlin.math.abs((relX * sin - relY * cos) shr 16)
            if (lateral > (thing.radius shl 16)) continue
            val t = (along * 65536 / (maxRange shl 16)).toInt()
            if (t >= wallT) continue
            if (along.toInt() < bestDist) { bestDist = along.toInt(); bestThing = thing }
        }
        val hit = bestThing ?: return
        damageThing(hit, damage, -2)
        // Shootable linedef specials (G trigger) on the wall behind.
        for ((index, line) in map.linedefs.withIndex()) {
            val special = lineSpecials[index]
            if (special == 0) continue
            val def = registries.linedefSpecials[special] ?: continue
            if (def.trigger != SpecialTrigger.SHOOT) continue
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            if (segmentIntersectParam(
                    xRaw, yRaw, endX, endY, v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
                ) != null
            ) activate(index, def)
        }
    }

    // ---- Pickups / powerups / floor damage ----
    private fun ammoCap(type: AmmoType): Int {
        val base = when (type) {
            AmmoType.BULLETS -> 200; AmmoType.SHELLS -> 50
            AmmoType.ROCKETS -> 50; AmmoType.CELLS -> 300
            AmmoType.FUEL -> 200; AmmoType.NONE -> 0
        }
        return if (backpack) base * 2 else base
    }

    private fun updatePickups() {
        for (thing in things.toList()) {
            if (thing.phase == ThingPhase.REMOVED || thing.phase == ThingPhase.DEAD) continue
            val def = thing.definition ?: continue
            if (def.pickupKind == PickupKind.NONE) continue
            val dist = distRaw(xRaw, yRaw, thing.xRaw, thing.yRaw)
            if (dist > (PLAYER_RADIUS + thing.radius) shl 16) continue
            if (kotlin.math.abs(zRaw - thing.zRaw) > (48 shl 16)) continue
            if (applyPickup(def)) {
                thing.phase = ThingPhase.REMOVED
                itemCount++
                pickupFlashTics = 6
                hudMessage = def.name.uppercase()
                hudMessageTics = 105
                events += Event.PickupTaken(thing.type, def.name)
                if (def.pickupKind == PickupKind.KEY) {
                    checkDirectorTrigger(DirectorTrigger.KEY_ACQUIRED, "key-${def.pickupKey}")
                }
            }
        }
        // Secret sectors.
        val sector = playerSector
        if (sector >= 0 && sectors[sector].special == 9 && secretsFound.add(sector)) {
            secretCount++
            events += Event.SecretFound(sector)
        }
    }

    private fun applyPickup(def: ThingDefinition): Boolean {
        return when (def.pickupKind) {
            PickupKind.HEALTH -> {
                val cap = if (def.pickupAmount >= 100) 200 else if (def.pickupAmount == 1) 200 else 100
                if (health >= cap) false
                else { health = minOf(cap, health + def.pickupAmount); true }
            }
            PickupKind.ARMOR -> {
                when {
                    def.pickupAmount >= 200 -> {
                        if (armor >= 200 && armorType == 2) false
                        else { armor = 200; armorType = 2; true }
                    }
                    def.pickupAmount >= 100 -> {
                        if (armor >= 100) false
                        else { armor = 100; armorType = 1; true }
                    }
                    else -> {
                        if (armor >= 200) false
                        else {
                            armor = minOf(200, armor + def.pickupAmount)
                            if (armorType == 0) armorType = 1
                            true
                        }
                    }
                }
            }
            PickupKind.AMMO -> {
                val cap = ammoCap(def.pickupAmmo)
                val current = ammo[def.pickupAmmo] ?: 0
                if (current >= cap) false
                else { ammo[def.pickupAmmo] = minOf(cap, current + def.pickupAmount); true }
            }
            PickupKind.WEAPON -> {
                val weaponId = def.pickupWeapon ?: return false
                val isNew = ownedWeapons.add(weaponId)
                if (def.pickupAmmo != AmmoType.NONE) {
                    val cap = ammoCap(def.pickupAmmo)
                    ammo[def.pickupAmmo] = minOf(cap, (ammo[def.pickupAmmo] ?: 0) + def.pickupAmount)
                }
                if (isNew) { currentWeapon = weaponId; weaponRaiseTics = 7 }
                true
            }
            PickupKind.KEY -> {
                val key = def.pickupKey ?: return false
                keysHeld.add(key)
            }
            PickupKind.BACKPACK -> {
                val wasBackpack = backpack
                backpack = true
                ammo[AmmoType.BULLETS] = minOf(ammoCap(AmmoType.BULLETS), (ammo[AmmoType.BULLETS] ?: 0) + 10)
                ammo[AmmoType.SHELLS] = minOf(ammoCap(AmmoType.SHELLS), (ammo[AmmoType.SHELLS] ?: 0) + 4)
                ammo[AmmoType.ROCKETS] = minOf(ammoCap(AmmoType.ROCKETS), (ammo[AmmoType.ROCKETS] ?: 0) + 1)
                ammo[AmmoType.CELLS] = minOf(ammoCap(AmmoType.CELLS), (ammo[AmmoType.CELLS] ?: 0) + 20)
                !wasBackpack
            }
            PickupKind.POWERUP -> {
                when (def.pickupPowerup) {
                    "megasphere" -> { health = 200; armor = 200; armorType = 2 }
                    "berserk" -> {
                        health = maxOf(health, 100)
                        currentWeapon = "fist"; weaponRaiseTics = 7
                        powerupTics["berserk"] = Int.MAX_VALUE / 2
                    }
                    "invulnerability" -> powerupTics["invulnerability"] = 30 * 35
                    "invisibility" -> powerupTics["invisibility"] = 60 * 35
                    "radsuit" -> powerupTics["radsuit"] = 60 * 35
                    "lightamp" -> powerupTics["lightamp"] = 120 * 35
                    "automap" -> powerupTics["automap"] = Int.MAX_VALUE / 2
                    else -> return false
                }
                true
            }
            PickupKind.NONE -> false
        }
    }

    private fun updatePowerupsAndFloor() {
        val expired = mutableListOf<String>()
        for ((name, tics) in powerupTics) {
            if (tics < Int.MAX_VALUE / 4) {
                if (tics <= 1) expired += name else powerupTics[name] = tics - 1
            }
        }
        expired.forEach { powerupTics.remove(it) }
        // Damaging floors: documented percents applied as points every
        // 32 tics (approximation); radsuit/invulnerability protect.
        val percent = playerSectorDamagePercent
        if (percent > 0 && onGround && tic % 32 == 0 &&
            !powerupTics.containsKey("radsuit")
        ) {
            damagePlayer(percent, -1)
        }
    }

    // ---- Director (M3-7) ----
    val directorActive: Boolean
        get() = profile == EngineProfile.SOVEREIGN_EXTENDED && settings.mode.directorEnabled

    private fun checkDirectorTriggers() {
        if (!directorActive) return
        val total = totalMonsters
        if (total > 0) {
            for (fraction in listOf(25, 50, 75)) {
                if (killCount * 100 >= total * fraction) {
                    checkDirectorTrigger(DirectorTrigger.KILL_FRACTION, "kill-$fraction")
                }
            }
        }
        val sector = playerSector
        if (sector >= 0 && sector != lastPlayerSector) {
            lastPlayerSector = sector
            // Area trigger fires on entering a tagged sector (prototype).
            if (sectors[sector].tag != 0) {
                checkDirectorTrigger(DirectorTrigger.AREA_ENTERED, "area-${sectors[sector].tag}")
            }
        }
    }

    private fun checkDirectorTrigger(trigger: DirectorTrigger, key: String) {
        if (!directorActive) return
        if (!directorTriggersFired.add(key)) return
        val power = DirectorMath.powerScore(health, armor, ownedWeapons.size, ammo, backpack)
        val baseline = DirectorMath.baselineThreat(placedMonsterCosts)
        val budget = dev.sovereign.nodesengine.core.DirectorBudget.compute(power, baseline)
        val dominant = ammo.entries.maxByOrNull { it.value }?.key ?: AmmoType.NONE
        val director = PrototypeDirector(
            hellEscalates = settings.hellEscalates,
            dominantAmmo = dominant,
        )
        val seed = (rngPlaysim.state.toLong() shl 32) or (tic.toLong() and 0xFFFFFFFFL)
        val decisions = director.plan(
            seed, budget, chapterIndex,
            registries.things.all(), directorAnchors,
        ).map { it.copy(trigger = trigger) }
        var spawned = 0
        for (decision in decisions) {
            val thing = spawnMonster(
                decision.thing.editorNumber,
                decision.anchor.x shl 16, decision.anchor.y shl 16,
                elite = decision.eliteGraft, split = false,
            ) ?: continue
            thing.targetId = -2
            thing.phase = ThingPhase.CHASE
            directorDecisions += decision
            spawned++
        }
        if (spawned > 0) events += Event.DirectorWave(trigger, spawned)
    }

    private fun solidRadius(type: Int): Int {
        registries.things[ThingId(type)]?.let { return it.radius }
        return Markers.DECORATION_RADII[type] ?: 0
    }

    private fun isqrt(value: Long): Long {
        if (value <= 0) return 0
        var root = kotlin.math.sqrt(value.toDouble()).toLong()
        while ((root + 1) * (root + 1) <= value) root++
        while (root * root > value) root--
        return root
    }

    // Marker amounts for special mover modes (registry data conventions).
    private object Markers {
        const val PERPETUAL = -9999
        const val STOP = -9998

        /** Documented animated flat/texture sequences (subset; frame
         *  names from DoomWiki animation tables). */
        val ANIMATIONS: Map<String, List<String>> = buildMap {
            fun seq(vararg names: String) {
                val list = names.toList()
                for (name in names) put(name, list)
            }
            seq("NUKAGE1", "NUKAGE2", "NUKAGE3")
            seq("FWATER1", "FWATER2", "FWATER3", "FWATER4")
            seq("SWATER1", "SWATER2", "SWATER3", "SWATER4")
            seq("LAVA1", "LAVA2", "LAVA3", "LAVA4")
            seq("BLOOD1", "BLOOD2", "BLOOD3")
            seq("RROCK05", "RROCK06", "RROCK07", "RROCK08")
            seq("SLIME01", "SLIME02", "SLIME03", "SLIME04")
            seq("SLIME05", "SLIME06", "SLIME07", "SLIME08")
            seq("BFALL1", "BFALL2", "BFALL3", "BFALL4")
            seq("SFALL1", "SFALL2", "SFALL3", "SFALL4")
            seq("WFALL1", "WFALL2", "WFALL3", "WFALL4")
            seq("DBRAIN1", "DBRAIN2", "DBRAIN3", "DBRAIN4")
            seq("FIREBLU1", "FIREBLU2")
            seq("FIRELAV3", "FIRELAVA")
            seq("FIREMAG1", "FIREMAG2", "FIREMAG3")
            seq("FIREWALA", "FIREWALB", "FIREWALL")
            seq("GSTFONT1", "GSTFONT2", "GSTFONT3")
            seq("ROCKRED1", "ROCKRED2", "ROCKRED3")
            seq("SLADRIP1", "SLADRIP2", "SLADRIP3")
            seq("BLODGR1", "BLODGR2", "BLODGR3", "BLODGR4")
            seq("BLODRIP1", "BLODRIP2", "BLODRIP3", "BLODRIP4")
        }

        /** Documented radii for solid decorations (subset). */
        val DECORATION_RADII = mapOf(
            2035 to 10, 48 to 16, 30 to 16, 31 to 16, 32 to 16, 33 to 16,
            34 to 16, 35 to 16, 36 to 16, 37 to 16, 43 to 16, 44 to 16,
            45 to 16, 46 to 16, 47 to 16, 54 to 32, 55 to 16, 56 to 16,
            57 to 16, 2028 to 16, 53 to 16, 59 to 16, 60 to 16, 61 to 16,
            62 to 16, 63 to 16, 70 to 16, 73 to 16, 74 to 16, 75 to 16,
            76 to 16, 77 to 16, 78 to 16, 79 to 16, 80 to 16, 81 to 16,
            82 to 16, 83 to 16, 85 to 16, 86 to 16,
        )
    }
}
