package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.game.GamePhase
import dev.sovereign.nodesengine.game.GameStateMachine
import dev.sovereign.nodesengine.game.UmapInfoCampaign
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * M9 ID24 parser/data fixtures (synthetic JSON/UMAPINFO only).
 * Schemas follow the CC0 ID24 spec articles; no commercial data.
 */
class Id24Test {
    private fun <T> ok(result: Id24Result<T>): T =
        (result as Id24Result.Ok).value

    private fun json(type: String, data: String): ByteArray =
        """{"type":"$type","version":"1.0.0","metadata":{},"data":$data}"""
            .toByteArray(Charsets.UTF_8)

    @Test fun gameConfParseMergeAndCompat() {
        val conf = ok(GameConf.parse(json("gameconf", """
            {"title":"Test","iwad":"DOOM2.WAD","pwads":["A.WAD"],
             "playertranslations":["t1","t2","t3","t4"],
             "executable":"mbf21","mode":"commercial","options":"opt1"}
        """)))
        assertEquals(CompatLevel.MBF21, conf.compatLevel)
        val next = ok(GameConf.parse(json("gameconf", """
            {"pwads":["B.WAD"],"executable":"id24","mode":"retail",
             "options":"opt2"}
        """)))
        val merged = conf.mergedWith(next)
        assertEquals(listOf("A.WAD", "B.WAD"), merged.pwads) // additive
        assertEquals("id24", merged.executable) // max wins
        assertEquals("commercial", merged.mode) // max wins
        assertEquals("opt1\nopt2", merged.options) // additive
        assertEquals("Test", merged.title) // null does not alter
        assertEquals(CompatLevel.ID24, merged.compatLevel)
        // Schema errors are typed, never crashes.
        assertTrue(GameConf.parse(json("gameconf",
            """{"iwad":"path/DOOM2.WAD"}""")) is Id24Result.Err)
        assertTrue(GameConf.parse(json("gameconf",
            """{"executable":"zdoom"}""")) is Id24Result.Err)
        assertTrue(GameConf.parse(json("gameconf",
            """{"mode":"shareware"}""")) is Id24Result.Err)
        assertTrue(GameConf.parse(json("gameconf",
            """{"playertranslations":["only"]}""")) is Id24Result.Err)
        assertTrue(GameConf.parse(json("wrongtype", "{}")) is Id24Result.Err)
    }

    @Test fun demoLoopParseAndAttractCycle() {
        val loop = ok(DemoLoop.parse(json("demoloop", """
            {"entries":[
              {"primarylump":"TITLEPIC","secondarylump":"D_INTRO",
               "duration":2,"type":0,"outrowipe":1},
              {"primarylump":"DEMO1","type":1,"outrowipe":0}]}
        """)))
        assertEquals(2, loop.entries.size)
        assertFalse(loop.entries[0].isDemo)
        assertTrue(loop.entries[1].isDemo)
        assertTrue(DemoLoop.parse(json("demoloop",
            """{"entries":[]}""")) is Id24Result.Err)
        assertTrue(DemoLoop.parse(json("demoloop",
            """{"entries":[{"primarylump":"X","type":7}]}""")) is Id24Result.Err)
        // Attract cycling through the shell state machine.
        val shell = GameStateMachine()
        shell.demoLoop = loop
        repeat(35 * 15) { shell.tickTitle() }
        assertEquals(GamePhase.ATTRACT, shell.phase)
        assertEquals("TITLEPIC", shell.currentAttractEntry!!.primaryLump)
        repeat(70) { shell.tickTitle() } // 2 s art hold
        assertEquals("DEMO1", shell.currentAttractEntry!!.primaryLump)
        shell.attractDemoFinished()
        assertEquals("TITLEPIC", shell.currentAttractEntry!!.primaryLump)
    }

