package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.sim.Simulator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Op2MergedHostTest {
    @Test
    fun `definitions route first origins and entry positions`() {
        assertEquals(
            "E9M2",
            MergedOperationHost.definitionForFirstOrigin("E1M6")?.mapName)
        assertEquals(
            "E9M3",
            MergedOperationHost.definitionForFirstOrigin("E2M1")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E1M8"))
        assertEquals(
            "E9M4",
            MergedOperationHost.definitionForFirstOrigin("E2M5")?.mapName)
        assertEquals(0, MergedOperationHost.op2a.entryChapterIndex)
        assertEquals(5, MergedOperationHost.op2a.entryMapIndex)
        assertEquals(1, MergedOperationHost.op2b.entryChapterIndex)
        assertEquals(0, MergedOperationHost.op2b.entryMapIndex)
        assertEquals("OPSEAM2", MergedOperationHost.op2a.infoLump)
        assertEquals("OPSEAM3", MergedOperationHost.op2b.infoLump)
    }

    @Test
    fun `sector ranges map origins, joins belong to no origin`() {
        val a = MergedOperationHost.op2a
        assertEquals("E1M6", a.originForSector(0))
        assertEquals("E1M6", a.originForSector(249))
        assertEquals("E1M7", a.originForSector(250))
        assertEquals("E1M7", a.originForSector(419))
        assertNull(a.originForSector(420)) // join computer room
        assertNull(a.originForSector(426))
        val b = MergedOperationHost.op2b
        assertEquals("E2M1", b.originForSector(91))
        assertEquals("E2M2", b.originForSector(92))
        assertEquals("E2M2", b.originForSector(336))
        assertEquals("E2M3", b.originForSector(337))
        assertEquals("E2M3", b.originForSector(464))
        assertEquals("E2M4", b.originForSector(465))
        assertEquals("E2M4", b.originForSector(669))
        assertNull(b.originForSector(670)) // join door sectors
        assertNull(b.originForSector(672))
        assertNull(b.originForSector(-1))
    }

    @Test
    fun `live exits advance E1M7 to E1M8 and E2M4 to E2M5`() {
        assertEquals(2162, MergedOperationHost.op2a.normalExitLine)
        assertEquals(3886, MergedOperationHost.op2b.normalExitLine)
        val atE1M6 = CampaignPosition(chapterIndex = 0, mapIndex = 5)
        val exitA = SeamCaller.clusterExitPosition(
            atE1M6, MergedOperationHost.op2a.origins)!!
        assertEquals("E1M7", exitA.mapLumpName())
        val nextA = CampaignAdvance.advance(exitA, secretExit = false)
        assertEquals(
            "E1M8",
            (nextA as AdvanceResult.NextMap).position.mapLumpName())
        val atE2M1 = CampaignPosition(chapterIndex = 1, mapIndex = 0)
        val exitB = SeamCaller.clusterExitPosition(
            atE2M1, MergedOperationHost.op2b.origins)!!
        assertEquals("E2M4", exitB.mapLumpName())
        val nextB = CampaignAdvance.advance(exitB, secretExit = false)
        assertEquals(
            "E2M5",
            (nextB as AdvanceResult.NextMap).position.mapLumpName())
        // Wrong position fails closed (no guessed rebase).
        assertNull(SeamCaller.clusterExitPosition(
            atE2M1, MergedOperationHost.op2a.origins))
    }

    @Test
    fun `key-clear fires once per origin first entry`() {
        val tracker = MergedOperationHost.Tracker(
            MergedOperationHost.op2b)
        val e1 = tracker.onSector(10)!!
        assertTrue(e1.firstEntry && e1.keyClear && e1.checkpoint)
        assertNull(tracker.onSector(670)) // join door: still E2M1
        assertEquals("E2M1", tracker.currentOrigin)
        val e2 = tracker.onSector(100)!!
        assertEquals("E2M2", e2.origin)
        assertTrue(e2.keyClear)
        val back = tracker.onSector(10)!!
        assertFalse(back.firstEntry)
        assertFalse(back.keyClear)
        // Mid-lump save seeding: entered origins do not re-clear.
        val loaded = MergedOperationHost.Tracker(
            MergedOperationHost.op2b)
        loaded.markEntered("E2M1", "E2M2", "E2M3")
        assertFalse(loaded.onSector(400)!!.keyClear)
        assertTrue(loaded.onSector(500)!!.keyClear) // E2M4 first
    }

    private fun opseam2(
        exitLine: Int = 2162,
        e1m7Sectors: String = "[250,420]",
    ): ByteArray = """
        {"format":2,"map":"E9M2","maps":[
         {"map":"E1M6","lines":[0,1352],"sectors":[0,250],"start":[32,-1376,90]},
         {"map":"E1M7","lines":[1352,2310],"sectors":$e1m7Sectors,"start":[-1888,2416,90]}],
         "joins":[{"name":"E1M6-E1M7","sectors":[420,427]}],
         "exits":[{"map":"E1M7","merged_line":$exitLine,"kind":"normal"}],
         "crossings":[]}
    """.trimIndent().toByteArray()

    private fun opseam3(
        exitLine: Int = 3886,
        crossings: String = "[]",
    ): ByteArray = """
        {"format":2,"map":"E9M3","maps":[
         {"map":"E2M1","lines":[0,415],"sectors":[0,92],"start":[0,48,90]},
         {"map":"E2M2","lines":[415,2025],"sectors":[92,337],"start":[2144,-1312,270]},
         {"map":"E2M3","lines":[2025,2978],"sectors":[337,465],"start":[1008,-5984,180]},
         {"map":"E2M4","lines":[2978,4095],"sectors":[465,670],"start":[800,-7040,270]}],
         "joins":[
         {"name":"E2M1-E2M2","sectors":[670,671]},
         {"name":"E2M2-E2M3","sectors":[671,672]},
         {"name":"E2M3-E2M4","sectors":[672,673]}],
         "exits":[{"map":"E2M4","merged_line":$exitLine,"kind":"normal"}],
         "crossings":$crossings}
    """.trimIndent().toByteArray()

    @Test
    fun `OPSEAM2 and OPSEAM3 format 2 register the lumps`() {
        val a = MergedOperationHost.parseFacts(
            opseam2(), MergedOperationHost.op2a)!!
        assertEquals("E9M2", a.mapName)
        assertEquals("E1M6", a.originForLine(627))
        assertEquals("E1M7", a.originForLine(2162)) // live exit
        assertNull(a.originForLine(2310)) // join geometry
        assertEquals(listOf("E1M6-E1M7"), a.joins.map { it.name })
        assertEquals(420..426, a.joins[0].sectors)
        val b = MergedOperationHost.parseFacts(
            opseam3(), MergedOperationHost.op2b)!!
        assertEquals("E9M3", b.mapName)
        assertEquals("E2M2", b.originForLine(1712))
        assertEquals("E2M4", b.originForLine(3886)) // live exit
        assertEquals(4095, b.firstJoinLine)
        assertEquals(
            listOf("E2M1-E2M2", "E2M2-E2M3", "E2M3-E2M4"),
            b.joins.map { it.name })
    }

    @Test
    fun `the facts tell which rooms and numbers belong to which map`() {
        fun facts(base: String) = String(opseam2())
            .replace(""""map":"E1M6",""", """"map":"E1M6","tag_base":0,""")
            .replace(""""map":"E1M7",""", """"map":"E1M7","tag_base":$base,""").toByteArray()
        assertEquals(
            listOf(Simulator.BossRegion("E1M6", 0..249, 0), Simulator.BossRegion("E1M7", 250..419, 1000)),
            MergedOperationHost.parseFacts(facts("1000"), MergedOperationHost.op2a)!!.bossRegions)
        assertNull(MergedOperationHost.parseFacts(facts("\"x\""), MergedOperationHost.op2a))
        assertEquals(emptyList<Simulator.BossRegion>(),
            MergedOperationHost.parseFacts(opseam2(), MergedOperationHost.op2a)!!.bossRegions)
    }

    @Test
    fun `facts disagreement fails closed`() {
        assertNull(MergedOperationHost.parseFacts(
            opseam2(exitLine = 2163), MergedOperationHost.op2a))
        assertNull(MergedOperationHost.parseFacts(
            opseam2(e1m7Sectors = "[250,421]"),
            MergedOperationHost.op2a))
        assertNull(MergedOperationHost.parseFacts(
            opseam3(exitLine = 3885), MergedOperationHost.op2b))
        // A crossing appearing means not the registered build.
        assertNull(MergedOperationHost.parseFacts(
            opseam3(crossings = """[{"to":{"map":"E2M9"}}]"""),
            MergedOperationHost.op2b))
        // Wrong lump for the definition.
        assertNull(MergedOperationHost.parseFacts(
            opseam2(), MergedOperationHost.op2b))
        assertNull(MergedOperationHost.parseFacts(
            "not json".toByteArray(), MergedOperationHost.op2a))
    }
}
