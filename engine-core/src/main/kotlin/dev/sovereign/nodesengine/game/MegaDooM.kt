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
 * Pure JVM, headless-testable. Host wiring (menu screen, asset
 * reads per entry) is the Android/laptop leg; this file is the
 * selection contract the host must go through.
 */
object MegaDooM {
    const val NAME = "MegaDooM"
    /** Catalog cap: baked entries are a menu, not a filesystem. */
    const val MAX_BAKED_PACKS = 64
    /** Slug ids only: never a path, never a filename, never a URI. */
    val ID_SHAPE = Regex("[a-z0-9][a-z0-9-]{0,63}")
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
                if (pack.title.isBlank() || pack.title.length > 48) {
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
