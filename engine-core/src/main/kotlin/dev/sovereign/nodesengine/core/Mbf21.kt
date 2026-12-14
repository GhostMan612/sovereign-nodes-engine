package dev.sovereign.nodesengine.core

/**
 * MBF21 + DEHEXTRA definitions as registry data (M8).
 *
 * Clean-room source log: docs/clean-room/SOURCE-LOG.md. Bit values,
 * field names, codepointer names/argument layouts, and DEHEXTRA
 * ranges follow the MBF21 specification document and the documented
 * DeHackEd/BEX reference (Eternity wiki) + DoomWiki MBF21/DEHEXTRA/
 * codepointer articles (prose and tables only). No MBF, Boom,
 * PrBoom, DSDA, or GZDoom source was consulted; every handler below
 * is an original implementation against [ActionContext], which the
 * simulator implements. Where documentation leaves a default or a
 * scaling unstated, the choice is labeled an approximation.
 *
 * Everything here is inert unless MBF21 features are active
 * (SOVEREIGN_EXTENDED + CompatLevel.MBF21): the simulator gates
 * execution, and DEH application gates the MBF21-only fields.
 */

/** MBF21 thing bits (documented table; FULLVOLSOUND = 0x40000). */
object Mbf21ThingBits {
    const val LOGRAV = 1
    const val SHORTMRANGE = 2
    const val DMGIGNORED = 4
    const val NORADIUSDMG = 8
    const val FORCERADIUSDMG = 16
    const val HIGHERMPROB = 32
    const val RANGEHALF = 64
    const val NOTHRESHOLD = 128
    const val LONGMELEE = 256
    const val BOSS = 512
    const val MAP07BOSS1 = 1024
    const val MAP07BOSS2 = 2048
    const val E1M8BOSS = 4096
    const val E2M8BOSS = 8192
    const val E3M8BOSS = 16384
    const val E4M6BOSS = 32768
    const val E4M8BOSS = 65536
    const val RIP = 131072
    const val FULLVOLSOUND = 262144

    val BY_NAME: Map<String, Int> = mapOf(
        "LOGRAV" to LOGRAV, "SHORTMRANGE" to SHORTMRANGE,
        "DMGIGNORED" to DMGIGNORED, "NORADIUSDMG" to NORADIUSDMG,
        "FORCERADIUSDMG" to FORCERADIUSDMG, "HIGHERMPROB" to HIGHERMPROB,
        "RANGEHALF" to RANGEHALF, "NOTHRESHOLD" to NOTHRESHOLD,
        "LONGMELEE" to LONGMELEE, "BOSS" to BOSS,
        "MAP07BOSS1" to MAP07BOSS1, "MAP07BOSS2" to MAP07BOSS2,
        "E1M8BOSS" to E1M8BOSS, "E2M8BOSS" to E2M8BOSS,
        "E3M8BOSS" to E3M8BOSS, "E4M6BOSS" to E4M6BOSS,
        "E4M8BOSS" to E4M8BOSS, "RIP" to RIP,
        "FULLVOLSOUND" to FULLVOLSOUND, "FULLVOLSOUNDS" to FULLVOLSOUND,
    )
}

/** MBF21 weapon bits (documented table). */
object Mbf21WeaponBits {
    const val NOTHRUST = 1
    const val SILENT = 2
    const val NOAUTOFIRE = 4
    const val FLEEMELEE = 8
    const val AUTOSWITCHFROM = 16
    const val NOAUTOSWITCHTO = 32

    val BY_NAME: Map<String, Int> = mapOf(
        "NOTHRUST" to NOTHRUST, "SILENT" to SILENT,
        "NOAUTOFIRE" to NOAUTOFIRE, "FLEEMELEE" to FLEEMELEE,
        "AUTOSWITCHFROM" to AUTOSWITCHFROM,
        "NOAUTOSWITCHTO" to NOAUTOSWITCHTO,
    )
}

/** MBF21 frame bits. SKILL5FAST: frame runs at double speed on
 *  skill 5 (Nightmare), documented. */
object Mbf21FrameBits {
    const val SKILL5FAST = 1
    val BY_NAME: Map<String, Int> = mapOf("SKILL5FAST" to SKILL5FAST)
}

