package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CombatRole
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.WeaponId
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Generic boss-death advance gate (Op15 host prep): MAP30 has
 * no exit line, so the Boss Brain's death is the normal exit --
 * singleton, in a registered merged lump (facts exits: []),
 * and in a bare lump whose facts never registered. The
 * definition fixture is the Op15a shape (MAP27..MAP30 at
 * (6,26), sector bounds from the prep) with synthetic starts;
 * no boss-death definition is registered in the host yet.
 */
class BossDeathGateTest {

    private val bossLump = MergedOperationHost.Definition(
        mapName = "E8M9",
        infoLump = "OPSEAM18",
        origins = listOf("MAP27", "MAP28", "MAP29", "MAP30"),
        sectorRanges = listOf(
            "MAP27" to 0..186,
            "MAP28" to 187..302,
            "MAP29" to 303..507,
            "MAP30" to 508..529,
        ),
        starts = listOf(
            Triple(0, 0, 90),
            Triple(64, 0, 90),
            Triple(128, 0, 90),
            Triple(192, 0, 90),
        ),
        entryChapterIndex = 6,
        entryMapIndex = 26,
        normalExitOrigin = "MAP30",
        normalExitLines = emptyList(),
        totalLines = 2936,
        bossDeathOrigin = "MAP30",
    )

    private fun facts(
        exits: String = "[]",
        crossings: String = "[]",
        mapName: String = "E8M9",
        tagBases: List<Int?> = listOf(null, null, null, null),
    ): ByteArray {
        fun tag(i: Int) = tagBases[i]?.let { ""","tag_base":$it""" } ?: ""
        return """
        {"format":2,"map":"$mapName","maps":[
         {"map":"MAP27"${tag(0)},"lines":[0,946],"sectors":[0,187],"start":[0,0,90]},
         {"map":"MAP28"${tag(1)},"lines":[946,1691],"sectors":[187,303],"start":[64,0,90]},
         {"map":"MAP29"${tag(2)},"lines":[1691,2843],"sectors":[303,508],"start":[128,0,90]},
         {"map":"MAP30"${tag(3)},"lines":[2843,2900],"sectors":[508,530],"start":[192,0,90]}],
         "joins":[
         {"name":"MAP27-MAP28","sectors":[530,531]},
         {"name":"MAP28-MAP29","sectors":[531,532]},
         {"name":"MAP29-MAP30","sectors":[532,533]}],
         "exits":$exits,
         "crossings":$crossings}
        """.trimIndent().toByteArray()
    }

    @Test
    fun `boss-death facts register with empty exits and synthesized region`() {
        val spec = MergedOperationHost.parseFacts(facts(), bossLump)!!
        assertEquals("E8M9", spec.mapName)
        // No tag_base anywhere: the MAP30 region is synthesized
        // from the definition marker, never left to softlock.
        assertEquals(
            listOf(Simulator.BossRegion("MAP30", 508..529, 0)),
            spec.bossRegions)
        assertNull(bossLump.normalExitLine)
        assertEquals(
            Simulator.BossDeathGate("MAP30", 88, 508..529),
            bossLump.bossDeathGate())
        // tag_base the facts do carry wins over synthesis.
        val tagged = MergedOperationHost.parseFacts(
            facts(tagBases = listOf(0, 1000, 2000, 3000)), bossLump)!!
        assertEquals(
            listOf(
                Simulator.BossRegion("MAP27", 0..186, 0),
                Simulator.BossRegion("MAP28", 187..302, 1000),
                Simulator.BossRegion("MAP29", 303..507, 2000),
                Simulator.BossRegion("MAP30", 508..529, 3000),
            ),
            tagged.bossRegions)
        // Partial tag_base (boss origin omitted) still synthesizes.
        val partial = MergedOperationHost.parseFacts(
            facts(tagBases = listOf(0, null, null, null)), bossLump)!!
        assertEquals(
            listOf(
                Simulator.BossRegion("MAP27", 0..186, 0),
                Simulator.BossRegion("MAP30", 508..529, 0),
            ),
            partial.bossRegions)
        // Ordinary lumps keep their live exit line.
        assertEquals(2162, MergedOperationHost.op2a.normalExitLine)
        assertNull(MergedOperationHost.op2a.bossDeathGate())
    }

