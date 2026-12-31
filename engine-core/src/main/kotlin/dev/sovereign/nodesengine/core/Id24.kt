package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.wad.WadFile

/**
 * ID24 support (M9): UMAPINFO, GAMECONF, SBARDEF, SKYDEFS, DEMOLOOP,
 * ID24HACKED data shapes, reserved thing/linedef ranges, and the
 * Legacy of Rust roster tables — as registry data and typed parsers.
 *
 * Clean-room: the ID24 specification documents are CC0; schemas,
 * editor numbers, and reserved ranges here follow the DoomWiki ID24 /
 * SBARDEF / SKYDEFS / GAMECONF / DEMOLOOP / ID24HACKED / UMAPINFO
 * specification articles (documentation only). No KEX, GZDoom, or GPL
 * Doom source was consulted. Source log: docs/clean-room/SOURCE-LOG.md.
 *
 * Every parser is total: malformed input yields a typed [Id24Error],
 * never an exception (fuzz-verified in Id24Test).
 */

sealed interface Id24Error {
    data class TooLarge(val size: Int, val cap: Int) : Id24Error
    data class Json(val message: String, val position: Int) : Id24Error
    data class Schema(val field: String, val why: String) : Id24Error
    data class Umap(val message: String, val line: Int) : Id24Error
}

sealed interface Id24Result<out T> {
    data class Ok<T>(val value: T) : Id24Result<T>
    data class Err(val error: Id24Error) : Id24Result<Nothing>
}

private fun <T> ok(value: T): Id24Result<T> = Id24Result.Ok(value)
private fun err(error: Id24Error): Id24Result<Nothing> = Id24Result.Err(error)
private fun schemaErr(field: String, why: String): Id24Result<Nothing> =
    err(Id24Error.Schema(field, why))

// ================= JSON (own parser; no dependency) =================

sealed interface JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val value: Double) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

object JsonParser {
    const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_DEPTH = 64
    private const val MAX_NODES = 200_000

    fun parse(bytes: ByteArray): Id24Result<JsonValue> {
        if (bytes.size > MAX_BYTES) return err(Id24Error.TooLarge(bytes.size, MAX_BYTES))
        return parse(String(bytes, Charsets.UTF_8))
    }

    fun parse(text: String): Id24Result<JsonValue> {
        if (text.length > MAX_BYTES) return err(Id24Error.TooLarge(text.length, MAX_BYTES))
        val cursor = Cursor(text)
        return try {
            cursor.skipWs()
            val value = cursor.value(0)
            cursor.skipWs()
            if (!cursor.atEnd()) throw Fail("trailing characters", cursor.pos)
            ok(value)
        } catch (f: Fail) {
            err(Id24Error.Json(f.message ?: "parse error", f.position))
        }
    }

    private class Fail(message: String, val position: Int) : Exception(message)

    private class Cursor(private val text: String) {
        var pos: Int = 0
        private var nodes: Int = 0
        fun atEnd(): Boolean = pos >= text.length
        fun skipWs() {
            while (pos < text.length && text[pos] in " \t\r\n") pos++
        }
        private fun peek(): Char =
            if (pos < text.length) text[pos] else throw Fail("unexpected end", pos)

        fun value(depth: Int): JsonValue {
            if (depth > MAX_DEPTH) throw Fail("nesting too deep", pos)
            if (++nodes > MAX_NODES) throw Fail("too many nodes", pos)
            skipWs()
            return when (val c = peek()) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> JsonValue.Str(string())
                't' -> literal("true", JsonValue.Bool(true))
                'f' -> literal("false", JsonValue.Bool(false))
                'n' -> literal("null", JsonValue.Null)
                '-', in '0'..'9' -> number()
                else -> throw Fail("unexpected character '$c'", pos)
            }
        }

        private fun literal(word: String, value: JsonValue): JsonValue {
            if (!text.startsWith(word, pos)) throw Fail("bad literal", pos)
            pos += word.length
            return value
        }

        private fun obj(depth: Int): JsonValue {
            pos++ // {
            val fields = LinkedHashMap<String, JsonValue>()
            skipWs()
            if (peek() == '}') { pos++; return JsonValue.Obj(fields) }
            while (true) {
                skipWs()
                if (peek() != '"') throw Fail("object key must be a string", pos)
                val key = string()
                skipWs()
                if (peek() != ':') throw Fail("expected ':'", pos)
                pos++
                fields[key] = value(depth + 1)
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return JsonValue.Obj(fields) }
                    else -> throw Fail("expected ',' or '}'", pos)
                }
            }
        }

        private fun arr(depth: Int): JsonValue {
            pos++ // [
            val items = mutableListOf<JsonValue>()
            skipWs()
            if (peek() == ']') { pos++; return JsonValue.Arr(items) }
            while (true) {
                items += value(depth + 1)
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return JsonValue.Arr(items) }
                    else -> throw Fail("expected ',' or ']'", pos)
                }
            }
        }

        private fun string(): String {
            pos++ // opening quote
            val out = StringBuilder()
            while (true) {
                if (pos >= text.length) throw Fail("unterminated string", pos)
                val c = text[pos++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        if (pos >= text.length) throw Fail("unterminated escape", pos)
                        when (val e = text[pos++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) throw Fail("bad \\u escape", pos)
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw Fail("bad \\u escape", pos)
                                out.append(code.toChar())
                                pos += 4
                            }
                            else -> throw Fail("bad escape '\\$e'", pos - 1)
                        }
                    }
                    c < ' ' -> throw Fail("control character in string", pos - 1)
                    else -> out.append(c)
                }
            }
        }

        private fun number(): JsonValue {
            val start = pos
            if (peek() == '-') pos++
            if (pos >= text.length) throw Fail("bad number", start)
            when {
                text[pos] == '0' -> pos++
                text[pos] in '1'..'9' -> while (pos < text.length && text[pos].isDigit()) pos++
                else -> throw Fail("bad number", start)
            }
            if (pos < text.length && text[pos] == '.') {
                pos++
                if (pos >= text.length || !text[pos].isDigit()) throw Fail("bad fraction", pos)
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                if (pos >= text.length || !text[pos].isDigit()) throw Fail("bad exponent", pos)
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val parsed = text.substring(start, pos).toDoubleOrNull()
                ?: throw Fail("bad number", start)
            if (!parsed.isFinite()) throw Fail("number out of range", start)
            return JsonValue.Num(parsed)
        }
    }
}

/** Typed accessors over a JSON object; wrong type = schema error. */
private class JsonObj(private val fields: Map<String, JsonValue>, private val path: String) {
    fun has(name: String): Boolean = fields.containsKey(name)
    fun raw(name: String): JsonValue? = fields[name]
    fun isNull(name: String): Boolean = fields[name] == null || fields[name] == JsonValue.Null