    @Test fun skyDefsParseValidateAndFireSky() {
        val defs = ok(SkyDefs.parse(json("skydefs", """
            {"skies":[
              {"type":0,"name":"SKY1","mid":100,"scrollx":0.5},
              {"type":1,"name":"FIRESKY",
               "fire":{"palette":[176,177,178,179],"updatetime":0.05}},
              {"type":2,"name":"SKY2",
               "foregroundtex":{"name":"FG1","mid":90}}],
             "flatmapping":[{"flat":"F_SKY1","sky":"FIRESKY"}]}
        """)))
        assertEquals(3, defs.skies.size)
        assertEquals("FIRESKY", defs.skyForFlat("F_SKY1")!!.name)
        assertEquals("FG1", defs.skyNamed("SKY2")!!.foreground!!.name)
        assertTrue(SkyDefs.parse(json("skydefs",
            """{"skies":[]}""")) is Id24Result.Err)
        assertTrue(SkyDefs.parse(json("skydefs",
            """{"skies":[{"type":0,"name":"S","fire":{"palette":[1]}}]}"""))
            is Id24Result.Err)
        assertTrue(SkyDefs.parse(json("skydefs",
            """{"skies":[{"type":1,"name":"S","fire":{"palette":[],"updatetime":1}}]}"""))
            is Id24Result.Err)
        assertTrue(SkyDefs.parse(json("skydefs",
            """{"skies":[{"type":1,"name":"S","fire":{"palette":[1],"updatetime":0}}]}"""))
            is Id24Result.Err)
        // Fire sky: primed >= 64 iterations, deterministic, palette-only.
        val a = FireSky(palette = listOf(176, 177, 178, 179), seed = 7)
        val b = FireSky(palette = listOf(176, 177, 178, 179), seed = 7)
        assertTrue(a.iterations >= 64)
        repeat(10) { a.step(); b.step() }
        for (x in 0 until 256 step 17) {
            assertEquals(a.pixel(x, 64), b.pixel(x, 64))
            assertTrue(a.pixel(x, 127) in listOf(176, 177, 178, 179))
        }
    }

    @Test fun sbarDefParseValidate() {
        val def = ok(SbarDef.parse(json("statusbar", """
            {"width":320,"height":200,"heightofbar":32,"statusbars":[
              {"type":"canvas","x":0,"y":168,"children":[
                {"type":"graphic","x":0,"y":0,"graphic":"STBAR"},
                {"type":"number","x":44,"y":3,"numbertype":4,
                 "font":{"type":0,"stem":"STTNUM"}},
                {"type":"percentage","x":90,"y":3,"numbertype":0,
                 "conditions":[{"type":18,"param":0}]},
                {"type":"face","x":143,"y":0},
                {"type":"animation","x":10,"y":10,
                 "frames":["ANIM1","ANIM2"],"duration":4}
              ]}]}
        """)))
        assertEquals(32, def.barHeight)
        val bar = def.barForScreenblocks(10)!!
        assertEquals(5, bar.children.size)
        assertEquals(SbarElementType.NUMBER, bar.children[1].type)
        assertEquals("STTNUM", bar.children[1].fontStem)
        // Empty conditions array is a spec error.
        assertTrue(SbarDef.parse(json("statusbar", """
            {"statusbars":[{"type":"canvas","conditions":[]}]}
        """)) is Id24Result.Err)
        assertTrue(SbarDef.parse(json("statusbar", """
            {"statusbars":[{"type":"bogus"}]}
        """)) is Id24Result.Err)
        assertTrue(SbarDef.parse(json("statusbar", """
            {"statusbars":[{"type":"number","numbertype":9}]}
        """)) is Id24Result.Err)
        assertTrue(SbarDef.parse(json("statusbar", """
            {"statusbars":[{"type":"canvas",
              "conditions":[{"type":19,"param":0}]}]}
        """)) is Id24Result.Err)
    }

    @Test fun umapInfoParseEpisodesBossActions() {
        val info = ok(UmapInfo.parse("""
            // comment
            MAP MAP01 {
              levelname = "Entryway Test"
              author = "Phoenix"
              label = clear
              next = MAP02
              nextsecret = MAP31
              skytexture = SKY1
              music = D_RUNNIN
              partime = 30
              episode = "M_EPI1", "Test Episode"
              bossaction = 16, 23, 666
              bossactionednum = 36870, 30, 667
              intertext = "You did it."
              enteranim = ENTER1
            }
            MAP MAP02 {
              levelname = "Second"
              next = MAP03
              endgame = true
              intertextsecret = clear
            }
        """))
        assertEquals(2, info.maps.size)
        val m1 = info.mapNamed("MAP01")!!
        assertEquals("Entryway Test", m1.displayLabel) // label clear
        assertEquals("MAP31", info.nextMap("MAP01", secret = true))
        assertEquals("MAP02", info.nextMap("MAP01", secret = false))
        assertEquals(30, m1.parTimeSeconds)
        assertEquals(2, m1.bossActions.size)
        assertEquals(16, m1.bossActions[0].dehThingNumber)
        assertEquals(36870, m1.bossActions[1].editorNumber)
        assertTrue(info.mapNamed("MAP02")!!.interTextSecretClear)
        assertEquals(1, info.episodes.size)
        val episodes = UmapInfoCampaign.episodes(info)
        assertEquals(listOf("MAP01", "MAP02"), episodes[0].maps)
        // Typed errors.
        assertTrue(UmapInfo.parse("MAP MAP01 { levelname }")
            is Id24Result.Err)
        assertTrue(UmapInfo.parse("MAP MAP01 { levelname = \"x\"")
            is Id24Result.Err)
        assertTrue(UmapInfo.parse("BOGUS MAP01 {}") is Id24Result.Err)
    }

