package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.audio.AudioEngine
import dev.sovereign.nodesengine.audio.WavEncoder
import dev.sovereign.nodesengine.core.ArenaPadInstall
import dev.sovereign.nodesengine.core.BuildKind
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.Id24Lumps
import dev.sovereign.nodesengine.core.installArenaPads
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import dev.sovereign.nodesengine.ext.SovereignContent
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
 *   fire [tics]           hold fire
 *   weapon <slot>         select weapon slot 1-7
 *   aim                   face nearest living monster (controller;
 *                         recorded ticcmds are the replay truth)
 *   shoot [maxTics]       aim+fire until nearest monster dies/timeout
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
        val kills: Int = 0, val totalMonsters: Int = 0,
        val health: Int = 100, val items: Int = 0, val secrets: Int = 0,
        val skill: Int = 4,
        // M5: populated only when an AudioEngine is passed to walk().
        val soundLog: List<String> = emptyList(),
        val audioWav: ByteArray = ByteArray(0),
        val audioPeak: Float = 0f,
    )

    sealed interface Outcome {
        data class Ok(val result: Result, val pngs: Map<String, ByteArray>) : Outcome
        data class Err(val message: String) : Outcome
    }

    fun registries(): EngineRegistries = EngineRegistries().also {
        VanillaContent.registerInto(it)
        dev.sovereign.nodesengine.vanilla.BoomContent.registerInto(it)
        SovereignContent.registerInto(it)
        // ArenaPad production caller (Round3), LAST for the 3110-3112
        // preflight. Walk registries carry Sovereign content, so the
        // install gate is evaluated as SOVEREIGN_EXTENDED/CONTINUOUS;
        // the walk Simulator itself still defaults VANILLA_STRICT.
        // No pads declared today = NoPads, walk/anchor unchanged.
        // A denial is a bake failure: fail loud, never record an
        // attract against an unpermitted pad.
        val install = installArenaPads(
            it, EngineProfile.SOVEREIGN_EXTENDED, CampaignMode.CONTINUOUS,
            build = BuildKind.PERSONAL)
        if (install is ArenaPadInstall.Denied)
            error("ArenaPad denied: ${install.reasons.joinToString("; ")}")
    }

    fun walk(wadBytes: ByteArray, mapName: String, script: String, seed: Int = 42, audio: AudioEngine? = null, eyes: EyesRecorder? = null): Outcome =
        walk(listOf(wadBytes), mapName, script, seed, audio, eyes)

    /** Multi-WAD walk (Op1): IWAD + PWADs merged in list order,
     *  later lumps win — the same merge the baked pack runs. */
    fun walk(wadBytesList: List<ByteArray>, mapName: String, script: String, seed: Int = 42, audio: AudioEngine? = null, eyes: EyesRecorder? = null): Outcome {
        val parsed = ArrayList<dev.sovereign.nodesengine.wad.WadFile>()
        for (bytes in wadBytesList) {
            when (val r = WadParser.parse(bytes)) {
                is WadResult.Err -> return Outcome.Err("WAD parse error: ${r.error}")
                is WadResult.Ok -> parsed += r.wad
            }
        }
        if (parsed.isEmpty()) return Outcome.Err("WAD parse error: no files")
        val wad = WadParser.merge(parsed)
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> return Outcome.Err("map load error: ${r.error}")
            is MapResult.Ok -> r.map
        }
        val graphics = Graphics(wad)
        val skill = script.lineSequence()
            .map { it.substringBefore('#').trim() }
            .firstOrNull { it.startsWith("skill ") }
            ?.removePrefix("skill ")?.trim()?.toIntOrNull()?.coerceIn(1, 5) ?: 4
        // R75: parse ID24/UMAPINFO from the merged wad and hand the
        // map's entry to the sim, like EngineHost does. The walk sim
        // stays VANILLA_STRICT, so playsim consumption (boss
        // actions/music/statics) remains inert and state hashes /
        // walk anchors do not move; the declared skytexture is
        // applied cosmetically at frame export (Eyes.renderFrame).
        val regs = registries()
        Id24Lumps.loadInto(wad, regs)
        val sim = Simulator(map, regs, seed, skill,
            umapInfo = regs.id24.umapInfo?.mapNamed(mapName))
        val cmds = mutableListOf<TicCmd>()
        val frames = mutableListOf<FrameMark>()
        val pngs = LinkedHashMap<String, ByteArray>()
        val log = StringBuilder()

        eyes?.onTic(sim, map, graphics, TicCmd.EMPTY) // tic-0 capture
        val audioFrames = mutableListOf<FloatArray>()
        fun step(cmd: TicCmd) {
            cmds += cmd.clamped()
            sim.tick(cmd)
            eyes?.onTic(sim, map, graphics, cmd)
            if (audio != null) {
                // M5 cosmetic: drain events + render one tic of audio
                // (44100/35 = 1260 frames). Never feeds back into sim.
                audio.consumeSimEvents(sim)
                audioFrames += audio.render(audio.sampleRate / Simulator.TICS_PER_SECOND)
            }
        }
        fun markFrame(name: String) {
            // Render at sim tic: tic=0 froze animated decor/sky in
            // every walk frame (same freeze Eyes had pre-r4).
            // R75: same composition as eyes/device (UMAPINFO sky +
            // view weapon). Frame sha changes where a weapon lump
            // or a non-SKY1 declared sky is present; state hash
            // is untouched (cosmetic layer only).
            val frame = Eyes.renderFrame(sim, graphics)
            pngs[name] = FrameExport.toPng(frame, graphics)
            frames += FrameMark(name, sim.tic, frame.sha256(), sim.stateHash())
            log.appendLine(
                "frame $name tic=${sim.tic} health=${sim.health} kills=${sim.killCount} x=${"%.1f".format(sim.xUnits)} " +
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
                    // D5 round 6 diagnostic: where the use ray fired.
                    log.appendLine(
                        "use tic=${sim.tic} x=${"%.1f".format(sim.xUnits)} " +
                            "y=${"%.1f".format(sim.yUnits)} " +
                            "angle=${"%.1f".format(sim.angleDegrees)}"
                    )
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
                "skill" -> Unit // parsed before sim construction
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
                "fire" -> {
                    val tics = parts.getOrNull(1)?.toIntOrNull() ?: 1
                    repeat(tics) { step(TicCmd(buttons = TicCmd.BUTTON_FIRE)) }
                    step(TicCmd.EMPTY)
                }
                "weapon" -> {
                    val slot = parts.getOrNull(1)?.toIntOrNull() ?: return err("bad weapon slot")
                    step(TicCmd(buttons = TicCmd.weaponButton(slot)))
                    repeat(10) { step(TicCmd.EMPTY) }
                }
                "aim", "shoot" -> {
                    val maxTics = if (parts[0] == "shoot") {
                        parts.getOrNull(1)?.toIntOrNull() ?: 350
                    } else 1
                    var guard = 0
                    while (guard++ < maxTics) {
                        val target = sim.things
                            .filter {
                                it.alive && it.isMonster &&
                                    sim.lineOfSight(
                                        sim.xRawForAim(), sim.yRawForAim(), sim.zRawForAim(),
                                        it.xRaw, it.yRaw, it.zRaw + (32 shl 16),
                                    )
                            }
                            .minByOrNull {
                                val dx = it.xUnitsForAim() - sim.xUnits
                                val dy = it.yUnitsForAim() - sim.yUnits
                                dx * dx + dy * dy
                            } ?: break
                        val desired = Math.toDegrees(
                            atan2(target.yUnitsForAim() - sim.yUnits, target.xUnitsForAim() - sim.xUnits)
                        )
                        var delta = (desired - sim.angleDegrees) % 360.0
                        if (delta > 180) delta -= 360
                        if (delta < -180) delta += 360
                        val turnDeg = delta.coerceIn(-4.0, 4.0)
                        val buttons = if (parts[0] == "shoot" && abs(delta) < 3.0) {
                            TicCmd.BUTTON_FIRE
                        } else 0
                        // Controller strafes/backpedals while shooting
                        // (recorded ticcmds remain the replay truth).
                        val distToTarget = kotlin.math.hypot(
                            target.xUnitsForAim() - sim.xUnits,
                            target.yUnitsForAim() - sim.yUnits,
                        )
                        val side = if (parts[0] == "shoot") {
                            if ((guard / 14) % 2 == 0) 25 else -25
                        } else 0
                        val forward = if (parts[0] == "shoot" && distToTarget < 160) -20 else 0
                        step(
                            TicCmd(
                                forward = forward, side = side,
                                turn = (turnDeg * 100).toInt(), buttons = buttons,
                            )
                        )
                        if (parts[0] == "aim" && abs(delta) < 0.6) break
                        if (sim.playerDead) break
                    }
                    step(TicCmd.EMPTY)
                }
                "frame" -> markFrame(parts.getOrNull(1) ?: return err("frame needs a name"))
                else -> return err("unknown directive '${parts[0]}'")
            }
        }
        eyes?.force(sim, map, graphics, "end")
        log.appendLine(
            "end tic=${sim.tic} x=${"%.1f".format(sim.xUnits)} y=${"%.1f".format(sim.yUnits)} " +
                "z=${"%.1f".format(sim.zUnits)} levelComplete=${sim.levelComplete} " +
                "health=${sim.health} kills=${sim.killCount}/${sim.totalMonsters} " +
                "items=${sim.itemCount} secrets=${sim.secretCount} " +
                "stateSha256=${sim.stateHash()}"
        )
        return Outcome.Ok(
            Result(
                cmds, frames, sim.stateHash(), log.toString(), sim.levelComplete,
                sim.events.map { it.toString() }, sim.xUnits, sim.yUnits, sim.zUnits,
                sim.killCount, sim.totalMonsters, sim.health, sim.itemCount, sim.secretCount,
                skill,
                soundLog = audio?.eventLog?.map {
                    "tic=${it.tic} ${it.logical} gain=${"%.3f".format(it.gain)} " +
                        "pan=${"%.3f".format(it.pan)}${if (it.missing) " MISSING" else ""}"
                } ?: emptyList(),
                audioWav = if (audio != null) WavEncoder.encode(
                    FloatArray(audioFrames.sumOf { it.size }).also { all ->
                        var at = 0
                        for (chunk in audioFrames) { chunk.copyInto(all, at); at += chunk.size }
                    }, audio.sampleRate) else ByteArray(0),
                audioPeak = audioFrames.maxOfOrNull { chunk ->
                    chunk.maxOfOrNull { kotlin.math.abs(it) } ?: 0f } ?: 0f,
            ),
            pngs,
        )
    }

    private fun Simulator.xRawForAim(): Int = (xUnits * 65536).toInt()
    private fun Simulator.yRawForAim(): Int = (yUnits * 65536).toInt()
    private fun Simulator.zRawForAim(): Int = ((zUnits + 41) * 65536).toInt()
    private fun Simulator.ThingState.xUnitsForAim(): Double = xRaw / 65536.0
    private fun Simulator.ThingState.yUnitsForAim(): Double = yRaw / 65536.0

    /** Replay a recorded stream; returns final state hash or error. */
    fun replay(wadBytes: ByteArray, mapName: String, streamBytes: ByteArray): String =
        replay(listOf(wadBytes), mapName, streamBytes)

    fun replay(wadBytesList: List<ByteArray>, mapName: String, streamBytes: ByteArray): String {
        val decoded = when (val r = TicStream.decode(streamBytes)) {
            is TicStream.Result.Err -> return "ERROR: ${r.message}"
            is TicStream.Result.Ok -> r
        }
        val parsed = ArrayList<dev.sovereign.nodesengine.wad.WadFile>()
        for (bytes in wadBytesList) {
            when (val r = WadParser.parse(bytes)) {
                is WadResult.Err -> return "ERROR: ${r.error}"
                is WadResult.Ok -> parsed += r.wad
            }
        }
        if (parsed.isEmpty()) return "ERROR: no WAD files"
        val wad = WadParser.merge(parsed)
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> return "ERROR: ${r.error}"
            is MapResult.Ok -> r.map
        }
        val regs = registries()
        Id24Lumps.loadInto(wad, regs)
        val sim = Simulator(map, regs, decoded.seed, decoded.skill,
            umapInfo = regs.id24.umapInfo?.mapNamed(mapName))
        decoded.cmds.forEach { sim.tick(it) }
        return sim.stateHash()
    }
}