    fun str(name: String): Id24Result<String?> = when (val v = fields[name]) {
        null, JsonValue.Null -> ok(null)
        is JsonValue.Str -> ok(v.value)
        else -> schemaErr("$path.$name", "must be a string or null")
    }
    fun int(name: String): Id24Result<Int?> = when (val v = fields[name]) {
        null, JsonValue.Null -> ok(null)
        is JsonValue.Num -> {
            if (v.value % 1.0 != 0.0 || v.value < Int.MIN_VALUE || v.value > Int.MAX_VALUE) {
                schemaErr("$path.$name", "must be an integer")
            } else ok(v.value.toInt())
        }
        else -> schemaErr("$path.$name", "must be a number or null")
    }
    fun double(name: String): Id24Result<Double?> = when (val v = fields[name]) {
        null, JsonValue.Null -> ok(null)
        is JsonValue.Num -> ok(v.value)
        else -> schemaErr("$path.$name", "must be a number or null")
    }
    fun bool(name: String): Id24Result<Boolean?> = when (val v = fields[name]) {
        null, JsonValue.Null -> ok(null)
        is JsonValue.Bool -> ok(v.value)
        else -> schemaErr("$path.$name", "must be a boolean or null")
    }
    fun arr(name: String): Id24Result<List<JsonValue>?> = when (val v = fields[name]) {
        null, JsonValue.Null -> ok(null)
        is JsonValue.Arr -> ok(v.items)
        else -> schemaErr("$path.$name", "must be an array or null")
    }
    fun obj(name: String): Id24Result<JsonObj?> = when (val v = fields[name]) {
        null, JsonValue.Null -> ok(null)
        is JsonValue.Obj -> ok(JsonObj(v.fields, "$path.$name"))
        else -> schemaErr("$path.$name", "must be an object or null")
    }
    fun strList(name: String): Id24Result<List<String>?> {
        val items = when (val r = arr(name)) {
            is Id24Result.Ok -> r.value ?: return ok(null)
            is Id24Result.Err -> return r
        }
        val out = mutableListOf<String>()
        for ((i, item) in items.withIndex()) {
            if (item !is JsonValue.Str) return schemaErr("$path.$name[$i]", "must be a string")
            out += item.value
        }
        return ok(out)
    }
}

private fun <T> Id24Result<T>.orBail(): T? = (this as? Id24Result.Ok)?.value

/** Control-flow bail for parser bodies: unwrap or throw typed error. */
private class Bail(val error: Id24Error) : Exception()
private fun <T> Id24Result<T>.unwrap(): T = when (this) {
    is Id24Result.Ok -> value
    is Id24Result.Err -> throw Bail(error)
}
private inline fun <T> catchingBail(block: () -> Id24Result<T>): Id24Result<T> =
    try { block() } catch (b: Bail) { Id24Result.Err(b.error) }

/** Root envelope shared by ID24 JSON lumps:
 *  { "type": kind, "version": "1.0.0", "metadata": {...}, "data": {...} } */
private fun jsonDataRoot(bytes: ByteArray, expectedType: String): Id24Result<JsonObj> {
    val root = when (val r = JsonParser.parse(bytes)) {
        is Id24Result.Ok -> r.value
        is Id24Result.Err -> return r
    }
    if (root !is JsonValue.Obj) return schemaErr("root", "must be an object")
    val obj = JsonObj(root.fields, "")
    val type = when (val r = obj.str("type")) {
        is Id24Result.Ok -> r.value
        is Id24Result.Err -> return r
    }
    if (type != null && !type.equals(expectedType, ignoreCase = true)) {
        return schemaErr("type", "expected \"$expectedType\", got \"$type\"")
    }
    return when (val r = obj.obj("data")) {
        is Id24Result.Ok -> r.value?.let { ok(it) }
            ?: schemaErr("data", "missing data object")
        is Id24Result.Err -> r
    }
}

// ================= GAMECONF =================

/**
 * GAMECONF (ID24): declares IWAD/PWAD requirements, executable
 * (complevel) and mode for a WAD set. All fields nullable; null =
 * do not alter. Merging is destructive overwrite except pwads and
 * options (additive) and executable/mode (maximum wins), per spec.
 */
data class GameConf(
    val title: String? = null,
    val author: String? = null,
    val description: String? = null,
    val version: String? = null,
    val iwad: String? = null,
    val pwads: List<String> = emptyList(),
    val playerTranslations: List<String>? = null,
    val executable: String? = null,
    val mode: String? = null,
    val options: String? = null,
) {
    /** Compat level this GAMECONF demands; null = unspecified. */
    val compatLevel: CompatLevel? get() = executable?.let { EXECUTABLE_COMPAT[it.lowercase()] }

    fun mergedWith(next: GameConf): GameConf = GameConf(
        title = next.title ?: title,
        author = next.author ?: author,
        description = next.description ?: description,
        version = next.version ?: version,
        iwad = next.iwad ?: iwad,
        pwads = pwads + next.pwads,
        playerTranslations = next.playerTranslations ?: playerTranslations,
        executable = maxExecutable(executable, next.executable),
        mode = maxMode(mode, next.mode),
        options = listOfNotNull(options, next.options)
            .filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { null },
    )

    companion object {
        /** Documented executable ladder, lowest to highest. */
        val EXECUTABLES = listOf(
            "doom1.9", "limitremoving", "bugfixed", "boom2.02",
            "complevel9", "mbf", "mbfextra", "mbf21", "mbf21ex", "id24",
        )
        val MODES = listOf("registered", "retail", "commercial")
        private val EXECUTABLE_COMPAT = mapOf(
            "doom1.9" to CompatLevel.VANILLA,
            "limitremoving" to CompatLevel.VANILLA,
            "bugfixed" to CompatLevel.VANILLA,
            "boom2.02" to CompatLevel.BOOM,
            "complevel9" to CompatLevel.BOOM,
            "mbf" to CompatLevel.BOOM,
            "mbfextra" to CompatLevel.BOOM,
            "mbf21" to CompatLevel.MBF21,
            "mbf21ex" to CompatLevel.MBF21,
            "id24" to CompatLevel.ID24,
        )
        private fun maxExecutable(a: String?, b: String?): String? {
            if (a == null) return b
            if (b == null) return a
            return if (EXECUTABLES.indexOf(b.lowercase()) >
                EXECUTABLES.indexOf(a.lowercase())) b else a
        }
        private fun maxMode(a: String?, b: String?): String? {
            if (a == null) return b
            if (b == null) return a
            return if (MODES.indexOf(b.lowercase()) >
                MODES.indexOf(a.lowercase())) b else a
        }

        fun parse(bytes: ByteArray): Id24Result<GameConf> = catchingBail {
            val data = jsonDataRoot(bytes, "gameconf").unwrap()
            val iwad = data.str("iwad").unwrap()
            if (iwad != null && (iwad.contains('/') || iwad.contains('\\'))) {
                return@catchingBail schemaErr(
                    "data.iwad", "must be a filename only, no path")
            }
            val translations = data.strList("playertranslations").unwrap()
            if (translations != null && translations.size < 4) {
                return@catchingBail schemaErr(
                    "data.playertranslations",
                    "needs at least 4 entries, got ${translations.size}",
                )
            }
            val executable = data.str("executable").unwrap()
            if (executable != null && executable.lowercase() !in EXECUTABLES) {
                return@catchingBail schemaErr(
                    "data.executable", "unknown executable \"$executable\"")
            }
            val mode = data.str("mode").unwrap()
            if (mode != null && mode.lowercase() !in MODES) {
                return@catchingBail schemaErr("data.mode", "unknown mode \"$mode\"")
            }
            ok(
                GameConf(
                    title = data.str("title").unwrap(),
                    author = data.str("author").unwrap(),
                    description = data.str("description").unwrap(),
                    version = data.str("version").unwrap(),
                    iwad = iwad,
                    pwads = data.strList("pwads").unwrap() ?: emptyList(),
                    playerTranslations = translations,
                    executable = executable,
                    mode = mode,
                    options = data.str("options").unwrap(),
                )
            )
        }

    }
}

