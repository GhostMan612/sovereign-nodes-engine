package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.core.BuildKind
import dev.sovereign.nodesengine.core.PadTxt
import dev.sovereign.nodesengine.core.PadTxtEvidence
import dev.sovereign.nodesengine.core.arenaPadBakeDenials
import java.io.File

/**
 * Bake-side capture of community pad author txts (Round5 lane03).
 * The operator points the bake at the verbatim txt from the release
 * zip on the bake machine (`--pad-txt <padId>=<path>`, repeatable);
 * this reads + hashes those exact bytes and hands ONLY evidence
 * (padId, basename, sha256, size) to the permission gate. Txt
 * content is never printed, logged, or committed; bake-pack.sh
 * copies the file verbatim into the personal pack (pad-<padId>.txt,
 * role pad-txt) and re-verifies the copy against the hash printed
 * here, so the hashed txt is the txt in the pack. This is a
 * bake-time operator input on Glenn's machine, not a runtime
 * BYO/import path: the shipped app still boots straight from the
 * baked pack with no picker.
 */
sealed interface PadTxtCapture {
    data class Ok(val evidence: PadTxtEvidence) : PadTxtCapture
    data class Err(val message: String) : PadTxtCapture
}

/** Capture one author txt. Fail-closed: missing/non-file/empty/
 *  oversize/non-.txt/binary (NUL byte = wrong file, e.g. a renamed
 *  WAD) all deny. Hash is over the bytes read here; size is their
 *  length, so a file changing mid-read cannot fake the pair. */
fun capturePadTxt(padId: String, file: File): PadTxtCapture {
    if (!file.name.endsWith(".txt", ignoreCase = true))
        return PadTxtCapture.Err("$padId: author txt must be a .txt file: ${file.name}")
    if (!file.isFile)
        return PadTxtCapture.Err("$padId: author txt not found (regular file required): ${file.name}")
    if (file.length() > PadTxt.MAX_TXT_BYTES)
        return PadTxtCapture.Err(
            "$padId: author txt ${file.length()} bytes > cap ${PadTxt.MAX_TXT_BYTES} (wrong file?)")
    val bytes = try {
        file.readBytes()
    } catch (e: Exception) {
        return PadTxtCapture.Err("$padId: author txt unreadable: ${file.name} (${e.javaClass.simpleName})")
    }
    if (bytes.isEmpty())
        return PadTxtCapture.Err("$padId: author txt is empty: ${file.name}")
    if (bytes.size.toLong() > PadTxt.MAX_TXT_BYTES)
        return PadTxtCapture.Err("$padId: author txt grew past cap while reading: ${file.name}")
    if (bytes.any { it == 0.toByte() })
        return PadTxtCapture.Err(
            "$padId: author txt contains NUL bytes (binary/wrong file?): ${file.name}")
    val evidence = PadTxtEvidence(
        padId = padId,
        txtFileName = file.name,
        sha256 = PadTxt.sha256Hex(bytes),
        sizeBytes = bytes.size.toLong(),
    )
    PadTxt.evidenceError(evidence)?.let {
        return PadTxtCapture.Err("$padId: captured txt invalid: $it")
    }
    return PadTxtCapture.Ok(evidence)
}

data class ArenaPadGateArgs(
    val build: BuildKind,
    val padIds: List<String>,
    /** padId -> operator-supplied txt path, declaration order. */
    val padTxtPaths: List<Pair<String, String>>,
)

/** Parse `arenapad-gate <personal|distributable>
 *  [--pad-txt <padId>=<path>]... [padId...]`. Null = bad usage
 *  (caller exits 1). The path may contain '=' and spaces (one argv
 *  token); the padId is everything before the first '='. */
fun parseArenaPadGateArgs(args: Array<String>): ArenaPadGateArgs? {
    val build = when (args.getOrNull(1)?.lowercase()) {
        "personal" -> BuildKind.PERSONAL
        "distributable" -> BuildKind.DISTRIBUTABLE
        else -> return null
    }
    val padIds = mutableListOf<String>()
    val padTxtPaths = mutableListOf<Pair<String, String>>()
    var i = 2
    while (i < args.size) {
        val arg = args[i]
        when {
            arg == "--pad-txt" -> {
                val spec = args.getOrNull(i + 1) ?: return null
                val cut = spec.indexOf('=')
                if (cut <= 0 || cut == spec.length - 1) return null
                padTxtPaths += spec.substring(0, cut) to spec.substring(cut + 1)
                i += 2
            }
            arg.startsWith("--") -> return null
            else -> { padIds += arg; i++ }
        }
    }
    return ArenaPadGateArgs(build, padIds, padTxtPaths)
}

/** Full gate verdict: capture every supplied txt, then the core
 *  evidence gate. Capture failures are denials, never skipped.
 *  Returns (denials, evidence) — evidence is only meaningful when
 *  denials is empty; bake-pack.sh keys its verbatim copy + hash
 *  re-verification off the printed evidence lines. */
fun runArenaPadGate(parsed: ArenaPadGateArgs): Pair<List<String>, List<PadTxtEvidence>> {
    val denials = mutableListOf<String>()
    val evidence = mutableListOf<PadTxtEvidence>()
    val captureFailed = mutableSetOf<String>()
    for ((padId, path) in parsed.padTxtPaths) {
        when (val capture = capturePadTxt(padId, File(path))) {
            is PadTxtCapture.Ok -> evidence += capture.evidence
            is PadTxtCapture.Err -> { denials += capture.message; captureFailed += padId }
        }
    }
    // A failed capture already denies that pad; don't also report it
    // as "not captured".
    denials += arenaPadBakeDenials(parsed.padIds, parsed.build, evidence)
        .filterNot { denial ->
            captureFailed.any { denial.startsWith("$it: verbatim author txt not captured") }
        }
    return denials to evidence
}

/** Machine-readable evidence line for bake-pack.sh. Hash/name/size
 *  only — no txt content, no operator path. */
fun padTxtEvidenceLine(ev: PadTxtEvidence): String =
    "pad-txt padId=${ev.padId} file=${PadTxt.packName(ev.padId)} " +
        "sha256=${ev.sha256} bytes=${ev.sizeBytes}"
