package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.wad.WadFile

/**
 * Boom ANIMATED / SWITCHES lump parsers + registry data (Round7
 * lane06; closes the Q33 gap: the SVUL expansion ships both lumps
 * as data, but no engine parser existed).
 *
 * Clean-room: binary layouts are the documented Boom lump formats
 * (Boom reference documentation as summarized in the SVUL expansion
 * generator/validator under docs/phase01/swarm-b-2026-12-19/ and
 * DoomWiki format articles — documentation only). No Boom, PrBoom,
 * MBF, or GZDoom source was consulted.
 *
 * Documented layouts:
 *  - ANIMATED: sequence of 23-byte entries, terminated by a 0xFF
 *    type byte. Entry = type u8 (0 = flat, 1 = texture), last name
 *    9 bytes, first name 9 bytes, speed i32 LE (tics per frame).
 *    The animation sequence is every texture (TEXTURE1/2 definition
 *    order) or flat (F_START..F_END directory order) from first to
 *    last inclusive, cycling at [AnimatedEntry.ticsPerFrame].
 *  - SWITCHES: sequence of 20-byte entries, terminated by an entry
 *    whose episode field is 0. Entry = off name 9 bytes, on name
 *    9 bytes, episode i16 LE (1/2/3 game gating in the documented
 *    format). Activating a switch linedef swaps its sidedef texture
 *    off -> on.
 *  - Names are NUL-padded ASCII in a 9-byte field, so at most 8
 *    visible characters (the 9th byte is the terminator).
 *
 * Decisions where the documentation leaves room (labeled, pinned by
 * BoomLumpsTest):
 *  - Parsers are total and fail-closed: malformed input yields a
 *    typed [BoomLumpError], never an exception, and the whole lump
 *    is dropped (Id24 pattern). A lump ending exactly on an entry
 *    boundary without its terminator is accepted (lenient); a
 *    partial entry is an error. Bytes after the terminator are
 *    ignored.
 *  - Merge across PWADs: EVERY ANIMATED/SWITCHES lump in merged
 *    directory order is applied (DEHACKED layering precedent in
 *    EngineHost), later entries winning on the same sequence-first
 *    name (ANIMATED) or off name (SWITCHES). This supersedes the
 *    OP1 note's last-lump-wins for these two lumps: a PWAD adding
 *    one switch must not orphan the IWAD's switch table.
 *  - Episode gating is parsed and preserved but NOT enforced: the
 *    simulator has no game-mode input, and the SVUL set ships
 *    episode 1 for a Doom II-shaped pack, so enforcing a guessed
 *    mapping would silently disable original content. Episodes
 *    outside the documented 1..3 are a parse error. Enforcing the
 *    gate is an integrator decision once a game-mode input exists.
 *  - Range expansion uses first-occurrence order across the merged
 *    directory (a PWAD redefining a texture keeps its original
 *    sequence position, mirroring Graphics' LinkedHashMap texture
 *    registry). Entries whose first/last names are absent, or whose
 *    last precedes its first, do not resolve: they are recorded in
 *    [BoomLumpData.unresolved] and never animate (no invented
 *    sequence from name arithmetic).
 *  - Consumption is gated on boomFeaturesActive in the simulator:
 *    VANILLA_STRICT and vanilla-compat behavior is bit-identical
 *    whether or not the lumps are present. Parsing itself is inert.
 */

enum class AnimatedKind { FLAT, TEXTURE }

data class AnimatedEntry(
    val kind: AnimatedKind,
    val first: String,
    val last: String,
    val ticsPerFrame: Int,
)

/** A resolved animation: ordered frame names + cadence. */
data class AnimatedSequence(
    val kind: AnimatedKind,
    val frames: List<String>,
    val ticsPerFrame: Int,
) {
    /** Frame shown at [tic]; frame 0 at tic 0, advancing every
     *  [ticsPerFrame] tics, wrapping. Pure function of tic so a
     *  restored save lands on the same frame as continuous play. */
    fun frameAt(tic: Int): String =
        frames[(tic / ticsPerFrame) % frames.size]
}

data class SwitchEntry(
    val off: String,
    val on: String,
    val episode: Int,
)

sealed interface BoomLumpError {
    /** Lump ends mid-entry at byte [offset] (entry [index]). */
    data class Truncated(val lump: String, val index: Int, val offset: Int, val size: Int) : BoomLumpError
    /** ANIMATED type byte other than 0/1/0xFF. */
    data class BadType(val index: Int, val type: Int) : BoomLumpError
    /** Empty, overlong (>8 visible chars), or non-printable name. */
    data class BadName(val lump: String, val index: Int, val field: String) : BoomLumpError
    /** ANIMATED speed outside 1..MAX_TICS_PER_FRAME. */
    data class BadSpeed(val index: Int, val speed: Int) : BoomLumpError
    /** SWITCHES episode outside the documented 1..3 (0 = terminator). */
    data class BadEpisode(val index: Int, val episode: Int) : BoomLumpError
    data class TooManyEntries(val lump: String, val cap: Int) : BoomLumpError
}

