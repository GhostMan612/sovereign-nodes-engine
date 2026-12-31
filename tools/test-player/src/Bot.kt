package testplayer

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.sim.*
import dev.sovereign.nodesengine.wad.*
import kotlin.math.*

/** Plays a map on its own through the real simulator: plans on an 8-unit
 *  grid with the player's own size and step rules, then drives with ticcmds. */
class Bot(val sim: Simulator, val map: MapData, val avoid: Set<Int>, val progress: Set<Int>, val log: (String) -> Unit, val verbose: Boolean = false, val facts: Facts? = null, val realCombat: Boolean = false, val wary: Boolean = false) {
    companion object { const val G = 8; const val R = 16; val DIRS = arrayOf(intArrayOf(8, 0), intArrayOf(0, 8), intArrayOf(-8, 0), intArrayOf(0, -8))
        val WAYS = DIRS + arrayOf(8 to 8, -8 to 8, 8 to -8, -8 to -8, 16 to 8, 16 to -8, -16 to 8, -16 to -8, 8 to 16, 8 to -16, -8 to 16, -8 to -16).map { intArrayOf(it.first, it.second) } }
    class Cell(val x: Int, val y: Int, val sec: Int, val lines: IntArray, val wall: Boolean)
    val V = map.vertexes; val L = map.linedefs
    // one place for every 8 by 8 square of the map
    private val gx0 = (V.minOf { it.x } shr 3) - 8; private val gy0 = (V.minOf { it.y } shr 3) - 8
    private val gw = (V.maxOf { it.x } shr 3) + 9 - gx0; private val gh = (V.maxOf { it.y } shr 3) + 9 - gy0
    private fun at(x: Int, y: Int): Int { val i = (x shr 3) - gx0; val j = (y shr 3) - gy0; return if (i < 0 || j < 0 || i >= gw || j >= gh) -1 else j * gw + i }
    private fun xOf(i: Int) = (i % gw + gx0) * G + G / 2
    private fun yOf(i: Int) = (i / gw + gy0) * G + G / 2
    private val made = arrayOfNulls<Cell>(gw * gh)
    val live get() = Common.lineSpecials(sim)
    val grid = HashMap<Long, MutableList<Int>>()
    val secOf = IntArray(map.sidedefs.size) { map.sidedefs[it].sector }
    val tried = HashMap<Int, Int>()
    /** visits where a use press never activated its line, per line; see doGoal */
    private val pressFails = HashMap<Int, Int>()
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
    fun cell(x: Int, y: Int): Cell? { val i = at(x, y); return if (i < 0) null else made[i] ?: makeCell(x, y).also { made[i] = it } }
    private fun makeCell(x: Int, y: Int): Cell {
        val s = sim.sectorIndexAt(x shl 16, y shl 16)
        val ls = (grid[k(x shr 6, y shr 6)] ?: emptyList<Int>()).filter { hits(L[it], x, y, R) }
        return Cell(x, y, s, ls.toIntArray(), ls.any { !L[it].twoSided || L[it].impassable })
    }
    fun def(sp: Int) = if (sp == 0) null else sim.resolveSpecial(sp)
    // sectors a player can move on demand
    val doors = HashMap<Int, MutableList<Int>>(); val lifts = HashMap<Int, MutableList<Int>>()
    /** Rooms under a crusher. While it runs they are open whenever the ceiling is up, so they count as open and [follow] waits
     *  for that. One that was stopped low is a wall until something starts it again. */
    val crushers = HashSet<Int>(); private val crusherAt = HashMap<Int, Int>(); private val crusherRan = HashMap<Int, Int>()
    fun runs(s: Int) = s in crushers && cmds.size - (crusherRan[s] ?: -99) < 40
    fun scan() {
        doors.clear(); lifts.clear(); crushers.clear(); val lv = live
        for ((i, l) in L.withIndex()) { val d = def(lv[i]) ?: continue
            if (d.kind == SpecialKind.DOOR && !d.tagged && l.side1 >= 0) doors.getOrPut(secOf[l.side1]) { ArrayList() }.add(i)
            if (d.kind == SpecialKind.LIFT && d.tagged && l.tag != 0) for (s in map.sectors.indices) if (map.sectors[s].tag == l.tag) lifts.getOrPut(s) { ArrayList() }.add(i)
            if (d.kind == SpecialKind.CRUSHER && l.tag != 0) for (s in map.sectors.indices) if (map.sectors[s].tag == l.tag) crushers.add(s) }
    }
    fun canOpen(s: Int) = doors[s]?.any { val d = def(live[it]); d != null && (d.key == null || d.key in sim.keysHeld) } == true
    val fl = { s: Int -> sim.sectors[s].floorRaw shr 16 }; val cl = { s: Int -> sim.sectors[s].ceilRaw shr 16 }
    val noLift = HashSet<Int>()
    /** lifts a far switch was pressed for, and when: they count as down until there was time to get there */
    private val called = HashMap<Int, Int>()
    fun lo(s: Int): Int = if (s in lifts && (s !in noLift || cmds.size - (called[s] ?: -999) < 60)) min(fl(s), adj[s]?.minOf { fl(it) } ?: fl(s)) else fl(s)
    val top = HashMap<Int, Int>()
    fun hi(s: Int): Int = if (s in lifts) max(fl(s), map.sectors[s].floorHeight) else fl(s)
    fun ceil(s: Int, now: Boolean): Int = if (!now && s in doors && canOpen(s)) max(cl(s), (adj[s]?.minOf { cl(it) } ?: cl(s)) - 4) else if (!now && runs(s)) max(cl(s), map.sectors[s].ceilingHeight) else cl(s)
    class Ev(val lo: Int, val hi: Int, val ce: Int)
    val solids: List<Simulator.ThingState> get() = sim.things.filter { it.solid && it.alive && it.phase != Simulator.ThingPhase.PROJECTILE && !it.isMonster }
    var solidMap = HashMap<Long, MutableList<Simulator.ThingState>>()
    /** Live monsters are not walls (they move, and a corridor may hold nothing else), but a path through one is a
     *  path into a body the drive cannot pass: cells a monster stands in cost extra, so the way round wins when
     *  there is one. Bosses are exempt: the walk must go to them, not round them. */
    var mobMap = HashMap<Long, MutableList<Simulator.ThingState>>()
    fun mapSolids() { solidMap = HashMap(); for (t in solids) { val x = t.xRaw shr 16; val y = t.yRaw shr 16
        for (cx in (x - 80 shr 6)..(x + 80 shr 6)) for (cy in (y - 80 shr 6)..(y + 80 shr 6)) solidMap.getOrPut(k(cx, cy)) { ArrayList() }.add(t) }
        mobMap = HashMap(); val bosses = Rules.bosses(sim, facts).map { it.id }.toSet()
        for (t in sim.things) if (t.isMonster && t.alive && t.solid && t.id !in bosses) { val x = t.xRaw shr 16; val y = t.yRaw shr 16
            for (cx in (x - 80 shr 6)..(x + 80 shr 6)) for (cy in (y - 80 shr 6)..(y + 80 shr 6)) mobMap.getOrPut(k(cx, cy)) { ArrayList() }.add(t) } }
    /** Extra flood cost for a cell a live monster's body overlaps at floor height [z]; 0 clear, else flat. */
    fun mobPenalty(x: Int, y: Int, z: Int): Int {
        val near = mobMap[k(x shr 6, y shr 6)] ?: return 0
        for (t in near) if (t.alive && t.solid && abs(x - (t.xRaw shr 16)) < R + t.radius + 8 && abs(y - (t.yRaw shr 16)) < R + t.radius + 8 &&
            (t.zRaw shr 16) < z + 56 && (t.zRaw shr 16) + (t.definition?.height ?: 56) > z) return 45
        return 0
    }
    fun eval(c: Cell, now: Boolean): Ev? {
        if (c.wall || c.sec < 0) return null
        var a = if (now) fl(c.sec) else lo(c.sec); var b = if (now) a else hi(c.sec); var ce = ceil(c.sec, now)
        for (i in c.lines) { val p = secOf[L[i].side0]; val q = secOf[L[i].side1]
            for (s in intArrayOf(p, q)) { a = max(a, if (now) fl(s) else lo(s)); b = max(b, if (now) fl(s) else hi(s)); ce = min(ce, ceil(s, now)) } }
        if (ce - a < 56) return null
        solidMap[k(c.x shr 6, c.y shr 6)]?.let { for (t in it) if (t.alive && t.solid && abs(c.x - (t.xRaw shr 16)) < R + t.radius && abs(c.y - (t.yRaw shr 16)) < R + t.radius) return null }
        return Ev(a, b, ce)
    }
    /** The same for a look at the whole map in one go: every room's heights are read once, and who stands in the way too. */
    private inner class Still {
        val n = map.sectors.size; val lo = IntArray(n) { lo(it) }; val hi = IntArray(n) { hi(it) }; val ce = IntArray(n) { ceil(it, false) }; val c = IntArray(n) { cl(it) }
        /** A lift counts as up: that is where it comes to rest, and it takes whoever stands on it along. */
        val f = IntArray(n) { if (it in lifts) max(fl(it), map.sectors[it].floorHeight) else fl(it) }
        val shut = BooleanArray(gw * gh); private val now = arrayOfNulls<Ev>(gw * gh); private val seen = BooleanArray(gw * gh)
        init { for (t in solids) { val x = t.xRaw shr 16; val y = t.yRaw shr 16; val r = R + t.radius
            for (cx in snap(x - r + .0)..x + r step G) for (cy in snap(y - r + .0)..y + r step G) if (abs(cx - x) < r && abs(cy - y) < r) { val i = at(cx, cy); if (i >= 0) shut[i] = true } } }
        fun later(c: Cell) = look(c, lo, hi, ce)
        fun rest(c: Cell): Ev? { val i = at(c.x, c.y); if (!seen[i]) { seen[i] = true; now[i] = look(c, f, f, this.c) }; return now[i] }
        private fun look(c: Cell, u: IntArray, v: IntArray, w: IntArray): Ev? {
            if (c.wall || c.sec < 0 || shut[at(c.x, c.y)]) return null
            var a = u[c.sec]; var b = v[c.sec]; var h = w[c.sec]
            for (i in c.lines) { val p = secOf[L[i].side0]; val q = secOf[L[i].side1]; a = max(a, max(u[p], u[q])); b = max(b, max(v[p], v[q])); h = min(h, min(w[p], w[q])) }
            return if (h - a < 56) null else Ev(a, b, h) }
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
    private val fell = BooleanArray(gw * gh)
    private val prev = IntArray(gw * gh); private val cost = IntArray(gw * gh) { -1 }
    /** how many squares the last [flood] reached */
    var reached = 0; private set
    /** every square that was in reach at one time or another */
    private val ever = BooleanArray(gw * gh)
    fun fellTo(x: Int, y: Int) = at(x, y).let { it >= 0 && fell[it] }
    fun costOf(x: Int, y: Int): Int? = at(x, y).let { if (it < 0 || cost[it] < 0) null else cost[it] }
    private class Heap { var a = LongArray(1 shl 16); var n = 0
        fun add(v: Long) { if (n == a.size) a = a.copyOf(n * 2); var i = n++; while (i > 0) { val p = (i - 1) shr 1; if (a[p] <= v) break; a[i] = a[p]; i = p }; a[i] = v }
        fun poll(): Long { val r = a[0]; val v = a[--n]; var i = 0; while (true) { var c = 2 * i + 1; if (c >= n) break; if (c + 1 < n && a[c + 1] < a[c]) c++; if (a[c] >= v) break; a[i] = a[c]; i = c }; a[i] = v; return r } }
    fun snap(v: Double) = floor(v / G).toInt() * G + G / 2
    fun here(): Pair<Int, Int>? {
        val x = snap(sim.xUnits); val y = snap(sim.yUnits)
        for (r in 0..3) for (dx in -r..r) for (dy in -r..r) if (max(abs(dx), abs(dy)) == r) { val c = cell(x + dx * G, y + dy * G); if (c != null) { val e = eval(c, true); if (e != null && e.lo - (sim.zRaw shr 16) <= 24) return c.x to c.y } }
        return null
    }
    fun flood(from: Pair<Int, Int>? = null): Boolean {
        scan(); mapSolids(); prev.fill(-1); cost.fill(-1); fell.fill(false); reached = 0
        val s = from ?: here() ?: return false
        val st = Still(); val ev = arrayOfNulls<Ev>(gw * gh); val seen = BooleanArray(gw * gh); val done = BooleanArray(gw * gh); val q = Heap(); val i0 = at(s.first, s.second)
        q.add(i0.toLong()); cost[i0] = 0; prev[i0] = i0; ev[i0] = st.later(cell(s.first, s.second)!!); seen[i0] = true; reached = 1
        while (q.n > 0) { val c = (q.poll() and 0xffffffffL).toInt(); if (done[c]) continue; done[c] = true; val x = xOf(c); val y = yOf(c); val a = ev[c] ?: continue; val from = made[c]!!
            for (k in WAYS.indices) { val dx = WAYS[k][0]; val dy = WAYS[k][1]
                val n = at(x + dx, y + dy); if (n < 0 || done[n]) continue
                if (!seen[n]) { seen[n] = true; ev[n] = cell(x + dx, y + dy)?.let { st.later(it) } }
                // slantwise only where there is no way round the corner in straight steps
                if (k > 3) { if (ev[n] == null) continue; val h = abs(dx) >= abs(dy); val u = if (h) dx.sign * G else 0; val v = if (h) 0 else dy.sign * G
                    if (cell(x + u, y + v)?.wall != true || cell(x + dx - u, y + dy - v)?.wall != true || squeeze(x, y, dx, dy) == null) continue }
                val e = ev[n] ?: continue
                if (!step(a, e)) continue
                val cc = made[n]!!
                if (cc.lines.isNotEmpty() && !mayEnter(from, cc)) continue
                if ((cc.lines.isNotEmpty() || from.lines.isNotEmpty()) && jumps(from, cc)) continue
                // keep off ledges: hanging over a drop is legal but one wobble is a fall
                val edge = if (st.hi[cc.sec] < e.lo - 24) 60 else if (cc.lines.any { st.hi[secOf[L[it].side0]] < e.lo - 24 || st.hi[secOf[L[it].side1]] < e.lo - 24 }) 6 else 0
                val nc = cost[c] + 1 + edge + mobPenalty(cc.x, cc.y, e.lo) + (if (cc.lines.any { L[it].special != 0 && isJump(it) }) 25 else 0) + (if (cc.lines.any { L[it].special != 0 && shuts(it) && def(live[it])?.trigger == SpecialTrigger.WALK }) 200 else 0)
                val old = cost[n]; if (old in 0..nc) continue
                if (old < 0) reached++
                cost[n] = nc; prev[n] = c; fell[n] = fell[c] || a.lo - e.hi > 24; q.add((nc.toLong() shl 32) or n.toLong()) } }
        return true
    }
    /** Between two corners there can be room for a player and yet none for a player on the grid. The way through for a slanting
     *  step, found unit by unit close by, as the places where it turns; null if there is none. */
    private fun squeeze(x: Int, y: Int, dx: Int, dy: Int): List<Pair<Int, Int>>? = tight.getOrPut(at(x, y) * 25L + (dx / G + 2) * 5 + dy / G + 2) {
        val w = 4 * G + 1; val x0 = min(x, x + dx) - G; val y0 = min(y, y + dy) - G; val from = IntArray(w * w) { -1 }; val a = (y - y0) * w + x - x0; val b = (y + dy - y0) * w + x + dx - x0
        val q = IntArray(w * w); var h = 0; var t = 0; q[t++] = a; from[a] = a
        while (h < t && from[b] < 0) { val c = q[h++]; for (d in DIRS) { val u = c % w + d[0] / G; val v = c / w + d[1] / G; if (u !in 0 until w || v !in 0 until w) continue
            val n = v * w + u; if (from[n] < 0 && clear(x0 + u, y0 + v)) { from[n] = c; q[t++] = n } } }
        if (from[b] < 0) return@getOrPut NONE
        val o = ArrayList<Pair<Int, Int>>(); var c = b; while (true) { o += x0 + c % w to y0 + c / w; if (c == a) break; c = from[c] }; o.reverse()
        o.filterIndexed { n, r -> n == 0 || n == o.size - 1 || r.first - o[n - 1].first != o[n + 1].first - r.first } }.takeIf { it !== NONE }
    private val NONE = emptyList<Pair<Int, Int>>() + listOf(0 to 0); private val tight = HashMap<Long, List<Pair<Int, Int>>>()
    private fun clear(x: Int, y: Int) = (grid[k(x shr 6, y shr 6)] ?: emptyList<Int>()).none { (!L[it].twoSided || L[it].impassable) && hits(L[it], x, y, R) }
    fun path(x: Int, y: Int): List<Pair<Int, Int>> { val o = ArrayList<Pair<Int, Int>>(); var c = at(x, y); while (c >= 0) { o.add(xOf(c) to yOf(c)); val p = prev[c]; if (p == c) break; c = p }; return o.reversed() }
    /** Joined maps: the furthest map entered so far. What is left to do there goes before anything in an older one. */
    private var furthest = -1
    private fun older(x: Int, y: Int): Boolean { val c = cell(x, y) ?: return false; val m = facts?.mapOf(c.sec) ?: return false; return facts.maps.indexOf(m) < furthest }
    fun tick(c: TicCmd) { cmds.add(c.clamped()); sim.powerupTics["invulnerability"] = 99999; sim.powerupTics["radsuit"] = 99999; sim.ammo[AmmoType.BULLETS] = 200; sim.tick(c); if (!realCombat) Rules.fight(sim, facts)   // play: bosses fall to real FIRE only, no damageThing
        facts?.let { f -> furthest = max(furthest, f.maps.indexOf(f.mapOf(sim.playerSector))) }
        for (s in crushers) { val z = sim.sectors[s].ceilRaw; if (crusherAt.put(s, z).let { it != null && it != z }) crusherRan[s] = cmds.size }
        onTic() }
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
    /** A press ends at the nearest line that does anything, a crossing line too. When one lies between here and the door, go past it first. */
    fun stepPast(door: Int, p: Pair<Double, Double>) {
        val between = (grid[k(sim.xUnits.toInt() shr 6, sim.yUnits.toInt() shr 6)] ?: emptyList<Int>()).any { i -> i != door && L[i].twoSided && live[i] != 0 &&
            front(i, sim.xUnits, sim.yUnits) != front(i, p.first, p.second) && dseg(i, sim.xUnits, sim.yUnits) < 64 }
        if (!between) return
        val a = V[L[door].v1]; val b = V[L[door].v2]; val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
        var g = 0; while (g++ < 40 && dseg(door, sim.xUnits, sim.yUnits) > 18) drive(p.first + (b.y - a.y) / len * 17, p.second - (b.x - a.x) / len * 17, 4.0)
    }
    /** Something on the way is shut or up: ask for it. */
    fun unblock(c: Cell): String {
        val secs = (c.lines.filter { L[it].twoSided }.flatMap { listOf(secOf[L[it].side0], secOf[L[it].side1]) } + c.sec).distinct()
        for (s in secs) { val ds = doors[s]; if (ds != null && cl(s) - fl(s) < 60 && canOpen(s)) { val i = ds.filter { front(it, sim.xUnits, sim.yUnits) }.minByOrNull { val p = near(it); hypot(p.first - sim.xUnits, p.second - sim.yUnits) }
            if (i != null) { val p = near(i); stepPast(i, p); faceTo(Math.toDegrees(atan2(p.second - sim.yUnits, p.first - sim.xUnits))); press(); return "door $s line $i" } } }
        for (s in secs) { val ls = lifts[s] ?: continue
            if (sim.sectors[s].floorRaw shr 16 > (sim.zRaw shr 16) + 24) { val i = ls.filter { def(live[it])?.trigger == SpecialTrigger.USE && front(it, sim.xUnits, sim.yUnits) }.map { it to near(it) }.filter { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) < 60 }.minByOrNull { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) }
                if (i != null) { faceTo(Math.toDegrees(atan2(i.second.second - sim.yUnits, i.second.first - sim.xUnits))); press(); return "lift $s line ${i.first}" } } }
        val on = sim.playerSector
        // down on a lift that goes back up by itself: stay on it
        if (on in lifts && fl(on) == (sim.zRaw shr 16) && fl(on) < map.sectors[on].floorHeight - 24 && fl(on) < (secs.maxOfOrNull { fl(it) } ?: 0) - 24) return "on lift $on, waiting for it to go up"
        if (on in lifts && fl(on) == (sim.zRaw shr 16)) { val i = L.indices.filter { def(live[it])?.let { d -> d.trigger == SpecialTrigger.USE && d.kind == SpecialKind.LIFT } == true && L[it].tag == map.sectors[on].tag && front(it, sim.xUnits, sim.yUnits) }.map { it to near(it) }.filter { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) < 200 }.minByOrNull { hypot(it.second.first - sim.xUnits, it.second.second - sim.yUnits) }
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
    /** Down on a lift, with a shoulder under the lintel of the room below: the lift can't take the player up like that. The nearest
     *  place on it with headroom all the way up, or null where the player stands well. */
    private fun amid(): Pair<Int, Int>? {
        val on = sim.playerSector; if (on !in lifts || fl(on) != (sim.zRaw shr 16)) return null
        val up = map.sectors[on].floorHeight; if (fl(on) >= up - 24) return null
        val good = { x: Int, y: Int -> (grid[k(x shr 6, y shr 6)] ?: emptyList<Int>()).filter { hits(L[it], x, y, R) }.all { L[it].twoSided && cl(secOf[L[it].side0]) >= up + 56 && cl(secOf[L[it].side1]) >= up + 56 } }
        val x = sim.xUnits.roundToInt(); val y = sim.yUnits.roundToInt(); if (good(x, y)) return null
        return (-8..8).flatMap { a -> (-8..8).map { b -> x + a * 4 to y + b * 4 } }.filter { q -> cell(snap(q.first + .0), snap(q.second + .0))?.sec == on && good(q.first, q.second) }.minByOrNull { hypot(it.first - sim.xUnits, it.second - sim.yUnits) }
    }
    /** Is there a deep drop within a step or two of this place? */
    fun brink(p: Pair<Int, Int>): Boolean { val z = cell(p.first, p.second)?.let { eval(it, true) }?.lo ?: return false
        return DIRS.any { d -> (2..3).any { n -> cell(p.first + d[0] * n, p.second + d[1] * n)?.let { !it.wall && it.sec >= 0 && fl(it.sec) < z - 40 } == true } } }
    var jumped = false; val fired = HashSet<Int>()
    /** Did the last walk end at a lift that did not come, and how often that happened on the way to each goal. */
    private var late = false; private val missed = HashMap<Int, Int>()
    /** Did it end below the way, off a ledge that was too narrow? Then the way from here is another one. */
    private var fallen = false
    fun follow(p: List<Pair<Int, Int>>): Boolean {
        var i = 0; var hold = 0; var stuck = 0; var bx = sim.xUnits; var by = sim.yUnits; var asked = -99; val n0 = cmds.size; var high = 0; var lx = sim.xUnits; var ly = sim.yUnits
        while (true) {
            if (hypot(sim.xUnits - lx, sim.yUnits - ly) > 64) { if (verbose) log("    jumped to ${sim.xUnits.toInt()},${sim.yUnits.toInt()}"); jumped = true; return false }
            lx = sim.xUnits; ly = sim.yUnits
            if (cmds.size - n0 > 900 + p.size * 4) { log("    too long on the way: at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} z ${sim.zRaw shr 16} step $i of ${p.size} ${p[i]}"); return false }
            // far enough ahead for speed, near enough to stay on the path; no short cut to where it has climbed higher than one step:
            // a way up can turn back on itself right beside where it began
            run { var bj = i; var bd = 1e9; for (q in i..min(p.size - 1, i + 9)) { if (q > i + 1 && (eval(cell(p[q].first, p[q].second)!!, true)?.lo ?: 0) > (sim.zRaw shr 16) + 24) break; val dd = hypot(p[q].first - sim.xUnits, p[q].second - sim.yUnits); if (dd <= bd) { bd = dd; bj = q } }; val bend = bj in 1 until p.size - 1 && (p[bj + 1].first - p[bj].first != p[bj].first - p[bj - 1].first || p[bj + 1].second - p[bj].second != p[bj].second - p[bj - 1].second); i = if (bd < (if (bend) 4.0 else 14.0)) min(p.size - 1, bj + 1) else max(i, bj) }
            val last = i == p.size - 1
            if (last && hypot(p[i].first - sim.xUnits, p[i].second - sim.yUnits) < 5) return true
            val c = cell(p[i].first, p[i].second)!!
            val e = eval(c, true); val z = sim.zRaw shr 16
            val ok = e != null && e.lo - z <= 24 && e.ce - max(z, e.lo) >= 56
            if (!ok) {
                if (hold == 0) high = e?.lo ?: 0
                if (hold == 40 && e != null && e.lo - z > 24 && e.lo == high && (c.lines.filter { L[it].twoSided }.flatMap { listOf(secOf[L[it].side0], secOf[L[it].side1]) } + c.sec).none { it in lifts || it in doors }) {
                    if (verbose) log("    fell off the way: at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} z $z, meant ${p[i]} at ${e.lo}"); fallen = true; return false }
                hold++; val h = amid() ?: p[max(0, i - 2)]; drive(h.first.toDouble(), h.second.toDouble(), 4.0)
                if (hold % 40 == 8 && cmds.size - asked > 30) { asked = cmds.size; val w = unblock(c); if (verbose) log("    at ${sim.xUnits.toInt()},${sim.yUnits.toInt()}: $w") }
                if (hold > 420) { for (s in c.lines.filter { L[it].twoSided }.flatMap { listOf(secOf[L[it].side0], secOf[L[it].side1]) } + c.sec) if (s in lifts && (fl(s) > z + 24 || fl(s) == z && sim.playerSector == s)) { late = true; noLift.add(s); if (verbose) log("    lift $s cannot be called from here") }; return false }
                continue
            }
            hold = 0
            // a slanting step goes through a gap with hardly any room: one place after another, and slowly
            if (i > 0 && p[i].first != p[i - 1].first && p[i].second != p[i - 1].second) { val f = p[i - 1]; val v = squeeze(f.first, f.second, p[i].first - f.first, p[i].second - f.second)
                if (v != null) { for (q in v) { var g = 0; while (g++ < 40 && hypot(q.first - sim.xUnits, q.second - sim.yUnits) > .5) drive(q.first + .0, q.second + .0, 2.0) }
                    if (i < p.size - 1) i++; continue } }
            var j = i; var straight = true
            while (straight && j < p.size - 1 && j - i < 5) { val a = p[i]; val n = p[j + 1]; if (n.first != a.first && n.second != a.second) straight = false else { val e2 = eval(cell(n.first, n.second)!!, true); if (e2 == null || e2.lo - e!!.lo > 24) straight = false else j++ } }
            // slowly where the path turns beside a drop: at a run the player slides off the corner
            // slower still off a high step onto a narrow ledge: the player steers nothing until both feet are down
            val drop = (max(0, i - 1)..min(p.size - 1, i + 2)).any { q -> brink(p[q]) && eval(cell(p[q].first, p[q].second)!!, true)!!.lo <= z - 20 }
            drive(p[j].first.toDouble(), p[j].second.toDouble(), if (drop) 2.0 else if ((i..min(p.size - 1, i + 5)).any { brink(p[it]) } && (i until min(p.size - 1, i + 6)).any { q -> q > 0 && (p[q + 1].first - p[q].first != p[q].first - p[q - 1].first) }) 6.0 else 11.0)
            if (cmds.size % 35 == 0) { if (hypot(sim.xUnits - bx, sim.yUnits - by) < 4) { stuck++
                // wedged on a body or a corner the plan cannot see: step sideways off the line first (left, then
                // right, deterministic), and only then back along the path as before. Re-approaching head-on
                // from the same squares wedges again in the same place.
                if (stuck in 2..3) { val hx = p[i].first - sim.xUnits; val hy = p[i].second - sim.yUnits; val hd = max(1.0, hypot(hx, hy))
                    var stepped = false
                    for (side in if (stuck == 2) intArrayOf(1, -1) else intArrayOf(-1, 1)) {
                        val tx = sim.xUnits - hy / hd * 40 * side; val ty = sim.yUnits + hx / hd * 40 * side
                        val tc = cell(snap(tx), snap(ty)); val te = tc?.let { eval(it, true) }
                        if (te == null || te.lo - (sim.zRaw shr 16) > 24 || te.ce - max(sim.zRaw shr 16, te.lo) < 56) continue
                        var g = 0; while (g++ < 25 && hypot(tx - sim.xUnits, ty - sim.yUnits) > 2) drive(tx, ty, 3.0)
                        stepped = hypot(sim.xUnits - bx, sim.yUnits - by) >= 4; if (stepped) break }
                    if (!stepped && verbose) log("    no sidestep at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} heading ${p[i]}") }
                if (stuck == 4) { for (b in listOf(max(0, i - stuck), max(0, i - 1), i)) { var g = 0; while (g++ < 25 && hypot(p[b].first - sim.xUnits, p[b].second - sim.yUnits) > 1.2) drive(p[b].first.toDouble(), p[b].second.toDouble(), 3.0) } }
                } else stuck = 0; bx = sim.xUnits; by = sim.yUnits; if (stuck > 4) { log("    stuck at $bx,$by z ${sim.zRaw shr 16} heading ${p[i]}: ${why(bx + (p[i].first - bx).coerceIn(-8.0, 8.0), by + (p[i].second - by).coerceIn(-8.0, 8.0))}"); return false } }
            if (sim.levelComplete) return true
        }
    }
    /** Shuts a door and does nothing else: never on the way to anywhere, so the last thing to try. */
    fun shuts(i: Int) = live[i] in setOf(3, 42, 50, 75, 107, 110, 113, 116)
    class Goal(val kind: String, val id: Int, val x: Int, val y: Int, val rank: Int, val angle: Double = 0.0, val speed: Double = 0.0, val run: Double = 60.0, val lx: Int = 0, val ly: Int = 0, val worth: Int = 0, val ax: Double = 0.0, val ay: Double = 0.0) {
        val onLine get() = kind == "use" || kind == "shoot" || kind == "walk"
        /** What its tries are counted under. */
        val mark get() = if (kind == "key" || kind == "boss") -1 - id else id
    }
    private val stood = HashSet<Int>(); private val leapt = HashSet<List<Int>>()
    /** Places the walk above can't reach but a running player can, by flying off a ledge: E3M6 has a teleporter in a hole that is
     *  reached no other way. Tries every ledge in thirty-two directions at three speeds and looks where the player comes down. */
    fun leaps(): List<Goal> = leaps(false).ifEmpty { leaps(true) }
    /** One jump: which way, how fast, how long the run-up is, where it ends, and whether there is little room there. */
    private class Flight(val dir: Int, val v: Double, val run: Int, val land: Cell, val snug: Boolean)
    /** The jumps from each square looked at so far. They hold for as long as no floor, ceiling or obstacle has moved. */
    private val flown = HashMap<Int, List<Flight>>(); private var flownFor = 0
    private fun flights(x: Int, y: Int, z: Int, st: Still): List<Flight> { val out = ArrayList<Flight>()
        for (a in 0 until 32) { val ux = cos(a * PI / 16); val uy = sin(a * PI / 16)
            // how long a run-up there is, over steps too, and how fast the player is at the end of it
            var up = z; var run = 0
            while (run < 40) { val q = cell(snap(x - ux * (run + 1) * G), snap(y - uy * (run + 1) * G)); val e = q?.let { c -> st.rest(c) } ?: break; if (e.lo > up + 8 || up - e.lo > 16 || st.f[q.sec] < e.lo - 24) break; up = e.lo; run++ }
            if (run < 5) continue
            var top = 0.0; var far = 0.0; while (far < run * G - 8) { top = top * .90625 + 1.5625; far += top }
            for (v in doubleArrayOf(min(16.0, top), 12.0, 8.0)) { if (v > top) continue; val dx = ux * v; val dy = uy * v
                var fall = 0.0; var px = x + .0; var py = y + .0; var pz = z + .0; var t = 0; var land: Cell? = null
                while (t++ < 40) { val w = if (fall > 0) .90625 else 1.0; px += dx * w; py += dy * w; val n = cell(snap(px), snap(py)) ?: break; val e = st.rest(n) ?: break
                    if (e.lo > pz + 20 || e.ce < pz + 60) break
                    // the ground holds the player as long as any part of them is over it, and brakes them once more as they leave it
                    if (e.lo < pz) { fall += 1.0; pz -= fall }
                    if (fall > 0 && pz <= e.lo) { land = n; break } }
                val n = land ?: continue; if (t < 3) continue
                // better where the ground goes on a little further and to both sides: no jump is that exact
                val lz = st.rest(n)!!.lo; val snug = (-1..1).any { w -> val q = cell(snap(px + ux * 24 - uy * 10 * w), snap(py + uy * 24 + ux * 10 * w)); q == null || st.rest(q)?.lo != lz }
                out += Flight(a, v, run, n, snug) } }
        return out }
    /** [back]: from ledges of older maps too, in a joined map. */
    private fun leaps(back: Boolean): List<Goal> {
        val best = HashMap<Int, Goal>(); val sure = certain(); val st = Still()
        val now = (st.f.contentHashCode() * 31 + st.c.contentHashCode()) * 31 + st.shut.contentHashCode(); if (now != flownFor) { flown.clear(); flownFor = now }
        for (c in cost.indices) { if (cost[c] < 0 || !sure[c]) continue; val x = xOf(c); val y = yOf(c); if (!back && older(x, y)) continue; val z = st.rest(made[c]!!)?.lo ?: continue
            if (DIRS.none { d -> cell(x + d[0], y + d[1]).let { n -> n != null && !n.wall && n.sec >= 0 && st.f[n.sec] < z - 24 } }) continue
            for (w in flown.getOrPut(c) { flights(x, y, z, st) }) { val n = w.land
                if (cost[at(n.x, n.y)] >= 0) continue
                if (leapt.isNotEmpty() && listOf(x, y, w.dir, (w.v * 10).toInt()) in leapt) continue
                val on = if (st.f[n.sec] == st.rest(n)!!.lo) n.sec else n.lines.flatMap { listOf(secOf[L[it].side0], secOf[L[it].side1]) }.maxByOrNull { fl(it) }!!
                val k = 1000000 + on; val r = (if (w.snug) 1500 else 0) + (if (on in stood) 6000 else 0) + cost[c] + 40000 + (tried[k] ?: 0) * 3000 - (if (n.lines.isEmpty()) 200 else 0); if ((tried[k] ?: 0) >= 6) continue
                if (best[k].let { it == null || r < it.rank }) best[k] = Goal("leap", k, x, y, r, w.dir * 11.25, w.v, if (w.v > 9) w.run * G - 8.0 else 60.0, n.x, n.y) } }
        // what is there to do on the other side? A key first, then lines nobody tried yet; a place with nothing new comes last
        val near = best.values.sortedBy { it.rank }.take(12); if (near.isEmpty()) return near
        val here = goals().filter { it.kind != "key" }.map { it.id }.toSet(); val c0 = cost.copyOf(); val p0 = prev.copyOf(); val f0 = fell.copyOf(); val r0 = reached
        // places on the same ground have the same to offer: look once for each piece of ground
        val seen = ArrayList<Pair<BooleanArray, Int>>()
        val out = near.map { g -> val at = at(g.lx, g.ly); seen.firstOrNull { it.first[at] }?.let { return@map Goal("leap", g.id, g.x, g.y, g.rank - it.second * 100000, g.angle, g.speed, g.run, g.lx, g.ly, it.second) }
            landing(g.lx to g.ly); val gs = goals()
            val worth = if (gs.any { it.kind == "key" && (tried[-1 - it.id] ?: 0) < 4 }) 3 else if (gs.any { it.kind != "key" && it.id !in here && (tried[it.id] ?: 0) == 0 }) 2 else if (cost.indices.count { cost[it] >= 0 && !ever[it] } > 12) 1 else 0
            seen += BooleanArray(cost.size) { cost[it] >= 0 && !fell[it] } to worth
            Goal("leap", g.id, g.x, g.y, g.rank - worth * 100000, g.angle, g.speed, g.run, g.lx, g.ly, worth) }
        c0.copyInto(cost); p0.copyInto(prev); f0.copyInto(fell); reached = r0
        return out.sortedBy { it.rank }
    }
    /** Does this way go up onto, or under, a lift that is up now, and which nobody can call from this side? */
    private fun hopeful(p: List<Pair<Int, Int>>): Boolean = (1 until p.size).any { i -> val c = cell(p[i].first, p[i].second)!!
        (c.sec in lifts || c.lines.any { secOf[L[it].side0] in lifts || L[it].twoSided && secOf[L[it].side1] in lifts }) && (eval(c, true)?.lo ?: return@any false) > (eval(cell(p[i - 1].first, p[i - 1].second)!!, true)?.lo ?: return@any false) + 24 }
    /** The squares that are in reach for certain, see [landing]. */
    private fun certain(): BooleanArray { val c = cost.copyOf(); val p = prev.copyOf(); val f = fell.copyOf(); val r = reached; landing(null)
        return BooleanArray(c.size) { cost[it] >= 0 }.also { c.copyInto(cost); p.copyInto(prev); f.copyInto(fell); reached = r } }
    /** What is in reach from where a jump ends, or starts. Here a lift counts as down only once a line that calls it is in reach too: E5M7
     *  has a pillar that shuts off a corner of the lava, and the line that brings it down is on the far side. */
    private fun landing(from: Pair<Int, Int>?) {
        flood(from); val up = lifts.keys.filter { it !in noLift && lo(it) < fl(it) - 24 }.toMutableSet()
        if (up.isEmpty() || cost.indices.none { cost[it] >= 0 && made[it]!!.sec in up }) return
        val kept = noLift.toSet(); noLift += up
        while (true) { flood(from)
            val come = up.filter { s -> lifts[s]!!.any { i -> val a = V[L[i].v1]; val b = V[L[i].v2]; val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()); val nx = (b.y - a.y) / len; val ny = -(b.x - a.x) / len
                val walk = def(live[i])?.trigger == SpecialTrigger.WALK
                doubleArrayOf(.5, .2, .8).any { t -> val x = a.x + (b.x - a.x) * t; val y = a.y + (b.y - a.y) * t; intArrayOf(12, 24, 40).any { r -> reach(x + nx * r, y + ny * r) != null || walk && reach(x - nx * r, y - ny * r) != null } } } }
            if (come.isEmpty()) break
            up -= come.toSet(); noLift -= come.toSet() }
        noLift.clear(); noLift += kept
    }
    /** The highest floor under any part of the player: what they stand on, also with one foot over a ledge. */
    private fun ground(): Int { val x = sim.xUnits.roundToInt(); val y = sim.yUnits.roundToInt()
        return (grid[k(x shr 6, y shr 6)] ?: emptyList<Int>()).filter { L[it].twoSided && hits(L[it], x, y, R) }.maxOfOrNull { max(fl(secOf[L[it].side0]), fl(secOf[L[it].side1])) }.let { max(it ?: -32768, fl(sim.playerSector)) } }
    private fun leap(g: Goal) {
        val dx = cos(Math.toRadians(g.angle)); val dy = sin(Math.toRadians(g.angle)); tried[g.id] = (tried[g.id] ?: 0) + 1
        val bx = g.x - dx * g.run; val by = g.y - dy * g.run
        if (abs(bx - sim.xUnits) > 8 || abs(by - sim.yUnits) > 8) { val ok = follow(path(snap(bx), snap(by))); if (!ok || jumped || abs(bx - sim.xUnits) > 24 || abs(by - sim.yUnits) > 24) { jumped = false; if (verbose) log("    did not get to the run-up at ${bx.toInt()},${by.toInt()}"); return } }
        // off a lift: it has to be up first
        val on = sim.playerSector; var w = 0; while (on in lifts && fl(on) < map.sectors[on].floorHeight && w++ < 300) tick(TicCmd())
        leapt += listOf(g.x, g.y, (g.angle / 11.25).roundToInt(), (g.speed * 10).toInt())
        var n = 0; while (n++ < 60 && hypot(bx - sim.xUnits, by - sim.yUnits) > 2) drive(bx, by, 5.0, face = g.angle)
        faceTo(g.angle, bx, by); n = 0
        // on over the ledge, and on along any lower step that the flight only starts from
        while (n++ < 90 && ((g.x + dx * 40 - sim.xUnits) * dx + (g.y + dy * 40 - sim.yUnits) * dy > 0 || (sim.zRaw shr 16) - ground() <= 24 && (g.lx - sim.xUnits) * dx + (g.ly - sim.yUnits) * dy > 24)) {
            // keep to the line of the run-up: the ledge may be narrow
            val off = (sim.xUnits - g.x) * -dy + (sim.yUnits - g.y) * dx
            drive(sim.xUnits + dx * 60 + dy * off * 2, sim.yUnits + dy * 60 - dx * off * 2, g.speed, face = g.angle) }
        val off = "from ${bx.toInt()},${by.toInt()}, off at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} with speed ${"%.1f".format(hypot(sim.momXRaw / 65536.0, sim.momYRaw / 65536.0))}"
        n = 0; while (n++ < 60 && fl(sim.playerSector) < (sim.zRaw shr 16)) tick(TicCmd())
        if (verbose) log("    run-up $off of ${g.speed}, down at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} z ${sim.zRaw shr 16}, meant ${g.lx},${g.ly} worth ${g.worth}")
        settle(20)
    }
    fun reach(x: Double, y: Double): Int? = costOf(snap(x), snap(y))
    /** From where a shot reaches this gun line: outwards from it in every direction, as long as nothing solid is in between, to the
     *  places the player can stand on with the gun at a height that passes over every step and under every ceiling on the way.
     *  A shot sets off a line from either side, and some of SIGIL's eyes look away from the player: their back is tried when no
     *  place in front will do. */
    private fun aim(i: Int, n: Int, fine: Boolean = false): Goal? = aim(i, n, true, fine) ?: if (L[i].twoSided) aim(i, n, false, fine) else null
    /** Some of SIGIL II's eyes look out through a crack no wider than a hand, a long way back in the rock: [fine] looks along it in
     *  half degrees, and makes sure of the way from the very spot the player will stand on. */
    private fun aim(i: Int, n: Int, ahead: Boolean, fine: Boolean): Goal? {
        val l = L[i]; val a = V[l.v1]; val b = V[l.v2]; var best: Goal? = null; val turns = if (fine) 720 else 96
        for (t in if (fine) doubleArrayOf(.5, .3, .7, .1, .9) else doubleArrayOf(.5, .25, .75)) { val x0 = a.x + (b.x - a.x) * t; val y0 = a.y + (b.y - a.y) * t
            for (d in 0 until turns) { val ux = cos(d * 2 * PI / turns); val uy = sin(d * 2 * PI / turns)
                if (front(i, x0 + ux * 4, y0 + uy * 4) != ahead) continue
                var lo = -40000; var hi = 40000; var r = 4.0; var x = x0 + ux * 4; var y = y0 + uy * 4
                while (r < 1400) { val nx = x + ux * 12; val ny = y + uy * 12
                    val near = HashSet<Int>(); for (cx in (min(x, nx).toInt() shr 6)..(max(x, nx).toInt() shr 6)) for (cy in (min(y, ny).toInt() shr 6)..(max(y, ny).toInt() shr 6)) grid[k(cx, cy)]?.let { near += it }
                    var shut = false
                    for (q in near) if (q != i && crosses(q, x, y, nx, ny)) { val m = L[q]
                        if (!m.twoSided) { shut = true; break }
                        val p1 = secOf[m.side0]; val p2 = secOf[m.side1]; lo = max(lo, max(fl(p1), fl(p2))); hi = min(hi, min(cl(p1), cl(p2))) }
                    if (shut || lo + 2 >= hi) break
                    x = nx; y = ny; r += 12
                    if (r < 28) continue
                    val c = reach(x, y) ?: continue; val cc = cell(snap(x), snap(y))!!; val z = (eval(cc, true) ?: continue).lo + 41
                    if (z <= lo + 1 || z >= hi - 1) continue
                    // half on a lift is no place to aim from: where it is by then is anyone's guess
                    if (cc.sec !in lifts && cc.lines.any { q -> secOf[L[q].side0] in lifts || secOf[L[q].side1] in lifts }) continue
                    if (fine && sight(i, x0, y0, cc.x.toDouble(), cc.y.toDouble()).let { it == null || z <= it.first + 1 || z >= it.second - 1 }) continue
                    val g = Goal("shoot", i, cc.x, cc.y, c + n * 3000 + (r / 8).toInt() + if (cc.sec in lifts) 2000 else 0, ax = x0, ay = y0)
                    if (best == null || g.rank < best!!.rank) best = g } } }
        return best
    }
    /** the highest floor and the lowest ceiling on the straight way between two points, null when a wall is in it */
    private fun sight(i: Int, x0: Double, y0: Double, x1: Double, y1: Double): Pair<Int, Int>? {
        var lo = -40000; var hi = 40000; val len = hypot(x1 - x0, y1 - y0); val n = max(1, (len / 12).toInt()); val met = HashSet<Int>()
        for (s in 0 until n) { val x = x0 + (x1 - x0) * s / n; val y = y0 + (y1 - y0) * s / n; val u = x0 + (x1 - x0) * (s + 1) / n; val v = y0 + (y1 - y0) * (s + 1) / n
            for (cx in (min(x, u).toInt() shr 6)..(max(x, u).toInt() shr 6)) for (cy in (min(y, v).toInt() shr 6)..(max(y, v).toInt() shr 6)) for (q in grid[k(cx, cy)] ?: continue) if (q != i && q !in met && crosses(q, x, y, u, v)) { val m = L[q]; met.add(q)
                if (!m.twoSided) return null
                val p = secOf[m.side0]; val w = secOf[m.side1]; lo = max(lo, max(fl(p), fl(w))); hi = min(hi, min(cl(p), cl(w))) } }
        return lo to hi
    }
    /** gun lines that no broad look found a place for */
    private fun cracks(): List<Goal> { val lv = live
        return L.indices.filter { i -> val d = def(lv[i]); d != null && d.trigger == SpecialTrigger.SHOOT && d.kind != SpecialKind.NONE && i !in avoid && i !in fired && (tried[i] ?: 0) < 3 && aim(i, 0) == null }
            .mapNotNull { aim(it, tried[it] ?: 0, true) }.sortedBy { it.rank } }
    private fun crosses(q: Int, x: Double, y: Double, u: Double, v: Double): Boolean { val a = V[L[q].v1]; val b = V[L[q].v2]
        val s1 = (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x); val s2 = (b.x - a.x) * (v - a.y) - (b.y - a.y) * (u - a.x); if (s1 > 0 == s2 > 0) return false
        val t1 = (u - x) * (a.y - y) - (v - y) * (a.x - x); val t2 = (u - x) * (b.y - y) - (v - y) * (b.x - x); return t1 > 0 != t2 > 0 }
    fun goals(): List<Goal> {
        val out = ArrayList<Goal>(); val lv = live
        for (t in sim.things) if (t.alive && t.definition?.pickupKey != null) for (d in arrayOf(0 to 0, 8 to 0, 0 to 8, -8 to 0, 0 to -8, 16 to 0, 0 to 16, -16 to 0, 0 to -16, 32 to 0, 0 to 32, -32 to 0, 0 to -32, 40 to 0, 0 to 40, -40 to 0, 0 to -40, 8 to 8, -8 to 8, 8 to -8, -8 to -8)) { val x = snap(t.xRaw / 65536.0) + d.first; val y = snap(t.yRaw / 65536.0) + d.second; val c = costOf(x, y) ?: continue
            // a key on a ledge is taken from where the player stands no more than a body's height under it, and no more than 8 over it
            val under = (t.zRaw shr 16) - (cell(x, y)?.let { eval(it, true) }?.lo ?: continue); if (under !in -8..56) continue
            out.add(Goal("key", t.id, x, y, c + (tried[-1 - t.id] ?: 0) * 12000)); break }
        // a boss that the level waits for: the nearest place from which the player can fight it
        for (t in Rules.bosses(sim, facts)) if ((tried[-1 - t.id] ?: 0) < 6) { val bx = snap(t.xRaw / 65536.0); val by = snap(t.yRaw / 65536.0); val far = Rules.FIGHT - 32
            val near = ArrayList<Pair<Int, Goal>>()
            for (x in bx - far..bx + far step 16) for (y in by - far..by + far step 16) { val c = costOf(x, y) ?: continue
                if (hypot((x - bx).toDouble(), (y - by).toDouble()) < far) near += c to Goal("boss", t.id, x, y, c + (tried[-1 - t.id] ?: 0) * 3000) }
            near.sortBy { it.first }
            near.firstOrNull { (_, g) -> val z = eval(cell(g.x, g.y)!!, true)?.lo; z != null && Rules.sees(sim, t, g.x shl 16, g.y shl 16, z shl 16) }?.let { out.add(it.second) } }
        val been = HashMap<Int, Int>(); for ((i, l) in L.withIndex()) if (def(lv[i])?.kind == SpecialKind.TELEPORT) been.merge(l.tag, tried[i] ?: 0, Int::plus)
        for ((i, l) in L.withIndex()) {
            val d = def(lv[i]) ?: continue; if (i in avoid) continue
            // a line that opens a door as often as you like is worth another go whenever its door has shut again
            val again = d.kind == SpecialKind.DOOR && d.tagged && d.repeatable && map.sectors.indices.any { map.sectors[it].tag == l.tag && cl(it) - fl(it) < 56 }
            // so is the switch of a lift that can't be called from where it is needed
            val call = d.kind == SpecialKind.LIFT && d.tagged && d.repeatable && noLift.any { map.sectors[it].tag == l.tag }
            val n = tried[i] ?: 0; if (n >= (if (isJump(i)) 14 else if (again || call) 12 else 3) || i in fired) continue
            val a = V[l.v1]; val b = V[l.v2]; val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()); val nx = (b.y - a.y) / len; val ny = -(b.x - a.x) / len
            if (d.trigger == SpecialTrigger.SHOOT) { if (d.kind != SpecialKind.NONE) aim(i, n)?.let { out.add(it) }; continue }
            if (d.trigger == SpecialTrigger.USE) {
                if (!d.tagged && d.kind == SpecialKind.DOOR && d.trigger == SpecialTrigger.USE) continue
                if (d.kind == SpecialKind.SCROLL || d.kind == SpecialKind.NONE) continue
                if (d.key != null && d.key !in sim.keysHeld) continue
                val exit = d.kind == SpecialKind.EXIT_NORMAL || i in progress
                var best: Goal? = null
                for (t in doubleArrayOf(.5, .3, .7, .15, .85)) for (r in intArrayOf(24, 32, 40, 48)) { val x = a.x + (b.x - a.x) * t + nx * r; val y = a.y + (b.y - a.y) * t + ny * r; val c = reach(x, y) ?: continue
                    val g = Goal("use", i, snap(x), snap(y), c + (if (exit) -1000000 else 0) + n * 3000 + r); if (best == null || g.rank < best.rank) best = g }
                best?.let { out.add(it) }
            // crossing a scroll/static/light line changes nothing the walk can use: never a goal (E4M1's 24 scroll
            // lines otherwise outrank the way on for thousands of tics, R83 eyes wedge)
            } else if (d.trigger == SpecialTrigger.WALK && !d.monstersOnly && d.kind !in setOf(SpecialKind.LIGHT_SET, SpecialKind.SCROLL, SpecialKind.NONE, SpecialKind.STATIC_SCROLL, SpecialKind.STATIC_TRANSFER, SpecialKind.SCROLL_BOTH_SIDES)) {
                if (d.kind == SpecialKind.EXIT_SECRET) continue
                for (t in doubleArrayOf(.5, .25, .75)) { val x = a.x + (b.x - a.x) * t; val y = a.y + (b.y - a.y) * t
                    val p = reach(x + nx * 12, y + ny * 12); val q = reach(x - nx * 12, y - ny * 12)
                    // a walk-over exit is the goal, like a use exit above (-1000000): ranked as a mere
                    // teleporter (+2000, plus fell/older penalties in the sort) it loses every cycle to
                    // nearby teleport pads, whose four lines each count as a fresh goal -- the E9M9
                    // E5M4<->E5M5 pad-exhaustion loop (R86: pads 12544-12564 retried, exit never chosen).
                    // A teleporter has a line on every side: having gone through one of them counts
                    // for all that lead to the same place (been, by tag).
                    if (isJump(i)) { val bonus = if (d.kind == SpecialKind.EXIT_NORMAL) -1000000 else 2000
                        if (p != null) { out.add(Goal("walk", i, snap(x + nx * 12), snap(y + ny * 12), p + max(n, been[l.tag] ?: 0) * 3000 + bonus)); break }
                        // a teleporter works from its front only, an exit from both sides
                        if (q != null && d.kind == SpecialKind.EXIT_NORMAL) { out.add(Goal("walk", i, snap(x - nx * 12), snap(y - ny * 12), q + n * 3000 + bonus)); break }; continue }
                    // the line of an old exit can lie so close to the wall that there is nowhere to stand behind it
                    if (i in progress && p == null != (q == null)) { val s = if (p != null) 1 else -1; out.add(Goal("walk", i, snap(x + nx * 12 * s), snap(y + ny * 12 * s), (p ?: q)!! + n * 3000)); break }
                    if (p != null && q != null) { val s = if (p <= q) 1 else -1; out.add(Goal("walk", i, snap(x + nx * 12 * s), snap(y + ny * 12 * s), min(p, q) + n * 3000 + (if (d.kind == SpecialKind.TELEPORT) 2000 else 0) + (if (wary && abs(fl(secOf[l.side0]) - fl(secOf[l.side1])) > 24) 50000 else 0))); break } }
            }
        }
        // a lift that only a far switch brings down is down now: whatever lies beyond it comes first, before it goes up again
        val down = noLift.filter { fl(it) < map.sectors[it].floorHeight - 24 || cmds.size - (called[it] ?: -999) < 60 }.toSet()
        val rush = if (down.isEmpty()) emptySet() else out.filter { g -> (tried[g.mark] ?: 0) < 6 && path(g.x, g.y).any { p -> cell(p.first, p.second)!!.sec in down } }.toSet()
        return out.sortedBy { (if (it in rush) -200000 else 0) + (if (it.kind == "key") it.rank - 20000 else it.rank) + (if (it.kind == "shoot") 1000 else if (it.onLine && (def(lv[it.id])?.kind == SpecialKind.CRUSHER || lv[it.id] == 56 || lv[it.id] == 55)) 30000 else 0) + (if (it.onLine && shuts(it.id)) 60000 else 0) + (if (fellTo(it.x, it.y)) 8000 else 0) + if (older(it.x, it.y)) 40000 else 0 }
    }
    fun settle(n: Int) { val x = sim.xUnits; val y = sim.yUnits; repeat(n) { drive(x, y, 3.0) } }
    /** Standing where nobody has room, half under a ceiling that came down: walk to the nearest place that has. */
    fun stepOff() {
        val x = snap(sim.xUnits); val y = snap(sim.yUnits); val z = sim.zRaw shr 16
        val c = (-8..8).flatMap { dx -> (-8..8).map { dy -> x + dx * G to y + dy * G } }.sortedBy { hypot(it.first - sim.xUnits, it.second - sim.yUnits) }
            .firstOrNull { p -> cell(p.first, p.second)?.let { eval(it, true) }?.let { abs(it.lo - z) <= 24 && it.ce - max(z, it.lo) >= 56 } == true } ?: return
        var g = 0; while (g++ < 60 && hypot(c.first - sim.xUnits, c.second - sim.yUnits) > 2) drive(c.first.toDouble(), c.second.toDouble(), 6.0)
    }
    private val restless = IntArray(map.sectors.size)
    /** Is a floor or ceiling moving, other than lifts, doors and those that never stop? */
    private fun stirring(): Boolean {
        val f = IntArray(restless.size) { sim.sectors[it].floorRaw }; val c = IntArray(restless.size) { sim.sectors[it].ceilRaw }; settle(3); var any = false
        for (i in restless.indices) if (sim.sectors[i].floorRaw != f[i] || sim.sectors[i].ceilRaw != c[i]) { if (i !in lifts && i !in doors && i !in crushers && restless[i]++ < 40) any = true } else if (restless[i] < 40) restless[i] = 0
        return any
    }
    /** Which comes first where both would do: a teleporter, or a jump to somewhere new? No answer suits every map. */
    private var steady = false; private var turns = 0
    private var fails = 0; private var idle = 0; private var lost = 0
    /** Out of ideas: forget what did not work, turn the order of teleporters and jumps round, and try everything again. */
    private fun afresh(): Boolean {
        if (turns++ >= 3) return false
        steady = !steady; fails = 0; idle = 0; lost = 0; tried.clear(); pressFails.clear(); sidetracked.clear(); missed.clear(); noLift.clear(); called.clear(); leapt.clear(); stood.clear(); ever.fill(false); restless.fill(0)
        log("  ${cmds.size} starts afresh, ${if (steady) "teleporters" else "jumps"} first")
        return true
    }
    fun play(maxTics: Int): Boolean {
        while (!sim.levelComplete && cmds.size < maxTics) {
            if (flood()) { for (c in cost.indices) if (cost[c] >= 0) ever[c] = true } else { if (lost++ < 40) { if (lost > 4) stepOff(); settle(20); continue }; log("  no footing at ${sim.xUnits},${sim.yUnits} z ${sim.zUnits}: ${why(sim.xUnits, sim.yUnits)}"); return false }
            stood += sim.playerSector
            var gs = goals(); var far = false
            if (gs.isNotEmpty() && hopeful(path(gs[0].x, gs[0].y))) { val sure = certain(); val (a, b) = gs.partition { sure[at(it.x, it.y)] }; gs = a + b; far = a.isEmpty() }
            if (gs.isEmpty() || far || older(gs[0].x, gs[0].y) || (gs[0].onLine && gs[0].id !in progress && ((tried[gs[0].id] ?: 0) > 0 || isJump(gs[0].id)))) {
                val f = leaps(); val n = gs.firstOrNull()?.let { tried[it.mark] } ?: 0
                // a jump to a key, or to something new, goes before a teleporter that leads away from here; one that is only to be
                // had in an older map comes after everything in this one was tried three times
                gs = if (f.isEmpty()) gs else if (gs.isEmpty() || older(gs[0].x, gs[0].y) && !older(f[0].x, f[0].y)) f + gs
                    else if (older(f[0].x, f[0].y) && !older(gs[0].x, gs[0].y)) { if (n > 2) f + gs else gs + f }
                    // a worthwhile leap also goes before a teleporter that has already been tried once:
                    // pads have four lines apiece and a tried limit of 14, so without this the bot spends
                    // whole cycles re-trying every pad line before the leap that is the only way on
                    // (E5M5/E9M9: keys and exit are flood-unreachable until the leap chain east, and
                    // each pad cycle costs minutes of planning on a map this size)
                    else if (far && f[0].worth > 0 || n > (tried[f[0].id] ?: 0) || f[0].worth == 3 || f[0].worth > 1 && n == 0 && isJump(gs[0].id) && !steady || f[0].worth > 0 && n > 0 && isJump(gs[0].id)) f + gs else gs + f }
            // before anything is tried a second time: an eye at the back of a crack
            if (gs.isEmpty() || gs[0].kind == "leap" || (tried[gs[0].mark] ?: 0) > 0) gs = cracks() + gs
            // nothing new to do, but a floor somewhere is still on its way: a slow one can take half a minute to open the next room
            if ((gs.isEmpty() || gs[0].kind == "leap" && gs[0].worth == 0 || gs[0].kind != "leap" && (tried[gs[0].mark] ?: 0) > 0) && stirring()) { settle(35); continue }
            if (gs.isEmpty() && idle++ < 18) { settle(70); continue }
            if (gs.isNotEmpty()) idle = 0
            if (gs.isEmpty()) { log("  doors near: " + doors.keys.filter { d -> doors[d]!!.any { dseg(it, sim.xUnits, sim.yUnits) < 700 } }.joinToString { d -> "$d[${fl(d)},${cl(d)}] open=${canOpen(d)} lines ${doors[d]!!.map { i -> "$i:${dseg(i, sim.xUnits, sim.yUnits).toInt()}${if (front(i, sim.xUnits, sim.yUnits)) "f" else "b"}" }}" }); log("  moved rooms: " + map.sectors.indices.filter { sim.sectors[it].floorRaw shr 16 != map.sectors[it].floorHeight || sim.sectors[it].ceilRaw shr 16 != map.sectors[it].ceilingHeight }.joinToString { "$it tag ${map.sectors[it].tag} ${map.sectors[it].floorHeight},${map.sectors[it].ceilingHeight}->${fl(it)},${cl(it)}" }); log("  nothing left to try at ${sim.xUnits.toInt()},${sim.yUnits.toInt()} (reach ${reached} cells, keys ${sim.keysHeld})"); if (afresh()) continue; return false }
            val g = gs.first()
            log("  ${cmds.size} ${g.kind} ${if (g.kind == "key" || g.kind == "boss") sim.things.first { it.id == g.id }.definition?.name else if (g.kind == "leap") "off the ledge at ${g.x},${g.y} heading ${g.angle.toInt()}" else "line ${g.id} special ${live[g.id]} tag ${L[g.id].tag}"} from ${sim.xUnits.toInt()},${sim.yUnits.toInt()} (${reached} cells)")
            if (g.kind == "leap") { doGoal(g); if (sim.levelComplete) break; continue }     // it goes to the run-up, not to the ledge
            late = false; val ok = follow(path(g.x, g.y))
            if (sim.levelComplete) break
            if (jumped) { jumped = false; if (g.kind == "walk" && isJump(g.id)) tried[g.id] = (tried[g.id] ?: 0) + 1 else if (sidetracked.merge(g.mark, 1, Int::plus)!! % 4 == 0) tried[g.mark] = (tried[g.mark] ?: 0) + 1 else if (++fails > 60) { log("  gave up jumping"); if (afresh()) continue; return false }; settle(4); continue }
            if (fallen) { fallen = false; if (missed.merge(g.mark, 1, Int::plus)!! % 6 == 0) tried[g.mark] = (tried[g.mark] ?: 0) + 1; settle(20); continue }
            if (!ok) { if (!late || missed.merge(g.mark, 1, Int::plus)!! > 3) tried[g.mark] = (tried[g.mark] ?: 0) + 1    // the lift had gone: the goal itself was not tried yet
                if (++fails > 25) { log("  gave up"); if (afresh()) continue; return false }; settle(35); if (g.kind == "key") { /* try something else first */ val alt = gs.firstOrNull { it.kind != "key" } ?: return false; follow(path(alt.x, alt.y)) ; doGoal(alt) }; continue }
            doGoal(g)
        }
        return sim.levelComplete
    }
    /** how often a teleporter took the player elsewhere on the way to a goal */
    private val sidetracked = HashMap<Int, Int>()
    fun doGoal(g: Goal) {
        if (g.kind == "leap") { leap(g); return }
        if (g.kind == "boss") { tried[g.mark] = (tried[g.mark] ?: 0) + 1; settle(70); return }     // walk: Rules.fight does the rest; play: onTic engage fires for real
        if (g.kind == "key") { tried[-1 - g.id] = (tried[-1 - g.id] ?: 0) + 1; val t = sim.things.firstOrNull { it.id == g.id }; if (t != null && t.alive) { var n = 0; while (n++ < 14 && t.alive) drive(t.xRaw / 65536.0, t.yRaw / 65536.0); if (t.alive) log("    key at arm's length from ${sim.xUnits},${sim.yUnits}"); n = 0; while (n++ < 30 && t.alive) drive(t.xRaw / 65536.0, t.yRaw / 65536.0, 1.5) ; drive(g.x.toDouble(), g.y.toDouble()) }; settle(6); return }
        val l = L[g.id]; val a = V[l.v1]; val b = V[l.v2]; val n0 = cmds.size
        if (g.id in progress) fired.add(g.id)
        tried[g.id] = (tried[g.id] ?: 0) + 1
        val p = if (g.kind == "shoot") g.ax to g.ay else near(g.id)
        if (g.kind == "use" || g.kind == "shoot") { faceTo(Math.toDegrees(atan2(p.second - sim.yUnits, p.first - sim.xUnits)), g.x.toDouble(), g.y.toDouble())
            if (g.kind == "use") {
                // A press that never reaches the line (out of use range after a shove, facing turned by a
                // fight, another special absorbing the ray) must not count as the switch tried: with
                // monsters in, E4M2's floor switch was pressed from 75 units, silently did nothing, and
                // the +3000 tried penalty then ranked a teleporter above it for the rest of the run --
                // the E4M1<->E4M2 loop. Verify the activation event; if it is missing, close in and
                // press again before giving the goal up.
                var attempt = 0; var hit = false
                while (!hit && attempt++ < 4) {
                    if (attempt > 1) { stepPast(g.id, p)
                        var n = 0; while (n++ < 60 && hypot(g.x - sim.xUnits, g.y - sim.yUnits) > 6) drive(g.x.toDouble(), g.y.toDouble(), 6.0)
                        faceTo(Math.toDegrees(atan2(p.second - sim.yUnits, p.first - sim.xUnits)), g.x.toDouble(), g.y.toDouble()) }
                    val ev0 = sim.events.size; press()
                    hit = sim.events.drop(ev0).any { it is Simulator.Event.SpecialActivated && it.line == g.id }
                    if (!hit) log("    press line ${g.id} special ${live[g.id]} did not activate (attempt $attempt) at ${sim.xUnits.toInt()},${sim.yUnits.toInt()}") }
                val far = if (def(live[g.id])?.kind == SpecialKind.LIFT && l.tag != 0) noLift.filter { map.sectors[it].tag == l.tag } else emptyList()
                // rollback/bound first (R86 review M-2): the far-lift return must not
                // escape it, or a press that never landed on a lift line keeps its penalty
                if (hit) { pressFails.remove(g.id); progress.forEach { tried.remove(it) } } /* the way on may be open now */
                else { fired.remove(g.id); if ((pressFails.merge(g.id, 1, Int::plus) ?: 0) <= 3) tried[g.id] = ((tried[g.id] ?: 1) - 1).coerceAtLeast(0) }
                /* R86 M3: a press that never landed is not tried, no +3000 penalty -- but only the first
                   three failed visits per line (Op9 test-player v2 bound): a switch that can never be
                   pressed from its goal cell (E4M3 line 1186, special 135, pressed from 343,699 forever;
                   E6M1 has one too) otherwise keeps its rank and is retried without limit, wedging E9M7
                   at head 139cbdf (R87 replay: STUCK x3, kills 249/569). From the fourth failed visit
                   the tried penalty stands, as before M3. */
                if (far.isNotEmpty()) { for (r in far) called[r] = cmds.size; return }   // it waits three seconds: go now
                } else {
                // aimed for a lift that is up: from below, the shot ends at the first step
                if (verbose) log("    aims from ${sim.xUnits},${sim.yUnits}, meant ${g.x},${g.y}")
                val on = sim.playerSector; var n = 0; while (on in lifts && fl(on) < map.sectors[on].floorHeight && n++ < 300) tick(TicCmd())
                // a bullet: a rocket would only throw the player back
                if (sim.currentWeapon != "pistol") { tick(TicCmd()); tick(TicCmd(buttons = TicCmd.weaponButton(2))); for (w in 0 until 40) tick(TicCmd()) }
                // to the hair: a crack leaves no room for a degree
                n = 0; while (n++ < 40 && hypot(sim.momXRaw / 65536.0, sim.momYRaw / 65536.0) > .02) drive(g.x.toDouble(), g.y.toDouble(), 2.0)
                n = 0; while (n++ < 12) { val off = ang(Math.toDegrees(atan2(p.second - sim.yUnits, p.first - sim.xUnits)) - sim.angleDegrees); if (abs(off) < .02) break; tick(TicCmd(turn = (off * 100).roundToInt())) }
                val hit = sim.shotStats.gActivated; tick(TicCmd()); tick(TicCmd(buttons = TicCmd.BUTTON_FIRE)); settle(20)
                if (verbose && sim.shotStats.gActivated == hit) log("    missed from ${sim.xUnits},${sim.yUnits} z ${sim.zRaw shr 16} towards ${p.first.toInt()},${p.second.toInt()}, facing ${"%.1f".format(sim.angleDegrees)}, ${sim.shotStats}") } }
        else { val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()); val s = if (front(g.id, sim.xUnits, sim.yUnits)) -1 else 1
            val tx = p.first + (b.y - a.y) / len * 14 * s; val ty = p.second - (b.x - a.x) / len * 14 * s
            var t = 0; var ox = sim.xUnits; var oy = sim.yUnits; while (t++ < 40 && hypot(tx - sim.xUnits, ty - sim.yUnits) > 4) { drive(tx, ty); if (hypot(sim.xUnits - ox, sim.yUnits - oy) > 64) break; ox = sim.xUnits; oy = sim.yUnits }
            // a far lift waits three seconds: go now
            val far = if (def(live[g.id])?.kind == SpecialKind.LIFT && l.tag != 0) noLift.filter { map.sectors[it].tag == l.tag } else emptyList()
            if (far.isNotEmpty()) { for (r in far) called[r] = cmds.size; return }
            // clear the line altogether, so a floor that starts to move is not half under the player
            val fx = p.first + (b.y - a.y) / len * 44 * s; val fy = p.second - (b.x - a.x) / len * 44 * s
            if (!isJump(g.id) && reach(fx, fy) != null) { t = 0; while (t++ < 30 && hypot(fx - sim.xUnits, fy - sim.yUnits) > 4) drive(fx, fy) } }
        // give the thing time to move, unless it is a door that will not wait
        if (g.id in progress) settle(12) else settle(45)
    }
}