/** DEHEXTRA extended ranges (documented): states 1089-3999, things
 *  DeHackEd numbers 151-250 (0-based indices 150-249), sprites
 *  145-244, sounds 500-699 (DSFRE000-DSFRE199). Allocation here never
 *  touches the reserved Sovereign editor range (3100+) or the ID24
 *  thing numbers (36864-36917): a DEHEXTRA thing whose ID # collides
 *  with an already-registered definition is skipped, never replaced. */
object DehExtra {
    val STATE_RANGE = 1089..3999
    val THING_RANGE = 151..250
    val SPRITE_RANGE = 145..244
    val SOUND_RANGE = 500..699
    /** Editor numbers reserved for Sovereign content. */
    val SOVEREIGN_RANGE = 3100..3199
    /** Editor numbers reserved for ID24 things (36864-36917). */
    val ID24_RANGE = 36864..36917
    /** Fallback editor allocation for DEHEXTRA things with no ID #:
     *  20000 + (dehNumber - 151), far from every reserved range. */
    fun fallbackEditorNumber(dehNumber: Int): Int = 20000 + (dehNumber - 151)
}

/** Parse a BEX flag-set value: a plain number, or names joined by
 *  `|`, `+`, or `,`. Unknown names contribute 0 (forgiving, labeled). */
fun parseFlagSet(value: String, byName: Map<String, Int>): Int {
    val trimmed = value.trim()
    trimmed.toLongOrNull()?.let { return it.toInt() }
    var bits = 0
    for (part in trimmed.split('|', '+', ',')) {
        val name = part.trim().uppercase()
        if (name.isEmpty()) continue
        bits = bits or (byName[name] ?: name.toLongOrNull()?.toInt() ?: 0)
    }
    return bits
}

/** One executable frame (state) of the DEH frame machine. Sprite and
 *  subnumber are stored for the renderer layer; duration -1 holds,
 *  0 advances immediately (zero-tic chain, guarded in the sim). */
data class FrameDef(
    val number: Int,
    val sprite: Int = 0,
    val subnumber: Int = 0,
    val duration: Int = 1,
    val next: Int = 0,
    /** Codepointer mnemonic, resolved through the action registry. */
    val action: String? = null,
    /** Args1..Args8 (always length 8; unused slots are 0). */
    val args: IntArray = IntArray(8),
    val mbf21Bits: Int = 0,
) {
    override fun equals(other: Any?): Boolean =
        other is FrameDef && number == other.number && sprite == other.sprite &&
            subnumber == other.subnumber && duration == other.duration &&
            next == other.next && action == other.action &&
            args.contentEquals(other.args) && mbf21Bits == other.mbf21Bits
    override fun hashCode(): Int = number * 31 + duration
}

/** Result of a codepointer: continue the chain, or jump to a frame. */
sealed interface ActionResult {
    data object Continue : ActionResult
    data class Jump(val frame: Int) : ActionResult
}

/**
 * The simulator surface codepointers act through. Implemented by the
 * simulator per invocation (actor = calling thing, or null for
 * weapon frames where the player is the actor). All angles/offsets
 * follow the documented MBF21 argument conventions: fixed-point
 * (value / 65536) where the spec says so, plain integers elsewhere.
 */
interface ActionContext {
    val actorHealth: Int
    val actorMaxHealth: Int
    /** -2 = player (weapon frames), >= 0 = thing id. */
    val actorId: Int
    val hasTarget: Boolean
    val hasTracer: Boolean
    /** Distance to target in map units; -1 when no target. */
    val targetDistanceUnits: Int
    val targetVisible: Boolean
    /** Standard thing flags word (documented bit meanings; the sim
     *  synthesizes it from definition + runtime overrides). */
    val standardFlags: Int
    val mbf21Flags: Int

