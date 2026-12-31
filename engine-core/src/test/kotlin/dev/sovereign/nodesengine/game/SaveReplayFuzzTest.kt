package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.DemoCodec
import dev.sovereign.nodesengine.sim.DemoHeader
import dev.sovereign.nodesengine.sim.DemoResult
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.zip.CRC32
import kotlin.random.Random

/**
 * Lane B4 save/replay fuzz regressions (seed 20261219): canonical
 * SNSV/seam/SNTC strictness, silent-loss capture paths, restore
 * validation/atomicity, and demo/SNTC encode representability.
 * Desired behaviour; most fail on 0d7dac1 by design.
 */
class SaveReplayFuzzTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(ThingDefinition(ThingId(3004), "Zombieman", 20, 8, 20,
            setOf(CombatRole.FODDER), directorCost = 10, monster = true,
            painChance = 200, attackKind = AttackKind.HITSCAN,
            missileDamage = 15, solid = true))
        r.things.register(ThingDefinition(ThingId(3001), "Imp", 60, 8, 20,
            setOf(CombatRole.RUSHER), directorCost = 25, monster = true,
            attackKind = AttackKind.MELEE, meleeDamage = 10, solid = true))
        r.things.register(ThingDefinition(ThingId(3003), "Baron", 1000, 8, 20,
            setOf(CombatRole.RUSHER), directorCost = 200, monster = true,
            attackKind = AttackKind.MELEE, meleeDamage = 10, solid = true))
        r.things.register(ThingDefinition(ThingId(5), "Blue Keycard", 1, 0, 20,
            emptySet(), pickupKind = PickupKind.KEY, pickupKey = KeyColor.BLUE))
        r.things.register(ThingDefinition(ThingId(2001), "Shotgun", 1, 0, 20,
            emptySet(), pickupKind = PickupKind.WEAPON, pickupAmount = 8,
            pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun"))
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1,
            damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2,
            AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3,
            AmmoType.SHELLS, 1, 7, 15, 560, 32))
        return r
    }

    private fun sim(
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        seed: Int = 42, skill: Int = 3,
        overlay: ZoneDirectorOverlay? = null,
    ): Simulator {
        val wad = (WadParser.parse(SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0, eastTag = 7,
            extraThings = listOf(
                intArrayOf(0, 0, 0, 5, 7), intArrayOf(32, 0, 0, 2001, 7),
                intArrayOf(96, 0, 180, 3004, 7),
                intArrayOf(256, 0, 180, 3001, 7))))
            as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), seed, skill = skill,
            profile = profile,
            settings = CampaignSettings(mode = CampaignMode.CONTINUOUS),
            zoneDirectorOverlay = overlay, directorNgPlusTier = 2)
    }

    private fun withCrc(body: ByteArray): ByteArray {
        val crc = CRC32().apply { update(body) }.value.toInt()
        return body + byteArrayOf(crc.toByte(), (crc shr 8).toByte(),
            (crc shr 16).toByte(), (crc shr 24).toByte())
    }

    private fun baseBytes(): ByteArray {
        val s = sim()
        repeat(105) { s.tick(TicCmd(forward = 40,
            buttons = if (it % 13 == 0) TicCmd.BUTTON_FIRE else 0)) }
        return SaveCodec.encode(SaveCodec.capture(s, GameStateMachine(),
            linkedMapOf("z" to byteArrayOf(1), "a" to byteArrayOf(2, 3))))
    }

    // ---- SNSV canonical strictness ----

    @Test fun `non-canonical bool byte rejected`() {
        val bytes = baseBytes()
        var pos = 5
        fun skipStr() {
            val n = (0..3).fold(0) { acc, i ->
                acc or ((bytes[pos + i].toInt() and 0xFF) shl (8 * i)) }
            pos += 4 + n
        }
        skipStr(); skipStr(); skipStr(); skipStr() // profile door flavor mode
        val mutated = bytes.copyOf(); mutated[pos] = 0x7F // hellEscalates
        assertTrue(SaveCodec.decode(
            withCrc(mutated.copyOfRange(0, mutated.size - 4)))
            is SaveResult.Err)
    }

    @Test fun `invalid utf8 in save string rejected`() {
        val bytes = baseBytes()
        val needle = "E1M1".toByteArray()
        var idx = -1
        for (i in 0..bytes.size - 4) {
            if (bytes.copyOfRange(i, i + 4).contentEquals(needle)) idx = i
        }
        val mutated = bytes.copyOf()
        mutated[idx] = 0xFF.toByte(); mutated[idx + 1] = 0xFE.toByte()
        assertTrue(SaveCodec.decode(
            withCrc(mutated.copyOfRange(0, mutated.size - 4)))
            is SaveResult.Err)
    }

    @Test fun `nonzero NONE ammo rejected`() {
        val s = sim()
        val save = SaveCodec.capture(s, GameStateMachine())
        val crafted = save.copy(snapshot = save.snapshot.copy(
            ammo = save.snapshot.ammo + (AmmoType.NONE to 999)))
        assertTrue(SaveCodec.decode(SaveCodec.encode(crafted))
            is SaveResult.Err)
    }

    @Test fun `legacy config skill drift normalized to sim skill`() {
        val s = sim(skill = 3)
        val save = SaveCodec.capture(s, GameStateMachine())
        val crafted = save.copy(config = save.config.copy(skill = 5))
        val decoded = (SaveCodec.decode(SaveCodec.encode(crafted))
            as SaveResult.Ok).save
        assertEquals(decoded.skill, decoded.config.skill)
        assertNull(SaveCodec.apply(decoded,
            sim(skill = decoded.config.skill)))
    }

    @Test fun `capture drops unloadable caller seam blob`() {
        val s = sim()
        val save = SaveCodec.capture(s, GameStateMachine(),
            mapOf(SaveCodec.SEAM_BLOB_KEY to byteArrayOf(1, 2, 3)))
        assertFalse(SaveCodec.SEAM_BLOB_KEY in save.extensionBlobs)
        assertTrue(SaveCodec.decode(SaveCodec.encode(save))
            is SaveResult.Ok, "just-captured save must load")
    }

    @Test fun `strict capture strips all blobs like encode`() {
        val s = sim(profile = EngineProfile.VANILLA_STRICT)
        val save = SaveCodec.capture(s, GameStateMachine(),
            mapOf("x" to byteArrayOf(9)))
        assertTrue(save.extensionBlobs.isEmpty())
    }

    @Test fun `snsv mutation fuzz never throws and ok is canonical`() {
        val base = baseBytes()
        val rng = Random(20261219)
        repeat(3000) {
            var bytes = base.copyOf()
            repeat(1 + rng.nextInt(8)) {
                val i = rng.nextInt(bytes.size - 4)
                bytes[i] = rng.nextInt(256).toByte()
            }
            bytes = withCrc(bytes.copyOfRange(0, bytes.size - 4))
            val res = SaveCodec.decode(bytes) // must not throw
            if (res is SaveResult.Ok) {
                // config-skill normalization is the one documented
                // legacy migration; everything else is canonical.
                val re = SaveCodec.encode(res.save)
                val res2 = SaveCodec.decode(re)
                assertTrue(res2 is SaveResult.Ok)
                assertArrayEquals(re, SaveCodec.encode(
                    (res2 as SaveResult.Ok).save))
                val target = sim(profile = res.save.profile,
                    seed = res.save.seed, skill = res.save.skill)
                val before = target.snapshot()
                val err = SaveCodec.apply(res.save, target)
                if (err != null) {
                    assertEquals(before, target.snapshot(),
                        "failed apply must not mutate target")
                } else {
                    repeat(35) {
                        target.tick(TicCmd(forward = 50,
                            buttons = TicCmd.BUTTON_FIRE))
                    } // must not throw
                }
            }
        }
    }

    // ---- restore validation / atomicity ----

    @Test fun `restore rejects duplicate ids bad phase keykind radius`() {
        val s = sim(); repeat(35) { s.tick(TicCmd(forward = 25)) }
        val snap = s.snapshot()
        fun bad(mutated: Simulator.Snapshot) {
            val target = sim(); val before = target.snapshot()
            assertFalse(target.restore(mutated))
            assertEquals(before, target.snapshot(),
                "rejected restore must not mutate")
        }
        bad(snap.copy(nextThingId = 0))
        bad(snap.copy(things = snap.things.map { it.copy(phase = 999) }))
        bad(snap.copy(keyKinds = listOf("BOGUS:CARD")))
        bad(snap.copy(d5r13SoundSectors = listOf(9999)))
        bad(snap.copy(things = snap.things.mapIndexed { i, t ->
            if (i == 0) t.copy(radius = -236) else t }))
        bad(snap.copy(things = snap.things.mapIndexed { i, t ->
            if (i == 0) t.copy(radius = Int.MAX_VALUE) else t }))
        // Duplicate thing id with parallel lists grown to match.
        bad(snap.copy(
            things = snap.things + snap.things.first(),
            d5Things = snap.d5Things + snap.d5Things.take(4),
            d5r3Things = snap.d5r3Things + snap.d5r3Things.take(4),
            d5r4Things = snap.d5r4Things + snap.d5r4Things.take(4),
            d5r8Things = snap.d5r8Things + 0,
            d5r10Things = snap.d5r10Things + 0,
            d5r11Things = snap.d5r11Things + 0,
            mbf21Things = snap.mbf21Things + snap.mbf21Things.take(8),
            id24Things = snap.id24Things + snap.id24Things.take(2),
            sovereignThings = snap.sovereignThings +
                snap.sovereignThings.take(2),
            thingSpawnRaw = snap.thingSpawnRaw +
                snap.thingSpawnRaw.take(3),
            thingProjExtra = snap.thingProjExtra +
                snap.thingProjExtra.take(4),
            projHitIds = snap.projHitIds + listOf(emptyList())))
    }

    @Test fun `zone state validation failure does not mutate target`() {
        val anchor = ZoneAnchor(SpawnAnchor("E1M1", 256, 0, 7),
            telegraphed = true)
        val overlay = ZoneDirectorOverlay(
            zones = listOf(DormantZone(
                id = "key", weightPermille = 1000,
                activation = ZoneActivation.KEY_ACQUIRED,
                anchors = listOf(anchor), maxConcurrent = 1,
                waveFractionPermille =
                    DirectorFairness.WAVE_FRACTION_PERMILLE,
                cooldownTics = DirectorFairness.COOLDOWN_TICS)),
            namedElites = listOf(NamedElite(
                id = "hangar-confessor", name = "The Hangar Confessor",
                baseThing = ThingId(3003), graft = "Bulwark",
                zoneId = "key", anchor = anchor, epitaph = "x")),
            totalBudgetPoints = 400, seed = 99L, ngPlusTier = 2)
        val a = sim(overlay = overlay)
        repeat(5) { a.tick(TicCmd.EMPTY) }
        val snap = a.snapshot()
        assertTrue(snap.zoneDirectorState.isNotEmpty())
        val lines = snap.zoneDirectorState.split("\n").toMutableList()
        lines[1] = "-1" // budget: parses, fails director validation
        val crafted = snap.copy(
            zoneDirectorState = lines.joinToString("\n"),
            tic = 9999, health = 7)
        val target = sim(overlay = overlay)
        val before = target.snapshot(); val hashBefore = target.stateHash()
        assertFalse(target.restore(crafted))
        assertEquals(before, target.snapshot(),
            "late zone failure must not half-restore")
        assertEquals(hashBefore, target.stateHash())
    }

    // ---- seam ----

    @Test fun `seam ride outside codec range fails fast`() {
        assertThrows(IllegalArgumentException::class.java) {
            VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS,
                chapterBoundary = false, rideTics = 30000)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VirtualSeamTransit("E1M1", "E1M2", CampaignMode.CONTINUOUS,
                chapterBoundary = false, rideTics = -5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VirtualSeamTransit("", "E1M2", CampaignMode.CONTINUOUS,
                chapterBoundary = false)
        }
    }

    @Test fun `seam codec rejects invalid utf8 and nonzero NONE`() {
        val seam = VirtualSeamTransit("E1M1", "E1M2",
            CampaignMode.CONTINUOUS, chapterBoundary = false, rideTics = 10)
        seam.begin(PlayerCarryover(
            ammo = mapOf(AmmoType.NONE to 50, AmmoType.BULLETS to 50)),
            "exit-hash", MapBaselineThreat(0))
        seam.tickRide()
        val state = seam.snapshotState()!!
        assertFalse(AmmoType.NONE in state.checkpoint.carryover.ammo,
            "NONE stripped at begin so checkpoint round-trips exact")
        val blob = SeamCheckpointCodec.encodeState(state)!!
        val decodedState = SeamCheckpointCodec.decodeState(blob)!!
        // Decode expands sparse ammo to the full pool set
        // (pre-existing normalization); bytes are canonical.
        assertEquals(50, decodedState.checkpoint.carryover.ammo[AmmoType.BULLETS])
        assertArrayEquals(blob,
            SeamCheckpointCodec.encodeState(decodedState))
        val idx = blob.indices.first { blob[it] == 'x'.code.toByte() }
        val mutated = blob.copyOf(); mutated[idx] = 0xFF.toByte()
        assertNull(SeamCheckpointCodec.decodeState(
            withCrc(mutated.copyOfRange(0, mutated.size - 4))))
    }

    // ---- demo / SNTC replay ----

    @Test fun `demo encode refuses unrepresentable input`() {
        assertThrows(IllegalArgumentException::class.java) {
            DemoCodec.encode(DemoHeader(109, 3, 1, 1,
                playersPresent = listOf(true, true, false, false)),
                List(10) { TicCmd(forward = 50) })
        }
        assertThrows(IllegalArgumentException::class.java) {
            DemoCodec.encode(DemoHeader(109, 3, episode = 300, map = 257),
                listOf(TicCmd()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DemoCodec.encode(DemoHeader(109, 3, 1, 1),
                listOf(TicCmd(forward = -128)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DemoCodec.encode(DemoHeader(109, 3, 1, 1),
                listOf(TicCmd(buttons = TicCmd.weaponButton(9))))
        }
    }

    @Test fun `sntc v3 preserves turnByte and full move range`() {
        val cmds = listOf(
            TicCmd(forward = -128, side = 127, turn = -18000, turnByte = -128),
            TicCmd(forward = 100, side = -100, turn = 17859, turnByte = 127,
                buttons = TicCmd.BUTTON_FIRE or TicCmd.weaponButton(8)),
            TicCmd(forward = 50, turn = 300))
        val decoded = TicStream.decode(TicStream.encode(42, cmds, 3))
            as TicStream.Result.Ok
        assertEquals(cmds, decoded.cmds)
        // Replay hash equals live hash for demo-derived commands.
        val live = sim(); val replay = sim()
        repeat(20) { cmds.forEach { live.tick(it) } }
        repeat(20) { decoded.cmds.forEach { replay.tick(it) } }
        assertEquals(live.stateHash(), replay.stateHash())
    }

    @Test fun `sntc decode strict trailing skill and legacy range`() {
        val good = TicStream.encode(42, listOf(TicCmd(forward = 25)), 3)
        assertTrue(TicStream.decode(good + byteArrayOf(9))
            is TicStream.Result.Err, "trailing bytes")
        val badSkill = good.copyOf(); badSkill[5] = 99
        assertTrue(TicStream.decode(badSkill) is TicStream.Result.Err)
        // Hand-built v2 stream with out-of-live-range forward.
        val v2 = ByteArray(14 + 5)
        "SNTC".forEachIndexed { i, c -> v2[i] = c.code.toByte() }
        v2[4] = 2; v2[5] = 3; v2[6] = 42; v2[10] = 1; v2[14] = 100
        assertTrue(TicStream.decode(v2) is TicStream.Result.Err)
        v2[14] = 50
        assertTrue(TicStream.decode(v2) is TicStream.Result.Ok,
            "valid v2 stream still decodes")
    }

    @Test fun `save continue and replay determinism fuzz`() {
        val rng = Random(20261219)
        repeat(10) {
            val cmds = List(700) {
                TicCmd(
                    forward = listOf(-50, -25, 0, 25, 50).random(rng),
                    side = listOf(-50, -40, 0, 40, 50).random(rng),
                    turn = listOf(0, 300, -300, 1800, -1800).random(rng),
                    buttons = (if (rng.nextInt(10) == 0)
                        TicCmd.BUTTON_FIRE else 0) or
                        (if (rng.nextInt(50) == 0) TicCmd.BUTTON_USE else 0),
                    turnByte = if (rng.nextBoolean())
                        rng.nextInt(-128, 128) else null)
            }
            val a = sim(); val b = sim()
            cmds.take(350).forEach { a.tick(it); b.tick(it) }
            val decoded = (SaveCodec.decode(SaveCodec.encode(
                SaveCodec.capture(a, GameStateMachine())))
                as SaveResult.Ok).save
            val restored = sim()
            assertNull(SaveCodec.apply(decoded, restored))
            assertEquals(a.snapshot(), restored.snapshot())
            cmds.drop(350).forEach {
                a.tick(it); b.tick(it); restored.tick(it)
            }
            assertEquals(a.stateHash(), b.stateHash())
            assertEquals(a.stateHash(), restored.stateHash())
            assertEquals(a.snapshot(), restored.snapshot())
            val sntc = TicStream.decode(TicStream.encode(42, cmds, 3))
                as TicStream.Result.Ok
            val replay = sim(); sntc.cmds.forEach { replay.tick(it) }
            assertEquals(a.stateHash(), replay.stateHash(),
                "SNTC replay must reproduce live hash")
        }
    }
}
