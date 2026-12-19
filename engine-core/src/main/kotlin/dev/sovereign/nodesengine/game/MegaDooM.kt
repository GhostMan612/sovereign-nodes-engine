package dev.sovereign.nodesengine.game

/**
 * MegaDooM loader mode (naming locked 14 Dec 2026: UltraDooM =
 * campaign mode, MegaDooM = WAD-loader/megawad mode, one APK).
 *
 * Loader law (Glenn, 15 Dec 2026, BYO knocked OUT): MegaDooM is
 * selection among packs BAKED into the personal build at build
 * time, nothing else. There is no BYO, no import wizard, no SAF,
 * no file/URI/path input anywhere in this file or its API: the
 * only runtime choice is an id from the baked catalog, and the
 * only bytes ever loaded are the hash-verified baked assets the
 * host hands to [PackLoader] for that catalog entry. A selection
 * id can never name a file: ids are slug-shaped, and an id that
 * is not in the catalog fails closed instead of falling back to
 * any picker, directory scan, or single-WAD path.
 *
 * Each catalog entry is one baked pack: its own
 * [PackManifest] (IWAD first, PWADs in override order, attract,
 * music — the Op1 multi-WAD shape) baked by the laptop bake
 * scripts into personal assets. UltraDooM's campaign pack is
 * simply one entry; a megawad is another entry whose PWADs layer
 * over its IWAD. Adding a megawad = re-bake with one more entry,
 * never a runtime import.
 *
 * Round 4 wires the host screen model ([MegaDooMScreen]) and the
 * baked catalog manifest ([MegaDooMCatalogManifest],
 * `megadoom-catalog.json` in personal assets, written by
 * `scripts/bake-megadoom.sh`): each entry's [PackManifest] is
 * embedded in the catalog, and its baked files live under
 * `packs/<id>/` in personal assets — a namespace the host derives
 * from the validated catalog id alone, never from user input.
 * Pure JVM, headless-testable; Android asset reads stay host-side.
 */
object MegaDooM {
    const val NAME = "MegaDooM"
    /** Catalog cap: baked entries are a menu, not a filesystem. */
    const val MAX_BAKED_PACKS = 64
    /** Slug ids only: never a path, never a filename, never a URI. */
    val ID_SHAPE = Regex("[a-z0-9][a-z0-9-]{0,63}")
    /** Menu-safe titles: printable ASCII, no quote/backslash, so a
     *  title can never break out of the catalog JSON or the menu. */
    val TITLE_SHAPE = Regex("[A-Za-z0-9][A-Za-z0-9 .:'!&+-]{0,47}")
    /** Baked catalog manifest asset name (personal assets root). */
    const val CATALOG_ASSET = "megadoom-catalog.json"
    const val CATALOG_VERSION = 1
    /** Catalog JSON cap: 64 packs x 96 files of hashes fits easily. */
    const val MAX_CATALOG_BYTES = 1024 * 1024
}

/** One baked pack in the MegaDooM catalog. [id] is the selection
 *  key and must equal the manifest's own pack name, so a menu row
 *  can never point at a different pack than the one that loads. */
data class BakedPack(
    val id: String,
    val title: String,
    val manifest: PackManifest,
) {
    val startMap: String get() = manifest.map
    val wadCount: Int get() = manifest.wadFiles.size
    /** Menu row: title, start map, baked WAD count. */
    fun menuRow(): String = "$title  $startMap  $wadCount WAD${if (wadCount == 1) "" else "S"}"
}

/**
 * The baked-pack catalog: the whole MegaDooM loader surface.
 * Construction validates fail-closed; [select] resolves an id to
 * a catalog entry or an error; [load] delegates to [PackLoader],
 * which re-verifies the exact baked asset set and hashes before
 * any content is installed.
 */
class MegaDooMCatalog private constructor(val packs: List<BakedPack>) {

    sealed interface Result {
        data class Ok(val catalog: MegaDooMCatalog) : Result
        data class Err(val message: String) : Result
    }

    sealed interface SelectResult {
        data class Ok(val pack: BakedPack) : SelectResult
        data class Err(val message: String) : SelectResult
    }

    /** First baked entry is the default (campaign pack bakes first). */
    val default: BakedPack get() = packs.first()

    fun menuRows(): List<String> = packs.map { it.menuRow() }

    /** Resolve a selection id. Unknown/malformed ids are errors,
     *  never a fallback: there is nothing else to fall back to. */
    fun select(id: String): SelectResult {
        if (!id.matches(MegaDooM.ID_SHAPE)) {
            return SelectResult.Err("megadoom: bad pack id '$id'")
        }
        val pack = packs.firstOrNull { it.id == id }
            ?: return SelectResult.Err("megadoom: no baked pack '$id'")
        return SelectResult.Ok(pack)
    }

