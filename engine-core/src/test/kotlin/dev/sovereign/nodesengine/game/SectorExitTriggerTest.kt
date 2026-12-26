package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * R35 sector-special-11 damaging-exit support: playsim exit
 * handling plus seam/airlock trigger sectors (the
 * RUST:MAP07>MAP08 shape -- no exit linedef at all, exit is
 * the damaging sector). Synthetic rooms only; no authored
 * data, no WAD payload. A sector trigger airlocks at best,
 * never true-grafts/GREEN, and fires only at the authored
 * gating (health below 11 inside the sector).
 */
class SectorExitTriggerTest {

    /** One room; sector 0 carries [sectorSpecial], optional
     *  authored exit linedef (special 11 switch) on the north
     *  or east wall. */
    private fun room(
        name: String,
        sectorSpecial: Int = 0,
        ceiling: Int = 128,
        exitLine: String? = null,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
        )
        val sectors = listOf(
            Sector(0, ceiling, "FLOOR", "CEIL", 192, sectorSpecial, 0),
        )
        val sidedefs = (0..3).map { Sidedef(0, 0, "-", "-", "WALL", 0) }
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 0, 0, -1),
            Linedef(1, 2, 1, if (exitLine == "east") 11 else 0, 0, 1, -1),
            Linedef(2, 3, 1, if (exitLine == "north") 11 else 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1),
        )
        val segs = linedefs.indices.map { i ->
            Seg(linedefs[i].v1, linedefs[i].v2, 0, i, 0, 0)
        }
        return MapData(
            name = name,
            things = listOf(Thing(64, 64, 0, 1, 7)),
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = vertexes,
            segs = segs,
            subsectors = listOf(Subsector(segs.size, 0)),
            nodes = emptyList(),
            sectors = sectors,
            rejectSize = 1,
            blockmap = null,
            reject = byteArrayOf(0),
        )
    }

    private fun spec(
        choice: Int? = null,
    ): StitchClusterSpec = StitchClusterSpec(
        name = "R35-SECTOR11",
        origins = listOf("MAP07", "MAP08"),
        seams = listOf(
            ClusterSeam(
                "MAP07", "MAP08", kind = "mainline", physical = true,
            ),
        ),
        triggerAssemblyChoices = if (choice == null) {
            emptyMap()
        } else {
            mapOf("SEAM:MAP07>MAP08" to choice)
        },
    )

    private fun session(
        a: MapData,
        b: MapData = room("MAP08"),
        choice: Int? = null,
    ): SeamHostSession {
        val result = SeamHost.prepareBaked(
            spec(choice), mapOf("MAP07" to a, "MAP08" to b),
        )
        assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
        return (result as SeamHostPrepareResult.Ready).session
    }

    private fun sim(
        map: MapData,
        health: Int = 100,
        suppressed: Set<Int> = emptySet(),
    ): Simulator {
        val sim = Simulator(
            map, EngineRegistries(), seed = 1,
            sectorExitSuppressed = suppressed,
        )
        sim.applyCarryover(
            health, 0, 0, false, emptyMap<AmmoType, Int>(),
            setOf("fist", "pistol"), "pistol",
        )
        return sim
    }

    // ---- playsim ----

    @Test
    fun `sector 11 drains to health floor 1 then exits never kills`() {
        val sim = sim(room("MAP07", sectorSpecial = 11))
        repeat(400) { sim.tick(TicCmd.EMPTY) }
        assertTrue(sim.levelComplete)
        assertFalse(sim.secretExit)
        assertFalse(sim.playerDead)
        assertEquals(1, sim.health)
    }

    @Test
    fun `sector 11 chunk damage cannot skip over the exit window`() {
        // Health 15: one 20-point chunk would kill on a plain
        // damaging floor; special 11 floors at 1 and exits.
        val sim = sim(room("MAP07", sectorSpecial = 11), health = 15)
        repeat(64) { sim.tick(TicCmd.EMPTY) }
        assertTrue(sim.levelComplete)
        assertFalse(sim.playerDead)
        assertTrue(sim.health >= 1)
    }

    @Test
    fun `sector 11 entered below 11 health exits promptly`() {
        val sim = sim(room("MAP07", sectorSpecial = 11), health = 5)
        sim.tick(TicCmd.EMPTY)
        assertTrue(sim.levelComplete)
        assertFalse(sim.playerDead)
    }

    @Test
    fun `sector 11 ignores radsuit invulnerability still protects`() {
        val suit = sim(room("MAP07", sectorSpecial = 11))
        suit.powerupTics["radsuit"] = 10_000
        repeat(33) { suit.tick(TicCmd.EMPTY) }
        assertEquals(80, suit.health)
        assertFalse(suit.levelComplete)

        val invuln = sim(room("MAP07", sectorSpecial = 11))
        invuln.powerupTics["invulnerability"] = 10_000
        repeat(33) { invuln.tick(TicCmd.EMPTY) }
        assertEquals(100, invuln.health)
        assertFalse(invuln.levelComplete)
    }

    @Test
    fun `suppressed sector 11 drains and floors but never completes`() {
        // Merged-lump seam trigger: host owns the crossing.
        val sim = sim(
            room("MAP07", sectorSpecial = 11),
            health = 5, suppressed = setOf(0),
        )
        repeat(200) { sim.tick(TicCmd.EMPTY) }
        assertFalse(sim.levelComplete)
        assertFalse(sim.playerDead)
        assertEquals(1, sim.health)
    }

    @Test
    fun `plain damaging sector unchanged radsuit protects and can kill`() {
        val suit = sim(room("MAP07", sectorSpecial = 5))
        suit.powerupTics["radsuit"] = 10_000
        repeat(33) { suit.tick(TicCmd.EMPTY) }
        assertEquals(100, suit.health)

        val bare = sim(room("MAP07", sectorSpecial = 5), health = 5)
        repeat(33) { bare.tick(TicCmd.EMPTY) }
        assertTrue(bare.playerDead)
        assertFalse(bare.levelComplete)
    }

    // ---- bake ----

    @Test
    fun `bake records sector-only trigger and keeps special 11`() {
        val baked = (StitchBake.bake(
            spec(),
            listOf(room("MAP07", sectorSpecial = 11), room("MAP08")),
        ) as StitchBakeResult.Ok).baked
        assertEquals(
            listOf(0),
            baked.seamSectorExitTriggers["SEAM:MAP07>MAP08"],
        )
        assertTrue(
            baked.seamTriggerLines["SEAM:MAP07>MAP08"].isNullOrEmpty(),
        )
        assertEquals(11, baked.map.sectors[0].special)
        assertTrue(
            baked.notes.any { it.contains("sector-special-11") },
            baked.notes.toString(),
        )
        assertFalse(
            baked.notes.any { it.contains("authors no exit line") },
            baked.notes.toString(),
        )
    }

    @Test
    fun `last origin sector 11 is genuine exit not a seam trigger`() {
        val baked = (StitchBake.bake(
            spec(),
            listOf(
                room("MAP07", exitLine = "north"),
                room("MAP08", sectorSpecial = 11),
            ),
        ) as StitchBakeResult.Ok).baked
        assertTrue(baked.seamSectorExitTriggers.isEmpty())
        // MAP08's sector keeps special 11, playsim-owned.
        assertEquals(11, baked.map.sectors[1].special)
    }

    // ---- seam planning + host ----

    @Test
    fun `sector-only seam airlocks labelled and fires only below 11`() {
        val session = session(room("MAP07", sectorSpecial = 11))
        assertEquals(SeamHostMode.VOID_AIRLOCK, session.mode)
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            session.outcome("SEAM:MAP07>MAP08"),
        )
        assertTrue(session.statusLine().contains("NOT GRAFTED"))
        assertTrue(
            session.denialReasons.any {
                it.contains("sector-special-11") &&
                    it.contains("airlock at best")
            },
            session.denialReasons.toString(),
        )
        val airlock = session.corridors.single()
        assertEquals(listOf(0), airlock.triggerSectors)
        assertTrue(airlock.triggerLines.isEmpty())
        assertEquals(setOf(0), session.sectorExitSuppressed)
        // No gating bypass: explicit shortcut refuses.
        val spawn = session.baked.placement("MAP07")!!.entryPoint!!
        session.onPlayerAt(spawn.x, spawn.y, health = 100)
        assertNull(session.crossHostDriven("SEAM:MAP07>MAP08"))
        // Full health inside the sector fires nothing; neither
        // does a caller that supplies no health (fail closed).
        assertTrue(
            session.onPlayerAt(spawn.x, spawn.y, health = 100).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        assertTrue(
            session.onPlayerAt(spawn.x, spawn.y).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        // Health 11 is not below 11: still gated.
        assertTrue(
            session.onPlayerAt(spawn.x, spawn.y, health = 11).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        // Below 11 inside the sector: airlock entry, armed once.
        val entered = session.onPlayerAt(spawn.x, spawn.y, health = 10)
        val event = entered.single {
            it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
        }
        assertNotNull(event.landingX)
        assertTrue(
            session.onPlayerAt(spawn.x, spawn.y, health = 10).none {
                it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_ENTERED
            },
        )
        // Walk the airlock east, land at destination entry.
        val cy = (airlock.rect.y1 + airlock.rect.y2) / 2
        session.onPlayerAt(event.landingX!!, event.landingY!!, health = 10)
        val exited = session.onPlayerAt(
            airlock.rect.x2 - 16, cy, health = 10,
        )
        val exit = exited.single {
            it.kind == SeamHostEvent.Kind.VOID_AIRLOCK_EXITED
        }
        val landed = session.onPlayerAt(
            exit.landingX!!, exit.landingY!!, health = 10,
        )
        val origin = landed.single {
            it.kind == SeamHostEvent.Kind.ORIGIN_ENTERED &&
                it.origin == "MAP08"
        }
        assertTrue(origin.keyReset)
        assertTrue(origin.checkpoint)
    }

    @Test
    fun `line plus sector trigger airlocks at best never grafts`() {
        val withSector = session(
            room("MAP07", sectorSpecial = 11, exitLine = "east"),
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            withSector.outcome("SEAM:MAP07>MAP08"),
        )
        assertTrue(
            withSector.denialReasons.any {
                it.contains("sector-special-11")
            },
            withSector.denialReasons.toString(),
        )
        assertEquals(
            listOf(0), withSector.corridors.single().triggerSectors,
        )
        assertTrue(
            withSector.corridors.single().triggerLines.isNotEmpty(),
        )
    }

    @Test
    fun `explicit index choice does not cover sector trigger`() {
        val denied = session(
            room("MAP07", sectorSpecial = 11, exitLine = "north"),
            choice = 0,
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            denied.outcome("SEAM:MAP07>MAP08"),
        )
        assertTrue(
            denied.denialReasons.any { it.contains("does not cover") },
            denied.denialReasons.toString(),
        )
        // Unified choice -1 covers line assembly + sector alike.
        val unified = session(
            room("MAP07", sectorSpecial = 11, exitLine = "north"),
            choice = StitchClusterSpec.ALL_ASSEMBLIES,
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            unified.outcome("SEAM:MAP07>MAP08"),
        )
        // Index choice on a sector-only seam names nothing.
        val sectorOnly = session(
            room("MAP07", sectorSpecial = 11), choice = 0,
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            sectorOnly.outcome("SEAM:MAP07>MAP08"),
        )
        assertTrue(
            sectorOnly.denialReasons.any {
                it.contains("out of range")
            },
            sectorOnly.denialReasons.toString(),
        )
    }

    @Test
    fun `sector trigger headroom gate denies airlock fallback still gated`() {
        val session = session(
            room("MAP07", sectorSpecial = 11, ceiling = 32),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            session.outcome("SEAM:MAP07>MAP08"),
        )
        assertTrue(
            session.denialReasons.any {
                it.contains("headroom sector trigger")
            },
            session.denialReasons.toString(),
        )
        // Fallback crossing still requires the authored gating:
        // explicit shortcut refuses, full health fires nothing,
        // health below 11 inside the sector crosses.
        val spawn = session.baked.placement("MAP07")!!.entryPoint!!
        session.onPlayerAt(spawn.x, spawn.y, health = 100)
        assertNull(session.crossHostDriven("SEAM:MAP07>MAP08"))
        assertTrue(
            session.onPlayerAt(spawn.x, spawn.y, health = 100).none {
                it.kind == SeamHostEvent.Kind.HOST_DRIVEN_CROSSING
            },
        )
        val crossed = session.onPlayerAt(spawn.x, spawn.y, health = 10)
        val event = crossed.single {
            it.kind == SeamHostEvent.Kind.HOST_DRIVEN_CROSSING
        }
        assertEquals("MAP08", event.origin)
        assertNotNull(event.landingX)
    }
}