    @Test
    fun `boss-death shape fails closed both ways`() {
        // A live normal exit in a boss-death lump (surviving pad
        // = brain-skip) is not the registered build.
        assertNull(MergedOperationHost.parseFacts(
            facts(exits =
                """[{"map":"MAP30","merged_line":2850,"kind":"normal"}]"""),
            bossLump))
        // A secret exit entry where none is registered, ditto.
        assertNull(MergedOperationHost.parseFacts(
            facts(exits =
                """[{"map":"MAP30","merged_line":2850,"kind":"secret"}]"""),
            bossLump))
        // Any crossing in a no-secret boss lump.
        assertNull(MergedOperationHost.parseFacts(
            facts(crossings = """[{"to":{"map":"MAP31"}}]"""), bossLump))
        // Wrong lump's facts.
        assertNull(MergedOperationHost.parseFacts(
            facts(mapName = "E7M1"), bossLump))
        // Empty normal exits without the marker.
        assertNull(MergedOperationHost.parseFacts(
            facts(), bossLump.copy(bossDeathOrigin = null)))
        // Marker plus live exit lines, facts agreeing with them.
        val withLine = bossLump.copy(normalExitLines = listOf(2850))
        assertNull(withLine.bossDeathGate())
        assertNull(MergedOperationHost.parseFacts(
            facts(exits =
                """[{"map":"MAP30","merged_line":2850,"kind":"normal"}]"""),
            withLine))
        // Marker naming a non-exit origin, an unknown origin, or
        // no thing type: no gate, no registration.
        for (bad in listOf(
            bossLump.copy(bossDeathOrigin = "MAP29"),
            bossLump.copy(
                bossDeathOrigin = "MAP31", normalExitOrigin = "MAP31"),
            bossLump.copy(bossDeathThingType = 0),
        )) {
            assertNull(bad.bossDeathGate())
            assertNull(MergedOperationHost.parseFacts(facts(), bad))
        }
    }

