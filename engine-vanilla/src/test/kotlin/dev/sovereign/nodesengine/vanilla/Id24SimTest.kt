package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.DehResult
import dev.sovereign.nodesengine.core.DehackedParser
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.Id24Lumps
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.UmapInfo
import dev.sovereign.nodesengine.game.FrontDoorConfig
import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.SaveCodec
import dev.sovereign.nodesengine.game.SaveResult
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.BBox
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Node
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * M9 ID24 simulation fixtures (synthetic maps/WAD only). Geometry
 * mirrors Mbf21Test: west sector0, middle sector1, east sector2;
 * player at origin facing east.
 */
class Id24SimTest {
    private fun registries(): EngineRegistries = EngineRegistries().also {
        VanillaContent.registerInto(it)
        BoomContent.registerInto(it)
    }

    private fun map(
        name: String = "MAP01",
        dividerSpecial: Int = 0, dividerTag: Int = 0,
        dividerUpper: String = "-", dividerLower: String = "-",
        eastDividerSpecial: Int = 0, eastDividerTag: Int = 0,
        eastDividerUpper: String = "-",
        midTag: Int = 0, eastTag: Int = 0, eastFloor: Int = 0,
        extraThings: List<Thing> = emptyList(),
    ): MapData {
        val vertexes = listOf(
            Vertex(-128, 128), Vertex(128, 128), Vertex(160, 128), Vertex(384, 128),
            Vertex(384, -128), Vertex(160, -128), Vertex(128, -128), Vertex(-128, -128),
        )
        val lines = listOf(
            Linedef(1, 6, 4, dividerSpecial, dividerTag, 0, 1),
            Linedef(6, 7, 0, 0, 0, 2, -1),
            Linedef(7, 0, 0, 0, 0, 3, -1),
            Linedef(0, 1, 0, 0, 0, 4, -1),
            Linedef(2, 5, 4, eastDividerSpecial, eastDividerTag, 5, 6),
            Linedef(5, 6, 0, 0, 0, 7, -1),
            Linedef(4, 5, 0, 0, 0, 8, -1),
            Linedef(3, 4, 0, 0, 0, 9, -1),
            Linedef(2, 3, 0, 0, 0, 10, -1),
            Linedef(1, 2, 0, 0, 0, 11, -1),
        )
        val sides = listOf(
            Sidedef(0, 0, dividerUpper, dividerLower, "-", 0),
            Sidedef(0, 0, "-", "-", "-", 1),
            Sidedef(0, 0, "-", "-", "-", 0), Sidedef(0, 0, "-", "-", "-", 0),
            Sidedef(0, 0, "-", "-", "-", 0),
            Sidedef(0, 0, eastDividerUpper, "-", "-", 1),
            Sidedef(0, 0, "-", "-", "-", 2), Sidedef(0, 0, "-", "-", "-", 1),
            Sidedef(0, 0, "-", "-", "-", 2), Sidedef(0, 0, "-", "-", "-", 2),
            Sidedef(0, 0, "-", "-", "-", 2), Sidedef(0, 0, "-", "-", "-", 1),
        )
        val sectors = listOf(
            Sector(0, 128, "FLOOR1", "CEIL1", 192, 0, 0),
            Sector(0, 128, "FLOOR1", "CEIL1", 160, 0, midTag),
            Sector(eastFloor, 128, "FLOOR1", "F_SKY1", 128, 0, eastTag),
        )
        val segs = listOf(
            Seg(1, 6, 0, 0, 0, 0), Seg(6, 7, 0, 1, 0, 0),
            Seg(7, 0, 0, 2, 0, 0), Seg(0, 1, 0, 3, 0, 0),
            Seg(6, 1, 0, 0, 1, 0), Seg(2, 5, 0, 4, 0, 0),
            Seg(5, 6, 0, 5, 0, 0), Seg(1, 2, 0, 9, 0, 0),
            Seg(5, 2, 0, 4, 1, 0), Seg(4, 5, 0, 6, 0, 0),
            Seg(3, 4, 0, 7, 0, 0), Seg(2, 3, 0, 8, 0, 0),
        )
        val box = BBox(128, -128, -128, 384)
        val nodes = listOf(
            Node(128, -128, 0, 256, box, box, Node.SUBSECTOR_FLAG or 1, Node.SUBSECTOR_FLAG),
            Node(160, -128, 0, 256, box, box, Node.SUBSECTOR_FLAG or 2, 0),
        )
        return MapData(
            name,
            listOf(Thing(0, 0, 0, 1, 7)) + extraThings,
            lines, sides, vertexes, segs,
            listOf(Subsector(4, 0), Subsector(4, 4), Subsector(4, 8)),
            nodes, sectors, 0, null,
        )
    }

