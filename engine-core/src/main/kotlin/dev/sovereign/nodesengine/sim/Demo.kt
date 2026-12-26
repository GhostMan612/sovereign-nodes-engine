package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.wad.MapData

/**
 * Vanilla demo (.lmp) format + D5 corpus harness.
 *
 * Format from documentation only: DoomWiki "Demo" article
 * (header/ticcmd tables, prose) and the Unofficial LMP Format
 * Description v2.1.3 (Uwe Girlich). No Doom source consulted.
 *
 * Header: post-1.2 demos are 13 bytes (version, skill 0-4, episode,
 * map, deathmatch, respawn, fast, nomonsters, console player, four
 * player-present bytes); pre-1.4 demos are 7 bytes (skill, episode,
 * map, four player-present bytes). Then 4 bytes per present player
 * per tic: forward i8, side i8, angleturn i8 (high byte of the
 * 16-bit turn; one unit = 1/256 turn), buttons. A 0x80 byte at a
 * tic boundary ends the stream.
 *
 * Buttons: bit0 fire, bit1 use, bit2 weapon change with weapon
 * index 0-7 in bits 3-5 (slot = index + 1, 8 = super shotgun).
 * Bit7 set = special event (pause/save) replacing normal buttons.
 */
data class DemoHeader(
    val version: Int?,          // null = pre-1.4 7-byte header
    val skill: Int,             // 1..5 (stored 0..4)
    val episode: Int,
    val map: Int,
    val deathmatch: Int = 0,
    val respawn: Boolean = false,
    val fast: Boolean = false,
    val noMonsters: Boolean = false,
    val consolePlayer: Int = 0,
    val playersPresent: List<Boolean> = listOf(true, false, false, false),
) {
    val playerCount: Int get() = playersPresent.count { it }
    fun mapName(doom2: Boolean): String =
        if (doom2) "MAP%02d".format(map) else "E${episode}M$map"
}

sealed interface DemoEvent {
    data object Pause : DemoEvent
    data class Save(val slot: Int) : DemoEvent
    data class Special(val buttons: Int) : DemoEvent
}

/** One player's command for one tic, plus any special event. */
data class DemoCmd(val cmd: TicCmd, val event: DemoEvent? = null)

data class VanillaDemo(
    val header: DemoHeader,
    /** Per tic, one entry per present player, in player order. */
    val tics: List<List<DemoCmd>>,
    val trailingBytes: Int = 0,
    val quitBytePresent: Boolean = true,
) {
    val ticCount: Int get() = tics.size
    val specialEvents: Int get() = tics.sumOf { tic -> tic.count { it.event != null } }

    /** Console player's command stream (the one a corpus run feeds). */
    fun consoleCmds(): List<TicCmd> {
        val present = header.playersPresent.withIndex().filter { it.value }.map { it.index }
        val idx = present.indexOf(header.consolePlayer).coerceAtLeast(0)
        return tics.map { it[idx.coerceAtMost(it.lastIndex)].cmd }
    }
}

sealed interface DemoResult {
    data class Ok(val demo: VanillaDemo) : DemoResult
    data class Err(val message: String) : DemoResult
}

object DemoCodec {
    const val VERSION_19 = 109
    private const val QUIT = 0x80