// ================= DEMOLOOP =================

/** DEMOLOOP entry: type 0 = art screen (secondary = music lump,
 *  played once), type 1 = demo playback. outrowipe 0 immediate,
 *  1 melt. Duration is seconds, art entries only. */
data class DemoLoopEntry(
    val primaryLump: String,
    val secondaryLump: String?,
    val durationSeconds: Double,
    val type: Int,
    val outroWipe: Int,
) {
    val isDemo: Boolean get() = type == 1
}

data class DemoLoop(val entries: List<DemoLoopEntry>) {
    companion object {
        fun parse(bytes: ByteArray): Id24Result<DemoLoop> = catchingBail {
            val data = jsonDataRoot(bytes, "demoloop").unwrap()
            val rawEntries = data.arr("entries").unwrap()
                ?: return@catchingBail schemaErr("data.entries", "missing entries array")
            if (rawEntries.isEmpty()) {
                return@catchingBail schemaErr(
                    "data.entries", "needs at least one entry")
            }
            val entries = mutableListOf<DemoLoopEntry>()
            for ((i, raw) in rawEntries.withIndex()) {
                if (raw !is JsonValue.Obj) {
                    return@catchingBail schemaErr(
                        "data.entries[$i]", "must be an object")
                }
                val e = JsonObj(raw.fields, "data.entries[$i]")
                val primary = e.str("primarylump").unwrap()
                    ?: return@catchingBail schemaErr(
                        "data.entries[$i].primarylump", "required")
                val duration = e.double("duration").unwrap() ?: 0.0
                if (duration < 0) {
                    return@catchingBail schemaErr(
                        "data.entries[$i].duration", "must be >= 0")
                }
                val type = e.int("type").unwrap() ?: 0
                if (type !in 0..1) {
                    return@catchingBail schemaErr(
                        "data.entries[$i].type", "must be 0 (art) or 1 (demo)")
                }
                val wipe = e.int("outrowipe").unwrap() ?: 0
                if (wipe !in 0..1) {
                    return@catchingBail schemaErr(
                        "data.entries[$i].outrowipe", "must be 0 or 1")
                }
                entries += DemoLoopEntry(
                    primary, e.str("secondarylump").unwrap(), duration, type, wipe)
            }
            ok(DemoLoop(entries))
        }
    }
}

// ================= SKYDEFS =================

/** SKYDEFS sky kinds: 0 normal, 1 fire, 2 foreground layer. */
data class SkyForeground(
    val name: String,
    val mid: Double = 100.0,
    val scrollX: Double = 0.0,
    val scrollY: Double = 0.0,
    val scaleX: Double = 1.0,
    val scaleY: Double = 1.0,
)

data class SkyDef(
    val type: Int,
    val name: String,
    val mid: Double = 100.0,
    val scrollX: Double = 0.0,
    val scrollY: Double = 0.0,
    val scaleX: Double = 1.0,
    val scaleY: Double = 1.0,
    /** Fire sky palette indices (type 1); at least one. */
    val firePalette: List<Int> = emptyList(),
    /** Fire sky update period in tics (spec updatetime > 0). */
    val fireUpdateTics: Int = 1,
    val foreground: SkyForeground? = null,
)

data class SkyFlatMapping(val flat: String, val sky: String)

