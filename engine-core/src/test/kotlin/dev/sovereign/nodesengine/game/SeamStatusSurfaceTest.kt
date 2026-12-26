package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Subsector
import dev.sovereign.nodesengine.wad.Thing
import dev.sovereign.nodesengine.wad.Vertex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * R22 lane02: GRAFTED / host-driven-fallback status surface.
 * R21 finding: EngineHost.status carried the per-cluster mode
 * but no UI/log rendered it outside the fatal-pack screen, so
 * device mode determination was behavioural only. These tests
 * pin the formatter (honest, fail-closed wording), the menu
 * strip renderer, and the Android host wiring (source scan,
 * same pattern as NoByoSafTest -- Android compile is CI).
 * Synthetic rooms only; no WAD payload, no playsim/SNSV read.
 */
class SeamStatusSurfaceTest {

    private fun room(
        name: String,
        exitOnEastWall: Boolean = true,
        distinctExits: Boolean = false,
    ): MapData {
        val w = 1024
        val h = 768
        val vertexes = listOf(
            Vertex(0, 0), Vertex(w, 0), Vertex(w, h), Vertex(0, h),
            Vertex(128, 128), Vertex(256, 128), Vertex(w, 384),
        )
        val sectors = listOf(
            Sector(0, 128, "FLOOR", "CEIL", 192, 0, 7),
            Sector(0, 128, "FLOOR", "CEIL", 160, 9, 0),
        )
        val sidedefs = (0..4).map { Sidedef(0, 0, "-", "-", "WALL", 0) } +
            listOf(
                Sidedef(0, 0, "-", "-", "WALL", 1),
                Sidedef(0, 0, "-", "-", "WALL", 1),
            )
        val linedefs = listOf(
            Linedef(0, 1, 1, 0, 5, 0, -1),
            if (distinctExits) {
                // East exit stops at mid-wall; authored wall
                // separates it from the north exit (sharing the
                // corner would be one R31 chain).
                Linedef(1, 6, 1, 11, 0, 1, -1)
            } else if (exitOnEastWall) {
                Linedef(1, 2, 1, 11, 0, 1, -1)
            } else Linedef(2, 3, 1, 11, 0, 1, -1),
        ) + (if (distinctExits) {
            listOf(Linedef(6, 2, 1, 0, 0, 1, -1))
        } else {
            emptyList()
        }) + listOf(
            // Distinct-exits fixture: a second exit assembly
            // on the north wall (no proof joins them, so
            // graft+airlock fail closed).
            if (distinctExits) Linedef(2, 3, 1, 11, 0, 1, -1)
            else Linedef(2, 3, 1, 0, 0, 2, -1),
            Linedef(3, 0, 1, 0, 0, 3, -1),
            Linedef(4, 5, 4, 0, 0, 4, 5),
            Linedef(5, 4, 1, 0, 0, 6, -1),
        )
        val segs = linedefs.indices.map { i ->
            Seg(linedefs[i].v1, linedefs[i].v2, 0, i, 0, 0)
        }
        return MapData(
            name = name,
            things = listOf(Thing(64, 64, 0, 1, 7)),
            linedefs = linedefs,
            sidedefs = sidedefs,
            vertexes = vertexes,
            segs = segs,
            subsectors = listOf(Subsector(segs.size, 0)),
            nodes = emptyList(),
            sectors = sectors,
            rejectSize = 1,
            blockmap = null,
            reject = byteArrayOf(0b0000_0010),
        )
    }

    private fun maps(
        mutate: (MutableMap<String, MapData>) -> Unit = {},
    ): Map<String, MapData> {
        val maps = listOf("E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5")
            .associateWith { room(it) }.toMutableMap()
        mutate(maps)
        return maps
    }

    private fun ready(result: SeamHostPrepareResult): SeamHostSession {
        assertTrue(result is SeamHostPrepareResult.Ready, "got $result")
        return (result as SeamHostPrepareResult.Ready).session
    }

