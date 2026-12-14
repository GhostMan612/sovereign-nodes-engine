package dev.sovereign.nodesengine.core

/**
 * DEHACKED / BEX patch parser + registry application (M7).
 *
 * Clean-room source log: docs/clean-room/SOURCE-LOG.md. Block/field
 * names and shapes follow the documented DeHackEd/BEX reference
 * (Eternity wiki DeHackEd/BEX reference; DoomWiki DeHackEd article):
 * Thing/Frame/Pointer/Sound/Ammo/Weapon/Cheat/Misc/Text/Sprite blocks
 * and BEX [STRINGS]/[PARS]/[CODEPTR]/[SPRITES]/[SOUNDS]/[MUSIC]/
 * [HELPER]. DeHackEd thing/weapon/ammo numbering is the documented
 * table order. No Boom/PrBoom/GZDoom source was consulted.
 *
 * Application is gated: [DehackedPatch.applyTo] is inert unless Boom
 * features are active (profile + compat), so VANILLA_STRICT hashes
 * cannot change. Frame/codepointer/sound/sprite overrides are stored
 * as registry data; the full frame-state machine is M8 territory.
 */

sealed interface DehError {
    data class TooLarge(val size: Int, val cap: Int) : DehError
    data class Malformed(val line: Int, val text: String, val why: String) : DehError
}

sealed interface DehResult {
    data class Ok(val patch: DehackedPatch) : DehResult
    data class Err(val error: DehError) : DehResult
}

data class DehApplyReport(
    val applied: Boolean,
    val thingsChanged: Int = 0,
    val weaponsChanged: Int = 0,
    val blocksStored: Int = 0,
    val skippedUnknownThings: Int = 0,
)

class DehackedPatch {
    val things = LinkedHashMap<Int, MutableMap<String, String>>()
    val frames = LinkedHashMap<Int, MutableMap<String, String>>()
    val pointers = LinkedHashMap<Int, String>()
    val sounds = LinkedHashMap<Int, MutableMap<String, String>>()
    val ammo = LinkedHashMap<Int, MutableMap<String, String>>()
    val weapons = LinkedHashMap<Int, MutableMap<String, String>>()
    val cheats = LinkedHashMap<Int, MutableMap<String, String>>()
    val misc = LinkedHashMap<String, String>()
    val textReplacements = LinkedHashMap<String, String>()
    val strings = LinkedHashMap<String, String>()
    val pars = LinkedHashMap<String, Int>()
    val codePointers = LinkedHashMap<Int, String>()
    val spriteNames = LinkedHashMap<Int, String>()
    val soundNames = LinkedHashMap<Int, String>()
    val musicNames = LinkedHashMap<Int, String>()
    val spriteOffsets = LinkedHashMap<Int, String>()
    var helperThing: Int? = null

    val blockCount: Int get() = things.size + frames.size + pointers.size +
        sounds.size + ammo.size + weapons.size + cheats.size +
        (if (misc.isEmpty()) 0 else 1) + textReplacements.size +
        strings.size + pars.size + codePointers.size + spriteNames.size +
        soundNames.size + musicNames.size + spriteOffsets.size

