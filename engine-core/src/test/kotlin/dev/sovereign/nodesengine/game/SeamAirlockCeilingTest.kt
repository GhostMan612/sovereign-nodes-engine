package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.sim.Simulator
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * R38 final-4 lane: synthesized void-airlock ceiling +
 * standable-trigger-pool headroom proof. Synthetic rooms
 * only; no authored data, no WAD payload.
 *
 * The synthesized ceiling fixes only the airlock interior
 * (void sector, authored sectors unchanged). Trigger
 * reachability is proven per trigger unit: one standable
 * segment front per chosen assembly, and every sector-11
 * trigger sector standable (R34/R35 gates preserved).
 * A unit with every sector below 56 (the final-4 shape:
 * pool minima below 56, not a 48..55 band) denies to
 * host-driven fallback -- never GREEN/GRAFTED, airlock
 * NOT GRAFTED when it synthesizes. Dynamic-sector motion
 * (door/lift/locked-door shapes below) is unproven and
 * denies the same way: no mover claim manufactures
 * trigger reachability (R39 spec, AUTO-STITCH.md).
 */
class SeamAirlockCeilingTest {

    // Sector indices in [segmentedRoom].
    private val tall = 0      // floor 0, ceiling 128
    private val secret = 1    // special 9, ceiling 128
    private val low48 = 2     // floor 0, ceiling 48
    private val low55 = 3     // floor 0, ceiling 55
    private val back = 4      // shared back sector, ceiling 128
    private val exact56 = 5   // floor 0, ceiling 56
    private val highLow = 6   // floor 32712, ceiling 32760 (48)