    private fun grafted(): SeamHostSession = ready(
        SeamHost.prepareBaked(StitchBake.op1OpeningSpec(), maps()),
    )

    private fun fallback(): SeamHostSession = ready(
        // R29: a lone interior exit airlocks; true fallback
        // needs distinct assemblies with no spec choice.
        SeamHost.prepareBaked(
            StitchBake.op1OpeningSpec(),
            maps {
                it["E1M1"] = room(
                    "E1M1", exitOnEastWall = false, distinctExits = true,
                )
                it["E1M2"] = room(
                    "E1M2", exitOnEastWall = false, distinctExits = true,
                )
            },
        ),
    )

    private fun airlock(): SeamHostSession = ready(
        SeamHost.prepareBaked(
            StitchBake.op1OpeningSpec(),
            maps {
                it["E1M1"] = room("E1M1", exitOnEastWall = false)
                it["E1M2"] = room("E1M2", exitOnEastWall = false)
            },
        ),
    )

    @Test
    fun `grafted status and log lines name mode corridors and seams`() {
        val session = grafted()
        assertEquals(SeamHostMode.GRAFTED, session.mode)
        assertEquals(
            "SEAM OP1-E1M1-E1M3: GRAFTED CORRIDORS=${session.corridors.size}",
            session.statusLine(),
        )
        assertTrue(session.corridors.isNotEmpty())
        val log = session.logLine()
        assertTrue(log.startsWith(session.statusLine()), log)
        for (corridor in session.corridors) {
            assertTrue(corridor.seamId in log, log)
        }
        assertFalse("denial" in log, log)
        assertFalse("\n" in log, log)
    }

    @Test
    fun `fallback status is short and log carries denial reasons verbatim`() {
        val session = fallback()
        assertEquals(SeamHostMode.HOST_DRIVEN_FALLBACK, session.mode)
        assertTrue(session.denialReasons.isNotEmpty())
        assertEquals(
            "SEAM OP1-E1M1-E1M3: HOST-DRIVEN FALLBACK - GRAFT DENIED" +
                " REASONS=${session.denialReasons.size}",
            session.statusLine(),
        )
        val log = session.logLine()
        for (reason in session.denialReasons) {
            assertTrue(reason.replace(Regex("\\s+"), " ").trim() in log, log)
        }
        assertFalse("\n" in log, log)
        // HUD-safe: fits the 320-wide strip, TinyFont charset only.
        assertTrue(session.statusLine().length <= 76)
        assertTrue(
            session.statusLine().all {
                it in 'A'..'Z' || it in '0'..'9' || it in " -:=+"
            },
            session.statusLine(),
        )
    }

    @Test
    fun `void airlock status is labelled not grafted with reasons`() {
        val session = airlock()
        assertEquals(SeamHostMode.VOID_AIRLOCK, session.mode)
        assertEquals(
            "SEAM OP1-E1M1-E1M3: VOID AIRLOCK SEAMS=2 NOT GRAFTED",
            session.statusLine(),
        )
        assertFalse(": GRAFTED" in session.statusLine())
        assertTrue(session.statusLine().length <= 76)
        val log = session.logLine()
        assertTrue("SEAM:E1M1>E1M2=VOID_AIRLOCK" in log, log)
        for (reason in session.denialReasons) {
            assertTrue(reason in log, log)
        }
        // Detail lines keep the graft denial reasons visible.
        assertTrue(session.detailLines().size > 1)
    }

    @Test
    fun `no cluster prepared says single-map and order is caller order`() {
        assertEquals(
            listOf("SEAM: NO CLUSTER PREPARED - SINGLE-MAP"),
            SeamHost.statusLines(emptyList()),
        )
        assertEquals(
            SeamHost.statusLines(emptyList()),
            SeamHost.logLines(emptyList()),
        )
        val a = grafted()
        val b = fallback()
        assertEquals(
            listOf(b.statusLine(), a.statusLine()),
            SeamHost.statusLines(listOf(b, a)),
        )
        assertEquals(
            listOf(a.logLine(), b.logLine()),
            SeamHost.logLines(listOf(a, b)),
        )
    }