    /**
     * Load the selected baked pack from host-supplied baked assets
     * (name -> bytes, exactly the entry manifest's file set).
     * [PackLoader] enforces exact-set + hash + start-map proof;
     * an unlisted or altered asset fails closed.
     */
    fun load(id: String, assets: Map<String, ByteArray>): PackLoader.Result =
        when (val r = select(id)) {
            is SelectResult.Err -> PackLoader.Result.Err(r.message)
            is SelectResult.Ok -> PackLoader.load(r.pack.manifest, assets)
        }

    companion object {
        fun create(packs: List<BakedPack>): Result {
            if (packs.isEmpty()) return Result.Err("megadoom: empty baked catalog")
            if (packs.size > MegaDooM.MAX_BAKED_PACKS) {
                return Result.Err(
                    "megadoom: ${packs.size} baked packs > cap ${MegaDooM.MAX_BAKED_PACKS}")
            }
            val seen = HashSet<String>()
            for (pack in packs) {
                if (!pack.id.matches(MegaDooM.ID_SHAPE)) {
                    return Result.Err("megadoom: bad pack id '${pack.id}'")
                }
                if (!seen.add(pack.id)) {
                    return Result.Err("megadoom: duplicate baked pack '${pack.id}'")
                }
                if (!pack.title.matches(MegaDooM.TITLE_SHAPE)) {
                    return Result.Err("megadoom: bad title for '${pack.id}'")
                }
                if (pack.manifest.pack != pack.id) {
                    return Result.Err(
                        "megadoom: catalog id '${pack.id}' != manifest pack " +
                            "'${pack.manifest.pack}'")
                }
                PackManifest.validate(
                    pack.manifest.pack, pack.manifest.map,
                    pack.manifest.files, pack.manifest.attractTics,
                )?.let { return Result.Err("megadoom '${pack.id}': $it") }
            }
            return Result.Ok(MegaDooMCatalog(packs.toList()))
        }
    }
}

/**
 * Baked catalog manifest (`megadoom-catalog.json`, Round 4):
 *
 *   {"catalog":"megadoom","version":1,"packs":[
 *     {"id":"ultradoom-campaign","title":"ULTRADOOM CAMPAIGN",
 *      "manifest":{ ...pack-manifest.json verbatim... }}, ...]}
 *
 * Written only by the laptop multi-pack bake
 * (`scripts/bake-megadoom.sh` + `scripts/megadoom_catalog.py`),
 * which hash-verifies every baked file before assembling it.
 * Embedded manifests mean the host needs exactly one catalog read
 * to build the menu; per-pack bytes are still verified by
 * [PackLoader] at load. Parsing is fail-closed: wrong marker or
 * version, oversize, a pack entry without id/title/manifest, or
 * any [MegaDooMCatalog.create] rejection (duplicate/hostile id,
 * id != manifest pack, bad title) is an error — never a partial
 * catalog, never a fallback to a picker or a directory scan.
 */
object MegaDooMCatalogManifest {

    fun parse(json: String): MegaDooMCatalog.Result {
        fun err(m: String) = MegaDooMCatalog.Result.Err("megadoom catalog: $m")
        if (json.length > MegaDooM.MAX_CATALOG_BYTES) {
            return err("${json.length} bytes > cap ${MegaDooM.MAX_CATALOG_BYTES}")
        }
        val marker = Regex("\"catalog\"\\s*:\\s*\"([^\"]*)\"").find(json)
            ?.groupValues?.get(1)
        if (marker != "megadoom") return err("bad marker '$marker'")
        val version = Regex("\"version\"\\s*:\\s*(-?\\d+)").find(json)
            ?.groupValues?.get(1)?.toIntOrNull()
        if (version != MegaDooM.CATALOG_VERSION) {
            return err("unsupported version $version")
        }
        // Pack entries: objects carrying "id" ... "manifest": {...}.
        // Brace-match each entry so embedded manifest file objects
        // ({"name":...}) are never mistaken for pack entries.
        val entries = ArrayList<String>()
        var i = json.indexOf("\"packs\"")
        if (i < 0) return err("no packs")
        i = json.indexOf('[', i)
        if (i < 0) return err("packs is not a list")
        i++
        while (true) {
            while (i < json.length && (json[i].isWhitespace() || json[i] == ',')) i++
            if (i >= json.length) return err("unterminated packs list")
            if (json[i] == ']') break
            if (json[i] != '{') return err("pack entry is not an object")
            val end = matchBrace(json, i) ?: return err("unterminated pack entry")
            entries += json.substring(i, end + 1)
            i = end + 1
            if (entries.size > MegaDooM.MAX_BAKED_PACKS) {
                return err("${entries.size} packs > cap ${MegaDooM.MAX_BAKED_PACKS}")
            }
        }
        if (entries.isEmpty()) return err("empty packs list")
        val packs = ArrayList<BakedPack>()
        for (entry in entries) {
            fun field(key: String): String? = Regex(
                "\"$key\"\\s*:\\s*\"([^\"]*)\"").find(entry)?.groupValues?.get(1)
            val id = field("id") ?: return err("pack entry without id")
            val title = field("title") ?: return err("pack '$id' without title")
            val mStart = entry.indexOf("\"manifest\"")
            if (mStart < 0) return err("pack '$id' without manifest")
            val brace = entry.indexOf('{', mStart)
            if (brace < 0) return err("pack '$id' manifest is not an object")
            val mEnd = matchBrace(entry, brace)
                ?: return err("pack '$id' manifest unterminated")
            val manifest = when (val r =
                PackManifest.parse(entry.substring(brace, mEnd + 1))) {
                is PackManifest.Result.Err -> return err("pack '$id': ${r.message}")
                is PackManifest.Result.Ok -> r.manifest
            }
            packs += BakedPack(id, title, manifest)
        }
        return MegaDooMCatalog.create(packs)
    }

