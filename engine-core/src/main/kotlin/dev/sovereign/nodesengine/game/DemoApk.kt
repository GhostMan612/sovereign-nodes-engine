package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.PadTxt
import dev.sovereign.nodesengine.core.arenaPadById
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadFile
import dev.sovereign.nodesengine.wad.WadKind
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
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

/** Role of one baked file. List order in the manifest IS load
 *  order: the single IWAD first, then PWADs in override order
 *  (later lumps win), then the attract stream. */
enum class PackRole { IWAD, PWAD, ATTRACT, DATA, MUSIC, PAD_TXT }

/** Baked pack manifest (pack-manifest.json in personal assets).
 *
 *  v2 (Op1 multi-WAD): each file carries a role, e.g.
 *  {"name":"00-iwad.wad","role":"iwad","sha256":"..."},
 *  {"name":"01-pwad.wad","role":"pwad","sha256":"..."},
 *  {"name":"attract.sntc","role":"attract","sha256":"..."}.
 *  v1 manifests (no role, single demo.wad + attract.sntc) still
 *  parse: role is inferred (.sntc -> ATTRACT, first .wad -> IWAD,
 *  later .wad -> PWAD). Personal baked only: no BYO/import/SAF,
 *  no pack bytes in git; failure is fatal, never a picker. */