    @Test
    fun `inconsistent session never claims grafted`() {
        val good = grafted()
        // GRAFTED label contradicted by denial reasons / no graft.
        val lying = SeamHostSession(
            mode = SeamHostMode.GRAFTED,
            baked = good.baked,
            grafted = null,
            denialReasons = listOf("CORRIDOR synthetic: denied"),
            binding = good.binding,
        )
        assertEquals(
            "SEAM OP1-E1M1-E1M3: INCONSISTENT STATE - TREAT AS FALLBACK",
            lying.statusLine(),
        )
        assertFalse(": GRAFTED" in lying.statusLine())
        assertTrue("denied" in lying.logLine(), lying.logLine())
        // Fallback label with a graft attached is inconsistent too.
        val crossed = SeamHostSession(
            mode = SeamHostMode.HOST_DRIVEN_FALLBACK,
            baked = good.baked,
            grafted = good.grafted,
            denialReasons = emptyList(),
            binding = good.binding,
        )
        assertTrue("INCONSISTENT" in crossed.statusLine())
        // Fallback with no recorded reason says so, not "denied".
        val silent = SeamHostSession(
            mode = SeamHostMode.HOST_DRIVEN_FALLBACK,
            baked = good.baked,
            grafted = null,
            denialReasons = emptyList(),
            binding = good.binding,
        )
        assertEquals(
            "SEAM OP1-E1M1-E1M3: HOST-DRIVEN FALLBACK - NO DENIAL REASON",
            silent.statusLine(),
        )
    }

    @Test
    fun `seam status strip draws only in bottom margin and caps at three`() {
        val lines = SeamHost.statusLines(listOf(grafted(), fallback()))
        val fb = FrameBuffer()
        Screens.drawSeamStatus(fb, lines)
        var drawn = 0
        for (y in 0 until fb.height) for (x in 0 until fb.width) {
            if (fb[x, y] != 0) {
                drawn++
                assertTrue(y >= 178, "pixel above strip at $x,$y")
            }
        }
        assertTrue(drawn > 0, "strip drew nothing")
        // Lines past the cap are outside the bounded window,
        // never wrapped upward (R37 lane02: they are reached
        // by scrolling, not dropped -- see
        // SeamReadoutScrollTest). Window text is identical;
        // only the scrollbar thumb size differs by total.
        val three = FrameBuffer().also {
            Screens.drawSeamStatus(it, lines + lines)
        }
        val four = FrameBuffer().also {
            Screens.drawSeamStatus(it, lines + lines + lines)
        }
        for (y in 0 until 200) for (x in 0 until 313) {
            assertEquals(three[x, y], four[x, y], "pixel at $x,$y")
        }
        // Empty draws nothing (caller passes the single-map line).
        val empty = FrameBuffer().also { Screens.drawSeamStatus(it, emptyList()) }
        assertEquals(FrameBuffer().sha256(), empty.sha256())
    }

    @Test
    fun `detail lines surface actual denial reasons strip-safe`() {
        val session = fallback()
        val lines = session.detailLines()
        assertEquals(session.statusLine(), lines.first())
        assertTrue(lines.size > 1, "no reason lines: $lines")
        // Every reason's words survive sanitising/wrapping, in
        // order, recognisable against the verbatim log line.
        val joined = lines.drop(1).joinToString(" ")
            .replace(Regex(" +"), " ")
        for (reason in session.denialReasons) {
            val words = reason.uppercase()
                .replace(Regex("[^A-Z0-9 -:=+>/]"), " ")
                .replace(Regex(" +"), " ").trim()
            assertTrue(words in joined, "$words not in $joined")
        }
        assertTrue(lines.drop(1).any { it.trimStart().startsWith("DENY ") })
        for (line in lines) {
            assertTrue(line.length <= 76, line)
            assertTrue(
                line.all {
                    it in 'A'..'Z' || it in '0'..'9' || it in " -:=+>/"
                },
                line,
            )
        }
        // Grafted and empty surfaces stay single-line honest.
        assertEquals(listOf(grafted().statusLine()), grafted().detailLines())
        assertEquals(
            listOf("SEAM: NO CLUSTER PREPARED - SINGLE-MAP"),
            SeamHost.detailLines(emptyList()),
        )
        assertEquals(
            grafted().detailLines() + session.detailLines(),
            SeamHost.detailLines(listOf(grafted(), session)),
        )
    }