    @Test
    fun `boss-death advance rebases to the finale and crosses chapter`() {
        val atEntry = CampaignPosition(chapterIndex = 6, mapIndex = 26)
        assertTrue(MergedOperationHost.isConsecutive(bossLump, atEntry))
        val exit = MergedOperationHost.exitAdvancePosition(
            atEntry, bossLump, secretExit = false)!!
        assertEquals(6, exit.chapterIndex)
        assertEquals(29, exit.mapIndex)
        assertEquals("MAP30", exit.mapLumpName())
        val next = CampaignAdvance.advance(exit, secretExit = false)
            as AdvanceResult.NextMap
        assertTrue(next.chapterBoundary)
        assertEquals(7, next.position.chapterIndex)
        assertEquals(0, next.position.mapIndex)
        // No secret leg in this lump: secret advance refused.
        assertNull(MergedOperationHost.exitAdvancePosition(
            atEntry, bossLump, secretExit = true))
        // Wrong entry position fails closed, no guessed rebase.
        assertNull(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 6, mapIndex = 27),
            bossLump, secretExit = false))
        assertNull(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 7, mapIndex = 26),
            bossLump, secretExit = false))
    }

    @Test
    fun `single-secret and nested legs are unchanged`() {
        // Registered single-secret lump: secret rebase + return
        // position behave exactly as before the gate.
        val atE2M5 = CampaignPosition(chapterIndex = 1, mapIndex = 4)
        val secret = MergedOperationHost.exitAdvancePosition(
            atE2M5, MergedOperationHost.op3a.origins, secretExit = true)!!
        assertEquals("E2M5", secret.mapLumpName())
        assertEquals(
            secret,
            MergedOperationHost.exitAdvancePosition(
                atE2M5, MergedOperationHost.op3a, secretExit = true))
        val toSecret = CampaignAdvance.advance(secret, secretExit = true)
            as AdvanceResult.NextMap
        assertEquals("E2M9", toSecret.position.mapLumpName())
        // Nested Doom II legs: MAP15 -> MAP31 -> MAP32 -> MAP16.
        fun advance(chapter: Int, map: Int, secretExit: Boolean) =
            (CampaignAdvance.advance(
                CampaignPosition(chapterIndex = chapter, mapIndex = map),
                secretExit) as AdvanceResult.NextMap).position
        assertEquals(30, advance(6, 14, true).mapIndex)
        assertEquals(31, advance(6, 30, true).mapIndex)
        assertEquals(15, advance(6, 31, false).mapIndex)
        assertEquals(15, advance(6, 30, false).mapIndex)
        // A boss-death lump may still carry one secret: facts
        // exits carry the secret set only, crossings the pair,
        // and both rebases resolve.
        val secretBoss = bossLump.copy(
            secretExitOrigin = "MAP28",
            secretExitLine = 1000,
            // copy() does not recompute the derived default.
            secretExitLines = listOf(1000),
            secretMap = "MAP31",
            secretLanding = Triple(64, -320, 90),
            returnOrigin = "MAP29",
            returnFromLine = 144,
            returnLanding = Triple(128, 0, 90),
        )
        val spec = MergedOperationHost.parseFacts(
            facts(
                exits =
                    """[{"map":"MAP28","merged_line":1000,"kind":"secret"}]""",
                crossings = """[
                 {"name":"MAP28-MAP31","from":{"map":"MAP28","line":1000},
                  "to":{"map":"MAP31","land":[64,-320,90]}},
                 {"name":"MAP31-MAP29","from":{"map":"MAP31","line":144},
                  "to":{"map":"MAP29","land":[128,0,90]}}]""",
            ),
            secretBoss)!!
        assertEquals("E8M9", spec.mapName)
        val atEntry = CampaignPosition(chapterIndex = 6, mapIndex = 26)
        assertEquals(
            "MAP28",
            MergedOperationHost.exitAdvancePosition(
                atEntry, secretBoss, secretExit = true)!!.mapLumpName())
        assertEquals(
            "MAP30",
            MergedOperationHost.exitAdvancePosition(
                atEntry, secretBoss, secretExit = false)!!.mapLumpName())
    }

    // ---- Simulator gate ----

    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        fun monster(id: Int, name: String, attack: AttackKind) =
            r.things.register(
                ThingDefinition(
                    ThingId(id), name, 250, 0, 16,
                    setOf(CombatRole.BOSS),
                    monster = true, attackKind = attack, solid = true,
                ))
        monster(88, "Boss Brain", AttackKind.ICON_SPAWN)
        monster(89, "Shooter stand-in", AttackKind.NONE)
        monster(87, "Target stand-in", AttackKind.NONE)
        monster(72, "Keen stand-in", AttackKind.NONE)
        monster(3004, "Zombieman", AttackKind.HITSCAN)
        r.weapons.register(
            WeaponDefinition(
                WeaponId("fist"), "Fist", 1, damageMax = 20,
                refireTics = 16, meleeRange = 64))
        r.weapons.register(
            WeaponDefinition(
                WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS,
                1, 1, 15, 0, 14))
        return r
    }

    private fun sim(
        mapName: String,
        things: List<IntArray>,
        gate: Simulator.BossDeathGate? = null,
        regions: List<Simulator.BossRegion> = emptyList(),
        profile: EngineProfile = EngineProfile.VANILLA_STRICT,
        skill: Int = 4,
    ): Simulator {
        val wad = (WadParser.parse(
            SyntheticMapWad.threeRoom(
                midCeil = 128, dividerSpecial = 0,
                extraThings = things)) as WadResult.Ok).wad
        val loaded = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val map = MapData(
            mapName, loaded.things, loaded.linedefs, loaded.sidedefs,
            loaded.vertexes, loaded.segs, loaded.subsectors,
            loaded.nodes, loaded.sectors, loaded.rejectSize,
            loaded.blockmap, loaded.reject)
        return Simulator(
            map, registries(), seed = 42, skill = skill,
            profile = profile, bossRegions = regions,
            bossDeathGate = gate)
    }

    private fun kill(sim: Simulator, type: Int) {
        val thing = sim.things.first { it.type == type && it.alive }
        sim.damageThing(thing, 9999, -2)
        assertFalse(thing.alive, "type $type survived")
    }

    private fun completions(sim: Simulator): Int =
        sim.events.count { it is Simulator.Event.LevelComplete }

    private val iconSet = listOf(
        intArrayOf(256, 0, 180, 88, 7), // brain
        intArrayOf(224, 64, 180, 89, 7), // shooter
        intArrayOf(224, -64, 180, 87, 7), // target
        intArrayOf(160, 64, 180, 3004, 7), // spawned-monster stand-in
    )

    @Test
    fun `singleton MAP30 completes on brain death only, every profile`() {
        for (profile in EngineProfile.entries) {
            val s = sim("MAP30", iconSet, profile = profile)
            // Kill-all-but-the-brain never fires it.
            kill(s, 89); kill(s, 87); kill(s, 3004)
            assertFalse(s.levelComplete, "$profile fired early")
            assertEquals(0, completions(s))
            kill(s, 88)
            assertTrue(s.levelComplete, "$profile did not complete")
            assertFalse(s.secretExit)
            assertEquals(1, completions(s))
            // Exactly once: ticks and a repeat kill attempt (the
            // corpse cannot die again) emit nothing more.
            repeat(35) { s.tick(TicCmd.EMPTY) }
            assertEquals(1, completions(s))
        }
        // The brain is a MAP30 property, not a type-88 property.
        val elsewhere = sim("E1M1", iconSet)
        kill(elsewhere, 88)
        assertFalse(elsewhere.levelComplete)
    }

    @Test
    fun `merged lump gate keys on origin scope, regions or marker`() {
        // Host gate from the definition (bare lump: no facts, no
        // regions) -- scope is the boss origin's sector range.
        val bare = sim(
            "E8M9", iconSet,
            gate = Simulator.BossDeathGate("MAP30", 88, 0..999))
        kill(bare, 89)
        assertFalse(bare.levelComplete)
        kill(bare, 88)
        assertTrue(bare.levelComplete)
        assertEquals(1, completions(bare))
        // Brain spawning outside the gate scope never fires.
        val outside = sim(
            "E8M9", iconSet,
            gate = Simulator.BossDeathGate("MAP30", 88, 999..1000))
        kill(outside, 88)
        assertFalse(outside.levelComplete)
        // No host gate, but facts regions name the MAP30 origin.
        val regioned = sim(
            "E8M9", iconSet,
            regions = listOf(
                Simulator.BossRegion("MAP29", 999..1000, 2000),
                Simulator.BossRegion("MAP30", 0..998, 3000),
            ))
        kill(regioned, 88)
        assertTrue(regioned.levelComplete)
        // Regions present but the brain's home is another origin:
        // fail closed (the softlock shape parseFacts synthesis
        // and the definition marker exist to prevent).
        val wrongHome = sim(
            "E8M9", iconSet,
            regions = listOf(
                Simulator.BossRegion("MAP29", 0..998, 2000),
                Simulator.BossRegion("MAP30", 999..1000, 3000),
            ))
        kill(wrongHome, 88)
        assertFalse(wrongHome.levelComplete)
        // Generic thing type: a Keen-shaped gate ignores 88.
        val keen = sim(
            "E9M9",
            listOf(
                intArrayOf(256, 0, 180, 88, 7),
                intArrayOf(224, 64, 180, 72, 7),
            ),
            gate = Simulator.BossDeathGate("E9M9", 72, 0..999))
        kill(keen, 88)
        assertFalse(keen.levelComplete)
        kill(keen, 72)
        assertTrue(keen.levelComplete)
    }

    @Test
    fun `last brain, nightmare respawn, and player death ordering`() {
        // Two brains in scope: the last death completes, once.
        val two = sim(
            "MAP30",
            listOf(
                intArrayOf(256, 0, 180, 88, 7),
                intArrayOf(224, 64, 180, 88, 7),
            ))
        kill(two, 88)
        assertFalse(two.levelComplete)
        kill(two, 88)
        assertTrue(two.levelComplete)
        assertEquals(1, completions(two))
        // Nightmare: completion is immediate, so the brain never
        // respawns past the advance.
        val nightmare = sim("MAP30", iconSet, skill = 5)
        kill(nightmare, 88)
        assertTrue(nightmare.levelComplete)
        repeat(35 * 15) { nightmare.tick(TicCmd.EMPTY) }
        assertFalse(
            nightmare.things.first { it.type == 88 }.alive,
            "brain respawned past completion")
        assertEquals(1, completions(nightmare))
        // Player death alone completes nothing; after respawn the
        // brain's death still completes exactly once.
        val died = sim("MAP30", iconSet)
        died.damagePlayer(9999, -1)
        assertTrue(died.playerDead)
        assertFalse(died.levelComplete)
        var guard = 0
        while (died.playerDead && guard++ < 35 * 5) {
            died.tick(TicCmd.EMPTY)
        }
        assertFalse(died.playerDead, "player never respawned")
        kill(died, 88)
        assertTrue(died.levelComplete)
        assertEquals(1, completions(died))
    }

    @Test
    fun `shell advance from boss-death completion is exactly once`() {
        // Merged lump bound as a cluster at the MAP27 entry: the
        // completion advances MAP30 -> NRFTL first map, and a
        // repeated completion event is AlreadyAdvanced.
        val shell = GameStateMachine(
            position = CampaignPosition(chapterIndex = 6, mapIndex = 26))
        assertTrue(shell.beginCluster(
            listOf("MAP27", "MAP28", "MAP29", "MAP30"), "E8M9"))
        val s = sim(
            "E8M9", iconSet,
            gate = Simulator.BossDeathGate("MAP30", 88, 0..999))
        kill(s, 88)
        val result = shell.onLevelComplete(s)
            as AdvanceResult.NextMap
        assertTrue(result.chapterBoundary)
        assertEquals(7, shell.position.chapterIndex)
        assertEquals(0, shell.position.mapIndex)
        assertEquals(
            AdvanceResult.AlreadyAdvanced, shell.onLevelComplete(s))
        assertEquals(7, shell.position.chapterIndex)
        assertEquals(0, shell.position.mapIndex)
        // Singleton MAP30 through the shell: same boundary.
        val single = GameStateMachine(
            position = CampaignPosition(chapterIndex = 6, mapIndex = 29))
        val s30 = sim("MAP30", iconSet)
        kill(s30, 88)
        val singleResult = single.onLevelComplete(s30)
            as AdvanceResult.NextMap
        assertTrue(singleResult.chapterBoundary)
        assertEquals(7, single.position.chapterIndex)
        assertEquals(0, single.position.mapIndex)
    }
}