data class SkyDefs(
    val skies: List<SkyDef> = emptyList(),
    val flatMappings: List<SkyFlatMapping> = emptyList(),
) {
    fun skyNamed(name: String): SkyDef? =
        skies.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /** Sky for a ceiling flat: flatmapping wins; F_SKY1 is the
     *  reserved default flat. */
    fun skyForFlat(flat: String): SkyDef? {
        val mapped = flatMappings.firstOrNull {
            it.flat.equals(flat, ignoreCase = true)
        }?.sky
        return mapped?.let { skyNamed(it) }
    }

    companion object {
        fun parse(bytes: ByteArray): Id24Result<SkyDefs> = catchingBail {
            val data = jsonDataRoot(bytes, "skydefs").unwrap()
            val rawSkies = data.arr("skies").unwrap()
            val rawMaps = data.arr("flatmapping").unwrap()
            if (rawSkies != null && rawSkies.isEmpty()) {
                return@catchingBail schemaErr("data.skies", "must be non-empty if present")
            }
            if (rawMaps != null && rawMaps.isEmpty()) {
                return@catchingBail schemaErr(
                    "data.flatmapping", "must be non-empty if present")
            }
            val skies = mutableListOf<SkyDef>()
            for ((i, raw) in (rawSkies ?: emptyList()).withIndex()) {
                if (raw !is JsonValue.Obj) {
                    return@catchingBail schemaErr("data.skies[$i]", "must be an object")
                }
                val s = JsonObj(raw.fields, "data.skies[$i]")
                val type = s.int("type").unwrap() ?: 0
                if (type !in 0..2) {
                    return@catchingBail schemaErr(
                        "data.skies[$i].type", "must be 0, 1, or 2")
                }
                val name = s.str("name").unwrap()
                    ?: return@catchingBail schemaErr("data.skies[$i].name", "required")
                val fire = s.obj("fire").unwrap()
                if (fire != null && type != 1) {
                    return@catchingBail schemaErr(
                        "data.skies[$i].fire", "only valid on fire skies (type 1)")
                }
                var palette: List<Int> = emptyList()
                var updateTics = 1
                if (type == 1) {
                    if (fire == null) {
                        return@catchingBail schemaErr(
                            "data.skies[$i].fire", "required on fire skies")
                    }
                    val rawPalette = fire.arr("palette").unwrap()
                        ?: return@catchingBail schemaErr(
                            "data.skies[$i].fire.palette", "required")
                    if (rawPalette.isEmpty()) {
                        return@catchingBail schemaErr(
                            "data.skies[$i].fire.palette", "needs at least one index")
                    }
                    palette = rawPalette.mapIndexed { j, v ->
                        val n = (v as? JsonValue.Num)?.value
                            ?: return@catchingBail schemaErr(
                                "data.skies[$i].fire.palette[$j]", "must be a number")
                        n.toInt().coerceIn(0, 255)
                    }
                    val update = fire.double("updatetime").unwrap() ?: 1.0
                    if (update <= 0) {
                        return@catchingBail schemaErr(
                            "data.skies[$i].fire.updatetime", "must be > 0")
                    }
                    // Spec updatetime is in seconds-ish units; we store
                    // tics at 35 Hz, minimum 1 (labeled conversion).
                    updateTics = maxOf(1, (update * 35).toInt())
                }
                val fg = s.obj("foregroundtex").unwrap()
                if (fg != null && type != 2) {
                    return@catchingBail schemaErr(
                        "data.skies[$i].foregroundtex",
                        "only valid on foreground skies (type 2)")
                }
                val foreground = fg?.let {
                    SkyForeground(
                        name = it.str("name").unwrap()
                            ?: return@catchingBail schemaErr(
                                "data.skies[$i].foregroundtex.name", "required"),
                        mid = it.double("mid").unwrap() ?: 100.0,
                        scrollX = it.double("scrollx").unwrap() ?: 0.0,
                        scrollY = it.double("scrolly").unwrap() ?: 0.0,
                        scaleX = it.double("scalex").unwrap() ?: 1.0,
                        scaleY = it.double("scaley").unwrap() ?: 1.0,
                    )
                }
                skies += SkyDef(
                    type = type, name = name,
                    mid = s.double("mid").unwrap() ?: 100.0,
                    scrollX = s.double("scrollx").unwrap() ?: 0.0,
                    scrollY = s.double("scrolly").unwrap() ?: 0.0,
                    scaleX = s.double("scalex").unwrap() ?: 1.0,
                    scaleY = s.double("scaley").unwrap() ?: 1.0,
                    firePalette = palette,
                    fireUpdateTics = updateTics,
                    foreground = foreground,
                )
            }
            val mappings = mutableListOf<SkyFlatMapping>()
            for ((i, raw) in (rawMaps ?: emptyList()).withIndex()) {
                if (raw !is JsonValue.Obj) {
                    return@catchingBail schemaErr(
                        "data.flatmapping[$i]", "must be an object")
                }
                val m = JsonObj(raw.fields, "data.flatmapping[$i]")
                val flat = m.str("flat").unwrap()
                    ?: return@catchingBail schemaErr(
                        "data.flatmapping[$i].flat", "required")
                val sky = m.str("sky").unwrap()
                    ?: return@catchingBail schemaErr(
                        "data.flatmapping[$i].sky", "required")
                mappings += SkyFlatMapping(flat, sky)
            }
            ok(SkyDefs(skies, mappings))
        }
    }
}

/**
 * Deterministic fire-sky simulation (cosmetic; own RNG stream, never
 * playsim). Classic rising-flame cellular shape from the documented
 * behavior: bottom row primed at the last palette index, each cell
 * averages neighbors below with random decay. Spec floor: at least
 * 64 iterations of priming before first display.
 */
class FireSky(
    val width: Int = 256,
    val height: Int = 128,
    private val palette: List<Int>,
    seed: Int = 0xF17E,
) {
    private val cells = IntArray(width * height)
    private var rngState: Int = if (seed == 0) 1 else seed
    var iterations: Int = 0
        private set

    init {
        require(palette.isNotEmpty()) { "fire palette needs at least one index" }
        prime()
        repeat(64) { step() }
    }

    private fun nextRandom(): Int {
        // xorshift32, cosmetic stream only.
        var x = rngState
        x = x xor (x shl 13); x = x xor (x ushr 17); x = x xor (x shl 5)
        rngState = x
        return x and Int.MAX_VALUE
    }

    private fun prime() {
        for (x in 0 until width) cells[(height - 1) * width + x] = palette.lastIndex
    }

    fun step() {
        prime()
        for (y in 0 until height - 1) {
            for (x in 0 until width) {
                val below = cells[(y + 1) * width + x]
                val decay = nextRandom() % 3
                val spread = (nextRandom() % 3) - 1
                val tx = ((x + spread) % width + width) % width
                cells[y * width + tx] = maxOf(0, below - decay)
            }
        }
        iterations++
    }

    /** Palette index at texel (x, y); y=0 is the top. */
    fun pixel(x: Int, y: Int): Int {
        val cx = ((x % width) + width) % width
        val cy = y.coerceIn(0, height - 1)
        return palette[cells[cy * width + cx].coerceIn(0, palette.lastIndex)]
    }
}

// ================= SBARDEF =================

/** SBARDEF condition: documented type 0-18 + param. */
data class SbarCondition(val type: Int, val param: Int = 0)

enum class SbarElementType { CANVAS, GRAPHIC, ANIMATION, FACE, FACEBG, NUMBER, PERCENTAGE }

/**
 * One SBARDEF element in the transform tree. Coordinates inherit from
 * the parent canvas. Field aliases are accepted on parse (graphic /
 * name / lump; font stem / name / prefix; condition type / condition)
 * because the spec article names the concepts; exact key spellings
 * beyond the documented ones are treated tolerantly and labeled.
 */
data class SbarElement(
    val type: SbarElementType,
    val x: Int = 0,
    val y: Int = 0,
    /** 0 left, 1 center, 2 right (documented alignment shape). */
    val alignment: Int = 0,
    val conditions: List<SbarCondition>? = null,
    val children: List<SbarElement> = emptyList(),
    val graphic: String? = null,
    /** Animation frame lump names + tics per frame. */
    val frames: List<String> = emptyList(),
    val frameTics: Int = 8,
    /** Number font: 0 mono zero-width, 1 mono widest, 2 proportional. */
    val fontType: Int = 0,
    val fontStem: String? = null,
    /** Number source type 0-7 (health/armor/frags/ammo/...). */
    val numberType: Int = 0,
    val numberParam: Int = 0,
    /** Max digits; 0 = natural width. */
    val maxDigits: Int = 0,
)