data class PackFile(
    val name: String,
    val sha256: String,
    val role: PackRole = PackRole.DATA,
)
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

    val wadFiles: List<PackFile> get() =
        files.filter { it.role == PackRole.IWAD || it.role == PackRole.PWAD }
    val attractFile: PackFile? get() =
        files.firstOrNull { it.role == PackRole.ATTRACT }
    /** Baked Hodges OGG tracks (role music), manifest order. */
    val musicFiles: List<PackFile> get() =
        files.filter { it.role == PackRole.MUSIC }
    /** Verbatim community-pad author txts (role pad-txt), baked
     *  only after the ArenaPad permission gate hashed them present
     *  at bake; named pad-<padId>.txt, hash-verified like every
     *  pack file. Personal pack payload, never in git. */
    val padTxtFiles: List<PackFile> get() =
        files.filter { it.role == PackRole.PAD_TXT }

    /** Fail-closed: asset set is EXACTLY the manifest set (a stale
     *  PWAD from a previous bake is an error, not a silent extra),
     *  every file present + hash exact. */
    fun verify(assets: Map<String, ByteArray>): String? {
        val listed = files.map { it.name }.toSet()
        for (name in assets.keys) {
            if (name !in listed) return "unlisted baked file: $name"
        }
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
            // File objects: {"name":..,"role":..,"sha256":..} in any
            // field order; role optional (v1 inference below).
            val objects = Regex("\\{[^{}]*\"name\"[^{}]*}").findAll(json)
                .map { it.value }.toList()
            if (objects.isEmpty()) return Result.Err("manifest: no files")
            val files = ArrayList<PackFile>()
            var wadsSeen = 0
            for (obj in objects) {
                fun field(key: String): String? = Regex(
                    "\"$key\"\\s*:\\s*\"([^\"]*)\"").find(obj)?.groupValues?.get(1)
                val name = field("name")
                    ?: return Result.Err("manifest: file without name")
                val sha = field("sha256")?.takeIf {
                    it.matches(Regex("[0-9a-fA-F]{64}"))
                } ?: return Result.Err("manifest: bad sha256 for $name")
                // Basename only: a baked asset name is never a path.
                if (!name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*")) ||
                    ".." in name
                ) return Result.Err("manifest: bad file name: $name")
                val roleText = field("role")
                val role = when {
                    roleText != null -> when (roleText.lowercase()) {
                        "iwad" -> PackRole.IWAD
                        "pwad" -> PackRole.PWAD
                        "attract" -> PackRole.ATTRACT
                        "data" -> PackRole.DATA
                        "music" -> PackRole.MUSIC
                        "pad-txt" -> PackRole.PAD_TXT
                        else -> return Result.Err(
                            "manifest: unknown role '$roleText' for $name")
                    }
                    name.endsWith(".sntc", ignoreCase = true) -> PackRole.ATTRACT
                    name.endsWith(".wad", ignoreCase = true) ->
                        if (wadsSeen == 0) PackRole.IWAD else PackRole.PWAD
                    else -> PackRole.DATA
                }
                if (role == PackRole.IWAD || role == PackRole.PWAD) wadsSeen++
                files += PackFile(name, sha, role)
            }
            if (skill !in 1..5) return Result.Err("manifest: skill $skill")
            validate(pack, map, files, attractTics)?.let {
                return Result.Err(it)
            }
            return Result.Ok(
                PackManifest(pack, map, skill, seed, files, attractTics, attractHash))
        }

        /** Structural rules, fail-closed. Returns error or null. */
        fun validate(
            pack: String, map: String, files: List<PackFile>, attractTics: Int,
        ): String? {
            if (pack.isBlank()) return "manifest: blank pack"
            if (!WadFile.isMapMarker(map.uppercase())) {
                return "manifest: bad map '$map'"
            }
            if (files.size > MAX_PACK_FILES) {
                return "manifest: ${files.size} files > cap $MAX_PACK_FILES"
            }
            val dupes = files.groupBy { it.name.lowercase() }
                .filterValues { it.size > 1 }.keys
            if (dupes.isNotEmpty()) return "manifest: duplicate file: ${dupes.first()}"
            val iwads = files.filter { it.role == PackRole.IWAD }
            if (iwads.size != 1) return "manifest: need exactly 1 iwad, got ${iwads.size}"
            val wads = files.filter {
                it.role == PackRole.IWAD || it.role == PackRole.PWAD
            }
            if (wads.first().role != PackRole.IWAD) {
                return "manifest: iwad must be the first wad (load order)"
            }
            for (f in wads) {
                if (!f.name.endsWith(".wad", ignoreCase = true)) {
                    return "manifest: wad role on non-.wad file: ${f.name}"
                }
            }
            val attracts = files.filter { it.role == PackRole.ATTRACT }
            if (attracts.size > 1) return "manifest: ${attracts.size} attract files"
            if (attractTics > 0 && attracts.isEmpty()) {
                return "manifest: attractTics=$attractTics but no attract file"
            }
            if (attracts.isNotEmpty() &&
                !attracts[0].name.endsWith(".sntc", ignoreCase = true)
            ) return "manifest: attract role on non-.sntc file: ${attracts[0].name}"
            if (attractTics < 0) return "manifest: attractTics $attractTics"
            // Music: baked OGG only, named music-<lump>.ogg so the
            // lump is derivable without a side table. Personal bake
            // payload; never in git, no runtime import.
            val musicLumps = HashSet<String>()
            for (f in files.filter { it.role == PackRole.MUSIC }) {
                val lower = f.name.lowercase()
                val lump = lower.removePrefix("music-").removeSuffix(".ogg")
                if (!lower.startsWith("music-") || !lower.endsWith(".ogg") ||
                    !lump.matches(Regex("[a-z0-9_]+"))) {
                    return "manifest: music file must be music-<lump>.ogg: ${f.name}"
                }
                if (!musicLumps.add(lump)) {
                    return "manifest: duplicate music lump: $lump"
                }
            }
            // Pad txts: verbatim author txt per declared ArenaPad,
            // named pad-<padId>.txt so the pad is derivable without
            // a side table; one per pad, catalogue ids only (an
            // unknown pad's txt is undeclared community content,
            // never silently carried), and no two pads may claim
            // the same txt hash (swapped/shared txt, as at bake).
            val padIds = HashSet<String>()
            val padTxtShas = HashSet<String>()
            for (f in files.filter { it.role == PackRole.PAD_TXT }) {
                val padId = f.name.removePrefix("pad-").removeSuffix(".txt")
                if (!f.name.startsWith("pad-") || !f.name.endsWith(".txt") ||
                    !padId.matches(Regex("[a-z0-9][a-z0-9-]*"))) {
                    return "manifest: pad-txt file must be pad-<padId>.txt: ${f.name}"
                }
                if (arenaPadById(padId) == null) {
                    return "manifest: pad-txt for unknown pad: $padId"
                }
                if (!padIds.add(padId)) {
                    return "manifest: duplicate pad-txt for pad: $padId"
                }
                if (!padTxtShas.add(f.sha256.lowercase())) {
                    return "manifest: same pad-txt sha256 claimed for " +
                        "multiple pads (swapped/shared txt)"
                }
            }
            return null
        }

        // 37-track Hodges catalog + WADs + attract fits with headroom.
        const val MAX_PACK_FILES = 96
        const val MAX_PACK_BYTES = 512L * 1024 * 1024
    }
}

/**
 * Multi-WAD baked-pack loader (Op1): verify hashes, parse each WAD
 * in manifest order, merge later-wins ([WadParser.merge]), and
 * prove the start map loads from the merged directory before the
 * host sees any content. Pure JVM: the same path runs headless in
 * tests, in tools-wad bake verification, and in EngineHost.
 *
 * Merge semantics the rest of the engine relies on: lump() is
 * last-definition-wins, MapLoader takes the LAST map marker (PWAD
 * map replaces IWAD map, its lump group stays contiguous), and
 * Graphics merges TEXTURE1/2+PNAMES across files (see Graphics).
 */
