package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.WeaponId
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * HUD alignment regression (Glenn device screenshot 20 Dec 2026):
 * big ammo/health/armor numbers were drawn LEFT-aligned from
 * right-edge anchors, pushing each field over the next STBAR
 * panel, armor's anchor was 205 instead of 221, and the face
 * patch offsets were ignored so Doomguy sat off-center.
 */
class HudAlignmentTest {

    @Test
    fun `big number anchors are panel right edges`() {
        assertEquals(44, SbarLayout.at("ammo").x)
        assertEquals(90, SbarLayout.at("health").x)
        assertEquals(221, SbarLayout.at("armor").x)
        assertEquals(314, SbarLayout.at("ammoCounts").x)
    }

    @Test
    fun `three digit fields fit their STBAR panels`() {
        // STTNUM glyph path: 13px glyphs on 14px advance.
        val ammoW = Hud.bigNumberWidth(3, Hud.BIG_GLYPH_ADVANCE, percent = false)
        assertEquals(3, SbarLayout.at("ammo").x - ammoW) // field 3..43
        val healthW = Hud.bigNumberWidth(3, Hud.BIG_GLYPH_ADVANCE, percent = true)
        assertEquals(49, SbarLayout.at("health").x + 1 + Hud.BIG_GLYPH_ADVANCE - 1 - healthW)
        assertTrue(SbarLayout.at("health").x + 1 + 13 <= 104, "health % inside panel")
        val armorW = Hud.bigNumberWidth(3, Hud.BIG_GLYPH_ADVANCE, percent = true)
        assertEquals(180, SbarLayout.at("armor").x + 1 + Hud.BIG_GLYPH_ADVANCE - 1 - armorW)
        assertTrue(SbarLayout.at("armor").x + 1 + 13 <= 235, "armor % inside panel")
    }

    @Test
    fun `fallback big numbers end at their anchor, not start there`() {
        val fb = FrameBuffer()
        // Ammo 50: digits end at x=44, nothing drawn right of it.
        val ammoLeft = Hud.drawBigNumber(fb, null, 44, 171, 50, Hud.INK, percent = false)
        assertEquals(44 - (2 * Hud.BIG_FALLBACK_ADVANCE - 1), ammoLeft)
        assertTrue((171..186).all { y -> (44 until 90).all { x -> fb[x, y] != Hud.INK } },
            "ammo digits must not spill into the health panel")
        assertTrue((171..186).any { y -> (ammoLeft until 44).any { x -> fb[x, y] == Hud.INK } })
        // Health 100%: % follows the anchor, field stays <= x=104.
        val fb2 = FrameBuffer()
        val healthLeft = Hud.drawBigNumber(fb2, null, 90, 171, 100, Hud.INK, percent = true)
        assertEquals(90 - (3 * Hud.BIG_FALLBACK_ADVANCE - 1), healthLeft)
        assertTrue((171..186).all { y -> (104 until 143).all { x -> fb2[x, y] != Hud.INK } },
            "health must not spill into arms/face panels")
        // Armor 0%: single digit + % centered in the armor panel.
        val fb3 = FrameBuffer()
        val armorLeft = Hud.drawBigNumber(fb3, null, 221, 171, 0, Hud.INK, percent = true)
        assertTrue(armorLeft >= 178, "armor field starts inside its panel: $armorLeft")
        assertTrue((171..186).all { y -> (235 until 320).all { x -> fb3[x, y] != Hud.INK } },
            "armor must not spill into keys/counts panels")
    }

    @Test
    fun `face is centered in its panel`() {
        val (fx, fy) = SbarLayout.faceOrigin(24, 29)
        assertEquals(148, fx)
        assertEquals(SbarLayout.BAR_Y + 2, fy)
        // Equal margins left/right and top/bottom in the panel.
        assertEquals(fx - SbarLayout.FACE_PANEL_X,
            SbarLayout.FACE_PANEL_X + SbarLayout.FACE_PANEL_W - (fx + 24))
        assertEquals(fy - SbarLayout.FACE_PANEL_Y,
            SbarLayout.FACE_PANEL_Y + SbarLayout.FACE_PANEL_H - (fy + 29))
        // Anchor minus documented patch offsets (-5,-2) agrees.
        assertEquals(fx, SbarLayout.at("face").x - (-5))
        assertEquals(fy, SbarLayout.at("face").y - (-2))
    }

    @Test
    fun `status bar numbers and face stay inside their panels`() {
        val registries = EngineRegistries()
        registries.weapons.register(
            WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        registries.weapons.register(
            WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        val wad = (WadParser.parse(SyntheticMapWad.threeRoom(midCeil = 128)) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        val sim = Simulator(map, registries, 42, skill = 3,
            profile = EngineProfile.SOVEREIGN_EXTENDED)
        val fb = FrameBuffer()
        Hud.drawStatusBar(fb, sim, null)
        val yRange = 171..186
        // No big-number ink in the dividers/gaps between panels.
        assertTrue(yRange.all { y -> (44..48).all { x -> fb[x, y] != Hud.INK } },
            "ammo/health divider clean")
        assertTrue(yRange.all { y -> (104..110).all { x -> fb[x, y] != Hud.INK } },
            "health/arms divider clean")
        assertTrue(yRange.all { y -> (235..238).all { x -> fb[x, y] != Hud.INK } },
            "armor/keys divider clean")
        // Fallback face rect exactly centered: x148..171, y170..198.
        assertEquals(Hud.YELLOW, fb[148, 170])
        assertEquals(Hud.YELLOW, fb[171, 198])
        assertTrue(fb[147, 170] != Hud.YELLOW && fb[172, 170] != Hud.YELLOW,
            "face rect has equal panel margins")
    }
}
