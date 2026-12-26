package testplayer

import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveResult
import java.io.File

/**
 * Plays the recorded walk, saves in every room of every join and every so many tics, loads each save
 * into a new game and runs that beside the original with the same input for 1,050 tics (30 seconds).
 */
fun saves(ask: Ask): Boolean {
    val w = Common.wad(ask.wads); val facts = Facts.of(w, ask.map); val map = Common.noMonsters(Common.map(w, ask.map), facts)
    val route = Route.load(File(ask.out, "route.txt"), ask.map, map.linedefs.size)
    val every = ask.number("every") ?: if (facts == null) 350 else 0
    if (every < 0) throw Stop("every needs a number of tics above 0")
    class Copy(val name: String, val game: Replay, var left: Int = 1050, var differs: Int = -1)
    val original = Replay(Common.sim(map, facts = facts), facts, route); val copies = ArrayList<Copy>(); val rooms = HashSet<String>()
    var made = 0; var bad = 0; var moving = 0
    File(ask.out, "saves.txt").printWriter().use { log ->
        fun finish(c: Copy) { if (c.differs >= 0) bad++
            log.println("${c.name}: ${if (c.differs < 0) "the same as the original for ${1050 - c.left} tics" else "DIFFERENT from tic ${c.differs}"}") }
        while (original.left > 1) {
            original.next()
            for (c in copies) { c.game.next(); c.left--; if (c.differs < 0 && c.game.sim.stateHash() != original.sim.stateHash()) c.differs = original.tic }
            copies.filter { it.left == 0 }.forEach { finish(it); copies.remove(it) }
            val sector = original.sim.playerSector; val join = facts?.joinOf(sector)
            val name = when {
                join != null && rooms.add("${join.name} ${join.rooms[sector] ?: sector}") -> "${join.name} ${join.rooms[sector] ?: "sector $sector"}, tic ${original.tic}"
                every > 0 && original.tic % every == 0 -> "sector $sector, tic ${original.tic}"
                else -> continue
            }
            made++
            val inMotion = original.sim.snapshot().movers.size; if (inMotion > 0) moving++
            val bytes = SaveCodec.encode(SaveCodec.capture(original.sim, GameStateMachine())); val copy = Common.sim(map, facts = facts)
            val fault = when (val d = SaveCodec.decode(bytes)) { is SaveResult.Ok -> SaveCodec.apply(d.save, copy); is SaveResult.Err -> d.error }
            if (fault != null) { bad++; log.println("$name: does not load: $fault"); continue }
            copies += Copy("$name, ${bytes.size} bytes, $inMotion moving", original.on(copy), differs = if (copy.stateHash() == original.sim.stateHash()) -1 else original.tic)
        }
        copies.forEach { finish(it) }
        val sum = "saves: $made made, $moving of them while something moved, $bad bad"; log.println(sum); println(sum)
        if (made == 0) println("no save was made: this map has no joins on the route, so give every=350 or the like")
    }
    return made > 0 && bad == 0
}