    @Test fun id24ThingTableAndRanges() {
        assertEquals(36864, Id24Things.normalize(-28672))
        assertEquals(36871, Id24Things.normalize(-28665))
        assertEquals("Ghoul", Id24Things.entry(36864)!!.name)
        assertEquals("GHUL", Id24Things.entry(36864)!!.sprite)
        assertEquals("Tyrant Boss2", Id24Things.entry(36871)!!.name)
        assertEquals("Incinerator", Id24Things.entry(36917)!!.name)
        assertEquals(54, Id24Things.TABLE.size)
        assertEquals(EditorRange.CREATE_MODIFY, Id24Things.rangeOf(3004))
        assertEquals(EditorRange.IMPL_DEFINED, Id24Things.rangeOf(0x8000))
        assertEquals(EditorRange.ID_RESERVED, Id24Things.rangeOf(36864))
        assertEquals(EditorRange.COMMUNITY_RESERVED, Id24Things.rangeOf(0xC000))
        assertFalse(Id24Things.mayCreate(36864))
        assertTrue(Id24Things.mayCreate(9001))
    }

    @Test fun id24SpecialsRegistered() {
        val r = EngineRegistries()
        Id24Specials.registerInto(r)
        // 9 transforms + 24 music + 6 reset + 7 tint + 5 scroll = 51.
        assertEquals(51, r.linedefSpecials.size)
        assertEquals(SpecialKind.FLOOR_CEIL_TRANSFORM,
            r.linedefSpecials[2048]!!.kind)
        assertEquals(SpecialKind.MUSIC_CHANGE, r.linedefSpecials[2057]!!.kind)
        assertEquals(SpecialTrigger.WALK, r.linedefSpecials[2057]!!.trigger)
        assertFalse(r.linedefSpecials[2057]!!.repeatable)
        assertTrue(r.linedefSpecials[2058]!!.repeatable)
        assertEquals(SpecialKind.EXIT_RESET, r.linedefSpecials[2069]!!.kind)
        assertEquals(1, r.linedefSpecials[2072]!!.amount) // secret
        assertEquals(SpecialKind.SECTOR_TINT, r.linedefSpecials[2075]!!.kind)
        assertEquals(SpecialKind.SCROLL_BOTH_SIDES,
            r.linedefSpecials[2082]!!.kind)
        assertEquals(2, r.linedefSpecials[2087]!!.amount) // loop-or-reset
        assertEquals(3, r.linedefSpecials[2098]!!.amount) // once-or-reset
        assertTrue(r.linedefSpecials.all().all { it.id24 })
    }

