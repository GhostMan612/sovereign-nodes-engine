package testplayer

import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.render.Viewport
import dev.sovereign.nodesengine.tools.FrameExport
import dev.sovereign.nodesengine.wad.Graphics
import java.io.File

/**
 * Pictures from the running game along the recorded walk. With nothing named: three for each join, through
 * the player's eyes: a second before it, inside it, and a moment into the next map.
 * A picture of your own is TIC=NAME, or TIC:X,Y,ANGLE=NAME for a camera that stands somewhere else.
 */
fun shots(ask: Ask): Boolean {
    class Shot(val tic: Int, val camera: Camera?, val name: String)
    val w = Common.wad(ask.wads); val facts = Facts.of(w, ask.map); val map = Common.noMonsters(Common.map(w, ask.map), facts)
    val route = Route.load(File(ask.out, "route.txt"), ask.map, map.linedefs.size); val wanted = ArrayList<Shot>()
    for (s in ask.shots) {
        val spec = Regex("(\\d+)(?::(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+))?=([A-Za-z0-9_-]+)").matchEntire(s) ?: throw Stop("can't read \"$s\": use TIC=NAME or TIC:X,Y,ANGLE=NAME")
        val (tic, x, y, angle, name) = spec.destructured
        wanted += Shot(tic.toInt(), if (x.isEmpty()) null else Camera(x.toDouble(), y.toDouble(), angle.toDouble()), name)
    }
    if (wanted.isEmpty()) {
        if (facts == null) throw Stop("${ask.map} has no joins, so name the pictures: TIC=NAME or TIC:X,Y,ANGLE=NAME")
        val scout = Replay(Common.sim(map, facts = facts), facts, route); val inside = LinkedHashMap<Join, Int>(); val after = HashMap<Join, Int>()
        while (scout.left > 0) { scout.next(); val s = scout.sim.playerSector; val j = facts.joinOf(s)
            if (j != null) inside.putIfAbsent(j, scout.tic) else inside.keys.lastOrNull()?.let { after.putIfAbsent(it, scout.tic) } }
        for ((j, tic) in inside) { wanted += Shot(maxOf(1, tic - 35), null, "${j.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}-1-before"); wanted += Shot(tic, null, "${j.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}-2-inside")
            after[j]?.let { wanted += Shot(minOf(route.cmds.size, it + 8), null, "${j.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}-3-next-map") } }
        val missed = facts.joins - inside.keys; if (missed.isNotEmpty()) println("the walk never crossed ${missed.joinToString { it.name }}")
    }
    wanted.firstOrNull { it.tic !in 1..route.cmds.size }?.let { throw Stop("tic ${it.tic} is outside the walk, which has ${route.cmds.size}") }
    val graphics = Graphics(w); val r = Replay(Common.sim(map, facts = facts), facts, route); val dir = File(ask.out, "shots").also { it.mkdirs() }
    for (s in wanted.sortedBy { it.tic }) {
        while (r.tic < s.tic) r.next()
        val picture = Renderer.render(r.sim.toMapData(), graphics, s.camera ?: r.sim.camera(), tic = r.sim.tic, viewport = Viewport(960, 540))
        File(dir, "${s.name}.png").writeBytes(FrameExport.toPng(picture, graphics))
        println("${s.name}.png: tic ${s.tic}, player at ${r.sim.xUnits.toInt()},${r.sim.yUnits.toInt()} facing ${r.sim.angleDegrees.toInt()}")
    }
    println("shots: ${wanted.size} pictures in $dir")
    return true
}
