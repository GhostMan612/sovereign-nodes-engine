package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.game.Automap
import dev.sovereign.nodesengine.game.AutomapState
import dev.sovereign.nodesengine.game.FrontDoorConfig
import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.Hud
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveResult
import dev.sovereign.nodesengine.game.Screens
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.File

/**
 * M4-9 headless campaign verification:
 *   tools-wad campaign <wad> <e1m1-script.txt> <outdir>
 * Runs the E1M1 completion script, advances through the shell state
 * machine (intermission stats + carryover), loads E1M2 with carryover
 * applied, proves save/load/continue hash equality on E1M2, and
 * exports status-bar/automap/intermission PNGs. Freedoom only in
 * practice; no WAD data is written to the repo.
 */
fun campaignMain(args: Array<String>) {
    if (args.size < 4) {
        println("usage: tools-wad campaign <file.wad> <script.txt> <outdir>")
        return
    }
    val wadBytes = File(args[1]).readBytes()
    val script = File(args[2]).readText()
    val outDir = File(args[3]).apply { mkdirs() }

    val walk = when (val outcome = Walk.walk(wadBytes, "E1M1", script)) {
        is Walk.Outcome.Err -> { println("ERROR: ${outcome.message}"); return }
        is Walk.Outcome.Ok -> outcome.result
    }
    println("e1m1 levelComplete=${walk.levelComplete} tic=${walk.cmds.size} " +
        "health=${walk.health} kills=${walk.kills}/${walk.totalMonsters} hash=${walk.finalStateHash}")
    check(walk.levelComplete) { "E1M1 script did not complete" }

    val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
    val graphics = Graphics(wad)
    val config = FrontDoorConfig(
        profile = EngineProfile.SOVEREIGN_EXTENDED,
        settings = CampaignSettings(CampaignMode.CONTINUOUS),
        skill = walk.skill,
    )
    val shell = GameStateMachine(config)

    // Replay recorded ticcmds into a campaign sim (replay truth).
    val e1m1 = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
    val sim1 = Simulator(e1m1, Walk.registries(), 42, walk.skill,
        EngineProfile.SOVEREIGN_EXTENDED, config.settings, chapterIndex = 0)
    for (cmd in walk.cmds) sim1.tick(cmd)
    println("e1m1 replay hash=${sim1.stateHash()} match=${sim1.stateHash() == walk.finalStateHash}")

    val advance = shell.onLevelComplete(sim1)
    val stats = shell.lastIntermission!!
    println("intermission kills=${stats.killPercent}% items=${stats.itemPercent}% " +
        "secrets=${stats.secretPercent}% time=${stats.seconds}s par=${stats.parSeconds}s")
    println("advance=$advance next=${shell.position.mapLumpName()} phase=${shell.phase}")
    println("carryover health=${shell.carryover.health} armor=${shell.carryover.armor} " +
        "weapons=${shell.carryover.weapons.sorted()} ammo=${shell.carryover.ammo}")
    check(shell.position.mapLumpName() == "E1M2") { "expected E1M2 advance" }
    check("shotgun" in shell.carryover.weapons) { "shotgun must carry E1M1->E1M2" }

    val intermission = FrameBuffer()
    Screens.drawIntermission(intermission, stats)
    File(outDir, "intermission.png").writeBytes(FrameExport.toPng(intermission, graphics))
    println("intermission frame sha256=${intermission.sha256()}")

    // E1M2 with carryover.
    val e1m2 = (MapLoader.load(wad, "E1M2") as MapResult.Ok).map
    fun newSim2(): Simulator {
        val sim = Simulator(e1m2, Walk.registries(), 42, walk.skill,
            EngineProfile.SOVEREIGN_EXTENDED, config.settings, chapterIndex = 0,
            directorCarryIn = shell.directorCarryIn)
        val carry = shell.carryover
        sim.applyCarryover(carry.health, carry.armor, carry.armorType, carry.backpack,
            carry.ammo, carry.weapons, carry.currentWeapon)
        return sim
    }
    val sim2 = newSim2()
    check(sim2.health == shell.carryover.health) { "carryover health not applied" }
    check("shotgun" in sim2.ownedWeapons) { "carryover shotgun not applied" }
    repeat(70) { sim2.tick(TicCmd(forward = 50)) }

    val frame = Renderer.render(sim2.toMapData(), graphics, sim2.camera(), tic = sim2.tic)
    Hud.drawStatusBar(frame, sim2, graphics)
    File(outDir, "e1m2-status.png").writeBytes(FrameExport.toPng(frame, graphics))
    println("e1m2 status frame sha256=${frame.sha256()} health=${sim2.health} " +
        "pos=(${"%.1f".format(sim2.xUnits)},${"%.1f".format(sim2.yUnits)})")

    val automapFrame = FrameBuffer()
    Automap.draw(automapFrame, sim2, AutomapState())
    Hud.drawStatusBar(automapFrame, sim2, graphics)
    File(outDir, "e1m2-automap.png").writeBytes(FrameExport.toPng(automapFrame, graphics))
    println("e1m2 automap frame sha256=${automapFrame.sha256()} explored=${sim2.exploredSectors.size}")

    // Save/load/continue bit-exact on E1M2.
    val save = SaveCodec.capture(sim2, shell)
    val decoded = (SaveCodec.decode(SaveCodec.encode(save)) as SaveResult.Ok).save
    val restored = newSim2()
    val error = SaveCodec.apply(decoded, restored)
    check(error == null) { "save apply failed: $error" }
    check(sim2.stateHash() == restored.stateHash()) { "restored hash differs" }
    repeat(105) { i ->
        val cmd = TicCmd(forward = 25, turn = if (i % 10 == 0) 150 else 0)
        sim2.tick(cmd); restored.tick(cmd)
    }
    println("save/load/continue hash=${sim2.stateHash()} match=${sim2.stateHash() == restored.stateHash()}")
    check(sim2.stateHash() == restored.stateHash()) { "continue after load diverged" }
    println("CAMPAIGN_OK")
}
