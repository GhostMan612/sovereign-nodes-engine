package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.wad.*
import java.io.File
import kotlin.system.exitProcess

/** WAD inspector CLI: header, lump dump, map stats. Read-only. */
object WadInspector {
    fun inspect(bytes: ByteArray): String = when (val result = WadParser.parse(bytes)) {
        is WadResult.Err -> "ERROR: ${result.error}"
        is WadResult.Ok -> buildString {
            val wad = result.wad
            appendLine("kind: ${wad.kind}")
            appendLine("lumps: ${wad.lumps.size}")
            appendLine("game mode (heuristic): ${wad.detectGameMode()}")
            appendLine("maps: ${wad.mapMarkers().joinToString(", ").ifEmpty { "(none)" }}")
            for (lump in wad.lumps) {
                appendLine(
                    "%4d %-8s %8d bytes%s".format(
                        lump.directoryIndex, lump.name, lump.size,
                        lump.namespace?.let { "  [$it]" } ?: "",
                    )
                )
            }
            // Map stats: lump sizes following each map marker.
            val mapLumps = setOf("THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS",
                "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP")
            var currentMap: String? = null
            for (lump in wad.lumps) {
                if (WadFile.isMapMarker(lump.name)) {
                    currentMap = lump.name
                    appendLine("map $currentMap:")
                } else if (currentMap != null && lump.name in mapLumps) {
                    appendLine("  %-8s %8d bytes".format(lump.name, lump.size))
                }
            }
        }
    }
}

fun main(args: Array<String>) {
    if (args.isNotEmpty() && args[0] == "svul-proof") {
        svulProofMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "svul-boom-proof") {
        svulBoomProofMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "svul-expansion-proof") {
        svulExpansionProofMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "render") {
        renderMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "arenapad-gate") {
        arenaPadGateMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "walk") {
        walkMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "campaign") {
        campaignMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "seam") {
        seamMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "demo") {
        demoMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "audit") {
        auditMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "audio") {
        audioMain(args)
        return
    }
    if (args.isNotEmpty() && args[0] == "view") {
        viewMain(args)
        return
    }
    if (args.isEmpty()) {
        println("usage: tools-wad <file.wad> [more.wad ...]")
        println("       tools-wad svul-proof <generated-svul.wad> <out.png>  (original SVUL in-engine proof)")
        println("       tools-wad svul-boom-proof <svul-sample.wad> <svul-expansion.wad> <out.png>  (SVUL ANIMATED/SWITCHES in-engine proof)")
        println("       tools-wad svul-expansion-proof <svul-sample.wad> <svul-expansion.wad> <out.png>  (SVUL expansion surfaces in-engine proof)")
        println("       tools-wad render <file.wad> <map> <x> <y> <angleDegrees> <out.png|out.ppm>")
        println("       tools-wad walk <file.wad> <map> <script.txt> <outdir>")
        println("       tools-wad view <file.wad> <map>   (desktop dev viewer)")
        println("       tools-wad campaign <file.wad> <script.txt> <outdir>")
        println("       tools-wad audio <file.wad> <map> <script.txt> <outdir>")
        println("       tools-wad demo <file.wad> [--eyes-every N] [--eyes-out dir] [DEMO1 ...]")
        println("       tools-wad audit <file.wad> [MAP ...]   (linedef texture-visibility audit)")
        return
    }
    for (path in args) {
        println("== $path")
        println(WadInspector.inspect(File(path).readBytes()))
    }
}

/**
 * ArenaPad bake gate (Round3, txt capture Round5):
 * tools-wad arenapad-gate <personal|distributable>
 *   [--pad-txt <padId>=<author.txt>]... [padId...]
 * Called by scripts/bake-pack.sh --pads/--pad-txt before any pack
 * bytes are copied. A declared pad passes ONLY with its verbatim
 * author txt present at bake: captured + hashed here (evidence
 * lines printed on success for the bake's verbatim copy + hash
 * re-verification), then permissionGate decides. Missing txt,
 * unknown/duplicate id, undeclared-pad txt, bad build kind, or a
 * PERSONAL_ONLY pad in a distributable build all exit 1; bake must
 * abort. No pads + no txt = pass.
 */
fun arenaPadGateMain(args: Array<String>) {
    val parsed = parseArenaPadGateArgs(args)
    if (parsed == null) {
        System.err.println(
            "usage: tools-wad arenapad-gate <personal|distributable> " +
                "[--pad-txt <padId>=<author.txt>]... [padId...]")
        exitProcess(1)
    }
    val (denials, evidence) = runArenaPadGate(parsed)
    if (denials.isNotEmpty()) {
        denials.forEach { System.err.println("arenapad-gate DENIED: $it") }
        exitProcess(1)
    }
    evidence.forEach { println(padTxtEvidenceLine(it)) }
    println("arenapad-gate ok build=${parsed.build} pads=${parsed.padIds.size}" +
        if (parsed.padIds.isEmpty()) " (none declared)"
        else " ${parsed.padIds.joinToString(",")}")
}
