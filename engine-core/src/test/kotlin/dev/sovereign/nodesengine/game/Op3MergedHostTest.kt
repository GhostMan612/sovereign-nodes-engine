package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import dev.sovereign.nodesengine.wad.MapError
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadFile
import dev.sovereign.nodesengine.wad.WadKind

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
        // Op5: E9M7 = E4M1..E4M6, secret E4M2 -> E4M9,
        // return into E4M3; E4M9 stays a singleton.
        assertEquals(
            "E9M7",
            MergedOperationHost.definitionForFirstOrigin("E4M1")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E4M9"))
        assertNull(MergedOperationHost.definitionForMap("E4M7"))
        assertNull(MergedOperationHost.definitionForMap("E4M9"))
        assertEquals(
            "E9M7",
            MergedOperationHost.definitionForReturnOrigin("E4M3")?.mapName)
        assertNull(MergedOperationHost.definitionForReturnOrigin("E4M7"))
        assertEquals(3, MergedOperationHost.op5.entryChapterIndex)
        assertEquals(0, MergedOperationHost.op5.entryMapIndex)
        assertEquals("OPSEAM7", MergedOperationHost.op5.infoLump)
        assertEquals("E4M2", MergedOperationHost.op5.secretExitOrigin)
        assertEquals(1145, MergedOperationHost.op5.secretExitLine)
        assertEquals("E4M6", MergedOperationHost.op5.normalExitOrigin)
        assertEquals(5020, MergedOperationHost.op5.normalExitLine)
        assertEquals(5193, MergedOperationHost.op5.totalLines)
        // Op6: E9M8 = E4M7+E4M8, no secret; E4M8 is the one
        // boss finale co-resident in a merged lump, while
        // E1M8/E2M8/E3M8 stay singletons.
        assertEquals(
            "E9M8",
            MergedOperationHost.definitionForFirstOrigin("E4M7")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E4M8"))
        assertNull(MergedOperationHost.definitionForMap("E4M8"))
        assertEquals(
            "E9M8",
            MergedOperationHost.definitionForMap("E9M8")?.mapName)
        assertNull(MergedOperationHost.definitionForReturnOrigin("E4M8"))
        assertNull(MergedOperationHost.definitionForFirstOrigin("E1M8"))
        assertNull(MergedOperationHost.definitionForFirstOrigin("E2M8"))
        assertEquals(3, MergedOperationHost.op6.entryChapterIndex)
        assertEquals(6, MergedOperationHost.op6.entryMapIndex)
        assertEquals("OPSEAM8", MergedOperationHost.op6.infoLump)
        assertEquals("E4M8", MergedOperationHost.op6.normalExitOrigin)
        assertEquals(
            listOf(2248, 2249, 2250, 2251, 2252, 2253, 2254, 2255),
            MergedOperationHost.op6.normalExitLines)
        assertNull(MergedOperationHost.op6.secretExitOrigin)
        assertEquals(2680, MergedOperationHost.op6.totalLines)
        // Op7: E9M9 = E5M1..E5M5, no secret; E9M8's exit
        // lands on E5M1 and enters E9M9, exit on to E5M6.
        assertEquals(
            "E9M9",
            MergedOperationHost.definitionForFirstOrigin("E5M1")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E5M5"))
        assertNull(MergedOperationHost.definitionForMap("E5M5"))
        assertEquals(
            "E9M9",
            MergedOperationHost.definitionForMap("E9M9")?.mapName)
        assertNull(MergedOperationHost.definitionForReturnOrigin("E5M5"))
        assertEquals(4, MergedOperationHost.op7.entryChapterIndex)
        assertEquals(0, MergedOperationHost.op7.entryMapIndex)
        assertEquals("OPSEAM9", MergedOperationHost.op7.infoLump)
        assertEquals("E5M5", MergedOperationHost.op7.normalExitOrigin)
        assertEquals(
            listOf(12517, 12520, 12521, 12522, 12523, 12524),
            MergedOperationHost.op7.normalExitLines)
        assertNull(MergedOperationHost.op7.secretExitOrigin)
        assertEquals(12744, MergedOperationHost.op7.totalLines)
        assertEquals("E5M1", MergedOperationHost.op7.originForSector(295))
        assertEquals("E5M5", MergedOperationHost.op7.originForSector(1698))
        assertNull(MergedOperationHost.op7.originForSector(1699))
        // Op8: E8M1 = E5M6+E5M7+E5M8, secret E5M9; E9M9's
        // exit lands on E5M6 and enters E8M1, exit to E6M1.
        assertEquals(
            "E8M1",
            MergedOperationHost.definitionForFirstOrigin("E5M6")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E5M8"))
        assertEquals(
            "E8M1",
            MergedOperationHost.definitionForMap("E8M1")?.mapName)
        assertEquals(
            "E8M1",
            MergedOperationHost.definitionForReturnOrigin("E5M7")?.mapName)
        assertEquals(4, MergedOperationHost.op8.entryChapterIndex)
        assertEquals(5, MergedOperationHost.op8.entryMapIndex)
        assertEquals("OPSEAM10", MergedOperationHost.op8.infoLump)
        assertEquals("E5M8", MergedOperationHost.op8.normalExitOrigin)
        assertEquals(27, MergedOperationHost.op8.normalExitLines.size)
        assertEquals("E5M6", MergedOperationHost.op8.secretExitOrigin)
        assertEquals(4794, MergedOperationHost.op8.secretExitLine)
        assertEquals(
            (4794..4805).toList(),
            MergedOperationHost.op8.secretExitLines)
        assertEquals("E5M9", MergedOperationHost.op8.secretMap)
        assertEquals("E5M7", MergedOperationHost.op8.returnOrigin)
        assertEquals(12768, MergedOperationHost.op8.totalLines)
        assertEquals("E5M6", MergedOperationHost.op8.originForSector(537))
        assertEquals("E5M7", MergedOperationHost.op8.originForSector(538))
        assertEquals("E5M8", MergedOperationHost.op8.originForSector(1677))
        assertNull(MergedOperationHost.op8.originForSector(1678))
        // Op9: E8M2 = E6M1+E6M2+E6M3+E6M4, secret E6M9;
        // E8M1's exit lands on E6M1 and enters E8M2, exit
        // on to E6M5. Return origin E6M4 is also the
        // normal-exit origin.
        assertEquals(
            "E8M2",
            MergedOperationHost.definitionForFirstOrigin("E6M1")?.mapName)
        assertNull(MergedOperationHost.definitionForFirstOrigin("E6M4"))
        assertNull(MergedOperationHost.definitionForFirstOrigin("E6M5"))
        assertNull(MergedOperationHost.definitionForFirstOrigin("E6M9"))
        assertEquals(
            "E8M2",
            MergedOperationHost.definitionForMap("E8M2")?.mapName)
        assertNull(MergedOperationHost.definitionForMap("E6M9"))
        assertEquals(
            "E8M2",
            MergedOperationHost.definitionForReturnOrigin("E6M4")?.mapName)
        assertNull(MergedOperationHost.definitionForReturnOrigin("E6M5"))
        assertEquals(5, MergedOperationHost.op9.entryChapterIndex)
        assertEquals(0, MergedOperationHost.op9.entryMapIndex)
        assertEquals("OPSEAM11", MergedOperationHost.op9.infoLump)
        assertEquals("E6M4", MergedOperationHost.op9.normalExitOrigin)
        assertEquals(
            listOf(12141, 12142, 12143, 12144, 12145),
            MergedOperationHost.op9.normalExitLines)
        assertEquals("E6M3", MergedOperationHost.op9.secretExitOrigin)
        assertEquals(8478, MergedOperationHost.op9.secretExitLine)
        assertEquals(
            listOf(8478), MergedOperationHost.op9.secretExitLines)
        assertEquals("E6M9", MergedOperationHost.op9.secretMap)
        assertEquals(
            Triple(96, -216, 90), MergedOperationHost.op9.secretLanding)
        assertEquals("E6M4", MergedOperationHost.op9.returnOrigin)
        assertEquals(1719, MergedOperationHost.op9.returnFromLine)
        assertEquals(
            Triple(5208, -3168, 0),
            MergedOperationHost.op9.returnLanding)
        assertEquals(
            MergedOperationHost.op9.starts[3],
            MergedOperationHost.op9.returnLanding)
        assertEquals(13374, MergedOperationHost.op9.totalLines)
        assertEquals("E6M1", MergedOperationHost.op9.originForSector(401))
        assertEquals("E6M2", MergedOperationHost.op9.originForSector(402))
        assertEquals("E6M2", MergedOperationHost.op9.originForSector(625))
        assertEquals("E6M3", MergedOperationHost.op9.originForSector(626))
        assertEquals("E6M3", MergedOperationHost.op9.originForSector(845))
        assertEquals("E6M4", MergedOperationHost.op9.originForSector(846))
        assertEquals("E6M4", MergedOperationHost.op9.originForSector(1328))
        assertNull(MergedOperationHost.op9.originForSector(1329))
        // Older lumps keep their single secret line by default.
        assertEquals(
            listOf(1166), MergedOperationHost.op3a.secretExitLines)
        assertEquals(
            emptyList<Int>(), MergedOperationHost.op7.secretExitLines)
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
        val d = MergedOperationHost.op5
        assertEquals("E4M1", d.originForSector(0))
        assertEquals("E4M1", d.originForSector(80))
        assertEquals("E4M2", d.originForSector(81))
        assertEquals("E4M2", d.originForSector(202))
        assertEquals("E4M3", d.originForSector(203))
        assertEquals("E4M3", d.originForSector(358))
        assertEquals("E4M4", d.originForSector(359))
        assertEquals("E4M4", d.originForSector(481))
        assertEquals("E4M5", d.originForSector(482))
        assertEquals("E4M5", d.originForSector(651))
        assertEquals("E4M6", d.originForSector(652))
        assertEquals("E4M6", d.originForSector(875))
        assertNull(d.originForSector(876)) // first join sector
        assertNull(d.originForSector(906)) // last join sector
        val f = MergedOperationHost.op6
        assertEquals("E4M7", f.originForSector(0))
        assertEquals("E4M7", f.originForSector(287))
        assertEquals("E4M8", f.originForSector(288))
        assertEquals("E4M8", f.originForSector(510))
        assertNull(f.originForSector(511)) // first join sector
        assertNull(f.originForSector(515)) // last join sector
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
        // Op5: secret advances from E4M2, normal from E4M6.
        // E3M8's step lands on E4M1, which enters E9M7.
        assertEquals(
            "E9M7",
            MergedOperationHost.definitionForFirstOrigin("E4M1")?.mapName)
        val atE4M1 = CampaignPosition(chapterIndex = 3, mapIndex = 0)
        val secretPos5 = MergedOperationHost.exitAdvancePosition(
            atE4M1, MergedOperationHost.op5.origins, secretExit = true)!!
        assertEquals("E4M2", secretPos5.mapLumpName())
        val secretNext5 =
            CampaignAdvance.advance(secretPos5, secretExit = true)
        assertEquals(
            "E4M9",
            (secretNext5 as AdvanceResult.NextMap).position.mapLumpName())
        // Normal exit from entry and from the E4M3 return
        // position both advance from E4M6 to E4M7.
        for (at in listOf(
            atE4M1, CampaignPosition(chapterIndex = 3, mapIndex = 2))) {
            val exit5 = MergedOperationHost.exitAdvancePosition(
                at, MergedOperationHost.op5.origins, secretExit = false)!!
            assertEquals("E4M6", exit5.mapLumpName())
            assertEquals(
                "E4M7",
                (CampaignAdvance.advance(exit5, secretExit = false)
                    as AdvanceResult.NextMap).position.mapLumpName())
        }
        // E4M9 return boundary lands on E4M3 (re-enters E9M7).
        val atE4M9 = (secretNext5 as AdvanceResult.NextMap).position
        val back5 = CampaignAdvance.advance(atE4M9, secretExit = false)
        assertEquals(
            "E4M3",
            (back5 as AdvanceResult.NextMap).position.mapLumpName())
        // Wrong position/cluster fails closed; the registered
        // lump binds at entry and at the E4M3 return only.
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE3M1, MergedOperationHost.op5.origins, secretExit = false))
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE4M1, listOf("E4M1"), secretExit = true))
        assertTrue(
            GameStateMachine(position = atE4M1).beginCluster(
                MergedOperationHost.op5.origins, "E9M7"))
        assertTrue(
            GameStateMachine(
                position = CampaignPosition(
                    chapterIndex = 3, mapIndex = 2))
                .beginCluster(
                    MergedOperationHost.op5.origins, "E9M7"))
        assertFalse(
            GameStateMachine(
                position = CampaignPosition(
                    chapterIndex = 3, mapIndex = 1))
                .beginCluster(
                    MergedOperationHost.op5.origins, "E9M7"))
        // Op6: E9M7's normal exit lands on E4M7, which now
        // enters E9M8; E9M8's exit advances from E4M8 across
        // the chapter boundary to E5M1 (SIGIL). No secret.
        assertEquals(
            "E9M8",
            MergedOperationHost.definitionForFirstOrigin("E4M7")?.mapName)
        val atE4M7 = CampaignPosition(chapterIndex = 3, mapIndex = 6)
        assertTrue(MergedOperationHost.isConsecutive(
            MergedOperationHost.op6, atE4M7))
        val exit6 = MergedOperationHost.exitAdvancePosition(
            atE4M7, MergedOperationHost.op6.origins, secretExit = false)!!
        assertEquals("E4M8", exit6.mapLumpName())
        val next6 = CampaignAdvance.advance(exit6, secretExit = false)
        assertTrue(next6 is AdvanceResult.NextMap)
        assertEquals(
            "E5M1",
            (next6 as AdvanceResult.NextMap).position.mapLumpName())
        assertTrue(next6.chapterBoundary)
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE4M7, MergedOperationHost.op6.origins, secretExit = true))
        // Wrong position/cluster fails closed; binds at E4M7
        // only, not at E4M6 or E4M8. The stitch guard still
        // refuses a boss-finale graft outright.
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE4M1, MergedOperationHost.op6.origins, secretExit = false))
        assertNull(
            MergedOperationHost.exitAdvancePosition(
                atE4M7, listOf("E4M7"), secretExit = false))
        assertTrue(
            GameStateMachine(position = atE4M7).beginCluster(
                MergedOperationHost.op6.origins, "E9M8"))
        assertFalse(
            GameStateMachine(position = atE4M1).beginCluster(
                MergedOperationHost.op6.origins, "E9M8"))
        assertFalse(
            GameStateMachine(
                position = CampaignPosition(
                    chapterIndex = 3, mapIndex = 7))
                .beginCluster(
                    MergedOperationHost.op6.origins, "E9M8"))
        assertFalse(
            SeamCaller.isConsecutiveCluster(
                atE4M7, MergedOperationHost.op6.origins))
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
        // Op5 return into E4M3: walked through the join
        // already = no re-clear; secret route first = clears.
        val e4m3Sector =
            MergedOperationHost.op5.sectorRanges[2].second.first
        val walked5 = MergedOperationHost.Tracker(MergedOperationHost.op5)
        walked5.markEntered("E4M1", "E4M2", "E4M3")
        assertFalse(walked5.onSector(e4m3Sector)!!.keyClear)
        val detoured5 = MergedOperationHost.Tracker(MergedOperationHost.op5)
        detoured5.markEntered("E4M1", "E4M2")
        assertTrue(detoured5.onSector(e4m3Sector)!!.keyClear)
        assertEquals(
            listOf("E4M1", "E4M2", "E4M3"),
            detoured5.enteredOrigins())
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

    private fun opseam7(
        crossings: String = """[
         {"name":"E4M2-E4M9",
          "from":{"map":"E4M2","line":674,"merged_line":1145},
          "to":{"map":"E4M9","land":[128,384,270]}},
         {"name":"E4M9-E4M3","from":{"map":"E4M9","line":1622},
          "to":{"map":"E4M3","land":[320,352,180]}}]""",
    ): ByteArray = """
        {"format":2,"map":"E9M7","maps":[
         {"map":"E4M1","lines":[0,471],"sectors":[0,81],
          "start":[928,-4832,180]},
         {"map":"E4M2","lines":[471,1156],"sectors":[81,203],
          "start":[800,-3360,90]},
         {"map":"E4M3","lines":[1156,1978],"sectors":[203,359],
          "start":[320,352,180]},
         {"map":"E4M4","lines":[1978,2626],"sectors":[359,482],
          "start":[2160,-752,0]},
         {"map":"E4M5","lines":[2626,3709],"sectors":[482,652],
          "start":[3360,1568,270]},
         {"map":"E4M6","lines":[3709,5064],"sectors":[652,876],
          "start":[4768,352,180]}],
         "joins":[
         {"name":"E4M1-E4M2","sectors":[876,880],
          "opened":[{"line":441,"pieces":[]},
                    {"line":472,"pieces":[]}]},
         {"name":"E4M2-E4M3","sectors":[880,894],
          "opened":[{"line":1064,"pieces":[]},
                    {"line":1604,"pieces":[5133,5134]}]},
         {"name":"E4M3-E4M4","sectors":[894,897],
          "opened":[{"line":1379,"pieces":[5150,5151]},
                    {"line":1998,"pieces":[]}]},
         {"name":"E4M4-E4M5","sectors":[897,901],
          "opened":[{"line":2387,"pieces":[]},
                    {"line":3409,"pieces":[5171,5172]}]},
         {"name":"E4M5-E4M6","sectors":[901,907],
          "opened":[{"line":3696,"pieces":[]},
                    {"line":3832,"pieces":[]}]}],
         "exits":[
         {"map":"E4M2","line":674,"merged_line":1145,"kind":"secret"},
         {"map":"E4M6","line":1311,"merged_line":5020,"kind":"normal"}],
         "crossings":$crossings}
    """.trimIndent().toByteArray()

    private fun opseam8(
        exits: String = """[
         {"map":"E4M8","line":877,"merged_line":2248,"kind":"normal"},
         {"map":"E4M8","line":878,"merged_line":2249,"kind":"normal"},
         {"map":"E4M8","line":879,"merged_line":2250,"kind":"normal"},
         {"map":"E4M8","line":880,"merged_line":2251,"kind":"normal"},
         {"map":"E4M8","line":881,"merged_line":2252,"kind":"normal"},
         {"map":"E4M8","line":882,"merged_line":2253,"kind":"normal"},
         {"map":"E4M8","line":883,"merged_line":2254,"kind":"normal"},
         {"map":"E4M8","line":884,"merged_line":2255,"kind":"normal"}]""",
    ): ByteArray = """
        {"format":2,"map":"E9M8","maps":[
         {"map":"E4M7","lines":[0,1371],"sectors":[0,288],
          "start":[0,-192,90],"tag_base":0},
         {"map":"E4M8","lines":[1371,2651],"sectors":[288,511],
          "start":[32,2592,90],"tag_base":1000}],
         "joins":[{"name":"E4M7-E4M8","sectors":[511,516],
          "switch_line":1177,"exit_line":456,"entry_line":1553,
          "opened":[{"line":456,"pieces":[2677]},
                    {"line":1553,"pieces":[2678]},
                    {"line":1019,"pieces":[2679]}],
          "trips":[{"line":2655},{"line":2676}]}],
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
        // Op5: cut-wall pieces draw with their parent origin
        // (5133/5134 E4M3, 5150/5151 E4M3, 5171/5172 E4M5).
        val e = MergedOperationHost.parseFacts(
            opseam7(), MergedOperationHost.op5)!!
        assertEquals("E9M7", e.mapName)
        assertEquals(
            listOf(
                "E4M1-E4M2", "E4M2-E4M3", "E4M3-E4M4",
                "E4M4-E4M5", "E4M5-E4M6"),
            e.joins.map { it.name })
        assertEquals("E4M3", e.pieceOrigins[5133])
        assertEquals("E4M3", e.pieceOrigins[5134])
        assertEquals("E4M3", e.pieceOrigins[5150])
        assertEquals("E4M3", e.pieceOrigins[5151])
        assertEquals("E4M5", e.pieceOrigins[5171])
        assertEquals("E4M5", e.pieceOrigins[5172])
        assertEquals("E4M2", e.originForLine(1145))
        assertEquals("E4M6", e.originForLine(5020))
        // Op6: gate pieces 2677/2679 draw with E4M7, entry
        // piece 2678 with E4M8; boss regions carry both
        // origins' sector ranges and tag bases (E4M8's 666
        // is 1666, its 999 is 1999).
        val g = MergedOperationHost.parseFacts(
            opseam8(), MergedOperationHost.op6)!!
        assertEquals("E9M8", g.mapName)
        assertEquals(listOf("E4M7-E4M8"), g.joins.map { it.name })
        assertEquals("E4M7", g.pieceOrigins[2677])
        assertEquals("E4M8", g.pieceOrigins[2678])
        assertEquals("E4M7", g.pieceOrigins[2679])
        assertEquals("E4M7", g.originForLine(456))
        assertEquals("E4M7", g.originForLine(1019))
        assertEquals("E4M8", g.originForLine(1553))
        assertEquals(2, g.bossRegions.size)
        assertEquals("E4M7", g.bossRegions[0].map)
        assertEquals(0..287, g.bossRegions[0].sectors)
        assertEquals(0, g.bossRegions[0].tagBase)
        assertEquals("E4M8", g.bossRegions[1].map)
        assertEquals(288..510, g.bossRegions[1].sectors)
        assertEquals(1000, g.bossRegions[1].tagBase)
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
        // Op5: crossing by merged_line, wrong return, empty,
        // and cross-definition all fail closed.
        assertNull(
            MergedOperationHost.parseFacts(
                opseam7(
                    crossings = """[
                     {"name":"E4M2-E4M9",
                      "from":{"map":"E4M2","line":674},
                      "to":{"map":"E4M9","land":[128,384,270]}},
                     {"name":"E4M9-E4M3",
                      "from":{"map":"E4M9","line":1622},
                      "to":{"map":"E4M3","land":[320,352,180]}}]"""),
                MergedOperationHost.op5))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam7(
                    crossings = """[
                     {"name":"E4M2-E4M9",
                      "from":{"map":"E4M2","line":674,
                              "merged_line":1145},
                      "to":{"map":"E4M9","land":[128,384,270]}},
                     {"name":"E4M9-E4M3",
                      "from":{"map":"E4M9","line":1622},
                      "to":{"map":"E4M3","land":[320,352,0]}}]"""),
                MergedOperationHost.op5))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam7(crossings = "[]"), MergedOperationHost.op5))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam7(), MergedOperationHost.op4))
        // Op6: exit pad must list all eight sides, exactly;
        // a secret exit or cross-definition fails closed.
        assertNull(
            MergedOperationHost.parseFacts(
                opseam8(
                    exits = """[
                     {"map":"E4M8","merged_line":2248,"kind":"normal"}]"""),
                MergedOperationHost.op6))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam8(
                    exits = """[
                     {"map":"E4M8","merged_line":2248,"kind":"secret"},
                     {"map":"E4M8","merged_line":2249,"kind":"normal"},
                     {"map":"E4M8","merged_line":2250,"kind":"normal"},
                     {"map":"E4M8","merged_line":2251,"kind":"normal"},
                     {"map":"E4M8","merged_line":2252,"kind":"normal"},
                     {"map":"E4M8","merged_line":2253,"kind":"normal"},
                     {"map":"E4M8","merged_line":2254,"kind":"normal"},
                     {"map":"E4M8","merged_line":2255,"kind":"normal"}]"""),
                MergedOperationHost.op6))
        assertNull(
            MergedOperationHost.parseFacts(
                opseam8(), MergedOperationHost.op5))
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
        assertNull(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 3, mapIndex = 5),
            MergedOperationHost.op6.origins, secretExit = false))
        // Entry positions still advance.
        assertTrue(MergedOperationHost.exitAdvancePosition(
            CampaignPosition(chapterIndex = 0, mapIndex = 5),
            MergedOperationHost.op2a.origins, secretExit = false) != null)
    }

    @Test
    fun `E9M8 exit without SIGIL in pack fails closed, no crash`() {
        // The campaign order crosses to E5M1 whether or not
        // SIGIL is in the pack; loading the absent map is a
        // typed Err (host buildSimulator returns null, seam
        // restores READY/intermission), never a throw.
        val atE4M7 = CampaignPosition(chapterIndex = 3, mapIndex = 6)
        val exit6 = MergedOperationHost.exitAdvancePosition(
            atE4M7, MergedOperationHost.op6.origins, secretExit = false)!!
        val next = CampaignAdvance.advance(exit6, secretExit = false)
            as AdvanceResult.NextMap
        assertEquals("E5M1", next.position.mapLumpName())
        assertTrue(next.chapterBoundary)
        val emptyPack = WadFile(WadKind.PWAD, emptyList())
        val loaded = MapLoader.load(emptyPack, next.position.mapLumpName())
        assertTrue(loaded is MapResult.Err)
        assertEquals(
            MapError.MapNotFound("E5M1"),
            (loaded as MapResult.Err).error)
    }

    @Test
    fun `op9 E8M1 exit enters E8M2, secret E6M9 return, normal E6M5`() {
        // E8M1 exit crosses the chapter boundary to E6M1,
        // whose first-origin reroute enters E8M2.
        val atE5M6 = CampaignPosition(chapterIndex = 4, mapIndex = 5)
        val exit8 = MergedOperationHost.exitAdvancePosition(
            atE5M6, MergedOperationHost.op8.origins, secretExit = false)!!
        assertEquals("E5M8", exit8.mapLumpName())
        val into9 = CampaignAdvance.advance(exit8, secretExit = false)
            as AdvanceResult.NextMap
        assertEquals("E6M1", into9.position.mapLumpName())
        assertTrue(into9.chapterBoundary)
        assertEquals(
            "E8M2",
            MergedOperationHost.definitionForFirstOrigin(
                into9.position.mapLumpName())?.mapName)
        val atE6M1 = CampaignPosition(chapterIndex = 5, mapIndex = 0)
        assertTrue(MergedOperationHost.isConsecutive(
            MergedOperationHost.op9, atE6M1))
        // Secret: rebase to E6M3, advance to E6M9; its return
        // boundary lands on E6M4 and re-enters E8M2.
        val secretPos = MergedOperationHost.exitAdvancePosition(
            atE6M1, MergedOperationHost.op9.origins, secretExit = true)!!
        assertEquals("E6M3", secretPos.mapLumpName())
        val secretNext = CampaignAdvance.advance(secretPos, secretExit = true)
            as AdvanceResult.NextMap
        assertEquals("E6M9", secretNext.position.mapLumpName())
        assertFalse(secretNext.chapterBoundary)
        val back = CampaignAdvance.advance(
            secretNext.position, secretExit = false)
            as AdvanceResult.NextMap
        assertEquals("E6M4", back.position.mapLumpName())
        assertEquals(
            "E8M2",
            MergedOperationHost.definitionForReturnOrigin(
                back.position.mapLumpName())?.mapName)
        // Normal exit from entry (skip hallway walked) and
        // from the E6M4 secret-return position both advance
        // from E6M4 to E6M5; return origin == exit origin.
        for (at in listOf(
            atE6M1, CampaignPosition(chapterIndex = 5, mapIndex = 3))) {
            val exit9 = MergedOperationHost.exitAdvancePosition(
                at, MergedOperationHost.op9.origins, secretExit = false)!!
            assertEquals("E6M4", exit9.mapLumpName())
            val next = CampaignAdvance.advance(exit9, secretExit = false)
                as AdvanceResult.NextMap
            assertEquals("E6M5", next.position.mapLumpName())
            assertFalse(next.chapterBoundary)
        }
        // Mid-lump positions are never campaign positions.
        for (bad in listOf(
            CampaignPosition(chapterIndex = 5, mapIndex = 1),
            CampaignPosition(chapterIndex = 5, mapIndex = 2),
            CampaignPosition(chapterIndex = 4, mapIndex = 0))) {
            assertNull(MergedOperationHost.exitAdvancePosition(
                bad, MergedOperationHost.op9.origins, secretExit = false))
            assertNull(MergedOperationHost.exitAdvancePosition(
                bad, MergedOperationHost.op9.origins, secretExit = true))
        }
        assertNull(MergedOperationHost.exitAdvancePosition(
            atE6M1, listOf("E6M1"), secretExit = true))
        // Binds at entry and at the E6M4 return only.
        assertTrue(GameStateMachine(position = atE6M1).beginCluster(
            MergedOperationHost.op9.origins, "E8M2"))
        assertTrue(GameStateMachine(
            position = CampaignPosition(chapterIndex = 5, mapIndex = 3))
            .beginCluster(MergedOperationHost.op9.origins, "E8M2"))
        assertFalse(GameStateMachine(
            position = CampaignPosition(chapterIndex = 5, mapIndex = 1))
            .beginCluster(MergedOperationHost.op9.origins, "E8M2"))
        assertFalse(GameStateMachine(
            position = CampaignPosition(chapterIndex = 5, mapIndex = 2))
            .beginCluster(MergedOperationHost.op9.origins, "E8M2"))
        // Return seeding: secret-first landing in E6M4 clears
        // keys once (its key doors); walked-first re-clears
        // nothing; no-vault seeding covers all four origins.
        val e6m4Sector =
            MergedOperationHost.op9.sectorRanges[3].second.first
        val detoured = MergedOperationHost.Tracker(MergedOperationHost.op9)
        detoured.markEntered("E6M1", "E6M2", "E6M3")
        val event = detoured.onSector(e6m4Sector)!!
        assertTrue(event.firstEntry)
        assertTrue(event.keyClear)
        assertTrue(event.checkpoint)
        val walked = MergedOperationHost.Tracker(MergedOperationHost.op9)
        walked.markEntered("E6M1", "E6M2", "E6M3", "E6M4")
        assertFalse(walked.onSector(e6m4Sector)!!.keyClear)
        val seeded = MergedOperationHost.Tracker(MergedOperationHost.op9)
        seeded.markEntered(*MergedOperationHost.op9.origins.take(
            MergedOperationHost.op9.origins.indexOf(
                MergedOperationHost.op9.returnOrigin) + 1)
            .toTypedArray())
        assertFalse(seeded.onSector(e6m4Sector)!!.keyClear)
        assertNull(MergedOperationHost.Tracker(MergedOperationHost.op9)
            .onSector(MergedOperationHost.op9.firstConnectiveSector))
    }

    private fun opseam11(
        exits: String = """[
         {"map":"E6M3","line":1943,"merged_line":8478,
          "kind":"secret"},
         {"map":"E6M4","line":3320,"merged_line":12141,
          "kind":"normal"},
         {"map":"E6M4","line":3321,"merged_line":12142,
          "kind":"normal"},
         {"map":"E6M4","line":3322,"merged_line":12143,
          "kind":"normal"},
         {"map":"E6M4","line":3323,"merged_line":12144,
          "kind":"normal"},
         {"map":"E6M4","line":3324,"merged_line":12145,
          "kind":"normal"}]""",
        crossings: String = """[
         {"name":"E6M3-E6M9",
          "from":{"map":"E6M3","line":1943,"merged_line":8478},
          "to":{"map":"E6M9","land":[96,-216,90]}},
         {"name":"E6M9-E6M4",
          "from":{"map":"E6M9","line":1719},
          "to":{"map":"E6M4","land":[5208,-3168,0]}}]""",
    ): ByteArray = """
        {"format":2,"map":"E8M2","maps":[
         {"map":"E6M1","lines":[0,4461],"sectors":[0,402],
          "start":[-24,8,225],"tag_base":0},
         {"map":"E6M2","lines":[4461,6535],"sectors":[402,626],
          "start":[-1856,-704,270],"tag_base":1000},
         {"map":"E6M3","lines":[6535,8821],"sectors":[626,846],
          "start":[1776,-3016,0],"tag_base":2000},
         {"map":"E6M4","lines":[8821,13264],"sectors":[846,1329],
          "start":[5208,-3168,0],"tag_base":3000}],
         "joins":[
         {"name":"E6M1-E6M2","sectors":[1329,1334],
          "switch_line":1994,"exit_line":2154,"entry_line":4680,
          "also_switch_lines":[],
          "trips":[{"line":13276},{"line":13300}],
          "opened":[{"line":2154,"pieces":[]},
                    {"line":4680,"pieces":[13301,13302]},
                    {"line":2153,"pieces":[]},
                    {"line":2155,"pieces":[]}]},
         {"name":"E6M2-E6M3","sectors":[1334,1338],
          "switch_line":4535,"exit_line":5255,"entry_line":6677,
          "trips":[{"line":13304},{"line":13311}],
          "opened":[{"line":5255,"pieces":[]},
                    {"line":6677,"pieces":[]}]},
         {"name":"E6M3-E6M4","sectors":[1338,1348],
          "switch_line":8380,"exit_line":8815,"entry_line":8991,
          "also_switch_lines":[8381,8382,8383],
          "trips":[{"line":13325},{"line":13349}],
          "opened":[{"line":8815,"pieces":[13372,13373]},
                    {"line":8991,"pieces":[]}],
          "cuts":[{"line":12161,"pieces":[]},
                  {"line":12160,"pieces":[]},
                  {"line":12162,"pieces":[]},
                  {"line":12163,"pieces":[]}]}],
         "exits":$exits,
         "crossings":$crossings}
        """.trimIndent().toByteArray()

    @Test
    fun `OPSEAM11 registers E8M2, opened pieces keep automap origin`() {
        val spec = MergedOperationHost.parseFacts(
            opseam11(), MergedOperationHost.op9)!!
        assertEquals("E8M2", spec.mapName)
        assertEquals(
            listOf("E6M1-E6M2", "E6M2-E6M3", "E6M3-E6M4"),
            spec.joins.map { it.name })
        assertEquals(
            listOf("E6M1", "E6M2", "E6M3", "E6M4"),
            spec.lineRanges.map { it.first })
        // Automap opened pieces draw with their parent origin.
        assertEquals("E6M2", spec.pieceOrigins[13301])
        assertEquals("E6M2", spec.pieceOrigins[13302])
        assertEquals("E6M3", spec.pieceOrigins[13372])
        assertEquals("E6M3", spec.pieceOrigins[13373])
        assertEquals(4, spec.bossRegions.size)
        // Disagreement fails closed: wrong secret line,
        // dropped pad side, extra exit, missing crossings,
        // another lump's definition, non-JSON.
        assertNull(MergedOperationHost.parseFacts(
            opseam11(exits = """[
             {"map":"E6M3","merged_line":8479,"kind":"secret"},
             {"map":"E6M4","merged_line":12141,"kind":"normal"},
             {"map":"E6M4","merged_line":12142,"kind":"normal"},
             {"map":"E6M4","merged_line":12143,"kind":"normal"},
             {"map":"E6M4","merged_line":12144,"kind":"normal"},
             {"map":"E6M4","merged_line":12145,"kind":"normal"}]"""),
            MergedOperationHost.op9))
        assertNull(MergedOperationHost.parseFacts(
            opseam11(crossings = "[]"), MergedOperationHost.op9))
        assertNull(MergedOperationHost.parseFacts(
            opseam11(), MergedOperationHost.op8))
        assertNull(MergedOperationHost.parseFacts(
            "not json".toByteArray(), MergedOperationHost.op9))
        assertTrue(MergedOperationHost.parseFacts(
            opseam11(), MergedOperationHost.op9) != null)
    }

    @Test
    fun `E8M1 exit without SIGIL II in pack fails closed, no crash`() {
        val atE5M6 = CampaignPosition(chapterIndex = 4, mapIndex = 5)
        val exit8 = MergedOperationHost.exitAdvancePosition(
            atE5M6, MergedOperationHost.op8.origins, secretExit = false)!!
        val next = CampaignAdvance.advance(exit8, secretExit = false)
            as AdvanceResult.NextMap
        assertEquals("E6M1", next.position.mapLumpName())
        assertTrue(next.chapterBoundary)
        val emptyPack = WadFile(WadKind.PWAD, emptyList())
        for (absent in listOf("E6M1", "E8M2", "E6M9")) {
            val loaded = MapLoader.load(emptyPack, absent)
            assertTrue(loaded is MapResult.Err)
            assertEquals(
                MapError.MapNotFound(absent),
                (loaded as MapResult.Err).error)
        }
    }
}