    /** SpawnObject(type, angle, xOfs, yOfs, zOfs, xVel, yVel, zVel):
     *  type is a DeHackEd thing number, the rest fixed-point. */
    fun spawnObject(dehType: Int, angleFixed: Int, xOfs: Int, yOfs: Int, zOfs: Int,
                    xVel: Int, yVel: Int, zVel: Int): Boolean
    /** MonsterProjectile(type, angle, pitch, hOfs, vOfs): type is a
     *  DeHackEd thing number; angle/pitch fixed-point degrees added
     *  to the aim at the target; offsets fixed-point units. */
    fun monsterProjectile(dehType: Int, angleFixed: Int, pitchFixed: Int, hOfs: Int, vOfs: Int)
    /** MonsterBulletAttack(hSpread, vSpread, numBullets, damageBase,
     *  damageDice): spreads fixed-point degrees. */
    fun monsterBullet(hSpreadFixed: Int, vSpreadFixed: Int, numBullets: Int,
                      damageBase: Int, damageDice: Int)
    /** MonsterMeleeAttack(damageBase, damageDice, sound, range):
     *  range fixed-point units (0 = default melee reach). */
    fun monsterMelee(damageBase: Int, damageDice: Int, soundDeh: Int, rangeFixed: Int)
    /** RadiusDamage(damage, radius): splash centered on the actor. */
    fun radiusDamage(damage: Int, radius: Int)
    /** NoiseAlert: wake monsters in sound-connected sectors. */
    fun noiseAlert()
    /** HealChase: resurrect a nearby corpse, else chase (arch-vile). */
    fun healChase()
    /** SeekTracer(threshold, maxTurn): steer a homing projectile. */
    fun seekTracer(thresholdFixed: Int, maxTurnFixed: Int)
    fun findTracer()
    fun clearTracer()
    fun addFlags(standard: Int, mbf21: Int)
    fun removeFlags(standard: Int, mbf21: Int)
    /** LineEffect(lineType, tag): activate a linedef special. */
    fun lineEffect(lineType: Int, tag: Int)

    // ---- Weapon-frame surface (actor is the player) ----
    /** WeaponProjectile(type, angle, pitch, hOfs, vOfs). */
    fun weaponProjectile(dehType: Int, angleFixed: Int, pitchFixed: Int, hOfs: Int, vOfs: Int)
    /** WeaponBulletAttack(hSpread, vSpread, numBullets, damageBase,
     *  damageDice). */
    fun weaponBullet(hSpreadFixed: Int, vSpreadFixed: Int, numBullets: Int,
                     damageBase: Int, damageDice: Int)
    /** WeaponMeleeAttack(damageBase, damageDice, berserkFactor,
     *  sound, range). */
    fun weaponMelee(damageBase: Int, damageDice: Int, berserkFactor: Int,
                    soundDeh: Int, rangeFixed: Int)
    fun weaponSound(soundDeh: Int)
    fun weaponAlert()
    fun consumeAmmo(amount: Int)
    /** True when current weapon ammo is below [amount] (or below the
     *  weapon's ammo-per-shot when amount is 0). */
    fun ammoBelow(amount: Int): Boolean
    /** Playsim RNG byte 0..255 (deterministic; replay-safe). */
    fun randomByte(): Int
}

/** A registered codepointer: mnemonic, documented argument count
 *  (excess non-zero args are a spec error, counted at apply time),
 *  and the handler. Sovereign content registers its own the same way. */
data class ActionDefinition(
    val name: String,
    val argCount: Int,
    val handler: (ActionContext, IntArray) -> ActionResult,
)

/**
 * The documented MBF21 codepointer set as registry data. Argument
 * layouts follow the MBF21 specification document / DoomWiki
 * codepointer articles; defaults are the documented ones where
 * stated, labeled approximations elsewhere.
 */