    fun decode(bytes: ByteArray): DemoResult {
        if (bytes.size < 7) return DemoResult.Err("demo too small: ${bytes.size}")
        val b0 = bytes[0].toInt() and 0xFF
        val header: DemoHeader
        val headerSize: Int
        when {
            // Post-1.2: version byte (106=1.6 .. 109=1.9, 110/111
            // Final Doom era), skill 0..4 follows.
            b0 in 100..120 && (bytes[1].toInt() and 0xFF) <= 4 -> {
                if (bytes.size < 13) return DemoResult.Err("truncated 13-byte header")
                header = DemoHeader(
                    version = b0,
                    skill = (bytes[1].toInt() and 0xFF) + 1,
                    episode = bytes[2].toInt() and 0xFF,
                    map = bytes[3].toInt() and 0xFF,
                    deathmatch = bytes[4].toInt() and 0xFF,
                    respawn = bytes[5].toInt() != 0,
                    fast = bytes[6].toInt() != 0,
                    noMonsters = bytes[7].toInt() != 0,
                    consolePlayer = bytes[8].toInt() and 0xFF,
                    playersPresent = (9..12).map { bytes[it].toInt() != 0 },
                )
                headerSize = 13
            }
            // Pre-1.4: skill first, 7-byte header.
            b0 <= 4 -> {
                header = DemoHeader(
                    version = null,
                    skill = b0 + 1,
                    episode = bytes[1].toInt() and 0xFF,
                    map = bytes[2].toInt() and 0xFF,
                    playersPresent = (3..6).map { bytes[it].toInt() != 0 },
                )
                headerSize = 7
            }
            else -> return DemoResult.Err(
                "unrecognized demo header byte $b0 (not vanilla 7/13-byte; " +
                    "Boom/MBF extended demos are out of D5 vanilla scope)"
            )
        }
        if (header.playerCount == 0) return DemoResult.Err("no players present")
        if (header.consolePlayer !in 0..3) {
            return DemoResult.Err("bad console player ${header.consolePlayer}")
        }
        if (!header.playersPresent.getOrElse(header.consolePlayer) { false }) {
            return DemoResult.Err(
                "console player ${header.consolePlayer} not present in demo")
        }
        val perTic = 4 * header.playerCount
        val tics = mutableListOf<List<DemoCmd>>()
        var pos = headerSize
        var quit = false
        while (pos < bytes.size) {
            if ((bytes[pos].toInt() and 0xFF) == QUIT) { quit = true; pos++; break }
            if (pos + perTic > bytes.size) {
                return DemoResult.Err(
                    "truncated tic at byte $pos (${bytes.size - pos} of $perTic bytes)"
                )
            }
            val tic = (0 until header.playerCount).map { p ->
                val o = pos + p * 4
                decodeCmd(bytes[o], bytes[o + 1], bytes[o + 2], bytes[o + 3])
            }
            tics += tic
            pos += perTic
        }
        return DemoResult.Ok(
            VanillaDemo(header, tics, trailingBytes = bytes.size - pos, quitBytePresent = quit)
        )
    }

    private fun decodeCmd(forward: Byte, side: Byte, angleTurn: Byte, buttonsB: Byte): DemoCmd {
        val buttons = buttonsB.toInt() and 0xFF
        val turnByte = angleTurn.toInt() // signed, 1/256 turn per unit
        var event: DemoEvent? = null
        var cmdButtons = 0
        if (buttons and 0x80 != 0) {
            event = when (buttons and 0x03) {
                1 -> DemoEvent.Pause
                2 -> DemoEvent.Save((buttons shr 2) and 0x07)
                else -> DemoEvent.Special(buttons)
            }
        } else {
            if (buttons and 0x01 != 0) cmdButtons = cmdButtons or TicCmd.BUTTON_FIRE
            if (buttons and 0x02 != 0) cmdButtons = cmdButtons or TicCmd.BUTTON_USE
            if (buttons and 0x04 != 0) {
                val slot = ((buttons shr 3) and 0x07) + 1
                cmdButtons = cmdButtons or TicCmd.weaponButton(slot)
            }
        }
        return DemoCmd(
            TicCmd(
                forward = forward.toInt(),
                side = side.toInt(),
                // Hundredths for display/SNTC; turnByte is exact.
                turn = (turnByte * 36000 + if (turnByte >= 0) 128 else -128) / 256,
                buttons = cmdButtons,
                turnByte = turnByte,
            ),
            event,
        )
    }

