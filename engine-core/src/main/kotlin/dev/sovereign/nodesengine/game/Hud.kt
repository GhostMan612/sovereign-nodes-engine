package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.Surface
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * M4-2 status bar/HUD + M4-3 automap + menu/intermission rendering
 * into the 320x200 indexed framebuffer. STBAR/face patches come from
 * the WAD when present (documented lump names); otherwise drawn with
 * our own 3x5 font — no copied artwork. Layout is SBARDEF-shaped data
 * so ID24 HUD definitions register through the same table later.
 * Palette shifts follow documented PLAYPAL structure: 0 normal,
 * 1-8 damage reds, 9-12 pickup yellows, 13 radsuit green.
 */

data class HudElement(val name: String, val x: Int, val y: Int)

object SbarLayout {
    // Documented status-bar geometry (320x32 bar at y=168), as data.
    val elements: List<HudElement> = listOf(
        HudElement("ammo", 44, 171), HudElement("health", 90, 171),
        HudElement("arms", 111, 172), HudElement("face", 143, 168),
        HudElement("armor", 205, 171), HudElement("keys", 239, 171),
        HudElement("ammoCounts", 276, 173),
    )
    fun at(name: String): HudElement = elements.first { it.name == name }
    const val BAR_Y = 168
    const val BAR_HEIGHT = 32
}

object PaletteShift {
    fun index(sim: Simulator): Int = when {
        sim.powerupTics.containsKey("radsuit") -> 13
        sim.damageFlashTics > 0 -> minOf(8, 1 + sim.damageFlashTics / 3)
        sim.pickupFlashTics > 0 -> minOf(12, 9 + sim.pickupFlashTics / 2)
        else -> 0
    }
}

/** Face patch selection: health bands x look direction, pain grin,
 *  god face under invulnerability (documented STF* naming shape). */
object FaceSelector {
    fun patchName(sim: Simulator): String {
        if (sim.playerDead) return "STFDEAD0"
        if (sim.powerupTics.containsKey("invulnerability")) return "STFGOD0"
        if (sim.damageFlashTics > 8) return "STFEVL0" // pain grin
        val band = when {
            sim.health >= 80 -> 0; sim.health >= 60 -> 1; sim.health >= 40 -> 2
            sim.health >= 20 -> 3; else -> 4
        }
        val look = (sim.tic / 35) % 3 // center/left/right cycle, cosmetic
        return "STFST${band}$look"
    }
}

object Hud {
    // Palette indices chosen from documented ranges; exact hues are the
    // WAD palette's business, these are stable structural colors.
    const val INK = 4 // documented palette white
    const val DIM = 0x60
    const val BAR_BG = 96 // mid gray
    const val RED = 0xB0
    const val YELLOW = 231
    const val GREEN = 0x70

