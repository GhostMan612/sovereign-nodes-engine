package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.KeyColor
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
 * Deterministic walkable playsim (M2-1..M2-5): 35 tics/sec, fixed-point
 * player physics, BLOCKMAP-accelerated collision, registry-driven line
 * specials (doors/lifts/floors/ceilings/teleports/exits), sector light
 * specials, animated flats/textures, scrolling walls.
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
    seed: Int = 1,
    skill: Int = 4,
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
    }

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
        var xRaw: Int, var yRaw: Int, val angleDegrees: Int,
        val type: Int, val flags: Int, val radius: Int, val solid: Boolean,
    )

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

    val things: List<ThingState> = map.things
        .filter { thing ->
            if (thing.type in setOf(1, 2, 3, 4, 11)) return@filter false
            if (thing.flags and 0x10 != 0) return@filter false // not in single player
            val skillBit = when (skill) { 1, 2 -> 0x01; 3 -> 0x02; else -> 0x04 }
            thing.flags and skillBit != 0 || thing.flags and 0x07 == 0
        }
        .map { thing ->
            val radius = solidRadius(thing.type)
            ThingState(
                thing.x shl 16, thing.y shl 16, thing.angle, thing.type, thing.flags,
                radius, radius > 0,
            )
        }

    var tic: Int = 0
        private set
    val rngPlaysim = DeterministicRng(seed)
    val rngCosmetic = DeterministicRng(seed xor 0x5DEECE66)
    val events = mutableListOf<Event>()
    val keysHeld = mutableSetOf<KeyColor>()
    var levelComplete: Boolean = false
        private set
    var secretExit: Boolean = false
        private set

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

        updateMovers()
        updateSectorLights()
        updateAnimation()
        updateVertical()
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
            if (!thing.solid) continue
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
        for (lineIndex in linesNear(xRaw, yRaw, xRaw, yRaw)) {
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
            return
        }
        if (def.waitTics < 0 && state.ceilRaw >= openTarget) return // already open, stays
        addMover(Mover(sector, true, openTarget, def.speedRaw, def.waitTics,
            if (def.waitTics >= 0) state.floorRaw else null, isDoor = true))
    }

    private fun startLift(sector: Int, def: LinedefSpecial) {
        val state = sectors[sector]
        if (movers.any { it.sector == sector && !it.ceiling }) return
        val lowestNeighborFloor = neighborSectors(sector)
            .minOfOrNull { sectors[it].floorRaw } ?: state.floorRaw
        addMover(Mover(sector, false, lowestNeighborFloor, def.speedRaw,
            if (def.waitTics >= 0) def.waitTics else 105, state.floorRaw))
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
                        mover.targetRaw = back
                        mover.waitTics = if (mover.repeat) 0 else -1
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
        things.map { Thing(it.xRaw shr 16, it.yRaw shr 16, it.angleDegrees, it.type, it.flags) },
        map.linedefs,
        sides.mapIndexed { i, side ->
            Sidedef(side.xOffset, side.yOffset, side.upper, side.lower, side.middle, side.sector)
        },
        map.vertexes, map.segs, map.subsectors, map.nodes,
        sectors.map {
            Sector(it.floorRaw shr 16, it.ceilRaw shr 16, it.floorFlat, it.ceilFlat,
                it.light, it.special, it.tag)
        },
        map.rejectSize, map.blockmap,
    )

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
        for (sector in sectors) { put(sector.floorRaw); put(sector.ceilRaw); put(sector.light) }
        for (mover in movers) { put(mover.sector); put(mover.targetRaw); put(mover.waiting) }
        return digest.digest().joinToString("") { "%02x".format(it) }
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