    @Test
    fun `pause strip geometry draws more lines above main-menu strip`() {
        val lines = SeamHost.detailLines(listOf(fallback(), fallback()))
        assertTrue(lines.size > 3, "fixture too short: $lines")
        val tall = FrameBuffer().also {
            Screens.drawSeamStatus(it, lines, maxLines = 9, topY = 134)
        }
        var minY = Int.MAX_VALUE
        var drawn = 0
        for (y in 0 until tall.height) for (x in 0 until tall.width) {
            if (tall[x, y] != 0) {
                drawn++
                if (y < minY) minY = y
                assertTrue(y >= 134, "pixel above pause strip at $x,$y")
            }
        }
        assertTrue(drawn > 0 && minY < 178, "minY=$minY drawn=$drawn")
        // Cap still drops whole lines: 3-line cap equals default.
        val capped = FrameBuffer().also {
            Screens.drawSeamStatus(it, lines, maxLines = 3, topY = 178)
        }
        val default = FrameBuffer().also {
            Screens.drawSeamStatus(it, lines)
        }
        assertEquals(default.sha256(), capped.sha256())
    }

    @Test
    fun `android host surfaces seam status in log menu pause and debug hud`() {
        val root = repoRoot()
        val host = File(
            root,
            "app-android/android/src/main/kotlin/" +
                "dev/sovereign/nodesengine/app/EngineHost.kt",
        ).readText()
        val main = File(
            root,
            "app-android/android/src/main/kotlin/" +
                "dev/sovereign/nodesengine/app/MainActivity.kt",
        ).readText()
        // Exposed lines + log surface (prepare/install/start/enter).
        assertTrue("val seamStatusLines" in host)
        assertTrue("SeamHost.statusLines(seamHosts.values)" in host)
        assertTrue("Log.i(LOG_TAG" in host)
        assertTrue("logSeamStatus(\"pack-install\")" in host)
        assertTrue("logSeamStatus(\"cluster-start\")" in host)
        assertTrue("logSeamStatus(\"seam-enter-next\")" in host)
        assertTrue("result.session.logLine()" in host)
        // Menu + pause strip, debug-HUD readout: detail lines
        // (actual denial reasons), not counts only (R27 lane B).
        assertTrue("val seamDetailLines" in host)
        assertTrue("SeamHost.detailLines(seamHosts.values)" in host)
        // R37 lane02: strips render the shared scroll offset.
        assertTrue("it, seamLines" in host)
        assertTrue("overlay, seamLines" in host)
        assertTrue("scrollOffset = seamReadout.clamp(" in host)
        assertTrue("host.seamDetailLines" in main)
    }

    private fun repoRoot(): File {
        val starts = mutableListOf<File>()
        System.getProperty("sne.repoRoot")?.let { starts += File(it) }
        starts += File(System.getProperty("user.dir"))
        runCatching {
            starts += File(
                javaClass.protectionDomain.codeSource.location.toURI(),
            )
        }
        for (start in starts) {
            var dir: File? = if (start.isDirectory) start else start.parentFile
            while (dir != null) {
                if (File(dir, "engine-core").isDirectory &&
                    File(dir, "app-android").isDirectory
                ) return dir
                dir = dir.parentFile
            }
        }
        error("repo root not found from $starts")
    }
}
