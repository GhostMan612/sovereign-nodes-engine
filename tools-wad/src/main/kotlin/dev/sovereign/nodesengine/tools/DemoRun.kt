package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.sim.DemoCodec
import dev.sovereign.nodesengine.sim.DemoCorpus
import dev.sovereign.nodesengine.sim.DemoResult
import dev.sovereign.nodesengine.wad.GameMode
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
        println("usage: tools-wad demo <file.wad> [DEMO1 DEMO2 ...]")
        return
    }
    val wad = when (val r = WadParser.parse(File(args[1]).readBytes())) {
        is WadResult.Err -> { println("ERROR: ${r.error}"); return }
        is WadResult.Ok -> r.wad
    }
    val doom2 = wad.detectGameMode() in
        setOf(GameMode.DOOM2, GameMode.FINAL_DOOM_TNT, GameMode.FINAL_DOOM_PLUTONIA)
    val names = if (args.size > 2) args.drop(2)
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
        val report = DemoCorpus.run(demo, map, Walk.registries())
        println(
            "$name map=$mapName skill=${h.skill} version=${h.version} " +
                "players=${h.playerCount} tics=${demo.ticCount} run=${report.ticsRun} " +
                "verdict=${report.verdict} completionTic=${report.completionTic} deathTic=${report.deathTic} " +
                "health=${report.health} kills=${report.kills}/${report.totalMonsters} " +
                "items=${report.items} secrets=${report.secrets} " +
                "stuck=${report.stuckTics} awake=${report.awakeAtDeath} dmgBy=${report.playerDamageByType} hash=${report.finalHash}"
        )
    }
}
