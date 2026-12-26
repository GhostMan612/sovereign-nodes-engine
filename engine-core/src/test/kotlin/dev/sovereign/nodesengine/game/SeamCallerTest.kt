package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CombatRole
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.PickupKind
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.WeaponId
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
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
 * Menu/campaign seam caller + cluster-exit advance (Round 18
 * lane 01): routing to the prepared stitch, fail-closed single-map
 * fallback, exactly-once cluster exit through the existing
 * campaign advance, and SNSV save isolation untouched. Synthetic
 * fixture only; no authored data, no WAD payload.
 */
class SeamCallerTest {

    private val op1Opening = listOf("E1M1", "E1M2", "E1M3")

    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(
            ThingDefinition(
                ThingId(3004), "Zombieman", 20, 8, 20, setOf(CombatRole.FODDER),
                directorCost = 10, monster = true, painChance = 200,
                attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true,
            ),
        )
        r.things.register(
            ThingDefinition(
                ThingId(2001), "Shotgun", 1, 0, 20, emptySet(),
                pickupKind = PickupKind.WEAPON, pickupAmount = 8,
                pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun",
            ),
        )
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        r.linedefSpecials.register(
            LinedefSpecial(11, "Exit", trigger = SpecialTrigger.USE, kind = SpecialKind.EXIT_NORMAL, repeatable = false, tagged = false),
        )
        return r
    }

    /** Simulator over the synthetic E1M1 room; the shell binds it
     *  as the cluster lump by name, exactly as the host binds the
     *  merged lump (OP1-E1M1-E1M3) on a real pack. */
    private fun sim(secretExit: Boolean = false): Simulator {
        val wad = (WadParser.parse(
            SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0),
        ) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), 42, skill = 3).also { simulator ->
            if (secretExit) {
                // secretExit is playsim-owned (private set); enter
                // it through the snapshot contract, as a save taken
                // on the secret-exit tic would restore it.
                simulator.restore(
                    simulator.snapshot().copy(
                        levelComplete = true, secretExit = true,
                    ),
                )
            }
        }
    }

    private fun shellInCluster(secretExit: Boolean = false): Pair<GameStateMachine, Simulator> {
        val shell = GameStateMachine()
        assertTrue(shell.beginCluster(op1Opening, "E1M1"))
        return shell to sim(secretExit)
    }

    @Test
    fun `caller routes to stitch when prepared at first origin`() {
        val route = SeamCaller.routeStart(CampaignPosition(0, 0), op1Opening)
        assertEquals(SeamCaller.StartRoute.Stitch(op1Opening), route)
        // Later cluster in the same chapter routes the same way.
        assertEquals(
            SeamCaller.StartRoute.Stitch(listOf("E1M4", "E1M5")),
            SeamCaller.routeStart(CampaignPosition(0, 3), listOf("E1M4", "E1M5")),
        )
    }

    @Test
    fun `caller falls back to single map when not prepared or mismatched`() {
        // Not prepared: never blocks play.
        val unprepared = SeamCaller.routeStart(CampaignPosition(0, 0), null)
        assertTrue(unprepared is SeamCaller.StartRoute.SingleMap)
        assertEquals("E1M1", (unprepared as SeamCaller.StartRoute.SingleMap).mapName)
        assertTrue(
            SeamCaller.routeStart(CampaignPosition(0, 0), emptyList())
                is SeamCaller.StartRoute.SingleMap,
        )
        // Prepared cluster does not start at this position.
        val wrongChapter = SeamCaller.routeStart(CampaignPosition(1, 0), op1Opening)
        assertEquals("E2M1", (wrongChapter as SeamCaller.StartRoute.SingleMap).mapName)
        // Mid-cluster position never re-enters the lump from E1M2.
        assertTrue(
            SeamCaller.routeStart(CampaignPosition(0, 1), op1Opening)
                is SeamCaller.StartRoute.SingleMap,
        )
        // Non-consecutive / secret-reaching / duplicate origins refuse.
        assertFalse(SeamCaller.isConsecutiveCluster(
            CampaignPosition(0, 0), listOf("E1M1", "E1M3")))
        assertFalse(SeamCaller.isConsecutiveCluster(
            CampaignPosition(0, 7), listOf("E1M8", "E1M9")))
        assertFalse(SeamCaller.isConsecutiveCluster(
            CampaignPosition(0, 0), listOf("E1M1", "E1M1")))
        assertNull(SeamCaller.clusterExitPosition(
            CampaignPosition(0, 0), listOf("E1M1", "E1M3")))
    }

    @Test
    fun `cluster exit advances past final origin exactly once`() {
        val (shell, simulator) = shellInCluster()
        assertEquals(op1Opening, shell.activeClusterOrigins)
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        // E1M1+E1M2+E1M3 cluster exit lands on E1M4, not E1M2.
        assertEquals("E1M4", shell.position.mapLumpName())
        assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
        assertEquals(GamePhase.INTERMISSION, shell.phase)
        // Intermission is credited to the final origin.
        assertEquals("E1M3", shell.lastIntermission?.mapName)
        assertNull(shell.activeClusterOrigins)

        // Repeated exit event from the same lump: no double advance,
        // no carryover/phase recompute.
        val carryBefore = shell.carryover
        val repeated = shell.onLevelComplete(simulator)
        assertEquals(AdvanceResult.AlreadyAdvanced, repeated)
        assertEquals("E1M4", shell.position.mapLumpName())
        assertEquals(carryBefore, shell.carryover)
        assertEquals(GamePhase.INTERMISSION, shell.phase)
    }

    @Test
    fun `cluster secret exit lands on secret target of final origin`() {
        val (shell, simulator) = shellInCluster(secretExit = true)
        val result = shell.onLevelComplete(simulator)
        assertTrue(result is AdvanceResult.NextMap)
        // E1M3 secret exit -> E1M9 (documented structure), and the
        // secret map then returns to E1M4 on its own exit.
        assertEquals("E1M9", shell.position.mapLumpName())
        val back = CampaignAdvance.advance(shell.position, secretExit = false)
        assertEquals(
            "E1M4",
            (back as AdvanceResult.NextMap).position.mapLumpName(),
        )
    }

    @Test
    fun `next single map exit after cluster advances normally`() {
        val (shell, simulator) = shellInCluster()
        shell.onLevelComplete(simulator)
        assertEquals("E1M4", shell.position.mapLumpName())
        // Host starts E1M4 single-map (endCluster) and it exits:
        // the cluster latch must not swallow a different lump.
        shell.endCluster()
        val next = shell.onLevelComplete(sim())
        assertTrue(next is AdvanceResult.NextMap)
        assertEquals("E1M5", shell.position.mapLumpName())
    }

    @Test
    fun `beginCluster refuses outside campaign position`() {
        val shell = GameStateMachine(position = CampaignPosition(0, 3))
        assertFalse(shell.beginCluster(op1Opening, "OP1-E1M1-E1M3"))
        assertNull(shell.activeClusterOrigins)
        // Exit then keeps the legacy single-step advance.
        val result = shell.onLevelComplete(sim())
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E1M5", shell.position.mapLumpName())
    }

    @Test
    fun `refused re-begin during intermission clears stale exit latch`() {
        // Round 20 latch regression: cluster exit sets the latch;
        // an explicit host re-start of the same lump during
        // intermission (position already E1M4) refuses to bind.
        // The refusal must drop the stale latch, or the re-started
        // lump's exit is swallowed as AlreadyAdvanced and the
        // campaign never advances.
        val (shell, simulator) = shellInCluster()
        shell.onLevelComplete(simulator)
        assertEquals("E1M4", shell.position.mapLumpName())
        assertEquals(GamePhase.INTERMISSION, shell.phase)
        // Latch is live: a repeated exit event is recognised.
        assertEquals(
            AdvanceResult.AlreadyAdvanced,
            shell.onLevelComplete(simulator),
        )
        // Explicit re-start of the same lump at E1M4 refuses.
        assertFalse(shell.beginCluster(op1Opening, "E1M1"))
        assertNull(shell.activeClusterOrigins)
        // Its exit now takes the legacy single-step advance from
        // the campaign position instead of AlreadyAdvanced.
        val result = shell.onLevelComplete(sim())
        assertTrue(result is AdvanceResult.NextMap)
        assertEquals("E1M5", shell.position.mapLumpName())
        assertEquals("E1M4", shell.lastIntermission?.mapName)
        assertEquals(GamePhase.INTERMISSION, shell.phase)
    }

    @Test
    fun `save isolation preserved cluster save round trips SNSV v15`() {
        // Q5: no save-format change. A mid-cluster capture keeps
        // the merged lump name + first-origin position as its
        // routing key and round-trips byte-stable through SNSV.
        assertEquals(15, SaveCodec.VERSION)
        val (shell, simulator) = shellInCluster()
        val save = SaveCodec.capture(simulator, shell)
        assertEquals("E1M1", save.mapName)
        assertEquals(CampaignPosition(0, 0), save.position)
        val decoded = SaveCodec.decode(SaveCodec.encode(save))
        assertTrue(decoded is SaveResult.Ok)
        val restored = (decoded as SaveResult.Ok).save
        assertEquals(save.mapName, restored.mapName)
        assertEquals(save.position, restored.position)
        // Restoring clears any cluster binding until the host
        // proves the lump and rebinds (load routing).
        shell.restoreSave(restored.position, shell.config)
        assertNull(shell.activeClusterOrigins)
        assertTrue(shell.beginCluster(op1Opening, "E1M1"))
    }
}