    fun drawStatusBar(fb: FrameBuffer, sim: Simulator, graphics: Graphics?) {
        val stbar = graphics?.picture("STBAR")
        if (stbar != null) blit(fb, stbar, 0, SbarLayout.BAR_Y)
        else fillRect(fb, 0, SbarLayout.BAR_Y, 320, SbarLayout.BAR_HEIGHT, BAR_BG)

        val weaponAmmo = currentAmmo(sim)
        drawNumber(fb, SbarLayout.at("ammo").x, SbarLayout.at("ammo").y, weaponAmmo, 3, INK, scale = 3)
        drawNumber(fb, SbarLayout.at("health").x, SbarLayout.at("health").y, sim.health, 3,
            if (sim.health <= 25) RED else INK, scale = 3)
        // Arms grid: slots 2..7 owned/current.
        val arms = SbarLayout.at("arms")
        for (slot in 2..7) {
            val owned = WEAPON_SLOTS[slot]?.any { it in sim.ownedWeapons } == true
            val current = WEAPON_SLOTS[slot]?.contains(sim.currentWeapon) == true
            val x = arms.x + (slot - 2) % 3 * 12
            val y = arms.y + (slot - 2) / 3 * 12
            drawText(fb, x, y, slot.toString(), if (current) YELLOW else if (owned) INK else DIM)
        }
        // Face.
        val faceAt = SbarLayout.at("face")
        val face = graphics?.picture(FaceSelector.patchName(sim))
        if (face != null) blit(fb, face, faceAt.x, faceAt.y)
        else {
            fillRect(fb, faceAt.x, faceAt.y, 24, 29, if (sim.playerDead) RED else YELLOW)
            drawText(fb, faceAt.x + 2, faceAt.y + 12, sim.health.coerceIn(0, 99).toString(), BAR_BG)
        }
        drawNumber(fb, SbarLayout.at("armor").x, SbarLayout.at("armor").y, sim.armor, 3,
            if (sim.armorType == 2) GREEN else INK, scale = 3)
        // Keys.
        val keys = SbarLayout.at("keys")
        KeyColor.entries.forEachIndexed { i, key ->
            if (key in sim.keysHeld) {
                val color = when (key) { KeyColor.BLUE -> 0xC0; KeyColor.YELLOW -> YELLOW; KeyColor.RED -> RED }
                fillRect(fb, keys.x, keys.y + i * 10, 8, 6, color)
            }
        }
        // Ammo counts current/max.
        val counts = SbarLayout.at("ammoCounts")
        listOf(AmmoType.BULLETS, AmmoType.SHELLS, AmmoType.ROCKETS, AmmoType.CELLS)
            .forEachIndexed { i, type ->
                val cap = ammoCap(type, sim.backpack)
                drawText(fb, counts.x, counts.y + i * 7,
                    "${sim.ammo[type] ?: 0}/$cap", INK)
            }
        // Message line.
        if (sim.hudMessageTics > 0 && sim.hudMessage.isNotEmpty()) {
            drawText(fb, 4, 4, sim.hudMessage.take(60), YELLOW)
        }
    }

    fun currentAmmo(sim: Simulator): Int = when (sim.currentWeapon) {
        "pistol", "chaingun" -> sim.ammo[AmmoType.BULLETS] ?: 0
        "shotgun", "super-shotgun" -> sim.ammo[AmmoType.SHELLS] ?: 0
        "rocket-launcher" -> sim.ammo[AmmoType.ROCKETS] ?: 0
        "plasma-rifle", "bfg9000" -> sim.ammo[AmmoType.CELLS] ?: 0
        "flamethrower" -> sim.ammo[AmmoType.FUEL] ?: 0
        else -> 0
    }

    fun ammoCap(type: AmmoType, backpack: Boolean): Int {
        val base = when (type) {
            AmmoType.BULLETS -> 200; AmmoType.SHELLS -> 50; AmmoType.ROCKETS -> 50
            AmmoType.CELLS -> 300; AmmoType.FUEL -> 200; AmmoType.NONE -> 0
        }
        return if (backpack) base * 2 else base
    }

    private val WEAPON_SLOTS = mapOf(
        1 to setOf("fist", "chainsaw", "calamity-blade"),
        2 to setOf("pistol"), 3 to setOf("shotgun", "super-shotgun"),
        4 to setOf("chaingun"), 5 to setOf("rocket-launcher"),
        6 to setOf("plasma-rifle", "flamethrower"), 7 to setOf("bfg9000"),
    )

    fun blit(fb: FrameBuffer, surface: Surface, dx: Int, dy: Int) {
        for (y in 0 until surface.height) for (x in 0 until surface.width) {
            if (!surface.isTransparent(x, y)) fb[dx + x, dy + y] = surface.pixel(x, y)
        }
    }

    fun fillRect(fb: FrameBuffer, x: Int, y: Int, w: Int, h: Int, color: Int) {
        for (yy in y until y + h) for (xx in x until x + w) fb[xx, yy] = color
    }

