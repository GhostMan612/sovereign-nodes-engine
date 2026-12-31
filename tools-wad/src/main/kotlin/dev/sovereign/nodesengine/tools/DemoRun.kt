package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.sim.DemoCodec
import dev.sovereign.nodesengine.sim.DemoCorpus
import dev.sovereign.nodesengine.sim.DemoIsolation
import dev.sovereign.nodesengine.sim.DemoResult
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.GameMode
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import dev.sovereign.nodesengine.wad.detectGameMode
import java.io.File

/**
 * D5 corpus CLI: tools-wad demo <file.wad> [DEMO1 DEMO2 ...]
 * Runs each demo lump (default DEMO1-4 present in the WAD) through
 * the VANILLA_STRICT corpus harness and prints the honest verdict.
 * Multiplayer demos run the console player only and say so.
 * No demo/WAD data is written anywhere.
 */
fun demoMain(args: Array<String>) {
    if (args.size < 2) {
        println("usage: tools-wad demo <file.wad> [--ladder|--rung=X] [--eyes-every N] [--eyes-out dir] [DEMO1 DEMO2 ...]")
        return
    }
    val wad = when (val r = WadParser.parse(File(args[1]).readBytes())) {
        is WadResult.Err -> { println("ERROR: ${r.error}"); return }
        is WadResult.Ok -> r.wad
    }
    val doom2 = wad.detectGameMode() in
        setOf(GameMode.DOOM2, GameMode.FINAL_DOOM_TNT, GameMode.FINAL_DOOM_PLUTONIA)
    // D5 round 5: `demo <wad> --ladder [DEMO1 ...]` runs all four
    // isolation rungs per demo; default remains the FULL corpus.
    val eyesEvery = args.toList().windowed(2).firstOrNull { it[0] == "--eyes-every" }
        ?.get(1)?.toIntOrNull() ?: 0
    val eyesOut = args.toList().windowed(2).firstOrNull { it[0] == "--eyes-out" }?.get(1)
    val cleanArgs = args.toList().let { list ->
        val out = mutableListOf<String>(); var skip = false
        for (a in list) {
            if (skip) { skip = false; continue }
            if (a == "--eyes-every" || a == "--eyes-out") { skip = true; continue }
            out += a
        }
        out
    }
    val ladder = cleanArgs.getOrNull(2) == "--ladder"
    val rest = (if (ladder) cleanArgs.drop(3) else cleanArgs.drop(2)).filter { !it.startsWith("--rung=") }
    val names = if (rest.isNotEmpty()) rest
        else listOf("DEMO1", "DEMO2", "DEMO3", "DEMO4").filter { wad.has(it) }
    if (names.isEmpty()) { println("no DEMO lumps found"); return }
    for (name in names) {
        val lump = wad.lump(name)
        if (lump == null) { println("$name: missing"); continue }
        val demo = when (val r = DemoCodec.decode(lump.data)) {
            is DemoResult.Err -> { println("$name: DECODE ERROR ${r.message}"); continue }
            is DemoResult.Ok -> r.demo
        }
        val h = demo.header
        val mapName = h.mapName(doom2)
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> { println("$name: map $mapName load error ${r.error}"); continue }
            is MapResult.Ok -> r.map
        }
        // D5 round 31: --rung=<name> runs one isolation rung
        // (player-path experiments judged PLAYER_ONLY first).
        val rungArg = cleanArgs.firstOrNull { it.startsWith("--rung=") }
            ?.removePrefix("--rung=")
        val rungs = when {
            rungArg != null -> listOf(DemoIsolation.valueOf(rungArg))
            ladder -> DemoIsolation.entries
            else -> listOf(DemoIsolation.FULL)
        }
        for (rung in rungs) {
            // Agent eyes: interval captures + first-divergence anchors
            // (first use-miss, first damage, death, completion).
            val graphics = if (eyesEvery > 0) Graphics(wad) else null
            val eyes = if (eyesEvery > 0) EyesRecorder(eyesEvery) else null
            var prevUse = false; var prevHealth = 100; var eventCursor = 0
            var anchoredUseMiss = false; var anchoredDamage = false
            var anchoredDeath = false; var anchoredComplete = false
            val observer: ((Simulator, Int, dev.sovereign.nodesengine.sim.TicCmd) -> Unit)? =
                if (eyes != null && graphics != null) { sim, _, cmd ->
                    if (eyes.captures.isEmpty()) eyes.force(sim, map, graphics, "start")
                    eyes.onTic(sim, map, graphics, cmd)
                    val newEvents = sim.events.subList(eventCursor, sim.events.size)
                    eventCursor = sim.events.size
                    if (cmd.use && !prevUse && !anchoredUseMiss &&
                        newEvents.none {
                            it is Simulator.Event.SpecialActivated ||
                                it is Simulator.Event.LockedDoor
                        }
                    ) {
                        anchoredUseMiss = true
                        eyes.force(sim, map, graphics, "FIRST-USE-MISS")
                    }
                    prevUse = cmd.use
                    if (!anchoredDamage && sim.health < prevHealth) {
                        anchoredDamage = true
                        eyes.force(sim, map, graphics, "FIRST-DAMAGE")
                    }
                    prevHealth = sim.health
                    if (sim.playerDead && !anchoredDeath) {
                        anchoredDeath = true
                        eyes.force(sim, map, graphics, "DEATH")
                    }
                    if (sim.levelComplete && !anchoredComplete) {
                        anchoredComplete = true
                        eyes.force(sim, map, graphics, "COMPLETE")
                    }
                } else null
            val report = DemoCorpus.run(demo, map, Walk.registries(),
                isolation = rung, observer = observer)
            if (eyes != null) {
                val dir = File(eyesOut ?: "eyes-out", "$name-$rung")
                Eyes.writeSession(dir, eyes.captures)
                println("eyes $name rung=$rung: ${eyes.captures.size} captures, " +
                    "${eyes.stuck.events} stuck events -> $dir")
            }
            println(
                "$name rung=$rung map=$mapName skill=${h.skill} version=${h.version} " +
                    "players=${h.playerCount} tics=${demo.ticCount} run=${report.ticsRun} " +
                    "verdict=${report.verdict} completionTic=${report.completionTic} deathTic=${report.deathTic} " +
                    "firstDamage=${report.firstDamageTic} health=${report.health} " +
                    "kills=${report.kills}/${report.totalMonsters} kills350=${report.killsCheckpoints} " +
                    "items=${report.items} secrets=${report.secrets} " +
                    "stuck=${report.stuckTics} sectors=${report.sectorsVisited} " +
                    "finalPos=${report.finalXUnits},${report.finalYUnits} " +
                    "shots=${report.shotsFired} ammo=${report.finalAmmo} " +
                    "awakePeak=${report.awakePeak}@${report.awakePeakTic} " +
                    "firstAwake=${report.firstAwakeTic} firstContact=${report.firstContactTic} " +
                    "awake=${report.awakeAtDeath} dmgBy=${report.playerDamageByType} " +
                    "zshadow=${report.zShadow} hash=${report.finalHash} " +
                    "trace=${report.trace}"
            )
        }
    }
}