data class SbarDef(
    /** Virtual resolution, documented 320x200. */
    val width: Int = 320,
    val height: Int = 200,
    val barHeight: Int = 32,
    /** Bars indexed by max(screenblocks-10, 0). */
    val bars: List<SbarElement>,
) {
    fun barForScreenblocks(screenblocks: Int): SbarElement? =
        bars.getOrNull(maxOf(screenblocks - 10, 0).coerceAtMost(bars.lastIndex))

    companion object {
        fun parse(bytes: ByteArray): Id24Result<SbarDef> = catchingBail {
            val data = jsonDataRoot(bytes, "statusbar").unwrap()
            val width = data.int("width").unwrap() ?: 320
            val height = data.int("height").unwrap() ?: 200
            val barHeight = data.int("heightofbar").unwrap()
                ?: data.int("barheight").unwrap() ?: 32
            val rawBars = data.arr("statusbars").unwrap()
                ?: data.arr("bars").unwrap()
                ?: return@catchingBail schemaErr(
                    "data.statusbars", "missing status bar array")
            if (rawBars.isEmpty()) {
                return@catchingBail schemaErr(
                    "data.statusbars", "needs at least one bar")
            }
            val bars = rawBars.mapIndexed { i, raw ->
                parseElement(raw, "data.statusbars[$i]").unwrap()
            }
            ok(SbarDef(width, height, barHeight, bars))
        }

        private fun parseElement(raw: JsonValue, path: String): Id24Result<SbarElement> =
            catchingBail {
                if (raw !is JsonValue.Obj) {
                    return@catchingBail schemaErr(path, "must be an object")
                }
                val e = JsonObj(raw.fields, path)
                val typeName = e.str("type").unwrap()?.lowercase()
                    ?: return@catchingBail schemaErr("$path.type", "required")
                val type = when (typeName) {
                    "canvas" -> SbarElementType.CANVAS
                    "graphic" -> SbarElementType.GRAPHIC
                    "animation" -> SbarElementType.ANIMATION
                    "face" -> SbarElementType.FACE
                    "facebg" -> SbarElementType.FACEBG
                    "number" -> SbarElementType.NUMBER
                    "percentage" -> SbarElementType.PERCENTAGE
                    else -> return@catchingBail schemaErr(
                        "$path.type", "unknown element type \"$typeName\"")
                }
                // Conditions: null = always true; empty array = error.
                val rawConds = e.arr("conditions").unwrap()
                val conditions = rawConds?.let { list ->
                    if (list.isEmpty()) {
                        return@catchingBail schemaErr(
                            "$path.conditions",
                            "empty conditions array is an error (use null)")
                    }
                    list.mapIndexed { i, c ->
                        if (c !is JsonValue.Obj) {
                            return@catchingBail schemaErr(
                                "$path.conditions[$i]", "must be an object")
                        }
                        val co = JsonObj(c.fields, "$path.conditions[$i]")
                        val ctype = co.int("type").unwrap()
                            ?: co.int("condition").unwrap()
                            ?: return@catchingBail schemaErr(
                                "$path.conditions[$i].type", "required")
                        if (ctype !in 0..18) {
                            return@catchingBail schemaErr(
                                "$path.conditions[$i].type",
                                "condition type must be 0-18")
                        }
                        SbarCondition(ctype, co.int("param").unwrap() ?: 0)
                    }
                }
                val children = (e.arr("children").unwrap() ?: emptyList())
                    .mapIndexed { i, child ->
                        parseElement(child, "$path.children[$i]").unwrap()
                    }
                val font = e.obj("font").unwrap()
                val fontType = font?.int("type")?.unwrap() ?: 0
                if (fontType !in 0..2) {
                    return@catchingBail schemaErr(
                        "$path.font.type", "must be 0, 1, or 2")
                }
                val numberType = e.int("numbertype").unwrap()
                    ?: e.int("number").unwrap() ?: 0
                if (type == SbarElementType.NUMBER ||
                    type == SbarElementType.PERCENTAGE
                ) {
                    if (numberType !in 0..7) {
                        return@catchingBail schemaErr(
                            "$path.numbertype", "must be 0-7")
                    }
                }
                val frames = e.strList("frames").unwrap()
                    ?: (e.arr("animation").unwrap()?.mapIndexed { i, f ->
                        (f as? JsonValue.Str)?.value
                            ?: return@catchingBail schemaErr(
                                "$path.animation[$i]", "must be a string")
                    } ?: emptyList())
                ok(
                    SbarElement(
                        type = type,
                        x = e.int("x").unwrap() ?: 0,
                        y = e.int("y").unwrap() ?: 0,
                        alignment = (e.int("alignment").unwrap() ?: 0).coerceIn(0, 2),
                        conditions = conditions,
                        children = children,
                        graphic = e.str("graphic").unwrap()
                            ?: e.str("name").unwrap() ?: e.str("lump").unwrap(),
                        frames = frames,
                        frameTics = maxOf(1, e.int("duration").unwrap() ?: 8),
                        fontType = fontType,
                        fontStem = font?.str("stem")?.unwrap()
                            ?: font?.str("name")?.unwrap()
                            ?: font?.str("prefix")?.unwrap()
                            ?: e.str("fontstem").unwrap(),
                        numberType = numberType,
                        numberParam = e.int("param").unwrap() ?: 0,
                        maxDigits = e.int("maxdigits").unwrap() ?: 0,
                    )
                )
            }
    }
}

// ================= UMAPINFO =================

/**
 * UMAPINFO boss action: when all things of the type are dead, fire
 * the linedef special on the tag. ID24: bossaction accepts a
 * DeHackEd thing number; bossactionednum resolves an editor number.
 */
data class BossAction(
    val dehThingNumber: Int? = null,
    val editorNumber: Int? = null,
    val lineSpecial: Int,
    val tag: Int,
)

data class UmapEpisode(val patch: String, val name: String, val firstMap: String)

/**
 * One UMAPINFO MAP block. `clear` semantics: label clear = name only;
 * intertext/intertextsecret clear = disabled (secret never defaults
 * to intertext); episode clear = no episode. Null = unspecified.
 */
data class UmapInfoMap(
    val mapName: String,
    val levelName: String? = null,
    val author: String? = null,
    val label: String? = null,
    val labelClear: Boolean = false,
    val levelPic: String? = null,
    val next: String? = null,
    val nextSecret: String? = null,
    val skyTexture: String? = null,
    val music: String? = null,
    val parTimeSeconds: Int? = null,
    val endGame: Boolean? = null,
    val interText: String? = null,
    val interTextClear: Boolean = false,
    val interTextSecret: String? = null,
    val interTextSecretClear: Boolean = false,
    val interMusic: String? = null,
    val episodePatch: String? = null,
    val episodeName: String? = null,
    val episodeClear: Boolean = false,
    val bossActions: List<BossAction> = emptyList(),
    val enterAnim: String? = null,
    val exitAnim: String? = null,
    /** Unknown keys kept verbatim (forgiving, labeled). */
    val extras: Map<String, String> = emptyMap(),
) {
    /** Display label: clear = level name only; else label or map name. */
    val displayLabel: String get() = when {
        labelClear -> levelName ?: mapName
        label != null -> label
        else -> mapName
    }
}

