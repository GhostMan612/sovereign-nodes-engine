package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.DirectorMath
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.game.PlayerCarryover
import dev.sovereign.nodesengine.game.VirtualSeamTransit
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.File

/**
 * Virtual seam prototype proof (16 Dec 2026), headless:
 *   tools-wad seam <iwad> <seam-chamber.wad> <e1m1-script.txt> <outdir>
 * Bot completes E1M1 (Freedoom geometry in practice), checkpoint +
 * director budget captured at seam entry (within-chapter: no toll),
 * bot walks the generated chamber while E1M2 "streams" (preload during
 * ride tics), far door, then E1M2 entered with carryover applied.
 * No WAD data is written to the repo; chamber WAD is generated locally
 * by scripts/virtual-seam/build_seam_chamber.py (original geometry).
 */
fun seamMain(args: Array<String>) {
    if (args.size < 5) {
        println("usage: tools-wad seam <iwad> <seam-chamber.wad> <e1m1-script.txt> <outdir>")
        return
    }
    val iwadBytes = File(args[1]).readBytes()
    val chamberBytes = File(args[2]).readBytes()
    val script = File(args[3]).readText()
    val outDir = File(args[4]).apply { mkdirs() }
    val log = StringBuilder()
    fun say(line: String) { println(line); log.appendLine(line) }

    // 1. Bot completes E1M1.
    val walk = when (val o = Walk.walk(iwadBytes, "E1M1", script)) {
        is Walk.Outcome.Err -> { println("ERROR: ${o.message}"); return }
        is Walk.Outcome.Ok -> o.result
    }
    say("e1m1 levelComplete=${walk.levelComplete} tic=${walk.cmds.size} health=${walk.health} " +
        "kills=${walk.kills}/${walk.totalMonsters} hash=${walk.finalStateHash}")
    check(walk.levelComplete) { "E1M1 script did not complete" }

    val iwad = (WadParser.parse(iwadBytes) as WadResult.Ok).wad
    val chamberWad = (WadParser.parse(chamberBytes) as WadResult.Ok).wad
    val merged = WadParser.merge(listOf(iwad, chamberWad))
    val settings = CampaignSettings(CampaignMode.CONTINUOUS)

    // Replay E1M1 ticcmds to capture true exit carryover.
    val e1m1 = (MapLoader.load(iwad, "E1M1") as MapResult.Ok).map
    val sim1 = Simulator(e1m1, Walk.registries(), 42, walk.skill,
        EngineProfile.SOVEREIGN_EXTENDED, settings, chapterIndex = 0)
    for (cmd in walk.cmds) sim1.tick(cmd)
    check(sim1.stateHash() == walk.finalStateHash) { "E1M1 replay hash mismatch" }
    val finished = PlayerCarryover.from(sim1)

    // 2. Seam entry: checkpoint, no toll within chapter, director priced
    //    against E1M2 authored baseline (placed monster director costs).
    val e1m2 = (MapLoader.load(iwad, "E1M2") as MapResult.Ok).map
    val registries = Walk.registries()
    val baseline = DirectorMath.baselineThreat(
        e1m2.things.mapNotNull { t ->
            registries.things.all().firstOrNull { it.id.editorNumber == t.type }
                ?.takeIf { it.monster }?.directorCost
        },
    )
    val seam = VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS, chapterBoundary = false)
    val cp = seam.begin(finished, sim1.stateHash(), baseline,
        directorCarryIn = sim1.directorExitCarry)
    say("seam checkpoint from=${cp.fromMap} to=${cp.toMap} toll=${cp.tollApplied} " +
        "directorBudget=${cp.directorBudget.points} baseline=${baseline.value} " +
        "carryHealth=${cp.carryover.health} weapons=${cp.carryover.weapons.sorted()}")
    check(!cp.tollApplied) { "within-chapter seam must not toll" }
    check("shotgun" in cp.carryover.weapons) { "shotgun must carry through seam" }

    // 3. Bot walks chamber; ride tics stream (preload) E1M2 sim.
    val chamberScript = """
        skill ${walk.skill}
        goto 224 128
        face 0
        use
        wait 40
        goto 480 128
        frame chamber
        wait 105
        goto 608 128
        face 0
        use
        wait 40
        goto 832 128
        face 0
        use
        wait 10
        frame seam-exit
    """.trimIndent()
    // Merged WAD bytes for Walk: re-serialize via lump directory.
    val mergedBytes = serializeWad(merged.lumps.map { it.name to it.data })
    val chamberWalk = when (val o = Walk.walk(mergedBytes, "MAP99", chamberScript)) {
        is Walk.Outcome.Err -> { println("ERROR: ${o.message}"); return }
        is Walk.Outcome.Ok -> o
    }
    say("chamber levelComplete=${chamberWalk.result.levelComplete} tic=${chamberWalk.result.cmds.size} " +
        "hash=${chamberWalk.result.finalStateHash}")
    check(chamberWalk.result.levelComplete) { "chamber bot walk did not exit" }
    chamberWalk.pngs.forEach { (name, png) -> File(outDir, "seam-$name.png").writeBytes(png) }

    // Streaming completes inside ride; preload next sim during it.
    var preloaded: Simulator? = null
    while (seam.phase.name != "READY") {
        seam.tickRide()
        if (preloaded == null && seam.streamProgress >= 0.5) {
            preloaded = Simulator(e1m2, Walk.registries(), 42, walk.skill,
                EngineProfile.SOVEREIGN_EXTENDED, settings, chapterIndex = 0,
                directorCarryIn = cp.directorCarryIn)
            say("stream preload E1M2 at progress=${seam.streamProgress}")
        }
    }
    val entered = seam.enterNext()
    say("seam entered to=${entered.toMap} phase=${seam.phase} streamedTics=${seam.streamedTics}")

    // 4. Enter E1M2 with checkpoint carryover; bot steps in.
    val sim2 = preloaded ?: Simulator(e1m2, Walk.registries(), 42, walk.skill,
        EngineProfile.SOVEREIGN_EXTENDED, settings, chapterIndex = 0,
        directorCarryIn = entered.directorCarryIn)
    val carry = entered.carryover
    sim2.applyCarryover(carry.health, carry.armor, carry.armorType, carry.backpack,
        carry.ammo, carry.weapons, carry.currentWeapon)
    check(sim2.health == carry.health) { "carryover health not applied" }
    check("shotgun" in sim2.ownedWeapons) { "carryover shotgun not applied" }
    repeat(70) { sim2.tick(TicCmd(forward = 50)) }
    say("e1m2 entered health=${sim2.health} pos=(${"%.1f".format(sim2.xUnits)},${"%.1f".format(sim2.yUnits)}) " +
        "hash=${sim2.stateHash()}")
    File(outDir, "seam-run.log").writeText(log.toString())
    println("SEAM_OK")
}

private fun serializeWad(lumps: List<Pair<String, ByteArray>>): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    fun i32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
    out.write("IWAD".toByteArray()); i32(lumps.size); i32(0)
    val dir = mutableListOf<Triple<Int, Int, String>>()
    for ((name, data) in lumps) { dir += Triple(out.size(), data.size, name); out.write(data) }
    val dirOff = out.size()
    for ((off, size, name) in dir) {
        i32(off); i32(size)
        out.write(name.take(8).padEnd(8, '\u0000').toByteArray())
    }
    val bytes = out.toByteArray()
    bytes[8] = (dirOff and 0xFF).toByte(); bytes[9] = ((dirOff shr 8) and 0xFF).toByte()
    bytes[10] = ((dirOff shr 16) and 0xFF).toByte(); bytes[11] = ((dirOff shr 24) and 0xFF).toByte()
    return bytes
}
