package dev.sovereign.nodesengine.audio

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CombatRole
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.WeaponId
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Lane03 round 3: Director/boss host feed into MusicDeck.
 * Synthetic names/fixtures only — no music/WAD payload.
 * Contract: Hodges default; classic metal punches in on heavy
 * Director waves (HARD) and boss fights (BOSS: authored BOSS-role
 * monster awake, Icon spawner live, or named elite latched);
 * deterministic, cosmetic only (playsim hash untouched).
 */
class MusicBossFeedTest {

    private class FakeStream : StreamDeckPlayer {
        val starts = mutableListOf<Pair<String, Boolean>>()
        var lastGain = -1.0
        override var lumpName: String? = null; private set
        override val playing: Boolean get() = lumpName != null
        override fun start(lump: String, loop: Boolean): Boolean {
            starts += lump to loop; lumpName = lump; return true
        }
        override fun stop() { lumpName = null }
        override fun setGain(gain: Double) { lastGain = gain }
        override fun setPaused(paused: Boolean) {}
    }

    private class FakeClassic : ClassicDeckSink {
        val starts = mutableListOf<Pair<String, Boolean>>()
        override fun start(lump: String, loop: Boolean): Boolean {
            starts += lump to loop; return true
        }
        override fun stop() {}
    }

    private fun router(
        ceiling: MusicTier = MusicTier.BOSS,
    ): DeckRouter {
        val r = DeckRouter(FakeStream(), FakeClassic())
        r.setOutput(muted = false, paused = false, musicVolume = 1.0)
        r.onMapStart(
            DeckAssignment("E1M1", "D_PSX01", "D_E1M1",
                ceilingTier = ceiling),
            hodgesAvailable = true, classicAvailable = true)
        return r
    }

    private fun run(r: DeckRouter, fromTic: Int, tics: Int,
                    awake: Int = 0, boss: Boolean = false): DeckFrame {
        var f = r.onTic(fromTic, awake, boss)
        repeat(tics - 1) { f = r.onTic(fromTic + 1 + it, awake, boss) }
        return f
    }

    @Test fun lightWaveKeepsHodgesDefault() {
        val r = router()
        run(r, 1, 50)
        r.onDirectorWave(spawned = 3, tic = 51)
        // Light wave + its 3 awake: score 30 < enter 60, no punch.
        val f = run(r, 51, 120, awake = 3)
        assertEquals(MusicTier.NORMAL, f.tier)
        assertEquals(80, f.mixPermille)
        assertTrue(f.gainA > 0.99 && f.gainB < 0.14,
            "Hodges default lost: A=${f.gainA} B=${f.gainB}")
    }

    @Test fun heavyWavePunchesClassicInImmediately() {
        val r = router()
        run(r, 1, 50)
        r.onDirectorWave(
            spawned = IntensityTracker.HEAVY_WAVE_SPAWNED, tic = 51)
        // Immediate: first sample after the wave is already HARD,
        // before any sustain window could elapse.
        assertEquals(MusicTier.HARD, r.onTic(51, awakeCount = 6).tier)
        val f = run(r, 52, 60, awake = 6)
        assertEquals(920, f.mixPermille)
        assertTrue(f.gainB > 0.99 && f.gainA < 0.14)
    }

    @Test fun tranchesSumToHeavyOnlyInsideWindow() {
        val summed = router()
        run(summed, 1, 50)
        summed.onDirectorWave(spawned = 3, tic = 51)
        summed.onDirectorWave(spawned = 3, tic = 60) // same window
        assertEquals(MusicTier.HARD, summed.onTic(60, 6).tier)

        val spaced = router()
        run(spaced, 1, 50)
        spaced.onDirectorWave(spawned = 3, tic = 51)
        run(spaced, 51, 40, awake = 3) // window (35) expires
        spaced.onDirectorWave(spawned = 3, tic = 91)
        val f = run(spaced, 91, 60, awake = 3)
        assertEquals(MusicTier.NORMAL, f.tier)
    }

    @Test fun namedEliteLatchesBossUntilSlainThenReleases() {
        val r = router()
        run(r, 1, 50)
        r.onNamedEliteSpawned()
        assertEquals(MusicTier.BOSS, r.onTic(51, awakeCount = 1).tier)
        val held = run(r, 52, 120, awake = 1)
        assertEquals(980, held.mixPermille)
        assertTrue(held.gainB > 0.99 && held.gainA < 0.04)
        r.onNamedEliteSlain()
        // Boss-exit hysteresis, then back to the Hodges default.
        val released = run(r, 200, 400, awake = 0)
        assertEquals(MusicTier.NORMAL, released.tier)
        assertEquals(80, released.mixPermille)
    }

    @Test fun eliteLatchIsCountedNotBoolean() {
        val r = router()
        run(r, 1, 20)
        r.onNamedEliteSpawned(); r.onNamedEliteSpawned()
        r.onNamedEliteSlain() // one still standing
        assertEquals(MusicTier.BOSS, run(r, 21, 30, awake = 1).tier)
        r.onNamedEliteSlain(); r.onNamedEliteSlain() // floor at 0
        assertEquals(MusicTier.NORMAL, run(r, 100, 400).tier)
    }