    private val classic = CampaignSettings(CampaignMode.CLASSIC)

    private fun sim(
        map: MapData,
        r: EngineRegistries = registries(),
        profile: EngineProfile = EngineProfile.SOVEREIGN_EXTENDED,
        compat: CompatLevel = CompatLevel.ID24,
        skill: Int = 4,
        umapInfo: dev.sovereign.nodesengine.core.UmapInfoMap? = null,
    ) = Simulator(
        map, r, 42, skill, profile, classic, 0, compat,
        umapInfo = umapInfo, defaultMusicLump = "D_DEFAULT",
        musicLumpExists = { it.startsWith("D_") },
    )

    private fun run(sim: Simulator, tics: Int, cmd: TicCmd = TicCmd.EMPTY) {
        repeat(tics) { sim.tick(cmd) }
    }

    private fun wake(sim: Simulator, type: Int): Simulator.ThingState {
        val thing = sim.things.first { it.type == type }
        thing.phase = Simulator.ThingPhase.CHASE
        thing.targetId = -2
        thing.reactionTics = 0
        thing.attackCooldown = 0
        return thing
    }

    @Test fun fourLevelInertProof() {
        // ID24-content map: Ghoul + music-change walk line + transform.
        val fixture = map(
            dividerSpecial = 2057, dividerUpper = "D_TEST",
            eastDividerSpecial = 2048, eastDividerTag = 7, eastTag = 7,
            extraThings = listOf(Thing(256, 0, 180, 36864, 7)),
        )
        fun hashAt(profile: EngineProfile, compat: CompatLevel): String {
            val s = sim(fixture, profile = profile, compat = compat)
            run(s, 140, TicCmd(forward = 50))
            return s.stateHash()
        }
        val strict = hashAt(EngineProfile.VANILLA_STRICT, CompatLevel.ID24)
        val vanilla = hashAt(EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.VANILLA)
        val boom = hashAt(EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.BOOM)
        val mbf21 = hashAt(EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.MBF21)
        val id24 = hashAt(EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.ID24)
        assertEquals(strict, vanilla)
        assertEquals(vanilla, boom)
        assertEquals(boom, mbf21)
        assertNotEquals(mbf21, id24)
    }

    @Test fun legacyRosterStatsAndArena() {
        val r = registries()
        assertEquals(50, r.things[ThingId(36864)]!!.hitPoints) // Ghoul
        assertEquals(100, r.things[ThingId(36865)]!!.hitPoints) // Banshee
        assertEquals(500, r.things[ThingId(36866)]!!.hitPoints) // Mindweaver
        assertEquals(100, r.things[ThingId(36867)]!!.hitPoints) // Shocktrooper
        assertEquals(1000, r.things[ThingId(36868)]!!.hitPoints) // Vassago
        assertEquals(1000, r.things[ThingId(36869)]!!.hitPoints) // Tyrant
        assertTrue(r.things[ThingId(36864)]!!.flying)
        assertEquals(8, r.weapons.all().first { it.id.name == "flamethrower" }.slot)
        assertEquals(9, r.weapons.all().first { it.id.name == "calamity-blade" }.slot)

        // Ghoul flies and shoots fast projectiles.
        val ghoulSim = sim(map(extraThings = listOf(Thing(256, 0, 180, 36864, 7))))
        val ghoul = wake(ghoulSim, 36864)
        assertTrue(ghoul.zRaw > 0, "ghoul spawns airborne")
        var sawProjectile = false
        repeat(200) {
            ghoulSim.tick(TicCmd.EMPTY)
            if (ghoulSim.things.any {
                    it.phase == Simulator.ThingPhase.PROJECTILE
                }) sawProjectile = true
        }
        assertTrue(sawProjectile, "ghoul should fire")

        // Shocktrooper plasma burst: 3 projectiles per volley (ID24).
        val shockSim = sim(map(extraThings = listOf(Thing(256, 0, 180, 36867, 7))))
        wake(shockSim, 36867)
        var maxProjectiles = 0
        repeat(200) {
            shockSim.tick(TicCmd.EMPTY)
            maxProjectiles = maxOf(maxProjectiles, shockSim.things.count {
                it.phase == Simulator.ThingPhase.PROJECTILE
            })
        }
        assertTrue(maxProjectiles >= 3, "burst=$maxProjectiles")

        // Banshee explodes on death and hurts a nearby player.
        val bansheeSim = sim(map(extraThings = listOf(Thing(64, 0, 180, 36865, 7))))
        val banshee = bansheeSim.things.first { it.type == 36865 }
        bansheeSim.damageThing(banshee, 500, -2)
        assertTrue(bansheeSim.health < 100, "hp=${bansheeSim.health}")
        assertEquals(1, bansheeSim.killCount)

        // Vassago fireball ignites: burn tics land on the player-side
        // target (here a second monster in the line of fire is not
        // needed; projectile carries burn payload).
        val vassSim = sim(map(extraThings = listOf(Thing(256, 0, 180, 36868, 7))))
        wake(vassSim, 36868)
        var sawBurn = false
        repeat(300) {
            vassSim.tick(TicCmd.EMPTY)
            if (vassSim.things.any { it.projBurnTics > 0 }) sawBurn = true
        }
        assertTrue(sawBurn, "vassago projectile should carry burn")

        // Tyrant rockets splash.
        val tyrantSim = sim(map(extraThings = listOf(Thing(256, 0, 180, 36869, 7))))
        wake(tyrantSim, 36869)
        var sawSplash = false
        repeat(300) {
            tyrantSim.tick(TicCmd.EMPTY)
            if (tyrantSim.things.any { it.projSplashRadius == 128 }) sawSplash = true
        }
        assertTrue(sawSplash, "tyrant rocket should splash")
    }