    fun drawNumber(fb: FrameBuffer, x: Int, y: Int, value: Int, width: Int, color: Int, scale: Int = 1) {
        val text = value.toString().padStart(width, ' ')
        drawText(fb, x, y, text, color, scale)
    }

    fun drawText(fb: FrameBuffer, x: Int, y: Int, text: String, color: Int, scale: Int = 1) {
        var cx = x
        for (ch in text.uppercase()) {
            TinyFont.draw(fb, cx, y, ch, color, scale)
            cx += 4 * scale
        }
    }

    fun textWidth(text: String, scale: Int = 1): Int = text.length * 4 * scale
}

/** Original 3x5 bitmap font (drawn for this engine). */
object TinyFont {
    private val GLYPHS: Map<Char, List<String>> = mapOf(
        'A' to listOf(".#.", "#.#", "###", "#.#", "#.#"),
        'B' to listOf("##.", "#.#", "##.", "#.#", "##."),
        'C' to listOf(".##", "#..", "#..", "#..", ".##"),
        'D' to listOf("##.", "#.#", "#.#", "#.#", "##."),
        'E' to listOf("###", "#..", "##.", "#..", "###"),
        'F' to listOf("###", "#..", "##.", "#..", "#.."),
        'G' to listOf(".##", "#..", "#.#", "#.#", ".#."),
        'H' to listOf("#.#", "#.#", "###", "#.#", "#.#"),
        'I' to listOf("###", ".#.", ".#.", ".#.", "###"),
        'J' to listOf("..#", "..#", "..#", "#.#", ".#."),
        'K' to listOf("#.#", "#.#", "##.", "#.#", "#.#"),
        'L' to listOf("#..", "#..", "#..", "#..", "###"),
        'M' to listOf("#.#", "###", "###", "#.#", "#.#"),
        'N' to listOf("#.#", "###", "###", "###", "#.#"),
        'O' to listOf(".#.", "#.#", "#.#", "#.#", ".#."),
        'P' to listOf("##.", "#.#", "##.", "#..", "#.."),
        'Q' to listOf(".#.", "#.#", "#.#", "##.", ".##"),
        'R' to listOf("##.", "#.#", "##.", "#.#", "#.#"),
        'S' to listOf(".##", "#..", ".#.", "..#", "##."),
        'T' to listOf("###", ".#.", ".#.", ".#.", ".#."),
        'U' to listOf("#.#", "#.#", "#.#", "#.#", "###"),
        'V' to listOf("#.#", "#.#", "#.#", "#.#", ".#."),
        'W' to listOf("#.#", "#.#", "###", "###", "#.#"),
        'X' to listOf("#.#", "#.#", ".#.", "#.#", "#.#"),
        'Y' to listOf("#.#", "#.#", ".#.", ".#.", ".#."),
        'Z' to listOf("###", "..#", ".#.", "#..", "###"),
        '0' to listOf("###", "#.#", "#.#", "#.#", "###"),
        '1' to listOf(".#.", "##.", ".#.", ".#.", "###"),
        '2' to listOf("##.", "..#", ".#.", "#..", "###"),
        '3' to listOf("##.", "..#", ".#.", "..#", "##."),
        '4' to listOf("#.#", "#.#", "###", "..#", "..#"),
        '5' to listOf("###", "#..", "##.", "..#", "##."),
        '6' to listOf(".##", "#..", "##.", "#.#", ".#."),
        '7' to listOf("###", "..#", ".#.", ".#.", ".#."),
        '8' to listOf(".#.", "#.#", ".#.", "#.#", ".#."),
        '9' to listOf(".#.", "#.#", ".##", "..#", "##."),
        '%' to listOf("#.#", "..#", ".#.", "#..", "#.#"),
        ':' to listOf("...", ".#.", "...", ".#.", "..."),
        '/' to listOf("..#", "..#", ".#.", "#..", "#.."),
        '-' to listOf("...", "...", "###", "...", "..."),
        '+' to listOf("...", ".#.", "###", ".#.", "..."),
        '.' to listOf("...", "...", "...", "...", ".#."),
        '!' to listOf(".#.", ".#.", ".#.", "...", ".#."),
        '?' to listOf("##.", "..#", ".#.", "...", ".#."),
        '\'' to listOf(".#.", ".#.", "...", "...", "..."),
        '(' to listOf("..#", ".#.", ".#.", ".#.", "..#"),
        ')' to listOf("#..", ".#.", ".#.", ".#.", "#.."),
        '>' to listOf("#..", ".#.", "..#", ".#.", "#.."),
        '<' to listOf("..#", ".#.", "#..", ".#.", "..#"),
        '=' to listOf("...", "###", "...", "###", "..."),
        ' ' to listOf("...", "...", "...", "...", "..."),
    )

