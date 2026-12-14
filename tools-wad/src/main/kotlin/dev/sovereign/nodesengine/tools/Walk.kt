package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import dev.sovereign.nodesengine.vanilla.VanillaContent
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Headless walkthrough (M2-6): tools-wad walk <wad> <map> <script> <outdir>
 *
 * Script format, one directive per line (# = comment):
 *   run <tics> <forward> <side> <turnDegPerTic> [use]
 *   goto <x> <y>          steer to a waypoint (deterministic controller;
 *                         the ticcmds it emits are what gets recorded)
 *   face <degrees>        turn in place to an absolute heading
 *   use                   press use for one tic
 *   wait <tics>
 *   frame <name>          render a frame at this point
 *
 * Output: frame PNGs, state.log (tic/x/y/z/angle/hash per frame), and
 * walk.sntc (recorded ticcmd stream). The walk is run twice; the CLI
 * fails loudly if the two state hashes differ (replay acceptance).
 */
object Walk {
    data class FrameMark(val name: String, val tic: Int, val frameSha256: String, val stateSha256: String)
    data class Result(
        val cmds: List<TicCmd>,
        val frames: List<FrameMark>,
        val finalStateHash: String,
        val log: String,
        val levelComplete: Boolean,
        val events: List<String>,
        val endX: Double, val endY: Double, val endZ: Double,
    )

    sealed interface Outcome {
        data class Ok(val result: Result, val pngs: Map<String, ByteArray>) : Outcome
        data class Err(val message: String) : Outcome
    }

    fun registries(): EngineRegistries = EngineRegistries().also { VanillaContent.registerInto(it) }

    fun walk(wadBytes: ByteArray, mapName: String, script: String, seed: Int = 42): Outcome {
        val wad = when (val r = WadParser.parse(wadBytes)) {
            is WadResult.Err -> return Outcome.Err("WAD parse error: ${r.error}")
            is WadResult.Ok -> r.wad
        }
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> return Outcome.Err("map load error: ${r.error}")
            is MapResult.Ok -> r.map
        }
        val graphics = Graphics(wad)
        val sim = Simulator(map, registries(), seed)
        val cmds = mutableListOf<TicCmd>()
        val frames = mutableListOf<FrameMark>()
        val pngs = LinkedHashMap<String, ByteArray>()
        val log = StringBuilder()

        fun step(cmd: TicCmd) {
            cmds += cmd.clamped()
            sim.tick(cmd)
        }
        fun markFrame(name: String) {
            val frame = Renderer.render(sim.toMapData(), graphics, sim.camera())
            pngs[name] = FrameExport.toPng(frame, graphics)
            frames += FrameMark(name, sim.tic, frame.sha256(), sim.stateHash())
            log.appendLine(
                "frame $name tic=${sim.tic} x=${"%.1f".format(sim.xUnits)} " +
                    "y=${"%.1f".format(sim.yUnits)} z=${"%.1f".format(sim.zUnits)} " +
                    "angle=${"%.1f".format(sim.angleDegrees)} " +
                    "frameSha256=${frame.sha256()} stateSha256=${sim.stateHash()}"
            )
        }

        for ((lineNo, rawLine) in script.lines().withIndex()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"))
            fun err(message: String) = Outcome.Err("script line ${lineNo + 1}: $message")
            when (parts[0]) {
                "run" -> {
                    if (parts.size < 5) return err("run needs <tics> <forward> <side> <turnDegPerTic> [use]")
                    val tics = parts[1].toIntOrNull() ?: return err("bad tics")
                    val forward = parts[2].toIntOrNull() ?: return err("bad forward")
                    val side = parts[3].toIntOrNull() ?: return err("bad side")
                    val turn = parts[4].toDoubleOrNull() ?: return err("bad turn")
                    val buttons = if (parts.getOrNull(5) == "use") TicCmd.BUTTON_USE else 0
                    repeat(tics) { step(TicCmd(forward, side, (turn * 100).toInt(), buttons)) }
                }
                "wait" -> repeat(parts.getOrNull(1)?.toIntOrNull() ?: return err("bad wait")) {
                    step(TicCmd.EMPTY)
                }
                "use" -> {
                    step(TicCmd(buttons = TicCmd.BUTTON_USE))
                    step(TicCmd.EMPTY)
                }
                "face" -> {
                    val target = parts.getOrNull(1)?.toDoubleOrNull() ?: return err("bad face")
                    var guard = 0
                    while (guard++ < 200) {
                        var delta = (target - sim.angleDegrees) % 360.0
                        if (delta > 180) delta -= 360
                        if (delta < -180) delta += 360
                        if (abs(delta) < 0.6) break
                        val turnDeg = delta.coerceIn(-3.0, 3.0)
                        step(TicCmd(turn = (turnDeg * 100).toInt()))
                    }
                }
                "goto" -> {
                    val tx = parts.getOrNull(1)?.toDoubleOrNull() ?: return err("bad goto x")
                    val ty = parts.getOrNull(2)?.toDoubleOrNull() ?: return err("bad goto y")
                    var guard = 0
                    var lastDist = Double.MAX_VALUE
                    var stuckTics = 0
                    while (guard++ < 35 * 60) {
                        val dx = tx - sim.xUnits; val dy = ty - sim.yUnits
                        val dist = kotlin.math.hypot(dx, dy)
                        if (dist < 32.0) break
                        if (dist > lastDist - 0.05) stuckTics++ else stuckTics = 0
                        lastDist = dist
                        if (stuckTics > 175) {
                            log.appendLine("goto $tx $ty STUCK at x=${sim.xUnits} y=${sim.yUnits}")
                            break
                        }
                        val desired = Math.toDegrees(atan2(dy, dx))
                        var delta = (desired - sim.angleDegrees) % 360.0
                        if (delta > 180) delta -= 360
                        if (delta < -180) delta += 360
                        // Face the waypoint before driving; drive only
                        // when roughly aligned, slower when close.
                        val turnDeg = delta.coerceIn(-4.0, 4.0)
                        val forward = when {
                            abs(delta) >= 12 -> 0
                            dist < 64 -> 25
                            else -> 50
                        }
                        step(TicCmd(forward = forward, turn = (turnDeg * 100).toInt()))
                    }
                    // Bleed momentum so the next directive starts clean.
                    repeat(12) { step(TicCmd.EMPTY) }
                }
                "frame" -> markFrame(parts.getOrNull(1) ?: return err("frame needs a name"))
                else -> return err("unknown directive '${parts[0]}'")
            }
        }
        log.appendLine(
            "end tic=${sim.tic} x=${"%.1f".format(sim.xUnits)} y=${"%.1f".format(sim.yUnits)} " +
                "z=${"%.1f".format(sim.zUnits)} levelComplete=${sim.levelComplete} " +
                "stateSha256=${sim.stateHash()}"
        )
        return Outcome.Ok(
            Result(
                cmds, frames, sim.stateHash(), log.toString(), sim.levelComplete,
                sim.events.map { it.toString() }, sim.xUnits, sim.yUnits, sim.zUnits,
            ),
            pngs,
        )
    }

    /** Replay a recorded stream; returns final state hash or error. */
    fun replay(wadBytes: ByteArray, mapName: String, streamBytes: ByteArray): String {
        val decoded = when (val r = TicStream.decode(streamBytes)) {
            is TicStream.Result.Err -> return "ERROR: ${r.message}"
            is TicStream.Result.Ok -> r
        }
        val wad = when (val r = WadParser.parse(wadBytes)) {
            is WadResult.Err -> return "ERROR: ${r.error}"
            is WadResult.Ok -> r.wad
        }
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> return "ERROR: ${r.error}"
            is MapResult.Ok -> r.map
        }
        val sim = Simulator(map, registries(), decoded.seed)
        decoded.cmds.forEach { sim.tick(it) }
        return sim.stateHash()
    }
}

fun walkMain(args: Array<String>) {
    if (args.size < 5) {
        println("usage: tools-wad walk <file.wad> <map> <script.txt> <outdir>")
        return
    }
    val wadBytes = File(args[1]).readBytes()
    val script = File(args[3]).readText()
    val outDir = File(args[4]).apply { mkdirs() }
    when (val outcome = Walk.walk(wadBytes, args[2], script)) {
        is Walk.Outcome.Err -> println("ERROR: ${outcome.message}")
        is Walk.Outcome.Ok -> {
            val result = outcome.result
            for ((name, png) in outcome.pngs) File(outDir, "$name.png").writeBytes(png)
            File(outDir, "state.log").writeText(result.log)
            val stream = TicStream.encode(42, result.cmds)
            File(outDir, "walk.sntc").writeBytes(stream)
            val replayHash = Walk.replay(wadBytes, args[2], stream)
            println(result.log.trim())
            println("events: ${result.events}")
            println("replay stateSha256=$replayHash match=${replayHash == result.finalStateHash}")
            if (replayHash != result.finalStateHash) {
                println("ERROR: replay diverged")
                kotlin.system.exitProcess(1)
            }
        }
    }
}