object Mbf21Actions {
    fun registerInto(actions: Registry<ActionDefinition, String>) {
        fun reg(name: String, argCount: Int,
                handler: (ActionContext, IntArray) -> ActionResult) {
            if (actions[name] == null) actions.register(ActionDefinition(name, argCount, handler))
        }
        fun cont(block: (ActionContext, IntArray) -> Unit):
            (ActionContext, IntArray) -> ActionResult =
            { ctx, args -> block(ctx, args); ActionResult.Continue }

        // ---- Actor actions ----
        reg("SpawnObject", 8, cont { ctx, a ->
            ctx.spawnObject(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7])
        })
        reg("MonsterProjectile", 5, cont { ctx, a ->
            ctx.monsterProjectile(a[0], a[1], a[2], a[3], a[4])
        })
        reg("MonsterBulletAttack", 5, cont { ctx, a ->
            ctx.monsterBullet(a[0], a[1], a[2], a[3], a[4])
        })
        reg("MonsterMeleeAttack", 4, cont { ctx, a ->
            ctx.monsterMelee(a[0], a[1], a[2], a[3])
        })
        reg("RadiusDamage", 2, cont { ctx, a ->
            // Documented defaults: damage 128, radius 128.
            ctx.radiusDamage(if (a[0] == 0) 128 else a[0], if (a[1] == 0) 128 else a[1])
        })
        reg("NoiseAlert", 0, cont { ctx, _ -> ctx.noiseAlert() })
        reg("HealChase", 0, cont { ctx, _ -> ctx.healChase() })
        reg("SeekTracer", 2, cont { ctx, a -> ctx.seekTracer(a[0], a[1]) })
        reg("FindTracer", 0, cont { ctx, _ -> ctx.findTracer() })
        reg("ClearTracer", 0, cont { ctx, _ -> ctx.clearTracer() })
        reg("AddFlags", 2, cont { ctx, a -> ctx.addFlags(a[0], a[1]) })
        reg("RemoveFlags", 2, cont { ctx, a -> ctx.removeFlags(a[0], a[1]) })
        reg("LineEffect", 2, cont { ctx, a -> ctx.lineEffect(a[0], a[1]) })

        // ---- Conditional jumps (frame is always Args1) ----
        reg("JumpIfHealthBelow", 2) { ctx, a ->
            if (ctx.actorHealth < a[1]) ActionResult.Jump(a[0]) else ActionResult.Continue
        }
        reg("JumpIfTargetInSight", 1) { ctx, a ->
            if (ctx.hasTarget && ctx.targetVisible) ActionResult.Jump(a[0])
            else ActionResult.Continue
        }
        reg("JumpIfTargetCloser", 2) { ctx, a ->
            // Distance argument is fixed-point units.
            val dist = ctx.targetDistanceUnits
            if (dist >= 0 && dist * 65536 < a[1]) ActionResult.Jump(a[0])
            else ActionResult.Continue
        }
        reg("JumpIfTracerCloser", 2) { ctx, a ->
            if (ctx.hasTracer) ActionResult.Jump(a[0]) else ActionResult.Continue
        }
        reg("JumpIfFlagsSet", 3) { ctx, a ->
            val stdOk = a[1] == 0 || ctx.standardFlags and a[1] == a[1]
            val mbfOk = a[2] == 0 || ctx.mbf21Flags and a[2] == a[2]
            if (stdOk && mbfOk && (a[1] != 0 || a[2] != 0)) ActionResult.Jump(a[0])
            else ActionResult.Continue
        }
        reg("JumpIfNoAmmo", 1) { ctx, a ->
            if (ctx.ammoBelow(0)) ActionResult.Jump(a[0]) else ActionResult.Continue
        }

        // ---- Weapon actions ----
        reg("WeaponProjectile", 5, cont { ctx, a ->
            ctx.weaponProjectile(a[0], a[1], a[2], a[3], a[4])
        })
        reg("WeaponBulletAttack", 5, cont { ctx, a ->
            ctx.weaponBullet(a[0], a[1], a[2], a[3], a[4])
        })
        reg("WeaponMeleeAttack", 5, cont { ctx, a ->
            ctx.weaponMelee(a[0], a[1], a[2], a[3], a[4])
        })
        reg("WeaponSound", 1, cont { ctx, a -> ctx.weaponSound(a[0]) })
        reg("WeaponAlert", 0, cont { ctx, _ -> ctx.weaponAlert() })
        reg("ConsumeAmmo", 1, cont { ctx, a -> ctx.consumeAmmo(a[0]) })
        reg("CheckAmmo", 2) { ctx, a ->
            if (ctx.ammoBelow(a[1])) ActionResult.Jump(a[0]) else ActionResult.Continue
        }
        reg("RefireTo", 1) { ctx, a ->
            // Jump is taken by the weapon runner only while fire is
            // held; the context cannot see the button, so the runner
            // special-cases this mnemonic (documented behavior).
            ActionResult.Jump(a[0])
        }
        reg("GunFlashTo", 2) { _, a -> ActionResult.Jump(a[0]) }
        reg("WeaponJump", 2) { ctx, a ->
            // Args2 = chance out of 256 (0 = always, documented shape).
            if (a[1] == 0 || ctx.randomByte() < a[1]) ActionResult.Jump(a[0])
            else ActionResult.Continue
        }
    }
}