fun walkMain(args: Array<String>) {
    if (args.size < 5) {
        println("usage: tools-wad walk <iwad.wad>[+<pwad.wad>...] <map> <script.txt> <outdir> [--eyes-every N] [--eyes-out dir]")
        return
    }
    // Multi-WAD: '+'-joined paths in load order (IWAD first).
    val wadBytesList = args[1].split('+').map { File(it).readBytes() }
    val script = File(args[3]).readText()
    val outDir = File(args[4]).apply { mkdirs() }
    val eyesEvery = args.toList().windowed(2).firstOrNull { it[0] == "--eyes-every" }
        ?.get(1)?.toIntOrNull() ?: 0
    val eyes = if (eyesEvery > 0) EyesRecorder(eyesEvery) else null
    when (val outcome = Walk.walk(wadBytesList, args[2], script, eyes = eyes)) {
        is Walk.Outcome.Err -> println("ERROR: ${outcome.message}")
        is Walk.Outcome.Ok -> {
            val result = outcome.result
            for ((name, png) in outcome.pngs) File(outDir, "$name.png").writeBytes(png)
            File(outDir, "state.log").writeText(result.log)
            val stream = TicStream.encode(42, result.cmds, result.skill)
            File(outDir, "walk.sntc").writeBytes(stream)
            val replayHash = Walk.replay(wadBytesList, args[2], stream)
            if (eyes != null) {
                val eyesDir = File(args.toList().windowed(2).firstOrNull { it[0] == "--eyes-out" }
                    ?.get(1) ?: File(outDir, "eyes").path)
                Eyes.writeSession(eyesDir, eyes.captures)
                println("eyes: ${eyes.captures.size} captures, ${eyes.stuck.events} stuck events -> $eyesDir")
            }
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
