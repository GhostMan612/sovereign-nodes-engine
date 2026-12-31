package testplayer

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.Id24Lumps
import dev.sovereign.nodesengine.core.UmapInfoMap
import dev.sovereign.nodesengine.render.Viewport
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.tools.Eyes
import dev.sovereign.nodesengine.tools.FrameExport
import dev.sovereign.nodesengine.wad.Graphics
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot

/** Eyes PLAY proof: Bot navigates the map (monsters IN, skill 4) while combat is
 *  real player FIRE ticcmds aimed at the nearest awake monster in line of sight --
 *  no damageThing clears (that is `walk monsters`). Conventions disclosed in the
 *  log/report: invulnerable + radsuit (Bot standard), bullets topped to 200,
 *  shells/cells/rockets topped once the matching weapon is owned, keys cleared
 *  per origin map, 700-tic engage cooldown between fights. Frames (960x540,
 *  Eyes.renderFrame) and play.txt land under the out folder; they derive from the
 *  caller's own WAD and must stay outside git (test-player.sh enforces that).
 *  True only when the level actually completed. */
fun play(ask: Ask): Boolean {
    val mapName = ask.map
    val w = Common.wad(ask.wads)
    val facts = Facts.of(w, mapName)
    val map = Common.map(w, mapName) // monsters in
    Id24Lumps.loadInto(w, Common.registries)
    val umap = Common.registries.id24.umapInfo?.mapNamed(mapName)
        ?.let { UmapInfoMap(mapName = it.mapName, skyTexture = it.skyTexture) }
    val sim = Common.sim(map, facts = facts, umapInfo = umap)
    val graphics = Graphics(w)
    val framesDir = File(ask.out, "frames").also { it.mkdirs() }
    val log = File(ask.out, "play.txt").bufferedWriter()
    fun say(s: String) { println(s); log.write(s + "\n"); log.flush() }

    var playTics = 0
    var shotsFired = 0
    var engagements = 0
    val killsByType = sortedMapOf<Int, Int>()
    var cacoKills = 0
    var corpseShotDone = false
    var skyShots = 0
    var lastSkyTic = -10000
    var combatShotDone = false
    val entered = LinkedHashMap<String, Int>()
    var anchorX = 0.0; var anchorY = 0.0; var anchorTic = 0; var stuckCycles = 0; var engageCooldownUntil = 0; var noDamageBypassBlockUntil = 0
    var current = ""
    val deadSeen = HashSet<Int>()

    fun dist(t: Simulator.ThingState) =
        hypot((t.xRaw - sim.xRaw) / 65536.0, (t.yRaw - sim.yRaw) / 65536.0)
    fun originOf(xRaw: Int, yRaw: Int) = facts?.mapOf(sim.sectorIndexAt(xRaw, yRaw))?.name
    fun dz(t: Simulator.ThingState) = (t.zRaw - sim.zRaw) shr 16
    fun los(t: Simulator.ThingState) = sim.lineOfSight(
        sim.xRaw, sim.yRaw, sim.zRaw + (41 shl 16),
        t.xRaw, t.yRaw, t.zRaw + (32 shl 16))
    fun angDiff(targetDeg: Double): Double {
        var d = (targetDeg - sim.angleDegrees) % 360.0
        if (d > 180) d -= 360; if (d < -180) d += 360; return d
    }
    fun tick(c: TicCmd) {
        Rules.protect(sim)
        sim.ammo[AmmoType.BULLETS] = maxOf(sim.ammo[AmmoType.BULLETS] ?: 0, 200)
        if ((sim.ammo[AmmoType.SHELLS] ?: 0) < 50 && "shotgun" in sim.ownedWeapons)
            sim.ammo[AmmoType.SHELLS] = 50
        if ((sim.ammo[AmmoType.CELLS] ?: 0) < 300 &&
            ("plasma-gun" in sim.ownedWeapons || "plasma-rifle" in sim.ownedWeapons || "bfg9000" in sim.ownedWeapons))
            sim.ammo[AmmoType.CELLS] = 300
        if ((sim.ammo[AmmoType.ROCKETS] ?: 0) < 50 && "rocket-launcher" in sim.ownedWeapons)
            sim.ammo[AmmoType.ROCKETS] = 50
        sim.tick(c); playTics++
    }
    fun capture(name: String, note: String) {
        val frame = Eyes.renderFrame(sim, graphics, sim.camera(), Viewport(960, 540))
        File(framesDir, "$name.png").writeBytes(FrameExport.toPng(frame, graphics))
        val sec = map.sectors.getOrNull(sim.playerSector)
        say("FRAME $name.png playTic=$playTics simTic=${sim.tic} origin=${originOf(sim.xRaw, sim.yRaw)} " +
            "pos=${sim.xUnits.toInt()},${sim.yUnits.toInt()} ang=${sim.angleDegrees.toInt()} " +
            "sector=${sim.playerSector} skyCeil=${sec?.isSkyCeiling} ceilFlat=${sec?.ceilingFlat} " +
            "weapon=${sim.currentWeapon} hp=${sim.health} kills=${sim.killCount} $note")
    }
    fun faceAndShoot(t: Simulator.ThingState): Boolean {
        // returns true if a FIRE tic was issued
        val want = Math.toDegrees(atan2((t.yRaw - sim.yRaw) / 65536.0, (t.xRaw - sim.xRaw) / 65536.0))
        val d = angDiff(want)
        val turn = (d * 100).toInt().coerceIn(-1800, 1800)
        val fire = kotlin.math.abs(d) < 4.0 && dist(t) < 800
        tick(TicCmd(0, 0, turn, if (fire) TicCmd.BUTTON_FIRE else 0))
        if (fire) shotsFired++
        return fire
    }
    fun pickWeapon() {
        val want = when {
            "bfg9000" in sim.ownedWeapons -> "bfg9000" to 7
            "plasma-gun" in sim.ownedWeapons -> "plasma-gun" to 6
            "plasma-rifle" in sim.ownedWeapons -> "plasma-rifle" to 6
            "chaingun" in sim.ownedWeapons -> "chaingun" to 4
            "shotgun" in sim.ownedWeapons -> "shotgun" to 3
            else -> "pistol" to 2
        }
        if (sim.currentWeapon != want.first) {
            tick(TicCmd(buttons = TicCmd.weaponButton(want.second)))
            repeat(20) { tick(TicCmd()) }
        }
    }
    fun noteDeaths() {
        for (t in sim.things) if (t.isMonster && !t.alive && t.phase == Simulator.ThingPhase.DEAD && deadSeen.add(t.id)) {
            killsByType[t.type] = (killsByType[t.type] ?: 0) + 1
            if (t.type == 3005) cacoKills++
            say("KILL playTic=$playTics type=${t.type} name=${t.definition?.name} id=${t.id} " +
                "at=${t.xRaw shr 16},${t.yRaw shr 16} z=${t.zRaw shr 16} origin=${originOf(t.xRaw, t.yRaw)} kills=${sim.killCount}")
        }
    }
    fun corpsePose(t: Simulator.ThingState) {
        // let death anim + fall settle, then stand off and face the corpse
        repeat(105) { tick(TicCmd()) }
        var guard = 0
        while (guard++ < 90) {
            val d = dist(t)
            val want = Math.toDegrees(atan2((t.yRaw - sim.yRaw) / 65536.0, (t.xRaw - sim.xRaw) / 65536.0))
            val turn = (angDiff(want) * 100).toInt().coerceIn(-1800, 1800)
            when {
                d < 170 -> tick(TicCmd(-30, 0, turn, 0))
                d > 340 -> tick(TicCmd(30, 0, turn, 0))
                kotlin.math.abs(angDiff(want)) > 1.5 -> tick(TicCmd(0, 0, turn, 0))
                else -> break
            }
        }
        repeat(10) { tick(TicCmd()) }
        val secIdx = sim.sectorIndexAt(t.xRaw, t.yRaw)
        val floor = if (secIdx >= 0) sim.sectors[secIdx].floorRaw shr 16 else -9999
        val renderThing = sim.toMapData().things.firstOrNull {
            it.type == t.type && it.x == (t.xRaw shr 16) && it.y == (t.yRaw shr 16)
        }
        capture("corpse-floor", "corpse type=${t.type} id=${t.id} corpsePos=${t.xRaw shr 16},${t.yRaw shr 16} " +
            "corpseZ=${t.zRaw / 65536.0} sectorFloor=$floor dist=${dist(t).toInt()} " +
            "spriteFrame=${renderThing?.spriteFrame} spriteZ=${renderThing?.spriteZ} phase=${t.phase}")
        corpseShotDone = true
    }
    // R84 engage guard: horizontal fire cannot reach a target far above/below the
    // ledge, and a target whose hp does not move is not being hit. Break out and
    // let Bot move instead of monopolising thousands of tics (R83 wedge, defect 3).
    // Returns true only if some target took damage during this engage.
    fun engage(first: Simulator.ThingState, force: Boolean = false): Boolean {
        var damaged = false
        engagements++
        pickWeapon()
        if (!combatShotDone && first.type in setOf(3005, 3006, 3003, 3002, 58)) {
            // face the live caco for a combat frame before firing
            var g = 0
            while (g++ < 40 && first.alive) {
                val want = Math.toDegrees(atan2((first.yRaw - sim.yRaw) / 65536.0, (first.xRaw - sim.xRaw) / 65536.0))
                if (kotlin.math.abs(angDiff(want)) < 2.0) break
                tick(TicCmd(0, 0, (angDiff(want) * 100).toInt().coerceIn(-1800, 1800), 0))
            }
            capture("monster-alive", "target type=${first.type} id=${first.id} dist=${dist(first).toInt()} hp=${first.health}")
            combatShotDone = true
        }
        var cap = 0
        var cacoCorpse: Simulator.ThingState? = null
        var guardId = -1; var guardHp = Int.MAX_VALUE; var guardSince = 0
        while (cap++ < 2000 && !sim.levelComplete) {
            // |dz|>56 targets are not engageable with horizontal fire: skip them
            // when choosing, so a ledge monster neither monopolises the engage
            // nor blocks a reachable one behind it (R84 dz-break pairs).
            val bossIds = Rules.bosses(sim, facts).map { it.id }.toSet()  // hoisted: was recomputed per candidate per tic (R86 review L-1)
            val target = sim.things.filter {
                it.isMonster && it.alive && dist(it) < 800 && kotlin.math.abs(dz(it)) <= 56 && los(it) &&
                    originOf(it.xRaw, it.yRaw).let { o -> o == null || o == current || current.isEmpty() }
            }.minByOrNull { if (it.id in bossIds) dist(it) - 10000 else dist(it) } ?: break  // boss outranks adds inside engage too (R86 M2)
            if (target.id != guardId || target.health < guardHp) {
                if (target.id == guardId && target.health < guardHp) damaged = true
                guardId = target.id; guardHp = target.health; guardSince = cap
            } else if (cap - guardSince >= 140) {
                say("ENGAGE-BREAK no-damage 140t target id=${target.id} hp=${target.health} dist=${dist(target).toInt()} playTic=$playTics"); break
            }
            val before = sim.killCount
            faceAndShoot(target)
            noteDeaths()
            if (sim.killCount > before) damaged = true
            if (sim.killCount > before && !corpseShotDone) {
                val deadCaco = sim.things.firstOrNull {
                    it.type in setOf(3005, 3006, 3003, 3002, 58) && it.phase == Simulator.ThingPhase.DEAD && dist(it) < 700
                }
                if (deadCaco != null) cacoCorpse = deadCaco
            }
            if (cacoCorpse != null) break
        }
        noteDeaths()
        if (cacoCorpse != null && !corpseShotDone) corpsePose(cacoCorpse)
        return damaged
    }

    val onward = facts?.joins.orEmpty().flatMap { it.exitLines }.toSet()
    val secretExits = map.linedefs.indices.filter { map.linedefs[it].special in setOf(51, 124) }.toSet()
    val wayBack = facts?.joins.orEmpty().map { it.entryLine }.toSet()
    val bot = Bot(sim, map, secretExits + wayBack, onward, { s -> log.write(s + "\n") }, false, facts, realCombat = true)
    say("START map=$mapName umapSky=${umap?.skyTexture} totalMonsters=${sim.totalMonsters} " +
        "cacos=${sim.things.count { it.type == 3005 }} pos=${sim.xUnits.toInt()},${sim.yUnits.toInt()}")
    capture("start", "spawn")
    bot.onTic = {
        playTics++ // Bot.tick already ticked the sim once
        val here = originOf(sim.xRaw, sim.yRaw)
        if (here != null && here != current) {
            current = here
            if (here !in entered) { entered[here] = playTics; Rules.clearKeys(sim) }
            say("ENTER $here playTic=$playTics kills=${sim.killCount} hp=${sim.health}")
        }
        noteDeaths()
        if (playTics - anchorTic > 3000) {
            val moved = hypot(sim.xUnits - anchorX, sim.yUnits - anchorY)
            if (moved < 64 && anchorTic > 0 && !sim.levelComplete) {
                val near = sim.things.filter { it.isMonster && it.alive }
                    .sortedBy { dist(it) }.take(5)
                    .joinToString("; ") { "type=${it.type} id=${it.id} d=${dist(it).toInt()} phase=${it.phase} los=${los(it)} hp=${it.health} at=${it.xRaw shr 16},${it.yRaw shr 16},${it.zRaw shr 16}" }
                say("STUCK playTic=$playTics pos=${sim.xUnits.toInt()},${sim.yUnits.toInt()} ang=${sim.angleDegrees.toInt()} sector=${sim.playerSector} moved=${moved.toInt()} near=[$near]")
                capture("stuck-$playTics", "stuck watchdog")
                stuckCycles++
                if (stuckCycles >= 3) throw IllegalStateException("lane-stop-wedged")
                // back off and turn once, let Bot replan; no wall-shooting
                repeat(35) { tick(TicCmd(-40, 0, 300, 0)) }
            }
            anchorX = sim.xUnits; anchorY = sim.yUnits; anchorTic = playTics
        }
        // sky candidate frames, spaced out, only when actually under sky
        val sec = map.sectors.getOrNull(sim.playerSector)
        if (sec?.isSkyCeiling == true && playTics - lastSkyTic > 3500 && skyShots < 8) {
            lastSkyTic = playTics; skyShots++
            capture("sky-$skyShots-${current.lowercase()}", "sky candidate")
        }
        val bossIds = Rules.bosses(sim, facts).map { it.id }.toSet()
        if (!sim.levelComplete && (playTics >= engageCooldownUntil ||
             (playTics >= noDamageBypassBlockUntil && sim.things.any { it.id in bossIds && it.alive && dist(it) < 800 && kotlin.math.abs(dz(it)) <= 56 && los(it) &&
                originOf(it.xRaw, it.yRaw).let { o -> o == null || o == current || current.isEmpty() } }) ||
            (playTics >= noDamageBypassBlockUntil && sim.things.any { it.isMonster && it.alive && dist(it) < 320 && kotlin.math.abs(dz(it)) <= 56 && los(it) }))) {
            val threat = sim.things.filter {
                it.isMonster && it.alive && kotlin.math.abs(dz(it)) <= 56 &&
                    (dist(it) < 900 && los(it) &&
                        (it.phase == Simulator.ThingPhase.CHASE || it.phase == Simulator.ThingPhase.PAIN || dist(it) < 384 || it.id in bossIds)) &&
                    originOf(it.xRaw, it.yRaw).let { o -> o == null || o == current || current.isEmpty() }
            }.minByOrNull { if (it.id in bossIds) dist(it) - 10000 else dist(it) }
            if (threat != null) {
                val damaged = engage(threat); engageCooldownUntil = playTics + 700
                // a no-damage engage must not be immediately re-entered via the <320 clause
                if (!damaged) noDamageBypassBlockUntil = engageCooldownUntil
            }
        }
    }
    val done = try { bot.play(ask.number("maxtics") ?: 160000) } catch (e: IllegalStateException) {
        say("LANE-STOP ${e.message} playTics=$playTics kills=${sim.killCount}"); false
    }
    noteDeaths()
    capture("end", "done=$done")
    say("END done=$done levelComplete=${sim.levelComplete} playTics=$playTics botCmds=${bot.cmds.size} simTic=${sim.tic} " +
        "kills=${sim.killCount}/${sim.totalMonsters} cacoKills=$cacoKills engagements=$engagements fireTics=$shotsFired " +
        "hp=${sim.health} weapon=${sim.currentWeapon} keys=${sim.keysHeld} entered=$entered killsByType=$killsByType")
    log.close()
    return done && sim.levelComplete
}