object PackLoader {
    data class Loaded(
        val manifest: PackManifest,
        /** IWAD+PWADs merged in manifest order; later lumps win. */
        val wad: WadFile,
        val attractBytes: ByteArray?,
        /** Lump count per wad file, manifest order. */
        val lumpCounts: List<Pair<String, Int>>,
        /** Lump names defined by an earlier wad and redefined later. */
        val overriddenLumps: Int,
        val warnings: List<String>,
        /** Baked music lump (uppercase) -> OGG bytes, hash-verified. */
        val musicAssets: Map<String, ByteArray> = emptyMap(),
        /** ArenaPad padId -> verbatim author txt bytes,
         *  hash-verified; plaque display reads these, never a
         *  runtime-imported file. */
        val padTxtAssets: Map<String, ByteArray> = emptyMap(),
    )

    sealed interface Result {
        data class Ok(val loaded: Loaded) : Result
        data class Err(val message: String) : Result
    }

    fun load(manifestJson: String, assets: Map<String, ByteArray>): Result {
        val manifest = when (val r = PackManifest.parse(manifestJson)) {
            is PackManifest.Result.Err -> return Result.Err(r.message)
            is PackManifest.Result.Ok -> r.manifest
        }
        return load(manifest, assets)
    }

    fun load(manifest: PackManifest, assets: Map<String, ByteArray>): Result {
        PackManifest.validate(
            manifest.pack, manifest.map, manifest.files, manifest.attractTics,
        )?.let { return Result.Err(it) }
        manifest.verify(assets)?.let { return Result.Err(it) }
        val totalBytes = assets.values.sumOf { it.size.toLong() }
        if (totalBytes > PackManifest.MAX_PACK_BYTES) {
            return Result.Err("pack too large: $totalBytes bytes")
        }
        val warnings = ArrayList<String>()
        val parsed = ArrayList<WadFile>()
        val lumpCounts = ArrayList<Pair<String, Int>>()
        for (f in manifest.wadFiles) {
            val wad = when (val r = WadParser.parse(assets.getValue(f.name))) {
                is WadResult.Err -> return Result.Err("${f.name}: ${r.error}")
                is WadResult.Ok -> r.wad
            }
            if (f.role == PackRole.IWAD && wad.kind != WadKind.IWAD) {
                return Result.Err("${f.name}: role iwad but magic is ${wad.kind}")
            }
            if (f.role == PackRole.PWAD && wad.kind == WadKind.IWAD) {
                // Common in old mods; role/order stays authoritative.
                warnings += "${f.name}: PWAD role but IWAD magic (kept, order wins)"
            }
            parsed += wad
            lumpCounts += f.name to wad.lumps.size
        }
        val seen = HashSet<String>()
        var overridden = 0
        for (wad in parsed) {
            val namesHere = HashSet<String>()
            for (lump in wad.lumps) {
                if (lump.name in seen && lump.name !in namesHere) overridden++
                namesHere += lump.name
            }
            seen += namesHere
        }
        val merged = WadParser.merge(parsed)
        // Fail closed at pack load, not at NEW GAME: the start map
        // must resolve (last marker wins) and parse from the merge.
        when (val r = MapLoader.load(merged, manifest.map)) {
            is MapResult.Err -> return Result.Err(
                "start map ${manifest.map} does not load from merged pack: ${r.error}")
            is MapResult.Ok -> Unit
        }
        val attract = manifest.attractFile?.let { assets.getValue(it.name) }
        if (attract != null && AttractPlayback.fromStream(attract) == null) {
            return Result.Err("attract stream does not decode")
        }
        val musicAssets = LinkedHashMap<String, ByteArray>()
        for (f in manifest.musicFiles) {
            val lump = f.name.lowercase()
                .removePrefix("music-").removeSuffix(".ogg").uppercase()
            musicAssets[lump] = assets.getValue(f.name)
        }
        val padTxtAssets = LinkedHashMap<String, ByteArray>()
        for (f in manifest.padTxtFiles) {
            val padId = f.name.removePrefix("pad-").removeSuffix(".txt")
            // Same byte-shape gate as bake capture: a hand-assembled
            // pack cannot smuggle an empty/binary/whitespace txt
            // past a matching manifest hash.
            PadTxt.txtBytesError(assets.getValue(f.name))?.let {
                return Result.Err("pad-txt $padId: $it")
            }
            padTxtAssets[padId] = assets.getValue(f.name)
        }
        return Result.Ok(
            Loaded(manifest, merged, attract, lumpCounts, overridden,
                warnings, musicAssets, padTxtAssets))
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
