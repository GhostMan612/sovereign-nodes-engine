package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.SbarCondition
import dev.sovereign.nodesengine.core.SbarDef
import dev.sovereign.nodesengine.core.SbarElement
import dev.sovereign.nodesengine.core.SbarElementType
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.OverlayScaler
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
    // ammo/health/armor x are RIGHT-edge anchors for the big-number
    // field (digits end at x; health/armor % glyph follows at x+1):
    // ammo field 3..43, health 49..103, armor 180..234 — exactly
    // the STBAR panel interiors. Drawing left-aligned from these
    // anchors (the pre-fix bug Glenn screenshotted 20 Dec 2026)
    // pushed every number one field-width right, over the next
    // panel. Armor anchor is 221, not 205: 205 put even a
    // right-aligned field half over the face panel.
    val elements: List<HudElement> = listOf(
        HudElement("ammo", 44, 171), HudElement("health", 90, 171),
        HudElement("arms", 111, 172), HudElement("face", 143, 168),
        HudElement("armor", 221, 171), HudElement("keys", 239, 171),
        HudElement("ammoCounts", 314, 173),
    )
    fun at(name: String): HudElement = elements.first { it.name == name }
    const val BAR_Y = 168
    const val BAR_HEIGHT = 32

    // Face panel interior inside STBAR (measured on Freedoom STBAR:
    // flat interior x146..173, y BAR_Y+2..BAR_Y+30). A 24x29 face
    // patch centered here lands at (148, BAR_Y+2) — which is also
    // anchor minus patch offsets (143-(-5), 168-(-2)), so honoring
    // patch offsets and centering in the panel agree.
    const val FACE_PANEL_X = 146
    const val FACE_PANEL_Y = BAR_Y + 2
    const val FACE_PANEL_W = 28
    const val FACE_PANEL_H = 29

    /** Top-left that centers a [w]x[h] face in the face panel. */
    fun faceOrigin(w: Int, h: Int): Pair<Int, Int> =
        (FACE_PANEL_X + (FACE_PANEL_W - w) / 2) to
            (FACE_PANEL_Y + (FACE_PANEL_H - h) / 2)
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
        drawBigNumber(fb, graphics, SbarLayout.at("ammo").x, SbarLayout.at("ammo").y,
            weaponAmmo, INK, percent = false)
        drawBigNumber(fb, graphics, SbarLayout.at("health").x, SbarLayout.at("health").y,
            sim.health, if (sim.health <= 25) RED else INK, percent = true)
        // Arms grid: slots 2..7 owned/current.
        val arms = SbarLayout.at("arms")
        for (slot in 2..7) {
            val owned = WEAPON_SLOTS[slot]?.any { it in sim.ownedWeapons } == true
            val current = WEAPON_SLOTS[slot]?.contains(sim.currentWeapon) == true
            val x = arms.x + (slot - 2) % 3 * 12
            val y = arms.y + (slot - 2) / 3 * 12
            drawText(fb, x, y, slot.toString(), if (current) YELLOW else if (owned) INK else DIM)
        }
        // Face: centered in its STBAR panel. Patch offsets are
        // honored (anchor - offset); for the documented 24x29 face
        // with offsets (-5,-2) that is exactly the panel center.
        val faceAt = SbarLayout.at("face")
        val face = graphics?.picture(FaceSelector.patchName(sim))
        if (face != null) {
            blit(fb, face, faceAt.x - face.leftOffset, faceAt.y - face.topOffset)
        } else {
            val (fx, fy) = SbarLayout.faceOrigin(24, 29)
            fillRect(fb, fx, fy, 24, 29, if (sim.playerDead) RED else YELLOW)
            drawText(fb, fx + 2, fy + 12, sim.health.coerceIn(0, 99).toString(), BAR_BG)
        }
        drawBigNumber(fb, graphics, SbarLayout.at("armor").x, SbarLayout.at("armor").y,
            sim.armor, if (sim.armorType == 2) GREEN else INK, percent = true)
        // Keys.
        val keys = SbarLayout.at("keys")
        KeyColor.entries.forEachIndexed { i, key ->
            if (key in sim.keysHeld) {
                val color = when (key) { KeyColor.BLUE -> 0xC0; KeyColor.YELLOW -> YELLOW; KeyColor.RED -> RED }
                fillRect(fb, keys.x, keys.y + i * 10, 8, 6, color)
            }
        }
        // Ammo counts current/max, right-aligned to the counts
        // panel's right edge (anchor x is that edge, not a left x).
        val counts = SbarLayout.at("ammoCounts")
        listOf(AmmoType.BULLETS, AmmoType.SHELLS, AmmoType.ROCKETS, AmmoType.CELLS)
            .forEachIndexed { i, type ->
                val cap = ammoCap(type, sim.backpack)
                val text = "${sim.ammo[type] ?: 0}/$cap"
                drawText(fb, counts.x - (textWidth(text) - 1), counts.y + i * 7, text, INK)
            }
        // Message line.
        if (sim.hudMessageTics > 0 && sim.hudMessage.isNotEmpty()) {
            drawText(fb, 4, 4, sim.hudMessage.take(60), YELLOW)
        }
    }

    /** M11: status bar anchored into a modern viewport (bar strip
     *  scaled by height, centered; widescreen sides stay 3D view). */
    fun drawStatusBarAnchored(fb: FrameBuffer, sim: Simulator, graphics: Graphics?) {
        if (fb.width == 320 && fb.height == 200) {
            drawStatusBar(fb, sim, graphics); return
        }
        val overlay = FrameBuffer()
        drawStatusBar(overlay, sim, graphics)
        OverlayScaler.anchorStatusBar(overlay, fb, SbarLayout.BAR_Y)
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
        1 to setOf("fist", "chainsaw"),
        2 to setOf("pistol"), 3 to setOf("shotgun", "super-shotgun"),
        4 to setOf("chaingun"), 5 to setOf("rocket-launcher"),
        6 to setOf("plasma-rifle", "plasma-gun"), 7 to setOf("bfg9000"),
        // ID24 weapons (M9).
        8 to setOf("flamethrower"), 9 to setOf("calamity-blade"),
    )

    fun weaponSlotOf(weapon: String): Int =
        WEAPON_SLOTS.entries.firstOrNull { weapon in it.value }?.key ?: 0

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

    // Big status-bar numbers: WAD STTNUM glyphs are 13x16 on a 14px
    // advance; the TinyFont fallback is 9x15 (3x5 at scale 3) on a
    // 12px advance. Either way the field is RIGHT-aligned: digits
    // end at [rightX] (exclusive), % glyph follows at rightX+1.
    const val BIG_GLYPH_ADVANCE = 14
    const val BIG_FALLBACK_ADVANCE = 12

    /** Pixel width of a big-number field of [digits] digits. */
    fun bigNumberWidth(digits: Int, glyphAdvance: Int, percent: Boolean): Int =
        digits * glyphAdvance - 1 + if (percent) glyphAdvance else 0

    /**
     * Draw [value] as a big status-bar number ending at [rightX].
     * Uses STTNUM/STTPRCNT patches when the WAD provides every
     * needed glyph, else the TinyFont fallback at the same anchor.
     * Returns the field's left x (for tests/diagnostics).
     */
    fun drawBigNumber(
        fb: FrameBuffer, graphics: Graphics?, rightX: Int, y: Int,
        value: Int, color: Int, percent: Boolean,
    ): Int {
        val digits = value.toString()
        val glyphs = graphics?.let { g ->
            val ds = digits.map { g.picture("STTNUM$it") }
            val pct = if (percent) g.picture("STTPRCNT") else null
            if (ds.all { it != null } && (!percent || pct != null)) {
                ds.filterNotNull() to pct
            } else null
        }
        return if (glyphs != null) {
            val (ds, pct) = glyphs
            val width = bigNumberWidth(digits.length, BIG_GLYPH_ADVANCE, percent)
            var cx = rightX - (digits.length * BIG_GLYPH_ADVANCE - 1)
            val left = cx
            for (glyph in ds) {
                blit(fb, glyph, cx - glyph.leftOffset, y - glyph.topOffset)
                cx += BIG_GLYPH_ADVANCE
            }
            if (pct != null) blit(fb, pct, rightX + 1 - pct.leftOffset, y - pct.topOffset)
            left
        } else {
            val text = digits + if (percent) "%" else ""
            val left = rightX - (digits.length * BIG_FALLBACK_ADVANCE - 1)
            drawText(fb, left, y, text, color, scale = 3)
            left
        }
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

/**
 * SBARDEF HUD rendering (M9): real element tree from the ID24 lump —
 * canvas/graphic/animation/face/facebg/number/percentage, conditions
 * 0-18, virtual 320x200 coordinates. Font glyphs come from WAD
 * patches (stem + digit) when present, else our 3x5 font. Cosmetic
 * only; never read by playsim.
 */
object SbarRenderer {
    fun draw(
        fb: FrameBuffer, sim: Simulator, graphics: Graphics?,
        sbarDef: SbarDef, screenblocks: Int = 10, hudMode: Int = 0,
    ) {
        val bar = sbarDef.barForScreenblocks(screenblocks) ?: return
        drawElement(fb, sim, graphics, bar, 0, 0, hudMode)
    }

    private fun drawElement(
        fb: FrameBuffer, sim: Simulator, graphics: Graphics?,
        element: SbarElement, parentX: Int, parentY: Int, hudMode: Int,
    ) {
        if (!conditionsMet(sim, element.conditions, hudMode)) return
        val x = parentX + element.x
        val y = parentY + element.y
        when (element.type) {
            SbarElementType.CANVAS -> Unit
            SbarElementType.GRAPHIC -> element.graphic?.let { name ->
                graphics?.picture(name)?.let { surface ->
                    Hud.blit(fb, surface, alignedX(x, surface.width, element.alignment), y)
                }
            }
            SbarElementType.ANIMATION -> {
                if (element.frames.isNotEmpty()) {
                    val frame = element.frames[
                        (sim.tic / element.frameTics) % element.frames.size]
                    graphics?.picture(frame)?.let { Hud.blit(fb, it, x, y) }
                }
            }
            SbarElementType.FACE -> {
                val face = graphics?.picture(FaceSelector.patchName(sim))
                // Honor patch offsets so the face centers in its
                // panel (same fix as the classic status bar).
                if (face != null) Hud.blit(fb, face, x - face.leftOffset, y - face.topOffset)
                else Hud.fillRect(fb, x, y, 24, 29, Hud.YELLOW)
            }
            SbarElementType.FACEBG -> {
                val bg = element.graphic?.let { graphics?.picture(it) }
                    ?: graphics?.picture("STFBG")
                if (bg != null) Hud.blit(fb, bg, x, y)
            }
            SbarElementType.NUMBER, SbarElementType.PERCENTAGE -> {
                val value = numberValue(sim, element)
                var text = value.toString()
                if (element.maxDigits > 0) {
                    text = text.takeLast(element.maxDigits)
                }
                if (element.type == SbarElementType.PERCENTAGE) text += "%"
                drawNumberText(fb, graphics, element, x, y, text)
            }
        }
        for (child in element.children) {
            drawElement(fb, sim, graphics, child, x, y, hudMode)
        }
    }

    private fun alignedX(x: Int, width: Int, alignment: Int): Int = when (alignment) {
        1 -> x - width / 2
        2 -> x - width
        else -> x
    }

    private fun drawNumberText(
        fb: FrameBuffer, graphics: Graphics?, element: SbarElement,
        x: Int, y: Int, text: String,
    ) {
        val stem = element.fontStem
        if (graphics != null && stem != null) {
            // Glyph lumps: stem+digit; minus/percent optional per spec.
            var cx = x
            var drewAny = false
            for (ch in text) {
                val glyphName = when {
                    ch.isDigit() -> stem + ch
                    ch == '-' -> stem + "MINUS"
                    ch == '%' -> stem + "PRCNT"
                    else -> null
                }
                val glyph = glyphName?.let { graphics.picture(it) }
                if (glyph != null) {
                    Hud.blit(fb, glyph, cx, y)
                    cx += when (element.fontType) {
                        0 -> glyph.width - glyph.leftOffset // zero-width-ish mono
                        else -> glyph.width
                    }
                    drewAny = true
                } else {
                    cx += 8
                }
            }
            if (drewAny) return
        }
        Hud.drawText(fb, x, y, text, Hud.INK, scale = 2)
    }

    /** Number sources 0-7 (documented). Ammo param order labeled:
     *  0 bullets, 1 shells, 2 cells, 3 rockets, 4 fuel. Weapon param
     *  is a weapon slot. */
    fun numberValue(sim: Simulator, element: SbarElement): Int {
        fun ammoOf(param: Int): AmmoType = when (param) {
            0 -> AmmoType.BULLETS; 1 -> AmmoType.SHELLS
            2 -> AmmoType.CELLS; 3 -> AmmoType.ROCKETS
            4 -> AmmoType.FUEL; else -> AmmoType.NONE
        }
        fun weaponAmmo(slot: Int): Pair<Int, Int> {
            val weapon = Hud.weaponSlotOf(sim.currentWeapon)
            val type = when (slot) {
                2, 4 -> AmmoType.BULLETS
                3 -> AmmoType.SHELLS
                5 -> AmmoType.ROCKETS
                6, 7 -> AmmoType.CELLS
                8 -> AmmoType.FUEL
                else -> AmmoType.NONE
            }
            return (sim.ammo[type] ?: 0) to Hud.ammoCap(type, sim.backpack)
        }
        return when (element.numberType) {
            0 -> sim.health
            1 -> sim.armor
            2 -> 0 // frags: single-player
            3 -> sim.ammo[ammoOf(element.numberParam)] ?: 0
            4 -> Hud.currentAmmo(sim)
            5 -> Hud.ammoCap(ammoOf(element.numberParam), sim.backpack)
            6 -> weaponAmmo(element.numberParam).first
            7 -> weaponAmmo(element.numberParam).second
            else -> 0
        }
    }

    /**
     * Conditions 0-18 (documented): weapon owned/selected/not/has-ammo,
     * selected has ammo, ammo-type match, slot owned/not/selected/not,
     * item owned/not (param = pickup item type; -1/0/8-13 always
     * false), game version >=/< param, session type =/!= (0 SP),
     * game mode =/!=, HUD mode =. Item ownership maps pickup item
     * types onto keys/powerups we track (labeled subset).
     */
    fun conditionsMet(
        sim: Simulator, conditions: List<SbarCondition>?, hudMode: Int = 0,
    ): Boolean {
        if (conditions == null) return true
        return conditions.all { cond ->
            val slotWeapons = mapOf(
                1 to setOf("fist", "chainsaw"), 2 to setOf("pistol"),
                3 to setOf("shotgun", "super-shotgun"),
                4 to setOf("chaingun"), 5 to setOf("rocket-launcher"),
                6 to setOf("plasma-rifle", "plasma-gun"),
                7 to setOf("bfg9000"), 8 to setOf("flamethrower"),
                9 to setOf("calamity-blade"),
            )
            fun slotOwned(slot: Int): Boolean =
                slotWeapons[slot]?.any { it in sim.ownedWeapons } == true
            fun slotSelected(slot: Int): Boolean =
                slotWeapons[slot]?.contains(sim.currentWeapon) == true
            fun itemOwned(param: Int): Boolean = when (param) {
                -1, 0, in 8..13 -> false // documented always-false
                1 -> KeyColor.BLUE in sim.keysHeld
                2 -> KeyColor.YELLOW in sim.keysHeld
                3 -> KeyColor.RED in sim.keysHeld
                4 -> sim.backpack
                5 -> sim.powerupTics.containsKey("berserk")
                6 -> sim.powerupTics.containsKey("invulnerability")
                7 -> sim.powerupTics.containsKey("radsuit")
                else -> false
            }
            when (cond.type) {
                0 -> slotOwned(cond.param)
                1 -> slotSelected(cond.param)
                2 -> !slotSelected(cond.param)
                3 -> slotOwned(cond.param) && Hud.currentAmmo(sim) > 0
                4 -> Hud.currentAmmo(sim) > 0
                5 -> Hud.weaponSlotOf(sim.currentWeapon) == cond.param
                6 -> slotOwned(cond.param)
                7 -> !slotOwned(cond.param)
                8 -> slotSelected(cond.param)
                9 -> !slotSelected(cond.param)
                10 -> itemOwned(cond.param)
                11 -> !itemOwned(cond.param)
                12 -> sim.compatLevel.ordinal >= cond.param
                13 -> sim.compatLevel.ordinal < cond.param
                14 -> cond.param == 0 // session: single-player
                15 -> cond.param != 0
                16 -> cond.param == 0 // game mode: campaign/coop shape
                17 -> cond.param != 0
                18 -> hudMode == cond.param
                else -> false
            }
        }
    }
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
    /**
     * Stitched-cluster masking (E1M4+E1M5). Null = legacy explored-
     * sector path, byte-identical. Non-null = every line is decided
     * by StitchMask R1-R9 and legacy reveal inputs do not bypass it;
     * see StitchAutomapBinding for the fail-closed contract.
     */
    var stitch: StitchAutomapBinding? = null,
) {
    fun zoomIn() { zoom = minOf(2.0, zoom * 1.25) }
    fun zoomOut() { zoom = maxOf(0.02, zoom / 1.25) }
}

object Automap {
    /** M11: automap full-bleed into a modern viewport. */
    fun drawScaled(fb: FrameBuffer, sim: Simulator, state: AutomapState) {
        if (fb.width == 320 && fb.height == 200) { draw(fb, sim, state); return }
        val overlay = FrameBuffer()
        draw(overlay, sim, state)
        // Bar strip is drawn separately anchored by the host; scale
        // only the map area (0..BAR_Y) to the full viewport height
        // above the anchored bar.
        val barH = (32.0 * fb.height / 200).toInt()
        val mapH = fb.height - barH
        for (dy in 0 until mapH) {
            val sy = dy * SbarLayout.BAR_Y / mapH
            for (dx in 0 until fb.width) {
                val sx = dx * 320 / fb.width
                fb[dx, dy] = overlay[sx, sy]
            }
        }
    }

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
        val stitch = state.stitch
        // Stitched mode: record walked knowledge, then R1-R9 decides
        // every line. revealAll / computer-map powerup deliberately
        // do not bypass masking here (see StitchAutomapBinding).
        stitch?.syncFromSim(sim)
        for ((index, def) in sim.map.linedefs.withIndex()) {
            val color: Int
            if (stitch != null) {
                val decision = stitch.decision(index)
                if (!decision.draw) continue
                color = stitch.colorFor(decision, def)
            } else {
                val frontSector = sim.map.sidedefs.getOrNull(def.side0)?.sector ?: -1
                val backSector = sim.map.sidedefs.getOrNull(def.side1)?.sector ?: -1
                val explored = revealAll || frontSector in sim.exploredSectors ||
                    backSector in sim.exploredSectors
                if (!explored) continue
                if (def.secret && !revealAll) continue // secret lines hidden until reveal
                color = when {
                    def.special != 0 -> Hud.YELLOW
                    !def.twoSided -> Hud.RED
                    else -> Hud.DIM
                }
            }
            val v1 = sim.map.vertexes[def.v1]; val v2 = sim.map.vertexes[def.v2]
            line(fb, px(v1.x), py(v1.y), px(v2.x), py(v2.y), color)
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
            centered(fb, 70, "ULTRADOOM", Hud.RED, scale = 4)
            centered(fb, 105, "SOVEREIGN NODES ENGINE", Hud.YELLOW, scale = 1)
        }
        centered(fb, 170, "PRESS ANY KEY", Hud.INK)
    }

    fun drawMenu(fb: FrameBuffer, title: String, items: List<String>, cursor: Int) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        centered(fb, MenuGeometry.TITLE_Y, title, Hud.RED, scale = 2)
        items.forEachIndexed { i, item ->
            val y = MenuGeometry.rowY(i)
            if (i == cursor) Hud.drawText(fb, MenuGeometry.ROW_X - 16, y, ">", Hud.YELLOW, scale = 2)
            Hud.drawText(fb, MenuGeometry.ROW_X, y, item.take(28),
                if (i == cursor) Hud.YELLOW else Hud.INK, scale = 2)
        }
    }

    /**
     * Seam-host status strip (R22 lane02; R27 lane B detail
     * lines): [SeamHost.detailLines] -- summary plus actual
     * graft denial reasons -- in the bottom margin of a 320x200
     * menu frame, so GRAFTED vs host-driven fallback and WHY
     * are readable on device instead of inferred from behaviour
     * or a bare reason count. Cosmetic only; drawing stops at
     * the frame bottom regardless.
     *
     * Scrollable since R37 lane02 (Glenn, 21 Dec 2026: the
     * readout covered title/pause; "fine as it is, just needs
     * to be scrollable" -- no line shortened or removed):
     * the strip is a bounded window of [maxLines] lines
     * starting at [scrollOffset] (the shared
     * [SeamReadoutScroll] offset), clamped so the window never
     * runs past the last line and never wraps over menu rows.
     * Lines outside the window are one scroll step away, not
     * dropped. When the readout overflows the strip, a
     * scrollbar track/thumb at the right edge (x=315, clear of
     * the 76-char text ending at x=312) shows window position;
     * no indicator is drawn when everything fits.
     *
     * Defaults fit the 7-row main menu (last row y=160): three
     * lines from y=178. The 4-row pause menu passes a taller
     * strip (more lines, higher top) from the host.
     */
    fun drawSeamStatus(
        fb: FrameBuffer,
        lines: List<String>,
        maxLines: Int = 3,
        topY: Int = 178,
        scrollOffset: Int = 0,
    ) {
        val cap = maxLines.coerceAtLeast(0)
        if (cap == 0 || lines.isEmpty()) return
        val start = scrollOffset.coerceIn(
            0, maxOf(0, lines.size - cap),
        )
        lines.drop(start).take(cap).forEachIndexed { i, line ->
            val y = topY + i * 7
            if (y + 5 <= 200) {
                Hud.drawText(fb, 8, y, line.take(76), Hud.DIM)
            }
        }
        if (lines.size > cap) {
            // Scrollbar: DIM track, YELLOW thumb sized/placed
            // by the visible fraction, inside the strip band.
            val trackH = cap * 7 - 2
            if (trackH > 0 && topY + trackH <= 200) {
                Hud.fillRect(fb, 315, topY, 2, trackH, Hud.DIM)
                val thumbH = maxOf(
                    4, trackH * cap / lines.size,
                ).coerceAtMost(trackH)
                val range = lines.size - cap
                val thumbY = topY +
                    (trackH - thumbH) * start / range
                Hud.fillRect(fb, 315, thumbY, 2, thumbH, Hud.YELLOW)
            }
        }
    }

    /** UltraDooM splash (WO-D2): original text mark, no id art. */
    fun drawSplash(fb: FrameBuffer) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        centered(fb, 72, "ULTRADOOM", Hud.RED, scale = 4)
        centered(fb, 112, UltraDooM.VERSION.uppercase(), Hud.YELLOW)
        centered(fb, 168, UltraDooM.COPYRIGHT_LINE.uppercase().take(72), Hud.DIM)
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

    /** M11 trophy surface: named-elite case (11 champions + 21
     *  branch wardens), claimed marked, never hidden. Two columns,
     *  paged by [page] (16 rows/page). */
    fun drawTrophyCase(fb: FrameBuffer, position: CampaignPosition, page: Int = 0) {
        Hud.fillRect(fb, 0, 0, 320, 200, 0)
        centered(fb, 10, "TROPHY CASE", Hud.RED, scale = 2)
        val case = position.trophyCase()
        val claimed = case.count { it.second }
        centered(fb, 26, "$claimed / ${case.size} CLAIMED", Hud.YELLOW)
        val perPage = 32
        val pages = maxOf(1, (case.size + perPage - 1) / perPage)
        val slice = case.drop((page % pages) * perPage).take(perPage)
        slice.forEachIndexed { i, (name, got) ->
            val col = i / 16
            val row = i % 16
            val x = 8 + col * 160
            val y = 40 + row * 9
            Hud.drawText(fb, x, y, if (got) "*" else "-", if (got) Hud.YELLOW else Hud.DIM)
            Hud.drawText(fb, x + 8, y, name.uppercase().take(36), if (got) Hud.INK else Hud.DIM)
        }
        centered(fb, 188, "PAGE ${page % pages + 1}/$pages", Hud.DIM)
    }

    private fun centered(fb: FrameBuffer, y: Int, text: String, color: Int, scale: Int = 1) {
        Hud.drawText(fb, (320 - Hud.textWidth(text, scale)) / 2, y, text, color, scale)
    }
}
