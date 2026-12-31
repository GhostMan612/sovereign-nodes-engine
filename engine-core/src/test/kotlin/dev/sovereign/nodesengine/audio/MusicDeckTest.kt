package dev.sovereign.nodesengine.audio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * Proposed home: engine-core/src/test/.../audio/MusicDeckTest.kt
 * Lane07 prototype mirror of TestMain.kt (185 plain-assert checks,
 * run green standalone 18 Dec 2026). Synthetic names only — no
 * music payload in git, ever.
 */
class MusicDeckTest {
    private fun dual(
        floor: MusicTier = MusicTier.NORMAL,
        ceiling: MusicTier = MusicTier.BOSS,
        hodges: Boolean = true, classic: Boolean = true,
        mode: DeckMode = DeckMode.DUAL,
    ): MusicDeckController {
        val c = MusicDeckController(MusicDeckConfig(mode = mode))
        c.onMapStart(
            DeckAssignment("E1M1", "D_PSX01", "D_E1M1", floor, ceiling),
            hodges, classic,
        )
        return c
    }

    private fun run(c: MusicDeckController, tics: Int, s: IntensitySample): DeckFrame {
        var f = c.onTic(s)
        repeat(tics - 1) { f = c.onTic(s) }
        return f
    }

    @Test fun `equal power across fade`() {
        for (m in 0..1000 step 7) {
            val (a, b) = MusicDeckController.gains(m)
            assertTrue(abs(a * a + b * b - 1.0) < 1e-9, "mix $m")
        }
        assertEquals(0.0, MusicDeckController.gains(1000).first)
    }

    @Test fun `exploration is Hodges with classic bleed`() {
        val f = run(dual(), 200, IntensitySample(awakeCount = 1))
        assertEquals(MusicTier.NORMAL, f.tier)
        assertEquals(80, f.mixPermille)
        assertTrue(f.gainA > 0.99 && f.gainB in 0.12..0.13)
    }

    @Test fun `hard wave punches in, hysteresis holds, quiet releases`() {
        val c = dual()
        run(c, 100, IntensitySample())
        assertEquals(MusicTier.NORMAL,
            run(c, 10, IntensitySample(awakeCount = 8)).tier) // spike
        assertEquals(MusicTier.HARD,
            run(c, 60, IntensitySample(awakeCount = 8)).tier) // sustained
        assertEquals(MusicTier.HARD,
            run(c, 200, IntensitySample(awakeCount = 4)).tier) // band
        assertEquals(MusicTier.NORMAL,
            run(c, 300, IntensitySample()).tier) // sustained quiet
    }

    @Test fun `director wave and boss punch immediately`() {
        val c = dual()
        run(c, 50, IntensitySample())
        assertEquals(MusicTier.HARD,
            c.onTic(IntensitySample(directorWave = true)).tier)
        val b = dual()
        run(b, 50, IntensitySample())
        assertEquals(MusicTier.BOSS,
            b.onTic(IntensitySample(bossActive = true)).tier)
        assertEquals(MusicTier.BOSS, run(b, 60, IntensitySample()).tier)
    }

    @Test fun `seam ducks then far threshold punches`() {
        val c = dual()
        run(c, 100, IntensitySample(awakeCount = 8))
        c.onSeamEnter()
        assertEquals(20, run(c, 60, IntensitySample(awakeCount = 8)).mixPermille)
        c.onSeamExit(punchIn = true)
        val f = run(c, 30, IntensitySample())
        assertEquals(MusicTier.HARD, f.tier)
        assertEquals(920, f.mixPermille)
    }

    @Test fun `floor ceiling and missing deck fallback`() {
        assertEquals(MusicTier.BOSS,
            run(dual(floor = MusicTier.BOSS), 50, IntensitySample()).tier)
        assertEquals(MusicTier.NORMAL, run(
            dual(ceiling = MusicTier.NORMAL), 100,
            IntensitySample(awakeCount = 12, directorWave = true)).tier)
        assertEquals(1000,
            run(dual(hodges = false), 100, IntensitySample()).mixPermille)
        assertEquals(0, run(dual(classic = false), 100,
            IntensitySample(awakeCount = 12)).mixPermille)
    }

    @Test fun `id24 routing reset and no restart`() {
        val c = dual()
        assertEquals(
            listOf(DeckCommand.StartDeck(DeckId.HODGES_A, "D_PSX07", true)),
            c.onId24MusicLine("D_PSX07", true, false))
        assertTrue(c.onId24MusicLine("D_PSX07", true, false).isEmpty())
        assertEquals(
            listOf(DeckCommand.StartDeck(DeckId.CLASSIC_B, "D_E1M5", false)),
            c.onId24MusicLine("D_E1M5", false, false))
        assertEquals(2, c.onId24MusicLine(null, true, true).size)
        // Reset restored assignment lumps; same-lump map change
        // continues both decks (E4 reuse), new lumps restart both.
        // (Integrator fix 18 Dec: mirror asserted isNotEmpty here,
        // contradicting harness section 2 + reset semantics.)
        assertTrue(c.onMapStart(
            DeckAssignment("E4M2", "D_PSX01", "D_E1M1"), true, true).isEmpty())
        assertEquals(2, c.onMapStart(
            DeckAssignment("E1M2", "D_PSX02", "D_E1M2"), true, true).size)
    }

    @Test fun `classic mode inert and replay deterministic`() {
        val c = dual(mode = DeckMode.CLASSIC_ONLY)
        c.onSeamEnter()
        val f = run(c, 100, IntensitySample())
        assertEquals(1000, f.mixPermille)
        assertEquals(0.0, f.gainA)

        fun script(): List<DeckFrame> {
            val d = dual()
            return (0 until 700).map { t ->
                if (t == 200) d.onSeamEnter()
                if (t == 260) d.onSeamExit(punchIn = true)
                d.onTic(IntensitySample(
                    awakeCount = (t / 70) % 9,
                    painEventsLastSecond = t % 3,
                    killsLastSecond = (t / 35) % 4,
                    directorWave = t == 300,
                    bossActive = t in 500..560,
                ))
            }
        }
        assertEquals(script(), script())
    }
}