    @Test fun id24LumpsLoadFromSyntheticWad() {
        val bytes = SyntheticWad.build(lumps = listOf(
            "GAMECONF" to json("gameconf", """{"executable":"id24"}"""),
            "UMAPINFO" to "MAP MAP01 { next = MAP02 }".toByteArray(),
            "SBARDEF" to json("statusbar",
                """{"statusbars":[{"type":"canvas"}]}"""),
            "SKYDEFS" to json("skydefs",
                """{"skies":[{"type":0,"name":"SKY1"}]}"""),
            "DEMOLOOP" to json("demoloop",
                """{"entries":[{"primarylump":"TITLEPIC","type":0,"duration":3}]}"""),
        ))
        val wad = (WadParser.parse(bytes) as WadResult.Ok).wad
        val r = EngineRegistries()
        val loaded = Id24Lumps.loadInto(wad, r)
        assertEquals(
            setOf("GAMECONF", "UMAPINFO", "SBARDEF", "SKYDEFS", "DEMOLOOP"),
            loaded.toSet(),
        )
        assertEquals(CompatLevel.ID24, r.id24.gameConf!!.compatLevel)
        assertNotNull(r.id24.umapInfo)
        assertTrue(r.id24.errors.isEmpty())
        // Broken lump records a typed error, never crashes loading.
        val badBytes = SyntheticWad.build(lumps = listOf(
            "GAMECONF" to "{not json".toByteArray(),
        ))
        val badWad = (WadParser.parse(badBytes) as WadResult.Ok).wad
        val r2 = EngineRegistries()
        assertTrue(Id24Lumps.loadInto(badWad, r2).isEmpty())
        assertNotNull(r2.id24.errors["GAMECONF"])
        assertNull(r2.id24.gameConf)
    }

    @Test fun jsonAndUmapFuzzNeverCrashes() {
        val rng = Random(20261214)
        val seeds = listOf(
            """{"type":"gameconf","data":{"executable":"id24","pwads":["A"]}}""",
            """{"type":"skydefs","data":{"skies":[{"type":1,"name":"S","fire":{"palette":[1,2],"updatetime":1}}]}}""",
            """{"type":"statusbar","data":{"statusbars":[{"type":"canvas","children":[{"type":"number","numbertype":0}]}]}}""",
            """{"type":"demoloop","data":{"entries":[{"primarylump":"X","type":0}]}}""",
        )
        var errors = 0
        repeat(500) {
            val seed = seeds[rng.nextInt(seeds.size)]
            val mutated = mutate(seed, rng).toByteArray(Charsets.UTF_8)
            // Every parser must return a typed result.
            if (GameConf.parse(mutated) is Id24Result.Err) errors++
            if (SkyDefs.parse(mutated) is Id24Result.Err) errors++
            if (SbarDef.parse(mutated) is Id24Result.Err) errors++
            if (DemoLoop.parse(mutated) is Id24Result.Err) errors++
            if (JsonParser.parse(mutated) is Id24Result.Err) errors++
        }
        assertTrue(errors > 0, "fuzz should hit typed errors")
        val umapSeed = """
            MAP MAP01 { levelname = "Test" next = MAP02
              bossaction = 16, 23, 666 episode = "M_EPI1", "Ep" }
        """
        repeat(500) {
            UmapInfo.parse(mutate(umapSeed, rng)) // must not throw
        }
        // Random bytes too.
        repeat(200) {
            val bytes = ByteArray(rng.nextInt(0, 512)) { rng.nextInt(256).toByte() }
            JsonParser.parse(bytes)
            UmapInfo.parse(bytes)
        }
    }

    private fun mutate(text: String, rng: Random): String {
        val chars = text.toCharArray()
        repeat(rng.nextInt(1, 6)) {
            if (chars.isEmpty()) return@repeat
            val i = rng.nextInt(chars.size)
            chars[i] = when (rng.nextInt(4)) {
                0 -> '{'; 1 -> '}'; 2 -> '"'; else -> rng.nextInt(32, 127).toChar()
            }
        }
        val cut = if (rng.nextInt(4) == 0 && chars.isNotEmpty()) {
            rng.nextInt(chars.size)
        } else chars.size
        return String(chars, 0, cut)
    }

    @Test fun legacyEditorAliasCanonical() {
        // Glenn Legacy build 3007-3014 -> canonical 36864-36871.
        for (i in 0..7) {
            assertEquals(36864 + i, Id24Things.canonical(3007 + i))
            assertTrue(Id24Things.isId24Thing(3007 + i))
            assertEquals(Id24Things.TABLE[i].name,
                Id24Things.entry(Id24Things.canonical(3007 + i))!!.name)
        }
        // Canonical and unrelated numbers pass through (u16-normalized).
        assertEquals(36864, Id24Things.canonical(36864))
        assertEquals(36864, Id24Things.canonical(-28672)) // signed THINGS
        assertEquals(3006, Id24Things.canonical(3006))
        assertEquals(3015, Id24Things.canonical(3015))
        assertFalse(Id24Things.isId24Thing(3015))
        assertFalse(Id24Things.isId24Thing(3006))
    }
}
