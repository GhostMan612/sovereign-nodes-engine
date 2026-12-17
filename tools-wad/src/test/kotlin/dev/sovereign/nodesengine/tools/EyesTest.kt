package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.sim.DemoCmd
import dev.sovereign.nodesengine.sim.DemoCorpus
import dev.sovereign.nodesengine.sim.DemoHeader
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.VanillaDemo
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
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
