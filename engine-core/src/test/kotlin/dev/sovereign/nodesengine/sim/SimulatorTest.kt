package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.MoveTarget
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * M2 acceptance tests. Vanilla specials are registered here as a small
 * subset through the same registry API engine-vanilla uses (full table
 * verified in engine-vanilla tests).
 */
class SimulatorTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        fun reg(
            n: Int, trigger: SpecialTrigger, kind: SpecialKind, repeatable: Boolean,
            speed: Int = 2 shl 16, wait: Int = -1, tagged: Boolean = true,
            key: KeyColor? = null, amount: Int = 0,
        ) = r.linedefSpecials.register(
            LinedefSpecial(n, "test$n", false, trigger, kind, repeatable, key,
                speed, wait, tagged = tagged, amount = amount)
        )
        reg(1, SpecialTrigger.USE, SpecialKind.DOOR, true, wait = 150, tagged = false)
        reg(26, SpecialTrigger.USE, SpecialKind.DOOR, true, wait = 150, tagged = false, key = KeyColor.BLUE)
        reg(62, SpecialTrigger.USE, SpecialKind.LIFT, true, speed = 4 shl 16, wait = 105)
        reg(39, SpecialTrigger.WALK, SpecialKind.TELEPORT, false)
        reg(11, SpecialTrigger.USE, SpecialKind.EXIT_NORMAL, false)
        reg(7, SpecialTrigger.USE, SpecialKind.STAIRS, false, amount = 8)
        reg(8, SpecialTrigger.WALK, SpecialKind.STAIRS, false, amount = 8)
        reg(100, SpecialTrigger.WALK, SpecialKind.STAIRS, false, amount = 16)
        reg(127, SpecialTrigger.USE, SpecialKind.STAIRS, false, amount = 16)
        return r
    }

    private fun sim(wadBytes: ByteArray, seed: Int = 42, skill: Int = 4): Simulator {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), seed, skill = skill)
    }

    private fun run(sim: Simulator, tics: Int, cmd: TicCmd) = repeat(tics) { sim.tick(cmd) }

    @Test
    fun `M2-1 replay is bit-exact over 10k tics and stream round-trips`() {
        val rng = DeterministicRng(7)
        val cmds = List(10_000) {
            TicCmd(
                forward = rng.nextInt(101) - 50,
                side = rng.nextInt(81) - 40,
                turn = rng.nextInt(601) - 300,
                buttons = if (rng.nextInt(50) == 0) TicCmd.BUTTON_USE else 0,
            )
        }
        val encoded = TicStream.encode(42, cmds)
        val decoded = TicStream.decode(encoded) as TicStream.Result.Ok
        assertEquals(42, decoded.seed)
        assertEquals(cmds.map { it.clamped() }, decoded.cmds)

        val a = sim(SyntheticMapWad.door(), decoded.seed)
        val b = sim(SyntheticMapWad.door(), decoded.seed)
        decoded.cmds.forEach { a.tick(it); b.tick(it) }
        assertEquals(a.stateHash(), b.stateHash())
        assertEquals(10_000, a.tic)
    }

    @Test
    fun `M2-2 run reaches documented top speed band, walk slower`() {
        val runSim = sim(SyntheticMapWad.corridor())
        run(runSim, 35, TicCmd(forward = 50))
        val runSpeed = runSim.momXRaw / 65536.0
        assertTrue(runSpeed in 14.0..18.0, "run speed $runSpeed")
        assertTrue(runSim.xUnits > 250.0, "x ${runSim.xUnits}")

        val walkSim = sim(SyntheticMapWad.corridor())
        run(walkSim, 35, TicCmd(forward = 25))
        val walkSpeed = walkSim.momXRaw / 65536.0
        assertTrue(walkSpeed in 6.5..10.0, "walk speed $walkSpeed")
    }

    @Test
    fun `M2-2 turning and head bob are deterministic`() {
        val a = sim(SyntheticMapWad.room())
        val b = sim(SyntheticMapWad.room())
        repeat(35) { a.tick(TicCmd(forward = 50, turn = 100)); b.tick(TicCmd(forward = 50, turn = 100)) }
        assertEquals(a.stateHash(), b.stateHash())
        assertEquals(a.viewZRaw(), b.viewZRaw())
        assertTrue(abs(a.angleDegrees - 35.0) < 0.5, "angle ${a.angleDegrees}")
    }

    @Test
    fun `M2-3 walls block and slide, player stays in room under fuzz`() {
        val s = sim(SyntheticMapWad.room())
        run(s, 200, TicCmd(forward = 50))
        assertTrue(s.xUnits <= 128.0 - Simulator.PLAYER_RADIUS + 1.0, "x ${s.xUnits}")
        assertTrue(s.xUnits > 100.0)

        val rng = DeterministicRng(99)
        val fuzz = sim(SyntheticMapWad.step())
        repeat(10_000) {
            fuzz.tick(
                TicCmd(
                    forward = rng.nextInt(101) - 50,
                    side = rng.nextInt(81) - 40,
                    turn = rng.nextInt(1201) - 600,
                )
            )
            assertTrue(fuzz.xUnits in -128.0..384.0, "x escaped: ${fuzz.xUnits}")
            assertTrue(fuzz.yUnits in -128.0..128.0, "y escaped: ${fuzz.yUnits}")
        }
    }

    @Test
    fun `M2-3 step up 32 is blocked, step fixture floor is higher`() {
        // Step fixture east floor is 32 > STEP_HEIGHT 24: divider blocks.
        val s = sim(SyntheticMapWad.step())
        run(s, 200, TicCmd(forward = 50))
        assertTrue(s.xUnits < 128.0, "climbed 32 step: x=${s.xUnits}")
    }

    @Test
    fun `M2-4 manual door opens on use, player walks through, door closes`() {
        val s = sim(SyntheticMapWad.door())
        run(s, 60, TicCmd(forward = 50)) // up against the closed door
        assertTrue(s.xUnits < 128.0, "through closed door: ${s.xUnits}")
        s.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        run(s, 80, TicCmd.EMPTY) // door rises 2 u/tic to 124
        assertTrue(s.sectors[1].ceilRaw shr 16 >= 100, "door ceil ${s.sectors[1].ceilRaw shr 16}")
        run(s, 120, TicCmd(forward = 50))
        assertTrue(s.xUnits > 160.0, "did not get through door: ${s.xUnits}")
        assertTrue(s.events.any { it is Simulator.Event.SpecialActivated })
    }

    @Test
    fun `M2-4 key door reports locked without key, opens with key`() {
        val s = sim(SyntheticMapWad.keyDoor())
        run(s, 60, TicCmd(forward = 50))
        s.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        assertTrue(s.events.any { it is Simulator.Event.LockedDoor })
        run(s, 40, TicCmd.EMPTY)
        assertEquals(0, s.sectors[1].ceilRaw)
        s.keysHeld += KeyColor.BLUE
        s.tick(TicCmd.EMPTY)
        s.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        run(s, 40, TicCmd.EMPTY)
        assertTrue(s.sectors[1].ceilRaw > 0)
    }

    @Test
    fun `M2-4 lift lowers on use and carries player back up`() {
        val s = sim(SyntheticMapWad.lift())
        run(s, 40, TicCmd(forward = 50))
        assertTrue(s.xUnits < 128.0, "climbed 64 lift wall: ${s.xUnits}")
        s.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        run(s, 40, TicCmd.EMPTY) // lift floor 64 -> 0 at 4 u/tic
        assertEquals(0, s.sectors[1].floorRaw)
        run(s, 6, TicCmd(forward = 50)) // onto the lift
        run(s, 8, TicCmd(forward = -50)) // brake hard, stay on the lift
        assertTrue(s.xUnits in 128.0..160.0, "not on lift: ${s.xUnits}")
        repeat(200) { // wait 105, rise back to 64; hold position on lift
            val fwd = when {
                s.xUnits < 140.0 -> 25
                s.xUnits > 148.0 -> -25
                else -> 0
            }
            s.tick(TicCmd(forward = fwd))
        }
        assertEquals(64, s.sectors[1].floorRaw shr 16)
        assertEquals(64.0, s.zUnits, 0.01)
    }

    @Test
    fun `M2-4 teleport and exit switch`() {
        val s = sim(SyntheticMapWad.teleportExit())
        run(s, 60, TicCmd(forward = 50))
        assertTrue(s.events.any { it is Simulator.Event.Teleported }, "events ${s.events}")
        assertTrue(s.xUnits > 200.0, "teleport dest x ${s.xUnits}")
        run(s, 120, TicCmd(forward = 50)) // to east wall
        s.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        assertTrue(s.levelComplete)
        assertFalse(s.secretExit)
    }

    @Test
    fun `M2-5 animated flat and blinking light change frames deterministically`() {
        val wadBytes = SyntheticMapWad.room(floorFlat = "NUKAGE1", sectorSpecial = 2)
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val gfx = Graphics(wad)
        val s = sim(wadBytes)
        fun frameHash(): String =
            Renderer.render(s.toMapData(), gfx, s.camera()).sha256()
        val h0 = frameHash()
        run(s, 35, TicCmd.EMPTY)
        val h35 = frameHash()
        run(s, 35, TicCmd.EMPTY)
        val h70 = frameHash()
        assertNotEquals(h0, h35)
        assertNotEquals(h35, h70)
        // Same run again: identical hashes.
        val again = sim(wadBytes)
        assertEquals(h0, Renderer.render(again.toMapData(), gfx, again.camera()).sha256())
        run(again, 70, TicCmd.EMPTY)
        assertEquals(h70, Renderer.render(again.toMapData(), gfx, again.camera()).sha256())
    }

    @Test
    fun `D5r6 wall slide preserves tangential momentum`() {
        val s = sim(SyntheticMapWad.room())
        s.xRaw = 100 shl 16; s.yRaw = 0
        s.momXRaw = 14 shl 16; s.momYRaw = 10 shl 16
        s.tick(TicCmd.EMPTY)
        // East wall at x=128: slide north, no east penetration,
        // tangential (y) momentum preserved, normal (x) removed.
        assertTrue(s.xUnits <= 112.0, "x ${s.xUnits}")
        assertTrue(s.yUnits > 5.0, "did not slide: y ${s.yUnits}")
        assertEquals(0, s.momXRaw)
    }

    @Test
    fun `D5r7 fast east movement splits into half steps`() {
        val s = sim(SyntheticMapWad.room())
        s.xRaw = 100 shl 16; s.yRaw = 0
        s.momXRaw = 20 shl 16; s.momYRaw = 0
        s.tick(TicCmd.EMPTY)
        // East wall at x=128, radius 16: a single 20-unit step to
        // x=120 is blocked outright; the documented half-step
        // split (>15 east) reaches the intermediate x=110 first.
        assertTrue(s.xUnits > 105.0, "half-step did not advance: x ${s.xUnits}")
        assertTrue(s.xUnits <= 112.0, "penetrated wall: x ${s.xUnits}")
    }

    @Test
    fun `D5r7 walk trigger fires on center crossing`() {
        val s = sim(SyntheticMapWad.teleportExit())
        s.xRaw = 120 shl 16; s.yRaw = 0
        s.momXRaw = 12 shl 16; s.momYRaw = 0
        s.tick(TicCmd.EMPTY)
        assertTrue(s.events.any { it is Simulator.Event.Teleported },
            "walk teleport did not fire: ${s.events}")
    }

    @Test
    fun `D5r6 use ray needs front side and facing`() {
        // Front side, facing the door line within range: activates.
        val front = sim(SyntheticMapWad.door())
        front.xRaw = 80 shl 16
        front.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        assertTrue(front.events.any {
            it is Simulator.Event.SpecialActivated && it.special == 1
        }, "front use did not activate: ${front.events}")
        // Back side of the same line, facing it: no activation.
        val back = sim(SyntheticMapWad.door())
        back.xRaw = 180 shl 16
        back.angle = Int.MIN_VALUE // facing west, toward divider
        back.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        assertTrue(back.events.none {
            it is Simulator.Event.SpecialActivated
        }, "back-side use activated: ${back.events}")
        // Front side but facing away: no activation.
        val away = sim(SyntheticMapWad.door())
        away.xRaw = 80 shl 16
        away.angle = Int.MIN_VALUE
        away.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        assertTrue(away.events.none {
            it is Simulator.Event.SpecialActivated
        }, "facing-away use activated: ${away.events}")
    }

    @Test
    fun `D5r6 solid thing above or below does not block`() {
        val s = sim(SyntheticMapWad.step())
        // Imp at (256,0) on floor 32; player passes overhead.
        s.xRaw = 240 shl 16; s.yRaw = 0; s.zRaw = 200 shl 16
        s.momXRaw = 10 shl 16
        s.tick(TicCmd.EMPTY)
        assertTrue(s.xUnits > 245.0, "blocked by thing below: x ${s.xUnits}")
    }

    @Test
    fun `M2-3 solid thing blocks, pickup does not`() {
        val wad = SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0,
            extraThings = listOf(
                intArrayOf(64, 0, 0, 2035, 7), // barrel, solid r10
            ),
        )
        val s = sim(wad)
        run(s, 100, TicCmd(forward = 50))
        assertTrue(s.xUnits < 64.0, "walked through barrel: ${s.xUnits}")
        assertTrue(s.xUnits > 30.0)
    }

    // Skill-flag placement pins (Glenn, 28 Dec 2026): a thing with
    // no skill bits (flags and 0x07 == 0) is authored intent for
    // all skills and is placed on every skill. Deliberate
    // deviation from strict skill-bit-only filtering -- do not
    // "fix" Simulator's placement filter to strict behavior.
    // Probe is barrel 2035: unregistered in this harness, placed
    // solid r10 via the DECORATION_RADII fallback, so the flag
    // filter is tested in isolation (no monster RNG, no pickup).
    private fun barrelSim(flags: Int, skill: Int): Simulator = sim(
        SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0,
            extraThings = listOf(intArrayOf(64, 0, 0, 2035, flags)),
        ),
        skill = skill,
    )

    @Test
    fun `thing with no skill bits is placed on every skill`() {
        for (skill in listOf(1, 2, 3, 4, 5)) {
            val s = barrelSim(flags = 0, skill = skill)
            val barrel = s.things.singleOrNull { it.type == 2035 }
            assertTrue(barrel != null,
                "skill $skill: no-skill-bit barrel not placed")
            assertEquals(1, s.things.size, "skill $skill")
            assertTrue(barrel!!.solid, "skill $skill: barrel not solid")
            assertEquals(10, barrel.radius, "skill $skill")
            assertEquals(0, barrel.flags, "skill $skill")
        }
        // Non-skill bits alone still count as no skill bits: the
        // mask is 0x07, not flags == 0 (0x08 = ambush).
        val ambush = barrelSim(flags = 0x08, skill = 3)
        assertEquals(listOf(2035), ambush.things.map { it.type },
            "ambush-only barrel not placed on skill 3")
    }

    @Test
    fun `skill-bit mismatch is not placed, matching bit is`() {
        // skillBit map: skills 1-2 -> 0x01, skill 3 -> 0x02,
        // skills 4-5 -> 0x04.
        for ((flags, skill) in listOf(
            0x01 to 3, 0x01 to 5,
            0x02 to 1, 0x02 to 5,
            0x04 to 1, 0x04 to 3,
        )) {
            val s = barrelSim(flags, skill)
            assertEquals(0, s.things.size,
                "flags $flags placed on mismatched skill $skill")
        }
        for ((flags, skill) in listOf(
            0x01 to 1, 0x01 to 2, 0x02 to 3,
            0x04 to 4, 0x04 to 5, 0x07 to 1, 0x07 to 3, 0x07 to 5,
        )) {
            val s = barrelSim(flags, skill)
            assertEquals(listOf(2035), s.things.map { it.type },
                "flags $flags not placed on matching skill $skill")
        }
    }

    @Test
    fun `not-in-single-player thing is excluded even with no skill bits`() {
        for (skill in listOf(1, 3, 5)) {
            val s = barrelSim(flags = 0x10, skill = skill)
            assertEquals(0, s.things.size,
                "skill $skill: 0x10 barrel placed despite no skill bits")
        }
        val s = barrelSim(flags = 0x10 or 0x07, skill = 3)
        assertEquals(0, s.things.size, "0x10|0x07 barrel placed on skill 3")
    }

    @Test
    fun `player coop and deathmatch starts are never placed things`() {
        for (startFlags in listOf(7, 0)) {
            val s = sim(
                SyntheticMapWad.threeRoom(
                    midCeil = 128, dividerSpecial = 0,
                    extraThings = listOf(
                        intArrayOf(64, 0, 0, 1, startFlags),
                        intArrayOf(64, 32, 0, 2, startFlags),
                        intArrayOf(64, -32, 0, 3, startFlags),
                        intArrayOf(96, 32, 0, 4, startFlags),
                        intArrayOf(96, -32, 0, 11, startFlags),
                        intArrayOf(32, 64, 0, 2035, 0),
                    ),
                ),
                skill = 3,
            )
            assertEquals(listOf(2035), s.things.map { it.type },
                "startFlags $startFlags: starts leaked into things")
            assertEquals(0.0, s.xUnits, 0.001, "startFlags $startFlags")
            assertEquals(0.0, s.yUnits, 0.001, "startFlags $startFlags")
            assertTrue(s.voodooDolls.isEmpty(), "startFlags $startFlags")
        }
    }

    @Test
    fun `D5r15 bbox footprint floor supports player on ledge edge`() {
        // Step map: west floor 0, east floor 32, divider x=128.
        // Center west of the divider but bbox (radius 16) overlaps
        // the east ledge: footprint floor is 32, so the player
        // stands at z=32 instead of falling to the center floor 0.
        val s = sim(SyntheticMapWad.step())
        s.xRaw = 120 shl 16; s.yRaw = 0; s.zRaw = 32 shl 16
        s.momXRaw = 0; s.momYRaw = 0; s.momZRaw = 0
        repeat(10) { s.tick(TicCmd.EMPTY) }
        assertEquals(32.0, s.zUnits, 0.001, "fell off ledge edge: z ${s.zUnits}")
        assertTrue(s.onGround)
    }

    @Test
    fun `D5r21 too-low opening sector does not support player`() {
        // Middle sector floor 32 / ceil 64: opening 32 < player
        // height 56, so its floor must not support the bbox
        // footprint; the player falls to the west floor 0.
        val s = sim(SyntheticMapWad.threeRoom(
            midFloor = 32, midCeil = 64, dividerSpecial = 0))
        s.xRaw = 120 shl 16; s.yRaw = 0; s.zRaw = 32 shl 16
        s.momXRaw = 0; s.momYRaw = 0; s.momZRaw = 0
        repeat(20) { s.tick(TicCmd.EMPTY) }
        assertEquals(0.0, s.zUnits, 0.001,
            "supported by too-low opening: z ${s.zUnits}")
    }

    @Test
    fun `vanilla stair types 7 8 100 127 build the whole chain`() {
        for ((special, amount) in listOf(7 to 8, 8 to 8, 100 to 16, 127 to 16)) {
            val s = sim(SyntheticMapWad.stairsChain(special))
            // Walk east across/near the divider, pressing use for
            // switch types; then let movers settle.
            repeat(12) { s.tick(TicCmd(forward = 50)) }
            repeat(60) { i ->
                s.tick(TicCmd(
                    buttons = if (i % 2 == 0) TicCmd.BUTTON_USE else 0,
                ))
            }
            repeat(200) { s.tick(TicCmd()) }
            assertEquals(amount, s.sectors[1].floorRaw shr 16,
                "special $special first step")
            assertEquals(2 * amount, s.sectors[2].floorRaw shr 16,
                "special $special second step (chain, not just tagged)")
            assertEquals(0, s.sectors[0].floorRaw shr 16,
                "special $special must not chain into diff-flat west")
        }
    }

    @Test
    fun `stairs climb away from the lines that face the step before, never back into the start room`() {
        // The west room has the same floor picture, but the line between
        // faces it, not the first step: it is not part of the flight.
        val s = sim(SyntheticMapWad.threeRoom(midCeil = 128, midTag = 1, dividerSpecial = 8, dividerTag = 1))
        repeat(12) { s.tick(TicCmd(forward = 50)) }
        repeat(260) { s.tick(TicCmd()) }
        assertEquals(listOf(0, 8, 16), List(3) { s.sectors[it].floorRaw shr 16 })
    }

    @Test
    fun `each stair step ends one above the step before it, wherever its own floor lay`() {
        // E4M8: the room at the top of the flight already lies as high as the last step ends.
        for (start in listOf(16, 4, 0, -24, 40)) {
            val s = sim(SyntheticMapWad.stairsChain(8))
            s.sectors[2].floorRaw = start shl 16
            repeat(12) { s.tick(TicCmd(forward = 50)) }
            repeat(260) { s.tick(TicCmd()) }
            assertEquals(listOf(0, 8, 16), List(3) { s.sectors[it].floorRaw shr 16 }, "second step from $start")
        }
    }

    @Test
    fun `a stair step that lies too high drops to its height at once`() {
        val s = sim(SyntheticMapWad.stairsChain(8))
        s.sectors[2].floorRaw = 40 shl 16
        var tics = 0
        while (s.sectors[1].floorRaw == 0 && tics++ < 60) s.tick(TicCmd(forward = 50))
        s.tick(TicCmd())
        assertTrue(s.sectors[1].floorRaw shr 16 in 0..7, "the first step is still on its way: ${s.sectors[1].floorRaw shr 16}")
        assertEquals(16, s.sectors[2].floorRaw shr 16)
    }

    @Test
    fun `candles and the hanging bodies that block nobody let the player through`() {
        for ((type, stops) in listOf(34 to false, 59 to false, 60 to false, 61 to false, 62 to false, 63 to false,
            30 to true, 35 to true, 53 to true)) {
            val s = sim(SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0,
                extraThings = listOf(intArrayOf(80, 0, 0, type, 7))))
            repeat(40) { s.tick(TicCmd(forward = 50)) }
            assertEquals(stops, s.xUnits < 80, "type $type: player at ${s.xUnits}")
        }
    }

    @Test
    fun `a door does not shut on a player who stands half in the doorway`() {
        val s = sim(SyntheticMapWad.door())
        repeat(20) { s.tick(TicCmd(forward = 50)) }
        repeat(6) { i -> s.tick(TicCmd(buttons = if (i == 1) TicCmd.BUTTON_USE else 0)) }
        repeat(60) { s.tick(TicCmd()) }
        s.xRaw = 118 shl 16; s.yRaw = 0; s.momXRaw = 0; s.momYRaw = 0        // ten units short of the door, six of the body in it
        assertEquals(0, s.playerSector)
        repeat(700) {
            s.tick(TicCmd())
            assertTrue(s.sectors[1].ceilRaw shr 16 >= 56 || s.xUnits + 16 <= 128, "door at ${s.sectors[1].ceilRaw shr 16}")
        }
        repeat(30) { s.tick(TicCmd(forward = -50)) }
        assertTrue(s.xUnits < 60, "the player can walk away: x ${s.xUnits}")
        repeat(400) { s.tick(TicCmd()) }
        assertEquals(0, s.sectors[1].ceilRaw shr 16, "and then it shuts")
    }

    @Test
    fun `a ceiling that comes down without crushing waits for the player to step aside`() {
        val r = registries()
        r.linedefSpecials.register(LinedefSpecial(44, "ceiling down", false, SpecialTrigger.WALK, SpecialKind.CEILING_MOVE,
            false, null, 1 shl 16, -1, tagged = true, amount = 8, target = MoveTarget.FLOOR_PLUS))
        val wad = (WadParser.parse(SyntheticMapWad.threeRoom(midCeil = 128, midTag = 1, dividerSpecial = 44, dividerTag = 1)) as WadResult.Ok).wad
        val s = Simulator((MapLoader.load(wad, "E1M1") as MapResult.Ok).map, r, 42)
        var tics = 0; while (s.xUnits < 132 && tics++ < 100) s.tick(TicCmd(forward = 50))
        s.xRaw = 170 shl 16; s.momXRaw = 0                                    // past it, with six units of the body still under it
        repeat(300) { s.tick(TicCmd()) }
        assertTrue(s.sectors[1].ceilRaw shr 16 in 56..60, "ceiling at ${s.sectors[1].ceilRaw shr 16}")
        repeat(20) { s.tick(TicCmd(forward = 50)) }
        assertTrue(s.xUnits > 200, "the player can walk on: x ${s.xUnits}")
        repeat(120) { s.tick(TicCmd()) }
        assertEquals(8, s.sectors[1].ceilRaw shr 16)
    }

    @Test
    fun `a lift waits for a player who stands half on it under a lower ceiling`() {
        val s = sim(SyntheticMapWad.lift())
        val top = s.sectors[1].floorRaw shr 16
        s.sectors[0].ceilRaw = (top + 40) shl 16                              // the room before it is too low to stand in at the top
        repeat(20) { s.tick(TicCmd(forward = 50)) }
        repeat(6) { i -> s.tick(TicCmd(buttons = if (i == 1) TicCmd.BUTTON_USE else 0)) }
        var tics = 0; while (s.sectors[1].floorRaw > 0 && tics++ < 200) s.tick(TicCmd())
        assertEquals(0, s.sectors[1].floorRaw)
        s.xRaw = 118 shl 16; s.yRaw = 0; s.momXRaw = 0; s.momYRaw = 0
        repeat(500) {
            s.tick(TicCmd())
            assertTrue((s.sectors[0].ceilRaw - s.sectors[1].floorRaw) shr 16 >= 56, "lift at ${s.sectors[1].floorRaw shr 16}")
        }
        repeat(30) { s.tick(TicCmd(forward = -50)) }
        assertTrue(s.xUnits < 60, "the player can step off: x ${s.xUnits}")
        repeat(100) { s.tick(TicCmd()) }
        assertEquals(top, s.sectors[1].floorRaw shr 16, "and then it goes all the way up")
    }
}
