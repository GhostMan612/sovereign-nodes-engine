package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.game.Hud
import dev.sovereign.nodesengine.game.SbarLayout
import dev.sovereign.nodesengine.game.ViewWeapon
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.render.Viewport
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * R75: headless frames (Walk marks + Eyes captures) must show the
 * per-lump sky and the view weapon, like the device host.
 * Synthetic room, F_SKY1 ceiling; SKY1..SKY5 are solid flats with
 * distinct palette indices 21..25, pistol patch is index 201.
 * PLAYPAL is identity-grey, so PNG grey value == palette index.
 */
class HeadlessSkyWeaponTest {
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }
    private fun ByteArrayOutputStream.le16(v: Int) {
        write(v and 0xFF); write((v shr 8) and 0xFF)
    }
    private fun ByteArrayOutputStream.le32(v: Int) {
        for (i in 0..3) write((v shr (8 * i)) and 0xFF)
    }
    private fun ByteArrayOutputStream.name8(name: String) {
        val b = ByteArray(8); name.toByteArray(Charsets.US_ASCII).copyInto(b); write(b)
    }
    private fun picture(w: Int, h: Int, left: Int, top: Int, value: Int) = lump {
        le16(w); le16(h); le16(left); le16(top)
        var offset = 8 + w * 4
        repeat(w) { le32(offset); offset += h + 5 }
        repeat(w) {
            write(0); write(h); write(0); repeat(h) { write(value) }; write(0); write(0xFF)
        }
    }

    private fun roomWad(mapName: String, umapSky: String? = null): ByteArray {
        val graphics = mutableListOf(
            "PLAYPAL" to ByteArray(14 * 768) { (it % 768 / 3).toByte() },
            "COLORMAP" to ByteArray(34 * 256) { (it % 256).toByte() },
            "PNAMES" to lump { le32(1); name8("WALLP") },
            "TEXTURE1" to lump {
                le32(1); le32(8)
                name8("WALLTEX"); le32(0); le16(64); le16(64); le32(0); le16(1)
                le16(0); le16(0); le16(0); le16(0); le16(0)
            },
            "WALLP" to picture(64, 64, 0, 0, 60),
            "PISGA0" to picture(58, 62, -126, -106, 201),
            "F_START" to ByteArray(0),
            "FLOOR1" to ByteArray(4096) { 40 },
            "F_SKY1" to ByteArray(4096) { 0 },
            "F_END" to ByteArray(0),
        )
        // Solid sky flats (texture/flat interchange), SKYn = 20+n.
        for (n in 1..5) graphics += "SKY$n" to ByteArray(4096) { (20 + n).toByte() }
        if (umapSky != null) {
            graphics += "UMAPINFO" to
                "MAP $mapName {\n  skytexture = \"$umapSky\"\n}\n"
                    .toByteArray(Charsets.US_ASCII)
        }
        // 1024x1024: east wall far enough that the sky ceiling
        // strip is visible above it (a 256 room's wall fills frame).
        val vertexes = listOf(-512 to 512, 512 to 512, 512 to -512, -512 to -512)
        val lines = listOf(1 to 2, 2 to 3, 3 to 0, 0 to 1)
        val map = listOf(
            mapName to ByteArray(0),
            "THINGS" to lump {
                listOf(intArrayOf(0, 0, 0, 1, 7)).forEach { t -> t.forEach { le16(it) } }
            },
            "LINEDEFS" to lump {
                lines.forEachIndexed { i, (v1, v2) ->
                    le16(v1); le16(v2); le16(0); le16(0); le16(0); le16(i); le16(0xFFFF)
                }
            },
            "SIDEDEFS" to lump {
                repeat(4) {
                    le16(0); le16(0); name8("-"); name8("-"); name8("WALLTEX"); le16(0)
                }
            },
            "VERTEXES" to lump { vertexes.forEach { le16(it.first); le16(it.second) } },
            "SEGS" to lump {
                lines.forEachIndexed { i, (v1, v2) ->
                    listOf(v1, v2, 0, i, 0, 0).forEach { le16(it) }
                }
            },
            "SSECTORS" to lump { le16(4); le16(0) },
            "NODES" to ByteArray(0),
            "SECTORS" to lump {
                le16(0); le16(128); name8("FLOOR1"); name8("F_SKY1")
                le16(255); le16(0); le16(0)
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump { le16(-512); le16(-512); le16(2); le16(2) },
        )
        return SyntheticWad.build(lumps = graphics + map)
    }

    private fun greyCount(png: ByteArray, value: Int): Int {
        val img = ImageIO.read(ByteArrayInputStream(png))
        var count = 0
        for (y in 0 until img.height) for (x in 0 until img.width) {
            if ((img.getRGB(x, y) and 0xFF) == value) count++
        }
        return count
    }

    private fun walkFrame(wad: ByteArray, mapName: String): Walk.Outcome.Ok {
        val outcome = Walk.walk(wad, mapName, "frame start")
        assertTrue(outcome is Walk.Outcome.Ok, "walk ok: $outcome")
        return outcome as Walk.Outcome.Ok
    }

    @Test
    fun `merged lump without umapinfo renders its declared sky not sky1`() {
        // E9M9 -> SKY5 (25); negative control: SKY1 (21) absent.
        val png = walkFrame(roomWad("E9M9"), "E9M9").pngs.getValue("start")
        assertTrue(greyCount(png, 25) > 500, "SKY5 sky: ${greyCount(png, 25)}")
        assertEquals(0, greyCount(png, 21), "wrong sky SKY1 must not appear")
        // E9M3 -> SKY2 (22), E8M1 -> SKY5 (25).
        val e9m3 = walkFrame(roomWad("E9M3"), "E9M3").pngs.getValue("start")
        assertTrue(greyCount(e9m3, 22) > 500, "SKY2 sky: ${greyCount(e9m3, 22)}")
        assertEquals(0, greyCount(e9m3, 21), "wrong sky SKY1 must not appear")
        val e8m1 = walkFrame(roomWad("E8M1"), "E8M1").pngs.getValue("start")
        assertTrue(greyCount(e8m1, 25) > 500, "SKY5 sky: ${greyCount(e8m1, 25)}")
    }

    @Test
    fun `umapinfo skytexture wins over merged lump fallback`() {
        // Declared SKY3 (23) on E9M9 beats the SKY5 fallback.
        val png = walkFrame(roomWad("E9M9", umapSky = "SKY3"), "E9M9")
            .pngs.getValue("start")
        assertTrue(greyCount(png, 23) > 500, "declared SKY3: ${greyCount(png, 23)}")
        assertEquals(0, greyCount(png, 25), "fallback SKY5 must not appear")
        assertEquals(0, greyCount(png, 21), "wrong sky SKY1 must not appear")
    }

    @Test
    fun `umapinfo wiring leaves strict state hash unchanged`() {
        val bare = walkFrame(roomWad("E9M9"), "E9M9").result
        val declared = walkFrame(roomWad("E9M9", umapSky = "SKY3"), "E9M9").result
        assertEquals(bare.finalStateHash, declared.finalStateHash,
            "cosmetic sky must not move playsim hash")
        assertNotEquals(bare.frames[0].frameSha256, declared.frames[0].frameSha256,
            "frame must actually change with the declared sky")
    }

    @Test
    fun `walk and eyes frames composite the view weapon`() {
        val eyes = EyesRecorder(0)
        val outcome = Walk.walk(roomWad("E9M9"), "E9M9", "frame start", eyes = eyes)
        assertTrue(outcome is Walk.Outcome.Ok, "walk ok: $outcome")
        val png = (outcome as Walk.Outcome.Ok).pngs.getValue("start")
        assertTrue(greyCount(png, 201) > 1000,
            "pistol pixels in walk frame: ${greyCount(png, 201)}")
        assertTrue(eyes.captures.isNotEmpty(), "eyes captured")
        val eyesPng = eyes.captures.first().framePng
        assertTrue(greyCount(eyesPng, 201) > 1000,
            "pistol pixels in eyes frame: ${greyCount(eyesPng, 201)}")
        assertTrue(greyCount(eyesPng, 25) > 500,
            "SKY5 in eyes frame: ${greyCount(eyesPng, 25)}")
    }

    /**
     * R76: headless frames must carry the status bar, composed
     * exactly like EngineHost (weapon under HUD, anchored bar).
     * The synthetic WAD has no STBAR lump, so the bar background
     * is Hud.BAR_BG (96); the pistol patch is index 201.
     */
    @Test
    fun `walk and eyes frames draw status bar over weapon like host`() {
        val eyes = EyesRecorder(0)
        val outcome = Walk.walk(roomWad("E9M9"), "E9M9", "frame start", eyes = eyes)
        assertTrue(outcome is Walk.Outcome.Ok, "walk ok: $outcome")
        for ((label, png) in listOf(
            "walk" to (outcome as Walk.Outcome.Ok).pngs.getValue("start"),
            "eyes" to eyes.captures.first().framePng,
        )) {
            val img = ImageIO.read(ByteArrayInputStream(png))
            var barBg = 0; var weaponInBar = 0; var weaponAboveBar = 0
            for (y in 0 until img.height) for (x in 0 until img.width) {
                val v = img.getRGB(x, y) and 0xFF
                if (y >= SbarLayout.BAR_Y) {
                    if (v == Hud.BAR_BG) barBg++
                    if (v == 201) weaponInBar++
                } else if (v == 201) weaponAboveBar++
            }
            assertTrue(barBg > 5000, "$label status-bar pixels: $barBg")
            assertTrue(weaponAboveBar > 1000,
                "$label pistol above bar: $weaponAboveBar")
            assertEquals(0, weaponInBar,
                "$label weapon must not paint over the status bar")
        }
    }

    @Test
    fun `renderFrame equals manual host composition pixel for pixel`() {
        val wad = (WadParser.parse(roomWad("E9M9")) as WadResult.Ok).wad
        val graphics = Graphics(wad)
        val map = (MapLoader.load(wad, "E9M9") as MapResult.Ok).map
        val sim = Simulator(map, Walk.registries(), 42, 4)

        val headless = Eyes.renderFrame(sim, graphics)

        // EngineHost order: 3D view, weapon under anchored HUD.
        val host = Renderer.render(sim.toMapData(), graphics, sim.camera(), tic = sim.tic)
        ViewWeapon.drawUnderHud(host, sim, graphics) { hudFrame ->
            Hud.drawStatusBarAnchored(hudFrame, sim, graphics)
        }
        assertEquals(host.sha256(), headless.sha256(),
            "headless frame must match host composition exactly")

        // Draw-order pin: the bar strip is byte-identical to a
        // HUD-only bar (HUD drawn last, weapon never over it),
        // and differs from the pre-R76 weapon-only composition.
        val hudOnly = FrameBuffer()
        Hud.drawStatusBarAnchored(hudOnly, sim, graphics)
        for (y in SbarLayout.BAR_Y until 200) for (x in 0 until 320) {
            assertEquals(hudOnly[x, y], headless[x, y],
                "bar pixel ($x,$y) must be the HUD's, drawn last")
        }
        val weaponOnly = Renderer.render(
            sim.toMapData(), graphics, sim.camera(), tic = sim.tic)
        ViewWeapon.draw(weaponOnly, sim, graphics)
        assertNotEquals(weaponOnly.sha256(), headless.sha256(),
            "status bar must actually change the frame (R76)")
    }

    @Test
    fun `renderFrame honors custom camera and viewport with hud and weapon`() {
        // R80: test-player shots stand a camera elsewhere at
        // 960x540 and used bare Renderer.render, dropping weapon,
        // status bar, and declared sky. The camera/viewport form
        // must compose exactly like the host at that size.
        val wad = (WadParser.parse(roomWad("E9M9")) as WadResult.Ok).wad
        val graphics = Graphics(wad)
        val map = (MapLoader.load(wad, "E9M9") as MapResult.Ok).map
        val sim = Simulator(map, Walk.registries(), 42, 4)
        // Offset toward the east wall: the room is a symmetric
        // square, so a pure 180-degree turn renders identically.
        val camera = Camera(sim.xUnits + 384.0, sim.yUnits, sim.angleDegrees)
        val viewport = Viewport(960, 540)
        val hashBefore = sim.stateHash()

        val shot = Eyes.renderFrame(sim, graphics, camera, viewport)
        assertEquals(960, shot.width)
        assertEquals(540, shot.height)
        assertEquals(hashBefore, sim.stateHash(), "capture never touches sim hash")

        val host = Renderer.render(sim.toMapData(), graphics, camera,
            tic = sim.tic, viewport = viewport)
        ViewWeapon.drawUnderHud(host, sim, graphics) { hudFrame ->
            Hud.drawStatusBarAnchored(hudFrame, sim, graphics)
        }
        assertEquals(host.sha256(), shot.sha256(),
            "custom-camera shot must match host composition exactly")

        val bare = Renderer.render(sim.toMapData(), graphics, camera,
            tic = sim.tic, viewport = viewport)
        assertNotEquals(bare.sha256(), shot.sha256(),
            "weapon+status bar must actually change the shot (R80)")
        assertNotEquals(
            Eyes.renderFrame(sim, graphics, viewport = viewport).sha256(),
            shot.sha256(), "custom camera must change the view")
    }
}