data class UmapInfo(val maps: List<UmapInfoMap>) {
    fun mapNamed(name: String): UmapInfoMap? =
        maps.firstOrNull { it.mapName.equals(name, ignoreCase = true) }

    /** Episodes in declaration order (max 8 per spec; extras kept
     *  but flagged by [episodeOverflow]). */
    val episodes: List<UmapEpisode>
        get() = maps.filter { it.episodePatch != null && !it.episodeClear }
            .map { UmapEpisode(it.episodePatch!!, it.episodeName ?: it.mapName, it.mapName) }
    val episodeOverflow: Boolean get() = episodes.size > 8

    /** Next map after [current]; secret exit prefers nextsecret. */
    fun nextMap(current: String, secret: Boolean): String? {
        val entry = mapNamed(current) ?: return null
        return if (secret) entry.nextSecret ?: entry.next else entry.next
    }

    companion object {
        const val MAX_BYTES = 4 * 1024 * 1024

        fun parse(bytes: ByteArray): Id24Result<UmapInfo> {
            if (bytes.size > MAX_BYTES) {
                return err(Id24Error.TooLarge(bytes.size, MAX_BYTES))
            }
            return parse(String(bytes, Charsets.UTF_8))
        }

        fun parse(text: String): Id24Result<UmapInfo> {
            if (text.length > MAX_BYTES) {
                return err(Id24Error.TooLarge(text.length, MAX_BYTES))
            }
            val tokens = try {
                tokenize(text)
            } catch (b: Bail) {
                return Id24Result.Err(b.error)
            }
            val maps = mutableListOf<UmapInfoMap>()
            var i = 0
            fun lineAt(index: Int): Int = tokens.getOrNull(index)?.line ?: 1
            while (i < tokens.size) {
                val head = tokens[i]
                if (!head.text.equals("MAP", ignoreCase = true) || head.quoted) {
                    return err(Id24Error.Umap(
                        "expected MAP block, got \"${head.text}\"", head.line))
                }
                i++
                val nameTok = tokens.getOrNull(i)
                    ?: return err(Id24Error.Umap("MAP needs a name", head.line))
                val mapName = nameTok.text.uppercase()
                i++
                if (tokens.getOrNull(i)?.text != "{") {
                    return err(Id24Error.Umap(
                        "expected '{' after MAP $mapName", lineAt(i)))
                }
                i++
                val fields = LinkedHashMap<String, MutableList<List<Token>>>()
                var closed = false
                while (i < tokens.size) {
                    val tok = tokens[i]
                    if (tok.text == "}") { i++; closed = true; break }
                    if (tok.quoted || !tok.text.all { it.isLetterOrDigit() || it == '_' }) {
                        return err(Id24Error.Umap(
                            "expected key or '}', got \"${tok.text}\"", tok.line))
                    }
                    val key = tok.text.lowercase()
                    i++
                    if (tokens.getOrNull(i)?.text != "=") {
                        return err(Id24Error.Umap(
                            "expected '=' after key $key", lineAt(i)))
                    }
                    i++
                    // Value: comma-separated items until next key= or }.
                    val value = mutableListOf<Token>()
                    while (i < tokens.size) {
                        val t = tokens[i]
                        if (t.text == "}") break
                        // Lookahead: bare word followed by '=' starts a key.
                        if (!t.quoted && t.text != "," &&
                            tokens.getOrNull(i + 1)?.text == "="
                        ) break
                        value += t
                        i++
                    }
                    if (value.isEmpty()) {
                        return err(Id24Error.Umap("key $key has no value", tok.line))
                    }
                    fields.getOrPut(key) { mutableListOf() } += value
                }
                if (!closed) {
                    return err(Id24Error.Umap(
                        "unterminated MAP $mapName block", head.line))
                }
                maps += buildMap(mapName, fields)
            }
            return ok(UmapInfo(maps))
        }

        private data class Token(val text: String, val quoted: Boolean, val line: Int)

        private fun tokenize(text: String): List<Token> {
            val tokens = mutableListOf<Token>()
            var i = 0
            var line = 1
            while (i < text.length) {
                val c = text[i]
                when {
                    c == '\n' -> { line++; i++ }
                    c.isWhitespace() -> i++
                    c == '/' && i + 1 < text.length && text[i + 1] == '/' -> {
                        while (i < text.length && text[i] != '\n') i++
                    }
                    c == '#' -> {
                        while (i < text.length && text[i] != '\n') i++
                    }
                    c == '{' || c == '}' || c == '=' || c == ',' -> {
                        tokens += Token(c.toString(), false, line); i++
                    }
                    c == '"' -> {
                        val startLine = line
                        i++
                        val out = StringBuilder()
                        var closedQuote = false
                        while (i < text.length) {
                            val q = text[i]
                            if (q == '"') { i++; closedQuote = true; break }
                            if (q == '\\' && i + 1 < text.length) {
                                when (text[i + 1]) {
                                    'n' -> out.append('\n')
                                    't' -> out.append('\t')
                                    '"' -> out.append('"')
                                    '\\' -> out.append('\\')
                                    else -> out.append(text[i + 1])
                                }
                                i += 2
                            } else {
                                if (q == '\n') line++
                                out.append(q); i++
                            }
                        }
                        if (!closedQuote) {
                            throw Bail(Id24Error.Umap("unterminated string", startLine))
                        }
                        tokens += Token(out.toString(), true, startLine)
                    }
                    else -> {
                        val start = i
                        while (i < text.length && !text[i].isWhitespace() &&
                            text[i] !in "{}=,\""
                        ) i++
                        if (start == i) i++ // stray char: skip, never loop
                        else tokens += Token(text.substring(start, i), false, line)
                    }
                }
                if (tokens.size > 200_000) {
                    throw Bail(Id24Error.Umap("too many tokens", line))
                }
            }
            return tokens
        }

        private fun buildMap(
            mapName: String,
            fields: Map<String, List<List<Token>>>,
        ): UmapInfoMap {
            fun last(key: String): List<Token>? = fields[key]?.lastOrNull()
            fun text(key: String): String? =
                last(key)?.filter { it.text != "," }?.joinToString(" ") { it.text }
            fun isClear(key: String): Boolean {
                val v = last(key) ?: return false
                return v.size == 1 && !v[0].quoted &&
                    v[0].text.equals("clear", ignoreCase = true)
            }
            fun intValue(key: String): Int? =
                last(key)?.firstOrNull { it.text != "," }?.text?.toIntOrNull()
            fun boolValue(key: String): Boolean? =
                when (text(key)?.lowercase()) {
                    "true" -> true; "false" -> false; else -> null
                }
            val bossActions = mutableListOf<BossAction>()
            for ((key, isEditor) in listOf("bossaction" to false, "bossactionednum" to true)) {
                for (value in fields[key] ?: emptyList()) {
                    val nums = value.filter { it.text != "," }
                        .mapNotNull { it.text.toIntOrNull() }
                    if (nums.size >= 3) {
                        bossActions += BossAction(
                            dehThingNumber = if (isEditor) null else nums[0],
                            editorNumber = if (isEditor) nums[0] else null,
                            lineSpecial = nums[1],
                            tag = nums[2],
                        )
                    }
                }
            }
            val episodeTokens = last("episode")
                ?.filter { it.text != "," } ?: emptyList()
            val known = setOf(
                "levelname", "author", "label", "levelpic", "next",
                "nextsecret", "skytexture", "music", "partime", "endgame",
                "intertext", "intertextsecret", "intermusic", "episode",
                "bossaction", "bossactionednum", "enteranim", "exitanim",
            )
            return UmapInfoMap(
                mapName = mapName,
                levelName = text("levelname"),
                author = text("author"),
                label = if (isClear("label")) null else text("label"),
                labelClear = isClear("label"),
                levelPic = text("levelpic"),
                next = text("next")?.uppercase(),
                nextSecret = text("nextsecret")?.uppercase(),
                skyTexture = text("skytexture"),
                music = text("music"),
                parTimeSeconds = intValue("partime"),
                endGame = boolValue("endgame"),
                interText = if (isClear("intertext")) null else text("intertext"),
                interTextClear = isClear("intertext"),
                interTextSecret = if (isClear("intertextsecret")) null
                    else text("intertextsecret"),
                interTextSecretClear = isClear("intertextsecret"),
                interMusic = text("intermusic"),
                episodePatch = if (isClear("episode")) null
                    else episodeTokens.getOrNull(0)?.text,
                episodeName = if (isClear("episode")) null
                    else episodeTokens.getOrNull(1)?.text,
                episodeClear = isClear("episode"),
                bossActions = bossActions,
                enterAnim = text("enteranim"),
                exitAnim = text("exitanim"),
                extras = fields.filterKeys { it !in known }
                    .mapValues { (_, v) ->
                        v.last().filter { it.text != "," }
                            .joinToString(" ") { it.text }
                    },
            )
        }
    }
}