    /** Encode a single-player demo (version 109 header + quit byte).
     *  Fails fast on anything the byte format cannot represent
     *  exactly instead of silently truncating/dropping it: a
     *  multiplayer header (tics would decode at half count),
     *  header fields over one byte, a weapon slot over 8, or a
     *  forward byte of -128 (0x80 is the quit byte at a tic
     *  boundary, so such a tic can never exist in a demo). */
    fun encode(header: DemoHeader, cmds: List<TicCmd>): ByteArray {
        require(header.playerCount == 1) {
            "demo encode is single-player; header has " +
                "${header.playerCount} players (use encodeDemo, " +
                "which refuses multiplayer)"
        }
        require(header.skill in 1..5) { "demo skill ${header.skill}" }
        require(header.episode in 0..255 && header.map in 0..255 &&
            header.deathmatch in 0..255 && header.consolePlayer in 0..255) {
            "demo header field over one byte: $header"
        }
        require(header.version == null || header.version in 100..120) {
            "demo version ${header.version}"
        }
        for (cmd in cmds) {
            require(cmd.forward != -128) {
                "forward -128 is the demo quit byte, unencodable"
            }
            require(cmd.weaponSlot in 0..8) {
                "weapon slot ${cmd.weaponSlot} over demo maximum 8"
            }
        }
        val out = ByteArray(13 + cmds.size * 4 + 1)
        out[0] = (header.version ?: VERSION_19).toByte()
        out[1] = (header.skill - 1).toByte()
        out[2] = header.episode.toByte()
        out[3] = header.map.toByte()
        out[4] = header.deathmatch.toByte()
        out[5] = if (header.respawn) 1 else 0
        out[6] = if (header.fast) 1 else 0
        out[7] = if (header.noMonsters) 1 else 0
        out[8] = header.consolePlayer.toByte()
        for (i in 0..3) out[9 + i] = if (header.playersPresent.getOrElse(i) { i == 0 }) 1 else 0
        cmds.forEachIndexed { i, raw ->
            // Preserve the full demo i8 move range: clamping to the
            // live-input range would replay crafted/other-port demos
            // differently from the bytes that were recorded.
            val cmd = raw.copy(
                forward = raw.forward.coerceIn(-128, 127),
                side = raw.side.coerceIn(-128, 127),
                buttons = raw.buttons and 0xFF,
                turnByte = raw.turnByte?.coerceIn(-128, 127))
            val o = 13 + i * 4
            out[o] = cmd.forward.toByte()
            out[o + 1] = cmd.side.toByte()
            out[o + 2] = (cmd.turnByte ?: turnToByte(cmd.turn)).toByte()
            var buttons = 0
            if (cmd.fire) buttons = buttons or 0x01
            if (cmd.use) buttons = buttons or 0x02
            if (cmd.weaponSlot in 1..8) {
                buttons = buttons or 0x04 or ((cmd.weaponSlot - 1) shl 3)
            }
            out[o + 3] = buttons.toByte()
        }
        out[out.lastIndex] = QUIT.toByte()
        return out
    }

    /** Encode a decoded single-player demo preserving special
     *  events (pause/save) that encode(TicCmd) cannot represent.
     *  Returns null for multiplayer demos (out of vanilla scope). */
    fun encodeDemo(demo: VanillaDemo): ByteArray? {
        if (demo.header.playerCount != 1) return null
        val bytes = encode(demo.header, demo.tics.map { it[0].cmd })
        demo.tics.forEachIndexed { i, tic ->
            val event = tic[0].event ?: return@forEachIndexed
            bytes[13 + i * 4 + 3] = when (event) {
                DemoEvent.Pause -> (0x80 or 0x01).toByte()
                is DemoEvent.Save -> (0x80 or 0x02 or ((event.slot and 0x07) shl 2)).toByte()
                is DemoEvent.Special -> event.buttons.toByte()
            }
        }
        return bytes
    }

    /** Hundredths of a degree -> nearest demo angleturn byte. */
    fun turnToByte(turnHundredths: Int): Int {
        val scaled = turnHundredths * 256
        val rounded = if (scaled >= 0) (scaled + 18000) / 36000
            else (scaled - 18000) / 36000
        return rounded.coerceIn(-128, 127)
    }
}

