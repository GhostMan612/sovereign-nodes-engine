package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.WeaponId
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * R72 device bug: no view weapon was drawn at all (no psprite code
 * in Renderer/Hud/EngineHost), so Glenn's device build showed an
 * empty lower screen. Fixture patches are synthetic stand-ins with
 * the pistol's verified authored geometry: 58x62, offsets
 * (-126,-106), landing at 126,106..183,168 in 320x200 space —
 * bottom exactly at the status-bar top. Colors: idle A=77,
 * recoil B=78, flash=79.
 */
class ViewWeaponTest {
    private fun graphics(): Graphics {
        val wad = (WadParser.parse(
            SyntheticWad.build(lumps = listOf(
                "PISGA0" to SyntheticMapWad.picture(58, 62, -126, -106) { _, _ -> 77 },
                "PISGB0" to SyntheticMapWad.picture(58, 62, -126, -100) { _, _ -> 78 },
                "PISFA0" to SyntheticMapWad.picture(20, 10, -150, -90) { _, _ -> 79 },
                "PUNGA0" to SyntheticMapWad.picture(40, 50, -140, -118) { _, _ -> 76 },
            )),
        ) as WadResult.Ok).wad
        return Graphics(wad)
    }

    @Test
    fun `pistol lands at authored offsets above the status bar`() {
        val fb = FrameBuffer()
        ViewWeapon.draw(fb, graphics(), "pistol")
        assertEquals(77, fb[126, 106], "top-left at -leftOffset,-topOffset")
        assertEquals(77, fb[183, 167], "bottom-right, one row above bar")
        assertEquals(0, fb[125, 106], "nothing left of the patch")
        assertEquals(0, fb[126, 105], "nothing above the patch")
        assertEquals(0, fb[184, 167], "nothing right of the patch")
        assertTrue((168 until 200).all { y -> (0 until 320).all { x -> fb[x, y] == 0 } },
            "nothing drawn into the status-bar strip")
    }

    @Test
    fun `firing draws recoil frame and muzzle flash`() {
        val idle = FrameBuffer()
        ViewWeapon.draw(idle, graphics(), "pistol", muzzleFlashTics = 0)
        assertTrue((0 until 320).none { x -> (0 until 200).any { y -> idle[x, y] == 79 } },
            "no flash while idle")
        val firing = FrameBuffer()
        ViewWeapon.draw(firing, graphics(), "pistol", muzzleFlashTics = 2)
        // Recoil B sits 6px lower (topOffset -100), flash over it at
        // its own authored offsets (150,90)..(169,99).
        assertEquals(78, firing[126, 112], "recoil frame B while firing")
        assertEquals(79, firing[150, 90], "muzzle flash patch drawn")
        assertEquals(79, firing[169, 99], "flash bottom-right")
    }

    @Test
    fun `raise tics push the weapon down during switch`() {
        val raised = FrameBuffer()
        ViewWeapon.draw(raised, graphics(), "pistol", raiseTics = 0)
        val raising = FrameBuffer()
        ViewWeapon.draw(raising, graphics(), "pistol", raiseTics = 7)
        // 7 tics * 8px = 56px down: top at 162, clipped at the bar.
        assertEquals(0, raising[140, 150], "still below its raised position")
        assertEquals(77, raising[140, 165], "visible strip while raising")
        assertEquals(77, raised[140, 150], "fully raised covers that row")
    }

    @Test
    fun `weapon scales with viewport height and centers on the bar column`() {
        val hd = FrameBuffer(640, 400)
        ViewWeapon.draw(hd, graphics(), "pistol")
        assertEquals(77, hd[252, 212], "2x scale top-left")
        assertEquals(77, hd[367, 335], "2x scale bottom-right above bar top 336")
        assertEquals(0, hd[251, 212])
        // Widescreen: 1280x600, scale 3, 320-column centered at x=160.
        val wide = FrameBuffer(1280, 600)
        ViewWeapon.draw(wide, graphics(), "pistol")
        assertEquals(77, wide[160 + 126 * 3, 106 * 3], "centered on bar column")
        assertEquals(0, wide[160 + 126 * 3 - 1, 106 * 3])
    }

