package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Op1MergedHostTest {
    @Test
    fun `sector ranges map origins, halls belong to no origin`() {
        assertEquals("E1M1", Op1MergedHost.originForSector(0))
        assertEquals("E1M1", Op1MergedHost.originForSector(87))
        assertEquals("E1M2", Op1MergedHost.originForSector(88))
        assertEquals("E1M2", Op1MergedHost.originForSector(287))
        assertEquals("E1M3", Op1MergedHost.originForSector(288))
        assertEquals("E1M3", Op1MergedHost.originForSector(464))
        assertEquals("E1M4", Op1MergedHost.originForSector(465))
        assertEquals("E1M4", Op1MergedHost.originForSector(603))
        assertEquals("E1M5", Op1MergedHost.originForSector(604))
        assertEquals("E1M5", Op1MergedHost.originForSector(746))
        assertNull(Op1MergedHost.originForSector(747)) // hall/airlock
        assertNull(Op1MergedHost.originForSector(828))
        assertNull(Op1MergedHost.originForSector(-1))
    }

    @Test
    fun `secret exit advances from E1M3 to E1M9, normal from E1M5 to E1M6`() {
        val atE1M1 = CampaignPosition(chapterIndex = 0, mapIndex = 0)
        val secretFrom = Op1MergedHost.exitAdvancePosition(
            atE1M1, Op1MergedHost.origins, secretExit = true)!!
        assertEquals("E1M3", secretFrom.mapLumpName())
        val secret = CampaignAdvance.advance(secretFrom, secretExit = true)
        assertTrue(secret is AdvanceResult.NextMap)
        assertEquals("E1M9", (secret as AdvanceResult.NextMap).position.mapLumpName())

        val normalFrom = Op1MergedHost.exitAdvancePosition(
            atE1M1, Op1MergedHost.origins, secretExit = false)!!
        assertEquals("E1M5", normalFrom.mapLumpName())
        val normal = CampaignAdvance.advance(normalFrom, secretExit = false)
        assertEquals(
            "E1M6",
            (normal as AdvanceResult.NextMap).position.mapLumpName(),
        )

        // After secret return position names E1M4; normal exit still E1M6.
        val atE1M4 = CampaignPosition(chapterIndex = 0, mapIndex = 3)
        val returnNormalFrom = Op1MergedHost.exitAdvancePosition(
            atE1M4, Op1MergedHost.origins, secretExit = false)!!
        assertEquals("E1M5", returnNormalFrom.mapLumpName())

        // E1M9 normal exit returns to E1M4 (leg table).
        val inSecret = CampaignPosition(chapterIndex = 0, mapIndex = 8)
        val back = CampaignAdvance.advance(inSecret, secretExit = false)
        assertEquals(
            "E1M4",
            (back as AdvanceResult.NextMap).position.mapLumpName(),
        )

        // Fail-closed: not the merged cluster / wrong chapter.
        assertNull(Op1MergedHost.exitAdvancePosition(
            atE1M1, listOf("E1M1", "E1M2", "E1M3"), secretExit = true))
        assertNull(Op1MergedHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 1, mapIndex = 0),
            Op1MergedHost.origins, secretExit = true))
    }

    @Test
    fun `return landing is E1M4 start facing 0, secret landing E1M9 start`() {
        assertEquals(2256, Op1MergedHost.RETURN_LANDING_X)
        assertEquals(4512, Op1MergedHost.RETURN_LANDING_Y)
        assertEquals(0, Op1MergedHost.RETURN_LANDING_ANGLE)
        // Return landing is exactly the E1M4 merged start.
        assertEquals(
            Triple(2256, 4512, 0), Op1MergedHost.startFor("E1M4"))
        assertEquals(96, Op1MergedHost.SECRET_LANDING_X)
        assertEquals(-272, Op1MergedHost.SECRET_LANDING_Y)
        assertEquals(0, Op1MergedHost.SECRET_LANDING_ANGLE)
    }

    @Test
    fun `merged starts and live exit lines match new placements`() {
        assertEquals(Triple(2784, -2144, 270), Op1MergedHost.startFor("E1M1"))
        assertEquals(Triple(-32, -240, 90), Op1MergedHost.startFor("E1M2"))
        assertEquals(Triple(-128, 2992, 90), Op1MergedHost.startFor("E1M3"))
        assertEquals(Triple(2256, 4512, 0), Op1MergedHost.startFor("E1M4"))
        assertEquals(Triple(6032, 3744, 0), Op1MergedHost.startFor("E1M5"))
        assertNull(Op1MergedHost.startFor("E1M9"))
        assertEquals(2304, Op1MergedHost.SECRET_EXIT_LINE)
        assertEquals(3784, Op1MergedHost.NORMAL_EXIT_LINE)
    }

    @Test
    fun `key-clear fires once per origin first entry, halls keep origin`() {
        val tracker = Op1MergedHost.Tracker()
        val e1 = tracker.onSector(10)!!
        assertTrue(e1.firstEntry && e1.keyClear && e1.checkpoint)
        assertNull(tracker.onSector(20)) // same origin
        assertNull(tracker.onSector(750)) // hall: still E1M1
        assertEquals("E1M1", tracker.currentOrigin)
        val e2 = tracker.onSector(100)!!
        assertEquals("E1M2", e2.origin)
        assertTrue(e2.keyClear)
        // Backtrack: no second key-clear.
        val back = tracker.onSector(10)!!
        assertFalse(back.firstEntry)
        assertFalse(back.keyClear)
        // Secret-return shape: E1M1..E1M3 marked, E1M4 first entry clears.
        val returned = Op1MergedHost.Tracker()
        returned.markEntered("E1M1", "E1M2", "E1M3")
        val e4 = returned.onSector(500)!!
        assertTrue(e4.firstEntry && e4.keyClear)
        assertNull(returned.onSector(810)) // hall after E1M4
        assertEquals("E1M4", returned.currentOrigin)
    }

    @Test
    fun `snapshot vault restores exactly once`() {
        val vault = Op1MergedHost.SnapshotVault<String>()
        assertFalse(vault.hasSnapshot)
        assertNull(vault.take())
        vault.store("merged-state")
        assertTrue(vault.hasSnapshot)
        assertEquals("merged-state", vault.take())
        assertNull(vault.take()) // no stale second restore
    }

    /** OPSEAMS format-2 lump as the operation builder writes it
     *  (ranges/starts/exits only; extra fields ignored). */
    private fun opseams(
        format: Int = 2,
        e1m3Sectors: String = "[288,465]",
        secretLine: Int = 2304,
        returnLand: String = "[2256,4512,0]",
    ): ByteArray = """
        {"format":$format,"map":"E9M1","maps":[
         {"map":"E1M1","lines":[0,486],"sectors":[0,88],"start":[2784,-2144,270]},
         {"map":"E1M2","lines":[486,1519],"sectors":[88,288],"start":[-32,-240,90]},
         {"map":"E1M3","lines":[1519,2545],"sectors":$e1m3Sectors,"start":[-128,2992,90]},
         {"map":"E1M4","lines":[2545,3375],"sectors":[465,604],"start":[2256,4512,0]},
         {"map":"E1M5","lines":[3375,4200],"sectors":[604,747],"start":[6032,3744,0]}],
         "joins":[
         {"name":"E1M1-E1M2","sectors":[747,769]},
         {"name":"E1M2-E1M3","sectors":[769,784]},
         {"name":"E1M3-E1M4","sectors":[784,789]},
         {"name":"E1M4-E1M5","sectors":[789,790]}],
         "exits":[
         {"map":"E1M3","merged_line":$secretLine,"kind":"secret"},
         {"map":"E1M5","merged_line":3784,"kind":"normal"}],
         "crossings":[
         {"to":{"map":"E1M9","land":[96,-272,0]}},
         {"to":{"map":"E1M4","land":$returnLand}}]}
    """.trimIndent().toByteArray()

    @Test
    fun `OPSEAMS format 2 registers the merged lump`() {
        val spec = Op1MergedHost.parseOpseams(opseams())!!
        assertEquals("E9M1", spec.mapName)
        assertEquals("E1M1", spec.originForLine(0))
        assertEquals("E1M3", spec.originForLine(2304)) // secret exit
        assertEquals("E1M5", spec.originForLine(3784)) // normal exit
        assertNull(spec.originForLine(4200)) // join geometry
        assertEquals(4200, spec.firstJoinLine)
        assertEquals(
            listOf("E1M1-E1M2", "E1M2-E1M3", "E1M3-E1M4", "E1M4-E1M5"),
            spec.joins.map { it.name })
        assertEquals(747..768, spec.joins[0].sectors)
        assertEquals(789..789, spec.joins[3].sectors)
    }

    @Test
    fun `OPSEAMS disagreement fails closed`() {
        assertNull(Op1MergedHost.parseOpseams(opseams(format = 1)))
        assertNull(Op1MergedHost.parseOpseams(
            opseams(e1m3Sectors = "[288,466]")))
        assertNull(Op1MergedHost.parseOpseams(opseams(secretLine = 2305)))
        assertNull(Op1MergedHost.parseOpseams(
            opseams(returnLand = "[2256,4512,180]")))
        assertNull(Op1MergedHost.parseOpseams("not json".toByteArray()))
        assertNull(Op1MergedHost.parseOpseams(ByteArray(0)))
    }

    @Test
    fun `automap binding hides unentered origins and unapproached joins`() {
        val spec = Op1MergedHost.parseOpseams(opseams())!!
        // Minimal merged-shaped map: one line per origin range
        // plus one join line bordering join sector 747.
        val lineAt = listOf(0, 486, 1519, 2545, 3375, 4200)
        val sectorAt = listOf(0, 88, 288, 465, 604, 747)
        val lines = MutableList(4201) { Linedef(0, 1, 1, 0, 0, 0, -1) }
        val sides = sectorAt.map {
            Sidedef(0, 0, "-", "-", "WALL", it)
        }
        lineAt.forEachIndexed { i, index ->
            lines[index] = Linedef(0, 1, 1, 0, 0, i, -1)
        }
        val sectors = List(790) { i ->
            Sector(0, 128, "FLOOR", "CEIL", 192,
                if (i == 10) 9 else 0, 0)
        }
        val map = MapData(
            "E9M1", emptyList(), lines, sides,
            listOf(Vertex(0, 0), Vertex(64, 0)),
            emptyList(), emptyList(), emptyList(), sectors, 0, null)
        val binding = Op1MergedHost.automapBinding(map, spec)
        assertEquals("E1M1:S10", binding.secretSectors[10])
        assertFalse(binding.decision(0).draw) // E1M1 unentered
        assertFalse(binding.decision(4200).draw) // join unapproached
        binding.state.enterOrigin("E1M1")
        binding.state.seenLines += 0
        assertTrue(binding.decision(0).draw)
        assertFalse(binding.decision(486).draw) // E1M2 still hidden
        binding.state.seamsApproached += "SEAM:E1M1-E1M2"
        assertTrue(binding.decision(4200).draw)
        // Seeded reveal (secret return): E1M1..E1M3 entered.
        val returned = Op1MergedHost.automapBinding(
            map, spec, listOf("E1M1", "E1M2", "E1M3"))
        assertTrue(returned.state.entered("E1M3"))
        assertFalse(returned.state.entered("E1M4"))
    }
}
