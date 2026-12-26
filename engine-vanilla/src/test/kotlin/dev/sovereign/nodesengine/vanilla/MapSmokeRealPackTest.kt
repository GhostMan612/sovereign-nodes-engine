package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.game.MapSmoke
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Round 28 lane B real-pack leg of the 196-map smoke gate:
 * opt-in only, packs supplied out-of-band, read never written,
 * no WAD payload enters the repo (CI runs synthetic fixtures
 * in engine-core MapSmokeTest).
 *
 * Supply packs via -Dsmoke.wads=<path[:path...]> or env
 * SMOKE_WADS (path-separator list); -Dfreedoom.wad / env
 * FREEDOOM_WAD (the R27 census knob) is honoured as a single
 * pack. Pack label = file name, so a Master Levels file named
 * e.g. ATTACK.WAD also feeds its secret-branch roster slot.
 * Without a readable pack this returns early (pass, gate not
 * run -- CI baseline forbids skipped tests, mirroring
 * GraftDenialCensusTest).
 *
 * Assertions are the gate itself: every present map boots and
 * ticks clean (no FAIL findings) and every graft denial is
 * audit-classified. Which clusters graft, which maps are
 * absent, and advisory findings are pack geometry: printed in
 * the grouped root-cause table, not asserted.
 */
class MapSmokeRealPackTest {

    @Test
    fun smokeSuppliedPacks() {
        val spec = System.getProperty("smoke.wads")
            ?: System.getenv("SMOKE_WADS")
            ?: System.getProperty("freedoom.wad")
            ?: System.getenv("FREEDOOM_WAD")
        if (spec.isNullOrBlank()) {
            println("SMOKE not run: no -Dsmoke.wads supplied")
            return
        }
        val packs = spec.split(File.pathSeparator)
            .filter { it.isNotBlank() }
            .mapNotNull { path ->
                val file = File(path)
                if (!file.isFile) {
                    println("SMOKE pack not readable: $path")
                    null
                } else {
                    when (val r = WadParser.parse(file.readBytes())) {
                        is WadResult.Ok -> file.name to r.wad
                        is WadResult.Err -> {
                            println("SMOKE pack parse failed: " +
                                "$path ${r.error}")
                            null
                        }
                    }
                }
            }
        if (packs.isEmpty()) {
            println("SMOKE not run: no readable pack in spec")
            return
        }
        val registries = EngineRegistries()
        VanillaContent.registerInto(registries)
        val report = MapSmoke.run(packs, registries)
        println(report.groupedTable())
        check(report.maps.size == 196) {
            "roster ${report.maps.size} != 196"
        }
        check(report.failures.isEmpty()) {
            "smoke failures: " + report.failures.joinToString {
                "${it.entry.id}=${it.findings}"
            }
        }
        check(report.unclassifiedDenials.isEmpty()) {
            "unclassified graft denials: " +
                report.unclassifiedDenials.map { it.verbatim }
        }
    }
}
