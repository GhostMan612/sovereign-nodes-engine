package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.audio.MusInfo
import dev.sovereign.nodesengine.audio.MusInfoResult
import dev.sovereign.nodesengine.audio.MusicChanger
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.DeterministicRng
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M7 Boom core: generalized decode, sector bits, DEHACKED/BEX,
 *  MUSINFO, strict-inert proof. Extended-type behavior fixtures live
 *  in engine-vanilla BoomSimTest (BoomContent owner). */
class BoomTest {

    @Test
    fun `generalized ranges decode documented families`() {
        // Floor W1 fast up 24: trigger0 speed2 dir-up target24.
        val floor = BoomGeneralized.decode(0x6000 + (2 shl 3) + 0x40 + (6 shl 7))!!
        assertEquals(SpecialKind.FLOOR_MOVE, floor.kind)
        assertEquals(SpecialTrigger.WALK, floor.trigger)
        assertFalse(floor.repeatable)
        assertEquals(4 shl 16, floor.speedRaw)
        assertEquals(24, floor.amount)
        assertTrue(floor.boom!!.directionUp)
        // Ceiling SR slow down to LnC, crush bit.
        val ceiling = BoomGeneralized.decode(
            0x4000 + 3 + (1 shl 7) + 0x1000
        )!!
        assertEquals(SpecialKind.CEILING_MOVE, ceiling.kind)
        assertEquals(SpecialTrigger.USE, ceiling.trigger)
        assertTrue(ceiling.repeatable)
        assertTrue(ceiling.boom!!.crush)
        // Door P1 open-delay-close delay 150.
        val door = BoomGeneralized.decode(0x3C00 + 6 + (1 shl 3) + (1 shl 8))!!
        assertEquals(SpecialKind.DOOR, door.kind)
        assertEquals(SpecialTrigger.PUSH, door.trigger)
        assertEquals(150, door.waitTics)
        assertFalse(door.tagged)
        // Locked door: blue card, sk=ck.
        val locked = BoomGeneralized.decode(0x3800 + 6 + (1 shl 3) + (2 shl 6) + 0x200)!!
        assertEquals(2, locked.boom!!.lockKind)
        assertTrue(locked.boom!!.skullEqualsCard)
        assertEquals(150, locked.waitTics)
        // Lift WR perpetual.
        val lift = BoomGeneralized.decode(0x3400 + 1 + (2 shl 3) + (3 shl 8))!!
        assertEquals(SpecialKind.LIFT, lift.kind)
        assertEquals("liftPerpetual", lift.boom!!.staticKind)
        // Stairs S1 step 16 up ignore-texture.
        val stairs = BoomGeneralized.decode(0x3000 + 2 + (2 shl 6) + 0x100 + 0x200)!!
        assertEquals(SpecialKind.STAIRS, stairs.kind)
        assertEquals(16, stairs.amount)
        assertTrue(stairs.boom!!.ignoreTexture)
        // Crusher GR silent monster.
        val crusher = BoomGeneralized.decode(0x2F80 + 5 + 0x20 + 0x40)!!
        assertEquals(SpecialKind.CRUSHER, crusher.kind)
        assertEquals(SpecialTrigger.SHOOT, crusher.trigger)
        assertTrue(crusher.boom!!.silent)
        assertTrue(crusher.boom!!.monsterActivate)
        // Outside range + vanilla numbers do not decode.
        assertNull(BoomGeneralized.decode(1))
        assertNull(BoomGeneralized.decode(0x8000))
        // Every generalized number decodes (20608 types).
        var count = 0
        for (n in 0x2F80..0x7FFF) if (BoomGeneralized.decode(n) != null) count++
        assertEquals(20608, count)
    }

    @Test
    fun `generalized sector bits decode`() {
        val decoded = BoomSectorSpecial.decode(8 + 64 + 128 + 256 + 512)
        assertEquals(8, decoded.lighting)
        assertEquals(10, decoded.damagePercent)
        assertTrue(decoded.secret)
        assertTrue(decoded.friction)
        assertTrue(decoded.pusher)
        assertEquals(5, BoomSectorSpecial.decode(32).damagePercent)
        assertEquals(20, BoomSectorSpecial.decode(96).damagePercent)
        assertFalse(BoomSectorSpecial.isGeneralized(17))
        assertTrue(BoomSectorSpecial.isGeneralized(32))
    }

