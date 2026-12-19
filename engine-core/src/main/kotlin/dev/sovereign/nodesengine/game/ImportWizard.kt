package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.wad.GameMode
import dev.sovereign.nodesengine.wad.WadKind
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import dev.sovereign.nodesengine.wad.detectGameMode

/**
 * M11 SAF import wizard completion: pick -> validate -> classify ->
 * install plan -> done. Pure state machine + classification over WAD
 * bytes (typed errors, never throws); Android owns the SAF picker
 * and the actual copy into filesDir/wads/. Personal-flavor WADs only
 * ever arrive this way on the owner's device; nothing commercial is
 * bundled or committed (Glenn dual-mode licensing solve).
 */
enum class ImportStep { PICK, VALIDATE, CLASSIFY, INSTALL, DONE, ERROR }

data class ImportClassification(
    val kind: WadKind,
    val gameMode: GameMode,
    val mapMarkers: List<String>,
    val lumpCount: Int,
    /** Suggested campaign chapter id when recognizable, else null. */
    val chapterHint: String?,
)

sealed interface ImportResult {
    data class Ok(val classification: ImportClassification, val installName: String) : ImportResult
    data class Err(val step: ImportStep, val message: String) : ImportResult
}

object ImportWizard {
    /** Sanitize a picked filename for app-private storage. */
    fun sanitizeName(raw: String?): String {
        val base = (raw ?: "imported.wad").substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
            .trim('.', '_')
        val name = if (cleaned.isEmpty()) "imported" else cleaned
        return if (name.endsWith(".wad")) name else "$name.wad"
    }

    /** Avoid clobbering an existing import: name, name-1, name-2... */
    fun installName(raw: String?, existing: Set<String>): String {
        val wanted = sanitizeName(raw)
        if (wanted !in existing) return wanted
        val stem = wanted.removeSuffix(".wad")
        var i = 1
        while ("$stem-$i.wad" in existing) i++
        return "$stem-$i.wad"
    }

    fun chapterHint(mode: GameMode, maps: List<String>): String? = when (mode) {
        GameMode.ULTIMATE_DOOM, GameMode.DOOM1_REGISTERED, GameMode.DOOM1_SHAREWARE -> "E1"
        GameMode.DOOM2 -> "DOOM2"
        GameMode.FINAL_DOOM_PLUTONIA -> "PLUTONIA"
        GameMode.FINAL_DOOM_TNT -> "TNT"
        GameMode.UNKNOWN -> if (maps.any { it.startsWith("E5M") }) "E5"
            else if (maps.any { it.startsWith("E6M") }) "E6" else null
    }

    /** Validate + classify picked bytes; plan the install name. */
    fun plan(bytes: ByteArray, rawName: String?, existing: Set<String>): ImportResult {
        if (bytes.size < 12) {
            return ImportResult.Err(ImportStep.VALIDATE, "File too small to be a WAD (${bytes.size} bytes)")
        }
        val wad = when (val result = WadParser.parse(bytes)) {
            is WadResult.Ok -> result.wad
            is WadResult.Err -> return ImportResult.Err(
                ImportStep.VALIDATE, "Not a valid WAD: ${result.error}")
        }
        val maps = wad.mapMarkers()
        if (maps.isEmpty() && wad.kind == WadKind.IWAD) {
            return ImportResult.Err(ImportStep.CLASSIFY, "IWAD contains no maps")
        }
        val mode = wad.detectGameMode()
        return ImportResult.Ok(
            ImportClassification(
                kind = wad.kind,
                gameMode = mode,
                mapMarkers = maps,
                lumpCount = wad.lumps.size,
                chapterHint = chapterHint(mode, maps),
            ),
            installName(rawName, existing),
        )
    }
}
