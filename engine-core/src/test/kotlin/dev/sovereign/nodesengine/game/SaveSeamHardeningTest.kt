package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.DemoCodec
import dev.sovereign.nodesengine.sim.DemoEvent
import dev.sovereign.nodesengine.sim.DemoHeader
import dev.sovereign.nodesengine.sim.DemoResult
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.zip.CRC32

/** Lane11 prototype: save/seam/replay exactness hardening.
 *  Desired-behaviour tests; several fail on 18e2f4e by design. */
class SaveSeamHardeningTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(ThingDefinition(ThingId(3004), "Zombieman", 20, 8, 20,
            setOf(CombatRole.FODDER), directorCost = 10, monster = true, painChance = 200,
            attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true))
        r.things.register(ThingDefinition(ThingId(2001), "Shotgun", 1, 0, 20, emptySet(),
            pickupKind = PickupKind.WEAPON, pickupAmount = 8,
            pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun"))
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        return r
    }
    private fun sim(profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
                    seed: Int = 42, skill: Int = 3): Simulator {
        val wad = (WadParser.parse(SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0,
            extraThings = listOf(intArrayOf(96, 0, 180, 3004, 7), intArrayOf(32, 0, 0, 2001, 7))))
            as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), seed, skill = skill, profile = profile)
    }
    private fun saveOf(s: Simulator = sim()): SaveGame {
        repeat(35) { s.tick(TicCmd(forward = 25)) }
        return SaveCodec.capture(s, GameStateMachine(), mapOf("a" to byteArrayOf(9)))
    }
    private fun withCrc(body: ByteArray): ByteArray {
        val crc = CRC32().apply { update(body) }.value.toInt()
        return body + byteArrayOf(crc.toByte(), (crc shr 8).toByte(),
            (crc shr 16).toByte(), (crc shr 24).toByte())
    }

    // ---- anchors that must stay green ----
    @Test fun `encode canonical and decode-encode byte identical`() {
        val s = sim(); repeat(70) { s.tick(TicCmd(forward = 50,
            buttons = if (it % 20 == 0) TicCmd.BUTTON_FIRE else 0)) }
        val a = SaveCodec.capture(s, GameStateMachine(),
            linkedMapOf("z" to byteArrayOf(1), "a" to byteArrayOf(2, 3)))
        val b = SaveCodec.capture(s, GameStateMachine(),
            linkedMapOf("a" to byteArrayOf(2, 3), "z" to byteArrayOf(1)))
        assertArrayEquals(SaveCodec.encode(a), SaveCodec.encode(b),
            "blob insertion order must not change save bytes")
        val decoded = (SaveCodec.decode(SaveCodec.encode(a)) as SaveResult.Ok).save
        assertArrayEquals(SaveCodec.encode(a), SaveCodec.encode(decoded),
            "decode->encode must be byte-identical (canonical form)")
    }

    @Test fun `save continue 350 tics hash exact`() {
        val s = sim()
        repeat(105) { s.tick(TicCmd(forward = 40, turn = if (it % 7 == 0) 300 else 0,
            buttons = if (it % 13 == 0) TicCmd.BUTTON_FIRE else 0)) }
        val decoded = (SaveCodec.decode(SaveCodec.encode(
            SaveCodec.capture(s, GameStateMachine()))) as SaveResult.Ok).save
        val restored = sim(); assertNull(SaveCodec.apply(decoded, restored))
        assertEquals(s.stateHash(), restored.stateHash())
        repeat(350) { i ->
            val cmd = TicCmd(forward = if (i % 50 < 25) 50 else -25,
                side = if (i % 9 == 0) 40 else 0, turn = if (i % 11 == 0) -400 else 0,
                buttons = (if (i % 17 == 0) TicCmd.BUTTON_FIRE else 0) or
                    (if (i % 101 == 0) TicCmd.BUTTON_USE else 0))
            s.tick(cmd); restored.tick(cmd)
            if (i % 35 == 0) assertEquals(s.stateHash(), restored.stateHash(), "tic +$i")
        }
        assertEquals(s.stateHash(), restored.stateHash())
        assertEquals(s.snapshot(), restored.snapshot())
    }

    // ---- decode strictness ----
    @Test fun `trailing garbage with valid crc rejected`() {
        val bytes = SaveCodec.encode(saveOf())
        val body = bytes.copyOfRange(0, bytes.size - 4) + byteArrayOf(0x7F, 0x7F)
        assertTrue(SaveCodec.decode(withCrc(body)) is SaveResult.Err,
            "bytes after last field must not be silently ignored")
    }
    @Test fun `unknown branch name rejected not dropped`() {
        val save = saveOf().copy(position = CampaignPosition(0, 0,
            SecretBranch("No Such Branch", "X.WAD", "x", "E1", "E1M1")))
        assertTrue(SaveCodec.decode(SaveCodec.encode(save)) is SaveResult.Err)
    }
    @Test fun `mapIndex out of range rejected`() {
        val save = saveOf().copy(position = CampaignPosition(0, 999))
        assertTrue(SaveCodec.decode(SaveCodec.encode(save)) is SaveResult.Err)
    }
    @Test fun `duplicate extension blob key rejected`() {
        val bytes = SaveCodec.encode(saveOf()) // one blob "a"=[9]
        val body = bytes.copyOfRange(0, bytes.size - 4)
        // tail layout: count i32 | keyLen i32 'a' | size i32 0x09
        val tail = body.copyOfRange(body.size - 14, body.size)
        assertEquals(1, tail[0].toInt()); assertEquals('a'.code, tail[8].toInt())
        val dup = body.copyOfRange(0, body.size - 14) +
            byteArrayOf(2, 0, 0, 0) + tail.copyOfRange(4, 14) + tail.copyOfRange(4, 14)
        assertTrue(SaveCodec.decode(withCrc(dup)) is SaveResult.Err,
            "second blob with same key must not silently overwrite first")
    }
    @Test fun `equals distinguishes config`() {
        val save = saveOf()
        val other = save.copy(config = save.config.copy(skill = save.config.skill + 1))
        assertNotEquals(save, other)
    }

    // ---- apply / restore exactness ----
    @Test fun `apply rejects profile skill seed mismatch`() {
        val save = saveOf()
        assertNotNull(SaveCodec.apply(save, sim(profile = EngineProfile.VANILLA_STRICT)),
            "profile mismatch")
        assertNotNull(SaveCodec.apply(save, sim(skill = 5)), "skill mismatch (nightmare respawn/fast)")
        assertNotNull(SaveCodec.apply(save, sim(seed = 7)), "seed mismatch (director/genealogy)")
    }
    @Test fun `restore shape mismatch is typed not crash`() {
        val save = saveOf()
        val bad = save.copy(snapshot = save.snapshot.copy(sectorCeilRaw = emptyList()))
        assertEquals(SaveError.ShapeMismatch, SaveCodec.apply(bad, sim()))
        val badSide = save.copy(snapshot = save.snapshot.copy(sideUpper = listOf("X")))
        assertEquals(SaveError.ShapeMismatch, SaveCodec.apply(badSide, sim()))
    }
    @Test fun `restore wrong-size optional list is typed not silent skip`() {
        val save = saveOf()
        val bad = save.copy(snapshot = save.snapshot.copy(d5Things = listOf(1, 2, 3)))
        assertEquals(SaveError.ShapeMismatch, SaveCodec.apply(bad, sim()),
            "non-empty wrong-size per-thing list must not restore 'successfully' with defaults")
    }
    @Test fun `thing spawn point survives save load`() {
        val s = sim()
        val monster = s.things.first { it.type == 3004 }
        val spawnX = monster.spawnXRaw; val spawnY = monster.spawnYRaw
        monster.xRaw += 64 shl 16; monster.yRaw += 32 shl 16 // wandered from spawn
        val decoded = (SaveCodec.decode(SaveCodec.encode(
            SaveCodec.capture(s, GameStateMachine()))) as SaveResult.Ok).save
        val restored = sim(); assertNull(SaveCodec.apply(decoded, restored))
        val rm = restored.things.first { it.type == 3004 }
        assertEquals(spawnX, rm.spawnXRaw, "nightmare respawn point must be original spawn")
        assertEquals(spawnY, rm.spawnYRaw)
    }
    @Test fun `held fire trigger state survives save load`() {
        val s = sim()
        s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))       // shot 1
        repeat(5) { s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE)) } // held, cooldown
        val decoded = (SaveCodec.decode(SaveCodec.encode(
            SaveCodec.capture(s, GameStateMachine()))) as SaveResult.Ok).save
        val restored = sim(); assertNull(SaveCodec.apply(decoded, restored))
        assertEquals(s.stateHash(), restored.stateHash(), "hash equal at load (blind spot)")
        repeat(35) { // hold through next shot: dispersal RNG must match
            val cmd = TicCmd(buttons = TicCmd.BUTTON_FIRE); s.tick(cmd); restored.tick(cmd)
        }
        assertEquals(s.stateHash(), restored.stateHash(),
            "held-fire dispersal after load must match uninterrupted run")
        assertEquals(s.snapshot(), restored.snapshot())
    }

    // ---- seam ----
    private val armed = PlayerCarryover(health = 140, armor = 80, armorType = 1, backpack = true,
        ammo = mapOf(AmmoType.BULLETS to 200, AmmoType.CELLS to 90),
        weapons = setOf("fist", "pistol", "plasma"), currentWeapon = "plasma")
    @Test fun `seam zero ride is immediately ready`() {
        val seam = VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS,
            chapterBoundary = false, rideTics = 0)
        seam.begin(armed, "h", MapBaselineThreat(20))
        assertEquals(1.0, seam.streamProgress)
        assertEquals(SeamPhase.READY, seam.phase)
        seam.enterNext(); assertEquals(SeamPhase.ENTERED, seam.phase)
    }
    @Test fun `seam fail after entered does not rewrite history`() {
        val seam = VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS,
            chapterBoundary = false, rideTics = 1)
        seam.begin(armed, "h", MapBaselineThreat(20)); seam.tickRide(); seam.enterNext()
        assertThrows(IllegalStateException::class.java) { seam.fail("late") }
        assertEquals(SeamPhase.ENTERED, seam.phase)
    }
    @Test fun `seam checkpoint immune to caller mutation`() {
        val ammo = mutableMapOf(AmmoType.BULLETS to 200)
        val weapons = mutableSetOf("pistol")
        val seam = VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS, chapterBoundary = false)
        val cp = seam.begin(PlayerCarryover(ammo = ammo, weapons = weapons), "h", MapBaselineThreat(0))
        ammo[AmmoType.BULLETS] = 0; weapons.clear()
        assertEquals(200, cp.carryover.ammo[AmmoType.BULLETS])
        assertEquals(setOf("pistol"), cp.carryover.weapons)
    }
    @Test fun `seam deterministic checkpoint and exactly once`() {
        fun run(): SeamCheckpoint {
            val seam = VirtualSeamTransit("E1M8", "E2M1", CampaignMode.CONTINUOUS,
                chapterBoundary = true, rideTics = 2, seed = 99)
            val cp = seam.begin(armed, "hash", MapBaselineThreat(20))
            assertThrows(IllegalStateException::class.java) {
                seam.begin(armed, "hash", MapBaselineThreat(20)) }
            seam.tickRide(); seam.tickRide()
            assertEquals(cp, seam.enterNext())
            assertThrows(IllegalStateException::class.java) { seam.enterNext() }
            return cp
        }
        assertEquals(run(), run())
    }

    // ---- demo replay ----
    @Test fun `demo encode preserves out-of-live-range move bytes`() {
        val header = DemoHeader(109, 3, 1, 1)
        val cmds = listOf(TicCmd(forward = 100, side = -100, turnByte = -128),
            TicCmd(forward = -127, side = 127, turnByte = 127,
                buttons = TicCmd.BUTTON_FIRE or TicCmd.weaponButton(8)))
        val demo = (DemoCodec.decode(DemoCodec.encode(header, cmds)) as DemoResult.Ok).demo
        assertEquals(cmds.map { it.forward }, demo.consoleCmds().map { it.forward })
        assertEquals(cmds.map { it.side }, demo.consoleCmds().map { it.side })
        assertEquals(cmds.map { it.turnByte }, demo.consoleCmds().map { it.turnByte })
    }
    @Test fun `demo console player must be present`() {
        val bytes = DemoCodec.encode(DemoHeader(109, 3, 1, 1, consolePlayer = 2,
            playersPresent = listOf(true, false, false, false)), listOf(TicCmd()))
        assertTrue(DemoCodec.decode(bytes) is DemoResult.Err,
            "console player absent must not silently replay player 0")
    }

    // ---- v13 / seam persistence / demo events (prototype API) ----
    @Test fun `v12 fixture still decodes and restores exact`() {
        val hex = "534e53560c12000000534f5645524549474e5f455854454e4445440800000043414d504149474e060000005055424c49" +
            "430a000000434f4e54494e554f5553010103000000000000000000000000000000000000000000000000000000000400" +
            "000045314d31030000002a000000230000002c000000e6ed2300c71300000000000000000000ae000000000000000000" +
            "000064000000000000000000000000000000003200000008000000000000000000000000000000030000000400000066" +
            "69737406000000706973746f6c0700000073686f7467756e0700000073686f7467756e00000000000000000000000000" +
            "000000000000000100000000000000000000030000000000000000000000000000000300000000008000000080000000" +
            "800003000000ff000000ff000000ff0000000300000006000000464c4f4f523106000000464c4f4f523106000000464c" +
            "4f4f523103000000050000004345494c31050000004345494c31050000004345494c310c000000000000000000000000" +
            "0000000000000000000000000000000000000000000000000000000000000000000000000000000c0000000000000000" +
            "000000000000000000000000000000000000000000000000000000000000000000000000000000000000000c00000001" +
            "0000002d010000002d010000002d010000002d010000002d010000002d010000002d010000002d010000002d01000000" +
            "2d010000002d010000002d0c000000010000002d010000002d010000002d010000002d010000002d010000002d010000" +
            "002d010000002d010000002d010000002d010000002d010000002d0c0000000700000057414c4c544558070000005741" +
            "4c4c5445580700000057414c4c5445580700000057414c4c5445580700000057414c4c5445580700000057414c4c5445" +
            "580700000057414c4c5445580700000057414c4c5445580700000057414c4c5445580700000057414c4c544558070000" +
            "0057414c4c5445580700000057414c4c5445580a00000000000000000000000000000000000000000000000000000000" +
            "0000000000000000000000000000000200000000000000bc0b0000070000001400000001530847006400000000000000" +
            "b30000000000000000000000000000001400000001000000feffffffe6ed2300c7130000000000000000000000000000" +
            "000000000000000000000000000000000000000000ffffffff00000000000000000001000000d1070000070000001400" +
            "000000000020000000000000000000000000000000000000000000000000000100000004000000ffffffff0000000000" +
            "000000000000000000000000000000000000000000000000000000000000000000000000ffffffff0000000000000000" +
            "00000000000000000000000000000000000100000000000000020000000000000000ffffffff18fcffff000000000103" +
            "0000000000000000000000000000000c0000000000000000000000000000000000000000000000000000000000000000" +
            "0000000000000000000000000000000000000000000000000000000000000010000000ffffffff00000000ffffffff00" +
            "0000000000000000000000ffffffff00000000ffffffff00000000ffffffff000000000000000000000000ffffffff00" +
            "000000ffffffff0000000012000000000000000000000000000000000000000000000000000000000000000000000000" +
            "000000000000000000000000000000000000000000000000000000000000000000000000000000030000000000000000" +
            "000000000000000400000000000000000000000000000000000000000000000100000000000000000004000000000000" +
            "000000000000000000000000000800000003000000000000000000000000000000000000000000000000000000000000" +
            "00080000000000000000000000ffffffff090000000000000000000000ffffffff000000000800000000000000000000" +
            "000000000000000000000000000000000000000000000000000200000000000000000000000200000000000000000000" +
            "000200000000000000000000000000000001000000010000006101000000095f1aeb91"
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(12, bytes[4].toInt())
        val decoded = (SaveCodec.decode(bytes) as SaveResult.Ok).save
        val restored = sim(); assertNull(SaveCodec.apply(decoded, restored))
        assertEquals("fb0f875884722b049edf45dea25173b577e141ac859e413d682feb3edcb52050",
            restored.stateHash(), "v12 save must restore to its recorded hash")
        // Re-encode upgrades to v13 and round-trips.
        val upgraded = SaveCodec.encode(decoded)
        assertEquals(13, upgraded[4].toInt())
        assertEquals(decoded, (SaveCodec.decode(upgraded) as SaveResult.Ok).save)
    }
    @Test fun `trigger edge state is in snapshot`() {
        val held = sim(); held.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        repeat(5) { held.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE)) }
        val released = sim(); released.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        repeat(5) { released.tick(TicCmd()) }
        assertEquals(held.stateHash(), released.stateHash(), "hash-blind by design")
        assertNotEquals(held.snapshot(), released.snapshot(),
            "prevFire must be snapshot state (NOAUTOFIRE/slot edges)")
        val slotHeld = sim(); slotHeld.tick(TicCmd(buttons = TicCmd.weaponButton(3)))
        val slotNone = sim(); slotNone.tick(TicCmd())
        assertNotEquals(slotHeld.snapshot().prevWeaponSlot, slotNone.snapshot().prevWeaponSlot)
    }
    @Test fun `seam checkpoint codec round trip and resume without retoll`() {
        val seam = VirtualSeamTransit("E1M8", "E2M1", CampaignMode.CONTINUOUS,
            chapterBoundary = true, rideTics = 3, seed = -123456789L)
        val cp = seam.begin(armed, "exit-hash", MapBaselineThreat(20))
        seam.tickRide()
        val blob = SeamCheckpointCodec.encode(cp)
        assertArrayEquals(blob, SeamCheckpointCodec.encode(cp), "deterministic blob")
        val decoded = SeamCheckpointCodec.decode(blob)
        assertEquals(cp, decoded)
        val corrupt = blob.copyOf(); corrupt[10] = (corrupt[10] + 1).toByte()
        assertNull(SeamCheckpointCodec.decode(corrupt))
        // Resume mid-ride from the blob: same carryover (no second toll).
        val resumed = VirtualSeamTransit.restored(decoded!!, rideTics = 3, streamedTics = 1)
        assertEquals(SeamPhase.STREAMING, resumed.phase)
        resumed.tickRide(); resumed.tickRide()
        assertEquals(cp, resumed.enterNext())
        assertEquals(100, resumed.checkpoint!!.carryover.ammo[AmmoType.BULLETS])
    }
    @Test fun `demo special events round trip`() {
        val header = DemoHeader(109, 3, 1, 1)
        val base = DemoCodec.encode(header, listOf(TicCmd(forward = 50), TicCmd(), TicCmd()))
        base[13 + 3] = (0x80 or 0x01).toByte()                 // pause tic 0
        base[13 + 4 + 3] = (0x80 or 0x02 or (5 shl 2)).toByte() // save slot 5 tic 1
        val demo = (DemoCodec.decode(base) as DemoResult.Ok).demo
        assertEquals(DemoEvent.Pause, demo.tics[0][0].event)
        assertEquals(DemoEvent.Save(5), demo.tics[1][0].event)
        val reencoded = DemoCodec.encodeDemo(demo)
        assertNotNull(reencoded)
        assertArrayEquals(base, reencoded, "event demo must re-encode byte-identical")
    }
}
