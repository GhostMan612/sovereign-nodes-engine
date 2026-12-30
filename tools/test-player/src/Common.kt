package testplayer

import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.Id24Result
import dev.sovereign.nodesengine.core.JsonParser
import dev.sovereign.nodesengine.core.JsonValue
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.UmapInfoMap
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.tools.Walk
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.WadFile
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.File
import kotlin.math.hypot

/** Something the caller has to put right. Shown as one line, without a stack trace. */
class Stop(message: String) : Exception(message)

/** WADs, maps and simulators, and the two engine internals the checks need. */
object Common {
    fun wad(paths: List<String>): WadFile = WadParser.merge(paths.map {
        if (!File(it).isFile) throw Stop("no such WAD: $it")
        when (val r = WadParser.parse(File(it).readBytes())) {
            is WadResult.Ok -> r.wad
            is WadResult.Err -> throw Stop("$it can't be read as a WAD: ${r.error}")
        }
    })

    fun map(w: WadFile, name: String): MapData = when (val r = MapLoader.load(w, name)) {
        is MapResult.Ok -> r.map
        is MapResult.Err -> throw Stop("map $name can't be loaded from the WADs given: ${r.error}")
    }

    val registries by lazy { Walk.registries() }

    private fun isMonster(type: Int) = registries.things[ThingId(type)]?.monster == true

    /** The map without its monsters. A boss that a level waits for stays: without it nothing opens the way out. */
    fun noMonsters(m: MapData, facts: Facts? = null): MapData {
        val home = Rules.bossHomes(m, facts)
        val things: List<Thing> = m.things.filter { !isMonster(it.type) || home(it.x, it.y)?.let { l -> Rules.BOSS[l] == it.type } == true }
        return MapData(m.name, things, m.linedefs, m.sidedefs, m.vertexes, m.segs, m.subsectors, m.nodes,
            m.sectors, m.rejectSize, m.blockmap, m.reject)
    }

    /** A new game on the map. Same random seed every time, so the same input gives the same game. */
    fun sim(m: MapData, classic: Boolean = false, skill: Int = 4, facts: Facts? = null, umapInfo: UmapInfoMap? = null) = Simulator(
        m, registries, 42, skill,
        if (classic) EngineProfile.VANILLA_STRICT else EngineProfile.SOVEREIGN_EXTENDED,
        compatLevel = if (classic) CompatLevel.BOOM else CompatLevel.ID24,
        umapInfo = umapInfo,
        bossRegions = facts?.maps.orEmpty().map { Simulator.BossRegion(it.name, it.sector0 until it.sector1, it.tagBase) })

    /** The engine keeps these two private. A rename there stops the tools here, with a line that says so. */
    private val specials = Simulator::class.java.declaredFields.firstOrNull { it.name == "lineSpecials" }
        ?.also { it.isAccessible = true }
    private val activate = Simulator::class.java.declaredMethods.firstOrNull { it.name == "activate" && it.parameterCount == 3 }
        ?.also { it.isAccessible = true }

    /** What every line does right now. Lines that work once drop to 0 after use. */
    fun lineSpecials(s: Simulator): IntArray = (specials ?: throw Stop(
        "Simulator.lineSpecials is gone or renamed in this engine: fix src/Common.kt")).get(s) as IntArray

    /** Works a line as if the player had, wherever the player stands. */
    fun activate(s: Simulator, line: Int, def: LinedefSpecial) {
        (activate ?: throw Stop("Simulator.activate(line, special, actor) is gone or changed in this engine: fix src/Common.kt"))
            .invoke(s, line, def, null)
    }
}

/** One original map inside a joined map. Sector and line ranges: first included, last not. [reshaped]: rooms, numbered as in the
 *  original, whose floor the plan put at another height. */