    @Test fun musicResetTintTransformScrollSpecials() {
        // Music-change W1 loop (2057) on the divider, upper = lump.
        val musicSim = sim(map(dividerSpecial = 2057, dividerUpper = "D_TEST"))
        run(musicSim, 70, TicCmd(forward = 50))
        assertEquals("D_TEST", musicSim.currentMusicLump)
        assertTrue(musicSim.currentMusicLoop)
        assertTrue(musicSim.events.any {
            it is Simulator.Event.MusicChange && it.lump == "D_TEST"
        })
        // Missing lump: loop-if-defined = no change.
        val missingSim = sim(map(dividerSpecial = 2057, dividerUpper = "NOPE"))
        run(missingSim, 70, TicCmd(forward = 50))
        assertEquals("D_DEFAULT", missingSim.currentMusicLump)
        // Loop-or-reset (2087) with missing lump reverts to default.
        val resetMusicSim = sim(map(dividerSpecial = 2087, dividerUpper = "NOPE"))
        run(resetMusicSim, 70, TicCmd(forward = 50))
        assertEquals("D_DEFAULT", resetMusicSim.currentMusicLump)
        assertTrue(resetMusicSim.events.any {
            it is Simulator.Event.MusicChange && it.resetToDefault
        })

        // Reset exit W1 (2069): level completes + inventory reset flag.
        val exitSim = sim(map(dividerSpecial = 2069))
        run(exitSim, 70, TicCmd(forward = 50))
        assertTrue(exitSim.levelComplete)
        assertFalse(exitSim.secretExit)
        assertTrue(exitSim.resetInventoryOnExit)
        val shell = GameStateMachine(FrontDoorConfig())
        shell.onLevelComplete(exitSim)
        assertEquals(setOf("fist", "pistol"), shell.carryover.weapons)

        // Static tint (2075) + interactive tint W1 (2076).
        val tintSim = sim(map(
            dividerSpecial = 2076, dividerTag = 7, dividerUpper = "TINTMAP",
            eastTag = 7,
        ))
        run(tintSim, 70, TicCmd(forward = 50))
        assertEquals("TINTMAP", tintSim.sectors[2].colormapName)
        assertEquals("TINTMAP", tintSim.toMapData().sectors[2].colormapName)

        // Floor transform offset (2048): east divider vector (0,-256).
        val transformSim = sim(map(
            eastDividerSpecial = 2048, eastDividerTag = 7, eastTag = 7,
        ))
        assertEquals(0, transformSim.sectors[2].floorOffsetXRaw)
        assertEquals(-256 shl 16, transformSim.sectors[2].floorOffsetYRaw)
        // Rotate floor (2051): divider angle = 270 degrees.
        val rotateSim = sim(map(
            eastDividerSpecial = 2051, eastDividerTag = 7, eastTag = 7,
        ))
        assertEquals(270, rotateSim.sectors[2].floorRotationDeg)

        // Both-sidedef scroller right (2083): side offsets advance.
        val scrollSim = sim(map(dividerSpecial = 2083, dividerTag = 7, eastTag = 7))
        val before = scrollSim.sides[0].xOffset
        run(scrollSim, 35)
        assertTrue(scrollSim.sides[0].xOffset > before,
            "offset ${scrollSim.sides[0].xOffset} vs $before")
        assertEquals(scrollSim.sides[0].xOffset, scrollSim.sides[1].xOffset)
    }

