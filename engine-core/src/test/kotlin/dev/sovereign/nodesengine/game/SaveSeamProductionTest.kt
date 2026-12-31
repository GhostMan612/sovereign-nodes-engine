package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

/**
 * Round2 lane10: SNSV v13 + seam checkpoint wired into the
 * production save/load path (ProductionSaveLoad, the path
 * EngineHost save/quick/load and level-exit seam use).
 * Deterministic replay exact: uninterrupted vs save-mid-ride ->
 * load -> enter-next must agree on carryover, budget, toll-once,
 * and simulator hash after identical inputs.
 */
class SaveSeamProductionTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(ThingDefinition(ThingId(3004), "Zombieman", 20, 8, 20,
            setOf(CombatRole.FODDER), directorCost = 10, monster = true,
            painChance = 200, attackKind = AttackKind.HITSCAN,
            missileDamage = 15, solid = true))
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
    ): Simulator {
        val wad = (WadParser.parse(SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0,
            extraThings = listOf(intArrayOf(96, 0, 180, 3004, 7))))
            as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), seed, skill = skill, profile = profile)
    }

    private val armed = PlayerCarryover(
        health = 150, armor = 80, armorType = 1, backpack = true,
        ammo = mapOf(AmmoType.BULLETS to 200, AmmoType.SHELLS to 40,
            AmmoType.ROCKETS to 12, AmmoType.CELLS to 90),
        weapons = setOf("fist", "pistol", "shotgun"),
        currentWeapon = "shotgun",
    )

    /** Seam as EngineHost.onLevelComplete builds it: chapter
     *  boundary E1M1 -> E2M1 in the synthetic fixture (map name is
     *  the saved sim's map; position already advanced). */
    private fun begunSeam(rideTics: Int = 10): VirtualSeamTransit {
        val seam = VirtualSeamTransit("E1M1", "E2M1", CampaignMode.CONTINUOUS,
            chapterBoundary = true, rideTics = rideTics, seed = 42)
        seam.begin(armed, "exit-hash", MapBaselineThreat(20))
        return seam
    }

    private fun shellAtNext(): GameStateMachine {
        val shell = GameStateMachine()
        shell.restoreSave(
            CampaignPosition(chapterIndex = 1, mapIndex = 0),
            shell.config, carryover = armed, phase = GamePhase.INTERMISSION)
        return shell
    }

    @Test fun `mid-ride save load enter replay exact vs uninterrupted`() {
        // Uninterrupted: ride 10, enter, apply carryover, play 210.
        val live = begunSeam()
        repeat(4) { live.tickRide() }

        // Production save at streamed=4 through SNSV v13 bytes.
        val exitSim = sim(); repeat(70) { exitSim.tick(TicCmd(forward = 40)) }
        val shell = shellAtNext()
        val save = ProductionSaveLoad.capture(exitSim, shell, live)
        assertTrue(SaveCodec.SEAM_BLOB_KEY in save.extensionBlobs,
            "seam blob must be in the production save")
        val bytes = SaveCodec.encode(save)
        assertArrayEquals(bytes, SaveCodec.encode(save), "encode deterministic")
        val decoded = (SaveCodec.decode(bytes) as SaveResult.Ok).save
        assertEquals(save, decoded)
        assertArrayEquals(bytes, SaveCodec.encode(decoded),
            "decode->encode byte-identical with seam blob")

        // Production load: prepare + candidate apply + commit.
        val prepared = (ProductionSaveLoad.prepare(decoded)
            as ProductionSaveLoad.Result.Ok).prepared
        assertEquals(GamePhase.INTERMISSION, prepared.phase)
        val restoredSeam = prepared.seam!!
        assertEquals(SeamPhase.STREAMING, restoredSeam.phase)
        assertEquals(4, restoredSeam.streamedTics, "ride progress exact")
        assertEquals(10, restoredSeam.rideTics)
        assertEquals(live.checkpoint, restoredSeam.checkpoint)
        assertEquals(live.checkpoint!!.carryover, prepared.carryover)
        val candidate = sim(seed = decoded.seed, skill = decoded.skill)
        assertNull(SaveCodec.apply(decoded, candidate))
        assertEquals(exitSim.stateHash(), candidate.stateHash())
        val shell2 = GameStateMachine(
            FrontDoorConfig(demo = true))
        ProductionSaveLoad.commit(shell2, prepared)
        assertEquals(GamePhase.INTERMISSION, shell2.phase)
        assertTrue(shell2.config.demo, "host demo flag preserved across load")
        assertEquals(prepared.carryover, shell2.carryover)

        // Finish both rides, enter both, play identical inputs.
        repeat(6) { live.tickRide(); restoredSeam.tickRide() }
        assertEquals(SeamPhase.READY, live.phase)
        assertEquals(SeamPhase.READY, restoredSeam.phase)
        val cpLive = live.enterNext()
        val cpRestored = restoredSeam.enterNext()
        assertEquals(cpLive, cpRestored, "checkpoint/budget/toll identical")
        // Toll exactly once: bullets 200 -> 100, never 50.
        assertEquals(100, cpRestored.carryover.ammo[AmmoType.BULLETS])
        assertThrows(IllegalStateException::class.java) { restoredSeam.enterNext() }

        val nextLive = sim(seed = cpLive.seed.toInt())
        val nextRestored = sim(seed = cpRestored.seed.toInt())
        for ((s, cp) in listOf(nextLive to cpLive, nextRestored to cpRestored)) {
            val c = cp.carryover
            s.applyCarryover(c.health, c.armor, c.armorType, c.backpack,
                c.ammo, c.weapons, c.currentWeapon)
        }
        assertEquals(nextLive.stateHash(), nextRestored.stateHash())
        repeat(210) { i ->
            val cmd = TicCmd(forward = if (i % 40 < 20) 50 else -25,
                side = if (i % 9 == 0) 40 else 0,
                turn = if (i % 11 == 0) -400 else 0,
                buttons = if (i % 17 == 0) TicCmd.BUTTON_FIRE else 0)
            nextLive.tick(cmd); nextRestored.tick(cmd)
        }
        assertEquals(nextLive.stateHash(), nextRestored.stateHash(),
            "deterministic replay exact across seam save/load")
        assertEquals(nextLive.snapshot(), nextRestored.snapshot())
    }

    @Test fun `plain save has no seam and loads to PLAYING`() {
        val s = sim(); repeat(35) { s.tick(TicCmd(forward = 25)) }
        val save = ProductionSaveLoad.capture(s, GameStateMachine(), null)
        assertFalse(SaveCodec.SEAM_BLOB_KEY in save.extensionBlobs)
        val decoded = (SaveCodec.decode(SaveCodec.encode(save))
            as SaveResult.Ok).save
        val prepared = (ProductionSaveLoad.prepare(decoded)
            as ProductionSaveLoad.Result.Ok).prepared
        assertNull(prepared.seam)
        assertEquals(GamePhase.PLAYING, prepared.phase)
        assertEquals(s.health, prepared.carryover.health)
        assertEquals(s.currentWeapon, prepared.carryover.currentWeapon)
    }

    @Test fun `corrupt or inconsistent seam blob fails decode and prepare`() {
        val s = sim()
        val save = ProductionSaveLoad.capture(s, shellAtNext(), begunSeam())
        val blob = save.extensionBlobs[SaveCodec.SEAM_BLOB_KEY]!!
        val corrupt = blob.copyOf(); corrupt[12] = (corrupt[12] + 1).toByte()
        val badSave = save.copy(extensionBlobs =
            mapOf(SaveCodec.SEAM_BLOB_KEY to corrupt))
        assertTrue(SaveCodec.decode(SaveCodec.encode(badSave))
            is SaveResult.Err, "corrupt seam must fail whole decode")
        assertTrue(ProductionSaveLoad.prepare(badSave)
            is ProductionSaveLoad.Result.Err)
        assertNotNull(SaveCodec.apply(badSave, sim()),
            "apply must reject before mutating candidate")

        // fromMap mismatch: seam for another map in this save.
        val other = VirtualSeamTransit("MAP01", "MAP02",
            CampaignMode.CONTINUOUS, chapterBoundary = false, rideTics = 5)
        other.begin(armed, "h", MapBaselineThreat(0))
        val mismatched = ProductionSaveLoad.capture(s, shellAtNext(), other)
        assertTrue(SaveCodec.decode(SaveCodec.encode(mismatched))
            is SaveResult.Err)
        // Mode mismatch: Classic seam in a Continuous save.
        val classic = VirtualSeamTransit("E1M1", "E1M2",
            CampaignMode.CLASSIC, chapterBoundary = false, rideTics = 5)
        classic.begin(armed, "h", MapBaselineThreat(0))
        val modeBad = ProductionSaveLoad.capture(s, shellAtNext(), classic)
        assertTrue(SaveCodec.decode(SaveCodec.encode(modeBad))
            is SaveResult.Err)
    }

    @Test fun `failed apply leaves candidate untouched`() {
        val s = sim(); repeat(35) { s.tick(TicCmd(forward = 25)) }
        val save = ProductionSaveLoad.capture(s, shellAtNext(), begunSeam())
        val blob = save.extensionBlobs[SaveCodec.SEAM_BLOB_KEY]!!
        val corrupt = blob.copyOf(); corrupt[12] = (corrupt[12] + 1).toByte()
        val bad = save.copy(extensionBlobs =
            mapOf(SaveCodec.SEAM_BLOB_KEY to corrupt))
        val candidate = sim(); repeat(10) { candidate.tick(TicCmd(forward = 10)) }
        val before = candidate.stateHash()
        assertNotNull(SaveCodec.apply(bad, candidate))
        assertEquals(before, candidate.stateHash(),
            "atomicity: rejected load must not mutate the candidate")
    }

    @Test fun `strict capture carries no seam and strict seam blob rejected`() {
        val strict = sim(profile = EngineProfile.VANILLA_STRICT)
        val save = ProductionSaveLoad.capture(strict, shellAtNext(), begunSeam())
        assertFalse(SaveCodec.SEAM_BLOB_KEY in save.extensionBlobs)
        val decoded = (SaveCodec.decode(SaveCodec.encode(save))
            as SaveResult.Ok).save
        assertTrue(decoded.extensionBlobs.isEmpty())
        // Hand-crafted strict save with a seam blob: typed error.
        val blob = SeamCheckpointCodec.encodeState(begunSeam().snapshotState()!!)!!
        val crafted = save.copy(extensionBlobs =
            mapOf(SaveCodec.SEAM_BLOB_KEY to blob))
        assertNotNull(SaveCodec.seamError(crafted))
    }

    @Test fun `terminal seam captures no blob`() {
        val s = sim()
        val seam = begunSeam(rideTics = 1)
        seam.tickRide(); seam.enterNext()
        val save = ProductionSaveLoad.capture(s, shellAtNext(), seam)
        assertFalse(SaveCodec.SEAM_BLOB_KEY in save.extensionBlobs,
            "ENTERED seam has no boundary left to resume")
        val idle = VirtualSeamTransit("E1M1", "E1M2",
            CampaignMode.CONTINUOUS, chapterBoundary = false)
        assertFalse(SaveCodec.SEAM_BLOB_KEY in
            ProductionSaveLoad.capture(s, shellAtNext(), idle).extensionBlobs)
    }

    @Test fun `capture normalizes shell config drift to sim truth`() {
        val s = sim(skill = 3)
        val shell = GameStateMachine(FrontDoorConfig(skill = 5))
        val save = ProductionSaveLoad.capture(s, shell, null)
        assertEquals(3, save.config.skill)
        assertEquals(3, save.skill)
        val decoded = (SaveCodec.decode(SaveCodec.encode(save))
            as SaveResult.Ok).save
        // Candidate built from save config (host path) must apply.
        assertNull(SaveCodec.apply(decoded,
            sim(seed = decoded.seed, skill = decoded.config.skill)))
    }

    @Test fun `seam state codec v2 exact and v1 compat`() {
        val seam = begunSeam(rideTics = 7)
        repeat(3) { seam.tickRide() }
        val state = seam.snapshotState()!!
        val blob = SeamCheckpointCodec.encodeState(state)!!
        assertArrayEquals(blob, SeamCheckpointCodec.encodeState(state))
        assertEquals(state, SeamCheckpointCodec.decodeState(blob))
        // v1 checkpoint-only blob decodes as fresh chamber ride.
        val v1 = SeamCheckpointCodec.encode(state.checkpoint)
        val fromV1 = SeamCheckpointCodec.decodeState(v1)!!
        assertEquals(state.checkpoint, fromV1.checkpoint)
        assertEquals(SeamPhase.CHAMBER, fromV1.phase)
        assertEquals(0, fromV1.streamedTics)
        // Inconsistent states never encode / decode.
        assertNull(SeamCheckpointCodec.encodeState(
            state.copy(phase = SeamPhase.ENTERED)))
        assertNull(SeamCheckpointCodec.encodeState(
            state.copy(streamedTics = 99)))
        assertNull(SeamCheckpointCodec.encodeState(
            state.copy(phase = SeamPhase.READY)))
        val corrupt = blob.copyOf(); corrupt[20] = (corrupt[20] + 1).toByte()
        assertNull(SeamCheckpointCodec.decodeState(corrupt))
    }

    @Test fun `slots round trip seam save atomically`() {
        val dir = Files.createTempDirectory("snsv-seam").toFile()
        try {
            val s = sim(); repeat(35) { s.tick(TicCmd(forward = 25)) }
            val seam = begunSeam(); repeat(2) { seam.tickRide() }
            val save = ProductionSaveLoad.capture(s, shellAtNext(), seam)
            val slots = SaveSlots(dir)
            assertNull(slots.write(-1, save))
            assertNull(slots.write(0, save))
            val read = (slots.read(-1) as SaveResult.Ok).save
            assertEquals(save, read)
            assertEquals(2, SaveCodec.seamState(read)!!.streamedTics)
            assertTrue(dir.listFiles()!!.none { it.name.endsWith(".tmp") },
                "no tmp leftovers after atomic write")
            assertTrue(slots.read(7) is SaveResult.Err)
            assertTrue(slots.write(-2, save) is SaveError.Io,
                "invalid slot is typed, never aliases quicksave")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `seam codec rejects non-canonical weapons and negative vitals`() {
        // Hand-craft blobs the encoder would never emit (valid CRC):
        // unsorted weapons would break decode->encode byte identity.
        fun withCrc(body: ByteArray): ByteArray {
            val crc = java.util.zip.CRC32().apply { update(body) }.value.toInt()
            return body + ByteArray(4) { (crc shr (8 * it)).toByte() }
        }
        fun blob(weapons: List<String>, health: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            fun i32(v: Int) { for (s in 0..24 step 8) out.write((v shr s) and 0xFF) }
            fun str(v: String) { val b = v.toByteArray(); i32(b.size); out.write(b) }
            out.write("SNSM".toByteArray()); out.write(2)
            str("E1M1"); str("E1M2"); str("CONTINUOUS")
            out.write(0); out.write(0)
            i32(health); i32(0); i32(0); out.write(0)
            repeat(AmmoType.entries.size) { i32(0) }
            i32(weapons.size); weapons.forEach { str(it) }
            str(weapons.firstOrNull() ?: "pistol")
            i32(0); str("h"); repeat(8) { out.write(0) }
            str("CHAMBER"); i32(0); i32(105)
            return withCrc(out.toByteArray())
        }
        assertNotNull(SeamCheckpointCodec.decodeState(
            blob(listOf("fist", "pistol"), 100)))
        assertNull(SeamCheckpointCodec.decodeState(
            blob(listOf("pistol", "fist"), 100)), "unsorted weapons")
        assertNull(SeamCheckpointCodec.decodeState(
            blob(listOf("fist", "pistol"), -1)), "negative health")
    }
}
