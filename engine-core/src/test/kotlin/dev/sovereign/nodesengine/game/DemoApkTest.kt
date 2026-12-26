package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** UltraDooM demo APK WO-D1..D5 core proofs. */
class DemoApkTest {
    private fun demoShell() = GameStateMachine(
        FrontDoorConfig(flavor = BuildFlavor.PERSONAL, demo = true))

    @Test fun `manifest parses and verifies fail-closed`() {
        val wad = byteArrayOf(1, 2, 3); val sntc = byteArrayOf(4, 5)
        val json = """{"pack":"demo","map":"E1M1","skill":2,"seed":42,
          "attractTics":1244,"attractFinalHash":"abc",
          "files":[{"name":"demo.wad","sha256":"${PackManifest.sha256Hex(wad)}"},
                   {"name":"attract.sntc","sha256":"${PackManifest.sha256Hex(sntc)}"}]}"""
        val m = (PackManifest.parse(json) as PackManifest.Result.Ok).manifest
        assertEquals("E1M1", m.map)
        assertNull(m.verify(mapOf("demo.wad" to wad, "attract.sntc" to sntc)))
        assertNotNull(m.verify(mapOf("demo.wad" to wad))) // missing = fail
        assertNotNull(m.verify(mapOf(
            "demo.wad" to byteArrayOf(9), "attract.sntc" to sntc))) // hash = fail
        assertTrue(PackManifest.parse("{}") is PackManifest.Result.Err)
    }

    @Test fun `splash title menu new game skill flow by touch`() {
        val shell = demoShell()
        assertEquals(GamePhase.SPLASH, shell.phase)
        repeat(UltraDooM.SPLASH_TICS) { shell.tickTitle() }
        assertEquals(GamePhase.TITLE, shell.phase)
        assertTrue(shell.onTouchTap(160, 100))
        assertEquals(GamePhase.MAIN_MENU, shell.phase)
        assertEquals(
            listOf("NEW GAME", "MEGADOOM", "LOAD GAME", "SAVE GAME", "SETTINGS", "DEMO", "QUIT"),
            shell.mainMenuItems)
        // SAVE with no game: toast, never dead.
        assertTrue(shell.onTouchTap(160, MenuGeometry.rowY(3) + 4))
        assertEquals("NO GAME IN PROGRESS", shell.toast)
        assertEquals(GamePhase.MAIN_MENU, shell.phase)
        assertTrue(shell.onTouchTap(160, MenuGeometry.rowY(0) + 4))
        assertEquals(GamePhase.SKILL_SELECT, shell.phase)
        assertTrue(shell.onTouchTap(160, MenuGeometry.rowY(1) + 4))
        assertEquals(GamePhase.PLAYING, shell.phase)
        assertEquals(2, shell.config.skill)
    }

    @Test fun `load save settings demo quit events`() {
        val shell = demoShell()
        shell.onAction(MenuAction.ANY_KEY) // splash -> title
        shell.onAction(MenuAction.ANY_KEY) // title -> menu
        shell.slotOccupied = listOf(true, false, false, false)
        shell.onTouchTap(160, MenuGeometry.rowY(2) + 4) // LOAD
        assertEquals(GamePhase.LOAD_MENU, shell.phase)
        shell.onTouchTap(160, MenuGeometry.rowY(1) + 4) // empty slot
        assertEquals("EMPTY SLOT", shell.toast)
        shell.onTouchTap(160, MenuGeometry.rowY(0) + 4) // quicksave slot
        assertEquals(listOf(ShellEvent.LoadSlot(-1)), shell.pollEvents())
        shell.onAction(MenuAction.BACK)
        shell.hasGame = true
        shell.onTouchTap(160, MenuGeometry.rowY(3) + 4) // SAVE
        assertEquals(GamePhase.SAVE_MENU, shell.phase)
        shell.onTouchTap(160, MenuGeometry.rowY(2) + 4)
        assertEquals(listOf(ShellEvent.SaveSlot(1)), shell.pollEvents())
        shell.onTouchTap(160, MenuGeometry.rowY(4) + 4) // SETTINGS
        assertEquals(GamePhase.SETTINGS, shell.phase)
        shell.onAction(MenuAction.RIGHT)
        val ev = shell.pollEvents()
        assertTrue(ev.single() is ShellEvent.SettingsChanged)
        assertEquals(0.9, shell.demoSettings.musicVolume, 0.001)
        shell.onAction(MenuAction.BACK)
        shell.onTouchTap(160, MenuGeometry.rowY(5) + 4) // DEMO
        assertEquals(GamePhase.ATTRACT, shell.phase)
        assertEquals(listOf(ShellEvent.StartAttract), shell.pollEvents())
        shell.onAction(MenuAction.ANY_KEY) // attract -> title
        shell.onAction(MenuAction.ANY_KEY) // title -> menu
        shell.onTouchTap(160, MenuGeometry.rowY(6) + 4) // QUIT
        assertEquals(GamePhase.QUIT_CONFIRM, shell.phase)
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(listOf(ShellEvent.QuitApp), shell.pollEvents())
    }

    @Test fun `pause menu and settings adjust clamps`() {
        val shell = demoShell()
        shell.onAction(MenuAction.ANY_KEY); shell.onAction(MenuAction.ANY_KEY)
        shell.onTouchTap(160, MenuGeometry.rowY(0) + 4)
        shell.onTouchTap(160, MenuGeometry.rowY(2) + 4)
        assertEquals(GamePhase.PLAYING, shell.phase)
        shell.onAction(MenuAction.PAUSE)
        assertEquals(GamePhase.PAUSED, shell.phase)
        shell.onTouchTap(160, MenuGeometry.rowY(0) + 4) // RESUME
        assertEquals(GamePhase.PLAYING, shell.phase)
        val s = DemoSettings(musicVolume = 1.0, skill = 5, touchOpacity = 0.2)
        assertEquals(1.0, s.adjust(0, 1).musicVolume, 0.001)
        assertEquals(5, s.adjust(3, 1).skill)
        assertEquals(0.2, s.adjust(4, -1).touchOpacity, 0.001)
        assertEquals("RETRO", DemoSettings(displayMode = "NATIVE").adjust(2, 1).displayMode)
    }

    @Test fun `attract playback deterministic and menu geometry`() {
        val cmds = listOf(TicCmd(50, 0, 0, 0), TicCmd(0, 0, 100, TicCmd.BUTTON_FIRE))
        val pb = AttractPlayback.fromStream(TicStream.encode(42, cmds, skill = 2))!!
        assertEquals(42, pb.seed); assertEquals(2, pb.skill)
        assertEquals(cmds[0], pb.next()); assertEquals(cmds[1], pb.next())
        assertTrue(pb.finished)
        assertEquals(2, MenuGeometry.hitRow(160, MenuGeometry.rowY(2) + 4, 6))
        assertEquals(-1, MenuGeometry.hitRow(10, MenuGeometry.rowY(2) + 4, 6))
        assertNull(AttractPlayback.fromStream(byteArrayOf(1, 2, 3)))
    }
}