    @Test fun bossActionAndWeapons() {
        // UMAPINFO bossactionednum: kill the Ghoul -> floor special
        // 30 (W1 floor lower?) fires on tag 7. Use special 23
        // (S1 floor lower to lowest) via a tagged line.
        val info = (UmapInfo.parse("""
            MAP MAP01 {
              next = MAP02
              bossactionednum = 36864, 23, 7
            }
        """) as dev.sovereign.nodesengine.core.Id24Result.Ok).value
        val bossSim = sim(
            map(dividerTag = 7, eastTag = 7, eastFloor = 64,
                extraThings = listOf(Thing(256, 0, 180, 36864, 7))),
            umapInfo = info.mapNamed("MAP01"),
        )
        val ghoul = bossSim.things.first { it.type == 36864 }
        bossSim.damageThing(ghoul, 500, -2)
        run(bossSim, 140)
        assertTrue(bossSim.sectors[2].floorRaw < 64 shl 16,
            "boss action should lower east floor, now ${bossSim.sectors[2].floorRaw shr 16}")

        // Flamethrower: burn stream ignites a demon in front.
        val flameSim = sim(map(extraThings = listOf(Thing(96, 0, 180, 3002, 7))))
        flameSim.applyCarryover(
            100, 0, 0, false,
            mapOf(AmmoType.FUEL to 100, AmmoType.BULLETS to 50),
            setOf("fist", "pistol", "flamethrower"), "flamethrower",
        )
        var sawBurn = false
        repeat(70) {
            flameSim.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
            val demon = flameSim.things.firstOrNull { it.type == 3002 }
            if (demon != null && demon.burnTics > 0) sawBurn = true
        }
        assertTrue(sawBurn, "flamethrower should ignite")

        // Calamity Blade: arc hits two demons + wave projectile.
        val bladeSim = sim(map(extraThings = listOf(
            Thing(64, 32, 180, 3002, 7), Thing(64, -32, 180, 3002, 7),
        )))
        bladeSim.applyCarryover(
            100, 0, 0, false, mapOf(AmmoType.BULLETS to 50),
            setOf("fist", "pistol", "calamity-blade"), "calamity-blade",
        )
        var sawWave = false
        repeat(35) {
            bladeSim.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
            if (bladeSim.things.any {
                    it.phase == Simulator.ThingPhase.PROJECTILE
                }) sawWave = true
        }
        val demons = bladeSim.things.filter { it.type == 3002 }
        assertTrue(demons.all { it.health < 150 },
            "arc should hit both: ${demons.map { it.health }}")
        assertTrue(sawWave, "calamity wave projectile should fire")
        // Slot 9 selection reaches the blade.
        val slotSim = sim(map())
        slotSim.applyCarryover(
            100, 0, 0, false, mapOf(AmmoType.BULLETS to 50),
            setOf("fist", "pistol", "calamity-blade"), "pistol",
        )
        slotSim.tick(TicCmd(buttons = TicCmd.weaponButton(9)))
        run(slotSim, 10)
        assertEquals("calamity-blade", slotSim.currentWeapon)
    }

    @Test fun id24HackedFieldsAndRanges() {
        val r = registries()
        val report = (DehackedParser.parse("""
            Thing 12 (Imp)
            Respawn behavior = 1
            Dropped item = 2007
            Pickup item type = 42
            Self damage factor = 0.5
            Thing USER_TESTMONSTER (Custom)
            ID # = 9001
            Hit points = 77
            Thing 151 (Reserved Attempt)
            ID # = 36864
            Hit points = 999
        """) as DehResult.Ok).patch.applyTo(
            r, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.ID24)
        val imp = r.things[ThingId(3001)]!!
        assertEquals(1, imp.respawnBehavior)
        assertEquals(2007, imp.dropThingEditor)
        assertEquals(42, imp.pickupItemType)
        assertEquals(50, imp.selfDamageFactorPercent)
        assertTrue(report.id24ThingsChanged >= 1)
        assertNotNull(r.things[ThingId(9001)])
        assertEquals(77, r.things[ThingId(9001)]!!.hitPoints)
        assertTrue(r.dehacked.userMnemonics.containsKey("USER_TESTMONSTER"))
        // Creation in the id-reserved range refused; Ghoul untouched.
        assertEquals(50, r.things[ThingId(36864)]!!.hitPoints)
        assertTrue(report.id24RangeViolations >= 1,
            "violations=${report.id24RangeViolations}")
        // Below ID24 the same patch is inert for ID24 fields.
        val r2 = registries()
        (DehackedParser.parse("""
            Thing 12 (Imp)
            Respawn behavior = 1
        """) as DehResult.Ok).patch.applyTo(
            r2, EngineProfile.SOVEREIGN_EXTENDED, CompatLevel.MBF21)
        assertEquals(0, r2.things[ThingId(3001)]!!.respawnBehavior)
    }

