package dev.sovereign.nodesengine.wad

/**
 * Clean-room WAD container model.
 * Source log: docs/clean-room/SOURCE-LOG.md (format documentation only).
 */

enum class WadKind { IWAD, PWAD }

data class Lump(
    val name: String,
    val data: ByteArray,
    /** Index in the merged directory; later entries override earlier ones. */
    val directoryIndex: Int,
    /** Namespace the lump was found in, e.g. "sprites", "flats", or null for global. */
    val namespace: String?,
    /** Which input file the lump came from (0 = first/only file);
     *  WadParser.merge stamps it. TEXTURE patch indices are relative
     *  to the PNAMES of the file that defined the texture (R76). */
    val sourceIndex: Int = 0,
) {
    val size: Int get() = data.size
    override fun equals(other: Any?): Boolean =
        other is Lump && name == other.name && directoryIndex == other.directoryIndex &&
            namespace == other.namespace && data.contentEquals(other.data)
    override fun hashCode(): Int =
        31 * (31 * name.hashCode() + directoryIndex) + data.contentHashCode()
}

sealed interface WadError {
    data class TooSmall(val size: Int) : WadError
    data class BadMagic(val magic: String) : WadError
    data class DirectoryOutOfBounds(val offset: Long, val count: Long, val fileSize: Int) : WadError
    data class LumpOutOfBounds(val name: String, val offset: Long, val size: Long, val fileSize: Int) : WadError
    data class NegativeField(val field: String, val value: Int) : WadError
    data class TooManyLumps(val count: Int, val cap: Int) : WadError
    data class LumpTooLarge(val name: String, val size: Long, val cap: Int) : WadError
}

sealed interface WadResult {
    data class Ok(val wad: WadFile) : WadResult
    data class Err(val error: WadError) : WadResult
}

class WadFile(val kind: WadKind, val lumps: List<Lump>) {
    /** Last definition wins (PWAD override semantics). */
    fun lump(name: String): Lump? =
        lumps.lastOrNull { it.name.equals(name, ignoreCase = true) }

    fun has(name: String): Boolean = lump(name) != null

    /** Map marker lump names present, e.g. E1M1 or MAP01, in directory order. */
    fun mapMarkers(): List<String> = lumps.map { it.name }.filter { isMapMarker(it) }.distinct()

    companion object {
        private val EPISODE_MAP = Regex("E[1-9]M[1-9]")
        private val MAPXX = Regex("MAP[0-9]{2}")
        fun isMapMarker(name: String): Boolean =
            EPISODE_MAP.matches(name) || MAPXX.matches(name)
    }
}

enum class GameMode { DOOM1_SHAREWARE, DOOM1_REGISTERED, ULTIMATE_DOOM, DOOM2, FINAL_DOOM_TNT, FINAL_DOOM_PLUTONIA, UNKNOWN }

/**
 * Heuristic game identification from lump presence only (documented lump
 * names; see source log). Assumed, not authoritative: PWADs can fake any
 * of these markers, so callers must treat this as a hint.
 */
fun WadFile.detectGameMode(): GameMode {
    val maps = mapMarkers().toSet()
    return when {
        "E4M1" in maps -> GameMode.ULTIMATE_DOOM
        "E2M1" in maps || "E3M1" in maps -> GameMode.DOOM1_REGISTERED
        "E1M1" in maps -> GameMode.DOOM1_SHAREWARE
        "MAP01" in maps && has("CAM01") -> GameMode.FINAL_DOOM_PLUTONIA
        "MAP01" in maps && has("REDTNT2") -> GameMode.FINAL_DOOM_TNT
        "MAP01" in maps -> GameMode.DOOM2
        else -> GameMode.UNKNOWN
    }
}