    /**
     * North exit wall in three collinear contiguous segments
     * (shared back sector, so differing fronts still prove
     * one assembly), fronting [fronts] east-to-west. The
     * lowest-index segment's front is the airlock
     * inheritance sector.
     */
    private fun segmentedRoom(
        name: String,
        fronts: List<Int>,
        // Optional dynamic-mover claim: an extra line
        // fronting [tall], backing onto [low48], carrying
        // this (special, tag); tagged claims also tag the
        // low sectors so the mover would target them.
        mover: Pair<Int, Int>? = null,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(341, h), Vertex(682, h),
        )
        val sectors = listOf(
            Sector(0, 128, "FLOOR", "CEIL", 192, 0, 7),
            Sector(0, 128, "FLOOR", "CEIL", 160, 9, 0),
            Sector(0, 48, "LOWFLOOR", "LOWCEIL", 144, 0,
                mover?.second ?: 0),
            Sector(0, 55, "FLOOR", "CEIL", 144, 0,
                mover?.second ?: 0),
            Sector(0, 128, "FLOOR", "CEIL", 128, 0, 0),
            Sector(0, 56, "FLOOR", "CEIL", 144, 0, 0),
            Sector(32_712, 32_760, "FLOOR", "CEIL", 144, 0, 0),
        )
        // Sidedefs: 0..2 room walls (tall), then per north
        // segment a front sidedef and a shared-back sidedef.
        val sidedefs = (0..2).map {
            Sidedef(0, 0, "-", "-", "WALL", tall)
        } + fronts.flatMap { front ->
            listOf(
                Sidedef(0, 0, "-", "-", "WALL", front),
                Sidedef(0, 0, "-", "-", "WALL", back),
            )
        } + if (mover == null) {
            emptyList()
        } else {
            listOf(
                Sidedef(0, 0, "-", "-", "WALL", tall),
                Sidedef(0, 0, "-", "-", "WALL", low48),
            )
        }
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            Linedef(1, 2, 1, 0, 0, 1, -1),
            // North exit segments, east-to-west, switch special.
            Linedef(2, 5, 5, 11, 0, 3, 4),
            Linedef(5, 4, 5, 11, 0, 5, 6),
            Linedef(4, 3, 5, 11, 0, 7, 8),
            Linedef(3, 0, 1, 0, 0, 2, -1),
        ) + if (mover == null) {
            emptyList()
        } else {
            // Mover line across the room interior: front
            // tall, back the low48 trigger-front sector.
            listOf(
                Linedef(
                    0, 4, 5, mover.first, mover.second,
                    sidedefs.size - 2, sidedefs.size - 1,
                ),
            )
        }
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

    /** Plain tall room, east exit switch. */
    private fun plainRoom(name: String): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
        )
        val sidedefs = (0..3).map {
            Sidedef(0, 0, "-", "-", "WALL", 0)
        }
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            Linedef(1, 2, 1, 11, 0, 1, -1),
            Linedef(2, 3, 1, 0, 0, 2, -1),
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
            sectors = listOf(
                Sector(0, 128, "FLOOR", "CEIL", 192, 0, 7),
            ),
            rejectSize = 1,
            blockmap = null,
            reject = byteArrayOf(0),
        )
    }

    /**
     * Sector-11-only room: sector 0 (walls) and sector 1
     * (inner line) are both damaging-exit trigger sectors
     * with the given ceilings; no exit linedef at all.
     */
    private fun sector11Room(
        name: String,
        ceiling0: Int,
        ceiling1: Int,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128),
        )
        val sidedefs = (0..3).map {
            Sidedef(0, 0, "-", "-", "WALL", 0)
        } + listOf(Sidedef(0, 0, "-", "-", "WALL", 1))
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            Linedef(1, 2, 1, 0, 0, 1, -1),
            Linedef(2, 3, 1, 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1),
            Linedef(4, 5, 1, 0, 0, 4, -1),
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
            sectors = listOf(
                Sector(0, ceiling0, "LOWFLOOR", "LOWCEIL", 144, 11, 0),
                Sector(0, ceiling1, "FLOOR", "CEIL", 192, 11, 0),
            ),
            rejectSize = 1,
            blockmap = null,
            reject = byteArrayOf(0),
        )
    }

    /**
     * R77 recessed exit-switch alcove: neighbour room
     * (sector 0) opens north into a low alcove (sector 1,
     * headroom 32) of the given depth; the switch line is
     * the alcove's north wall.
     */
    private fun alcoveRoom(
        name: String,
        depth: Int = 16,
        special: Int = 11,
        neighbourCeiling: Int = 128,
        neighbourSpecial: Int = 0,
        openingFlags: Int = 4,
        alcoveTag: Int = 0,
        neighbourTag: Int = 0,
        taggedSpecial: Int = 0,
    ): MapData {
        val top = 768 + depth
        val vertexes = listOf(
            Vertex(0, 0), Vertex(1024, 0), Vertex(1024, 768),
            Vertex(576, 768), Vertex(576, top), Vertex(448, top),
            Vertex(448, 768), Vertex(0, 768),
        )
        // Sidedefs: neighbour walls, opening pair, alcove
        // walls, switch front.
        // 0-2 neighbour walls, 3/4 opening neighbour/alcove,
        // 5 alcove east, 6 switch front, 7 alcove west,
        // 8 neighbour north-west wall.
        val sidedefs = listOf(
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 0),
            Sidedef(0, 0, "-", "-", "WALL", 1),
            Sidedef(0, 0, "-", "-", "WALL", 1),
            Sidedef(0, 0, "-", "-", "WALL", 1),
            Sidedef(0, 0, "-", "-", "WALL", 1),
            Sidedef(0, 0, "-", "-", "WALL", 0),
        ) + if (taggedSpecial == 0) {
            emptyList()
        } else {
            listOf(
                Sidedef(0, 0, "-", "-", "WALL", 0),
                Sidedef(0, 0, "-", "-", "WALL", 0),
            )
        }
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            Linedef(1, 2, 1, 0, 0, 1, -1),
            Linedef(2, 3, 1, 0, 0, 2, -1),
            // Opening neighbour <-> alcove.
            Linedef(3, 6, openingFlags, 0, 0, 3, 4),
            Linedef(3, 4, 1, 0, 0, 5, -1),
            // Switch line, front = alcove.
            Linedef(4, 5, 1, special, 0, 6, -1),
            Linedef(5, 6, 1, 0, 0, 7, -1),
            Linedef(6, 7, 1, 0, 0, 8, -1),
            Linedef(7, 0, 1, 0, 0, 0, -1),
        ) + if (taggedSpecial == 0) {
            emptyList()
        } else {
            listOf(
                Linedef(
                    0, 2, 5, taggedSpecial, neighbourTag,
                    sidedefs.size - 2, sidedefs.size - 1,
                ),
            )
        }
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
            sectors = listOf(
                Sector(
                    0, neighbourCeiling, "FLOOR", "CEIL", 192,
                    neighbourSpecial, neighbourTag,
                ),
                Sector(
                    0, 32, "LOWFLOOR", "LOWCEIL", 144, 0,
                    alcoveTag,
                ),
            ),
            rejectSize = 1,
            blockmap = null,
            reject = byteArrayOf(0),
        )
    }

    private fun maps(
        e1m1: MapData,
        e1m2: MapData = plainRoom("E1M2"),
    ): Map<String, MapData> = mapOf(
        "E1M1" to e1m1, "E1M2" to e1m2,
        "E1M3" to plainRoom("E1M3"), "E1M9" to plainRoom("E1M9"),
        "E1M4" to plainRoom("E1M4"), "E1M5" to plainRoom("E1M5"),
    )

    private fun session(
        maps: Map<String, MapData>,
        options: SeamCorridorOptions = SeamCorridorOptions(),
    ): SeamHostSession {
        val result = SeamHost.prepareBaked(
            StitchBake.op1OpeningSpec(), maps, options,
        )
        assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
        return (result as SeamHostPrepareResult.Ready).session
    }

    @Test
    fun `low inheritance tall pool segment airlocks synthesized ceiling`() {
        // Inheritance front 48, another chosen segment fronts
        // a standable 128 sector: airlock synthesizes, void
        // ceiling raised to floor + 56, authored low sector
        // untouched, never labelled grafted.
        val s = session(
            maps(segmentedRoom("E1M1", listOf(low48, tall, low55))),
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            s.outcome("SEAM:E1M1>E1M2"),
            s.denialReasons.toString(),
        )
        val corridor = s.corridors.single {
            it.seamId == "SEAM:E1M1>E1M2"
        }
        assertEquals(SeamCrossing.VOID_AIRLOCK, corridor.crossing)
        assertTrue(corridor.synthesizedCeiling)
        assertEquals(56, corridor.airlockCeilingHeight)
        val airlockSector = s.baked.map.sectors[corridor.sectorIndex]
        assertEquals(0, airlockSector.floorHeight)
        assertEquals(56, airlockSector.ceilingHeight)
        assertEquals(
            Simulator.PLAYER_HEIGHT,
            airlockSector.ceilingHeight - airlockSector.floorHeight,
        )
        // Flats/light still inherited from the low front.
        assertEquals("LOWFLOOR", airlockSector.floorFlat)
        assertEquals("LOWCEIL", airlockSector.ceilingFlat)
        assertEquals(144, airlockSector.lightLevel)
        // Authored inheritance sector unchanged in the lump.
        val authored = s.baked.map.sectors[corridor.srcSector]
        assertEquals(48, authored.ceilingHeight - authored.floorHeight)
        assertTrue(
            s.baked.notes.any {
                it.contains("void airlock (host-assisted, NOT grafted)") &&
                    it.contains("synthesized ceiling raised 48->56") &&
                    it.contains("still NOT GRAFTED")
            },
            s.baked.notes.toString(),
        )
    }

    @Test
    fun `all pool sectors 48 to 55 deny host fallback exact max`() {
        // Final-4 shape: every chosen front below player
        // height (min 48, max 55). Synthesized ceiling must
        // not manufacture trigger reachability.
        val s = session(
            maps(
                segmentedRoom("E1M1", listOf(low48, low55, low48)),
                segmentedRoom("E1M2", listOf(low55, low48, low55)),
            ),
        )
        assertEquals(SeamHostMode.HOST_DRIVEN_FALLBACK, s.mode)
        assertTrue(s.corridors.isEmpty())
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            s.outcome("SEAM:E1M1>E1M2"),
        )
        assertTrue(
            s.denialReasons.any {
                it.contains("airlock headroom sector trigger/front unit") &&
                    it.contains("max 55 (min 48)") &&
                    it.contains("never trigger reachability") &&
                    it.contains("never GREEN/GRAFTED")
            },
            s.denialReasons.toString(),
        )
    }

    @Test
    fun `pool max exactly 56 airlocks 55 alone denies`() {
        val fits = session(
            maps(segmentedRoom("E1M1", listOf(low48, exact56, low48))),
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            fits.outcome("SEAM:E1M1>E1M2"),
            fits.denialReasons.toString(),
        )
        val denied = session(
            maps(
                segmentedRoom("E1M1", listOf(low55, low55, low55)),
                segmentedRoom("E1M2", listOf(low55, low55, low55)),
            ),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            denied.outcome("SEAM:E1M1>E1M2"),
        )
        assertTrue(denied.corridors.isEmpty())
    }

    @Test
    fun `minClearance binds synthesized ceiling and pool proof`() {
        // Raised ceiling follows the option, not a hard 56.
        val raised = session(
            maps(segmentedRoom("E1M1", listOf(low48, tall, low48))),
            SeamCorridorOptions(minClearance = 64),
        )
        val corridor = raised.corridors.single {
            it.seamId == "SEAM:E1M1>E1M2"
        }
        assertTrue(corridor.synthesizedCeiling)
        assertEquals(64, corridor.airlockCeilingHeight)
        // Pool max 56 no longer proves standability at 64.
        val denied = session(
            maps(
                segmentedRoom("E1M1", listOf(low48, exact56, low48)),
                segmentedRoom("E1M2", listOf(low48, exact56, low48)),
            ),
            SeamCorridorOptions(minClearance = 64),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            denied.outcome("SEAM:E1M1>E1M2"),
        )
        assertTrue(
            denied.denialReasons.any {
                it.contains("max 56") && it.contains("minClearance 64")
            },
            denied.denialReasons.toString(),
        )
    }

    @Test
    fun `synthesized ceiling beyond int16 denies closed`() {
        // Inheritance floor 32712 + 56 = 32768 > int16 max,
        // even though a tall pool segment proves the trigger.
        val s = session(
            maps(segmentedRoom("E1M1", listOf(highLow, tall, low48))),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            s.outcome("SEAM:E1M1>E1M2"),
            s.denialReasons.toString(),
        )
        assertTrue(
            s.corridors.none { it.seamId == "SEAM:E1M1>E1M2" },
        )
        assertTrue(
            s.denialReasons.any {
                it.contains("synthesized airlock ceiling 32768") &&
                    it.contains("exceeds int16")
            },
            s.denialReasons.toString(),
        )
    }

    @Test
    fun `sector11 each trigger sector standable or denies`() {
        // Each sector-11 trigger sector is its own trigger
        // unit (R35 gate preserved): one tall sector does
        // not rescue a low one the host can also fire on.
        val denied = session(
            maps(
                sector11Room("E1M1", 48, 128),
                sector11Room("E1M2", 128, 55),
            ),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            denied.outcome("SEAM:E1M1>E1M2"),
            denied.denialReasons.toString(),
        )
        assertTrue(denied.corridors.isEmpty())
        assertTrue(
            denied.denialReasons.any {
                it.contains("headroom sector trigger") &&
                    it.contains("max 48")
            },
            denied.denialReasons.toString(),
        )
        // Both trigger sectors standable: airlocks, and the
        // inherited ceiling already fits (no synthesis).
        val s = session(maps(sector11Room("E1M1", 128, 96)))
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            s.outcome("SEAM:E1M1>E1M2"),
            s.denialReasons.toString(),
        )
        val corridor = s.corridors.single {
            it.seamId == "SEAM:E1M1>E1M2"
        }
        assertEquals(2, corridor.triggerSectors.size)
        assertFalse(corridor.synthesizedCeiling)
        assertNull(corridor.airlockCeilingHeight)
    }

    @Test
    fun `secret front still denies despite tall pool`() {
        // Existence headroom proof must not smuggle a secret
        // front sector past the per-sector secret gate.
        val s = session(
            maps(
                segmentedRoom("E1M1", listOf(secret, tall, low48)),
                segmentedRoom("E1M2", listOf(secret, tall, low48)),
            ),
        )
        assertEquals(
            SeamCrossing.HOST_DRIVEN_FALLBACK,
            s.outcome("SEAM:E1M1>E1M2"),
        )
        assertTrue(s.corridors.isEmpty())
        assertTrue(
            s.denialReasons.any { it.contains("is secret") },
            s.denialReasons.toString(),
        )
        // Tall inheritance airlock synthesizes nothing.
        val plain = session(
            maps(segmentedRoom("E1M1", listOf(tall, low48, low55))),
        )
        val corridor = plain.corridors.single {
            it.seamId == "SEAM:E1M1>E1M2"
        }
        assertFalse(corridor.synthesizedCeiling)
        assertNull(corridor.airlockCeilingHeight)
        assertEquals(
            128,
            plain.baked.map.sectors[corridor.sectorIndex].ceilingHeight,
        )
    }

    @Test
    fun `dynamic mover shapes deny host fallback unproven`() {
        // R39: a low trigger unit fronting a sector a mover
        // could raise/lower to standable at trigger time is
        // NOT proof. Manual door (special 1, back sector
        // low48, tall neighbours would open it past 56),
        // locked door (special 26, key gating unproven),
        // and tagged SR lift (special 62, tag 77 on both
        // low sectors) all deny whole: activation
        // reachability, competing movers, neighbour
        // dynamics, and latch/timing are not lump-proven
        // here, so the seam stays host-driven fallback,
        // never GREEN/GRAFTED, no airlock synthesized.
        for (mover in listOf(1 to 0, 26 to 0, 62 to 77)) {
            val s = session(
                maps(
                    segmentedRoom(
                        "E1M1", listOf(low48, low55, low48),
                        mover = mover,
                    ),
                    segmentedRoom(
                        "E1M2", listOf(low55, low48, low55),
                        mover = mover,
                    ),
                ),
            )
            assertEquals(
                SeamCrossing.HOST_DRIVEN_FALLBACK,
                s.outcome("SEAM:E1M1>E1M2"),
                "mover $mover: ${s.denialReasons}",
            )
            assertTrue(
                s.corridors.none {
                    it.seamId == "SEAM:E1M1>E1M2"
                },
                "mover $mover synthesized a corridor",
            )
            assertTrue(
                s.denialReasons.any {
                    it.contains("airlock headroom") &&
                        it.contains("never trigger reachability") &&
                        it.contains("never GREEN/GRAFTED")
                },
                "mover $mover: ${s.denialReasons}",
            )
        }
    }

    @Test
    fun `adjacent switch alcove airlocks never grafted`() {
        // R77 final-4 shape: front headroom 32 static,
        // neighbour 128, depth 16 (+ radius 16 <= 48).
        val s = session(maps(alcoveRoom("E1M1")))
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            s.outcome("SEAM:E1M1>E1M2"),
            s.denialReasons.toString(),
        )
        val corridor = s.corridors.single {
            it.seamId == "SEAM:E1M1>E1M2"
        }
        assertEquals(SeamCrossing.VOID_AIRLOCK, corridor.crossing)
        assertTrue(corridor.synthesizedCeiling)
        // Teleport-tagged neighbour (landing sector) is not
        // a competing mover.
        val teleport = session(
            maps(
                alcoveRoom(
                    "E1M1", neighbourTag = 28, taggedSpecial = 97,
                ),
            ),
        )
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            teleport.outcome("SEAM:E1M1>E1M2"),
            teleport.denialReasons.toString(),
        )
    }

    @Test
    fun `adjacent alcove obligations deny independently`() {
        val denied = listOf(
            alcoveRoom("E1M1", depth = 33),
            alcoveRoom("E1M1", special = 52),
            alcoveRoom("E1M1", neighbourCeiling = 55),
            alcoveRoom("E1M1", neighbourSpecial = 9),
            alcoveRoom("E1M1", openingFlags = 5),
            alcoveRoom("E1M1", alcoveTag = 7),
            alcoveRoom(
                "E1M1", neighbourTag = 28, taggedSpecial = 62,
            ),
        )
        for (room in denied) {
            val s = session(maps(room, alcoveRoom("E1M2")))
            assertEquals(
                SeamCrossing.HOST_DRIVEN_FALLBACK,
                s.outcome("SEAM:E1M1>E1M2"),
                s.denialReasons.toString(),
            )
            assertTrue(
                s.corridors.none { it.seamId == "SEAM:E1M1>E1M2" },
            )
        }
        // Depth boundary 32 + radius 16 == host proximity 48.
        val boundary = session(maps(alcoveRoom("E1M1", depth = 32)))
        assertEquals(
            SeamCrossing.VOID_AIRLOCK,
            boundary.outcome("SEAM:E1M1>E1M2"),
            boundary.denialReasons.toString(),
        )
    }
}
