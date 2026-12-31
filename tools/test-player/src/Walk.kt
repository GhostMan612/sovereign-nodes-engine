package testplayer

import dev.sovereign.nodesengine.sim.Simulator
import java.io.File
import kotlin.math.hypot

/** Plays the map from its start to its exit. True when the exit was reached, through every map of a joined map.
 *  Some places can't be left again, and a player who drops into one too early is stuck there for good: after such an
 *  end it plays the map once more from the start and leaves every drop for last. */
fun walk(ask: Ask): Boolean = walk(ask, false) || walk(ask, true)

private fun walk(ask: Ask, wary: Boolean): Boolean {
    val w = Common.wad(ask.wads); val raw = Common.map(w, ask.map); val facts = Facts.of(w, ask.map)
    val monsters = ask.has("monsters"); val classic = ask.has("classic"); val keepKeys = ask.has("keepkeys")
    val map = if (monsters) raw else Common.noMonsters(raw, facts)
    val sim = Common.sim(map, classic, facts = facts)
    val kind = listOfNotNull("walk", "monsters".takeIf { monsters }, "classic".takeIf { classic }, "keepkeys".takeIf { keepKeys }).joinToString("-")
    val logFile = File(ask.out, "$kind.txt")
    val ok = java.io.FileWriter(logFile, wary).let { java.io.PrintWriter(it) }.use { log ->
        fun both(s: String) { log.println(s); println(s) }
        if (wary) both("once more from the start, with drops that can't be climbed back left for last")
        // the lines that open the way into the next map come first; secret exits are left alone
        val onward = facts?.joins.orEmpty().flatMap { it.exitLines }.toSet()
        val secretExits = map.linedefs.indices.filter { map.linedefs[it].special in setOf(51, 124) }.toSet()
        // the line on the far side of a join only holds the door open for the way back; it is not a way forward
        val wayBack = facts?.joins.orEmpty().map { it.entryLine }.toSet()
        val bot = Bot(sim, map, secretExits + wayBack, onward, log::println, ask.has("verbose"), facts, wary = wary)

        var current = ""; val entered = LinkedHashMap<String, Int>(); val early = ArrayList<String>(); var event = 0; var cleared = 0
        fun mapAt(x: Int, y: Int) = facts?.mapOf(sim.sectorIndexAt(x, y))?.name
        bot.onTic = {
            val here = facts?.mapOf(sim.playerSector)?.name
            if (here != null && here != current) {
                current = here
                log.println("== tic ${bot.cmds.size}: ${if (here in entered) "back in" else "entered"} $here with keys ${sim.keysHeld}")
                if (here !in entered) { entered[here] = bot.cmds.size; if (!keepKeys) Rules.clearKeys(sim) }
            }
            while (event < sim.events.size) {
                val e = sim.events[event++]
                if (e is Simulator.Event.MonsterWoke) sim.things.first { it.id == e.thingId }.let { t ->
                    val home = mapAt(t.xRaw, t.yRaw); if (home != null && home !in entered) early += "tic ${bot.cmds.size}: ${t.definition?.name} in $home" }
            }
            // stands in for a player who shoots: clears what stands in the way, nothing further off. From inside a join that
            // can be something in the next map's doorway
            val inJoin = mapAt(sim.xRaw, sim.yRaw) == null
            if (monsters) for (t in sim.things.toList()) if (t.isMonster && t.alive &&
                hypot((t.xRaw - sim.xRaw) / 65536.0, (t.yRaw - sim.yRaw) / 65536.0) < 110 && mapAt(t.xRaw, t.yRaw).let { it == null || it == current || inJoin }
            ) { sim.damageThing(t, 10000, -2); cleared++ }
        }

        val done = bot.play(ask.number("maxtics") ?: 200000); val all = facts == null || facts.maps.all { it.name in entered }
        both("${if (done && all) "FINISHED" else "NOT FINISHED"} ${ask.map}: ${bot.cmds.size} tics, ${bot.cmds.size / 35} s of game time, " +
            "at ${sim.xUnits.toInt()},${sim.yUnits.toInt()}, keys ${sim.keysHeld}")
        if (facts != null) both("route: " + entered.entries.joinToString(" > ") { "${it.key} at ${it.value}" })
        if (monsters) both("monsters: ${sim.totalMonsters}, cleared $cleared, woke before their map was entered: ${early.size}${early.take(5).joinToString("") { "\n  $it" }}")
        if (!done) both("where it stopped, and what it still tried: see the end of $logFile")
        if (done && all && !monsters && !classic && !keepKeys)
            Route(Route.header(ask.map, map.linedefs.size), bot.cmds).save(File(ask.out, "route.txt"))
        done && all
    }
    return ok
}
