package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.audio.AudioEngine
import dev.sovereign.nodesengine.audio.AudioSettings
import dev.sovereign.nodesengine.audio.MusicBankKind
import dev.sovereign.nodesengine.audio.MusicCatalog
import dev.sovereign.nodesengine.game.Automap
import dev.sovereign.nodesengine.game.AutomapState
import dev.sovereign.nodesengine.core.Id24Lumps
import dev.sovereign.nodesengine.game.Hud
import dev.sovereign.nodesengine.game.PaletteShift
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.awt.Dimension
import java.awt.Graphics as AwtGraphics
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * Desktop dev viewer (M2-7): tools-wad view <wad> <map>
 * AWT/Swing in tools only; engine-core stays dependency-free.
 * WASD/arrows move+strafe, Q/E or Left/Right turn, F use, Space/Ctrl
 * fire, 1-7 weapon select, Shift = run. Labeled dev-tool, not a product surface.
 * UNVERIFIED on the build VM (headless); laptop leg for Glenn.
 */
fun viewMain(args: Array<String>) {
    if (args.size < 3) {
        println("usage: tools-wad view <file.wad> <map>")
        return
    }
    val wadBytes = File(args[1]).readBytes()
    val wad = when (val r = WadParser.parse(wadBytes)) {
        is WadResult.Err -> { println("ERROR: ${r.error}"); return }
        is WadResult.Ok -> r.wad
    }
    val map = when (val r = MapLoader.load(wad, args[2])) {
        is MapResult.Err -> { println("ERROR: ${r.error}"); return }
        is MapResult.Ok -> r.map
    }
    val graphics = Graphics(wad)
    // R75: same UMAPINFO wiring as Walk/EngineHost (strict sim;
    // sky applied at frame composition, playsim inert).
    val regs = Walk.registries()
    Id24Lumps.loadInto(wad, regs)
    val sim = Simulator(map, regs, seed = 42,
        umapInfo = regs.id24.umapInfo?.mapNamed(args[2]))
    // M5 desktop sound (optional): javax.sound line if available,
    // M toggles mute. Headless/no-device = silent, never fatal.
    val audio = AudioEngine(wad)
    MusicCatalog.lumpForMap(args[2])?.let { audio.startMusic(wad, it) }
    val soundLine = runCatching {
        val format = javax.sound.sampled.AudioFormat(
            audio.sampleRate.toFloat(), 16, 2, true, false)
        javax.sound.sampled.AudioSystem.getSourceDataLine(format).apply {
            open(format, audio.sampleRate); start()
        }
    }.getOrNull()
    var muted = false
    var oplBank = false // M6: O key toggles B/OPL music bank
    val keys = mutableSetOf<Int>()
    val automapState = AutomapState()
    var showAutomap = false
    var paused = false

    SwingUtilities.invokeLater {
        val image = BufferedImage(Renderer.WIDTH, Renderer.HEIGHT, BufferedImage.TYPE_INT_RGB)
        val panel = object : JPanel() {
            override fun getPreferredSize() = Dimension(Renderer.WIDTH * 3, Renderer.HEIGHT * 3)
            override fun paintComponent(g: AwtGraphics) {
                super.paintComponent(g)
                g.drawImage(image, 0, 0, width, height, null)
            }
        }
        val frame = JFrame("Sovereign Nodes Engine — dev viewer (${args[2]}) WASD move, Q/E turn, F use, Space fire, 1-7 weapons, Tab automap, P pause, M mute")
        frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
        frame.add(panel)
        frame.pack()
        frame.isVisible = true
        panel.isFocusable = true
        panel.requestFocusInWindow()
        panel.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                keys += e.keyCode
                when (e.keyCode) {
                    KeyEvent.VK_TAB -> showAutomap = !showAutomap
                    KeyEvent.VK_P, KeyEvent.VK_ESCAPE -> paused = !paused
                    KeyEvent.VK_EQUALS -> automapState.zoomIn()
                    KeyEvent.VK_MINUS -> automapState.zoomOut()
                    KeyEvent.VK_G -> automapState.grid = !automapState.grid
                    KeyEvent.VK_M -> muted = !muted
                    KeyEvent.VK_O -> oplBank = !oplBank // M6 B/OPL toggle
                }
            }
            override fun keyReleased(e: KeyEvent) { keys -= e.keyCode }
        })
        // 35 tics/sec simulation, repaint each tic.
        Timer(1000 / Simulator.TICS_PER_SECOND) {
            val run = KeyEvent.VK_SHIFT in keys
            val forward = when {
                KeyEvent.VK_W in keys || KeyEvent.VK_UP in keys -> if (run) 50 else 25
                KeyEvent.VK_S in keys || KeyEvent.VK_DOWN in keys -> if (run) -50 else -25
                else -> 0
            }
            val side = when {
                KeyEvent.VK_D in keys -> if (run) 40 else 24
                KeyEvent.VK_A in keys -> if (run) -40 else -24
                else -> 0
            }
            val turn = when {
                KeyEvent.VK_Q in keys || KeyEvent.VK_LEFT in keys -> 300
                KeyEvent.VK_E in keys || KeyEvent.VK_RIGHT in keys -> -300
                else -> 0
            }
            var buttons = 0
            if (KeyEvent.VK_F in keys) buttons = buttons or TicCmd.BUTTON_USE
            if (KeyEvent.VK_SPACE in keys || KeyEvent.VK_CONTROL in keys) {
                buttons = buttons or TicCmd.BUTTON_FIRE
            }
            for (slot in 1..7) {
                if (KeyEvent.VK_0 + slot in keys) buttons = buttons or TicCmd.weaponButton(slot)
            }
            if (!paused) {
                sim.tick(TicCmd(forward, side, turn, buttons))
                audio.settings = AudioSettings(muted = muted,
                    musicBank = if (oplBank) MusicBankKind.OPL else MusicBankKind.SIMPLE_FM)
                audio.consumeSimEvents(sim)
                val block = audio.render(audio.sampleRate / Simulator.TICS_PER_SECOND)
                soundLine?.let { line ->
                    val pcm = ByteArray(block.size * 2)
                    block.forEachIndexed { i, v ->
                        val sample = (v.coerceIn(-1f, 1f) * 32767f).toInt()
                        pcm[i * 2] = sample.toByte(); pcm[i * 2 + 1] = (sample shr 8).toByte()
                    }
                    if (line.available() >= pcm.size) line.write(pcm, 0, pcm.size)
                }
            }
            val fb = if (showAutomap) {
                FrameBuffer().also { Automap.draw(it, sim, automapState) }
                    // R77 reviewer LOW: anchored, like the
                    // host and renderFrame paths.
                    .also { Hud.drawStatusBarAnchored(it, sim, graphics) }
            } else {
                // R76: renderFrame composites sky + view weapon
                // under the anchored status bar (host draw order);
                // drawing the HUD again here would double-draw it.
                Eyes.renderFrame(sim, graphics)
            }
            if (paused) Hud.drawText(fb, 140, 90, "PAUSED", Hud.YELLOW, scale = 2)
            val palette = graphics.palettes.getOrElse(PaletteShift.index(sim)) { graphics.palette }
            for (y in 0 until fb.height) for (x in 0 until fb.width) {
                val i = fb[x, y]
                image.setRGB(x, y, (palette.red(i) shl 16) or (palette.green(i) shl 8) or palette.blue(i))
            }
            frame.title = "Sovereign Nodes Engine — ${args[2]} hp=${sim.health} " +
                "armor=${sim.armor} weapon=${sim.currentWeapon} kills=${sim.killCount}/${sim.totalMonsters}"
            panel.repaint()
        }.start()
    }
}