    /** Documented DeHackEd thing number -> editor number (subset we
     *  register; unmapped numbers are stored/skipped, never invented). */
    companion object {
        val THING_EDITOR: Map<Int, Int> = mapOf(
            2 to 3004, 3 to 9, 4 to 64, 6 to 66, 9 to 67, 11 to 65,
            12 to 3001, 13 to 3002, 14 to 58, 15 to 3005, 16 to 3003,
            18 to 69, 19 to 3006, 20 to 7, 21 to 68, 22 to 16,
            23 to 71, 24 to 84, 25 to 72, 26 to 88, 31 to 2035,
            // Items (documented order after projectiles/effects).
            44 to 2018, 45 to 2019, 46 to 2014, 47 to 2015, 48 to 5,
            49 to 13, 50 to 6, 51 to 40, 52 to 38, 53 to 39,
            54 to 2011, 55 to 2012, 56 to 2013, 57 to 2022, 58 to 2023,
            59 to 2024, 60 to 2026, 61 to 2025, 62 to 2025, 63 to 2045,
            64 to 2007, 65 to 2008, 66 to 2047, 67 to 2010, 68 to 2048,
            69 to 2049, 70 to 17, 71 to 2046, 72 to 8, 73 to 83,
            74 to 2005, 75 to 2001, 76 to 2002, 77 to 2003, 78 to 2004,
            79 to 2006, 80 to 82,
        )
        /** Documented weapon order: fist, pistol, shotgun, chaingun,
         *  rocket, plasma, BFG, chainsaw, super shotgun. */
        val WEAPON_IDS = listOf(
            "fist", "pistol", "shotgun", "chaingun", "rocket-launcher",
            "plasma-gun", "bfg9000", "chainsaw", "super-shotgun",
        )
        /** Ammo order: bullets, shells, cells, rockets. */
        val AMMO_TYPES = listOf(AmmoType.BULLETS, AmmoType.SHELLS, AmmoType.CELLS, AmmoType.ROCKETS)
    }

    fun applyTo(
        registries: EngineRegistries,
        profile: EngineProfile,
        compat: CompatLevel,
    ): DehApplyReport {
        if (!boomFeaturesActive(profile, compat)) {
            return DehApplyReport(applied = false)
        }
        var thingsChanged = 0
        var skipped = 0
        for ((dehNumber, fields) in things) {
            val editor = THING_EDITOR[dehNumber]
            if (editor == null) { skipped++; continue }
            val def = registries.things[ThingId(editor)]
            if (def == null) { skipped++; continue }
            var next: ThingDefinition = def
            fun intField(name: String): Int? = fields[name]?.trim()?.toIntOrNull()
            intField("Hit points")?.let { next = next.copy(hitPoints = it.coerceAtLeast(1)) }
            intField("Speed")?.let {
                next = next.copy(speed = if (it > 1000) it shr 16 else it)
            }
            intField("Width")?.let {
                next = next.copy(radius = (if (it > 1000) it shr 16 else it).coerceAtLeast(1))
            }
            intField("Height")?.let {
                next = next.copy(height = (if (it > 1000) it shr 16 else it).coerceAtLeast(1))
            }
            intField("Pain chance")?.let { next = next.copy(painChance = it.coerceIn(0, 255)) }
            intField("Reaction time")?.let { next = next.copy(reactionTics = it.coerceAtLeast(0)) }
            intField("Missile damage")?.let { next = next.copy(missileDamage = it.coerceAtLeast(0)) }
            fields["Bits"]?.let { bits ->
                val names = bits.uppercase()
                val numeric = bits.trim().toLongOrNull()
                fun has(bit: Long, name: String) =
                    (numeric != null && numeric and bit != 0L) || name in names
                if (has(0x2, "SOLID")) next = next.copy(solid = true)
                if (has(0x200, "NOGRAVITY") || has(0x4000, "FLOAT")) next = next.copy(flying = true)
                if (has(0x400000, "COUNTKILL")) next = next.copy(monster = true)
            }
            val newId = intField("ID #")
            if (newId != null && newId != editor && newId > 0) {
                registries.things.remove(ThingId(editor))
                next = next.copy(id = ThingId(newId))
                if (registries.things[ThingId(newId)] == null) {
                    registries.things.register(next)
                } else {
                    registries.things.replace(next)
                }
            } else {
                registries.things.replace(next)
            }
            thingsChanged++
        }

        var weaponsChanged = 0
        for ((index, fields) in weapons) {
            val id = WEAPON_IDS.getOrNull(index) ?: continue
            val def = registries.weapons[WeaponId(id)] ?: continue
            var next: WeaponDefinition = def
            fields["Ammo type"]?.trim()?.toIntOrNull()?.let { ammoIndex ->
                next = next.copy(
                    ammoType = AMMO_TYPES.getOrNull(ammoIndex) ?: AmmoType.NONE,
                )
            }
            fields["Ammo per shot"]?.trim()?.toIntOrNull()?.let {
                next = next.copy(ammoPerShot = it.coerceAtLeast(0))
            }
            if (registries.weapons.replace(next)) weaponsChanged++
        }

        val data = registries.dehacked
        for ((frame, fields) in frames) {
            val stored = data.frames.getOrPut(frame) { LinkedHashMap() }
            for ((k, v) in fields) v.trim().toIntOrNull()?.let { stored[k] = it }
        }
        for ((frame, target) in pointers) data.codePointers[frame] = target
        for ((frame, name) in codePointers) data.codePointers[frame] = name
        for ((sound, fields) in sounds) {
            val stored = data.sounds.getOrPut(sound) { LinkedHashMap() }
            for ((k, v) in fields) v.trim().toIntOrNull()?.let { stored[k] = it }
        }
        for ((index, fields) in ammo) {
            fields["Max ammo"]?.trim()?.toIntOrNull()?.let { data.ammoMax[index] = it }
            fields["Per ammo"]?.trim()?.toIntOrNull()?.let { data.ammoPer[index] = it }
        }
        for ((k, v) in misc) v.trim().toIntOrNull()?.let { data.misc[k] = it }
        // Misc BFG Cells/Shot lands on the weapon definition.
        data.misc["BFG Cells/Shot"]?.let { cells ->
            registries.weapons[WeaponId("bfg9000")]?.let { bfg ->
                registries.weapons.replace(bfg.copy(ammoPerShot = cells.coerceAtLeast(0)))
            }
        }
        for ((old, new) in textReplacements) data.strings[old] = new
        for ((k, v) in strings) data.strings[k] = v
        for ((k, v) in pars) data.pars[k] = v
        for ((k, v) in spriteNames) data.sprites[k] = v
        for ((k, v) in spriteOffsets) data.sprites[k] = v
        for ((k, v) in soundNames) data.soundNames[k] = v
        for ((k, v) in musicNames) data.musicNames[k] = v
        for ((index, fields) in cheats) {
            for ((k, v) in fields) data.cheats["$index:$k"] = v
        }
        helperThing?.let { data.misc["Helper Thing"] = it }
        data.appliedPatches++
        return DehApplyReport(
            applied = true,
            thingsChanged = thingsChanged,
            weaponsChanged = weaponsChanged,
            blocksStored = blockCount,
            skippedUnknownThings = skipped,
        )
    }
}