    @Test
    fun `missing lump or undocumented weapon draws nothing`() {
        val fb = FrameBuffer()
        ViewWeapon.draw(fb, graphics(), "chaingun") // CHGGA0 absent
        ViewWeapon.draw(fb, graphics(), "flamethrower") // no documented prefix
        ViewWeapon.draw(fb, graphics(), "not-a-weapon")
        assertTrue(fb.pixels.all { it.toInt() == 0 }, "fail-closed, no checker")
        assertEquals("PISG", ViewWeapon.prefixFor("pistol"))
        assertEquals("PUNG", ViewWeapon.prefixFor("fist"))
        assertEquals("SHT2", ViewWeapon.prefixFor("super-shotgun"))
        assertEquals(null, ViewWeapon.prefixFor("calamity-blade"))
    }

    @Test
    fun `super shotgun never falls back to the shotgun flash patch`() {
        // R74 low: SHTFA0 is the shotgun's flash. With only that
        // lump present, a firing super shotgun draws no flash
        // rather than the wrong weapon's.
        fun superGraphics(withSuperFlash: Boolean): Graphics {
            val lumps = mutableListOf(
                "SHT2A0" to SyntheticMapWad.picture(58, 62, -126, -106) { _, _ -> 80 },
                "SHTFA0" to SyntheticMapWad.picture(20, 10, -150, -90) { _, _ -> 79 },
            )
            if (withSuperFlash) {
                lumps += "SHT2FA0" to
                    SyntheticMapWad.picture(20, 10, -150, -90) { _, _ -> 81 }
            }
            val wad = (WadParser.parse(SyntheticWad.build(lumps = lumps))
                as WadResult.Ok).wad
            return Graphics(wad)
        }
        assertEquals(listOf("SHT2FA0"), ViewWeapon.flashCandidates("super-shotgun"))
        assertEquals(listOf("SHTFA0"), ViewWeapon.flashCandidates("shotgun"))
        assertEquals(listOf("PISFA0"), ViewWeapon.flashCandidates("pistol"))
        val noFlash = FrameBuffer()
        ViewWeapon.draw(noFlash, superGraphics(false), "super-shotgun",
            muzzleFlashTics = 2)
        assertEquals(80, noFlash[140, 150], "super base sprite drawn")
        assertTrue(noFlash.pixels.none { it.toInt() == 79 },
            "shotgun flash patch must not stand in for the super")
        val withFlash = FrameBuffer()
        ViewWeapon.draw(withFlash, superGraphics(true), "super-shotgun",
            muzzleFlashTics = 2)
        assertEquals(81, withFlash[150, 90], "super flash patch drawn")
    }

    private fun sim(): Simulator {
        val r = EngineRegistries()
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        val wad = (WadParser.parse(
            SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0),
        ) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, r, 42, skill = 3)
    }

    @Test
    fun `host composition draws weapon before HUD`() {
        // R74 reviewer medium: pin the EngineHost draw order at the
        // shared composition call site. The HUD lambda must observe
        // the weapon already drawn, and HUD paint wins where the
        // two overlap (reversed order would repaint 77 over 99).
        val fb = FrameBuffer()
        var weaponSeenByHud = -1
        ViewWeapon.drawUnderHud(fb, sim(), graphics()) { frame ->
            weaponSeenByHud = frame[140, 150]
            frame[140, 150] = 99
        }
        assertEquals(77, weaponSeenByHud, "weapon drawn before HUD runs")
        assertEquals(99, fb[140, 150], "HUD paint is on top")
    }

    @Test
    fun `host composition with real status bar keeps weapon above bar`() {
        val s = sim()
        val fb = FrameBuffer()
        ViewWeapon.drawUnderHud(fb, s, graphics()) { frame ->
            Hud.drawStatusBarAnchored(frame, s, graphics())
        }
        assertEquals(77, fb[140, 150], "pistol visible above the bar")
        val hudOnly = FrameBuffer()
        Hud.drawStatusBarAnchored(hudOnly, s, graphics())
        assertTrue((168 until 200).all { y ->
            (0 until 320).all { x -> fb[x, y] == hudOnly[x, y] }
        }, "status-bar strip identical to HUD-only draw")
    }

    @Test
    fun `fist draws at its own authored offsets`() {
        val fb = FrameBuffer()
        ViewWeapon.draw(fb, graphics(), "fist")
        assertEquals(76, fb[140, 118])
        assertEquals(76, fb[179, 167])
    }
}