    @Test fun mapStartClearsBossLatchAndPendingWave() {
        val r = router()
        r.onNamedEliteSpawned()
        r.onDirectorWave(spawned = 12, tic = 1)
        r.onMapStart(DeckAssignment("E1M2", "D_PSX02", "D_E1M2"),
            hodgesAvailable = true, classicAvailable = true)
        val f = run(r, 2, 120)
        assertEquals(MusicTier.NORMAL, f.tier)
        assertEquals(80, f.mixPermille)
    }

    @Test fun bossFeedRespectsAssignmentCeiling() {
        val r = router(ceiling = MusicTier.HARD)
        run(r, 1, 20)
        r.onNamedEliteSpawned()
        assertEquals(MusicTier.HARD, run(r, 21, 60, awake = 1).tier)
    }

    @Test fun feedSequenceIsDeterministic() {
        fun sequence(): List<DeckFrame> {
            val r = router()
            val frames = mutableListOf<DeckFrame>()
            for (tic in 1..600) {
                when (tic) {
                    50 -> r.onDirectorWave(spawned = 2, tic = tic)
                    120 -> r.onDirectorWave(spawned = 7, tic = tic)
                    300 -> r.onNamedEliteSpawned()
                    450 -> r.onNamedEliteSlain()
                }
                if (tic % 17 == 0) r.onPain(tic)
                if (tic % 23 == 0) r.onKill(tic)
                frames += r.onTic(tic, awakeCount = tic % 9)
            }
            return frames
        }
        assertEquals(sequence(), sequence())
    }

    // ---- sim-derived host feed -----------------------------------

    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(ThingDefinition(
            ThingId(3004), "Zombieman", 20, 8, 20,
            setOf(CombatRole.FODDER), directorCost = 10,
            monster = true, painChance = 200,
            attackKind = AttackKind.HITSCAN, missileDamage = 15,
            solid = true))
        r.things.register(ThingDefinition(
            ThingId(16), "Cyberdemon", 4000, 16, 40,
            setOf(CombatRole.BOSS, CombatRole.ARTILLERY),
            directorCost = 600, monster = true, painChance = 20,
            attackKind = AttackKind.PROJECTILE, missileDamage = 160,
            solid = true))
        r.things.register(ThingDefinition(
            ThingId(88), "Boss Brain", 250, 0, 16,
            setOf(CombatRole.BOSS, CombatRole.SUMMONER),
            monster = true, attackKind = AttackKind.ICON_SPAWN))
        r.weapons.register(WeaponDefinition(
            WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(
            WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS,
            1, 1, 15, 0, 14))
        return r
    }

    private fun simWith(vararg things: IntArray): Simulator {
        val wadBytes = SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0,
            extraThings = things.toList())
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), 42, skill = 3)
    }

    private fun engine(): AudioEngine {
        val wad = (WadParser.parse(SyntheticWad.build(
            lumps = listOf("D_E1M1" to byteArrayOf(0))))
            as WadResult.Ok).wad
        return AudioEngine(wad)
    }

    @Test fun authoredBossAwakeDrivesBossTierDormantDoesNot() {
        val sim = simWith(
            intArrayOf(96, 0, 180, 3004, 7),
            intArrayOf(160, 0, 180, 16, 7))
        val audio = engine()
        // Dormant boss on the map: Hodges default, not boss tier.
        assertFalse(audio.bossActiveIn(sim))
        assertEquals(0, audio.awakeCountIn(sim))
        val boss = sim.things.first { it.type == 16 }
        boss.phase = Simulator.ThingPhase.CHASE
        assertTrue(audio.bossActiveIn(sim))
        assertEquals(1, audio.awakeCountIn(sim))
        boss.phase = Simulator.ThingPhase.DEAD
        assertFalse(audio.bossActiveIn(sim))
    }

    @Test fun iconSpawnerIsBossTierWhileAlive() {
        val sim = simWith(intArrayOf(160, 0, 180, 88, 7))
        val audio = engine()
        // Icon never chases; live spawner alone is the finale signal.
        assertTrue(audio.bossActiveIn(sim))
        sim.things.first { it.type == 88 }.phase =
            Simulator.ThingPhase.DEAD
        assertFalse(audio.bossActiveIn(sim))
    }

    @Test fun deckFeedLeavesPlaysimHashUntouched() {
        fun run(withFeed: Boolean): String {
            val sim = simWith(
                intArrayOf(96, 0, 180, 3004, 7),
                intArrayOf(160, 0, 180, 16, 7))
            val audio = if (withFeed) engine().also {
                it.attachStreamDeck(FakeStream())
                it.startDeckMap(
                    DeckAssignment("E1M1", "D_PSX01", "D_E1M1"),
                    hodgesAvailable = true, classicAvailable = true)
            } else null
            repeat(350) { tic ->
                sim.tick(if (tic < 100) TicCmd(forward = 25)
                         else TicCmd.EMPTY)
                audio?.consumeSimEvents(sim)
                audio?.deckOnTic(sim)
            }
            return sim.stateHash()
        }
        assertEquals(run(false), run(true),
            "boss/heavy music feed changed playsim state")
    }
}