sealed interface BoomLumpResult<out T> {
    data class Ok<T>(val value: T) : BoomLumpResult<T>
    data class Err(val error: BoomLumpError) : BoomLumpResult<Nothing>
}

/** Boom lump data held on the registries; empty = lumps absent. */
class BoomLumpData {
    /** Resolved sequences by every member frame name (upper-case). */
    var textureSequences: Map<String, AnimatedSequence> = emptyMap()
        private set
    var flatSequences: Map<String, AnimatedSequence> = emptyMap()
        private set
    /** Switch partner by off name and by on name (upper-case). */
    var switchOnByOff: Map<String, String> = emptyMap()
        private set
    var switchOffByOn: Map<String, String> = emptyMap()
        private set
    /** Parsed entries as authored (post-merge), for reporting. */
    var animatedEntries: List<AnimatedEntry> = emptyList()
        private set
    var switchEntries: List<SwitchEntry> = emptyList()
        private set
    /** Entries that parsed but whose range did not resolve. */
    var unresolved: List<AnimatedEntry> = emptyList()
        private set
    /** Parse errors by lump name; loading never crashes the host. */
    val errors = LinkedHashMap<String, BoomLumpError>()

    val isEmpty: Boolean
        get() = textureSequences.isEmpty() && flatSequences.isEmpty() &&
            switchOnByOff.isEmpty()

    internal fun install(
        animated: List<AnimatedEntry>,
        switches: List<SwitchEntry>,
        textureOrder: List<String>,
        flatOrder: List<String>,
    ) {
        animatedEntries = animated
        switchEntries = switches
        val tex = LinkedHashMap<String, AnimatedSequence>()
        val flat = LinkedHashMap<String, AnimatedSequence>()
        val bad = mutableListOf<AnimatedEntry>()
        for (entry in animated) {
            val order = if (entry.kind == AnimatedKind.TEXTURE) textureOrder else flatOrder
            val firstIdx = order.indexOf(entry.first)
            val lastIdx = order.indexOf(entry.last)
            if (firstIdx < 0 || lastIdx < firstIdx) {
                bad += entry
                continue
            }
            val seq = AnimatedSequence(
                entry.kind, order.subList(firstIdx, lastIdx + 1).toList(),
                entry.ticsPerFrame,
            )
            // Later entries win on overlapping membership.
            val into = if (entry.kind == AnimatedKind.TEXTURE) tex else flat
            for (frame in seq.frames) into[frame] = seq
        }
        textureSequences = tex
        flatSequences = flat
        unresolved = bad
        switchOnByOff = switches.associate { it.off to it.on }
        switchOffByOn = switches.associate { it.on to it.off }
    }
}

object BoomLumps {
    const val MAX_ENTRIES = 4096
    /** ~47 minutes at 35 tics/s; anything larger is corrupt data. */
    const val MAX_TICS_PER_FRAME = 100_000

    private const val ANIMATED_ENTRY = 23
    private const val SWITCHES_ENTRY = 20

    fun parseAnimated(data: ByteArray): BoomLumpResult<List<AnimatedEntry>> {
        val entries = mutableListOf<AnimatedEntry>()
        var offset = 0
        while (offset < data.size) {
            val type = data[offset].toInt() and 0xFF
            if (type == 0xFF) break // documented terminator
            if (entries.size >= MAX_ENTRIES) {
                return BoomLumpResult.Err(
                    BoomLumpError.TooManyEntries("ANIMATED", MAX_ENTRIES))
            }
            if (offset + ANIMATED_ENTRY > data.size) {
                return BoomLumpResult.Err(BoomLumpError.Truncated(
                    "ANIMATED", entries.size, offset, data.size))
            }
            val kind = when (type) {
                0 -> AnimatedKind.FLAT
                1 -> AnimatedKind.TEXTURE
                else -> return BoomLumpResult.Err(
                    BoomLumpError.BadType(entries.size, type))
            }
            // Documented field order: last name precedes first name.
            val last = name9(data, offset + 1)
                ?: return BoomLumpResult.Err(BoomLumpError.BadName(
                    "ANIMATED", entries.size, "last"))
            val first = name9(data, offset + 10)
                ?: return BoomLumpResult.Err(BoomLumpError.BadName(
                    "ANIMATED", entries.size, "first"))
            val speed = leInt(data, offset + 19)
            if (speed !in 1..MAX_TICS_PER_FRAME) {
                return BoomLumpResult.Err(
                    BoomLumpError.BadSpeed(entries.size, speed))
            }
            entries += AnimatedEntry(kind, first, last, speed)
            offset += ANIMATED_ENTRY
        }
        return BoomLumpResult.Ok(entries)
    }