object DehackedParser {
    const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_LINES = 200_000

    fun parse(bytes: ByteArray): DehResult {
        if (bytes.size > MAX_BYTES) {
            return DehResult.Err(DehError.TooLarge(bytes.size, MAX_BYTES))
        }
        // Latin-1 keeps byte<->char 1:1 for Text block lengths.
        val text = String(bytes, Charsets.ISO_8859_1)
        return parse(text)
    }

    fun parse(text: String): DehResult {
        val patch = DehackedPatch()
        val lines = text.split('\n')
        if (lines.size > MAX_LINES) {
            return DehResult.Err(DehError.TooLarge(lines.size, MAX_LINES))
        }
        var section = ""
        var sectionIndex = -1
        var i = 0
        fun fieldsFor(map: LinkedHashMap<Int, MutableMap<String, String>>): MutableMap<String, String> =
            map.getOrPut(sectionIndex) { LinkedHashMap() }

        while (i < lines.size) {
            val raw = lines[i].trimEnd('\r')
            val line = raw.trim()
            i++
            if (line.isEmpty() || line.startsWith("#")) continue
            val lower = line.lowercase()

            // Text block consumes raw characters across lines.
            val textMatch = Regex("""(?i)Text\s+(\d+)\s+(\d+)""").matchEntire(line)
            if (textMatch != null) {
                val oldLen = textMatch.groupValues[1].toIntOrNull() ?: 0
                val newLen = textMatch.groupValues[2].toIntOrNull() ?: 0
                // Rebuild the remaining raw stream from this point.
                val rest = lines.drop(i).joinToString("\n")
                if (oldLen < 0 || newLen < 0 || oldLen + newLen > rest.length + lines.size) {
                    return DehResult.Err(DehError.Malformed(i, line, "text lengths exceed patch"))
                }
                val joined = rest.replace("\r\n", "\n")
                if (oldLen + newLen > joined.length) {
                    return DehResult.Err(DehError.Malformed(i, line, "text lengths exceed patch"))
                }
                val old = joined.substring(0, oldLen)
                val new = joined.substring(oldLen, oldLen + newLen)
                patch.textReplacements[old] = new
                // Advance line cursor past consumed characters.
                var consumed = oldLen + newLen
                while (consumed > 0 && i < lines.size) {
                    val take = minOf(consumed, lines[i].trimEnd('\r').length + 1)
                    consumed -= take
                    i++
                }
                section = ""
                continue
            }

            val blockMatch = Regex(
                """(?i)(Thing|Frame|Pointer|Sound|Ammo|Weapon|Cheat|Sprite)\s+(\d+).*"""
            ).matchEntire(line)
            if (blockMatch != null && !line.contains('=')) {
                section = blockMatch.groupValues[1].lowercase()
                sectionIndex = blockMatch.groupValues[2].toIntOrNull() ?: -1
                continue
            }
            if (lower == "misc" || lower.startsWith("misc ")) { section = "misc"; continue }
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.lowercase()
                continue
            }
            if (lower.startsWith("patch file") || lower.startsWith("doom version") ||
                lower.startsWith("patch format") || lower.startsWith("include")
            ) continue

            // [PARS] lines have no '='.
            if (section == "[pars]") {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 3 && parts[0].equals("par", ignoreCase = true)) {
                    val nums = parts.drop(1).mapNotNull { it.toIntOrNull() }
                    when (nums.size) {
                        3 -> patch.pars["E${nums[0]}M${nums[1]}"] = nums[2]
                        2 -> patch.pars["MAP%02d".format(nums[0])] = nums[1]
                        else -> return DehResult.Err(
                            DehError.Malformed(i, line, "par line needs 2 or 3 numbers")
                        )
                    }
                }
                continue
            }
            if (section == "[helper]") {
                line.toIntOrNull()?.let { patch.helperThing = it }
                continue
            }