    @Test fun respawnBehaviorAndSaveV4() {
        // Nightmare respawn default; ID24HACKED never-respawn override.
        val nightmare = sim(
            map(extraThings = listOf(Thing(256, 0, 180, 3001, 7))),
            skill = 5,
        )
        val imp = nightmare.things.first { it.type == 3001 }
        nightmare.damageThing(imp, 500, -2)
        assertFalse(imp.alive)
        run(nightmare, 12 * 35 + 5)
        assertTrue(imp.alive, "nightmare imp should respawn")
        assertEquals(60, imp.health)

        // Save v4 roundtrip preserves ID24 state + hash continuation.
        val fixture = map(
            dividerSpecial = 2057, dividerUpper = "D_TEST",
            eastDividerSpecial = 2048, eastDividerTag = 7, eastTag = 7,
            extraThings = listOf(Thing(256, 0, 180, 36864, 7)),
        )
        val original = sim(fixture)
        run(original, 70, TicCmd(forward = 50))
        val shell = GameStateMachine(FrontDoorConfig())
        val save = SaveCodec.capture(original, shell)
        val bytes = SaveCodec.encode(save)
        assertEquals(15, bytes[4].toInt()) // SNSV v15 (compat fields; v14 DirectorZones)
        val decoded = (SaveCodec.decode(bytes) as SaveResult.Ok).save
        val restored = sim(fixture)
        assertEquals(null, SaveCodec.apply(decoded, restored))
        assertEquals(original.stateHash(), restored.stateHash())
        run(original, 70, TicCmd(forward = 25))
        run(restored, 70, TicCmd(forward = 25))
        assertEquals(original.stateHash(), restored.stateHash())
    }

    @Test fun syntheticId24FixtureWadEndToEnd() {
        // Full fixture WAD: ID24 lumps + MAP01 arena with Legacy
        // things stored as signed 16-bit editor numbers.
        val bytes = fixtureWad()
        val wad = (WadParser.parse(bytes) as WadResult.Ok).wad
        val r = registries()
        val loaded = Id24Lumps.loadInto(wad, r)
        assertEquals(
            setOf("GAMECONF", "UMAPINFO", "SBARDEF", "SKYDEFS", "DEMOLOOP"),
            loaded.toSet(),
        )
        assertEquals(CompatLevel.ID24, r.id24.gameConf!!.compatLevel)
        val mapData = (MapLoader.load(wad, "MAP01") as MapResult.Ok).map
        val types = mapData.things.map { it.type }.toSet()
        assertTrue(36864 in types, "ghoul type normalized: $types")
        assertTrue(36869 in types, "tyrant type normalized: $types")
        val s = Simulator(
            mapData, r, 42, 4, EngineProfile.SOVEREIGN_EXTENDED,
            classic, 0, CompatLevel.ID24,
            umapInfo = r.id24.umapInfo?.mapNamed("MAP01"),
            defaultMusicLump = "D_DEFAULT",
            musicLumpExists = { wad.has(it) },
        )
        assertTrue(s.id24Active)
        assertTrue(s.id24StatePresent)
        assertEquals("D_FIXTURE", s.currentMusicLump) // UMAPINFO music
        assertEquals(2, s.things.count { it.isMonster })
        // Ambient stagger period is 140 tics; run past one period.
        run(s, 150)
        assertTrue(s.events.any { it is Simulator.Event.AmbientSound },
            "ambient emitter should sound")
    }