    fun parseSwitches(data: ByteArray): BoomLumpResult<List<SwitchEntry>> {
        val entries = mutableListOf<SwitchEntry>()
        var offset = 0
        while (offset < data.size) {
            if (entries.size >= MAX_ENTRIES) {
                return BoomLumpResult.Err(
                    BoomLumpError.TooManyEntries("SWITCHES", MAX_ENTRIES))
            }
            if (offset + SWITCHES_ENTRY > data.size) {
                return BoomLumpResult.Err(BoomLumpError.Truncated(
                    "SWITCHES", entries.size, offset, data.size))
            }
            val episode = leShort(data, offset + 18)
            if (episode == 0) break // documented terminator entry
            if (episode !in 1..3) {
                return BoomLumpResult.Err(
                    BoomLumpError.BadEpisode(entries.size, episode))
            }
            val off = name9(data, offset)
                ?: return BoomLumpResult.Err(BoomLumpError.BadName(
                    "SWITCHES", entries.size, "off"))
            val on = name9(data, offset + 9)
                ?: return BoomLumpResult.Err(BoomLumpError.BadName(
                    "SWITCHES", entries.size, "on"))
            entries += SwitchEntry(off, on, episode)
            offset += SWITCHES_ENTRY
        }
        return BoomLumpResult.Ok(entries)
    }

    /**
     * Parse every ANIMATED/SWITCHES lump in [wad] (merged directory
     * order, later entries win) into [registries].boomLumps,
     * resolving animation ranges against the merged texture/flat
     * order. Callers gate consumption on boomFeaturesActive; parsing
     * itself is inert data. Returns lump names successfully loaded.
     * A malformed lump is dropped whole and recorded in
     * [BoomLumpData.errors]; earlier/later good lumps still apply.
     */
    fun loadInto(wad: WadFile, registries: EngineRegistries): List<String> {
        val loaded = mutableListOf<String>()
        val data = registries.boomLumps
        // Keyed by sequence-first / off name: later definition wins,
        // first-occurrence position kept for deterministic reporting.
        val animated = LinkedHashMap<Pair<AnimatedKind, String>, AnimatedEntry>()
        val switches = LinkedHashMap<String, SwitchEntry>()
        var sawAny = false
        for (lump in wad.lumps) {
            when (lump.name) {
                "ANIMATED" -> {
                    sawAny = true
                    when (val r = parseAnimated(lump.data)) {
                        is BoomLumpResult.Ok -> {
                            for (e in r.value) animated[e.kind to e.first] = e
                            loaded += "ANIMATED"
                        }
                        is BoomLumpResult.Err -> data.errors["ANIMATED"] = r.error
                    }
                }
                "SWITCHES" -> {
                    sawAny = true
                    when (val r = parseSwitches(lump.data)) {
                        is BoomLumpResult.Ok -> {
                            for (e in r.value) switches[e.off] = e
                            loaded += "SWITCHES"
                        }
                        is BoomLumpResult.Err -> data.errors["SWITCHES"] = r.error
                    }
                }
            }
        }
        if (sawAny) {
            data.install(
                animated.values.toList(), switches.values.toList(),
                textureOrder(wad), flatOrder(wad),
            )
        }
        return loaded
    }

    /**
     * Texture names in TEXTURE1/2 definition order across the merged
     * directory, first occurrence keeping its position (mirrors
     * Graphics' texture registry order). Malformed TEXTURE lumps
     * contribute nothing, as in Graphics.
     */
    fun textureOrder(wad: WadFile): List<String> {
        val order = LinkedHashSet<String>()
        for (lump in wad.lumps) {
            if (lump.name != "TEXTURE1" && lump.name != "TEXTURE2") continue
            val data = lump.data
            if (data.size < 4) continue
            val count = leInt(data, 0)
            if (count < 0 || 4 + count.toLong() * 4 > data.size) continue
            for (i in 0 until count) {
                val offset = leInt(data, 4 + i * 4)
                if (offset < 0 || offset + 8 > data.size) continue
                val name = name8(data, offset)
                if (name.isNotEmpty()) order += name
            }
        }
        return order.toList()
    }

    /** Flat names in F_START..F_END directory order, first
     *  occurrence keeping its position. */
    fun flatOrder(wad: WadFile): List<String> {
        val order = LinkedHashSet<String>()
        for (lump in wad.lumps) {
            if (lump.namespace == "flats") order += lump.name
        }
        return order.toList()
    }

    /** 9-byte NUL-padded name; null when empty, overlong (no NUL in
     *  9 bytes), or containing non-printable / non-ASCII bytes.
     *  Bytes after the first NUL are padding and ignored. */
    private fun name9(data: ByteArray, offset: Int): String? {
        var end = offset
        while (end < offset + 9 && data[end] != 0.toByte()) {
            val b = data[end].toInt() and 0xFF
            if (b < 0x21 || b > 0x7E) return null
            end++
        }
        if (end == offset + 9) return null // no terminator: >8 chars
        if (end == offset) return null // empty
        return String(data, offset, end - offset, Charsets.US_ASCII).uppercase()
    }

    private fun name8(data: ByteArray, offset: Int): String {
        var end = offset
        while (end < offset + 8 && data[end] != 0.toByte()) end++
        return String(data, offset, end - offset, Charsets.US_ASCII).uppercase()
    }

    private fun leInt(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun leShort(b: ByteArray, o: Int): Int {
        val v = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
        return if (v >= 0x8000) v - 0x10000 else v
    }
}
