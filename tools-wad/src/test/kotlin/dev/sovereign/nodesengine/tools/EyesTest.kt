package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.sim.DemoCmd
import dev.sovereign.nodesengine.sim.DemoCorpus
import dev.sovereign.nodesengine.sim.DemoHeader
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.VanillaDemo
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.SyntheticWad
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class EyesTest {
    private fun roomMap(middle: String): MapData {
        // Two sectors split by a two-sided line; opening 0..128.
        val sectors = listOf(
            Sector(0, 128, "FLOOR", "CEIL", 192, 0, 0),
            Sector(0, 128, "FLOOR", "CEIL", 192, 0, 0),
        )
        val sidedefs = listOf(
            Sidedef(0, 0, "-", "-", middle, 0),
            Sidedef(0, 0, "-", "-", middle, 1),
            Sidedef(0, 0, "-", "-", "WALL", 0),
        )
        val linedefs = listOf(
            Linedef(0, 1, 0, 0, 0, 0, 1), // two-sided split
            Linedef(1, 2, 1, 0, 0, 2, -1), // one-sided wall
            Linedef(2, 3, 1, 0, 0, -1, -1), // one-sided, no sidedef
        )
        return MapData(
            name = "E1M1",
            things = listOf(Thing(0, 0, 0, 1, 7)),
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = listOf(Vertex(0, -128), Vertex(0, 128), Vertex(256, 128), Vertex(256, -128)),
            segs = emptyList(), subsectors = emptyList(), nodes = emptyList(),
            sectors = sectors, rejectSize = 0, blockmap = null,
        )
    }

    @Test
    fun `audit flags opaque middle over opening, passes open doorway`() {
        val sealed = LinedefAudit.audit(roomMap("STARTAN3"))
        assertTrue(sealed.any { it.kind == "SEALED_OPENING_UNVERIFIED" && it.line == 0 },
            "sealed doorway suspect: $sealed")
        val open = LinedefAudit.audit(roomMap("-"))
        assertFalse(open.any { it.kind.startsWith("SEALED") }, "open doorway clean: $open")
    }

    @Test
    fun `audit downgrades animated curtain to info, keeps sealed suspects`() {
        // Lane05 r7 / B5 catalog: 229 of 287 SEALED_OPENING across
        // 68 Freedoom maps were intentional animated curtains.
        // They report as CURTAIN_OPENING info; a non-curtain opaque
        // middle over the same opening stays SEALED.
        for (curtain in listOf("WFALL1", "BFALL1", "SFALL1", "FIREBLU1",
            "FIRELAVA", "FIREWALA", "SLADRIP1")) {
            val findings = LinedefAudit.audit(roomMap(curtain))
            assertTrue(findings.any { it.kind == "CURTAIN_OPENING" && it.line == 0 },
                "$curtain curtain info: $findings")
            assertFalse(findings.any { it.kind.startsWith("SEALED") },
                "$curtain not sealed noise: $findings")
        }
        val sealed = LinedefAudit.audit(roomMap("PDUMMY"))
        assertTrue(sealed.any { it.kind.startsWith("SEALED") && it.line == 0 },
            "PDUMMY placeholder stays a sealed suspect: $sealed")
    }

    @Test
    fun `audit flags closed two-sided line with no face texture`() {
        // R13 lane01: a shut door (back sector ceiling == floor,
        // opening 0) renders as a solid wall whose face is the
        // middle texture, falling back to upper. Both "-" renders
        // the missing-texture checker, but every audit check was
        // guarded by opening > 0 and MISSING_MIDDLE only covered
        // one-sided lines, so it audited clean.
        fun closedMap(
            frontMiddle: String, frontUpper: String,
            backMiddle: String = "-", backUpper: String = "-",
            backFloor: Int = 0, backCeil: Int = 0,
        ): MapData {
            val sectors = listOf(
                Sector(0, 128, "FLOOR", "CEIL", 192, 0, 0),
                Sector(backFloor, backCeil, "FLOOR", "CEIL", 192, 0, 0),
            )
            val sidedefs = listOf(
                Sidedef(0, 0, frontUpper, "-", frontMiddle, 0),
                Sidedef(0, 0, backUpper, "-", backMiddle, 1),
            )
            return MapData(
                name = "E1M1",
                things = listOf(Thing(0, 0, 0, 1, 7)),
                linedefs = listOf(Linedef(0, 1, 4, 1, 0, 0, 1)),
                sidedefs = sidedefs,
                vertexes = listOf(Vertex(0, -128), Vertex(0, 128)),
                segs = emptyList(), subsectors = emptyList(), nodes = emptyList(),
                sectors = sectors, rejectSize = 0, blockmap = null,
            )
        }
        // Textureless shut door: one finding, front side only — the
        // door sector itself (ceiling == floor) sees no face.
        val bare = LinedefAudit.audit(closedMap("-", "-"))
        assertEquals(1, bare.count { it.kind == "MISSING_CLOSED_FACE" && it.line == 0 },
            "bare closed door flagged once: $bare")
        assertTrue(bare.single { it.kind == "MISSING_CLOSED_FACE" }.detail.startsWith("front"),
            "front side only: $bare")
        // Door face on upper with middle="-" is the legitimate
        // authored form; face on middle is equally fine.
        assertFalse(LinedefAudit.audit(closedMap("-", "DOOR1"))
            .any { it.kind == "MISSING_CLOSED_FACE" }, "upper door face clean")
        assertFalse(LinedefAudit.audit(closedMap("DOOR1", "-"))
            .any { it.kind == "MISSING_CLOSED_FACE" }, "middle door face clean")
        // Opening < 0 (back floor above front ceiling): both
        // sectors are standable, both faces render, both flag.
        val stepped = LinedefAudit.audit(
            closedMap("-", "-", backFloor = 160, backCeil = 192))
        assertEquals(2, stepped.count { it.kind == "MISSING_CLOSED_FACE" },
            "both faces of a past-ceiling step flagged: $stepped")
        // An open doorway is not a closed face.
        assertFalse(LinedefAudit.audit(roomMap("-"))
            .any { it.kind == "MISSING_CLOSED_FACE" }, "open doorway clean")
    }

    @Test
    fun `stuck detector fires once per cooldown while moving`() {
        val d = StuckDetector(windowTics = 70, minDisplacement = 8.0, cooldownTics = 70)
        var firedAt = -1
        for (tic in 0..200) {
            if (d.feed(tic, 100.0, 100.0, moving = true) && firedAt < 0) firedAt = tic
        }
        assertEquals(70, firedAt)
        assertEquals(2, d.events) // t=70 and t=140, cooldown suppresses rest
        val moving = StuckDetector()
        var any = false
        for (tic in 0..200) {
            if (moving.feed(tic, tic * 4.0, 0.0, moving = true)) any = true
        }
        assertFalse(any, "real movement never reads stuck")
        val idle = StuckDetector()
        var idleFired = false
        for (tic in 0..200) {
            if (idle.feed(tic, 0.0, 0.0, moving = false)) idleFired = true
        }
        assertFalse(idleFired, "standing still on purpose is not stuck")
    }

    @Test
    fun `stuck detector window does not span idle or turn tics`() {
        // Lane10 regression (7/7 walks): probe script wait 35 +
        // pano turn 120 (forward/side 0) then run 70 forward fired
        // STUCK at tic 156, one tic into real movement, because the
        // window reached back across the idle panorama. Same after
        // use + wait 35 at tic 263. Neither may fire now.
        val d = StuckDetector(windowTics = 70, minDisplacement = 8.0, cooldownTics = 70)
        var y = 0.0
        for (tic in 0..155) { // wait + turn-in-place panorama
            assertFalse(d.feed(tic, 0.0, y, moving = false), "idle tic $tic")
        }
        for (tic in 156..225) { // forward 70, real progress ~7u/tic
            y += 7.0
            assertFalse(d.feed(tic, 0.0, y, moving = true), "fwd tic $tic")
        }
        for (tic in 226..262) { // use + wait, momentum slide
            y += 2.0
            assertFalse(d.feed(tic, 0.0, y, moving = false), "use-wait tic $tic")
        }
        for (tic in 263..332) { // forward 70 again
            y += 7.0
            assertFalse(d.feed(tic, 0.0, y, moving = true), "fwd2 tic $tic")
        }
        assertEquals(0, d.events)

        // Idle first, then genuinely stuck: fires only after a full
        // window of continuous commanded movement, not on tic one.
        val stuckAfterIdle = StuckDetector(windowTics = 70, minDisplacement = 8.0, cooldownTics = 70)
        for (tic in 0..155) stuckAfterIdle.feed(tic, 0.0, 0.0, moving = false)
        var firedAt = -1
        for (tic in 156..300) {
            if (stuckAfterIdle.feed(tic, 0.0, 0.0, moving = true) && firedAt < 0) firedAt = tic
        }
        assertEquals(156 + 70, firedAt)

        // One idle tic mid-run restarts the evidence window.
        val interrupted = StuckDetector(windowTics = 70, minDisplacement = 8.0, cooldownTics = 70)
        for (tic in 0..69) {
            assertFalse(interrupted.feed(tic, 0.0, 0.0, moving = true), "pre-idle $tic")
        }
        interrupted.feed(70, 0.0, 0.0, moving = false)
        var refiredAt = -1
        for (tic in 71..200) {
            if (interrupted.feed(tic, 0.0, 0.0, moving = true) && refiredAt < 0) refiredAt = tic
        }
        assertEquals(71 + 70, refiredAt)
        assertEquals(1, interrupted.events)

        // A break in the per-tic feed (pause/restart/sparse caller)
        // also restarts the window instead of spanning the gap.
        val gapped = StuckDetector(windowTics = 70, minDisplacement = 8.0, cooldownTics = 70)
        for (tic in 0..69) gapped.feed(tic, 0.0, 0.0, moving = true)
        var gapFiredAt = -1
        for (tic in 500..620) {
            if (gapped.feed(tic, 0.0, 0.0, moving = true) && gapFiredAt < 0) gapFiredAt = tic
        }
        assertEquals(500 + 70, gapFiredAt)
    }

    @Test
    fun `capture renders at sim tic so animated sprites advance`() {
        // Lane08: capture used tic=0, freezing animated decor/pickup
        // frames (and sky scroll/fire) in every eyes proof frame while
        // the host passes sim.tic. BON1 A=92, C=93; at tic 16 the
        // A-D cycle (8 tics/frame) must show frame C.
        fun picture(value: Int): ByteArray {
            val out = ByteArrayOutputStream()
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            fun le32(v: Int) { le16(v and 0xFFFF); le16((v shr 16) and 0xFFFF) }
            le16(16); le16(16); le16(8); le16(16)
            var offset = 8 + 16 * 4
            repeat(16) { le32(offset); offset += 1 + 1 + 1 + 16 + 1 + 1 }
            repeat(16) {
                out.write(0); out.write(16); out.write(0)
                repeat(16) { out.write(value) }
                out.write(0); out.write(0xFF)
            }
            return out.toByteArray()
        }
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val wadBytes = SyntheticWad.build(lumps = listOf(
            "PLAYPAL" to playpal,
            "BON1A0" to picture(92),
            "BON1C0" to picture(93),
        ))
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = MapData(
            name = "E1M1",
            things = listOf(Thing(0, 0, 0, 1, 7), Thing(64, 0, 0, 2014, 7)),
            linedefs = emptyList(), sidedefs = emptyList(),
            vertexes = listOf(Vertex(-128, 128), Vertex(128, 128),
                Vertex(128, -128), Vertex(-128, -128)),
            segs = emptyList(), subsectors = emptyList(), nodes = emptyList(),
            sectors = listOf(Sector(0, 128, "FLOOR", "CEIL", 255, 0, 0)),
            rejectSize = 0, blockmap = null,
        )
        val sim = Simulator(map, Walk.registries(), seed = 42)
        repeat(16) { sim.tick(TicCmd()) }
        val hashBefore = sim.stateHash()
        val cap = Eyes.capture(sim, map, Graphics(wad), "interval")
        assertEquals(hashBefore, sim.stateHash(), "capture never touches sim hash")
        val img = ImageIO.read(cap.framePng.inputStream())
        var frameA = 0; var frameC = 0
        for (y in 0 until img.height) for (x in 0 until img.width) {
            when (img.getRGB(x, y) and 0xFFFFFF) {
                0x5C5C5C -> frameA++ // palette 92 grayscale
                0x5D5D5D -> frameC++ // palette 93 grayscale
            }
        }
        assertTrue(frameC > 10, "tic16 capture shows BON1 frame C: C=$frameC A=$frameA")
        assertEquals(0, frameA, "frame A frozen capture is gone")
    }

    @Test
    fun `contact sheet stacks captures`() {
        fun png1(): ByteArray {
            val out = ByteArrayOutputStream()
            ImageIO.write(BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out)
            return out.toByteArray()
        }
        val caps = listOf(
            Eyes.Capture(0, "interval", png1(), png1(), "{}", "tic=0"),
            Eyes.Capture(35, "STUCK", png1(), png1(), "{}", "tic=35 STUCK"),
        )
        val sheet = ImageIO.read(Eyes.contactSheet(caps).inputStream())
        assertEquals(520, sheet.width)
        assertEquals(444, sheet.height)
    }

    @Test
    fun `demo observer does not change corpus hash`() {
        val demo = VanillaDemo(
            header = DemoHeader(version = 109, skill = 4, episode = 1, map = 1),
            tics = List(140) { listOf(DemoCmd(TicCmd(forward = 50))) },
        )
        val map = roomMap("-")
        val plain = DemoCorpus.run(demo, map, Walk.registries())
        var observed = 0
        val watched = DemoCorpus.run(demo, map, Walk.registries(),
            observer = { _, _, _ -> observed++ })
        assertEquals(140, observed)
        assertEquals(plain.finalHash, watched.finalHash)
        assertEquals(plain.ticsRun, watched.ticsRun)
    }
}