    private fun sim(
        wadBytes: ByteArray, profile: EngineProfile, compat: CompatLevel,
    ): Simulator {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, EngineRegistries(), 42, 4, profile,
            compatLevel = compat)
    }

    @Test
    fun `generalized floor acts only when boom gates pass, strict hash inert`() {
        val special = 0x6000 + (2 shl 3) + 0x40 + (6 shl 7) // W1 floor up 24 fast
        val wad = SyntheticMapWad.threeRoom(
            midFloor = 0, midCeil = 128, midTag = 1,
            dividerSpecial = special, dividerTag = 1,
        )
        val boom = sim(wad, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.BOOM)
        val strict = sim(wad, EngineProfile.VANILLA_STRICT, CompatLevel.BOOM)
        val vanillaCompat = sim(wad, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.VANILLA)
        repeat(70) {
            val cmd = TicCmd(forward = 50)
            boom.tick(cmd); strict.tick(cmd); vanillaCompat.tick(cmd)
        }
        assertEquals(24 shl 16, boom.sectors[1].floorRaw, "boom floor raised")
        assertEquals(0, strict.sectors[1].floorRaw, "strict inert")
        assertEquals(0, vanillaCompat.sectors[1].floorRaw, "vanilla compat inert")
        assertEquals(strict.stateHash(), vanillaCompat.stateHash(),
            "strict hash equals vanilla-compat hash")
        assertNotEquals(boom.stateHash(), strict.stateHash())
        assertTrue(boom.boomStatePresent)
        assertFalse(strict.boomStatePresent)
    }

    @Test
    fun `generalized sector secret and damage gated`() {
        val wad = SyntheticMapWad.room(sectorSpecial = 8 + 64 + 128)
        val boom = sim(wad, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.BOOM)
        val strict = sim(wad, EngineProfile.VANILLA_STRICT, CompatLevel.BOOM)
        assertEquals(1, boom.totalSecrets)
        assertEquals(0, strict.totalSecrets)
        assertEquals(10, boom.playerSectorDamagePercent)
        assertEquals(0, strict.playerSectorDamagePercent)
        boom.tick(TicCmd())
        assertEquals(1, boom.secretCount)
    }

    private fun dehRegistries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(ThingDefinition(
            ThingId(3001), "Imp", hitPoints = 60, speed = 8, radius = 20,
            roles = setOf(CombatRole.SKIRMISHER), monster = true,
            height = 56, painChance = 200, reactionTics = 8,
        ))
        r.weapons.register(WeaponDefinition(
            WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1,
        ))
        r.weapons.register(WeaponDefinition(
            WeaponId("bfg9000"), "BFG", 7, AmmoType.CELLS, 40,
        ))
        return r
    }

    @Test
    fun `dehacked fixture changes monster HP and weapon, strict inert`() {
        val patchText = """
            Patch File for DeHackEd v3.0
            Doom version = 21
            Patch format = 6

            Thing 12 (Imp)
            Hit points = 600
            Speed = 12
            Pain chance = 100

            Weapon 1 (Pistol)
            Ammo type = 1

            Ammo 0 (Bullets)
            Max ammo = 400
            Per ammo = 20

            Frame 10
            Sprite number = 5
            Duration = 4

            Pointer 10
            Codep Frame = 20

            Sound 3
            Priority = 99

            Sprite 2
            Offset = 12345

            Misc 0
            Initial Health = 150
            BFG Cells/Shot = 25

            [STRINGS]
            GOTSHOTGUN = You got the boomstick!
            [PARS]
            par 1 1 45
            par 7 90
            [CODEPTR]
            Frame 11 = A_FirePistol
            [SPRITES]
            3 = TROO
            [SOUNDS]
            4 = DSPISTOL
            [MUSIC]
            1 = D_E1M1
        """.trimIndent()
        val parsed = DehackedParser.parse(patchText)
        assertTrue(parsed is DehResult.Ok, "$parsed")
        val patch = (parsed as DehResult.Ok).patch

        val strictRegs = dehRegistries()
        val strictReport = patch.applyTo(
            strictRegs, EngineProfile.VANILLA_STRICT, CompatLevel.BOOM)
        assertFalse(strictReport.applied)
        assertEquals(60, strictRegs.things[ThingId(3001)]!!.hitPoints)
        assertEquals(AmmoType.BULLETS, strictRegs.weapons[WeaponId("pistol")]!!.ammoType)

        val regs = dehRegistries()
        val report = patch.applyTo(regs, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.BOOM)
        assertTrue(report.applied)
        assertEquals(1, report.thingsChanged)
        assertEquals(600, regs.things[ThingId(3001)]!!.hitPoints)
        assertEquals(12, regs.things[ThingId(3001)]!!.speed)
        assertEquals(100, regs.things[ThingId(3001)]!!.painChance)
        assertEquals(AmmoType.SHELLS, regs.weapons[WeaponId("pistol")]!!.ammoType)
        assertEquals(25, regs.weapons[WeaponId("bfg9000")]!!.ammoPerShot)
        assertEquals(400, regs.dehacked.ammoMax[0])
        assertEquals(45, regs.dehacked.pars["E1M1"])
        assertEquals(90, regs.dehacked.pars["MAP07"])
        assertEquals("You got the boomstick!", regs.dehacked.strings["GOTSHOTGUN"])
        assertEquals("A_FirePistol", regs.dehacked.codePointers[11])
        assertEquals("frame:20", regs.dehacked.codePointers[10])
        assertEquals(4, regs.dehacked.frames[10]?.get("Duration"))
        assertEquals("TROO", regs.dehacked.sprites[3])
        assertEquals(150, regs.dehacked.misc["Initial Health"])
    }

    @Test
    fun `dehacked text block and fuzz never crash`() {
        val textPatch = "Text 5 4\nHELLOBOOM\n"
        val parsed = DehackedParser.parse(textPatch)
        assertTrue(parsed is DehResult.Ok, "$parsed")
        assertEquals("BOOM", (parsed as DehResult.Ok).patch.textReplacements["HELLO"])
        val rng = DeterministicRng(1234)
        repeat(500) {
            val bytes = ByteArray(rng.nextInt(512)) { rng.nextByte().toByte() }
            DehackedParser.parse(bytes) // typed result, never throws
            MusInfo.parse(bytes)
        }
        // Malformed known field is a typed error.
        val bad = DehackedParser.parse("Thing 12\nHit points 600\n")
        assertTrue(bad is DehResult.Err, "$bad")
    }

    @Test
    fun `musinfo parse and changer delay`() {
        val parsed = MusInfo.parse("""
            # comment
            E1M1
            1 D_ALTONE
            2 D_ALTTWO
            MAP01
            1 D_RUNALT
        """.trimIndent())
        assertTrue(parsed is MusInfoResult.Ok, "$parsed")
        val info = (parsed as MusInfoResult.Ok).info
        assertEquals("D_ALTONE", info.lumpFor("E1M1", 1))
        assertEquals("D_RUNALT", info.lumpFor("map01", 1))
        assertNull(info.lumpFor("E1M1", 9))

        val changer = MusicChanger(info, "E1M1", "D_E1M1", mapOf(3 to 1, 4 to 0))
        assertNull(changer.onTic(0, 0))
        assertNull(changer.onTic(10, 3)) // entered changer sector
        assertNull(changer.onTic(39, 3)) // 29 tics: still waiting
        assertEquals("D_ALTONE", changer.onTic(40, 3)) // 30-tic delay
        assertNull(changer.onTic(50, 4))
        assertEquals("D_E1M1", changer.onTic(80, 4)) // back to default

        assertTrue(MusInfo.parse("1 D_X\n") is MusInfoResult.Err)
        assertTrue(MusInfo.parse("E1M1\n99 D_X\n") is MusInfoResult.Err)
    }
}