class Origin(
    val name: String, val sector0: Int, val sector1: Int, val line0: Int,
    private val offsetX: Int, private val offsetY: Int, val turn: Int, val raise: Int, val tagBase: Int,
    private val islands: Map<Int, Pair<Int, Int>> = emptyMap(), val reshaped: Set<Int> = emptySet(),
) {
    /** Where a point of the original map, in 1/65536 units, lies in the joined map. Rooms only a teleporter reaches may have
     *  been moved on their own, so [sector], the room of the original map the point lies in, counts too. */
    fun moved(x0: Int, y0: Int, sector: Int): Pair<Int, Int> {
        val (dx, dy) = islands[sector] ?: (0 to 0); val x = x0 + (dx shl 16); val y = y0 + (dy shl 16)
        return when (turn) {
            90 -> (offsetX shl 16) - y to (offsetY shl 16) + x
            180 -> (offsetX shl 16) - x to (offsetY shl 16) - y
            270 -> (offsetX shl 16) + y to (offsetY shl 16) - x
            else -> (offsetX shl 16) + x to (offsetY shl 16) + y
        }
    }
}

/** A wall across a map's own corridor, inside a join. It opens with that map's own switch, so it carries that map's number. */
class Gate(val sector: Int, val map: String, val tag: Int)

/** The rooms and numbers between two maps. [exitLines] are the lines of the old exit, which open the way now. */
class Join(
    val name: String, val sector0: Int, val sector1: Int, val tags: Set<Int>, val rooms: Map<Int, String>,
    val entryLine: Int, val exitLines: List<Int>, val gates: List<Gate>,
) {
    operator fun contains(sector: Int) = sector in sector0 until sector1
}

/** What build_operation.py wrote into a joined map: which part is which map. Null for an ordinary map. */
class Facts(val lump: String, val maps: List<Origin>, val joins: List<Join>) {
    fun mapOf(sector: Int) = maps.firstOrNull { sector in it.sector0 until it.sector1 }
    fun joinOf(sector: Int) = joins.firstOrNull { sector in it }
    val joinTags: Set<Int> = joins.flatMap { it.tags }.toSet()

    companion object {
        /** Lumps OPSEAMS, OPSEAM2, OPSEAM3 and so on. The one that names this map counts. */
        fun of(w: WadFile, map: String): Facts? = w.lumps.filter { it.name.startsWith("OPSEAM") }.mapNotNull { lump ->
            val root = (JsonParser.parse(lump.data) as? Id24Result.Ok)?.value as? JsonValue.Obj
                ?: throw Stop("lump ${lump.name} is not readable JSON")
            if (root.text("map") == map) read(lump.name, root) else null
        }.lastOrNull()

        private fun read(lump: String, root: JsonValue.Obj) = Facts(lump,
            root.list("maps").map { v -> val m = v as JsonValue.Obj
                val sectors = m.ints("sectors"); val offset = m.ints("offset")
                Origin(m.text("map"), sectors[0], sectors[1], m.ints("lines")[0], offset[0], offset[1], m.int("turn"), m.int("raise"), m.int("tag_base"),
                    m.maybe("islands").flatMap { i -> val by = (i as JsonValue.Obj).ints("by"); i.ints("sectors").map { it to (by[0] to by[1]) } }.toMap(),
                    ((m.fields["scenery"] as? JsonValue.Obj)?.numbers("floors")?.keys.orEmpty()).map { it.toInt() }.toSet()) },
            root.list("joins").map { v -> val j = v as JsonValue.Obj; val sectors = j.ints("sectors")
                Join(j.text("name"), sectors[0], sectors[1], j.numbers("tags").values.toSet(),
                    j.numbers("rooms").entries.associate { it.value to it.key.substringBefore(".") }, j.int("entry_line"),
                    listOf(j.int("switch_line")) + j.maybe("also_switch_lines").map { (it as JsonValue.Num).value.toInt() },
                    j.maybe("gates").map { g -> Gate((g as JsonValue.Obj).int("sector"), g.text("map"), g.int("tag")) }) })

        private fun JsonValue.Obj.text(k: String) = (fields[k] as? JsonValue.Str)?.value ?: throw Stop("the facts lump has no text \"$k\"")
        private fun JsonValue.Obj.list(k: String) = (fields[k] as? JsonValue.Arr)?.items ?: throw Stop("the facts lump has no list \"$k\"")
        private fun JsonValue.Obj.maybe(k: String) = (fields[k] as? JsonValue.Arr)?.items.orEmpty()
        private fun JsonValue.Obj.int(k: String) = (fields[k] as? JsonValue.Num)?.value?.toInt() ?: throw Stop("the facts lump has no number \"$k\"")
        private fun JsonValue.Obj.ints(k: String) = list(k).map { (it as JsonValue.Num).value.toInt() }
        private fun JsonValue.Obj.numbers(k: String): Map<String, Int> = (fields[k] as? JsonValue.Obj)?.fields.orEmpty()
            .mapNotNull { (n, v) -> (v as? JsonValue.Num)?.let { n to it.value.toInt() } }.toMap()
    }
}

