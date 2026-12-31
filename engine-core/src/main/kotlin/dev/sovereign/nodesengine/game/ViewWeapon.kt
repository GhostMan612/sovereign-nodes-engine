package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.Surface
import kotlin.math.roundToInt

/**
 * First-person view weapon (psprite) rendering (R72 device-bug fix:
 * the renderer never drew one, so Glenn's device build showed no
 * weapon at all). Clean-room: patch names are the documented
 * view-weapon lump names and placement comes from the patches' own
 * authored offsets, inspected in WAD data — in 320x200 space the
 * patch lands at x=-leftOffset, y=-topOffset (pistol verified
 * against DOOM.WAD headers: 126,106..183,168, bottom exactly at the
 * status-bar top). No original source consulted.
 *
 * Drawn after the 3D view and before the HUD, scaled with viewport
 * height and centered on the same 320-wide column the status bar
 * anchors to, clipped at the bar top. Cosmetic only: playsim never
 * reads this. Approximations, labeled: no weapon bob (the sim
 * exposes no bob phase to render), unshaded palette indices (sector
 * light / flash brightening not applied), raise travel is a fixed
 * pixels-per-tic over the simulator's 7-tic raise (there is no
 * lower state in the sim; switching is instant + raise).
 */
object ViewWeapon {
    /** Documented view-weapon patch prefixes per weapon id. ID24
     *  weapons have no documented prefix in-tree: absent here, so
     *  they draw nothing rather than guessing a lump name. */
    private val PREFIX = mapOf(
        "fist" to "PUNG",
        "chainsaw" to "SAWG",
        "pistol" to "PISG",
        "shotgun" to "SHTG",
        "super-shotgun" to "SHT2",
        "chaingun" to "CHGG",
        "rocket-launcher" to "MISG",
        "plasma-rifle" to "PLSG",
        "plasma-gun" to "PLSG",
        "bfg9000" to "BFGG",
    )

    /** Raise travel in 320x200 pixels per remaining raise tic. */
    const val RAISE_PIXELS_PER_TIC = 8

    fun prefixFor(weapon: String): String? = PREFIX[weapon]

    /** Muzzle-flash lump per weapon. The documented shape is
     *  <3-letter stem>FA0 (PISFA0, SHTFA0, ...). The super
     *  shotgun's stem is NOT SHT — that is the shotgun's flash, and
     *  falling back to it would draw the wrong weapon's flash; its
     *  only candidate is SHT2FA0, and absence fails closed to no
     *  flash. Fist/chainsaw have no flash lump; their candidates
     *  simply resolve to nothing. */
    fun flashCandidates(weapon: String): List<String> {
        val prefix = PREFIX[weapon] ?: return emptyList()
        return if (weapon == "super-shotgun") listOf(prefix + "FA0")
        else listOf(prefix.take(3) + "FA0")
    }

    /** Top-left in 320x200 space for [surface] with [raiseTics]
     *  remaining: authored offsets, pushed down while raising. */
    fun origin320(surface: Surface, raiseTics: Int): Pair<Int, Int> =
        (-surface.leftOffset) to
            (-surface.topOffset + raiseTics.coerceAtLeast(0) * RAISE_PIXELS_PER_TIC)

    /**
     * Host composition: view weapon over the 3D view, HUD over the
     * weapon. The single draw-order call site both host phases
     * (attract, playing) route through, so the order is pinned by
     * test rather than by two hand-ordered call pairs.
     */
    fun drawUnderHud(
        fb: FrameBuffer, sim: Simulator, graphics: Graphics?,
        drawHud: (FrameBuffer) -> Unit,
    ) {
        draw(fb, sim, graphics)
        drawHud(fb)
    }

    /** Host entry: draw the simulator's current weapon. */
    fun draw(fb: FrameBuffer, sim: Simulator, graphics: Graphics?) {
        if (graphics == null || sim.playerDead) return
        draw(
            fb, graphics, sim.currentWeapon,
            muzzleFlashTics = sim.muzzleFlashTics,
            raiseTics = sim.weaponRaiseTics,
        )
    }

    /**
     * Draw [weapon]'s view sprite into [fb] (any viewport size).
     * Idle frame A; while [muzzleFlashTics] > 0 the recoil frame B
     * replaces A when the WAD provides it and the flash patch draws
     * over the top. Missing lumps draw nothing (never a checker in
     * the player's face).
     */
    fun draw(
        fb: FrameBuffer, graphics: Graphics, weapon: String,
        muzzleFlashTics: Int = 0, raiseTics: Int = 0,
    ) {
        val prefix = PREFIX[weapon] ?: return
        val firing = muzzleFlashTics > 0
        val base = (if (firing) graphics.picture(prefix + "B0") else null)
            ?: graphics.picture(prefix + "A0") ?: return
        blitScaled(fb, base, raiseTics)
        if (firing) {
            val flash = flashCandidates(weapon)
                .firstNotNullOfOrNull { graphics.picture(it) }
            if (flash != null) blitScaled(fb, flash, raiseTics)
        }
    }

    /**
     * Blit [surface] from 320x200 authored space into [fb]: scale by
     * viewport height, center the 320-wide column like the anchored
     * status bar, clip at the status-bar top (drawn before the HUD,
     * which would cover that strip anyway) and at the frame edges.
     */
    private fun blitScaled(fb: FrameBuffer, surface: Surface, raiseTics: Int) {
        val scale = fb.height / 200.0
        val originX = (fb.width - 320 * scale) / 2.0
        val (x320, y320) = origin320(surface, raiseTics)
        val dstX0 = (originX + x320 * scale).roundToInt()
        val dstY0 = (y320 * scale).roundToInt()
        val dstW = (surface.width * scale).roundToInt().coerceAtLeast(1)
        val dstH = (surface.height * scale).roundToInt().coerceAtLeast(1)
        val barTop = fb.height - (SbarLayout.BAR_HEIGHT * scale).roundToInt()
        for (dy in 0 until dstH) {
            val y = dstY0 + dy
            if (y < 0 || y >= barTop || y >= fb.height) continue
            val srcY = dy * surface.height / dstH
            for (dx in 0 until dstW) {
                val x = dstX0 + dx
                if (x < 0 || x >= fb.width) continue
                val srcX = dx * surface.width / dstW
                if (!surface.isTransparent(srcX, srcY)) {
                    fb[x, y] = surface.pixel(srcX, srcY)
                }
            }
        }
    }
}
