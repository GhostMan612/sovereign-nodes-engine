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