            val eq = line.indexOf('=')
            if (eq < 0) {
                // Forgiving outside known blocks (documented parser
                // behavior); inside a block a non-field line is typed.
                if (section.isNotEmpty()) {
                    return DehResult.Err(DehError.Malformed(i, line, "expected field = value"))
                }
                continue
            }
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()
            when (section) {
                "thing" -> fieldsFor(patch.things)[key] = value
                "frame" -> fieldsFor(patch.frames)[key] = value
                "sound" -> fieldsFor(patch.sounds)[key] = value
                "ammo" -> fieldsFor(patch.ammo)[key] = value
                "weapon" -> fieldsFor(patch.weapons)[key] = value
                "cheat" -> fieldsFor(patch.cheats)[key] = value
                "misc" -> patch.misc[key] = value
                "pointer" -> {
                    // Pointer block: Codep Frame = <frame number>
                    if (key.equals("Codep Frame", ignoreCase = true)) {
                        patch.pointers[sectionIndex] = "frame:$value"
                    }
                }
                "sprite" -> {
                    if (key.equals("Offset", ignoreCase = true)) {
                        patch.spriteOffsets[sectionIndex] = value
                    }
                }
                "[strings]" -> patch.strings[key] = unescape(value)
                "[codeptr]" -> {
                    val frameNo = Regex("""(?i)frame\s+(\d+)""")
                        .matchEntire(key)?.groupValues?.get(1)?.toIntOrNull()
                    if (frameNo != null) patch.codePointers[frameNo] = value
                }
                "[sprites]" -> key.toIntOrNull()?.let { patch.spriteNames[it] = value }
                "[sounds]" -> key.toIntOrNull()?.let { patch.soundNames[it] = value }
                "[music]" -> key.toIntOrNull()?.let { patch.musicNames[it] = value }
                else -> Unit // unknown section fields ignored (forgiving)
            }
        }
        return DehResult.Ok(patch)
    }

    private fun unescape(value: String): String =
        value.replace("\\n", "\n").replace("\\t", "\t").replace("\\\\", "\\")
}