// ================= Reserved ranges / thing table =================

/**
 * ID24 editor-number ranges (ID24HACKED): 0x0000-0x7FFF create/modify,
 * 0x8000-0x8FFF implementation-defined (no create/modify),
 * 0x9000-0xBFFF reserved id (modify only — the ID24 things live
 * here), 0xC000-0xFFFE community reserved (modify only).
 */
enum class EditorRange { CREATE_MODIFY, IMPL_DEFINED, ID_RESERVED, COMMUNITY_RESERVED }

object Id24Things {
    /** Map THINGS type is signed 16-bit; ID24 numbers arrive negative. */
    fun normalize(rawSigned: Int): Int = rawSigned and 0xFFFF

    fun rangeOf(editorNumber: Int): EditorRange = when (editorNumber and 0xFFFF) {
        in 0x0000..0x7FFF -> EditorRange.CREATE_MODIFY
        in 0x8000..0x8FFF -> EditorRange.IMPL_DEFINED
        in 0x9000..0xBFFF -> EditorRange.ID_RESERVED
        else -> EditorRange.COMMUNITY_RESERVED
    }

    /** True when a patch may create a NEW thing at this editor number. */
    fun mayCreate(editorNumber: Int): Boolean =
        rangeOf(editorNumber) == EditorRange.CREATE_MODIFY

    data class Entry(val editor: Int, val name: String, val sprite: String, val kind: String)

    /**
     * Documented ID24 thing table (DoomWiki ID24 article). NOTE: an
     * earlier draft of this engine registered the Legacy roster at
     * 3007-3012; the verified numbers are 36864+ (M9 correction).
     */
    val TABLE: List<Entry> = listOf(
        Entry(36864, "Ghoul", "GHUL", "monster"),
        Entry(36865, "Banshee", "BSHE", "monster"),
        Entry(36866, "Mindweaver", "CSPI", "monster"),
        Entry(36867, "Shocktrooper", "PPOS", "monster"),
        Entry(36868, "Vassago", "VASS", "monster"),
        Entry(36869, "Tyrant", "CYB2", "monster"),
        Entry(36870, "Tyrant Boss1", "CYB2", "monster"),
        Entry(36871, "Tyrant Boss2", "CYB2", "monster"),
        Entry(36872, "Obstacle", "", "obstacle"),
    ) + (36873..36895).map { Entry(it, "Decoration $it", "", "decoration") } +
        (36896..36906).map { Entry(it, "Obstacle $it", "", "obstacle") } +
        listOf(
            Entry(36907, "Light Source", "", "light"),
            Entry(36908, "Light Source 2", "", "light"),
            Entry(36909, "Light Source 3", "", "light"),
            Entry(36910, "Ambient Sound", "", "ambient"),
            Entry(36911, "Ambient Sound 2", "", "ambient"),
            Entry(36912, "Ambient Sound 3", "", "ambient"),
            Entry(36913, "Ambient Portal Close", "", "ambient"),
            Entry(36914, "Fuel Can", "", "pickup"),
            Entry(36915, "Fuel Tank", "", "pickup"),
            Entry(36916, "Heatwave Generator", "", "weapon-pickup"),
            Entry(36917, "Incinerator", "", "weapon-pickup"),
        )

    fun entry(editor: Int): Entry? = TABLE.firstOrNull { it.editor == editor }
    val RANGE: IntRange = 36864..36917

    /**
     * Glenn's Legacy build editor numbers 3007-3014 alias the first
     * eight canonical ID24 monsters 36864-36871 (Ghoul..Tyrant Boss2,
     * sequential order ASSUMED, labeled). Loader must accept both;
     * canonical form is always 36864+. Callers gate on ID24 active so
     * non-ID24 maps using 3007-3014 for custom things are untouched.
     */
    val LEGACY_ALIAS_RANGE: IntRange = 3007..3014
    fun canonical(editor: Int): Int {
        val n = normalize(editor)
        return if (n in LEGACY_ALIAS_RANGE) 36864 + (n - 3007) else n
    }
    fun isId24Thing(editor: Int): Boolean = canonical(editor) in RANGE
}

