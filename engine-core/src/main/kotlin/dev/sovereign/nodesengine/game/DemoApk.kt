package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import java.security.MessageDigest

/**
 * UltraDooM demo APK core (WO-D1..D5, 15 Dec 2026): brand/splash
 * constants, fail-closed baked-pack manifest, shared menu geometry
 * (renderer + touch agree), settings model, attract playback.
 * Pure JVM, headless-testable. No BYO/SAF anywhere in this path:
 * content is baked at build time on Glenn's laptop, never in git.
 */
object UltraDooM {
    const val NAME = "UltraDooM"
    /** Holder placeholder: Glenn confirms exact line at bake time.
     *  Single constant per WO-D2. */
    const val COPYRIGHT_LINE = "(C) 2026 Toxic Creationz. All rights reserved."
    const val VERSION = "0.1.0-demo"
    const val SPLASH_TICS = 42 // ~1.2 s at 35 Hz, tap skips
    const val DEMO_MAP = "E1M1"
    val SAVE_SLOTS = listOf(-1, 0, 1, 2) // quicksave + 3 named
    fun slotName(slot: Int): String = if (slot < 0) "QUICKSAVE" else "SLOT ${slot + 1}"
}

/** Baked pack manifest (pack-manifest.json in personal assets).
 *  Shape is campaign-ready: files list grows per chapter later. */
data class PackFile(val name: String, val sha256: String)
data class PackManifest(
    val pack: String,
    val map: String,
    val skill: Int,
    val seed: Int,
    val files: List<PackFile>,
    val attractTics: Int,
    val attractFinalHash: String,
) {
    sealed interface Result {
        data class Ok(val manifest: PackManifest) : Result
        data class Err(val message: String) : Result
    }

    /** Fail-closed: every manifest file present + hash exact. */
    fun verify(assets: Map<String, ByteArray>): String? {
        for (f in files) {
            val bytes = assets[f.name] ?: return "missing baked file: ${f.name}"
            val actual = sha256Hex(bytes)
            if (!actual.equals(f.sha256, ignoreCase = true)) {
                return "hash mismatch: ${f.name}"
            }
        }
        return null
    }

    companion object {
        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }

        /** Minimal strict parser for our own manifest shape. */
        fun parse(json: String): Result {
            fun str(key: String): String? =
                Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)
            fun int(key: String): Int? =
                Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull()
            val pack = str("pack") ?: return Result.Err("manifest: no pack")
            val map = str("map") ?: return Result.Err("manifest: no map")
            val skill = int("skill") ?: return Result.Err("manifest: no skill")
            val seed = int("seed") ?: return Result.Err("manifest: no seed")
            val attractTics = int("attractTics") ?: return Result.Err("manifest: no attractTics")
            val attractHash = str("attractFinalHash")
                ?: return Result.Err("manifest: no attractFinalHash")
            val files = Regex(
                "\\{\\s*\"name\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"sha256\"\\s*:\\s*\"([0-9a-fA-F]{64})\"\\s*}",
            ).findAll(json).map { PackFile(it.groupValues[1], it.groupValues[2]) }.toList()
            if (files.isEmpty()) return Result.Err("manifest: no files")
            if (skill !in 1..5) return Result.Err("manifest: skill $skill")
            return Result.Ok(
                PackManifest(pack, map, skill, seed, files, attractTics, attractHash))
        }
    }
}

/** Shared 320x200 menu geometry: Screens.drawMenu renders rows here,
 *  touch hit-testing reads the same rects. */
object MenuGeometry {
    const val TITLE_Y = 30
    const val FIRST_ROW_Y = 64
    const val ROW_H = 16
    const val ROW_X = 72
    const val ROW_W = 176
    fun rowY(index: Int): Int = FIRST_ROW_Y + index * ROW_H
    /** Row index at 320x200 coords, or -1. Generous vertical band. */
    fun hitRow(x: Int, y: Int, count: Int): Int {
        if (x < ROW_X - 24 || x > ROW_X + ROW_W + 24) return -1
        for (i in 0 until count) {
            val top = rowY(i) - 3
            if (y in top until top + ROW_H) return i
        }
        return -1
    }
}

/** Demo settings model (WO-D5). Host persists via DataStore and
 *  applies live; core only adjusts/clamps/labels. */
data class DemoSettings(
    val musicVolume: Double = 0.8,
    val sfxVolume: Double = 0.9,
    val displayMode: String = "HD960",
    val skill: Int = 3,
    val touchOpacity: Double = 0.85,
) {
    fun rows(): List<String> = listOf(
        "MUSIC VOL  ${pct(musicVolume)}",
        "SFX VOL    ${pct(sfxVolume)}",
        "DISPLAY    $displayMode",
        "SKILL      $skill",
        "TOUCH OPAC ${pct(touchOpacity)}",
        "BACK",
    )

    /** LEFT/RIGHT (dir -1/+1) on a settings row. BACK row: unchanged. */
    fun adjust(row: Int, dir: Int): DemoSettings {
        val modes = listOf("RETRO", "HD640", "HD960", "NATIVE")
        return when (row) {
            0 -> copy(musicVolume = step(musicVolume, dir))
            1 -> copy(sfxVolume = step(sfxVolume, dir))
            2 -> copy(displayMode = modes[
                (modes.indexOf(displayMode).coerceAtLeast(0) + dir + modes.size) % modes.size])
            3 -> copy(skill = (skill + dir).coerceIn(1, 5))
            4 -> copy(touchOpacity = step(touchOpacity, dir).coerceIn(0.2, 1.0))
            else -> this
        }
    }

    private fun step(v: Double, dir: Int): Double =
        ((v * 10).toInt() + dir).coerceIn(0, 10) / 10.0
    private fun pct(v: Double): String = "${(v * 100).toInt()}%"
}

/** Attract playback (WO-D4): recorded SNTC ticcmds, one per tic.
 *  Deterministic by construction; end -> host returns to TITLE. */
class AttractPlayback(val seed: Int, val skill: Int, private val cmds: List<TicCmd>) {
    var index: Int = 0
        private set
    val totalTics: Int get() = cmds.size
    val finished: Boolean get() = index >= cmds.size
    fun next(): TicCmd = if (finished) TicCmd.EMPTY else cmds[index++]

    companion object {
        fun fromStream(bytes: ByteArray): AttractPlayback? =
            when (val r = TicStream.decode(bytes)) {
                is TicStream.Result.Ok -> AttractPlayback(r.seed, r.skill, r.cmds)
                is TicStream.Result.Err -> null
            }
    }
}