/**
 * D5 corpus harness: run a demo through the simulator in
 * VANILLA_STRICT, checkpoint the state hash every [checkpointEvery]
 * tics, and report completion / death / first divergence against an
 * expected checkpoint list (from a reference run). A demo "passes"
 * only when it completes the level in sync; anything else is
 * reported as-is, never rounded up.
 */
/**
 * D5 round 5 isolation ladder rungs (harness-only; see
 * docs/phase01/D5-ROUND5.md). FULL = normal corpus. PLAYER_ONLY:
 * monsters inert, weapons inert — movement/collision/triggers only.
 * WEAPON: monsters inert but damageable — hitscan/projectile/
 * autoaim only. WAKE: monsters wake and chase, attacks disabled —
 * sound/LOS/alertness only.
 */
enum class DemoIsolation { FULL, PLAYER_ONLY, WEAPON, WAKE }

object DemoCorpus {
    data class Report(
        val ticsRun: Int,
        val completed: Boolean,
        val completionTic: Int?,
        val secretExit: Boolean,
        val playerDied: Boolean,
        val deathTic: Int? = null,
        val health: Int,
        val kills: Int,
        val totalMonsters: Int,
        val items: Int,
        val secrets: Int,
        val finalHash: String,
        val checkpoints: List<String>,
        val firstDivergentCheckpoint: Int?,
        val specialEvents: Int,
        val multiplayer: Boolean,
        val playerDamageByType: Map<Int, Int> = emptyMap(),
        val stuckTics: Int = 0,
        val awakeAtDeath: Int = 0,
        // D5 round 5 ladder metrics.
        val isolation: DemoIsolation = DemoIsolation.FULL,
        val firstDamageTic: Int? = null,
        val killsCheckpoints: List<Int> = emptyList(), // every 350 tics
        val awakePeak: Int = 0,
        val awakePeakTic: Int? = null,
        val firstAwakeTic: Int? = null,
        val firstContactTic: Int? = null, // awake monster within 64u
        val sectorsVisited: Int = 0,
        val finalXUnits: Int = 0,
        val finalYUnits: Int = 0,
        val shotsFired: Int = 0,
        val finalAmmo: Map<String, Int> = emptyMap(),
        // D5 round 18 elevated-z shadow instrumentation summary.
        val zShadow: String = "",
        // D5 round 26 first-divergence trace (diagnostic only,
        // excluded from state hash/saves): use press outcomes,
        // shot/kill/item tics, sector-stall and stuck segments.
        val trace: String = "",
    ) {
        val verdict: String get() = when {
            firstDivergentCheckpoint != null ->
                "DIVERGED at checkpoint $firstDivergentCheckpoint"
            completed -> "COMPLETED"
            playerDied -> "DIED (no completion)"
            else -> "ENDED WITHOUT COMPLETION"
        }
    }