    /** Index of the '}' matching the '{' at [start], string-aware;
     *  null if unterminated. Catalog strings carry no escapes
     *  (id/title shapes forbid quote and backslash), but a stray
     *  backslash still cannot desync the scan into accepting. */
    private fun matchBrace(s: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var i = start
        while (i < s.length) {
            val c = s[i]
            if (inString) {
                if (c == '\\') i++
                else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return i
            }
            i++
        }
        return null
    }
}

/**
 * MegaDooM host screen model (Round 4): the baked-pack menu the
 * Android host renders with the shared menu geometry. Pure state:
 * cursor over catalog rows, a visible window that fits the
 * 320x200 menu (rows past the window page by cursor movement),
 * and confirm/back events. Confirming the already-active pack is
 * a no-op event the shell turns into skill select; confirming
 * another pack asks the host to load it by catalog id — the host
 * supplies that entry's baked assets and [MegaDooMCatalog.load]
 * hash-verifies them before anything installs. There is no row,
 * key, or event here that can name a file.
 */
class MegaDooMScreen(
    val catalog: MegaDooMCatalog,
    activeId: String,
) {
    sealed interface Event {
        /** Host: load this baked pack id, then report back. */
        data class Select(val id: String) : Event
        /** Already the installed pack; shell proceeds to skill. */
        data class AlreadyActive(val id: String) : Event
        data object Close : Event
        data object None : Event
    }

    var activeId: String = activeId
        private set
    var cursor: Int = catalog.packs.indexOfFirst { it.id == activeId }
        .coerceAtLeast(0)
        private set

    val focused: BakedPack get() = catalog.packs[cursor]

    /** All rows; active pack marked, e.g. "* BAKED MEGAWAD  E1M1  2 WADS". */
    fun rows(): List<String> = catalog.packs.map {
        (if (it.id == activeId) "* " else "  ") + it.menuRow()
    }

    /** First row of the visible window (cursor kept inside). */
    val windowStart: Int
        get() = (cursor - PAGE_SIZE + 1).coerceIn(
            0, (catalog.packs.size - PAGE_SIZE).coerceAtLeast(0))

    fun visibleRows(): List<String> =
        rows().subList(windowStart, minOf(windowStart + PAGE_SIZE, rows().size))

    val cursorInWindow: Int get() = cursor - windowStart

    fun onAction(action: MenuAction): Event = when (action) {
        MenuAction.UP -> {
            cursor = (cursor + catalog.packs.size - 1) % catalog.packs.size
            Event.None
        }
        MenuAction.DOWN -> {
            cursor = (cursor + 1) % catalog.packs.size
            Event.None
        }
        MenuAction.CONFIRM ->
            if (focused.id == activeId) Event.AlreadyActive(focused.id)
            else Event.Select(focused.id)
        MenuAction.BACK -> Event.Close
        else -> Event.None
    }

    /** Touch: [rowInWindow] is a visible-row index (menu geometry). */
    fun onTouchRow(rowInWindow: Int): Event {
        val index = windowStart + rowInWindow
        if (rowInWindow < 0 || index >= catalog.packs.size) return Event.None
        cursor = index
        return onAction(MenuAction.CONFIRM)
    }

    /** Host reports a pack installed (hash-verified load succeeded). */
    fun markActive(id: String) {
        if (catalog.packs.any { it.id == id }) {
            activeId = id
            cursor = catalog.packs.indexOfFirst { it.id == id }
        }
    }

    companion object {
        /** Rows that fit the 320x200 menu under the title. */
        const val PAGE_SIZE = 7
    }
}
