package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** D5: vanilla demo codec, corpus harness, exact-constant fixes. */
class DemoTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        fun reg(n: Int, trigger: SpecialTrigger, kind: SpecialKind, repeatable: Boolean,
                speed: Int = 2 shl 16, wait: Int = -1, tagged: Boolean = true,
                key: KeyColor? = null) =
            r.linedefSpecials.register(
                LinedefSpecial(n, "test$n", false, trigger, kind, repeatable, key,
                    speed, wait, tagged = tagged))
        reg(1, SpecialTrigger.USE, SpecialKind.DOOR, true, wait = 150, tagged = false)
        reg(11, SpecialTrigger.USE, SpecialKind.EXIT_NORMAL, false)
        return r
    }

    private fun map(wadBytes: ByteArray) =
        (MapLoader.load((WadParser.parse(wadBytes) as WadResult.Ok).wad, "E1M1")
            as MapResult.Ok).map

    @Test
    fun `D5 demo header 13-byte and 7-byte decode`() {
        val header = DemoHeader(109, skill = 4, episode = 1, map = 1)
        val cmds = listOf(TicCmd(50, 40, 0, TicCmd.BUTTON_FIRE), TicCmd(-25, -50, 1125))
        val bytes = DemoCodec.encode(header, cmds)
        assertEquals(13 + 8 + 1, bytes.size)
        assertEquals(0x80.toByte(), bytes.last())
        val demo = (DemoCodec.decode(bytes) as DemoResult.Ok).demo
        assertEquals(109, demo.header.version)
        assertEquals(4, demo.header.skill)
        assertEquals("E1M1", demo.header.mapName(doom2 = false))
        assertEquals(2, demo.ticCount)
        assertTrue(demo.quitBytePresent)
        val c0 = demo.consoleCmds()[0]
        assertEquals(50, c0.forward); assertEquals(40, c0.side); assertTrue(c0.fire)
        val c1 = demo.consoleCmds()[1]
        assertEquals(-50, c1.side) // SR50 side survives
        assertEquals(8, c1.turnByte) // 1125 hundredths = 8/256 turn

        // Pre-1.4 7-byte header: skill, episode, map, players.
        val old = byteArrayOf(2, 1, 3, 1, 0, 0, 0, 25, 0, 0, 0, 0x80.toByte())
        val oldDemo = (DemoCodec.decode(old) as DemoResult.Ok).demo
        assertEquals(null, oldDemo.header.version)
        assertEquals(3, oldDemo.header.skill)
        assertEquals("E1M3", oldDemo.header.mapName(doom2 = false))
        assertEquals(1, oldDemo.ticCount)
    }

    @Test
    fun `D5 demo buttons weapon and special events`() {
        // Weapon slot 8 (SSG): bit2 + index 7 in bits 3-5; fire+use.
        val bytes = byteArrayOf(
            109, 3, 1, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0,
            0, 0, 0, (0x04 or (7 shl 3) or 0x03).toByte(),
            0, 0, 0, (0x80 or 0x01).toByte(), // pause event
            0, 0, 0, (0x80 or 0x02 or (3 shl 2)).toByte(), // save slot 3
            0x80.toByte(),
        )
        val demo = (DemoCodec.decode(bytes) as DemoResult.Ok).demo
        val cmd = demo.consoleCmds()[0]
        assertEquals(8, cmd.weaponSlot); assertTrue(cmd.fire); assertTrue(cmd.use)
        assertEquals(2, demo.specialEvents)
        assertEquals(DemoEvent.Pause, demo.tics[1][0].event)
        assertEquals(DemoEvent.Save(3), demo.tics[2][0].event)
    }

    @Test
    fun `D5 demo typed errors and fuzz`() {
        assertTrue(DemoCodec.decode(ByteArray(3)) is DemoResult.Err)
        assertTrue(DemoCodec.decode(byteArrayOf(55, 0, 0, 0, 0, 0, 0)) is DemoResult.Err)
        // Truncated tic.
        val truncated = DemoCodec.encode(DemoHeader(109, 4, 1, 1),
            listOf(TicCmd(50))).copyOf(15)
        assertTrue(DemoCodec.decode(truncated) is DemoResult.Err)
        val rng = DeterministicRng(3)
        repeat(500) {
            val junk = ByteArray(rng.nextInt(200)) { rng.nextByte().toByte() }
            DemoCodec.decode(junk) // typed result, never throws
        }
    }

    @Test
    fun `D5 synthetic SNTC to demo round-trip replay hash equal`() {
        // Turn values on the demo grid (multiples of 8 angleturn
        // bytes = 1125 hundredths) so SNTC and demo agree exactly.
        val cmds = List(350) { i ->
            TicCmd(
                forward = if (i % 70 < 50) 50 else 0,
                side = if (i % 90 < 30) 40 else 0,
                turn = if (i % 50 == 0) 1125 else 0,
                buttons = if (i == 100) TicCmd.BUTTON_USE else 0,
            )
        }
        val sntc = TicStream.decode(TicStream.encode(0, cmds, skill = 4))
            as TicStream.Result.Ok
        val demoBytes = DemoCodec.encode(DemoHeader(109, 4, 1, 1), sntc.cmds)
        val demo = (DemoCodec.decode(demoBytes) as DemoResult.Ok).demo

        val mapData = map(SyntheticMapWad.corridor())
        val report = DemoCorpus.run(demo, mapData, registries())
        val direct = Simulator(mapData, registries(), seed = 0, skill = 4)
        sntc.cmds.forEach { direct.tick(it) }
        assertEquals(direct.stateHash(), report.finalHash)
        assertEquals(350, report.ticsRun)
        assertEquals(10, report.checkpoints.size)

        // Divergence localization: corrupt checkpoint 3.
        val expected = report.checkpoints.toMutableList()
        expected[3] = "00"
        val diverged = DemoCorpus.run(demo, mapData, registries(), expected)
        assertEquals(3, diverged.firstDivergentCheckpoint)
        assertTrue(diverged.verdict.startsWith("DIVERGED"))
    }

    @Test
    fun `D5 RNG generated table matches documented sequence`() {
        // First entries documented in secondary behavioral references;
        // table itself is generated from the documented LCG.
        assertEquals(listOf(0, 8, 109, 220, 222, 241, 149, 107, 75, 248),
            DeterministicRng.TABLE.take(10))
        val rng = DeterministicRng(0)
        assertEquals(8, rng.nextByte()) // advance-then-read after reset
        assertEquals(109, rng.nextByte())
        val wrap = DeterministicRng(255)
        assertEquals(DeterministicRng.TABLE[0], wrap.nextByte())
        // Dice shape: byte modulo bound.
        val dice = DeterministicRng(0)
        assertEquals(8 % 5, dice.nextInt(5))
    }

    @Test
    fun `D5 movement terminal speeds derived from exact constants`() {
        // Documented terminal speed is displacement per tic (move
        // happens before friction, so stored momentum reads lower).
        val run = Simulator(map(SyntheticMapWad.corridor()), registries(), seed = 0)
        repeat(35) { run.tick(TicCmd(forward = 50)) }
        val runX = run.xUnits; run.tick(TicCmd(forward = 50))
        val runSpeed = run.xUnits - runX
        assertTrue(runSpeed in 16.0..17.5, "run terminal $runSpeed")
        val walk = Simulator(map(SyntheticMapWad.corridor()), registries(), seed = 0)
        repeat(70) { walk.tick(TicCmd(forward = 25)) }
        val walkX = walk.xUnits; walk.tick(TicCmd(forward = 25))
        val walkSpeed = walk.xUnits - walkX
        assertTrue(walkSpeed in 7.8..8.8, "walk terminal $walkSpeed")
        assertFalse(run.levelComplete)
    }

    @Test
    fun `D5 constant audit table complete`() {
        assertTrue(ConstantAudit.entries.size >= 25)
        assertTrue(ConstantAudit.entries.all {
            it.name.isNotBlank() && it.source.isNotBlank() &&
                it.confidence in setOf("EXACT", "DOCUMENTED-RANGE", "APPROX")
        })
        assertTrue(ConstantAudit.entries.any { it.name == "RNG table" && it.confidence == "EXACT" })
        assertTrue(ConstantAudit.entries.any { it.confidence == "APPROX" })
    }

    @Test
    fun `D5r5 isolation ladder rungs gate subsystems, FULL unchanged`() {
        val cmds = List(700) { i ->
            TicCmd(forward = 50, buttons = if (i % 10 == 0) TicCmd.BUTTON_FIRE else 0)
        }
        val demo = (DemoCodec.decode(
            DemoCodec.encode(DemoHeader(109, 4, 1, 1), cmds)) as DemoResult.Ok).demo
        val mapData = map(SyntheticMapWad.corridor())
        val full = DemoCorpus.run(demo, mapData, registries())
        val fullExplicit = DemoCorpus.run(demo, mapData, registries(),
            isolation = DemoIsolation.FULL)
        assertEquals(full.finalHash, fullExplicit.finalHash)
        assertEquals(DemoIsolation.FULL, full.isolation)
        assertEquals(2, full.killsCheckpoints.size) // 350, 700
        assertTrue(full.sectorsVisited >= 1)

        val player = DemoCorpus.run(demo, mapData, registries(),
            isolation = DemoIsolation.PLAYER_ONLY)
        assertEquals(0, player.shotsFired) // weapons inert
        assertEquals(0, player.awakePeak) // monsters inert
        assertEquals(null, player.firstDamageTic)
        assertEquals(100, player.health)

        val wake = DemoCorpus.run(demo, mapData, registries(),
            isolation = DemoIsolation.WAKE)
        assertEquals(100, wake.health) // attacks disabled
        assertEquals(null, wake.firstDamageTic)
    }

    @Test
    fun `D5r5 ladder metrics recorded on full rung`() {
        val cmds = List(400) { TicCmd(forward = 25) }
        val demo = (DemoCodec.decode(
            DemoCodec.encode(DemoHeader(109, 4, 1, 1), cmds)) as DemoResult.Ok).demo
        val report = DemoCorpus.run(demo, map(SyntheticMapWad.corridor()), registries())
        assertEquals(listOf(0), report.killsCheckpoints)
        assertTrue(report.finalAmmo.containsKey("BULLETS"))
        assertEquals(0, report.shotsFired)
    }

    @Test
    fun `D5r27 move stats diagnostic counts outcomes, hash unchanged`() {
        // Diagnostic counters must not alter playsim: same demo run
        // twice gives identical hash, and the trace carries move=
        // outcome counts summing to the step total.
        val cmds = List(400) { TicCmd(forward = 50) }
        val demo = (DemoCodec.decode(
            DemoCodec.encode(DemoHeader(109, 4, 1, 1), cmds)) as DemoResult.Ok).demo
        val mapData = map(SyntheticMapWad.corridor())
        val a = DemoCorpus.run(demo, mapData, registries(),
            isolation = DemoIsolation.PLAYER_ONLY)
        val b = DemoCorpus.run(demo, mapData, registries(),
            isolation = DemoIsolation.PLAYER_ONLY)
        assertEquals(a.finalHash, b.finalHash)
        assertTrue(a.trace.contains("move=steps"), a.trace)
        val move = a.trace.substringAfter("move=")
        fun count(key: String): Int =
            Regex("$key(\\d+)").find(move)?.groupValues?.get(1)?.toInt() ?: -1
        val steps = count("steps")
        assertTrue(steps > 0, move)
        assertEquals(steps,
            count("full") + count("slide") + count("axis") +
                Regex("axis\\d+,(\\d+)").find(move)!!.groupValues[1].toInt() +
                count("blocked"), move)
    }
}
