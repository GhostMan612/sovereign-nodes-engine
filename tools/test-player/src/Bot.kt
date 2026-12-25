package testplayer

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.sim.*
import dev.sovereign.nodesengine.wad.*
import kotlin.math.*

/** Plays a map on its own through the real simulator: plans on an 8-unit
 *  grid with the player's own size and step rules, then drives with ticcmds. */
class Bot(val sim: Simulator, val map: MapData, val avoid: Set<Int>, val progress: Set<Int>, val log: (String) -> Unit, val verbose: Boolean = false) {
    companion object { const val G = 8; const val R = 16; val DIRS = arrayOf(intArrayOf(8, 0), intArrayOf(0, 8), intArrayOf(-8, 0), intArrayOf(0, -8)) }
    class Cell(val x: Int, val y: Int, val sec: Int, val lines: IntArray, val wall: Boolean)
    val cells = HashMap<Long, Cell?>()
    val V = map.vertexes; val L = map.linedefs
    val live get() = Common.lineSpecials(sim)
    val grid = HashMap<Long, MutableList<Int>>()
    val secOf = IntArray(map.sidedefs.size) { map.sidedefs[it].sector }
    val tried = HashMap<Int, Int>()
    val cmds = ArrayList<TicCmd>()
    val adj = HashMap<Int, MutableSet<Int>>()
    var onTic: () -> Unit = {}
    init {
        for ((i, l) in L.withIndex()) {
            val a = V[l.v1]; val b = V[l.v2]
            for (cx in (min(a.x, b.x) - R shr 6)..(max(a.x, b.x) + R shr 6)) for (cy in (min(a.y, b.y) - R shr 6)..(max(a.y, b.y) + R shr 6))
                grid.getOrPut(k(cx, cy)) { ArrayList() }.add(i)
            if (l.twoSided) { val p = secOf[l.side0]; val q = secOf[l.side1]; if (p != q) { adj.getOrPut(p) { HashSet() }.add(q); adj.getOrPut(q) { HashSet() }.add(p) } }
        }
    }
    fun k(x: Int, y: Int) = (x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)
    fun hits(l: Linedef, x: Int, y: Int, r: Int): Boolean {
        val a = V[l.v1]; val b = V[l.v2]
        if (max(a.x, b.x) <= x - r || min(a.x, b.x) >= x + r || max(a.y, b.y) <= y - r || min(a.y, b.y) >= y + r) return false
        val dx = (b.x - a.x).toLong(); val dy = (b.y - a.y).toLong()
        var p = false; var n = false
        for (sx in intArrayOf(-r, r)) for (sy in intArrayOf(-r, r)) { val c = dx * (y + sy - a.y) - dy * (x + sx - a.x); if (c > 0) p = true; if (c < 0) n = true }
        return p && n
    }
    fun cell(x: Int, y: Int): Cell? = cells.getOrPut(k(x, y)) {
        val s = sim.sectorIndexAt(x shl 16, y shl 16)
        val ls = (grid[k(x shr 6, y shr 6)] ?: emptyList<Int>()).filter { hits(L[it], x, y, R) }
        Cell(x, y, s, ls.toIntArray(), ls.any { !L[it].twoSided || L[it].impassable })
    }
    fun def(sp: Int) = if (sp == 0) null else sim.resolveSpecial(sp)
    // sectors a player can move on demand
    val doors = HashMap<Int, MutableList<Int>>(); val lifts = HashMap<Int, MutableList<Int>>()
    fun scan() {
        doors.clear(); lifts.clear(); val lv = live
        for ((i, l) in L.withIndex()) { val d = def(lv[i]) ?: continue
            if (d.kind == SpecialKind.DOOR && !d.tagged && l.side1 >= 0) doors.getOrPut(secOf[l.side1]) { ArrayList() }.add(i)
            if (d.kind == SpecialKind.LIFT && d.tagged && l.tag != 0) for (s in map.sectors.indices) if (map.sectors[s].tag == l.tag) lifts.getOrPut(s) { ArrayList() }.add(i) }
    }
    fun canOpen(s: Int) = doors[s]?.any { val d = def(live[it]); d != null && (d.key == null || d.key in sim.keysHeld) } == true
    val fl = { s: Int -> sim.sectors[s].floorRaw shr 16 }; val cl = { s: Int -> sim.sectors[s].ceilRaw shr 16 }
    val noLift = HashSet<Int>()
    fun lo(s: Int): Int = if (s in lifts && s !in noLift) min(fl(s), adj[s]?.minOf { fl(it) } ?: fl(s)) else fl(s)
    val top = HashMap<Int, Int>()
    fun hi(s: Int): Int = if (s in lifts) max(fl(s), map.sectors[s].floorHeight) else fl(s)
    fun ceil(s: Int, now: Boolean): Int = if (!now && s in doors && canOpen(s)) max(cl(s), (adj[s]?.minOf { cl(it) } ?: cl(s)) - 4) else cl(s)
    class Ev(val lo: Int, val hi: Int, val ce: Int)
    val solids: List<Simulator.ThingState> get() = sim.things.filter { it.solid && it.alive && it.phase != Simulator.ThingPhase.PROJECTILE && !it.isMonster }
    var solidMap = HashMap<Long, MutableList<Simulator.ThingState>>()
    fun mapSolids() { solidMap = HashMap(); for (t in solids) { val x = t.xRaw shr 16; val y = t.yRaw shr 16
        for (cx in (x - 80 shr 6)..(x + 80 shr 6)) for (cy in (y - 80 shr 6)..(y + 80 shr 6)) solidMap.getOrPut(k(cx, cy)) { ArrayList() }.add(t) } }
    fun eval(c: Cell, now: Boolean): Ev? {
        if (c.wall || c.sec < 0) return null
        var a = if (now) fl(c.sec) else lo(c.sec); var b = if (now) a else hi(c.sec); var ce = ceil(c.sec, now)
        for (i in c.lines) { val p = secOf[L[i].side0]; val q = secOf[L[i].side1]
            for (s in intArrayOf(p, q)) { a = max(a, if (now) fl(s) else lo(s)); b = max(b, if (now) fl(s) else hi(s)); ce = min(ce, ceil(s, now)) } }
        if (ce - a < 56) return null
        solidMap[k(c.x shr 6, c.y shr 6)]?.let { for (t in it) if (t.alive && t.solid && abs(c.x - (t.xRaw shr 16)) < R + t.radius && abs(c.y - (t.yRaw shr 16)) < R + t.radius) return null }
        return Ev(a, b, ce)
    }
    fun step(a: Ev, b: Ev) = b.lo - a.hi <= 24 && b.ce - max(a.lo, b.lo) >= 56 && b.ce - a.lo >= 56
    /** A shut door opens only from a side that has the switch on it. */
    fun mayEnter(a: Cell, b: Cell): Boolean {
        for (i in b.lines) for (d in intArrayOf(secOf[L[i].side0], secOf[L[i].side1])) if (d in doors && cl(d) - fl(d) < 56) {
            if (a.sec == d || a.lines.any { secOf[L[it].side0] == d || secOf[L[it].side1] == d }) continue
            if (doors[d]!!.none { front(it, a.x.toDouble(), a.y.toDouble()) && dseg(it, a.x.toDouble(), a.y.toDouble()) < 40 && (def(live[it])?.key.let { q -> q == null || q in sim.keysHeld }) }) return false
        }
        return true
    }
    fun isJump(i: Int) = def(live[i])?.let { (it.kind == SpecialKind.TELEPORT || it.kind == SpecialKind.EXIT_NORMAL || it.kind == SpecialKind.EXIT_SECRET) && it.trigger == SpecialTrigger.WALK && !it.monstersOnly } == true
    /** Does the step a-b go over a teleporter line from its working side? */
    fun jumps(a: Cell, b: Cell): Boolean { for (i in a.lines.union(b.lines.asIterable())) if (L[i].special != 0 && isJump(i) && front(i, a.x + .1, a.y + .1) && !front(i, b.x + .1, b.y + .1)) {
        val p = V[L[i].v1]; val q = V[L[i].v2]; val dx = (b.x - a.x).toDouble(); val dy = (b.y - a.y).toDouble(); val u = dx * (p.y - a.y - .1) - dy * (p.x - a.x - .1); val v = dx * (q.y - a.y - .1) - dy * (q.x - a.x - .1); if (u * v <= 0) return true }
        return false }
    /** cells reached only by a drop there may be no way back from */
    val fell = HashSet<Long>()
    val prev = HashMap<Long, Long>(); val cost = HashMap<Long, Int>()
    fun snap(v: Double) = floor(v / G).toInt() * G + G / 2
    fun here(): Pair<Int, Int>? {
        val x = snap(sim.xUnits); val y = snap(sim.yUnits)
        for (r in 0..3) for (dx in -r..r) for (dy in -r..r) if (max(abs(dx), abs(dy)) == r) { val c = cell(x + dx * G, y + dy * G); if (c != null) { val e = eval(c, true); if (e != null && e.lo - (sim.zRaw shr 16) <= 24) return c.x to c.y } }
        return null
    }
    fun flood(): Boolean {
        scan(); mapSolids(); prev.clear(); cost.clear(); fell.clear()
        val s = here() ?: return false
        val ev = HashMap<Long, Ev?>(); val q = java.util.PriorityQueue<LongArray>(compareBy { it[0] }); val k0 = k(s.first, s.second); val done = HashSet<Long>()
        q.add(longArrayOf(0, k0)); cost[k0] = 0; prev[k0] = k0; ev[k0] = eval(cell(s.first, s.second)!!, false)
        while (q.isNotEmpty()) { val c = q.poll()[1]; if (!done.add(c)) continue; val x = (c shr 32).toInt(); val y = c.toInt(); val a = ev[c] ?: continue
            for (d in DIRS) { val dx = d[0]; val dy = d[1]; val n = k(x + dx, y + dy); if (n in done) continue
                val e = ev.getOrPut(n) { cell(x + dx, y + dy)?.let { eval(it, false) } } ?: continue
                if (!step(a, e)) continue
                val cc = cell(x + dx, y + dy)!!
                if (!mayEnter(cell(x, y)!!, cc)) continue
                if (jumps(cell(x, y)!!, cc)) continue
                // keep off ledges: hanging over a drop is legal but one wobble is a fall
                val edge = if (hi(cc.sec) < e.lo - 24) 60 else if (cc.lines.any { hi(secOf[L[it].side0]) < e.lo - 24 || hi(secOf[L[it].side1]) < e.lo - 24 }) 6 else 0
                val nc = cost[c]!! + 1 + edge + (if (cc.lines.any { L[it].special != 0 && isJump(it) }) 25 else 0); val old = cost[n]; if (old != null && old <= nc) continue
                cost[n] = nc; prev[n] = c; if (c in fell || a.lo - e.hi > 24) fell.add(n) else fell.remove(n); q.add(longArrayOf(nc.toLong(), n)) } }
        return true
    }
    fun path(x: Int, y: Int): List<Pair<Int, Int>> { val o = ArrayList<Pair<Int, Int>>(); var c = k(x, y); while (true) { o.add((c shr 32).toInt() to c.toInt()); val p = prev[c] ?: break; if (p == c) break; c = p }; return o.reversed() }
    fun tick(c: TicCmd) { cmds.add(c.clamped()); sim.powerupTics["invulnerability"] = 99999; sim.powerupTics["radsuit"] = 99999; sim.tick(c); onTic() }
    fun ang(d: Double): Double { var a = d % 360; if (a > 180) a -= 360; if (a < -180) a += 360; return a }
    fun drive(tx: Double, ty: Double, vmax: Double = 11.0, use: Boolean = false, face: Double? = null) {
        val dx = tx - sim.xUnits; val dy = ty - sim.yUnits; val d = hypot(dx, dy); val v = min(vmax, d * .45)
        var ax = (if (d > .01) dx / d * v else 0.0) - sim.momXRaw / 65536.0; var ay = (if (d > .01) dy / d * v else 0.0) - sim.momYRaw / 65536.0
        val an = Math.toRadians(sim.angleDegrees); val f = (ax * cos(an) + ay * sin(an)) * 32; val s = (ax * sin(an) - ay * cos(an)) * 32
        val sc = max(1.0, max(abs(f) / 50, abs(s) / 40))
        val want = face ?: if (d > 12) Math.toDegrees(atan2(dy, dx)) else sim.angleDegrees
        val t = ang(want - sim.angleDegrees).coerceIn(-17.0, 17.0)
        tick(TicCmd((f / sc).roundToInt(), (s / sc).roundToInt(), (t * 100).toInt(), if (use) TicCmd.BUTTON_USE else 0))
    }
    fun faceTo(a: Double, x: Double = sim.xUnits, y: Double = sim.yUnits) { var g = 0; while (abs(ang(a - sim.angleDegrees)) > 1 && g++ < 60) drive(x, y, face = a) }
    fun press() { tick(TicCmd()); tick(TicCmd(buttons = TicCmd.BUTTON_USE)); tick(TicCmd()) }
    fun near(i: Int): Pair<Double, Double> { val a = V[L[i].v1]; val b = V[L[i].v2]; val dx = (b.x - a.x).toDouble(); val dy = (b.y - a.y).toDouble()
        val t = (((sim.xUnits - a.x) * dx + (sim.yUnits - a.y) * dy) / (dx * dx + dy * dy)).coerceIn(.08, .92); return a.x + dx * t to a.y + dy * t }
    fun front(i: Int, x: Double, y: Double): Boolean { val a = V[L[i].v1]; val b = V[L[i].v2]; return (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x) < 0 }
    fun dseg(i: Int, x: Double, y: Double): Double { val a = V[L[i].v1]; val b = V[L[i].v2]; val dx = (b.x - a.x).toDouble(); val dy = (b.y - a.y).toDouble(); val t = (((x - a.x) * dx + (y - a.y) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0); return hypot(a.x + dx * t - x, a.y + dy * t - y) }
    /** Something on the way is shut or up: ask for it. */
    fun unblock(c: Cell): String {
        val secs = (c.lines.flatMap { listOf(secOf[L[it].side0], secOf[L[it].side1]) } + c.sec).distinct()
        for (s in secs) { val ds = doors[s]; if (ds != null && cl(s) - fl(s) < 60 && canOpen(s)) { val i = ds.filter { front(it, sim.xUnits, sim.yUnits) }.minByOrNull { val p = near(it); hypot(p.first - sim.xUnits, p.second - sim.yUnits) }
            if (i != null) { val p = near(i); faceTo(Math.toDegrees(atan2(p.second - sim.yUnits, p.first - sim.xUnits))); press(); return "door $s line $i" } } }
        for (s in secs) { val ls = lifts[s] ?: continue
            if (sim.sectors[s].floorRaw shr 16 > (sim.zRaw shr 16) + 24) { val i = ls.filter { def(live[it])?.trigger == SpecialTrigger.USE && front(it, sim.xUnits, sim.yUnits) }.map { it to near(it) }.filter { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) < 60 }.minByOrNull { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) }
                if (i != null) { faceTo(Math.toDegrees(atan2(i.second.second - sim.yUnits, i.second.first - sim.xUnits))); press(); return "lift $s line ${i.first}" } } }
        val on = sim.playerSector; if (on in lifts && fl(on) == (sim.zRaw shr 16)) { val i = L.indices.filter { def(live[it])?.let { d -> d.trigger == SpecialTrigger.USE && d.kind == SpecialKind.LIFT } == true && L[it].tag == map.sectors[on].tag && front(it, sim.xUnits, sim.yUnits) }.map { it to near(it) }.filter { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) < 200 }.minByOrNull { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) }
            if (i != null) { var g = 0; while (g++ < 40 && hypot(i.second.first - sim.xUnits, i.second.second - sim.yUnits) > 40) drive(i.second.first, i.second.second, 6.0); faceTo(Math.toDegrees(atan2(i.second.second - sim.yUnits, i.second.first - sim.xUnits))); press(); return "riding lift $on line ${i.first}" }
            val w = L.indices.filter { def(live[it])?.let { d -> d.trigger == SpecialTrigger.WALK && d.kind == SpecialKind.LIFT } == true && L[it].tag == map.sectors[on].tag }.map { it to near(it) }.filter { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) < 260 }.minByOrNull { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) + (if (secOf[L[it.first].side1] == on && fl(secOf[L[it.first].side0]) < fl(on) - 24 || secOf[L[it.first].side0] == on && fl(secOf[L[it.first].side1]) < fl(on) - 24) 1000 else 0) }
            if (w != null) { val l = L[w.first]; val a = V[l.v1]; val b = V[l.v2]; val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()); val s = if (front(w.first, sim.xUnits, sim.yUnits)) 1 else -1; val nx = (b.y - a.y) / len * s; val ny = -(b.x - a.x) / len * s
                var g = 0; while (g++ < 50 && hypot(w.second.first - nx * 14 - sim.xUnits, w.second.second - ny * 14 - sim.yUnits) > 3) drive(w.second.first - nx * 14, w.second.second - ny * 14, 8.0)
                g = 0; while (g++ < 50 && hypot(w.second.first + nx * 26 - sim.xUnits, w.second.second + ny * 26 - sim.yUnits) > 3) drive(w.second.first + nx * 26, w.second.second + ny * 26, 8.0)
                return "riding lift $on over line ${w.first}" } }
        return "waiting: " + secs.joinToString { "$it[${fl(it)},${cl(it)} tag ${map.sectors[it].tag}${if (it in lifts) " lift" else ""}${if (it in doors) " door" else ""}]" } + " z ${sim.zRaw shr 16}"
    }
    fun why(x: Double, y: Double): String {
        val xi = x.toInt(); val yi = y.toInt()
        val t = sim.things.filter { it.solid && it.alive && abs(xi - (it.xRaw shr 16)) < 17 + it.radius && abs(yi - (it.yRaw shr 16)) < 17 + it.radius }.map { "${it.definition?.name ?: it.type}@${it.xRaw shr 16},${it.yRaw shr 16} r${it.radius}" }
        val l = (grid[k(xi shr 6, yi shr 6)] ?: emptyList<Int>()).filter { hits(L[it], xi, yi, 17) }.map { i -> "$i${if (!L[i].twoSided) " wall" else if (L[i].impassable) " blk" else " " + secOf[L[i].side0] + "/" + secOf[L[i].side1] + " " + fl(secOf[L[i].side0]) + ".." + cl(secOf[L[i].side0]) + "|" + fl(secOf[L[i].side1]) + ".." + cl(secOf[L[i].side1])}" }
        return "things $t lines $l mom ${sim.momXRaw / 65536.0},${sim.momYRaw / 65536.0} ang ${sim.angleDegrees} cmd ${cmds.last()} moves ${sim.moveStats.full}/${sim.moveStats.blocked}/${sim.moveStats.slide} rej h${sim.moveStats.tryRejectHeadroom} s${sim.moveStats.tryRejectStep} l${sim.moveStats.tryRejectLine} t${sim.moveStats.tryRejectThing}"
    }
    var jumped = false; val fired = HashSet<Int>()
    fun follow(p: List<Pair<Int, Int>>): Boolean {
        var i = 0; var hold = 0; var stuck = 0; var bx = sim.xUnits; var by = sim.yUnits; var asked = -99; val n0 = cmds.size; var lx = sim.xUnits; var ly = sim.yUnits
        while (true) {
            if (hypot(sim.xUnits - lx, sim.yUnits - ly) > 64) { if (verbose) log("    jumped to ${sim.xUnits.toInt()},${sim.yUnits.toInt()}"); jumped = true; return false }
            lx = sim.xUnits; ly = sim.yUnits
            if (cmds.size - n0 > 900 + p.size * 4) { log("    too long on the way: at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} z ${sim.zRaw shr 16} step $i of ${p.size} ${p[i]}"); return false }
            // far enough ahead for speed, near enough to stay on the path
            run { var bj = i; var bd = 1e9; for (q in i..min(p.size - 1, i + 9)) { val dd = hypot(p[q].first - sim.xUnits, p[q].second - sim.yUnits); if (dd <= bd) { bd = dd; bj = q } }; val bend = bj in 1 until p.size - 1 && (p[bj + 1].first - p[bj].first != p[bj].first - p[bj - 1].first || p[bj + 1].second - p[bj].second != p[bj].second - p[bj - 1].second); i = if (bd < (if (bend) 4.0 else 14.0)) min(p.size - 1, bj + 1) else max(i, bj) }
            val last = i == p.size - 1
            if (last && hypot(p[i].first - sim.xUnits, p[i].second - sim.yUnits) < 5) return true
            val c = cell(p[i].first, p[i].second)!!
            val e = eval(c, true); val z = sim.zRaw shr 16
            val ok = e != null && e.lo - z <= 24 && e.ce - max(z, e.lo) >= 56
            if (!ok) {
                hold++; val h = p[max(0, i - 2)]; drive(h.first.toDouble(), h.second.toDouble(), 4.0)
                if (hold % 40 == 8 && cmds.size - asked > 30) { asked = cmds.size; val w = unblock(c); if (verbose) log("    at ${sim.xUnits.toInt()},${sim.yUnits.toInt()}: $w") }
                if (hold > 420) { for (s in c.lines.flatMap { listOf(secOf[L[it].side0], secOf[L[it].side1]) } + c.sec) if (s in lifts && fl(s) > z + 24) { noLift.add(s); if (verbose) log("    lift $s cannot be called from here") }; return false }
                continue
            }
            hold = 0
            var j = i; var straight = true
            while (straight && j < p.size - 1 && j - i < 5) { val a = p[i]; val n = p[j + 1]; if (n.first != a.first && n.second != a.second) straight = false else { val e2 = eval(cell(n.first, n.second)!!, true); if (e2 == null || e2.lo - e!!.lo > 24) straight = false else j++ } }
            drive(p[j].first.toDouble(), p[j].second.toDouble())
            if (cmds.size % 35 == 0) { if (hypot(sim.xUnits - bx, sim.yUnits - by) < 4) { stuck++; if (stuck in 2..4) { for (b in listOf(max(0, i - stuck), max(0, i - 1), i)) { var g = 0; while (g++ < 25 && hypot(p[b].first - sim.xUnits, p[b].second - sim.yUnits) > 1.2) drive(p[b].first.toDouble(), p[b].second.toDouble(), 3.0) } } } else stuck = 0; bx = sim.xUnits; by = sim.yUnits; if (stuck > 4) { log("    stuck at $bx,$by z ${sim.zRaw shr 16} heading ${p[i]}: ${why(bx + (p[i].first - bx).coerceIn(-8.0, 8.0), by + (p[i].second - by).coerceIn(-8.0, 8.0))}"); return false } }
            if (sim.levelComplete) return true
        }
    }
    class Goal(val kind: String, val id: Int, val x: Int, val y: Int, val rank: Int)
    fun reach(x: Double, y: Double): Int? = cost[k(snap(x), snap(y))]
    fun goals(): List<Goal> {
        val out = ArrayList<Goal>(); val lv = live
        for (t in sim.things) if (t.alive && t.definition?.pickupKey != null) for (d in arrayOf(0 to 0, 8 to 0, 0 to 8, -8 to 0, 0 to -8, 16 to 0, 0 to 16, -16 to 0, 0 to -16, 32 to 0, 0 to 32, -32 to 0, 0 to -32, 40 to 0, 0 to 40, -40 to 0, 0 to -40, 8 to 8, -8 to 8, 8 to -8, -8 to -8)) { val x = snap(t.xRaw / 65536.0) + d.first; val y = snap(t.yRaw / 65536.0) + d.second; val c = cost[k(x, y)]; if (c != null) { out.add(Goal("key", t.id, x, y, c)); break } }
        for ((i, l) in L.withIndex()) {
            val d = def(lv[i]) ?: continue; if (i in avoid) continue
            val n = tried[i] ?: 0; if (n >= (if (isJump(i)) 14 else 3) || i in fired) continue
            val a = V[l.v1]; val b = V[l.v2]; val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()); val nx = (b.y - a.y) / len; val ny = -(b.x - a.x) / len
            if (d.trigger == SpecialTrigger.USE || d.trigger == SpecialTrigger.SHOOT) {
                if (!d.tagged && d.kind == SpecialKind.DOOR && d.trigger == SpecialTrigger.USE) continue
                if (d.kind == SpecialKind.SCROLL || d.kind == SpecialKind.NONE) continue
                if (d.key != null && d.key !in sim.keysHeld) continue
                val exit = d.kind == SpecialKind.EXIT_NORMAL || i in progress
                var best: Goal? = null
                for (t in doubleArrayOf(.5, .3, .7, .15, .85)) for (r in intArrayOf(24, 32, 40, 48)) { val x = a.x + (b.x - a.x) * t + nx * r; val y = a.y + (b.y - a.y) * t + ny * r; val c = reach(x, y) ?: continue
                    val g = Goal(if (d.trigger == SpecialTrigger.USE) "use" else "shoot", i, snap(x), snap(y), c + (if (exit) -1000000 else 0) + n * 3000 + r); if (best == null || g.rank < best.rank) best = g }
                best?.let { out.add(it) }
            } else if (d.trigger == SpecialTrigger.WALK && !d.monstersOnly && d.kind != SpecialKind.LIGHT_SET) {
                if (d.kind == SpecialKind.EXIT_SECRET) continue
                for (t in doubleArrayOf(.5, .25, .75)) { val x = a.x + (b.x - a.x) * t; val y = a.y + (b.y - a.y) * t
                    val p = reach(x + nx * 12, y + ny * 12); val q = reach(x - nx * 12, y - ny * 12)
                    if (isJump(i)) { if (p != null) { out.add(Goal("walk", i, snap(x + nx * 12), snap(y + ny * 12), p + n * 3000 + 2000)); break }; continue }
                    if (p != null && q != null) { val s = if (p <= q) 1 else -1; out.add(Goal("walk", i, snap(x + nx * 12 * s), snap(y + ny * 12 * s), min(p, q) + n * 3000 + (if (d.kind == SpecialKind.TELEPORT) 2000 else 0))); break } }
            }
        }
        return out.sortedBy { (if (it.kind == "key") it.rank - 20000 else it.rank) + (if (it.kind == "shoot") 60000 else if (it.kind != "key" && (def(lv[it.id])?.kind == SpecialKind.CRUSHER || lv[it.id] == 56 || lv[it.id] == 55)) 30000 else 0) + if (k(it.x, it.y) in fell) 8000 else 0 }
    }
    fun settle(n: Int) { val x = sim.xUnits; val y = sim.yUnits; repeat(n) { drive(x, y, 3.0) } }
    fun play(maxTics: Int): Boolean {
        var fails = 0; var idle = 0; var lost = 0
        while (!sim.levelComplete && cmds.size < maxTics) {
            if (!flood()) { if (lost++ < 40) { settle(20); continue }; log("  no footing at ${sim.xUnits},${sim.yUnits}"); return false }
            val gs = goals()
            if (gs.isEmpty() && idle++ < 18) { settle(70); continue }
            if (gs.isNotEmpty()) idle = 0
            if (gs.isEmpty()) { log("  doors near: " + doors.keys.filter { d -> doors[d]!!.any { dseg(it, sim.xUnits, sim.yUnits) < 700 } }.joinToString { d -> "$d[${fl(d)},${cl(d)}] open=${canOpen(d)} lines ${doors[d]!!.map { i -> "$i:${dseg(i, sim.xUnits, sim.yUnits).toInt()}${if (front(i, sim.xUnits, sim.yUnits)) "f" else "b"}" }}" }); log("  moved rooms: " + map.sectors.indices.filter { sim.sectors[it].floorRaw shr 16 != map.sectors[it].floorHeight || sim.sectors[it].ceilRaw shr 16 != map.sectors[it].ceilingHeight }.joinToString { "$it tag ${map.sectors[it].tag} ${map.sectors[it].floorHeight},${map.sectors[it].ceilingHeight}->${fl(it)},${cl(it)}" }); log("  nothing left to try at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} (reach ${cost.size} cells, keys ${sim.keysHeld})"); return false }
            val g = gs.first(); val d = if (g.kind == "key") null else def(live[g.id])
            log("  ${cmds.size} ${g.kind} ${if (g.kind == "key") sim.things.first { it.id == g.id }.definition?.name else "line ${g.id} special ${live[g.id]} tag ${L[g.id].tag}"} from ${sim.xUnits.toInt()},${sim.yUnits.toInt()} (${cost.size} cells)")
            val ok = follow(path(g.x, g.y))
            if (sim.levelComplete) break
            if (jumped) { jumped = false; if (g.kind == "walk" && isJump(g.id)) tried[g.id] = (tried[g.id] ?: 0) + 1 else if (++fails > 60) { log("  gave up jumping"); return false }; settle(4); continue }
            if (!ok) { tried[g.id] = (tried[g.id] ?: 0) + 1; if (++fails > 25) { log("  gave up"); return false }; settle(35); if (g.kind == "key") { /* try something else first */ val alt = gs.firstOrNull { it.kind != "key" } ?: return false; follow(path(alt.x, alt.y)) ; doGoal(alt) }; continue }
            doGoal(g)
        }
        return sim.levelComplete
    }
    fun doGoal(g: Goal) {
        if (g.kind == "key") { val t = sim.things.firstOrNull { it.id == g.id }; if (t != null && t.alive) { var n = 0; while (n++ < 14 && t.alive) drive(t.xRaw / 65536.0, t.yRaw / 65536.0); if (t.alive) log("    key at arm's length from ${sim.xUnits},${sim.yUnits}"); n = 0; while (n++ < 30 && t.alive) drive(t.xRaw / 65536.0, t.yRaw / 65536.0, 1.5) ; drive(g.x.toDouble(), g.y.toDouble()) }; settle(6); return }
        val l = L[g.id]; val a = V[l.v1]; val b = V[l.v2]; val n0 = cmds.size
        if (g.id in progress) fired.add(g.id)
        tried[g.id] = (tried[g.id] ?: 0) + 1
        val p = near(g.id)
        if (g.kind == "use" || g.kind == "shoot") { faceTo(Math.toDegrees(atan2(p.second - sim.yUnits, p.first - sim.xUnits)), g.x.toDouble(), g.y.toDouble())
            if (g.kind == "use") press() else { tick(TicCmd()); tick(TicCmd(buttons = TicCmd.BUTTON_FIRE)); settle(20) } }
        else { val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()); val s = if (front(g.id, sim.xUnits, sim.yUnits)) -1 else 1
            val tx = p.first + (b.y - a.y) / len * 14 * s; val ty = p.second - (b.x - a.x) / len * 14 * s
            var t = 0; var ox = sim.xUnits; var oy = sim.yUnits; while (t++ < 40 && hypot(tx - sim.xUnits, ty - sim.yUnits) > 4) { drive(tx, ty); if (hypot(sim.xUnits - ox, sim.yUnits - oy) > 64) break; ox = sim.xUnits; oy = sim.yUnits }
            // clear the line altogether, so a floor that starts to move is not half under the player
            val fx = p.first + (b.y - a.y) / len * 44 * s; val fy = p.second - (b.x - a.x) / len * 44 * s
            if (!isJump(g.id) && reach(fx, fy) != null) { t = 0; while (t++ < 30 && hypot(fx - sim.xUnits, fy - sim.yUnits) > 4) drive(fx, fy) } }
        // give the thing time to move, unless it is a door that will not wait
        if (g.id in progress) settle(12) else settle(45)
    }
}
