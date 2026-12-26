package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Campaign
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Round 28 lane B: headless 196-map smoke gate, synthetic CI
 * fixtures only. Every map here is an authored 256x256 room;
 * no WAD payload, no Freedoom/commercial data. The real-pack
 * leg is opt-in (engine-vanilla MapSmokeRealPackTest).
 */
class MapSmokeTest {

    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }

    private fun name8(out: ByteArrayOutputStream, name: String) {
        val b = ByteArray(8)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        out.write(b)
    }

    private fun lump(
        build: ByteArrayOutputStream.() -> Unit,
    ): ByteArray {
        val out = ByteArrayOutputStream(); out.build()
        return out.toByteArray()
    }

    /** One square room; east wall carries [exitSpecial]. */
    private fun roomLumps(
        marker: String,
        exitSpecial: Int = 11,
        playerStart: Boolean = true,
    ): List<Pair<String, ByteArray>> {
        // v0 NW(-128,128) v1 NE(128,128) v2 SE(128,-128) v3 SW
        val vertexes = listOf(-128 to 128, 128 to 128, 128 to -128, -128 to -128)
        // east, south, west, north; side0 faces the interior.
        val lines = listOf(
            intArrayOf(1, 2, 1, exitSpecial, 0, 0, -1),
            intArrayOf(2, 3, 1, 0, 0, 1, -1),
            intArrayOf(3, 0, 1, 0, 0, 2, -1),
            intArrayOf(0, 1, 1, 0, 0, 3, -1),
        )
        return listOf(
            marker to ByteArray(0),
            "THINGS" to lump {
                if (playerStart) {
                    listOf(0, 0, 0, 1, 7).forEach { le16(this, it) }
                }
            },
            "LINEDEFS" to lump {
                lines.forEach { l ->
                    l.forEach { le16(this, if (it < 0) 0xFFFF else it) }
                }
            },
            "SIDEDEFS" to lump {
                repeat(4) {
                    le16(this, 0); le16(this, 0)
                    name8(this, "-"); name8(this, "-"); name8(this, "WALL")
                    le16(this, 0)
                }
            },
            "VERTEXES" to lump {
                vertexes.forEach { le16(this, it.first); le16(this, it.second) }
            },
            "SEGS" to lump {
                lines.forEachIndexed { i, l ->
                    listOf(l[0], l[1], 0, i, 0, 0).forEach { le16(this, it) }
                }
            },
            "SSECTORS" to lump { le16(this, 4); le16(this, 0) },
            "NODES" to ByteArray(0),
            "SECTORS" to lump {
                le16(this, 0); le16(this, 128)
                name8(this, "FLOOR"); name8(this, "CEIL")
                le16(this, 192); le16(this, 0); le16(this, 0)
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump {
                le16(this, -128); le16(this, -128)
                le16(this, 2); le16(this, 2)
            },
        )
    }

    private fun pack(
        vararg maps: List<Pair<String, ByteArray>>,
    ) = (WadParser.parse(
        SyntheticWad.build(lumps = maps.flatMap { it }),
    ) as WadResult.Ok).wad

    @Test
    fun `roster is the locked 196 - 175 chapter maps plus 21 branches`() {
        val roster = MapSmoke.roster()
        assertEquals(196, roster.size)
        assertEquals(175, Campaign.chapters.sumOf { it.mapCount })
        assertEquals(21, Campaign.secretBranches.size)
        assertEquals(196, roster.map { it.id }.distinct().size)
        assertEquals("E1:E1M1", roster.first().id)
        assertTrue(roster.any { it.id == "DOOM2:MAP32" })
        assertTrue(roster.any { it.branchWad == "TEETH.WAD" })
    }

    @Test
    fun `synthetic pack boots 35 tics - pass, advisory, absent grouped`() {
        val wad = pack(
            roomLumps("E1M1", exitSpecial = 11),
            roomLumps("E1M2", exitSpecial = 0), // no exit: advisory
            roomLumps("MAP01", exitSpecial = 52),
        )
        val report = MapSmoke.run(
            listOf("synthetic" to wad), EngineRegistries(),
        )
        assertEquals(196, report.maps.size)
        assertEquals(3, report.maps.count {
            it.status == MapSmoke.Status.PASS
        })
        assertEquals(0, report.failures.size)
        assertEquals(193, report.maps.count {
            it.status == MapSmoke.Status.NOT_PRESENT
        })
        val e1m1 = report.maps.first { it.entry.id == "E1:E1M1" }
        assertEquals("35", e1m1.facts["tic"])
        assertEquals("1", e1m1.facts["exitNormal"])
        val e1m2 = report.maps.first { it.entry.id == "E1:E1M2" }
        assertEquals(listOf("NO_EXIT_LINE"), e1m2.findings)
        val table = report.groupedTable()
        assertTrue("SMOKE roster=196 pass=3 fail=0 notPresent=193" in table)
        assertTrue("SMOKE FINDING NO_EXIT_LINE count=1" in table)
        assertTrue("SMOKE NOT_PRESENT chapter=E3" in table)
        // No cluster fully present in this pack: said out loud.
        assertTrue(report.clusters.all { it.mode == "NOT_PRESENT" })
        assertTrue("mode=NOT_PRESENT" in table)
    }

    @Test
    fun `no player start is a fail-closed finding, grouped`() {
        val wad = pack(roomLumps("E1M1", playerStart = false))
        val report = MapSmoke.run(
            listOf("synthetic" to wad), EngineRegistries(),
        )
        assertEquals(1, report.failures.size)
        assertEquals(
            listOf("NO_PLAYER_START"),
            report.failures.single().findings,
        )
        assertTrue(
            "SMOKE FINDING NO_PLAYER_START count=1" in
                report.groupedTable(),
        )
    }

    @Test
    fun `branch entry boots only from its labelled pack`() {
        val wad = pack(roomLumps("MAP01"))
        val unlabelled = MapSmoke.run(
            listOf("synthetic" to wad), EngineRegistries(),
        )
        assertTrue(unlabelled.maps
            .filter { it.entry.branchWad != null }
            .all { it.status == MapSmoke.Status.NOT_PRESENT })
        val labelled = MapSmoke.run(
            listOf("ATTACK.WAD" to wad), EngineRegistries(),
        )
        val attack = labelled.maps.first {
            it.entry.id == "BRANCH:Attack"
        }
        assertEquals(MapSmoke.Status.PASS, attack.status)
        assertEquals("MAP01", attack.lump)
    }

    @Test
    fun `synthetic cluster denials are all audit-classified`() {
        // Full OP1 opening origins as authored rooms: whatever
        // the bake/corridor decides, every denial must carry a
        // rule -- UNCLASSIFIED would mean a gate with no audit.
        val wad = pack(
            roomLumps("E1M1"), roomLumps("E1M2"), roomLumps("E1M3"),
        )
        val report = MapSmoke.run(
            listOf("synthetic" to wad), EngineRegistries(),
        )
        val op1 = report.clusters.first {
            it.origins == listOf("E1M1", "E1M2", "E1M3")
        }
        assertTrue(op1.mode != "NOT_PRESENT")
        assertEquals(emptyList<MapSmoke.Denial>(),
            report.unclassifiedDenials)
        if (op1.mode == "HOST_DRIVEN_FALLBACK" ||
            op1.mode == "BAKE_DENIED") {
            assertTrue(op1.denials.isNotEmpty())
            assertTrue(op1.denials.all { it.verbatim.isNotBlank() })
        }
        println(report.groupedTable())
    }

    @Test
    fun `MAP pack is claimed by one chapter, never double-counted`() {
        val wad = pack(roomLumps("MAP01"))
        val report = MapSmoke.run(
            listOf("synthetic" to wad), EngineRegistries(),
        )
        val passed = report.maps.filter {
            it.status == MapSmoke.Status.PASS
        }
        assertEquals(listOf("DOOM2:MAP01"), passed.map { it.entry.id })
        // Explicit binding routes the same pack to TNT instead.
        val bound = MapSmoke.run(
            listOf("TNT:synthetic" to wad), EngineRegistries(),
        )
        assertEquals(
            listOf("TNT:MAP01"),
            bound.maps.filter { it.status == MapSmoke.Status.PASS }
                .map { it.entry.id },
        )
        // A second unbound MAP pack claims the next MAP chapter.
        val two = MapSmoke.run(
            listOf("a" to wad, "b" to wad), EngineRegistries(),
        )
        assertEquals(
            listOf("DOOM2:MAP01", "NRFTL:MAP01"),
            two.maps.filter { it.status == MapSmoke.Status.PASS }
                .map { it.entry.id },
        )
    }

    @Test
    fun `audit rules classify verbatim denial families`() {
        val cases = mapOf(
            "CORRIDOR OP1-E1M1-E1M3: want exactly 1 recorded " +
                "trigger line, have 0 (host must place/choose " +
                "the portal)" to "CORRIDOR-TRIGGER-COUNT",
            "CORRIDOR OP1-E1M1-E1M3: trigger line 7 is not a " +
                "one-sided vertical wall on the source east " +
                "edge x=1024" to "CORRIDOR-TRIGGER-LINE",
            "CORRIDOR OP1-E1M4-E1M5: no one-sided west-edge " +
                "wall of E1M5 entry sector 3 aligns with the " +
                "source portal wall for a straight 64-wide " +
                "corridor (need y-overlap >= 96)" to
                "CORRIDOR-DST-WEST-WALL-ALIGN",
            "CORRIDOR OP2-E2M1-E2M4: floor step 0->64 exceeds " +
                "maxFloorStep 24" to "CORRIDOR-FLOOR-STEP",
            "CORRIDOR OP3-E3M1-E3M2: void gap 8 < minGap 64" to
                "CORRIDOR-GAP",
            "BAKE OP1: first origin E1M1 has no player start " +
                "(thing type 1)" to "BAKE-NO-PLAYER-START",
            "SEAM-HOST OP1: no map supplied for E1M2" to
                "HOST-MISSING-MAP",
            "CORRIDOR OP1: graft threw " +
                "IndexOutOfBoundsException; host-driven " +
                "fallback" to "CORRIDOR-GRAFT-THREW",
            "CLUSTER [MAP13, MAP14]: 65536 linedefs over " +
                "65535 measured cap" to "CLUSTER-LINEDEF-CAP",
            "something entirely new" to MapSmoke.RULE_UNCLASSIFIED,
        )
        for ((reason, rule) in cases) {
            assertEquals(rule, MapSmoke.auditRule(reason), reason)
        }
    }
}