// ================= ID24 linedef specials 2048-2098 =================

/**
 * Reserved ID24 linedef specials (2048-4095 id/affiliates; ZokumBSP
 * 998/999/1048/1078-1086 untouched). Registered as data with
 * id24=true; the simulator gates them on id24FeaturesActive, so
 * strict/Boom/MBF21 maps containing them are inert.
 *
 * Amount encodings (ours, documented here):
 *  - FLOOR_CEIL_TRANSFORM: 0 offset floor, 1 offset ceil, 2 offset
 *    both, 3 rotate floor, 4 rotate ceil, 5 rotate both,
 *    6 offset+rotate floor, 7 ceil, 8 both. Always-on statics;
 *    offset vector / rotation from the control line direction.
 *  - MUSIC_CHANGE: 0 loop-if-defined, 1 play-once,
 *    2 loop-or-reset-to-default, 3 once-or-reset. Upper texture =
 *    front-side lump, lower = back-side lump.
 *  - EXIT_RESET: 0 normal exit + inventory reset, 1 secret + reset.
 *  - SECTOR_TINT: 0 static, 1 interactive. Colormap lump name from
 *    upper (front) / lower (back) texture; missing = clear.
 *  - SCROLL_BOTH_SIDES: 0 left, 1 right, 2 by target-sector scroll/8,
 *    3 by sector movement/8, 4 accelerate by movement/8.
 */
object Id24Specials {
    fun registerInto(r: EngineRegistries) {
        fun reg(
            number: Int, name: String, trigger: SpecialTrigger,
            kind: SpecialKind, repeatable: Boolean, amount: Int = 0,
        ) = r.linedefSpecials.register(
            LinedefSpecial(
                number = number, name = name, id24 = true,
                trigger = trigger, kind = kind, repeatable = repeatable,
                amount = amount, tagged = true,
            )
        )
        val use = SpecialTrigger.USE
        val walk = SpecialTrigger.WALK
        val shoot = SpecialTrigger.SHOOT
        // 2048-2056 floor/ceiling transforms (always-on statics).
        val transformNames = listOf(
            "offset floor", "offset ceiling", "offset floor+ceiling",
            "rotate floor", "rotate ceiling", "rotate floor+ceiling",
            "offset+rotate floor", "offset+rotate ceiling",
            "offset+rotate floor+ceiling",
        )
        for ((i, label) in transformNames.withIndex()) {
            reg(2048 + i, "ID24 $label", use,
                SpecialKind.FLOOR_CEIL_TRANSFORM, true, amount = i)
        }
        // Music-change classes: W1 WR S1 SR G1 GR per class.
        val triggers = listOf(
            walk to false, walk to true, use to false,
            use to true, shoot to false, shoot to true,
        )
        val triggerNames = listOf("W1", "WR", "S1", "SR", "G1", "GR")
        fun musicClass(base: Int, amount: Int, label: String) {
            for ((i, pair) in triggers.withIndex()) {
                reg(base + i, "ID24 music $label ${triggerNames[i]}",
                    pair.first, SpecialKind.MUSIC_CHANGE, pair.second,
                    amount = amount)
            }
        }
        musicClass(2057, 0, "loop")
        musicClass(2063, 1, "once")
        // 2069-2074 reset exits.
        reg(2069, "ID24 W1 exit + reset inventory", walk,
            SpecialKind.EXIT_RESET, false, amount = 0)
        reg(2070, "ID24 S1 exit + reset inventory", use,
            SpecialKind.EXIT_RESET, false, amount = 0)
        reg(2071, "ID24 G1 exit + reset inventory", shoot,
            SpecialKind.EXIT_RESET, false, amount = 0)
        reg(2072, "ID24 W1 secret exit + reset inventory", walk,
            SpecialKind.EXIT_RESET, false, amount = 1)
        reg(2073, "ID24 S1 secret exit + reset inventory", use,
            SpecialKind.EXIT_RESET, false, amount = 1)
        reg(2074, "ID24 G1 secret exit + reset inventory", shoot,
            SpecialKind.EXIT_RESET, false, amount = 1)
        // 2075 static tint; 2076-2081 interactive tint W1..GR.
        reg(2075, "ID24 static sector tint", use,
            SpecialKind.SECTOR_TINT, true, amount = 0)
        for ((i, pair) in triggers.withIndex()) {
            reg(2076 + i, "ID24 sector tint ${triggerNames[i]}",
                pair.first, SpecialKind.SECTOR_TINT, pair.second, amount = 1)
        }
        // 2082-2086 both-sidedef scrollers (statics).
        val scrollNames = listOf(
            "scroll both sides left", "scroll both sides right",
            "scroll both sides by sector scroll/8",
            "scroll both sides by sector movement/8",
            "scroll both sides accelerate by movement/8",
        )
        for ((i, label) in scrollNames.withIndex()) {
            reg(2082 + i, "ID24 $label", use,
                SpecialKind.SCROLL_BOTH_SIDES, true, amount = i)
        }
        musicClass(2087, 2, "loop-or-reset")
        musicClass(2093, 3, "once-or-reset")
    }
}

// ================= Lump loading into registries =================

/** ID24 lump data held on the registries; null = lump absent. */
class Id24Data {
    var gameConf: GameConf? = null
    var umapInfo: UmapInfo? = null
    var sbarDef: SbarDef? = null
    var skyDefs: SkyDefs? = null
    var demoLoop: DemoLoop? = null
    /** Parse errors by lump name; loading never crashes the host. */
    val errors = LinkedHashMap<String, Id24Error>()
}

object Id24Lumps {
    /**
     * Parse ID24 lumps from [wad] into [registries].id24. Callers gate
     * consumption on id24FeaturesActive; parsing itself is inert data.
     * Returns lump names successfully loaded.
     */
    fun loadInto(wad: WadFile, registries: EngineRegistries): List<String> {
        val loaded = mutableListOf<String>()
        val data = registries.id24
        fun <T> load(name: String, parse: (ByteArray) -> Id24Result<T>, set: (T) -> Unit) {
            val lump = wad.lump(name) ?: return
            when (val r = parse(lump.data)) {
                is Id24Result.Ok -> { set(r.value); loaded += name }
                is Id24Result.Err -> data.errors[name] = r.error
            }
        }
        load("GAMECONF", GameConf::parse) { data.gameConf = it }
        load("UMAPINFO", UmapInfo::parse) { data.umapInfo = it }
        load("SBARDEF", SbarDef::parse) { data.sbarDef = it }
        load("SKYDEFS", SkyDefs::parse) { data.skyDefs = it }
        load("DEMOLOOP", DemoLoop::parse) { data.demoLoop = it }
        return loaded
    }
}