/** The input of a finished walk, one line a tic: forward, side, turn, buttons. */
class Route(val header: String, val cmds: List<TicCmd>) {
    fun save(f: File) = f.writeText((listOf(header) + cmds.map { "${it.forward} ${it.side} ${it.turn} ${it.buttons}" }).joinToString("\n") + "\n")

    companion object {
        fun header(map: String, lines: Int) = "# test-player route 1 map=$map lines=$lines"

        fun load(f: File, map: String, lines: Int): Route {
            if (!f.isFile) throw Stop("no route yet: run the walk for $map first (without monsters, without classic). Looked for $f")
            val all = f.readLines(); val want = header(map, lines)
            if (all.firstOrNull() != want) throw Stop("$f belongs to another map or an older build of it: run the walk for $map again")
            return Route(want, all.drop(1).filter { it.isNotBlank() }.map { l -> val p = l.split(" ").map { it.toInt() }; TicCmd(p[0], p[1], p[2], p[3]) })
        }
    }
}

/** Plays a route again. Keys are cleared on entering each map of a joined map, as the app's host does. */
class Replay(val sim: Simulator, private val facts: Facts?, val route: Route) {
    var tic = 0
    private var current = ""
    private val seen = HashSet<String>()
    val left get() = route.cmds.size - tic

    fun next() {
        Rules.protect(sim)
        sim.tick(route.cmds[tic++])
        Rules.fight(sim, facts)
        val o = facts?.mapOf(sim.playerSector) ?: return
        if (o.name != current) { current = o.name; if (seen.add(o.name)) Rules.clearKeys(sim) }
    }

    /** The same point of the same route, on another copy of the game. */
    fun on(other: Simulator) = Replay(other, facts, route).also { it.tic = tic; it.current = current; it.seen.addAll(seen) }
}

object Rules {
    /** The test player can't be hurt. It shows that the way is open, not how hard it is. */
    fun protect(s: Simulator) { s.powerupTics["invulnerability"] = 99999; s.powerupTics["radsuit"] = 99999 }
    fun clearKeys(s: Simulator) { s.keysHeld.clear(); s.keyKindsHeld.clear() }

    /** The levels that go on only when the last of their bosses is dead, and which monster that is. */
    val BOSS = mapOf("E1M8" to 3003, "E2M8" to 16, "E3M8" to 7, "E4M6" to 16, "E4M8" to 7)
    /** From this near, in plain sight, the player wins the fight. */
    const val FIGHT = 384

    /** Which boss level a point lies in: the map itself, or the part of a joined map that was one. */
    fun bossHomes(m: MapData, facts: Facts?): (Int, Int) -> String? {
        if (facts == null) return { _, _ -> m.name.takeIf { it in BOSS } }
        if (facts.maps.none { it.name in BOSS }) return { _, _ -> null }
        val probe = Common.sim(m)
        return { x, y -> facts.mapOf(probe.sectorIndexAt(x shl 16, y shl 16))?.name?.takeIf { it in BOSS } }
    }
    fun bosses(s: Simulator, facts: Facts?) = s.things.filter { t -> t.alive && t.isMonster && t.type in BOSS.values &&
        BOSS[if (facts == null) s.map.name else facts.mapOf(s.sectorIndexAt(t.spawnXRaw, t.spawnYRaw))?.name] == t.type }
    fun sees(s: Simulator, t: Simulator.ThingState, x: Int, y: Int, z: Int) =
        s.lineOfSight(x, y, z + (41 shl 16), t.xRaw, t.yRaw, t.zRaw + (41 shl 16))

    /** Stands in for the player's own shooting: a boss the level waits for falls when the player has come near and sees it. */
    fun fight(s: Simulator, facts: Facts?) {
        for (t in bosses(s, facts)) if (hypot((t.xRaw - s.xRaw) / 65536.0, (t.yRaw - s.yRaw) / 65536.0) < FIGHT &&
            sees(s, t, s.xRaw, s.yRaw, s.zRaw)) s.damageThing(t, 100000, -2)
    }
}