    fun draw(fb: FrameBuffer, x: Int, y: Int, ch: Char, color: Int, scale: Int = 1) {
        val glyph = GLYPHS[ch] ?: GLYPHS['?']!!
        for (row in 0 until 5) for (col in 0 until 3) {
            if (glyph[row][col] == '#') {
                for (dy in 0 until scale) for (dx in 0 until scale) {
                    fb[x + col * scale + dx, y + row * scale + dy] = color
                }
            }
        }
    }
}

/** M4-3 automap: explored lines, follow/zoom/pan, grid, markers. */
class AutomapState(
    var follow: Boolean = true,
    var zoom: Double = 0.25, // pixels per map unit
    var panX: Double = 0.0,
    var panY: Double = 0.0,
    var grid: Boolean = false,
    val markers: MutableList<Pair<Int, Int>> = mutableListOf(),
) {
    fun zoomIn() { zoom = minOf(2.0, zoom * 1.25) }
    fun zoomOut() { zoom = maxOf(0.02, zoom / 1.25) }
}

object Automap {
    fun draw(fb: FrameBuffer, sim: Simulator, state: AutomapState) {
        Hud.fillRect(fb, 0, 0, 320, SbarLayout.BAR_Y, 0)
        val revealAll = sim.automapRevealAll || sim.powerupTics.containsKey("automap")
        val cx = if (state.follow) sim.xUnits else state.panX
        val cy = if (state.follow) sim.yUnits else state.panY
        fun px(x: Int): Int = (160 + (x - cx) * state.zoom).roundToInt()
        fun py(y: Int): Int = (84 - (y - cy) * state.zoom).roundToInt()
        if (state.grid) {
            var gx = ((cx - 160 / state.zoom) / 128).toInt() * 128
            while (gx < cx + 160 / state.zoom) {
                line(fb, px(gx), 0, px(gx), SbarLayout.BAR_Y - 1, Hud.DIM); gx += 128
            }
            var gy = ((cy - 84 / state.zoom) / 128).toInt() * 128
            while (gy < cy + 84 / state.zoom) {
                line(fb, 0, py(gy), 319, py(gy), Hud.DIM); gy += 128
            }
        }
        for ((index, def) in sim.map.linedefs.withIndex()) {
            val frontSector = sim.map.sidedefs.getOrNull(def.side0)?.sector ?: -1
            val backSector = sim.map.sidedefs.getOrNull(def.side1)?.sector ?: -1
            val explored = revealAll || frontSector in sim.exploredSectors ||
                backSector in sim.exploredSectors
            if (!explored) continue
            if (def.secret && !revealAll) continue // secret lines hidden until reveal
            val v1 = sim.map.vertexes[def.v1]; val v2 = sim.map.vertexes[def.v2]
            val color = when {
                def.special != 0 -> Hud.YELLOW
                !def.twoSided -> Hud.RED
                else -> Hud.DIM
            }
            line(fb, px(v1.x), py(v1.y), px(v2.x), py(v2.y), color)
            @Suppress("UNUSED_EXPRESSION") index
        }
        for ((mx, my) in state.markers) {
            Hud.drawText(fb, px(mx) - 1, py(my) - 2, "+", Hud.GREEN)
        }
        // Player arrow.
        val angleRad = Math.toRadians(sim.angleDegrees)
        val tipX = 160 + (cos(angleRad) * 8).roundToInt()
        val tipY = 84 - (sin(angleRad) * 8).roundToInt()
        line(fb, 160, 84, tipX, tipY, Hud.INK)
        Hud.fillRect(fb, 159, 83, 3, 3, Hud.INK)
        Hud.drawText(fb, 4, 4, sim.map.name.uppercase(), Hud.YELLOW)
    }

