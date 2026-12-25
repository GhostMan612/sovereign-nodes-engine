package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Op3MergedHostTest {
    @Test
    fun `definitions route first origins and entry positions`() {
        assertEquals(
            "E9M4",
            MergedOperationHost.definitionForFirstOrigin("E2M5")?.mapName)
        assertEquals(
            "E9M5",
            MergedOperationHost.definitionForFirstOrigin("E3M1")?.mapName)
        // Boss/secret singletons match no merged definition.
        assertNull(MergedOperationHost.definitionForFirstOrigin("E2M8"))
        assertNull(MergedOperationHost.definitionForFirstOrigin("E2M9"))
        assertNull(MergedOperationHost.definitionForMap("E2M8"))
        assertNull(MergedOperationHost.definitionForMap("E2M9"))
        assertEquals(
            "E9M4",
            MergedOperationHost.definitionForReturnOrigin("E2M6")?.mapName)
        assertNull(MergedOperationHost.definitionForReturnOrigin("E2M8"))
        assertEquals(1, MergedOperationHost.op3a.entryChapterIndex)
        assertEquals(4, MergedOperationHost.op3a.entryMapIndex)
        assertEquals(2, MergedOperationHost.op3b.entryChapterIndex)
        assertEquals(0, MergedOperationHost.op3b.entryMapIndex)
        assertEquals("OPSEAM4", MergedOperationHost.op3a.infoLump)
        assertEquals("OPSEAM5", MergedOperationHost.op3b.infoLump)
        assertEquals("E2M5", MergedOperationHost.op3a.secretExitOrigin)
        assertEquals(1166, MergedOperationHost.op3a.secretExitLine)
        assertEquals("E2M7", MergedOperationHost.op3a.normalExitOrigin)
        assertEquals(3847, MergedOperationHost.op3a.normalExitLine)
        assertEquals("E3M2", MergedOperationHost.op3b.normalExitOrigin)
        assertEquals(
            listOf(641, 642, 643, 644),
            MergedOperationHost.op3b.normalExitLines)
        assertNull(MergedOperationHost.op3b.secretExitOrigin)
        // Op4: E9M6 = E3M3..E3M7, secret E3M6 -> E3M9,
        // return into E3M7; boss/secret stay singletons.
        assertEquals(
            "E9M6",
            MergedOperationHost.definitionForFirstOrigin("E3M3")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E3M8"))
        assertNull(MergedOperationHost.definitionForFirstOrigin("E3M9"))
        assertNull(MergedOperationHost.definitionForMap("E3M8"))
        assertNull(MergedOperationHost.definitionForMap("E3M9"))
        assertEquals(
            "E9M6",
            MergedOperationHost.definitionForReturnOrigin("E3M7")?.mapName)
        assertNull(MergedOperationHost.definitionForReturnOrigin("E3M8"))
        assertEquals(2, MergedOperationHost.op4.entryChapterIndex)
        assertEquals(2, MergedOperationHost.op4.entryMapIndex)
        assertEquals("OPSEAM6", MergedOperationHost.op4.infoLump)
        assertEquals("E3M6", MergedOperationHost.op4.secretExitOrigin)
        assertEquals(4279, MergedOperationHost.op4.secretExitLine)
        assertEquals("E3M7", MergedOperationHost.op4.normalExitOrigin)
        assertEquals(5301, MergedOperationHost.op4.normalExitLine)
        assertEquals(5424, MergedOperationHost.op4.totalLines)
    }

    @Test
    fun `sector ranges map origins, joins belong to no origin`() {
        val a = MergedOperationHost.op3a
        assertEquals("E2M5", a.originForSector(0))
        assertEquals("E2M5", a.originForSector(240))
        assertEquals("E2M6", a.originForSector(241))
        assertEquals("E2M6", a.originForSector(421))
        assertEquals("E2M7", a.originForSector(422))
        assertEquals("E2M7", a.originForSector(744))
        assertNull(a.originForSector(745)) // join hot chamber
        assertNull(a.originForSector(771))
        val b = MergedOperationHost.op3b
        assertEquals("E3M1", b.originForSector(38))
        assertEquals("E3M2", b.originForSector(39))
        assertEquals("E3M2", b.originForSector(106))
        assertNull(b.originForSector(107)) // join door sector
        assertNull(b.originForSector(-1))
        val c = MergedOperationHost.op4
        assertEquals("E3M3", c.originForSector(0))
        assertEquals("E3M3", c.originForSector(191))
        assertEquals("E3M4", c.originForSector(192))
        assertEquals("E3M4", c.originForSector(377))
        assertEquals("E3M5", c.originForSector(378))
        assertEquals("E3M5", c.originForSector(645))
        assertEquals("E3M6", c.originForSector(646))
        assertEquals("E3M6", c.originForSector(770))
        assertEquals("E3M7", c.originForSector(771))
        assertEquals("E3M7", c.originForSector(936))
        assertNull(c.originForSector(937)) // first join sector
        assertNull(c.originForSector(958)) // last join sector
    }

    @Test
    fun `secret advances from E2M5, normal from E2M7 and E3M2`() {
        val atE2M5 = CampaignPosition(chapterIndex = 1, mapIndex = 4)
        val secretPos = MergedOperationHost.exitAdvancePosition(
            atE2M5, MergedOperationHost.op3a.origins, secretExit = true)!!
        assertEquals("E2M5", secretPos.mapLumpName())
        val secretNext = CampaignAdvance.advance(secretPos, secretExit = true)
        assertEquals(
            "E2M9",
            (secretNext as AdvanceResult.NextMap).position.mapLumpName())
        // Normal exit from entry position and from the E2M6
        // secret-return position both advance from E2M7.
        for (at in listOf(
            atE2M5, CampaignPosition(chapterIndex = 1, mapIndex = 5))) {
            val exitA = MergedOperationHost.exitAdvancePosition(
                at, MergedOperationHost.op3a.origins, secretExit = false)!!
            assertEquals("E2M7", exitA.mapLumpName())
            assertEquals(
                "E2M8",
                (CampaignAdvance.advance(exitA, secretExit = false)
                    as AdvanceResult.NextMap).position.mapLumpName())
        }
        // E2M9 return boundary lands on E2M6.
        val atE2M9 = (secretNext as AdvanceResult.NextMap).position
        val back = CampaignAdvance.advance(atE2M9, secretExit = false)
        assertEquals(
            "E2M6",
            (back as AdvanceResult.NextMap).position.mapLumpName())
        // E9M5 walk-over pad: E3M2 -> E3M3; no secret registered.
        val atE3M1 = CampaignPosition(chapterIndex = 2, mapIndex = 0)
        val exitB = MergedOperationHost.exitAdvancePosition(
            atE3M1, MergedOperationHost.op3b.origins, secretExit = false)!!
        assertEquals("E3M2", exitB.mapLumpName())
        assertEquals(
            "E3M3",
            (CampaignAdvance.advance(exitB, secretExit = false)
                as AdvanceResult.NextMap).position.mapLumpName())
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE3M1, MergedOperationHost.op3b.origins, secretExit = true))
        // Wrong position/cluster fails closed.
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE3M1, MergedOperationHost.op3a.origins, secretExit = false))
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE2M5, listOf("E2M5"), secretExit = true))
        // E9M5's exit lands on E3M3, which now enters E9M6.
        assertEquals(
            "E9M6",
            MergedOperationHost.definitionForFirstOrigin("E3M3")?.mapName)
        // Op4: secret advances from E3M6, normal from E3M7.
        val atE3M3 = CampaignPosition(chapterIndex = 2, mapIndex = 2)
        val secretPos4 = MergedOperationHost.exitAdvancePosition(
            atE3M3, MergedOperationHost.op4.origins, secretExit = true)!!
        assertEquals("E3M6", secretPos4.mapLumpName())
        val secretNext4 =
            CampaignAdvance.advance(secretPos4, secretExit = true)
        assertEquals(
            "E3M9",
            (secretNext4 as AdvanceResult.NextMap).position.mapLumpName())
        // Normal exit from entry position and from the E3M7
        // secret-return position both advance from E3M7.
        for (at in listOf(
            atE3M3, CampaignPosition(chapterIndex = 2, mapIndex = 6))) {
            val exit4 = MergedOperationHost.exitAdvancePosition(
                at, MergedOperationHost.op4.origins, secretExit = false)!!
            assertEquals("E3M7", exit4.mapLumpName())
            assertEquals(
                "E3M8",
                (CampaignAdvance.advance(exit4, secretExit = false)
                    as AdvanceResult.NextMap).position.mapLumpName())
        }
        // E3M9 return boundary lands on E3M7 (re-enters E9M6).
        val atE3M9 = (secretNext4 as AdvanceResult.NextMap).position
        val back4 = CampaignAdvance.advance(atE3M9, secretExit = false)
        assertEquals(
            "E3M7",
            (back4 as AdvanceResult.NextMap).position.mapLumpName())
        // Wrong position/cluster fails closed.
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE3M1, MergedOperationHost.op4.origins, secretExit = false))
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE3M3, listOf("E3M3"), secretExit = true))
        // The stitch guard still refuses E3M3..E3M7 grafts
        // (unassigned in the stitch plan), but the registered
        // merged lump binds at entry and at the E3M7 return.
        assertFalse(
            SeamCaller.isConsecutiveCluster(
                atE3M3, MergedOperationHost.op4.origins))
        assertTrue(
            GameStateMachine(position = atE3M3).beginCluster(
                MergedOperationHost.op4.origins, "E9M6"))
        assertTrue(
            GameStateMachine(
                position = CampaignPosition(
                    chapterIndex = 2, mapIndex = 6))
                .beginCluster(
                    MergedOperationHost.op4.origins, "E9M6"))
        assertFalse(
            GameStateMachine(
                position = CampaignPosition(
                    chapterIndex = 2, mapIndex = 3))
                .beginCluster(
                    MergedOperationHost.op4.origins, "E9M6"))
    }

    @Test
    fun `snapshot vault take-once, return seeding no re-clear`() {
        val vault = Op1MergedHost.SnapshotVault<String>()
        assertFalse(vault.hasSnapshot)
        vault.store("e9m4-at-secret-exit")
        assertTrue(vault.hasSnapshot)
        assertEquals("e9m4-at-secret-exit", vault.take())
        assertNull(vault.take()) // second take fail-closed
        // Return into E2M6 already entered via hallway: no key-clear.
        val tracker = MergedOperationHost.Tracker(MergedOperationHost.op3a)
        tracker.markEntered("E2M5", "E2M6")
        val e2m6Sector =
            MergedOperationHost.op3a.sectorRanges[1].second.first
        assertFalse(tracker.onSector(e2m6Sector)!!.keyClear)
        assertEquals(listOf("E2M5", "E2M6"), tracker.enteredOrigins())
        // Return before hallway crossed: E2M6 first entry clears.
        val fresh = MergedOperationHost.Tracker(MergedOperationHost.op3a)
        fresh.markEntered("E2M5")
        assertTrue(fresh.onSector(e2m6Sector)!!.keyClear)
        // Op4 return into E3M7: entered through the last join
        // already = no re-clear; secret route first = clears.
        val e3m7Sector =
            MergedOperationHost.op4.sectorRanges[4].second.first
        val walked = MergedOperationHost.Tracker(MergedOperationHost.op4)
        walked.markEntered("E3M3", "E3M4", "E3M5", "E3M6", "E3M7")
        assertFalse(walked.onSector(e3m7Sector)!!.keyClear)
        val detoured = MergedOperationHost.Tracker(MergedOperationHost.op4)
        detoured.markEntered("E3M3", "E3M4", "E3M5", "E3M6")
        assertTrue(detoured.onSector(e3m7Sector)!!.keyClear)
        assertEquals(
            listOf("E3M3", "E3M4", "E3M5", "E3M6", "E3M7"),
            detoured.enteredOrigins())
    }

    private fun opseam4(
        secretLine: Int = 1166,
        crossings: String = """[
         {"name":"E2M5-E2M9","from":{"map":"E2M5","line":1166},
          "to":{"map":"E2M9","land":[64,-320,90]}},
         {"name":"E2M9-E2M6","from":{"map":"E2M9","line":144},
          "to":{"map":"E2M6","land":[592,400,90]}}]""",
    ): ByteArray = """
        {"format":2,"map":"E9M4","maps":[
         {"map":"E2M5","lines":[0,1353],"sectors":[0,241],
          "start":[240,-2368,0]},
         {"map":"E2M6","lines":[1353,2447],"sectors":[241,422],
          "start":[592,400,90]},
         {"map":"E2M7","lines":[2447,4211],"sectors":[422,745],
          "start":[2384,1168,0]}],
         "joins":[
         {"name":"E2M5-E2M6","sectors":[745,767],
          "opened":[{"line":1169,"pieces":[]},
                    {"line":1371,"pieces":[]}],
          "cuts":[{"line":1802,"pieces":[4292]},
                  {"line":1544,"pieces":[4293]},
                  {"line":1414,"pieces":[4294]},
                  {"line":1410,"pieces":[4295]}]},
         {"name":"E2M6-E2M7","sectors":[767,772],
          "opened":[{"line":1869,"pieces":[4322,4323]},
                    {"line":3774,"pieces":[]}]}],
         "exits":[
         {"map":"E2M5","merged_line":$secretLine,"kind":"secret"},
         {"map":"E2M7","merged_line":3847,"kind":"normal"}],
         "crossings":$crossings}
    """.trimIndent().toByteArray()

    private fun opseam5(
        exits: String = """[
         {"map":"E3M2","merged_line":641,"kind":"normal"},
         {"map":"E3M2","merged_line":642,"kind":"normal"},
         {"map":"E3M2","merged_line":643,"kind":"normal"},
         {"map":"E3M2","merged_line":644,"kind":"normal"}]""",
    ): ByteArray = """
        {"format":2,"map":"E9M5","maps":[
         {"map":"E3M1","lines":[0,208],"sectors":[0,39],
          "start":[288,-1568,90]},
         {"map":"E3M2","lines":[208,702],"sectors":[39,107],
          "start":[-800,2496,90]}],
         "joins":[{"name":"E3M1-E3M2","sectors":[107,108],
          "opened":[{"line":140,"pieces":[704,705]},
                    {"line":256,"pieces":[]}]}],
         "exits":$exits,
         "crossings":[]}
    """.trimIndent().toByteArray()

    private fun opseam6(
        crossings: String = """[
         {"name":"E3M6-E3M9",
          "from":{"map":"E3M6","line":662,"merged_line":4279},
          "to":{"map":"E3M9","land":[416,-1568,90]}},
         {"name":"E3M9-E3M7","from":{"map":"E3M9","line":289},
          "to":{"map":"E3M7","land":[-9104,6128,180]}}]""",
    ): ByteArray = """
        {"format":2,"map":"E9M6","maps":[
         {"map":"E3M3","lines":[0,1102],"sectors":[0,192],
          "start":[-160,-1248,90]},
         {"map":"E3M4","lines":[1102,2201],"sectors":[192,378],
          "start":[368,1840,90]},
         {"map":"E3M5","lines":[2201,3617],"sectors":[378,646],
          "start":[-1904,2016,180]},
         {"map":"E3M6","lines":[3617,4336],"sectors":[646,771],
          "start":[-5584,4032,135]},
         {"map":"E3M7","lines":[4336,5318],"sectors":[771,937],
          "start":[-9104,6128,180]}],
         "joins":[
         {"name":"E3M3-E3M4","sectors":[937,938],
          "opened":[{"line":1062,"pieces":[]},
                    {"line":1115,"pieces":[]}]},
         {"name":"E3M4-E3M5","sectors":[938,942],
          "opened":[{"line":2131,"pieces":[5343]},
                    {"line":2201,"pieces":[]}]},
         {"name":"E3M5-E3M6","sectors":[942,954],
          "opened":[{"line":3463,"pieces":[]},
                    {"line":4311,"pieces":[]}]},
         {"name":"E3M6-E3M7","sectors":[954,959],
          "opened":[{"line":4292,"pieces":[]},
                    {"line":5168,"pieces":[]}]}],
         "exits":[
         {"map":"E3M6","line":662,"merged_line":4279,"kind":"secret"},
         {"map":"E3M7","line":965,"merged_line":5301,"kind":"normal"}],
         "crossings":$crossings}
    """.trimIndent().toByteArray()

    @Test
    fun `OPSEAM4 and OPSEAM5 format 2 register the lumps`() {
        val a = MergedOperationHost.parseFacts(
            opseam4(), MergedOperationHost.op3a)!!
        assertEquals("E9M4", a.mapName)
        assertEquals(
            listOf("E2M5-E2M6", "E2M6-E2M7"), a.joins.map { it.name })
        // Cut-wall pieces draw with their parent wall's origin.
        for (piece in listOf(4292, 4293, 4294, 4295, 4322, 4323)) {
            assertEquals("E2M6", a.pieceOrigins[piece])
        }
        val b = MergedOperationHost.parseFacts(
            opseam5(), MergedOperationHost.op3b)!!
        assertEquals("E9M5", b.mapName)
        assertEquals(listOf("E3M1-E3M2"), b.joins.map { it.name })
        assertEquals("E3M1", b.pieceOrigins[704])
        assertEquals("E3M1", b.pieceOrigins[705])
        // Op4: secret crossing carries merged_line 4279 (the
        // secret exit is not in the first origin); the opened
        // wall piece 5343 draws with E3M4 on the automap.
        val c = MergedOperationHost.parseFacts(
            opseam6(), MergedOperationHost.op4)!!
        assertEquals("E9M6", c.mapName)
        assertEquals(
            listOf(
                "E3M3-E3M4", "E3M4-E3M5",
                "E3M5-E3M6", "E3M6-E3M7"),
            c.joins.map { it.name })
        assertEquals("E3M4", c.pieceOrigins[5343])
        assertEquals("E3M6", c.originForLine(4279))
        assertEquals("E3M7", c.originForLine(5301))
    }

    @Test
    fun `facts disagreement fails closed`() {
        // Wrong secret line / missing or altered crossing.
        assertNull(
            MergedOperationHost.parseFacts(
                opseam4(secretLine = 1167), MergedOperationHost.op3a))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam4(crossings = "[]"), MergedOperationHost.op3a))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam4(
                    crossings = """[
                     {"name":"E2M5-E2M9","from":{"map":"E2M5","line":1166},
                      "to":{"map":"E2M9","land":[64,-320,90]}},
                     {"name":"E2M9-E2M6","from":{"map":"E2M9","line":144},
                      "to":{"map":"E2M6","land":[592,400,0]}}]"""),
                MergedOperationHost.op3a))
        // Walk-over pad must list all four sides, exactly.
        assertNull(
            MergedOperationHost.parseFacts(
                opseam5(
                    exits = """[
                     {"map":"E3M2","merged_line":641,"kind":"normal"},
                     {"map":"E3M2","merged_line":642,"kind":"normal"},
                     {"map":"E3M2","merged_line":643,"kind":"normal"}]"""),
                MergedOperationHost.op3b))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam5(
                    exits = """[
                     {"map":"E3M2","merged_line":641,"kind":"normal"},
                     {"map":"E3M2","merged_line":642,"kind":"normal"},
                     {"map":"E3M2","merged_line":643,"kind":"normal"},
                     {"map":"E3M2","merged_line":645,"kind":"normal"}]"""),
                MergedOperationHost.op3b))
        // Secret exit appearing in E9M5 = not the registered build.
        assertNull(
            MergedOperationHost.parseFacts(
                opseam5(
                    exits = """[
                     {"map":"E3M2","merged_line":641,"kind":"secret"},
                     {"map":"E3M2","merged_line":642,"kind":"normal"},
                     {"map":"E3M2","merged_line":643,"kind":"normal"},
                     {"map":"E3M2","merged_line":644,"kind":"normal"}]"""),
                MergedOperationHost.op3b))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam4(), MergedOperationHost.op3b))
        assertNull(
            MergedOperationHost.parseFacts(
                "not json".toByteArray(), MergedOperationHost.op3a))
        // Op4: crossing compared by merged_line, not the
        // origin-local line -- 662 alone does not register,
        // nor a malformed merged_line, nor a wrong return.
        assertNull(
            MergedOperationHost.parseFacts(
                opseam6(
                    crossings = """[
                     {"name":"E3M6-E3M9",
                      "from":{"map":"E3M6","line":662},
                      "to":{"map":"E3M9","land":[416,-1568,90]}},
                     {"name":"E3M9-E3M7",
                      "from":{"map":"E3M9","line":289},
                      "to":{"map":"E3M7","land":[-9104,6128,180]}}]"""),
                MergedOperationHost.op4))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam6(
                    crossings = """[
                     {"name":"E3M6-E3M9",
                      "from":{"map":"E3M6","line":4279,
                              "merged_line":"4279"},
                      "to":{"map":"E3M9","land":[416,-1568,90]}},
                     {"name":"E3M9-E3M7",
                      "from":{"map":"E3M9","line":289},
                      "to":{"map":"E3M7","land":[-9104,6128,180]}}]"""),
                MergedOperationHost.op4))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam6(
                    crossings = """[
                     {"name":"E3M6-E3M9",
                      "from":{"map":"E3M6","line":662,
                              "merged_line":4279},
                      "to":{"map":"E3M9","land":[416,-1568,90]}},
                     {"name":"E3M9-E3M7",
                      "from":{"map":"E3M9","line":289},
                      "to":{"map":"E3M7","land":[-9104,6128,90]}}]"""),
                MergedOperationHost.op4))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam6(crossings = "[]"), MergedOperationHost.op4))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam6(), MergedOperationHost.op3b))
    }

    @Test
    fun `malformed opened cuts and piece lines fail closed`() {
        // R62 review: present-but-non-array opened/cuts is
        // malformed, not absent.
        fun variant(from: String, to: String): ByteArray {
            val text = String(opseam4())
            assertTrue(text.contains(from), from)
            return text.replace(from, to).toByteArray()
        }
        assertNull(MergedOperationHost.parseFacts(
            variant(
                "\"opened\":[{\"line\":1169,\"pieces\":[]},",
                "\"opened\":\"x\",\"unused\":[{\"line\":1169,\"pieces\":[]},"),
            MergedOperationHost.op3a))
        assertNull(MergedOperationHost.parseFacts(
            variant(
                "\"cuts\":[{\"line\":1802,\"pieces\":[4292]},",
                "\"cuts\":7,\"unused\":[{\"line\":1802,\"pieces\":[4292]},"),
            MergedOperationHost.op3a))
        // Piece at/past the registered build's total line count.
        assertNull(MergedOperationHost.parseFacts(
            variant("\"pieces\":[4292]", "\"pieces\":[4324]"),
            MergedOperationHost.op3a))
        assertNull(MergedOperationHost.parseFacts(
            variant("\"pieces\":[4292]", "\"pieces\":[99999]"),
            MergedOperationHost.op3a))
        // Piece colliding with a named join (trip) line.
        assertNull(MergedOperationHost.parseFacts(
            variant(
                "\"opened\":[{\"line\":1169",
                "\"trips\":[{\"line\":4292}],\"opened\":[{\"line\":1169"),
            MergedOperationHost.op3a))
        // Same piece claimed twice.
        assertNull(MergedOperationHost.parseFacts(
            variant("\"pieces\":[4293]", "\"pieces\":[4292]"),
            MergedOperationHost.op3a))
        // The unmodified facts still register.
        assertTrue(MergedOperationHost.parseFacts(
            opseam4(), MergedOperationHost.op3a) != null)
        // Op4 piece at the registered total line count.
        val text6 = String(opseam6())
        assertTrue(text6.contains("\"pieces\":[5343]"))
        assertNull(MergedOperationHost.parseFacts(
            text6.replace(
                "\"pieces\":[5343]", "\"pieces\":[5424]")
                .toByteArray(),
            MergedOperationHost.op4))
        assertTrue(MergedOperationHost.parseFacts(
            opseam6(), MergedOperationHost.op4) != null)
    }

    @Test
    fun `no-secret lump has no return position before entry`() {
        // R62 review: entryMapIndex - 1 must not pass as a
        // secret-return position in a lump with no secret exit.
        assertNull(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 0, mapIndex = 4),
            MergedOperationHost.op2a.origins, secretExit = false))
        assertNull(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 2, mapIndex = -1),
            MergedOperationHost.op3b.origins, secretExit = false))
        assertNull(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 1, mapIndex = -1),
            MergedOperationHost.op2b.origins, secretExit = false))
        // Entry positions still advance.
        assertTrue(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 0, mapIndex = 5),
            MergedOperationHost.op2a.origins, secretExit = false) != null)
    }
}