    /** Minimal synthetic IWAD: ID24 lumps + one-room MAP01. */
    private fun fixtureWad(): ByteArray {
        fun le16(out: ByteArrayOutputStream, v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        }
        fun le32(out: ByteArrayOutputStream, v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
        }
        fun name8(out: ByteArrayOutputStream, name: String) {
            val b = ByteArray(8)
            name.toByteArray(Charsets.US_ASCII).copyInto(b)
            out.write(b)
        }
        fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
            val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
        }
        fun json(type: String, data: String) =
            """{"type":"$type","version":"1.0.0","metadata":{},"data":$data}"""
                .toByteArray(Charsets.UTF_8)
        val lumps = listOf(
            "GAMECONF" to json("gameconf",
                """{"title":"Fixture","executable":"id24","mode":"commercial"}"""),
            "UMAPINFO" to """
                MAP MAP01 {
                  levelname = "Fixture Arena"
                  next = MAP02
                  music = D_FIXTURE
                  skytexture = SKY1
                  episode = "M_EPI1", "Fixture Episode"
                  bossactionednum = 36869, 23, 7
                }
            """.trimIndent().toByteArray(),
            "SBARDEF" to json("statusbar", """
                {"statusbars":[{"type":"canvas","x":0,"y":168,"children":[
                  {"type":"number","x":90,"y":3,"numbertype":0,
                   "font":{"type":0,"stem":"STTNUM"}}]}]}
            """),
            "SKYDEFS" to json("skydefs", """
                {"skies":[{"type":0,"name":"SKY1"}],
                 "flatmapping":[{"flat":"F_SKY1","sky":"SKY1"}]}
            """),
            "DEMOLOOP" to json("demoloop", """
                {"entries":[{"primarylump":"TITLEPIC","type":0,"duration":3}]}
            """),
            "MAP01" to ByteArray(0),
            "THINGS" to lump {
                // x, y, angle, type (signed 16-bit), flags
                listOf(
                    intArrayOf(0, 0, 0, 1, 7),
                    intArrayOf(256, 0, 180, 36864, 7),
                    intArrayOf(256, 96, 180, 36869, 7),
                    intArrayOf(64, 64, 0, 36910, 7),
                    intArrayOf(64, -64, 0, 36914, 7),
                    intArrayOf(96, -64, 0, 36917, 7),
                ).forEach { t -> t.forEach { le16(this, it) } }
            },
            "LINEDEFS" to lump {
                // Square room, side0 interior.
                listOf(
                    intArrayOf(1, 2, 0, 0, 0, 0, 0xFFFF),
                    intArrayOf(2, 3, 0, 0, 0, 1, 0xFFFF),
                    intArrayOf(3, 0, 0, 0, 0, 2, 0xFFFF),
                    intArrayOf(0, 1, 0, 0, 0, 3, 0xFFFF),
                ).forEach { l -> l.forEach { le16(this, it) } }
            },
            "SIDEDEFS" to lump {
                repeat(4) {
                    le16(this, 0); le16(this, 0)
                    name8(this, "-"); name8(this, "-"); name8(this, "WALLTEX")
                    le16(this, 0)
                }
            },
            "VERTEXES" to lump {
                listOf(-128 to 128, 384 to 128, 384 to -128, -128 to -128)
                    .forEach { le16(this, it.first); le16(this, it.second) }
            },
            "SEGS" to lump {
                listOf(
                    intArrayOf(1, 2, 0, 0, 0, 0), intArrayOf(2, 3, 0, 1, 0, 0),
                    intArrayOf(3, 0, 0, 2, 0, 0), intArrayOf(0, 1, 0, 3, 0, 0),
                ).forEach { seg -> seg.forEach { le16(this, it) } }
            },
            "SSECTORS" to lump { le16(this, 4); le16(this, 0) },
            "NODES" to ByteArray(0),
            "SECTORS" to lump {
                le16(this, 0); le16(this, 128)
                name8(this, "FLOOR1"); name8(this, "F_SKY1")
                le16(this, 192); le16(this, 0); le16(this, 7)
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump {
                le16(this, -128); le16(this, -128); le16(this, 2); le16(this, 2)
            },
        )
        val out = ByteArrayOutputStream()
        out.write("IWAD".toByteArray(Charsets.US_ASCII))
        le32(out, lumps.size)
        le32(out, 12 + lumps.sumOf { it.second.size })
        val offsets = mutableListOf<Int>()
        var pos = 12
        for ((_, data) in lumps) { offsets += pos; out.write(data); pos += data.size }
        for ((i, pair) in lumps.withIndex()) {
            le32(out, offsets[i]); le32(out, pair.second.size)
            name8(out, pair.first)
        }
        return out.toByteArray()
    }
}