    fun run(
        demo: VanillaDemo,
        map: MapData,
        registries: EngineRegistries,
        expectedCheckpoints: List<String>? = null,
        checkpointEvery: Int = 35,
        seed: Int = 0,
        isolation: DemoIsolation = DemoIsolation.FULL,
        /** Diagnostic observer (agent eyes): called after each tic
         *  with (sim, tic, cmd). Default null = bit-identical run;
         *  observers must not mutate the sim. */
        observer: ((Simulator, Int, TicCmd) -> Unit)? = null,
    ): Report {
        val sim = Simulator(
            map, registries, seed = seed, skill = demo.header.skill,
            profile = EngineProfile.VANILLA_STRICT,
            isolation = isolation,
        )
        val cmds = demo.consoleCmds()
        val checkpoints = mutableListOf<String>()
        var completionTic: Int? = null
        var died = false
        var deathTic: Int? = null
        var stuck = 0
        var awakeAtDeath = 0
        var firstDamageTic: Int? = null
        var prevHealth = sim.health
        val killsCheckpoints = mutableListOf<Int>()
        var awakePeak = 0
        var awakePeakTic: Int? = null
        var firstAwakeTic: Int? = null
        var firstContactTic: Int? = null
        var shotsFired = 0
        var eventCursor = 0
        // D5 round 26 trace state (diagnostic only).
        val useEvents = mutableListOf<String>()
        val shotTics = mutableListOf<Int>()
        val killTics = mutableListOf<Int>()
        val itemTics = mutableListOf<Int>()
        val specialTics = mutableListOf<String>()
        var prevUse = false
        var stuckRun = 0
        var stuckSegStart = 0
        val stuckSegs = mutableListOf<String>()
        var lastNewSectorTic = 0
        var prevSectors = 0
        var longestStall = 0
        var longestStallEnd = 0
        var firstStall350: Int? = null
        for ((i, cmd) in cmds.withIndex()) {
            val px = sim.xRaw; val py = sim.yRaw
            val eventsBefore = sim.events.size
            sim.tick(cmd)
            observer?.invoke(sim, i + 1, cmd)
            val tic = i + 1
            // Use press edge: did a special/locked door answer?
            if (cmd.use && !prevUse && useEvents.size < 24) {
                var outcome = "MISS"
                for (e in sim.events.subList(eventsBefore, sim.events.size)) {
                    when (e) {
                        is Simulator.Event.SpecialActivated ->
                            outcome = "HITsp${e.special}"
                        is Simulator.Event.LockedDoor ->
                            outcome = "LOCKED${e.key}"
                        else -> {}
                    }
                }
                // Nearest special linedef distance (map units),
                // segment distance from player center.
                var nearest = Int.MAX_VALUE
                var nearestSp = 0
                val ux = sim.xRaw shr 16; val uy = sim.yRaw shr 16
                for (line in map.linedefs) {
                    if (line.special == 0) continue
                    val a = map.vertexes[line.v1]
                    val b = map.vertexes[line.v2]
                    val dx = (b.x - a.x).toDouble()
                    val dy = (b.y - a.y).toDouble()
                    val len2 = dx * dx + dy * dy
                    val t = if (len2 == 0.0) 0.0 else
                        (((ux - a.x) * dx + (uy - a.y) * dy) / len2)
                            .coerceIn(0.0, 1.0)
                    val ex = a.x + t * dx - ux
                    val ey = a.y + t * dy - uy
                    val d = kotlin.math.sqrt(ex * ex + ey * ey).toInt()
                    if (d < nearest) { nearest = d; nearestSp = line.special }
                }
                useEvents += "$tic:$outcome@${ux},${uy}" +
                    "ang${sim.angleDegrees.toInt()}near${nearestSp}/$nearest"
            }
            prevUse = cmd.use
            val isStuck = deathTic == null &&
                (cmd.forward != 0 || cmd.side != 0) &&
                kotlin.math.abs(sim.xRaw - px) < 6553 &&
                kotlin.math.abs(sim.yRaw - py) < 6553
            if (isStuck) {
                if (stuckRun == 0) stuckSegStart = tic
                stuckRun++
            } else {
                if (stuckRun >= 35 && stuckSegs.size < 12) {
                    stuckSegs += "$stuckSegStart+$stuckRun"
                }
                stuckRun = 0
            }
            val sectorsNow = sim.exploredSectors.size
            if (sectorsNow > prevSectors) {
                val stall = tic - lastNewSectorTic
                if (stall > longestStall) {
                    longestStall = stall; longestStallEnd = tic
                }
                if (stall >= 350 && firstStall350 == null && prevSectors > 0) {
                    firstStall350 = lastNewSectorTic
                }
                lastNewSectorTic = tic
                prevSectors = sectorsNow
            }
            if (isStuck) stuck++
            if (sim.playerDead && deathTic == null) {
                awakeAtDeath = sim.things.count {
                    it.isMonster && it.alive && it.phase.name != "IDLE"
                }
            }
            if (sim.playerDead && !died) { died = true; deathTic = i + 1 }
            if (sim.levelComplete && completionTic == null) completionTic = i + 1
            if (firstDamageTic == null && sim.health < prevHealth) {
                firstDamageTic = i + 1
            }
            prevHealth = sim.health
            while (eventCursor < sim.events.size) {
                when (val e = sim.events[eventCursor]) {
                    is Simulator.Event.WeaponFired -> {
                        shotsFired++
                        if (shotTics.size < 16) shotTics += i + 1
                    }
                    is Simulator.Event.MonsterKilled ->
                        if (killTics.size < 16) killTics += i + 1
                    is Simulator.Event.PickupTaken ->
                        if (itemTics.size < 16) itemTics += i + 1
                    is Simulator.Event.SpecialActivated ->
                        if (specialTics.size < 24) {
                            specialTics += "${i + 1}:sp${e.special}"
                        }
                    else -> {}
                }
                eventCursor++
            }
            // Awake curve sampled every tic (ladder metric).
            var awake = 0
            var contact = false
            for (t in sim.things) {
                if (t.isMonster && t.alive && t.phase.name != "IDLE") {
                    awake++
                    if (firstContactTic == null) {
                        val dx = (t.xRaw - sim.xRaw) shr 16
                        val dy = (t.yRaw - sim.yRaw) shr 16
                        if (dx * dx + dy * dy <= 64 * 64) contact = true
                    }
                }
            }
            if (awake > 0 && firstAwakeTic == null) firstAwakeTic = i + 1
            if (contact && firstContactTic == null) firstContactTic = i + 1
            if (awake > awakePeak) { awakePeak = awake; awakePeakTic = i + 1 }
            if ((i + 1) % 350 == 0) killsCheckpoints += sim.killCount
            if ((i + 1) % checkpointEvery == 0) checkpoints += sim.stateHash()
            if (sim.levelComplete) break
        }
        val divergent = expectedCheckpoints?.let { expected ->
            checkpoints.indices.firstOrNull { checkpoints[it] != expected.getOrNull(it) }
        }
        return Report(
            ticsRun = sim.tic,
            completed = sim.levelComplete,
            completionTic = completionTic,
            secretExit = sim.secretExit,
            playerDied = died,
            deathTic = deathTic,
            health = sim.health,
            kills = sim.killCount,
            totalMonsters = sim.totalMonsters,
            items = sim.itemCount,
            secrets = sim.secretCount,
            finalHash = sim.stateHash(),
            checkpoints = checkpoints,
            firstDivergentCheckpoint = divergent,
            specialEvents = demo.specialEvents,
            multiplayer = demo.header.playerCount > 1,
            playerDamageByType = sim.playerDamageByType.toMap(),
            stuckTics = stuck,
            awakeAtDeath = awakeAtDeath,
            isolation = isolation,
            firstDamageTic = firstDamageTic,
            killsCheckpoints = killsCheckpoints,
            awakePeak = awakePeak,
            awakePeakTic = awakePeakTic,
            firstAwakeTic = firstAwakeTic,
            firstContactTic = firstContactTic,
            sectorsVisited = sim.exploredSectors.size,
            finalXUnits = sim.xRaw shr 16,
            finalYUnits = sim.yRaw shr 16,
            shotsFired = shotsFired,
            finalAmmo = sim.ammo.entries.associate { it.key.name to it.value },
            zShadow = sim.zShadow.toString(),
            trace = buildString {
                append("use=[").append(useEvents.joinToString(" ")).append("] ")
                append("specials=[").append(specialTics.joinToString(" "))
                append("] shots16=").append(shotTics)
                append(" kills16=").append(killTics)
                append(" items16=").append(itemTics)
                append(" stuckSegs35=[").append(stuckSegs.joinToString(" "))
                append("] longestSectorStall=").append(longestStall)
                append("@").append(longestStallEnd)
                append(" firstStall350From=").append(firstStall350)
                append(" lastNewSector=").append(lastNewSectorTic)
                append(" move=").append(sim.moveStats)
                append(" aim=").append(sim.shotStats)
                append(" chase=").append(sim.chaseStats)
            },
        )
    }
}