    fun line(fb: FrameBuffer, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        var x = x0; var y = y0
        val dx = kotlin.math.abs(x1 - x0); val sx = if (x0 < x1) 1 else -1
        val dy = -kotlin.math.abs(y1 - y0); val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        var guard = 0
        while (guard++ < 4096) {
            if (y in 0 until SbarLayout.BAR_Y) fb[x, y] = color
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x += sx }
            if (e2 <= dx) { err += dx; y += sy }
        }
    }
}

/** Menu / intermission / finale screens (M4-1/M4-4 rendering). */
object Screens {
    fun drawTitle(fb: FrameBuffer, graphics: Graphics?) {
        val title = graphics?.picture("TITLEPIC")
        if (title != null) Hud.blit(fb, title, 0, 0)
        else {
            Hud.fillRect(fb, 0, 0, 320, 200, 0)
            centered(fb, 70, "SOVEREIGN NODES", Hud.RED, scale = 3)
            centered(fb, 95, "ENGINE", Hud.YELLOW, scale = 3)
        }
        centered(fb, 170, "PRESS ANY KEY", Hud.INK)
    }

    fun drawMenu(fb: FrameBuffer, title: String, items: List<String>, cursor: Int) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        centered(fb, 30, title, Hud.RED, scale = 2)
        items.forEachIndexed { i, item ->
            val y = 70 + i * 14
            if (i == cursor) Hud.drawText(fb, 92, y, ">", Hud.YELLOW, scale = 2)
            Hud.drawText(fb, 108, y, item.take(24), if (i == cursor) Hud.YELLOW else Hud.INK, scale = 2)
        }
    }

    fun drawIntermission(fb: FrameBuffer, stats: IntermissionStats) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        centered(fb, 24, stats.mapName.uppercase(), Hud.RED, scale = 2)
        centered(fb, 44, "FINISHED", Hud.YELLOW, scale = 2)
        val rows = listOf(
            "KILLS" to "${stats.killPercent}%",
            "ITEMS" to "${stats.itemPercent}%",
            "SECRETS" to "${stats.secretPercent}%",
            "TIME" to "${stats.seconds / 60}:${"%02d".format(stats.seconds % 60)}",
            "PAR" to "${stats.parSeconds / 60}:${"%02d".format(stats.parSeconds % 60)}",
        )
        rows.forEachIndexed { i, (label, value) ->
            val y = 80 + i * 16
            Hud.drawText(fb, 80, y, label, Hud.INK, scale = 2)
            Hud.drawText(fb, 200, y, value, Hud.YELLOW, scale = 2)
        }
    }

    fun drawFinale(fb: FrameBuffer, lines: List<String>) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        lines.take(12).forEachIndexed { i, line ->
            Hud.drawText(fb, 16, 30 + i * 12, line.take(72), Hud.INK)
        }
    }

    fun drawCast(fb: FrameBuffer, index: Int) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        centered(fb, 40, "CAST OF CHARACTERS", Hud.RED, scale = 2)
        val name = FinaleText.CAST.getOrElse(index) { "" }
        centered(fb, 100, name.uppercase(), Hud.YELLOW, scale = 2)
    }

    private fun centered(fb: FrameBuffer, y: Int, text: String, color: Int, scale: Int = 1) {
        Hud.drawText(fb, (320 - Hud.textWidth(text, scale)) / 2, y, text, color, scale)
    }
}
