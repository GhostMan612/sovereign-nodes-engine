package testplayer

import java.io.File
import kotlin.math.hypot
import kotlin.math.max

/**
 * Joined maps only. Plays the map as `walk` does, but on entering each next map it turns round: back through the
 * join to where it was about four seconds before the exit, or as near to it as the old map's own locks allow, ten
 * seconds' wait so every door that wants to shut has shut, and forward again, twice. A join that lets the player in
 * but not out again shows up here and nowhere else.
 */
fun back(ask: Ask): Boolean {
    val w = Common.wad(ask.wads); val classic = ask.has("classic")
    val facts = Facts.of(w, ask.map) ?: throw Stop("${ask.map} is not a joined map: there is no join to go back through")
    val map = Common.noMonsters(Common.map(w, ask.map), facts)
    val sim = Common.sim(map, classic, facts = facts); val keepKeys = ask.has("keepkeys"); val limit = ask.number("maxtics") ?: 200000
    return File(ask.out, if (classic) "back-classic.txt" else "back.txt").printWriter().use { log ->
        fun both(s: String) { log.println(s); println(s) }
        val secretExits = map.linedefs.indices.filter { map.linedefs[it].special in setOf(51, 124) }
        val bot = Bot(sim, map, (secretExits + facts.joins.map { it.entryLine }).toSet(), facts.joins.flatMap { it.exitLines }.toSet(), log::println, ask.has("verbose"), facts)

        class Spot(val x: Double, val y: Double, val map: String?)
        class Entered : RuntimeException()
        val trail = ArrayList<Spot>(); val first = LinkedHashMap<String, Int>(); var turned = 1
        bot.onTic = {
            val here = facts.mapOf(sim.playerSector)?.name
            trail += Spot(sim.xUnits, sim.yUnits, here)
            if (here != null && here !in first) {
                first[here] = trail.size - 1
                if (!keepKeys) Rules.clearKeys(sim)
                if (first.size > 1) throw Entered()                 // stops the ordinary walk right there
            }
        }
        fun at() = "${sim.xUnits.toInt()},${sim.yUnits.toInt()} in ${facts.mapOf(sim.playerSector)?.name ?: "the join ${facts.joinOf(sim.playerSector)?.name}"}"
        fun go(to: Spot): Boolean {
            repeat(3) {
                bot.jumped = false
                if (!bot.flood()) { bot.settle(20); return@repeat }
                if (bot.reach(to.x, to.y) == null) return false
                if (bot.follow(bot.path(bot.snap(to.x), bot.snap(to.y)))) return true
                bot.settle(35)
            }
            return hypot(sim.xUnits - to.x, sim.yUnits - to.y) < 24
        }

        var good = true; var empty = 0
        while (!sim.levelComplete && bot.cmds.size < limit && empty < 25) {
            val n = bot.cmds.size
            try { bot.play(n + 1) } catch (e: Entered) { }
            if (bot.cmds.size == n) empty++ else if (sim.levelComplete) break
            while (first.size > turned) {
                val from = first.keys.elementAt(turned - 1); val to = first.keys.elementAt(turned); turned++
                val entered = first[to]!!; val left = (entered downTo 0).first { trail[it].map == from }
                bot.settle(20); val here = trail.last(); val said = ArrayList<String>(); bot.flood()
                val wanted = max(0, left - 140); val spot = (wanted..left).firstOrNull { bot.reach(trail[it].x, trail[it].y) != null }
                val there = trail[spot ?: left]
                if (spot != null && spot > wanted) both("$from shuts a door of its own behind the player, or asks for a key that is gone now: " +
                    "going back ends at ${there.x.toInt()},${there.y.toInt()}, ${left - spot} of ${left - wanted} tics into it")
                for (round in 1..2) {
                    if (!go(there)) { said += "BACK BLOCKED at ${at()}"; good = false; break }
                    said += "back"; bot.settle(350)
                    if (!go(here)) { said += "FORWARD BLOCKED at ${at()}"; good = false; break }
                    said += "forward"
                }
                both("$from and $to: ${said.joinToString(", ")}")
            }
        }
        val all = turned == facts.maps.size
        both("${if (good && all && sim.levelComplete) "BOTH WAYS" else "NOT BOTH WAYS"} ${ask.map}: ${turned - 1} of ${facts.maps.size - 1} joins walked, " +
            "exit reached ${sim.levelComplete}, ${bot.cmds.size} tics, ends at ${at()}")
        good && all && sim.levelComplete
    }
}
