package testplayer

import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import java.io.File

/**
 * Joined maps only. Works every line of every original map by itself, once in the original map and once in the
 * joined map, and compares every floor and ceiling as they move. Nothing outside the line's own map may move.
 */
fun switches(ask: Ask): Boolean {
    val w = Common.wad(ask.wads); val classic = ask.has("classic")
    val facts = Facts.of(w, ask.map) ?: throw Stop("${ask.map} is not a joined map: this check compares a joined map with the maps it was made from")
    val joined = Common.noMonsters(Common.map(w, ask.map))
    class Count { var lines = 0; var numbered = 0; var teleporters = 0; var landed = 0; var nowhere = 0 }
    val counts = LinkedHashMap<String, Count>(); val kinds = LinkedHashMap<String, Int>(); val faults = ArrayList<String>(); val changed = ArrayList<String>()
    var same = 0; var moved = 0; var gateUses = 0; var gatesOpened = 0

    for (origin in facts.maps) {
        val own = Common.noMonsters(Common.map(w, origin.name)); val count = counts.getOrPut(origin.name) { Count() }
        for ((i, line) in own.linedefs.withIndex()) {
            if (line.special == 0) continue
            val a = Common.sim(own, classic); val b = Common.sim(joined, classic); val def = a.resolveSpecial(line.special) ?: continue
            if (def.kind == SpecialKind.SCROLL || def.kind == SpecialKind.NONE) continue
            for (s in listOf(a, b)) for (k in KeyColor.entries) s.keysHeld.add(k)
            val j = origin.line0 + i; val now = joined.linedefs[j]
            if (now.special != line.special) {                      // an exit that opens the way now, or a line the plan changed
                Common.activate(b, j, b.resolveSpecial(now.special) ?: continue); val t = trace(b, 0, 0, 40, 0)
                changed += "${origin.name} line $i: special ${line.special} is ${now.special} now, ends the level: ${b.levelComplete}, moves " +
                    t.moved.joinToString { "sector $it (${(b.sectors[it].ceilRaw - b.sectors[it].floorRaw) shr 16} high)" }.ifEmpty { "nothing" }
                continue
            }
            val stood = listOf(a, b).map { it.xRaw to it.yRaw }
            Common.activate(a, i, def); Common.activate(b, j, def)
            // some maps have teleporters without a landing pad: they lead nowhere, and have to go on doing so
            val nowhere = def.kind == SpecialKind.TELEPORT && listOf(a, b).map { it.xRaw to it.yRaw } == stood
            val ta = trace(a, 0, origin.sector1 - origin.sector0, 260, 0, origin.reshaped); val tb = trace(b, origin.sector0, origin.sector1 - origin.sector0, 260, origin.raise, origin.reshaped)
            val inside = tb.moved.map { it - origin.sector0 }.filter { it in origin.reshaped }.toSet() == ta.moved.filter { it in origin.reshaped }.toSet()
            // a gate in a join is part of the map whose number it carries
            val gates = facts.joins.flatMap { it.gates }.filter { it.map == origin.name && it.tag == now.tag && now.tag != 0 }.map { it.sector }.toSet()
            val outside = tb.moved.filter { it !in origin.sector0 until origin.sector1 && it !in gates }
            if (gates.isNotEmpty() && ta.moved.isNotEmpty()) { gateUses++; if (tb.moved.containsAll(gates)) gatesOpened++ }
            val place = def.kind != SpecialKind.TELEPORT || nowhere || origin.moved(a.xRaw, a.yRaw, a.playerSector) == (b.xRaw to b.yRaw) &&
                a.zUnits.toInt() + origin.raise == b.zUnits.toInt() && Math.floorMod(a.angleDegrees.toInt() + origin.turn - b.angleDegrees.toInt(), 360) == 0
            val end = a.levelComplete == b.levelComplete && a.secretExit == b.secretExit
            kinds[def.kind.name] = (kinds[def.kind.name] ?: 0) + 1
            count.lines++; if (line.tag != 0) count.numbered++
            if (def.kind == SpecialKind.TELEPORT) { count.teleporters++; if (nowhere) count.nowhere++ else if (place && facts.mapOf(b.playerSector) == origin) count.landed++ }
            if (ta.moved.isNotEmpty()) moved++
            if (ta.heights == tb.heights && inside && outside.isEmpty() && place && end) same++
            else faults += "${origin.name} line $i special ${line.special} tag ${line.tag}: moves ${ta.moved} there and ${tb.moved.map { it - origin.sector0 }} here, " +
                "outside its map $outside, lands right $place, ends the level alike $end"
        }
    }

    // the joins' own lines may move only their own join
    var ownRight = 0; val leaks = ArrayList<String>()
    for ((i, line) in joined.linedefs.withIndex()) {
        if (line.special == 0 || line.tag !in facts.joinTags) continue
        val join = facts.joins.first { line.tag in it.tags }; val s = Common.sim(joined, classic)
        for (opened in listOf(false, true)) {                       // once with the join shut, once with it standing open
            val t = if (opened) Common.sim(joined, classic) else s
            if (opened) { joined.linedefs.indices.firstOrNull { joined.linedefs[it].tag == line.tag && joined.linedefs[it].special !in setOf(0, line.special) }
                ?.let { Common.activate(t, it, t.resolveSpecial(joined.linedefs[it].special)!!) }; repeat(60) { t.tick(TicCmd.EMPTY) } }
            Common.activate(t, i, t.resolveSpecial(line.special) ?: continue)
            val out = trace(t, 0, 0, 80, 0).moved.filter { it !in join }; if (out.isEmpty()) ownRight++ else leaks += "${join.name} line $i moves sectors $out outside its join"
        }
    }

    val landed = counts.values.all { it.landed + it.nowhere == it.teleporters }; val good = faults.isEmpty() && leaks.isEmpty() && landed && gateUses == gatesOpened
    File(ask.out, if (classic) "switches-classic.txt" else "switches.txt").printWriter().use { log ->
        fun both(s: String) { log.println(s); println(s) }
        both("switches: $same lines do the same in the joined map, ${faults.size} do not; $moved of them move a floor or ceiling")
        both("joins: $ownRight uses of their own lines stay inside, ${leaks.size} do not")
        if (gateUses > 0) both("gates: $gatesOpened of $gateUses switches that open a wall which reaches into a join open that part of it too")
        for ((n, c) in counts) both("  $n: ${c.lines} working lines, ${c.numbered} with a number, ${c.teleporters} teleporter lines, ${c.landed} of them land right${if (c.nowhere > 0) ", ${c.nowhere} lead nowhere in both" else ""}")
        log.println("  by kind: $kinds"); changed.forEach { log.println("  changed: $it") }
        (faults + leaks).forEach { both("  FAULT $it") }
    }
    return good
}

private class Trace(val heights: List<Long>, val moved: Set<Int>)

/** Runs the game on and notes the heights of [n] sectors from [from], less [raise] and without [skip], and every sector that moved anywhere. */
private fun trace(s: Simulator, from: Int, n: Int, tics: Int, raise: Int, skip: Set<Int> = emptySet()): Trace {
    val floors = IntArray(s.sectors.size) { s.sectors[it].floorRaw }; val ceilings = IntArray(s.sectors.size) { s.sectors[it].ceilRaw }
    val heights = ArrayList<Long>(); val moved = HashSet<Int>()
    for (t in 0 until tics) {
        Rules.protect(s); s.tick(TicCmd.EMPTY)
        if (t % 5 == 0 || t == tics - 1) {
            var h = 7L
            for (i in from until from + n) if (i - from !in skip) h = h * 31 + (s.sectors[i].floorRaw - (raise shl 16)) * 7L + (s.sectors[i].ceilRaw - (raise shl 16))
            heights += h
        }
        if (t % 20 == 10 || t == tics - 1) for (i in s.sectors.indices) if (s.sectors[i].floorRaw != floors[i] || s.sectors[i].ceilRaw != ceilings[i]) moved += i
    }
    return Trace(heights, moved)
}
