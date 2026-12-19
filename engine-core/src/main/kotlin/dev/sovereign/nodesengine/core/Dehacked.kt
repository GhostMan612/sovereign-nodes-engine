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
 * cannot change. M8: MBF21-only fields (MBF21 Bits, thing groups,
 * frame-machine entry points, DEHEXTRA thing creation, weapon bits)
 * apply only at MBF21 compat; Boom-compat application is exactly the
 * M7 behavior. Frame definitions are built as registry data and
 * executed by the simulator only when MBF21 features are active.
 *
 * M9 ID24HACKED (superset of DSDHacked, CC0 spec): block indices span
 * the full signed 32-bit range, USER_ mnemonics name new indices,
 * editor-number ranges gate creation (0x9000-0xBFFF id-reserved and
 * 0xC000-0xFFFE community are modify-only; 0x8000-0x8FFF is
 * implementation-defined, no create/modify), and thing fields for
 * respawn behavior / dropped item / pickup item type / ID24 bits /
 * pickup ammo category / self-damage factor apply only at ID24
 * compat. Below ID24, application is exactly the M8 behavior.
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
    /** DEHEXTRA things created as new definitions (M8, MBF21 only). */
    val dehExtraThingsCreated: Int = 0,
    /** Executable frame definitions built (M8). */
    val framesBuilt: Int = 0,
    /** Non-zero args beyond a codepointer's documented count.
     *  The MBF21 spec makes excess args an error; we count and
     *  ignore them rather than rejecting the whole patch (labeled). */
    val excessArgs: Int = 0,
    /** DEHEXTRA sprite/sound numbers outside the documented ranges. */
    val outOfRangeExtra: Int = 0,
    /** Things changed by ID24HACKED-only fields (M9, ID24 compat). */
    val id24ThingsChanged: Int = 0,
    /** Creations refused by ID24 editor-range rules (M9). */
    val id24RangeViolations: Int = 0,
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
    /** ID24HACKED USER_ mnemonic -> allocated block index (M9). */
    val userMnemonics = LinkedHashMap<String, Int>()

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
            // ID24 weapons (M9); indices 9/10 assumed order, applied
            // only at ID24 compat so lower levels stay bit-identical.
            "flamethrower", "calamity-blade",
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
        val mbf21 = mbf21FeaturesActive(profile, compat)
        val id24 = id24FeaturesActive(profile, compat)
        var thingsChanged = 0
        var id24ThingsChanged = 0
        var id24RangeViolations = 0
        var skipped = 0
        var dehExtraCreated = 0
        for ((dehNumber, fields) in things) {
            fun intField(name: String): Int? = fields[name]?.trim()?.toIntOrNull()
            fun argsArray(): IntArray? {
                if ((1..8).none { fields.containsKey("Args$it") }) return null
                return IntArray(8) { intField("Args${it + 1}") ?: 0 }
            }
            argsArray()?.let { registries.dehacked.thingArgs[dehNumber] = it }
            val editor = THING_EDITOR[dehNumber]
            // ID24HACKED: a block index inside the ID24 editor range
            // addresses that ID24 thing directly (modify-only range).
            val existing = editor?.let { registries.things[ThingId(it)] }
                ?: if (id24 && dehNumber in Id24Things.RANGE) {
                    registries.things[ThingId(dehNumber)]
                } else null
            // DEHEXTRA: a thing block in 151..250 with no vanilla
            // counterpart creates a new definition (MBF21 only).
            // ID24HACKED USER_ mnemonics (synthetic indices >=
            // 1_000_000 from the parser) also create at ID24.
            val isExtra = dehNumber in DehExtra.THING_RANGE
            val isUser = id24 && dehNumber >= 1_000_000
            if (existing == null && !(mbf21 && isExtra) && !isUser) {
                skipped++; continue
            }
            var next: ThingDefinition = existing ?: ThingDefinition(
                id = ThingId(
                    intField("ID #")?.takeIf { it > 0 }
                        ?: DehExtra.fallbackEditorNumber(dehNumber)
                ),
                name = "dehextra-$dehNumber",
                hitPoints = 100, speed = 8, radius = 20,
                roles = setOf(CombatRole.FODDER),
            )
            // ID24 editor-range guard first: modify-only / impl-defined
            // ranges refuse creation of new things (counted), even
            // when a definition already occupies the number.
            if (id24 && existing == null && !Id24Things.mayCreate(next.id.editorNumber)) {
                id24RangeViolations++; skipped++; continue
            }
            // Reserved-range guard: never replace Sovereign/ID24 defs.
            if (existing == null &&
                registries.things[next.id] != null
            ) { skipped++; continue }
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
                // MBF friendly flag (name form; sign bit numeric).
                if (mbf21 && has(0x80000000L, "FRIEND")) next = next.copy(friendly = true)
            }
            if (mbf21) {
                // MBF21-only thing fields (documented names).
                fields["MBF21 Bits"]?.let {
                    next = next.copy(mbf21Bits = parseFlagSet(it, Mbf21ThingBits.BY_NAME))
                }
                intField("Infighting group")?.let { next = next.copy(infightingGroup = it) }
                intField("Projectile group")?.let { next = next.copy(projectileGroup = it) }
                intField("Splash group")?.let { next = next.copy(splashGroup = it) }
                intField("Melee range")?.let {
                    next = next.copy(meleeRange = (if (it > 1000) it shr 16 else it).coerceAtLeast(0))
                }
                intField("Fast speed")?.let {
                    next = next.copy(fastSpeed = (if (it > 1000) it shr 16 else it).coerceAtLeast(0))
                }
                intField("Initial frame")?.let { next = next.copy(initialFrame = it) }
                intField("First moving frame")?.let { next = next.copy(firstMovingFrame = it) }
                intField("Injury frame")?.let { next = next.copy(injuryFrame = it) }
                intField("Close attack frame")?.let { next = next.copy(closeAttackFrame = it) }
                intField("Far attack frame")?.let { next = next.copy(farAttackFrame = it) }
                intField("Death frame")?.let { next = next.copy(deathFrame = it) }
                intField("Exploding frame")?.let { next = next.copy(explodingFrame = it) }
                intField("Respawn frame")?.let { next = next.copy(respawnFrame = it) }
                if (next.dehNumber < 0) next = next.copy(dehNumber = dehNumber)
                // A frame-driven extra with attack frames is a monster
                // even without COUNTKILL (documented shape, labeled).
                if (existing == null && !next.monster &&
                    (next.farAttackFrame >= 0 || next.closeAttackFrame >= 0)
                ) next = next.copy(monster = true, solid = true)
            }
            if (id24) {
                // ID24HACKED thing fields. Field-name aliases accepted
                // (spec concepts; exact spellings treated tolerantly).
                var touched = false
                fun id24Int(vararg names: String): Int? {
                    for (name in names) intField(name)?.let { return it }
                    return null
                }
                id24Int("Respawn behavior", "Respawn behaviour")?.let {
                    next = next.copy(respawnBehavior = it.coerceIn(0, 2)); touched = true
                }
                id24Int("Dropped item", "Drop item", "Dropped thing")?.let {
                    // Value is a thing index; resolve via editor table
                    // when known, else keep as editor number directly.
                    next = next.copy(
                        dropThingEditor = THING_EDITOR[it] ?: it); touched = true
                }
                id24Int("Pickup item type", "Item type")?.let {
                    next = next.copy(pickupItemType = it); touched = true
                }
                fields["ID24 Bits"]?.let {
                    next = next.copy(id24Bits = parseFlagSet(it, emptyMap()))
                    touched = true
                }
                id24Int("Pickup ammo category", "Ammo category")?.let {
                    next = next.copy(pickupAmmoCategory = it); touched = true
                }
                fields["Self damage factor"]?.trim()?.toDoubleOrNull()?.let { f ->
                    // Fraction (<=2) or percent; stored as percent.
                    val percent = if (f <= 2.0) (f * 100).toInt() else f.toInt()
                    next = next.copy(
                        selfDamageFactorPercent = percent.coerceIn(0, 1000))
                    touched = true
                }
                if (touched) id24ThingsChanged++
            }
            val newId = intField("ID #")
            when {
                existing == null -> {
                    registries.things.register(next)
                    dehExtraCreated++
                }
                newId != null && editor != null && newId != editor && newId > 0 &&
                    !(id24 && !Id24Things.mayCreate(newId) &&
                        registries.things[ThingId(newId)] == null) -> {
                    registries.things.remove(ThingId(editor))
                    next = next.copy(id = ThingId(newId))
                    if (registries.things[ThingId(newId)] == null) {
                        registries.things.register(next)
                    } else {
                        registries.things.replace(next)
                    }
                }
                else -> registries.things.replace(next)
            }
            thingsChanged++
        }

        var weaponsChanged = 0
        for ((index, fields) in weapons) {
            // ID24 weapon indices are inert below ID24 compat (M9).
            if (index >= 9 && !id24) continue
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
            if (mbf21) {
                fields["MBF21 Bits"]?.let {
                    next = next.copy(mbf21Bits = parseFlagSet(it, Mbf21WeaponBits.BY_NAME))
                }
                fun frameField(name: String): Int? =
                    fields[name]?.trim()?.toIntOrNull()
                frameField("Bobbing frame")?.let { next = next.copy(bobbingFrame = it) }
                frameField("Select frame")?.let { next = next.copy(selectFrame = it) }
                frameField("Deselect frame")?.let { next = next.copy(deselectFrame = it) }
                frameField("Shooting frame")?.let { next = next.copy(shootingFrame = it) }
                frameField("Flash frame")?.let { next = next.copy(flashFrame = it) }
                if (next.dehIndex < 0) next = next.copy(dehIndex = index)
                if ((1..8).any { fields.containsKey("Args$it") }) {
                    registries.dehacked.weaponArgs[index] =
                        IntArray(8) { fields["Args${it + 1}"]?.trim()?.toIntOrNull() ?: 0 }
                }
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
        if (id24) {
            for ((name, index) in userMnemonics) data.userMnemonics[name] = index
            data.id24RangeViolations += id24RangeViolations
        }
        // MBF helper: the [HELPER] thing fights for the player.
        if (mbf21) {
            helperThing?.let { deh ->
                val editor = THING_EDITOR[deh]
                val def = editor?.let { registries.things[ThingId(it)] }
                    ?: registries.things.all().firstOrNull { it.dehNumber == deh }
                if (def != null) {
                    registries.things.replace(def.copy(friendly = true, monster = true))
                }
            }
        }

        // Build executable frame definitions (M8). Stored at any Boom+
        // application; executed only when MBF21 features are active.
        var framesBuilt = 0
        var excessArgs = 0
        for ((frame, fields) in frames) {
            fun f(name: String): Int? = fields[name]?.trim()?.toIntOrNull()
            val action = data.codePointers[frame]
                ?.takeIf { !it.startsWith("frame:") }
            val args = IntArray(8) { f("Args${it + 1}") ?: 0 }
            if (action != null) {
                val known = registries.actions[action]
                if (known != null) {
                    excessArgs += (known.argCount until 8).count { args[it] != 0 }
                }
            }
            data.frameDefs[frame] = FrameDef(
                number = frame,
                sprite = f("Sprite number") ?: 0,
                subnumber = f("Sprite subnumber") ?: 0,
                duration = f("Duration") ?: 1,
                next = f("Next frame") ?: 0,
                action = action,
                args = args,
                mbf21Bits = fields["MBF21 Bits"]?.let {
                    parseFlagSet(it, Mbf21FrameBits.BY_NAME)
                } ?: 0,
            )
            framesBuilt++
        }
        val outOfRangeExtra =
            spriteNames.keys.count { it > 144 && it !in DehExtra.SPRITE_RANGE } +
                soundNames.keys.count { it > 499 && it !in DehExtra.SOUND_RANGE } +
                sounds.keys.count { it > 499 && it !in DehExtra.SOUND_RANGE }
        data.appliedPatches++
        return DehApplyReport(
            applied = true,
            thingsChanged = thingsChanged,
            weaponsChanged = weaponsChanged,
            blocksStored = blockCount,
            skippedUnknownThings = skipped,
            dehExtraThingsCreated = dehExtraCreated,
            framesBuilt = framesBuilt,
            excessArgs = excessArgs,
            outOfRangeExtra = outOfRangeExtra,
            id24ThingsChanged = id24ThingsChanged,
            id24RangeViolations = id24RangeViolations,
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
                """(?i)(Thing|Frame|Pointer|Sound|Ammo|Weapon|Cheat|Sprite)\s+(-?\d+|USER_[A-Za-z0-9_]+).*"""
            ).matchEntire(line)
            if (blockMatch != null && !line.contains('=')) {
                section = blockMatch.groupValues[1].lowercase()
                val indexText = blockMatch.groupValues[2]
                sectionIndex = if (indexText.startsWith("USER_", ignoreCase = true)) {
                    // ID24HACKED USER_ mnemonic: allocate a stable
                    // synthetic index in the full signed range.
                    patch.userMnemonics.getOrPut(indexText.uppercase()) {
                        1_000_000 + patch.userMnemonics.size
                    }
                } else indexText.toIntOrNull() ?: -1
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
                    val frameNo = Regex("""(?i)frame\s+(-?\d+)""")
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
