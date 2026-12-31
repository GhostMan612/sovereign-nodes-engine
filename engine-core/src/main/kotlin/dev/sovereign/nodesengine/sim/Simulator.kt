package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.BoomGeneralized
import dev.sovereign.nodesengine.core.BoomSectorSpecial
import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.Id24Things
import dev.sovereign.nodesengine.core.boomFeaturesActive
import dev.sovereign.nodesengine.core.AttackKind
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.DirectorDecision
import dev.sovereign.nodesengine.core.DirectorMath
import dev.sovereign.nodesengine.core.DirectorFairness
import dev.sovereign.nodesengine.core.DirectorTrigger
import dev.sovereign.nodesengine.core.DormantZoneDirector
import dev.sovereign.nodesengine.core.ZoneDirectorConfig
import dev.sovereign.nodesengine.core.ZoneDirectorOverlay
import dev.sovereign.nodesengine.core.ZoneEvent
import dev.sovereign.nodesengine.core.ZoneInput
import dev.sovereign.nodesengine.core.ZoneLedger
import dev.sovereign.nodesengine.core.ZoneState
import dev.sovereign.nodesengine.core.autoZoneOverlay
import dev.sovereign.nodesengine.core.fingerprint
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.ActionContext
import dev.sovereign.nodesengine.core.ActionResult
import dev.sovereign.nodesengine.core.FrameDef
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.KeyKind
import dev.sovereign.nodesengine.core.Mbf21FrameBits
import dev.sovereign.nodesengine.core.Mbf21ThingBits
import dev.sovereign.nodesengine.core.Mbf21WeaponBits
import dev.sovereign.nodesengine.core.mbf21FeaturesActive
import dev.sovereign.nodesengine.core.UmapInfoMap
import dev.sovereign.nodesengine.core.id24FeaturesActive
import dev.sovereign.nodesengine.core.PickupKind
import dev.sovereign.nodesengine.core.GenealogyDirector
import dev.sovereign.nodesengine.core.GenealogyGap
import dev.sovereign.nodesengine.core.GenealogyState
import dev.sovereign.nodesengine.core.PrototypeDirector
import dev.sovereign.nodesengine.core.SovereignBehavior
import dev.sovereign.nodesengine.core.SpawnAnchor
import dev.sovereign.nodesengine.core.ThingDefinition
import dev.sovereign.nodesengine.core.WeaponDefinition
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.MoveTarget
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.math.Angles
import dev.sovereign.nodesengine.math.Fixed
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Thing
import java.security.MessageDigest

/**
 * Deterministic playsim (M2 walkable + M3 combat): 35 tics/sec,
 * fixed-point player physics, BLOCKMAP collision, registry-driven line
 * specials, sector animation, thing simulation/AI, weapons, pickups,
 * projectiles/hitscan, and the profile-gated director prototype.
 * Combat stats are documented values in registry data; AI cadence,
 * damage dice bands, and reaction timing are labeled approximations.
 *
 * Clean-room: behavior constants are documented gameplay values where
 * documentation gives them (player radius 16 / height 56 / view 41 /
 * step 24, walk-run ticcmd ranges, door wait, linedef/sector special
 * meanings — DoomWiki + Unofficial Doom Specs prose/tables). D5
 * (Glenn, strict demo-sync before v1.0): friction/thrust/order, RNG
 * table generation, and turn conversion fixed to documented exact
 * values; every remaining approximation is tabled in
 * docs/phase01/D5-CONSTANT-AUDIT.md with source + confidence.
 * No Doom source was consulted. Source log: docs/clean-room/SOURCE-LOG.md.
 *
 * No floats in playsim state. Head bob is cosmetic and excluded from
 * the state hash.
 */
class Simulator(
    val map: MapData,
    private val registries: EngineRegistries,
    val seed: Int = 1,
    val skill: Int = 4,
    val profile: EngineProfile = EngineProfile.VANILLA_STRICT,
    val settings: CampaignSettings = CampaignSettings(),
    val chapterIndex: Int = 0,
    /** M7 compat plumbing: Boom features need profile+compat gates. */
    val compatLevel: CompatLevel = CompatLevel.BOOM,
    /** MBF beta Lost Soul emulation (M8-6): Pain Elemental souls
     *  charge immediately. Default off; profile+compat gated. */
    val betaLostSoul: Boolean = false,
    /** UMAPINFO entry for this map (M9): boss actions, sky, music.
     *  Consumed only when ID24 features are active. */
    val umapInfo: UmapInfoMap? = null,
    /** Level-default music lump (music-change reset target, M9). */
    val defaultMusicLump: String? = null,
    /** Host lump-existence check for music-change specials: a
     *  missing lump means no change (reset classes revert). */
    val musicLumpExists: (String) -> Boolean = { true },
    /** M11: genealogy state wired into director triggers. Null (the
     *  default) = campaign director only, bit-identical to M10.
     *  Synthetic/operator-supplied only; sealed counted, never named. */
    val genealogyState: GenealogyState? = null,
    /** D5 round 5 isolation ladder (harness-only): FULL is normal
     *  gameplay and the only mode any host uses. Other rungs exist
     *  solely so DemoCorpus can bisect desync by subsystem; they
     *  deliberately diverge from vanilla and are never saved. */
    val isolation: DemoIsolation = DemoIsolation.FULL,
    /** Round2 DirectorZones wiring: authored dormant-zone/named-elite
     *  overlay. Null (default) auto-derives brutal-but-fair zones from
     *  map facts when the director is active; an overlay with no zones
     *  and no elites is the explicit legacy-prototype opt-out. Inert
     *  in VANILLA_STRICT / Classic / Power Fantasy regardless. */
    val zoneDirectorOverlay: ZoneDirectorOverlay? = null,
    /** Finale/branch named-elite name for the auto overlay
     *  (CampaignPosition.namedElite()); null = no invented elite. */
    val directorNamedEliteName: String? = null,
    val directorNgPlusTier: Int = 0,
    /** Round7 lane07 carry consumption: previous map's MAP_EXIT
     *  carry (25% unspent, capped) handed in by shell/seam as a
     *  recorded input. Consumed exactly once at zone-director arm
     *  as budget on top of the priced/authored points. Inert (zero,
     *  unrecorded, unhashed) unless [directorActive]: strict and
     *  Classic/Power Fantasy saves and hashes never see it (Q5). */
    val directorCarryIn: Int = 0,
    /** R35 sector-special-11 seam triggers: merged-lump sector
     *  indices whose authored damaging-exit sector (special 11)
     *  is a seam trigger owned by the seam host, not a level
     *  exit. Damage and the health floor still apply exactly as
     *  authored; only the level-complete firing is suppressed,
     *  and the host fires the seam crossing/airlock when the
     *  player's health drops below 11 in the sector. Empty (the
     *  default) = authored behaviour everywhere: special 11
     *  ends the level. Host-supplied config, never saved state;
     *  a host running a stitched lump must pass the bake's
     *  recorded trigger sectors or the authored exit fires
     *  inside the lump (health gating still applies either way,
     *  so this is never an exit-gating bypass). */
    val sectorExitSuppressed: Set<Int> = emptySet(),
    /** The maps inside a joined lump, for the boss levels: which
     *  map each run of rooms came from and what its numbers were
     *  raised by. Empty (the default) = one map, its own name and
     *  numbers. Host-supplied config, never saved state. */
    val bossRegions: List<BossRegion> = emptyList(),
    /** Generic boss-death advance gate (Op15 host prep): the
     *  lump has no live normal-exit line, so the last thing of
     *  [BossDeathGate.thingType] spawning in the gate's origin
     *  sectors dying -- completing the level -- IS the exit. Host-
     *  supplied from the merged-lump definition's marker, so it
     *  works whether or not the facts lump registered (a bare
     *  lump still completes; only the campaign rebase needs the
     *  registration). Null (the default) = no host gate; the
     *  singleton MAP30 rule in checkBossTriggers still applies.
     *  Host-supplied config, never saved state. */
    val bossDeathGate: BossDeathGate? = null,
) {
    /** One original map inside a joined lump (see [bossRegions]). */
    data class BossRegion(val map: String, val sectors: IntRange, val tagBase: Int)

    /** Boss-death advance gate: [thingType]'s last death inside
     *  [originMap]'s [sectors] ends the level (normal exit,
     *  never secret). [sectors] null = the whole lump is the
     *  origin (singleton shape); a merged lump passes the
     *  origin's merged sector range so a same-type thing
     *  spawning in another origin or in connective geometry
     *  can never fire it. */
    data class BossDeathGate(
        val originMap: String,
        val thingType: Int = 88,
        val sectors: IntRange? = null,
    )

    /** Boom active only in SOVEREIGN_EXTENDED at BOOM compat or above;
     *  VANILLA_STRICT is inert regardless of map content. */
    val boomActive: Boolean get() = boomFeaturesActive(profile, compatLevel)

    /** MBF21 active only in SOVEREIGN_EXTENDED at MBF21 compat (M8).
     *  Frame machine, MBF21 bits/groups, friendly monsters, and
     *  DEHEXTRA execution all gate on this; Boom-compat and strict
     *  behavior are bit-identical to M7. */
    val mbf21Active: Boolean get() = mbf21FeaturesActive(profile, compatLevel)

    /** ID24 active only in SOVEREIGN_EXTENDED at ID24 compat (M9).
     *  UMAPINFO/GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP consumption, ID24
     *  specials/things, and Legacy behavior polish gate on this;
     *  MBF21-compat behavior is bit-identical to M8. */
    val id24Active: Boolean get() = id24FeaturesActive(profile, compatLevel)

    /** Sovereign content active only in SOVEREIGN_EXTENDED (M10);
     *  VANILLA_STRICT is inert regardless of map content. */
    val sovereignActive: Boolean
        get() = profile == EngineProfile.SOVEREIGN_EXTENDED

    /** Resolve a linedef special: registry first, then generalized
     *  decode; Boom defs are inert unless [boomActive]. */
    /** DEHACKED [PARS] seconds for a map, when a patch applied. */
    fun dehackedParSeconds(mapName: String): Int? =
        registries.dehacked.pars[mapName.uppercase()]

    fun resolveSpecial(number: Int): LinedefSpecial? {
        val def = registries.linedefSpecials[number]
            ?: (if (boomActive) BoomGeneralized.decode(number) else null)
            ?: return null
        if (def.boom?.boom == true && !boomActive) return null
        if (def.boom?.mbf21 == true && !mbf21Active) return null
        if (def.id24 && !id24Active) return null
        return def
    }

    companion object {
        /** Flags of the monsters whose last death does something on
         *  a boss level. */
        private const val BOSS_LEVEL_BITS =
            Mbf21ThingBits.MAP07BOSS1 or Mbf21ThingBits.MAP07BOSS2 or
                Mbf21ThingBits.E1M8BOSS or Mbf21ThingBits.E2M8BOSS or
                Mbf21ThingBits.E3M8BOSS or Mbf21ThingBits.E4M6BOSS or
                Mbf21ThingBits.E4M8BOSS
        /** E4M6's bars: a fast door that opens and stays open. */
        private val BOSS_DOOR = LinedefSpecial(
            0, "boss door", kind = SpecialKind.DOOR, repeatable = false,
            speedRaw = 4 shl 16, waitTics = -1)

        /** Final corpse frame per editor number: last letter of
         *  the documented dying sequence (DoomWiki data tables).
         *  Lost soul / pain elemental leave no corpse normally;
         *  their last dying letter is the explosion's end. */
        private val CORPSE_FRAME = mapOf(
            3004 to 'L', 9 to 'L', 65 to 'N', 3001 to 'M',
            3002 to 'N', 58 to 'N', 3006 to 'K', 3005 to 'L',
            3003 to 'O', 69 to 'O', 64 to 'Z', 66 to 'Q',
            67 to 'T', 68 to 'P', 71 to 'M', 84 to 'M',
            16 to 'P', 7 to 'S', 72 to 'M',
        )

        // 8-way monster movement directions (D5 round 3):
        // 0=E 1=NE 2=N 3=NW 4=W 5=SW 6=S 7=SE.
        private val DIR_X = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
        private val DIR_Y = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        /** (signX+1, signY+1) -> direction index; -1 = no direction. */
        private val DIR_INDEX = arrayOf(
            intArrayOf(5, 4, 3),
            intArrayOf(6, -1, 2),
            intArrayOf(7, 0, 1),
        )
        /**
         * Carry-in recorded in a snapshot zone state (lane07):
         * dzs0 pre-arm record, or dzs1 line 18. Legacy states and
         * anything unparseable read 0 -- callers gate on profile/
         * mode, and restore itself validates strictly.
         */
        fun recordedDirectorCarryIn(zoneDirectorState: String): Int {
            val lines = zoneDirectorState.split("\n")
            val raw = when {
                lines.size == 2 && lines[0] == "dzs0" ->
                    lines[1].toIntOrNull() ?: return 0
                lines.size == 19 && lines[0] == "dzs1" ->
                    lines[18].toIntOrNull() ?: return 0
                else -> return 0
            }
            return DirectorFairness.carryInPoints(raw)
        }

        const val TICS_PER_SECOND = 35
        /** Sector special 11: damaging exit sector (R35). */
        const val SECTOR_SPECIAL_EXIT = 11
        const val PLAYER_RADIUS = 16
        const val PLAYER_HEIGHT = 56
        const val VIEW_HEIGHT = 41
        const val STEP_HEIGHT = 24
        const val USE_RANGE = 64
        /** Repeatable switch texture revert delay (lane06):
         *  documented ~1 second; 35 tics = 1s at 35 tics/s. */
        const val SWITCH_REVERT_TICS = 35
        // D5 constant audit (docs/phase01/D5-CONSTANT-AUDIT.md):
        // friction 0xE800 documented exact (DoomWiki "Friction");
        // thrust 2048 raw per ticcmd unit (1/32 u/tic) and
        // move-then-friction order from secondary behavioral
        // documentation; together they give the documented
        // ~16.7 run / ~8.3 walk terminal speeds exactly.
        private const val FRICTION_RAW = 59392 // 0xE800 = 0.90625
        private const val THRUST_PER_UNIT_RAW = 2048 // 1/32 unit/tic per unit
        private const val STOP_SPEED_RAW = 4096 // 1/16 unit/tic
        private const val GRAVITY_RAW = 1 shl 16 // 1 unit/tic^2, documented approx
        private const val MAX_MOM_RAW = 30 shl 16
        /** Walk lines, besides the teleporters, that monsters set
         *  off too: a door that opens and shuts, and two lifts. */
        private val MONSTER_WALK_LINES = setOf(4, 10, 88)
    }

    sealed interface Event {
        data class SpecialActivated(val line: Int, val special: Int) : Event
        data class LockedDoor(val key: KeyColor) : Event
        data object Teleported : Event
        data class LevelComplete(val secret: Boolean) : Event
        data class MonsterWoke(val thingId: Int, val type: Int) : Event
        data class MonsterKilled(val thingId: Int, val type: Int) : Event
        data class PickupTaken(val type: Int, val name: String) : Event
        data class WeaponFired(val weapon: String) : Event
        data object PlayerDied : Event
        data object PlayerRespawned : Event
        data class DirectorWave(val trigger: DirectorTrigger, val spawned: Int) : Event
        /** Fairness telegraph: a director spawn lands at [spawnTic]
         *  at ([x],[y]); hosts render fog/sound/name warning. */
        data class DirectorTelegraph(
            val zoneId: String, val eliteName: String?,
            val x: Int, val y: Int, val spawnTic: Int,
        ) : Event
        data class NamedEliteSpawned(val eliteId: String, val name: String) : Event
        data class NamedEliteSlain(val eliteId: String, val name: String) : Event
        data class SecretFound(val sector: Int) : Event
        // M6 cosmetic sound events (never read by playsim; not in
        // state hash): door/platform movement, pain, active sounds.
        data class DoorMoving(val sector: Int, val opening: Boolean, val blaze: Boolean) : Event
        data class PlatformMoving(val sector: Int) : Event
        data class MonsterPain(val thingId: Int, val type: Int) : Event
        data class MonsterActive(val thingId: Int, val type: Int) : Event
        data object PlayerPain : Event
        // M9 ID24 cosmetic events (host audio; music state itself is
        // playsim-visible and hashed in the ID24 section).
        data class MusicChange(
            val lump: String?, val loop: Boolean, val resetToDefault: Boolean,
        ) : Event
        data class AmbientSound(val lump: String, val emitterId: Int) : Event
        // M10 Sovereign events (playsim-visible, hashed via section).
        data class SovereignEmerged(val thingId: Int, val type: Int) : Event
        data class SovereignWail(val thingId: Int) : Event
        data class SovereignSplit(val thingId: Int, val spawned: Int) : Event
    }

    enum class ThingPhase { IDLE, CHASE, PAIN, DEAD, REMOVED, PROJECTILE }

    class SectorState(
        var floorRaw: Int, var ceilRaw: Int,
        var floorFlat: String, var ceilFlat: String,
        var light: Int, val baseLight: Int,
        var special: Int, val tag: Int,
    ) {
        // ---- M7 Boom static state (defaults = inert) ----
        var frictionRaw: Int = -1 // -1 = default friction
        var windXRaw: Int = 0; var windYRaw: Int = 0
        var currentXRaw: Int = 0; var currentYRaw: Int = 0
        var fakeFloorRaw: Int? = null; var fakeCeilRaw: Int? = null
        var fakeFloorFlat: String? = null; var fakeCeilFlat: String? = null
        var floorLight: Int = -1; var ceilLight: Int = -1
        var skyTexture: String? = null; var skyFlipped: Boolean = false
        var scrollFloorXRaw: Int = 0; var scrollFloorYRaw: Int = 0
        var scrollCeilXRaw: Int = 0; var scrollCeilYRaw: Int = 0
        // ---- M9 ID24 static state (defaults = inert) ----
        var floorOffsetXRaw: Int = 0; var floorOffsetYRaw: Int = 0
        var ceilOffsetXRaw: Int = 0; var ceilOffsetYRaw: Int = 0
        var floorRotationDeg: Int = 0; var ceilRotationDeg: Int = 0
        var colormapName: String? = null
    }

    /** ID24 both-sidedef wall scroller (2082-2086, M9). */
    class WallScroller(
        val lineIndex: Int, val mode: Int, val tag: Int,
        var offsetRaw: Int = 0, var velocityRaw: Int = 0,
        var lastSectorScrollRaw: Int = 0, var lastSectorFloorRaw: Int = 0,
    )
    /** ID24 ambient sound emitter thing (36910-36913, M9). */
    class AmbientEmitter(val id: Int, val lump: String, val xRaw: Int, val yRaw: Int)

    /** Boom static scroller/conveyor (M7). Vector = control linedef
     *  vector / 32 per tic (documented proportionality, labeled). */
    class Scroller(
        val sector: Int, val dxRaw: Int, val dyRaw: Int,
        val scrollFloor: Boolean, val scrollCeiling: Boolean,
        val carry: Boolean, val wallLine: Int, val accel: Boolean,
    )
    class PointPusher(
        val sector: Int, val xRaw: Int, val yRaw: Int,
        val strengthRaw: Int, val pull: Boolean,
    )
    /** Voodoo doll: extra player-start thing (Boom scripting basics). */
    class VoodooDoll(var xRaw: Int, var yRaw: Int)

    class SideState(
        var xOffset: Int, var yOffset: Int,
        var upper: String, var lower: String, var middle: String,
        val sector: Int,
    )

    class ThingState(
        val id: Int,
        var xRaw: Int, var yRaw: Int, var angleDegrees: Int,
        val type: Int, val flags: Int, val radius: Int, var solid: Boolean,
        val definition: ThingDefinition? = null,
    ) {
        var zRaw: Int = 0
        var momXRaw: Int = 0; var momYRaw: Int = 0; var momZRaw: Int = 0
        var health: Int = definition?.hitPoints ?: 1
        var phase: ThingPhase = ThingPhase.IDLE
        /** -2 = player, -1 = none, >=0 = thing id. */
        var targetId: Int = -1
        var lastKnownXRaw: Int = 0; var lastKnownYRaw: Int = 0
        var reactionTics: Int = 0
        var attackCooldown: Int = 0
        var painTics: Int = 0
        /** D5: chase step counter (documented 0..15, decremented
         *  per chase step; attack decision at zero) + step cadence. */
        var stepCounter: Int = 0
        var stepTics: Int = 0
        /** D5 attack windup: tics until queued attack executes. */
        var pendingAttackTics: Int = 0
        var pendingAttackKind: Int = 0 // 1 melee 2 hitscan 3 missile
        // ---- D5 round 3 state (defaults = inert) ----
        /** Pain retaliation: next missile check auto-passes,
         *  skipping reaction + distance randomization (documented). */
        var justHit: Boolean = false
        /** Must take a chase step before attacking again (documented;
         *  Nightmare/fast exempt). */
        var justAttacked: Boolean = false
        /** Persistent 8-way movement direction 0..7; -1 = none yet. */
        var moveDir: Int = -1
        /** D5 round 8 direction persistence: remaining chase steps
         *  to hold a randomly picked detour direction before
         *  reverting toward the target (documented "for a short
         *  while"; duration + draw labeled approximation). */
        var moveCount: Int = 0
        /** D5 round 10 flying ceiling: highest altitude (z) this
         *  flyer has attained; it cannot rise above it except by
         *  climbing against an obstacle (documented flying
         *  movement). Int.MIN_VALUE = uninitialized (set to spawn
         *  z on first use / at spawn). */
        var maxAltitudeRaw: Int = Int.MIN_VALUE
        /** D5 round 11 lost-soul skull-fly charge: while true the
         *  soul moves like a missile — no friction, no pain state,
         *  no chase/attack decisions — until it collides with a
         *  wall or another actor/object, which ends the charge,
         *  zeroes momentum and returns it to its spawn (idle)
         *  state (DoomWiki lost-soul charge prose). */
        var charging: Boolean = false
        /** Idle look-state countdown; sight checked on expiry
         *  (documented idle frames ~10 tics, spawn-reduced). */
        var lookTics: Int = 0
        // ---- D5 round 4 state (defaults = inert) ----
        /** Ambush monster heard the player: full spatial alertness,
         *  wakes on line of sight regardless of facing (documented). */
        var alerted: Boolean = false
        /** Staggered volley remaining shots (mancubus/cyberdemon
         *  documented multi-volley attacks; interval labeled approx). */
        var volleyLeft: Int = 0
        var volleyTics: Int = 0
        var volleyIndex: Int = 0
        var stateTics: Int = 0
        var eliteGraft: String? = null
        /** Second graft (NG+2 named elites); null otherwise. */
        var eliteGraft2: String? = null
        var eliteSummons: Int = 0 // Summoner graft lifetime cap (lane B6)
        fun hasGraft(graft: String): Boolean =
            eliteGraft == graft || eliteGraft2 == graft
        var splitDone: Boolean = false
        // Projectile payload (phase == PROJECTILE).
        /** Max projectile damage; rolled at impact (D5 round 3:
         *  documented dice timing, was rolled at spawn). */
        var projDamageMax: Int = 0
        var projSplashRadius: Int = 0
        var projSplashDamage: Int = 0
        var projOwnerId: Int = -1
        var projHoming: Boolean = false
        var projBfgTracers: Int = 0
        var projLifeTics: Int = 0
        // ---- M8 MBF21 runtime state (defaults = inert) ----
        /** Friendly monster (definition, map flag 0x80, or helper). */
        var friendly: Boolean = false
        /** Current frame-machine frame; -1 = table AI. */
        var frame: Int = -1
        var frameTics: Int = 0
        /** Homing tracer target id (-1 none, -2 player). */
        var tracerId: Int = -1
        /** Runtime standard-flags override bits (Add/RemoveFlags). */
        var extraStdFlags: Int = 0
        var removedStdFlags: Int = 0
        /** Runtime MBF21 bits; -1 = use definition bits. */
        var mbf21FlagsOverride: Int = -1
        /** Targeting threshold tics remaining (NOTHRESHOLD bypass). */
        var thresholdTics: Int = 0
        /** Projectile rips through targets (RIP bit). */
        var projRip: Boolean = false
        val projHitIds = mutableSetOf<Int>()
        /** Owner definition snapshot for group/bit checks. */
        var projOwnerDef: ThingDefinition? = null
        // ---- M9 ID24 runtime state (defaults = inert) ----
        /** Burn damage-over-time remaining (flamethrower/Vassago). */
        // ---- M10 Sovereign runtime state (defaults = inert) ----
        /** Behavior state: Graver 0 burrowed/1 emerged; Breacher
         *  timeline 0/1; Chainbreaker charge tics remaining. */
        var sovereignState: Int = 0
        var sovereignTics: Int = 0
        var burnTics: Int = 0
        var burnSourceId: Int = -1
        var projBurnTics: Int = 0
        /** Spawn point for respawn behavior (nightmare / ID24HACKED). */
        var spawnXRaw: Int = 0; var spawnYRaw: Int = 0; var spawnZRaw: Int = 0
        var deadTics: Int = 0
        val alive: Boolean get() = phase != ThingPhase.DEAD && phase != ThingPhase.REMOVED
        val isMonster: Boolean get() = definition?.monster == true
        val frameDriven: Boolean get() = frame >= 0
    }

    /** Effective MBF21 bits for a thing (runtime override wins). */
    fun mbf21BitsOf(thing: ThingState): Int =
        if (thing.mbf21FlagsOverride >= 0) thing.mbf21FlagsOverride
        else thing.definition?.mbf21Bits ?: 0

    private class Mover(
        val sector: Int, val ceiling: Boolean,
        var targetRaw: Int, val speedRaw: Int,
        var waitTics: Int, var returnRaw: Int?,
        val repeat: Boolean = false,
        var waiting: Int = 0,
        val isDoor: Boolean = false,
        val crush: Boolean = false,
        val silent: Boolean = false,
        /** Specials 16/76 close-wait-open door (stay-open on
         *  player block is this family's own choice only). */
        val closeWaitOpen: Boolean = false,
        /** Elevator pairing: other mover moves by same delta. */
        var pairedSector: Int = -1,
    )

    val sectors: List<SectorState> = map.sectors.map {
        SectorState(
            it.floorHeight shl 16, it.ceilingHeight shl 16,
            it.floorFlat, it.ceilingFlat, it.lightLevel, it.lightLevel,
            it.special, it.tag,
        )
    }
    val sides: List<SideState> = map.sidedefs.map {
        SideState(it.xOffset, it.yOffset, it.upperTexture, it.lowerTexture, it.middleTexture, it.sector)
    }
    private val lineSpecials = IntArray(map.linedefs.size) { map.linedefs[it].special }

    val things: MutableList<ThingState> = mutableListOf()
    private var nextThingId: Int = 0
    /** Original monster spawn anchors for the director (M3-7). */
    private val directorAnchors = mutableListOf<SpawnAnchor>()
    private var placedMonsterCosts: List<Int> = emptyList()

    private val pendingPushers = mutableListOf<Thing>()
    val scrollers = mutableListOf<Scroller>()
    val pointPushers = mutableListOf<PointPusher>()
    val voodooDolls = mutableListOf<VoodooDoll>()
    val translucentLines = mutableSetOf<Int>()
    /** sector -> MUSINFO changer number (14100-based things). */
    val musicChangersBySector = LinkedHashMap<Int, Int>()
    private val stairsDirection = mutableMapOf<Int, Int>()
    /** True when the map actually uses Boom features; gates the Boom
     *  section of the state hash so vanilla hashes never move. */
    var boomStatePresent: Boolean = false
        private set
    /** True when MBF21 features are actually in play on this map;
     *  gates the MBF21 section of the state hash (M8). */
    var mbf21StatePresent: Boolean = false
        private set
    /** True when ID24 features are actually in play on this map;
     *  gates the ID24 section of the state hash (M9). */
    var id24StatePresent: Boolean = false
        private set
    val wallScrollers = mutableListOf<WallScroller>()
    val ambientEmitters = mutableListOf<AmbientEmitter>()
    /** Current music from ID24 music-change specials (M9). */
    /** True when Sovereign content is in play; gates hash section. */
    var sovereignStatePresent: Boolean = false
        private set
    var currentMusicLump: String? = null
        private set
    var currentMusicLoop: Boolean = true
        private set
    /** Reset-exit specials (2069-2074): next map pistol-starts. */
    var resetInventoryOnExit: Boolean = false
        private set
    private val bossActionsFired = mutableSetOf<Int>()

    val rngPlaysim = DeterministicRng(seed)
    val rngCosmetic = DeterministicRng(seed xor 0x5DEECE66)

    init {
        var playerStartsSeen = 0
        for (thing in map.things) {
            if (thing.type == 1) {
                playerStartsSeen++
                if (boomActive && playerStartsSeen > 1) {
                    voodooDolls += VoodooDoll(thing.x shl 16, thing.y shl 16)
                    boomStatePresent = true
                }
                continue
            }
            if (thing.type in setOf(2, 3, 4, 11)) continue
            if (boomActive && thing.type in 14100..14164) {
                val sector = sectorIndexAt(thing.x shl 16, thing.y shl 16)
                if (sector >= 0) musicChangersBySector[sector] = thing.type - 14100
                boomStatePresent = true
                continue
            }
            if (boomActive && thing.type in setOf(5001, 5002)) {
                // Point pusher/puller; strength from matching 226 line
                // tag, applied in applyBoomStatics via pending list.
                pendingPushers += thing
                boomStatePresent = true
                continue
            }
            val thingType = if (id24Active) Id24Things.canonical(thing.type) else thing.type
            if (id24Active && thingType in 36864..36917) id24StatePresent = true
            if (sovereignActive && thing.type in 3101..3109) sovereignStatePresent = true
            if (thing.flags and 0x10 != 0) continue // not in single player
            val skillBit = when (skill) { 1, 2 -> 0x01; 3 -> 0x02; else -> 0x04 }
            // Authored-intent deviation (Glenn, 28 Dec 2026): a thing
            // with no skill bits (flags and 0x07 == 0) is placed on
            // every skill, not filtered out strict-style. Census:
            // DOOM.WAD 75 such things/19 maps (E3M8 rockets, E4M3
            // plasma, E4M8 cacodemon), Freedoom zero, so D5 corpus
            // is unaffected; commercial DEMO2/DEMO3 differ from
            // strict behavior by this decision. Pinned by
            // SimulatorTest skill-flag tests; do not "fix" to strict
            // without a new Glenn decision. See R72 STATUS.
            if (!(thing.flags and skillBit != 0 || thing.flags and 0x07 == 0)) continue
            val def = registries.things[ThingId(thingType)]
            val radius = def?.radius ?: solidRadius(thingType)
            val state = ThingState(
                nextThingId++, thing.x shl 16, thing.y shl 16, thing.angle,
                thingType, thing.flags, radius,
                solid = def?.solid == true || def?.monster == true || (def == null && radius > 0),
                definition = def,
            )
            val sector = sectorIndexAt(state.xRaw, state.yRaw)
            state.zRaw = if (sector >= 0) sectors[sector].floorRaw else 0
            if (def?.flying == true) state.zRaw += 24 shl 16
            state.maxAltitudeRaw = state.zRaw
            state.spawnXRaw = state.xRaw; state.spawnYRaw = state.yRaw
            state.spawnZRaw = state.zRaw
            if (id24Active && def != null && def.ambientSound.isNotEmpty()) {
                // Ambient sound things are emitters, not solid things.
                ambientEmitters += AmbientEmitter(
                    state.id, def.ambientSound, state.xRaw, state.yRaw)
                continue
            }
            if (mbf21Active && def != null) {
                // Friendly: definition, or map thing flag 0x80 (MBF).
                state.friendly = def.friendly || thing.flags and 0x80 != 0
                if (def.initialFrame >= 0 &&
                    registries.dehacked.frameDefs.containsKey(def.initialFrame)
                ) {
                    state.frame = def.initialFrame
                    state.frameTics = frameDuration(def.initialFrame)
                }
                if (state.friendly || state.frameDriven || def.mbf21Bits != 0 ||
                    def.infightingGroup != 0 || def.projectileGroup != 0 ||
                    def.splashGroup != 0
                ) mbf21StatePresent = true
            }
            if (def?.monster == true) {
                // Documented: each monster's spawn (look) state
                // duration is randomly reduced at level start (one
                // playsim draw per monster, in map thing order).
                // D5 round 3: the remainder offsets its first look
                // check (idle frames ~10 tics), not its chase step.
                // D5 round 10 experiment, reverted: 10 - draw % 10
                // floored at 1 (documented minimum-one form)
                // regressed FULL 3638 -> 3319; draw % 10 stands.
                // D5 round 13 experiment, reverted: a spawn draw
                // for every spawned map thing (not only monsters)
                // regressed FULL 4152 -> 3344 (seven-death).
                // D5 round 22 experiment, reverted: documented
                // missile spawn shortening (reduction 0..3 floored
                // at one, DoomWiki revenant prose) applied to
                // monsters as assumed same mechanism, both counter
                // mappings (remaining-1: FULL 6977->3843, WAKE
                // sectors 163->139 stuck 1490->2123; direct
                // remaining: FULL 3895, WAKE sectors 141 items
                // 95->84), mixed WAKE both; draw % idle stands.
                // See docs/phase01/D5-ROUND22.md.
                // D5 round 24 experiments, reverted: spawn draw
                // for every spawned map thing (FULL 6977->4373,
                // WAKE kills/sectors up but stuck/items/contact
                // worse) and defined-things-only sub-variant
                // (FULL 4157, WAKE sectors 163->146); monster-only
                // spawn scope stands. See D5-ROUND24.md.
                val draw = rngPlaysim.nextByte()
                state.lookTics = draw % (def.idleFrameTics.coerceAtLeast(1))
            }
            things += state
            if (def?.monster == true && !state.friendly) {
                val anchorSector = sectorIndexAt(thing.x shl 16, thing.y shl 16)
                directorAnchors += SpawnAnchor(
                    map.name, thing.x, thing.y,
                    sectorTag = if (anchorSector >= 0) sectors[anchorSector].tag else 0,
                )
            }
        }
        placedMonsterCosts = things.mapNotNull {
            it.definition?.takeIf { d -> d.monster }?.directorCost
        }
        if (mbf21Active) {
            // MBF21 map features present? (sector bits, linedef
            // flags/scrollers, applied DEH frame data, beta option)
            if (sectors.any {
                    it.special and 4096 != 0 || it.special and 8192 != 0
                } || map.linedefs.any {
                    it.flags and 4096 != 0 || it.flags and 8192 != 0 ||
                        it.special in 1024..1026
                } || registries.dehacked.frameDefs.isNotEmpty() ||
                betaLostSoul
            ) mbf21StatePresent = true
        }
    }

    var tic: Int = 0
        private set
    val events = mutableListOf<Event>()
    val keysHeld = mutableSetOf<KeyColor>()
    /** Card/skull split (M8-7); keysHeld stays the color union. */
    val keyKindsHeld = mutableSetOf<Pair<KeyColor, KeyKind>>()
    // ---- M3 player combat state ----
    var health: Int = 100; private set
    var armor: Int = 0; private set
    var armorType: Int = 0; private set // 0 none, 1 green (1/3), 2 blue (1/2)
    var backpack: Boolean = false; private set
    val ammo: MutableMap<AmmoType, Int> = mutableMapOf(
        AmmoType.BULLETS to 50, AmmoType.SHELLS to 0, AmmoType.ROCKETS to 0,
        AmmoType.CELLS to 0, AmmoType.FUEL to 0,
    )
    val ownedWeapons: MutableSet<String> = mutableSetOf("fist", "pistol")
    var currentWeapon: String = "pistol"; private set
    var weaponCooldown: Int = 0; private set
    var weaponRaiseTics: Int = 0; private set
    /** Weapon frame chain (M8); -1 = table-driven fire. */
    var weaponFrame: Int = -1; private set
    var weaponFrameTics: Int = 0; private set
    private var prevFire: Boolean = false
    /** D5: fire held since previous shot (refire dispersal). */
    private var heldFire: Boolean = false
    private var prevWeaponSlot: Int = 0
    /** Cosmetic: last tic a FULLVOLSOUND/BOSS sound fired. */
    var lastFullVolumeTic: Int = -1; private set
    var muzzleFlashTics: Int = 0; private set
    var playerDead: Boolean = false; private set
    private var deadTics: Int = 0
    val powerupTics: MutableMap<String, Int> = mutableMapOf()
    var killCount: Int = 0; private set
    /** D5 diagnostic: damage dealt to player by source thing type. */
    val playerDamageByType = mutableMapOf<Int, Int>()

    /**
     * D5 round 18 elevated-z shadow instrumentation (diagnostic
     * only; excluded from state hash, snapshot and saves, consumes
     * no RNG, alters no playsim decision). Rounds 16-17 showed
     * monster chase settle on the footprint floor collapses FULL
     * while WAKE kills/contact improve; this counts, on the
     * unmodified center-settle trajectory, which decisions would
     * flip if the monster's eye/step z were the footprint floor
     * instead of its actual z, plus z-insensitive gates that
     * elevated z would interact with (thing/player collision
     * ignoring z in tryMoveEntity, melee/hitscan execution).
     */
    class ZShadowStats {
        var chaseChecks = 0; var chaseDelta = 0; var maxDeltaUnits = 0
        var wakeFlipSee = 0; var wakeFlipBlind = 0
        var chaseFlipSee = 0; var chaseFlipBlind = 0
        var attackGateFlip = 0
        var contFlipSee = 0; var contFlipBlind = 0
        var archFlipSee = 0; var archFlipBlind = 0
        var stepGateFlip = 0; var thingBlockNoZOverlap = 0
        var execDeltaMelee = 0; var execDeltaHitscan = 0
        var execDeltaMissile = 0
        override fun toString(): String =
            "chase=$chaseChecks/delta$chaseDelta/max$maxDeltaUnits" +
                " wakeFlip=$wakeFlipSee/$wakeFlipBlind" +
                " chaseFlip=$chaseFlipSee/$chaseFlipBlind" +
                " atkGateFlip=$attackGateFlip" +
                " contFlip=$contFlipSee/$contFlipBlind" +
                " archFlip=$archFlipSee/$archFlipBlind" +
                " stepGateFlip=$stepGateFlip" +
                " thingBlockNoZ=$thingBlockNoZOverlap" +
                " execDelta=$execDeltaMelee/$execDeltaHitscan/$execDeltaMissile"
    }
    val zShadow = ZShadowStats()

    /**
     * D5 round 27 movement-outcome instrumentation (diagnostic
     * only; excluded from state hash, snapshot and saves, consumes
     * no RNG, alters no playsim decision). Counts how player
     * movement steps resolve in the in-sync windows (MAP03
     * 299-1083, MAP22 415-667) and corpus-wide: full step, wall
     * slide, axis fallback, fully blocked, half-step splits, and
     * tryMove rejection reasons (speculative calls included, so
     * rejection counts are attempts, not tics). Round 27 form
     * experiments against these counters are recorded in
     * docs/phase01/D5-ROUND27.md; no movement form survived
     * falsification, so behavior is unchanged.
     */
    class MoveStats {
        var steps = 0; var full = 0; var slide = 0
        var axisX = 0; var axisY = 0; var blocked = 0
        var halfStepTics = 0
        var tryRejectThing = 0; var tryRejectLine = 0
        var tryRejectStep = 0; var tryRejectHeadroom = 0
        override fun toString(): String =
            "steps$steps/full$full/slide$slide/axis$axisX,$axisY" +
                "/blocked$blocked/half$halfStepTics" +
                "/rejThing$tryRejectThing/rejLine$tryRejectLine" +
                "/rejStep$tryRejectStep/rejHead$tryRejectHeadroom"
    }
    val moveStats = MoveStats()

    /**
     * D5 round 28 weapon-aim instrumentation (diagnostic only;
     * excluded from state hash, snapshot and saves, consumes no
     * RNG, alters no playsim decision). Per hitscan pellet from
     * the player: outcome class (hit / vertical reject / wall
     * blocked candidate / beyond 2048 range / lateral near-miss
     * within 64u excess / clean miss), nonzero-slope count,
     * shootable (G-trigger) specials crossed vs activated.
     * Round 26: E2M4 WEAPON rung 157 shots, 0 kills; this says
     * whether pellets miss laterally, vertically, or into walls.
     * Experiment verdicts in docs/phase01/D5-ROUND28.md.
     */
    class ShotStats {
        var pellets = 0; var hit = 0; var vertReject = 0
        var wallBlock = 0; var beyondRange = 0; var lateralNear = 0
        var cleanMiss = 0; var slopeNonzero = 0
        var gCrossed = 0; var gActivated = 0
        override fun toString(): String =
            "pel$pellets/hit$hit/vert$vertReject/wall$wallBlock" +
                "/range$beyondRange/latNear$lateralNear/clean$cleanMiss" +
                "/slope$slopeNonzero/g$gActivated/$gCrossed"
    }
    val shotStats = ShotStats()

    /**
     * D5 round 30 chase-geometry instrumentation (diagnostic
     * only; excluded from state hash, snapshot and saves,
     * consumes no RNG, alters no playsim decision). Per cadence
     * chase step: outcome class (persisting hold / fresh desired
     * / random detour / no move), blocked-persisting count,
     * random-sweep entries, whether the first random candidate
     * (the single-pick counterfactual) moved, was blocked but a
     * later sweep candidate saved the step, or no candidate
     * moved; total candidate trials and hold sums before/after.
     * Experiment verdicts in docs/phase01/D5-ROUND30.md.
     */
    class ChaseStats {
        var steps = 0; var persist = 0; var desired = 0
        var detour = 0; var noMove = 0; var blockedPersist = 0
        var sweep = 0; var pickHit = 0; var pickMissSaved = 0
        var pickMissNoMove = 0; var trials = 0
        var holdBeforeSum = 0; var holdAfterSum = 0
        override fun toString(): String =
            "steps$steps/persist$persist/desired$desired" +
                "/detour$detour/noMove$noMove" +
                "/blockedPersist$blockedPersist/sweep$sweep" +
                "/pick$pickHit,$pickMissSaved,$pickMissNoMove" +
                "/trials$trials/hold$holdBeforeSum>$holdAfterSum"
    }
    val chaseStats = ChaseStats()

    /** Footprint floor minus center-sector floor (raw), or 0. */
    private fun footprintDeltaRaw(thing: ThingState): Int {
        val def = thing.definition ?: return 0
        if (def.flying) return 0
        val center = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw))
            ?: return 0
        val foot = bboxFloorCeil(
            thing.xRaw, thing.yRaw, thing.radius, def.height,
        )?.first ?: return 0
        return foot - center.floorRaw
    }

    /**
     * Shadow LOS at footprint-elevated eye z. Returns the shadow
     * result, or null when footprint does not elevate the eye
     * (no flip possible). [kind]: 0 wake, 1 chase, 2 continuous
     * fire, 3 arch-vile execution.
     */
    private fun shadowLos(
        thing: ThingState, def: ThingDefinition,
        tx: Int, ty: Int, targetEyeZ: Int, actual: Boolean, kind: Int,
    ): Boolean? {
        val delta = footprintDeltaRaw(thing)
        if (kind == 1) {
            zShadow.chaseChecks++
            if (delta > 0) {
                zShadow.chaseDelta++
                val units = delta shr 16
                if (units > zShadow.maxDeltaUnits) zShadow.maxDeltaUnits = units
            }
        }
        if (delta <= 0) return null
        val center = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw))
            ?: return null
        val elevatedZ = maxOf(thing.zRaw, center.floorRaw + delta)
        if (elevatedZ == thing.zRaw) return null
        val shadow = lineOfSight(
            thing.xRaw, thing.yRaw,
            elevatedZ + ((def.height - 8) shl 16), tx, ty, targetEyeZ,
        )
        if (shadow != actual) {
            when (kind) {
                0 -> if (shadow) zShadow.wakeFlipSee++ else zShadow.wakeFlipBlind++
                1 -> if (shadow) zShadow.chaseFlipSee++ else zShadow.chaseFlipBlind++
                2 -> if (shadow) zShadow.contFlipSee++ else zShadow.contFlipBlind++
                else -> if (shadow) zShadow.archFlipSee++ else zShadow.archFlipBlind++
            }
        }
        return shadow
    }
    var itemCount: Int = 0; private set
    var secretCount: Int = 0; private set
    val totalMonsters: Int get() = things.count {
        it.isMonster && it.eliteGraft == null && it.id < initialThingCount &&
            !(mbf21Active && it.friendly)
    }
    val totalItems: Int get() = initialItemCount
    val totalSecrets: Int get() = sectors.count {
        it.special == 9 || (boomActive &&
            BoomSectorSpecial.isGeneralized(it.special) &&
            BoomSectorSpecial.decode(it.special).secret)
    }
    private var initialThingCount: Int = 0
    private var initialItemCount: Int = 0
    val directorDecisions = mutableListOf<DirectorDecision>()
    private val directorTriggersFired = mutableSetOf<String>()
    // ---- Round2 DirectorZones production state ----
    private var zoneDirector: DormantZoneDirector? = null
    private var zoneArmed = false
    private var zoneLegacyMode = false
    private var zoneOverlayUsed: ZoneDirectorOverlay? = null
    private var zoneBudgetPoints = 0
    private var zoneSeedUsed = 0L
    private var zoneDominantAmmo = AmmoType.NONE
    private val recordedZoneInputs = mutableListOf<ZoneInput>()
    private data class PendingDirectorSpawn(
        val dueTic: Int, val zoneId: String, val decision: DirectorDecision,
        val eliteId: String = "", val eliteName: String = "",
        val grafts: List<String> = emptyList(), val hpScalePermille: Int = 1000,
    )
    private val pendingDirectorSpawns = mutableListOf<PendingDirectorSpawn>()
    /** Every director-spawned thing id (zones, elites, genealogy, legacy). */
    private val directorThingIds = mutableSetOf<Int>()
    private val zoneWaveThingIds = mutableMapOf<String, MutableSet<Int>>()
    private val zoneWaveAwaitingClear = mutableSetOf<String>()
    private val eliteThingIds = mutableMapOf<String, Int>()
    private val pendingEliteSlain = mutableListOf<String>()
    private val slainEliteIds = mutableSetOf<String>()
    private var authoredKillCount = 0
    private var playerDeathsOnMap = 0
    private var lastKillPermilleFed = 0
    private var zoneExitFed = false
    /** 25% unspent-budget carry from MAP_EXIT; -1 until exit fed. */
    var directorExitCarry: Int = -1
        private set
    /** Carry-in restored from a snapshot (line 19 / dzs0 record);
     *  wins over the constructor value so a load candidate built
     *  without it still replays the recorded budget exactly. */
    private var directorCarryInRecorded: Int? = null

    /** Effective carry-in points this map consumes at arm: clamped
     *  to the fairness cap, zero when the director is inert. */
    val directorCarryInPoints: Int
        get() = if (!directorActive) 0 else DirectorFairness.carryInPoints(
            directorCarryInRecorded ?: directorCarryIn)
    private var lastPlayerSector: Int = -1
    private val secretsFound = mutableSetOf<Int>()
    private var noiseSector: Int = -1
    private var noiseTic: Int = -1000
    /** D5r13: sectors with a persistent sound target (documented:
     *  once set it is not unset; monsters appearing in the sector
     *  later — spawned, teleported, resurrected, or returned to
     *  idle — wake as if the sound happened while they were
     *  there, checked in their look action). */
    private val soundTargetSectors = mutableSetOf<Int>()
    var levelComplete: Boolean = false
        private set
    var secretExit: Boolean = false
        private set

    /** Host restore (merged-lump secret return): snapshot taken at
     *  secret exit carries levelComplete/secretExit set; clearing
     *  lets the restored lump keep playing. */
    fun clearLevelComplete() {
        levelComplete = false
        secretExit = false
    }
    // ---- M4 HUD/automap state (cosmetic; excluded from state hash) ----
    var damageFlashTics: Int = 0; private set
    var pickupFlashTics: Int = 0; private set
    var hudMessage: String = ""; private set
    var hudMessageTics: Int = 0; private set
    /** Sectors the player has occupied; automap explored-lines source. */
    val exploredSectors = mutableSetOf<Int>()
    var automapRevealAll: Boolean = false // debug/console cheat only (M4-3)

    // Player state, 16.16 fixed-point raw.
    var xRaw: Int; var yRaw: Int; var zRaw: Int
    var momXRaw: Int = 0; var momYRaw: Int = 0; var momZRaw: Int = 0
    var angle: Int // binary angle, 0 = east, CCW
    var onGround: Boolean = true
        private set
    private var bobPhaseRaw: Int = 0
    private var prevUse: Boolean = false
    private val movers = mutableListOf<Mover>()
    private val scrollLines: List<Int> = map.linedefs.indices.filter {
        registries.linedefSpecials[map.linedefs[it].special]?.kind == SpecialKind.SCROLL
    }

    init {
        val start = map.things.firstOrNull { it.type == 1 }
            ?: Thing(0, 0, 0, 1, 7)
        xRaw = start.x shl 16; yRaw = start.y shl 16
        angle = Angles.fromDegrees(start.angle.toDouble())
        val sector = sectorIndexAt(xRaw, yRaw)
        zRaw = if (sector >= 0) sectors[sector].floorRaw else 0
        initialThingCount = things.size
        initialItemCount = things.count { it.definition?.pickupKind?.let { k -> k != PickupKind.NONE } == true }
        lastPlayerSector = sector
        if (id24Active) applyId24Statics()
        if (boomActive) {
            applyBoomStatics()
            // DEHACKED Misc initial values (only when a patch applied).
            registries.dehacked.misc["Initial Health"]?.let { health = it.coerceAtLeast(1) }
            registries.dehacked.misc["Initial Bullets"]?.let {
                ammo[AmmoType.BULLETS] = it.coerceAtLeast(0)
            }
            if (registries.dehacked.appliedPatches > 0) boomStatePresent = true
        }
    }

    /** Apply Boom static linedef properties by tag (M7): transfer
     *  heights/lights, sky, friction/wind/current, point pushers,
     *  scrollers/conveyors, translucent. Control sector = front side. */
    private fun applyBoomStatics() {
        for ((lineIndex, line) in map.linedefs.withIndex()) {
            val def = resolveSpecial(line.special) ?: continue
            if (def.boom?.boom == true) boomStatePresent = true
            val staticKind = def.boom?.staticKind ?: ""
            val isStatic = staticKind.isNotEmpty() && def.kind in setOf(
                SpecialKind.STATIC_TRANSFER, SpecialKind.STATIC_SCROLL,
                SpecialKind.STATIC_PUSHER, SpecialKind.SKY_TRANSFER,
                SpecialKind.TRANSLUCENT,
            )
            if (!isStatic) continue
            boomStatePresent = true
            val control = sides.getOrNull(line.side0)?.sector ?: continue
            val controlState = sectors.getOrNull(control) ?: continue
            val v1 = map.vertexes.getOrNull(line.v1) ?: continue
            val v2 = map.vertexes.getOrNull(line.v2) ?: continue
            val dxRaw = ((v2.x - v1.x) shl 16) / 32
            val dyRaw = ((v2.y - v1.y) shl 16) / 32
            val lineLength = isqrt(
                ((v2.x - v1.x).toLong() * (v2.x - v1.x) +
                    (v2.y - v1.y).toLong() * (v2.y - v1.y)) shl 16
            ).toInt() shr 16
            if (def.kind == SpecialKind.TRANSLUCENT) {
                translucentLines += lineIndex
                continue
            }
            val targets = sectors.indices.filter { sectors[it].tag == line.tag && line.tag != 0 }
            for (target in targets) {
                val state = sectors[target]
                when (staticKind) {
                    "transferHeights" -> {
                        state.fakeFloorRaw = controlState.floorRaw
                        state.fakeCeilRaw = controlState.ceilRaw
                        state.fakeFloorFlat = controlState.floorFlat
                        state.fakeCeilFlat = controlState.ceilFlat
                    }
                    "transferFloorLight" -> state.floorLight = controlState.light
                    "transferCeilingLight" -> state.ceilLight = controlState.light
                    "sky", "skyFlipped" -> {
                        state.skyTexture = sides.getOrNull(line.side0)?.upper
                            ?.takeIf { it.isNotEmpty() && it != "-" }
                        state.skyFlipped = staticKind == "skyFlipped"
                    }
                    "friction" -> {
                        // Documented: friction from linedef length;
                        // mapped to a factor (labeled approximation).
                        val percent = (50 + lineLength / 4).coerceIn(50, 99)
                        state.frictionRaw = percent * 65536 / 100
                    }
                    "wind" -> { state.windXRaw = dxRaw; state.windYRaw = dyRaw }
                    "current" -> { state.currentXRaw = dxRaw; state.currentYRaw = dyRaw }
                    "pointPusher" -> {
                        for (thing in pendingPushers) {
                            val sector = sectorIndexAt(thing.x shl 16, thing.y shl 16)
                            if (sector == target) {
                                pointPushers += PointPusher(
                                    target, thing.x shl 16, thing.y shl 16,
                                    lineLength shl 10, pull = thing.type == 5002,
                                )
                            }
                        }
                    }
                    else -> {
                        val scrollFloor = staticKind in setOf(
                            "scrollFloor", "scrollFloorWrt", "scrollFloorCarry",
                            "pushFloorWrt", "accelFloor", "accelObjectsFloor",
                        )
                        val scrollCeiling = staticKind in setOf(
                            "scrollCeiling", "scrollCeilingWrt", "accelCeiling",
                        )
                        val carry = staticKind in setOf(
                            "carryObjects", "scrollFloorCarry", "pushObjectsWrt",
                            "pushFloorWrt", "accelObjects", "accelObjectsFloor",
                        )
                        val wall = staticKind in setOf(
                            "scrollWallWrt", "scrollWallSame", "scrollWallOffsets",
                            "accelWall",
                        )
                        scrollers += Scroller(
                            target, dxRaw, dyRaw, scrollFloor, scrollCeiling,
                            carry, if (wall) lineIndex else -1,
                            accel = staticKind.startsWith("accel"),
                        )
                    }
                }
            }
        }
        if (sectors.any { BoomSectorSpecial.isGeneralized(it.special) }) {
            boomStatePresent = true
        }
    }

    /**
     * Apply ID24 static linedef properties (M9): floor/ceiling
     * transforms 2048-2056, static sector tint 2075, both-sidedef
     * scrollers 2082-2086, plus UMAPINFO sky/music defaults.
     * Transform interpretation (labeled): offset vector = control
     * line vector (v2-v1), rotation = control line angle, applied to
     * tagged sectors. Tint lump name from upper (front) texture,
     * falling back to lower (back); "-" / empty clears.
     */
    private fun applyId24Statics() {
        if (umapInfo != null &&
            (umapInfo.bossActions.isNotEmpty() || umapInfo.skyTexture != null ||
                umapInfo.music != null)
        ) id24StatePresent = true
        currentMusicLump = umapInfo?.music ?: defaultMusicLump
        currentMusicLoop = true
        umapInfo?.skyTexture?.let { sky ->
            for (state in sectors) {
                if (state.ceilFlat.equals("F_SKY1", ignoreCase = true)) {
                    state.skyTexture = sky
                }
            }
        }
        for ((lineIndex, line) in map.linedefs.withIndex()) {
            if (line.special in 2048..2098) id24StatePresent = true
            val def = resolveSpecial(line.special) ?: continue
            if (!def.id24) continue
            val targets = if (line.tag == 0) emptyList()
                else sectors.indices.filter { sectors[it].tag == line.tag }
            when (def.kind) {
                SpecialKind.FLOOR_CEIL_TRANSFORM -> {
                    val v1 = map.vertexes.getOrNull(line.v1) ?: continue
                    val v2 = map.vertexes.getOrNull(line.v2) ?: continue
                    val dxRaw = (v2.x - v1.x) shl 16
                    val dyRaw = (v2.y - v1.y) shl 16
                    val angleDeg = Math.toDegrees(
                        kotlin.math.atan2(
                            (v2.y - v1.y).toDouble(), (v2.x - v1.x).toDouble())
                    ).toInt().let { if (it < 0) it + 360 else it }
                    val doFloor = def.amount in setOf(0, 2, 3, 5, 6, 8)
                    val doCeil = def.amount in setOf(1, 2, 4, 5, 7, 8)
                    val doOffset = def.amount in setOf(0, 1, 2, 6, 7, 8)
                    val doRotate = def.amount in setOf(3, 4, 5, 6, 7, 8)
                    for (target in targets) {
                        val state = sectors[target]
                        if (doFloor && doOffset) {
                            state.floorOffsetXRaw = dxRaw
                            state.floorOffsetYRaw = dyRaw
                        }
                        if (doCeil && doOffset) {
                            state.ceilOffsetXRaw = dxRaw
                            state.ceilOffsetYRaw = dyRaw
                        }
                        if (doFloor && doRotate) state.floorRotationDeg = angleDeg
                        if (doCeil && doRotate) state.ceilRotationDeg = angleDeg
                    }
                }
                SpecialKind.SECTOR_TINT -> if (def.amount == 0) {
                    val name = tintNameFor(lineIndex)
                    for (target in targets) sectors[target].colormapName = name
                }
                SpecialKind.SCROLL_BOTH_SIDES -> {
                    wallScrollers += WallScroller(lineIndex, def.amount, line.tag)
                }
                else -> Unit // interactive kinds handled in activate()
            }
        }
    }

    /** Tint/music lump name for a line: upper (front) texture first,
     *  lower (back) second; "-" / empty / missing lump = null. */
    private fun tintNameFor(lineIndex: Int): String? {
        val line = map.linedefs[lineIndex]
        val front = sides.getOrNull(line.side0)
        val back = if (line.side1 >= 0) sides.getOrNull(line.side1) else null
        for (candidate in listOf(front?.upper, back?.lower)) {
            if (!candidate.isNullOrEmpty() && candidate != "-") return candidate
        }
        return null
    }

    private fun musicNameFor(lineIndex: Int): String? {
        val name = tintNameFor(lineIndex) ?: return null
        return if (musicLumpExists(name)) name else null
    }

    /** Per-tic ID24 statics: wall scrollers, burn, ambient, respawn. */
    private fun updateId24() {
        if (!id24Active) return
        for (scroller in wallScrollers) {
            val line = map.linedefs.getOrNull(scroller.lineIndex) ?: continue
            val target = sectors.firstOrNull { it.tag == scroller.tag && scroller.tag != 0 }
            val deltaRaw = when (scroller.mode) {
                0 -> -(1 shl 16) // left, 1 unit/tic (labeled rate)
                1 -> 1 shl 16 // right
                2 -> {
                    // By target-sector scroll/8.
                    val now = target?.scrollFloorXRaw ?: 0
                    val d = (now - scroller.lastSectorScrollRaw) / 8
                    scroller.lastSectorScrollRaw = now
                    d
                }
                3 -> {
                    // By sector movement/8.
                    val now = target?.floorRaw ?: 0
                    val d = (now - scroller.lastSectorFloorRaw) / 8
                    scroller.lastSectorFloorRaw = now
                    d
                }
                else -> {
                    // Accelerate by movement/8.
                    val now = target?.floorRaw ?: 0
                    scroller.velocityRaw +=
                        (now - scroller.lastSectorFloorRaw) / 8
                    scroller.lastSectorFloorRaw = now
                    scroller.velocityRaw
                }
            }
            scroller.offsetRaw += deltaRaw
            val units = scroller.offsetRaw shr 16
            if (units != 0) {
                scroller.offsetRaw -= units shl 16
                for (sideIndex in listOf(line.side0, line.side1)) {
                    if (sideIndex >= 0) sides[sideIndex].xOffset += units
                }
            }
        }
        // Burn damage-over-time: 2 damage every 7 tics (labeled).
        for (thing in things.toList()) {
            if (thing.burnTics > 0 && thing.alive &&
                thing.phase != ThingPhase.PROJECTILE
            ) {
                thing.burnTics--
                if (thing.burnTics % 7 == 0) {
                    damageThing(thing, 2, thing.burnSourceId)
                }
            }
        }
        // Ambient sound emitters: cosmetic stagger, no playsim RNG.
        for (emitter in ambientEmitters) {
            if ((tic + emitter.id * 37) % 140 == 0) {
                events += Event.AmbientSound(emitter.lump, emitter.id)
            }
        }
    }

    /** Generalized sector decode when Boom active (else null). */
    fun boomSectorSpecial(sector: Int): BoomSectorSpecial? {
        if (!boomActive) return null
        val special = sectors.getOrNull(sector)?.special ?: return null
        return if (BoomSectorSpecial.isGeneralized(special)) {
            BoomSectorSpecial.decode(special)
        } else null
    }

    val xUnits: Double get() = xRaw / 65536.0
    val yUnits: Double get() = yRaw / 65536.0
    val zUnits: Double get() = zRaw / 65536.0
    val angleDegrees: Double get() = Angles.toDegrees(angle)
    val playerSector: Int get() = sectorIndexAt(xRaw, yRaw)

    /** Documented damaging-floor percentages; damage itself is M3. */
    val playerSectorDamagePercent: Int
        get() {
            val special = sectors.getOrNull(playerSector)?.special ?: return 0
            if (boomActive && BoomSectorSpecial.isGeneralized(special)) {
                val decoded = BoomSectorSpecial.decode(special)
                // MBF21 alternate damage is instant-death semantics,
                // handled in updateMbf21Sectors, not percent damage.
                if (mbf21Active && decoded.alternateDamage) return 0
                return decoded.damagePercent
            }
            return when (special) {
                5 -> 10; 7 -> 5; 4, 11, 16 -> 20; else -> 0
            }
        }

    fun viewZRaw(): Int {
        val speedRaw = isqrt(
            (momXRaw.toLong() * momXRaw + momYRaw.toLong() * momYRaw) shr 16
        ).toInt() // ~speed in raw units
        val bobAmount = minOf(speedRaw / 2, 8 shl 16)
        val bob = if (onGround) (Angles.sin(bobPhaseRaw).raw.toLong() * bobAmount shr 16).toInt() else 0
        return zRaw + (VIEW_HEIGHT shl 16) + bob
    }

    fun camera(): Camera = Camera(xUnits, yUnits, angleDegrees, viewZRaw() / 65536.0)

    fun tick(rawCmd: TicCmd) {
        if (levelComplete) { feedMapExitIfNeeded(); return }
        val cmd = rawCmd.clamped()
        tic++
        if (playerDead) {
            deadTics++
            updateThings()
            updateId24() // ambient/burn continue while dead (M9)
            updateMovers()
            if (deadTics >= 70) respawnPlayer()
            feedMapExitIfNeeded()
            return
        }
        // Turn: demo angleturn byte is exact (1/256 turn); live
        // hundredths convert with exact rational 2^32/36000 (D5).
        angle += if (cmd.turnByte != null) cmd.turnByte shl 24
            else (cmd.turn.toLong() * 4294967296L / 36000L).toInt()

        // Thrust along facing/right, fixed-point trig. Documented:
        // thrust only while on the floor (no air control), friction
        // applied after the move (D5 constant audit).
        val cos = Angles.cos(angle).raw.toLong()
        val sin = Angles.sin(angle).raw.toLong()
        if (onGround) {
            val fwdThrust = cmd.forward.toLong() * THRUST_PER_UNIT_RAW
            val sideThrust = cmd.side.toLong() * THRUST_PER_UNIT_RAW
            // right vector = (sin, -cos)
            momXRaw += ((fwdThrust * cos + sideThrust * sin) shr 16).toInt()
            momYRaw += ((fwdThrust * sin - sideThrust * cos) shr 16).toInt()
        }
        if (boomActive) applyBoomForces()
        momXRaw = momXRaw.coerceIn(-MAX_MOM_RAW, MAX_MOM_RAW)
        momYRaw = momYRaw.coerceIn(-MAX_MOM_RAW, MAX_MOM_RAW)

        movePlayer()
        if (onGround) {
            var friction = FRICTION_RAW
            if (boomActive) {
                val sector = playerSector
                val decoded = boomSectorSpecial(sector)
                if (decoded?.friction == true && sector >= 0 &&
                    sectors[sector].frictionRaw >= 0
                ) friction = sectors[sector].frictionRaw
            }
            momXRaw = (momXRaw.toLong() * friction shr 16).toInt()
            momYRaw = (momYRaw.toLong() * friction shr 16).toInt()
            // Documented stop speed: below 1/16 u/tic on both axes
            // with no move commanded, momentum zeroes.
            if (cmd.forward == 0 && cmd.side == 0 &&
                kotlin.math.abs(momXRaw) < STOP_SPEED_RAW &&
                kotlin.math.abs(momYRaw) < STOP_SPEED_RAW
            ) { momXRaw = 0; momYRaw = 0 }
        }
        updateBoomStatics()
        bobPhaseRaw += (kotlin.math.abs(momXRaw) + kotlin.math.abs(momYRaw)) / 16

        if (cmd.use && !prevUse) tryUse()
        prevUse = cmd.use
        // D5r5 ladder: player-only rung has inert weapons.
        if (isolation != DemoIsolation.PLAYER_ONLY) updateWeapon(cmd)
        updateThings()
        updatePickups()
        updatePowerupsAndFloor()
        if (mbf21Active) updateMbf21Sectors()
        updateId24()
        updateRespawn()
        if (boomActive) updateVoodooDamage()
        checkDirectorTriggers()

        // D5r14 experiments, reverted: sector lights before
        // things regressed FULL 5261 -> 3635; movers before
        // things gained +60 on MAP23 only (5261 -> 5321) with
        // no documented basis (mover thinkers are added when
        // triggered, after map things) — oracle-only, rejected.
        updateMovers()
        updateSectorLights()
        updateAnimation()
        updateVertical()
        if (damageFlashTics > 0) damageFlashTics--
        if (pickupFlashTics > 0) pickupFlashTics--
        if (hudMessageTics > 0) hudMessageTics--
        val here = playerSector
        if (here >= 0) exploredSectors += here
        feedMapExitIfNeeded()
    }

    /** Wind/current/point-pusher forces on the player (M7 basics;
     *  sector pusher bit gates wind/current/pusher per documented
     *  generalized sector types). */
    private fun applyBoomForces() {
        val sector = playerSector
        if (sector < 0) return
        val decoded = boomSectorSpecial(sector)
        val state = sectors[sector]
        if (decoded?.pusher == true) {
            momXRaw += state.windXRaw / 16
            momYRaw += state.windYRaw / 16
            if (onGround) {
                momXRaw += state.currentXRaw / 16
                momYRaw += state.currentYRaw / 16
            }
            for (pusher in pointPushers) {
                if (pusher.sector != sector) continue
                val dx = (xRaw - pusher.xRaw).toLong()
                val dy = (yRaw - pusher.yRaw).toLong()
                val dist = isqrt((dx * dx + dy * dy) shr 16)
                if (dist <= 0) continue
                val sign = if (pusher.pull) -1 else 1
                val force = pusher.strengthRaw.toLong() * sign
                momXRaw += (dx * force / dist / 256).toInt()
                momYRaw += (dy * force / dist / 256).toInt()
            }
        }
    }

    /** Scrollers/conveyors + voodoo doll carry (M7). Runs after
     *  player movement; carry can cross walk triggers. */
    private fun updateBoomStatics() {
        if (!boomActive || scrollers.isEmpty()) return
        for (scroller in scrollers) {
            val state = sectors.getOrNull(scroller.sector) ?: continue
            if (scroller.scrollFloor) {
                state.scrollFloorXRaw += scroller.dxRaw
                state.scrollFloorYRaw += scroller.dyRaw
            }
            if (scroller.scrollCeiling) {
                state.scrollCeilXRaw += scroller.dxRaw
                state.scrollCeilYRaw += scroller.dyRaw
            }
            if (scroller.wallLine >= 0) {
                val line = map.linedefs.getOrNull(scroller.wallLine) ?: continue
                for (sideIndex in listOf(line.side0, line.side1)) {
                    if (sideIndex >= 0) {
                        sides[sideIndex].xOffset += scroller.dxRaw shr 16
                    }
                }
            }
            if (!scroller.carry) continue
            // Player conveyor carry.
            if (playerSector == scroller.sector && onGround) {
                val oldX = xRaw; val oldY = yRaw
                val nx = xRaw + scroller.dxRaw; val ny = yRaw + scroller.dyRaw
                if (tryMove(nx, ny)) { xRaw = nx; yRaw = ny }
                checkWalkTriggers(oldX, oldY, xRaw, yRaw, monster = false)
            }
            // Thing + voodoo carry.
            for (thing in things) {
                if (!thing.alive) continue
                if (sectorIndexAt(thing.xRaw, thing.yRaw) == scroller.sector &&
                    thing.zRaw <= state.floorRaw + (4 shl 16)
                ) {
                    val oldX = thing.xRaw; val oldY = thing.yRaw
                    thing.xRaw += scroller.dxRaw
                    thing.yRaw += scroller.dyRaw
                    if (thing.isMonster) {
                        checkWalkTriggers(oldX, oldY, thing.xRaw, thing.yRaw,
                            monster = true, actor = thing)
                    }
                }
            }
            for (doll in voodooDolls) {
                if (sectorIndexAt(doll.xRaw, doll.yRaw) == scroller.sector) {
                    val oldX = doll.xRaw; val oldY = doll.yRaw
                    doll.xRaw += scroller.dxRaw
                    doll.yRaw += scroller.dyRaw
                    checkWalkTriggers(oldX, oldY, doll.xRaw, doll.yRaw, monster = false)
                }
            }
        }
    }

    /** Walk-trigger crossing check shared by player/monster/voodoo. */
    private fun checkWalkTriggers(
        oldX: Int, oldY: Int, newX: Int, newY: Int, monster: Boolean,
        actor: ThingState? = null,
    ) {
        for (lineIndex in linesNear(oldX, oldY, newX, newY)) {
            val special = lineSpecials[lineIndex]
            if (special == 0) continue
            val def = resolveSpecial(special) ?: continue
            if (def.trigger != SpecialTrigger.WALK) continue
            val monstersOnly = def.monstersOnly ||
                def.boom?.staticKind == "monstersOnly"
            if (monster) {
                // Documented: one door line (4), two lift lines (10
                // and 88) and the teleporters work for whoever
                // crosses them; every other walk line waits for the
                // player. A monster that opened E5M7's 86 ahead of
                // the player shut the player in. Boom generalized
                // lines keep their monsterActivate flag.
                val vanillaMonsterKind = def.boom == null &&
                    (special in MONSTER_WALK_LINES ||
                        def.kind == SpecialKind.TELEPORT ||
                        def.kind == SpecialKind.TELEPORT_SILENT)
                if (!monstersOnly && def.boom?.monsterActivate != true &&
                    !vanillaMonsterKind) continue
            } else if (monstersOnly) continue
            // Teleporters work from the front (right) side only, so
            // whoever lands on a pad can step off it again
            // (documented; every other walk line works both ways).
            if ((def.kind == SpecialKind.TELEPORT ||
                    def.kind == SpecialKind.TELEPORT_SILENT) &&
                !onFrontSide(oldX, oldY, lineIndex)) continue
            if (segmentsCross(oldX, oldY, newX, newY, lineIndex)) {
                activate(lineIndex, def, actor)
            }
        }
    }

    /** Is the point (raw units) on the right of the line's direction? */
    private fun onFrontSide(x: Int, y: Int, lineIndex: Int): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        return (v2.x - v1.x).toLong() * (y.toLong() - (v1.y.toLong() shl 16)) -
            (v2.y - v1.y).toLong() * (x.toLong() - (v1.x.toLong() shl 16)) < 0
    }

    private fun movePlayer() {
        // D5 round 7: documented movement splitting — when the
        // north or east momentum component exceeds 15 units/tic,
        // movement is applied as two half-steps, each collision-
        // and trigger-checked (DoomWiki wallrunning / coarse
        // south-west collision prose; the split is positive-only,
        // which is also why linedef skipping is a south/west
        // phenomenon). D5 round 11: documented wallrun double-
        // slide — when a half-step slides, the sliding distance
        // is computed from the ORIGINAL momentum, not the halved
        // step momentum, and the same happens again on the second
        // half-step, doubling perceived speed along the wall
        // (DoomWiki "Wallrunning" technical prose). Momentum
        // itself stays the tangential component, not doubled.
        if (momXRaw > (15 shl 16) || momYRaw > (15 shl 16)) {
            moveStats.halfStepTics++
            // D5 integration (16 Dec 2026, Glenn-approved survivor
            // pairing, lane-4 half-step x lane-6 blockmap): the
            // split is arithmetic-shift remainder-to-second —
            // first half is floor(v/2) via shr (differs from
            // truncating v/2 for negative components), second
            // half carries the remainder v - (v shr 1), so the
            // two halves sum exactly to v. Failed-second restore
            // is exact (full tangential/full value, zero stays
            // zero) instead of doubling the halved value.
            val fullX = momXRaw; val fullY = momYRaw
            val firstX = fullX shr 1; val firstY = fullY shr 1
            momXRaw = firstX; momYRaw = firstY
            val slidFirst = movePlayerStep(fullX, fullY)
            if (slidFirst) {
                // Momentum is now the full tangential component;
                // second half-step attempts half of it but slides
                // the full tangential distance again if blocked.
                val tangX = momXRaw; val tangY = momYRaw
                momXRaw = tangX - (tangX shr 1)
                momYRaw = tangY - (tangY shr 1)
                if (!movePlayerStep(tangX, tangY)) {
                    momXRaw = tangX; momYRaw = tangY
                }
            } else {
                // Restore full momentum for the second half unless
                // the first half zeroed a component.
                momXRaw = if (momXRaw == firstX) fullX - firstX else momXRaw
                momYRaw = if (momYRaw == firstY) fullY - firstY else momYRaw
                if (!movePlayerStep(fullX, fullY)) {
                    // Momentum after the tic is the full (possibly
                    // axis-zeroed) value, not the halved step value.
                    if (momXRaw != 0) momXRaw = fullX
                    if (momYRaw != 0) momYRaw = fullY
                }
            }
            return
        }
        movePlayerStep(momXRaw, momYRaw)
    }

    /** One movement step; returns true when it wall-slid.
     *  [slideMomX]/[slideMomY] is the momentum the slide distance
     *  is computed from (original momentum on split half-steps,
     *  D5 round 11 wallrun; step momentum otherwise). */
    private fun movePlayerStep(slideMomX: Int, slideMomY: Int): Boolean {
        val oldX = xRaw; val oldY = yRaw
        val nx = xRaw + momXRaw; val ny = yRaw + momYRaw
        var slid = false
        moveStats.steps++
        when {
            tryMove(nx, ny) -> { xRaw = nx; yRaw = ny; moveStats.full++ }
            // D5 round 31 player-path experiments, all reverted:
            // axis-before-slide PLAYER_ONLY stuck 1391 at 7 demos;
            // slide-keeps-momentum stuck 1031 at 4 demos;
            // step-up timing (updateVertical after friction) and
            // use-ray thing-absorb PLAYER_ONLY byte-identical
            // 198/1004/70; first-blocking slide line mixed
            // 199/1033/73; thing push-out mixed 236/1087/86
            // (sectors/items up, stuck up) — signal only, mixed
            // falsifies per rule. Standing order slide->axis,
            // tangential momentum, nearest blocking line stands.
            // D5 round 6: documented wall sliding — momentum is
            // projected onto the blocking linedef and the player
            // slides along it, instead of axis-zeroing (which stuck
            // the player on diagonal walls; first-stuck trace).
            slideMove(nx, ny, slideMomX, slideMomY) -> { slid = true; moveStats.slide++ }
            tryMove(nx, yRaw) -> { xRaw = nx; momYRaw = 0; moveStats.axisX++ }
            tryMove(xRaw, ny) -> { yRaw = ny; momXRaw = 0; moveStats.axisY++ }
            else -> { momXRaw = 0; momYRaw = 0; moveStats.blocked++; return false }
        }
        checkWalkTriggers(oldX, oldY, xRaw, yRaw, monster = false)
        return slid
    }

    /** Slide along the nearest blocking linedef at the destination:
     *  project momentum onto the line direction and retry. Returns
     *  true when the slide move succeeded (momentum replaced by
     *  its tangential component). */
    private fun slideMove(
        nx: Int, ny: Int, slideMomX: Int, slideMomY: Int,
    ): Boolean {
        var bestLine = -1; var bestDist = Int.MAX_VALUE
        for (lineIndex in linesNear(nx, ny, nx, ny)) {
            if (!lineBlocks(lineIndex, nx, ny)) continue
            val line = map.linedefs[lineIndex]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val dist = distanceToSegmentRaw(nx, ny, v1.x, v1.y, v2.x, v2.y)
            if (dist < bestDist) { bestDist = dist; bestLine = lineIndex }
        }
        if (bestLine < 0) return false
        val line = map.linedefs[bestLine]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        val dx = (v2.x - v1.x).toLong(); val dy = (v2.y - v1.y).toLong()
        val lenSq = dx * dx + dy * dy
        if (lenSq == 0L) return false
        val dot = slideMomX.toLong() * dx + slideMomY.toLong() * dy
        val slideX = (dx * dot / lenSq).toInt()
        val slideY = (dy * dot / lenSq).toInt()
        if (slideX == 0 && slideY == 0) return false
        if (!tryMove(xRaw + slideX, yRaw + slideY)) return false
        xRaw += slideX; yRaw += slideY
        momXRaw = slideX; momYRaw = slideY
        return true
    }

    /** D5 round 15: floor/ceiling under the player's whole
     *  square footprint — highest floor and lowest ceiling among
     *  the center sector and both sides of two-sided lines whose
     *  segment intersects the bbox (standing on a ledge edge;
     *  documented square thing shape, radius = half-width).
     *  Center-sector-only floor was the upstream path-drift bug:
     *  PLAYER_ONLY sectors 166->198, stuck 3913->1004; FULL
     *  eight-death 5261->6977. Corner-sampled variant rejected
     *  (PLAYER_ONLY sectors 198->177 despite FULL +757).
     *  Round 21 support-form experiments: player opening form
     *  ladder-identical; center-only ceiling reverted (WAKE
     *  sectors 163->149, stuck 1490->3874, PLAYER_ONLY/FULL
     *  identical); support shrink 1u reverted mixed
     *  (PLAYER_ONLY sectors 198->220 but stuck 1004->1170,
     *  WAKE items 95->88, FULL 6977->5786) and 0.5u mixed
     *  (PLAYER_ONLY sectors 186, WAKE kills 47/stuck 1519);
     *  entity impassable/blockMonsters exclusion removal
     *  ladder-identical (zshadow counter only). */
    private fun bboxFloorCeil(
        nx: Int, ny: Int, radius: Int = PLAYER_RADIUS,
        entityHeight: Int? = null,
    ): Pair<Int, Int>? {
        val center = sectorIndexAt(nx, ny)
        if (center < 0) return null
        var floor = sectors[center].floorRaw
        var ceil = sectors[center].ceilRaw
        for (lineIndex in linesNear(nx, ny, nx, ny, radius + 1)) {
            val line = map.linedefs[lineIndex]
            if (!line.twoSided) continue
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            if (!segmentHitsBox(nx, ny, radius shl 16, v1.x, v1.y, v2.x, v2.y)) continue
            run {
                // D5 round 21 opening-height form (player and
                // entity unified): a sector behind a too-low
                // opening does not support the footprint;
                // impassable / monster-blocking flags are movement
                // restrictions, not support removal (removing
                // those exclusions was ladder-identical).
                val a = sectors[sides[line.side0].sector]
                val b = sectors[sides[line.side1].sector]
                val opening = minOf(a.ceilRaw, b.ceilRaw) -
                    maxOf(a.floorRaw, b.floorRaw)
                if (opening < (entityHeight ?: PLAYER_HEIGHT) shl 16) continue
            }
            for (sideIndex in listOf(line.side0, line.side1)) {
                if (sideIndex < 0) continue
                val st = sectors[sides[sideIndex].sector]
                if (st.floorRaw > floor) floor = st.floorRaw
                if (st.ceilRaw < ceil) ceil = st.ceilRaw
            }
        }
        return floor to ceil
    }

    private fun tryMove(nx: Int, ny: Int): Boolean {
        val (floorRaw, ceilRaw) = bboxFloorCeil(nx, ny) ?: return false
        if (ceilRaw - floorRaw < PLAYER_HEIGHT shl 16) {
            moveStats.tryRejectHeadroom++; return false
        }
        if (floorRaw - zRaw > STEP_HEIGHT shl 16) {
            moveStats.tryRejectStep++; return false
        }
        if (ceilRaw - zRaw < PLAYER_HEIGHT shl 16 && zRaw <= floorRaw + (STEP_HEIGHT shl 16)) {
            if (floorRaw - zRaw <= STEP_HEIGHT shl 16) return false
        }
        for (lineIndex in linesNear(nx, ny, nx, ny)) {
            if (lineBlocks(lineIndex, nx, ny)) {
                moveStats.tryRejectLine++; return false
            }
        }
        for (thing in things) {
            if (!thing.solid || !thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            // D5 round 6: vertical overlap required — a solid thing
            // on a ledge above/below does not block (documented
            // thing collision is a 3D bounding-box test).
            val thingTop = thing.zRaw + ((thing.definition?.height ?: 56) shl 16)
            if (thingTop <= zRaw || thing.zRaw >= zRaw + (PLAYER_HEIGHT shl 16)) continue
            // D5r13 experiment, reverted: full fixed-point bbox
            // overlap regressed FULL 5261 -> 4898; whole-unit
            // truncation stands. D5r27 retest judged PLAYER_ONLY
            // first: symmetric fixed-point overlap improved
            // PLAYER_ONLY (sectors 198->204, stuck 1004->892,
            // items 70) but WAKE was mixed (kills 40->54,
            // sectors 163->176, items 95->85, stuck 1490->2506)
            // and FULL collapsed 6977->5228; unified bbox form
            // (line/support cross + pickup bbox) same verdict.
            // Asymmetric whole-unit floor form stands; the
            // PLAYER_ONLY gain is recorded signal, not kept.
            // D5 round 29 paired symmetric overlap with scope
            // splits (monster-only PLAYER_ONLY 206/958 but WAKE
            // stuck 2489; decor-only PLAYER_ONLY-negative, FULL
            // death tics baseline-identical), pickup bbox/floor,
            // entity-z, footprint settle, documented active
            // draw, blood N=1/N=3, spawn phase 0-3: no pairing
            // non-mixed on WAKE; blood N=1 FULL 7508 with WAKE
            // stuck 3180 rejected as oracle pattern. See
            // docs/phase01/D5-ROUND29.md.
            val dx = kotlin.math.abs((nx - thing.xRaw).toLong() shr 16)
            val dy = kotlin.math.abs((ny - thing.yRaw).toLong() shr 16)
            val r = (PLAYER_RADIUS + thing.radius).toLong()
            if (dx < r && dy < r) {
                moveStats.tryRejectThing++; return false
            }
        }
        return true
    }

    private fun lineBlocks(lineIndex: Int, px: Int, py: Int): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        val radiusRaw = PLAYER_RADIUS shl 16
        // Bounding-box reject (expanded by radius).
        if (px < (minOf(v1.x, v2.x) shl 16) - radiusRaw) return false
        if (px > (maxOf(v1.x, v2.x) shl 16) + radiusRaw) return false
        if (py < (minOf(v1.y, v2.y) shl 16) - radiusRaw) return false
        if (py > (maxOf(v1.y, v2.y) shl 16) + radiusRaw) return false
        if (!segmentHitsBox(px, py, radiusRaw, v1.x, v1.y, v2.x, v2.y)) return false
        if (line.impassable) return true
        // MBF21 linedef flag 8192: block players.
        if (mbf21Active && line.flags and 8192 != 0) return true
        if (!line.twoSided) return true
        val a = sectors[sides[line.side0].sector]
        val b = sectors[sides[line.side1].sector]
        val openingFloor = maxOf(a.floorRaw, b.floorRaw)
        val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
        if (openingCeil - openingFloor < PLAYER_HEIGHT shl 16) return true
        if (openingFloor - zRaw > STEP_HEIGHT shl 16) return true
        if (openingCeil - zRaw < PLAYER_HEIGHT shl 16) return true
        return false
    }

    /** Distance from fixed-point point to segment (unit coords), raw. */
    private fun distanceToSegmentRaw(px: Int, py: Int, x1: Int, y1: Int, x2: Int, y2: Int): Int {
        val dx = (x2 - x1).toLong(); val dy = (y2 - y1).toLong()
        val lengthSq = dx * dx + dy * dy
        if (lengthSq == 0L) return endpointDistance(px, py, x1, y1)
        // Projection parameter numerator in raw*units.
        val dot = (px - (x1 shl 16)).toLong() * dx + (py - (y1 shl 16)).toLong() * dy
        if (dot <= 0) return endpointDistance(px, py, x1, y1)
        if (dot >= lengthSq shl 16) return endpointDistance(px, py, x2, y2)
        val cross = dx * (py - (y1 shl 16)).toLong() - dy * (px - (x1 shl 16)).toLong()
        val length = isqrt(lengthSq)
        return (kotlin.math.abs(cross) / length).toInt()
    }

    /** D5 round 4: square bounding-box vs segment (documented thing
     *  shape: radius is half-width; circle model replaced). Segment
     *  endpoints in map units, box center raw, half-width raw. */
    private fun segmentHitsBox(
        px: Int, py: Int, radiusRaw: Int, x1: Int, y1: Int, x2: Int, y2: Int,
    ): Boolean {
        var t0 = 0.0; var t1 = 1.0
        val ax = (x1 shl 16).toDouble(); val ay = (y1 shl 16).toDouble()
        val dx = ((x2 - x1) shl 16).toDouble(); val dy = ((y2 - y1) shl 16).toDouble()
        val loX = (px - radiusRaw).toDouble(); val hiX = (px + radiusRaw).toDouble()
        val loY = (py - radiusRaw).toDouble(); val hiY = (py + radiusRaw).toDouble()
        fun clip(p: Double, q: Double): Boolean {
            if (p == 0.0) return q >= 0
            val r = q / p
            if (p < 0) { if (r > t1) return false; if (r > t0) t0 = r }
            else { if (r < t0) return false; if (r < t1) t1 = r }
            return true
        }
        return clip(-dx, ax - loX) && clip(dx, hiX - ax) &&
            clip(-dy, ay - loY) && clip(dy, hiY - ay)
    }

    private fun endpointDistance(px: Int, py: Int, x: Int, y: Int): Int {
        val dx = ((px - (x shl 16)).toLong() shr 16)
        val dy = ((py - (y shl 16)).toLong() shr 16)
        if (kotlin.math.abs(dx) > 64 || kotlin.math.abs(dy) > 64) return Int.MAX_VALUE
        return (isqrt(dx * dx + dy * dy) shl 16).toInt()
    }

    private fun segmentsCross(ax: Int, ay: Int, bx: Int, by: Int, lineIndex: Int): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        fun orient(px: Long, py: Long, qx: Long, qy: Long, rx: Long, ry: Long): Long =
            (qx - px) * (ry - py) - (qy - py) * (rx - px)
        val a = orient(ax.toLong(), ay.toLong(), bx.toLong(), by.toLong(), v1.x.toLong() shl 16, v1.y.toLong() shl 16)
        val b = orient(ax.toLong(), ay.toLong(), bx.toLong(), by.toLong(), v2.x.toLong() shl 16, v2.y.toLong() shl 16)
        val c = orient(v1.x.toLong() shl 16, v1.y.toLong() shl 16, v2.x.toLong() shl 16, v2.y.toLong() shl 16, ax.toLong(), ay.toLong())
        val d = orient(v1.x.toLong() shl 16, v1.y.toLong() shl 16, v2.x.toLong() shl 16, v2.y.toLong() shl 16, bx.toLong(), by.toLong())
        return ((a > 0) != (b > 0)) && ((c > 0) != (d > 0))
    }

    /** Linedef indices near a movement segment, via BLOCKMAP if present. */
    private fun linesNear(
        ax: Int, ay: Int, bx: Int, by: Int, padUnits: Int = PLAYER_RADIUS + 1,
    ): List<Int> {
        val blockmap = map.blockmap
        if (blockmap == null || blockmap.lists.isEmpty()) return map.linedefs.indices.toList()
        // D5 round 4: pad by the mover's own radius (large monsters
        // radius 64-128 were missing lines outside player pad).
        val pad = padUnits
        val minX = (minOf(ax, bx) shr 16) - pad; val maxX = (maxOf(ax, bx) shr 16) + pad
        val minY = (minOf(ay, by) shr 16) - pad; val maxY = (maxOf(ay, by) shr 16) + pad
        // D5 round 6: iterate the actual blockmap cells covering
        // the padded box. The old sampler stepped 128 units from
        // an arbitrary min corner, which could skip the cell
        // containing a blocking/trigger line near a cell boundary
        // (first-stuck trace: lines missed at blockmap seams).
        val seen = LinkedHashSet<Int>()
        val colMin = (minX - blockmap.originX) shr 7
        val colMax = (maxX - blockmap.originX) shr 7
        val rowMin = (minY - blockmap.originY) shr 7
        val rowMax = (maxY - blockmap.originY) shr 7
        for (row in rowMin..rowMax) {
            if (row !in 0 until blockmap.rows) continue
            // D5 integration (16 Dec 2026, Glenn-approved survivor
            // pairing): blockmap columns iterate descending
            // (lane-6 bracket). Candidate order within the padded
            // box is load-bearing for slide/contact resolution;
            // paired with the shr remainder-to-second half-step
            // split above it cancels that form's E2M4 regression
            // (PLAYER_ONLY 199/932/77, no per-demo regression).
            for (col in colMax downTo colMin) {
                if (col !in 0 until blockmap.columns) continue
                blockmap.lists.getOrNull(row * blockmap.columns + col)
                    ?.forEach { seen += it }
            }
        }
        return seen.toList()
    }

    fun sectorIndexAt(xRawPos: Int, yRawPos: Int): Int =
        map.sectorIndexAt(xRawPos shr 16, yRawPos shr 16) ?: -1

    /**
     * Where a numbered teleporter lets the traveller out: the first
     * landing pad (thing 14) in a room with that number. A pad that
     * lies exactly on the line between two rooms counts for both:
     * E5M2 has one like that, and every way out of its lava needs it.
     */
    private fun landingPad(tag: Int): Thing? {
        val pads = map.things.filter { it.type == 14 }
        return pads.firstOrNull { pad -> map.sectorIndexAt(pad.x, pad.y)?.let { sectors[it].tag } == tag }
            ?: pads.firstOrNull { pad -> map.sectorsTouching(pad.x, pad.y).any { sectors[it].tag == tag } }
    }

    /**
     * D5 round 6: documented use behavior — a ray along the facing
     * angle, range [USE_RANGE]. The first linedef the ray crosses
     * decides: a use/push special on its front side activates;
     * any other special absorbs the attempt (documented invisible
     * trigger lines cutting use range); a one-sided wall blocks;
     * a two-sided line with no special is passed through. The old
     * model (nearest special within range in the front hemisphere)
     * activated doors through walls and from behind, and missed
     * switches whose midpoint was off-axis.
     */
    private fun tryUse() {
        val dirX = Angles.cos(angle).raw.toLong()
        val dirY = Angles.sin(angle).raw.toLong()
        // Ray/segment hits: (distance raw, line index).
        val hits = mutableListOf<Pair<Long, Int>>()
        for (lineIndex in linesNear(
            xRaw - (USE_RANGE shl 16), yRaw - (USE_RANGE shl 16),
            xRaw + (USE_RANGE shl 16), yRaw + (USE_RANGE shl 16),
        )) {
            val line = map.linedefs[lineIndex]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val sx = ((v2.x - v1.x).toLong()) shl 16
            val sy = ((v2.y - v1.y).toLong()) shl 16
            val qx = ((v1.x.toLong()) shl 16) - xRaw
            val qy = ((v1.y.toLong()) shl 16) - yRaw
            val denom = dirX * sy - dirY * sx // raw^2 scale
            if (denom == 0L) continue
            // t = (q x s)/(dir x s) in raw distance; u = (q x dir)/(dir x s).
            val tNum = qx * sy - qy * sx
            val uNum = qx * dirY - qy * dirX
            // Normalize sign so denom > 0.
            val d = if (denom < 0) -denom else denom
            val tN = if (denom < 0) -tNum else tNum
            val uN = if (denom < 0) -uNum else uNum
            if (tN <= 0 || uN < 0 || uN > d) continue
            // tN/d is the ray distance in map units (dir is unit
            // raw): compare range without dividing.
            if (tN > USE_RANGE.toLong() * d) continue
            hits += (tN / d) to lineIndex
        }
        hits.sortBy { it.first }
        for ((_, lineIndex) in hits) {
            val line = map.linedefs[lineIndex]
            val special = lineSpecials[lineIndex]
            if (special == 0) {
                if (!line.twoSided) return // wall blocks the ray
                continue // open two-sided line: ray passes
            }
            val def = resolveSpecial(special)
            if (def != null &&
                (def.trigger == SpecialTrigger.USE ||
                    def.trigger == SpecialTrigger.PUSH)
            ) {
                // Front side only: player must be on the right of
                // the linedef direction (documented push/use side).
                val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
                val cross = (v2.x - v1.x).toLong() * ((yRaw shr 16) - v1.y) -
                    (v2.y - v1.y).toLong() * ((xRaw shr 16) - v1.x)
                if (cross < 0) activate(lineIndex, def)
            }
            return // first special crossed absorbs the attempt
        }
    }

    private fun activate(
        lineIndex: Int, def: LinedefSpecial, actor: ThingState? = null,
    ) {
        val line = map.linedefs[lineIndex]
        // Vanilla locked doors accept card or skull of the color.
        if (actor == null && def.key != null && def.key !in keysHeld) {
            events += Event.LockedDoor(def.key)
            return
        }
        // Boom generalized locked door with card/skull split (M8-7):
        // lock kinds 1-3 need the card, 4-6 the skull, unless the
        // skull-equals-card bit makes either kind count. 0 = any key,
        // 7 = all keys (all colors, or all six when split).
        val lockKind = def.boom?.lockKind ?: -1
        if (actor == null && boomActive && lockKind >= 0) {
            val skEqualsCk = def.boom?.skullEqualsCard != false
            fun has(color: KeyColor, kind: KeyKind): Boolean =
                if (skEqualsCk) color in keysHeld
                else (color to kind) in keyKindsHeld
            val ok = when (lockKind) {
                0 -> keysHeld.isNotEmpty()
                1 -> has(KeyColor.RED, KeyKind.CARD)
                2 -> has(KeyColor.BLUE, KeyKind.CARD)
                3 -> has(KeyColor.YELLOW, KeyKind.CARD)
                4 -> has(KeyColor.RED, KeyKind.SKULL)
                5 -> has(KeyColor.BLUE, KeyKind.SKULL)
                6 -> has(KeyColor.YELLOW, KeyKind.SKULL)
                else -> KeyColor.entries.all {
                    has(it, KeyKind.CARD) && has(it, KeyKind.SKULL)
                }
            }
            if (!ok) {
                val needed = when (lockKind) {
                    1, 4 -> KeyColor.RED
                    3, 6 -> KeyColor.YELLOW
                    else -> KeyColor.BLUE
                }
                events += Event.LockedDoor(needed)
                return
            }
        }
        val targets: List<Int> = if (def.tagged) {
            if (line.tag == 0) emptyList()
            else sectors.indices.filter { sectors[it].tag == line.tag }
        } else {
            val back = if (line.side1 >= 0) sides[line.side1].sector else sides[line.side0].sector
            listOf(back)
        }
        var acted = false
        when (def.kind) {
            SpecialKind.DOOR -> for (sector in targets) { startDoor(sector, def); acted = true }
            SpecialKind.LIFT -> for (sector in targets) { startLift(sector, def); acted = true }
            SpecialKind.FLOOR_MOVE -> for (sector in targets) {
                if (def.amount == Markers.PERPETUAL) {
                    startMovingFloor(sector, def)
                    acted = true
                    continue
                }
                val target = moveTarget(sector, def, ceiling = false)
                applyChangeMode(lineIndex, sector, def, ceiling = false, targetRaw = target)
                if (instantOpposite(def, sectors[sector].floorRaw, target)) {
                    sectors[sector].floorRaw = target
                } else {
                    addMover(Mover(sector, false, target, def.speedRaw, def.waitTics,
                        if (def.waitTics >= 0) sectors[sector].floorRaw else null,
                        crush = def.boom?.crush == true,
                        silent = def.boom?.silent == true))
                }
                acted = true
            }
            SpecialKind.CEILING_MOVE -> for (sector in targets) {
                val target = moveTarget(sector, def, ceiling = true)
                applyChangeMode(lineIndex, sector, def, ceiling = true)
                if (instantOpposite(def, sectors[sector].ceilRaw, target)) {
                    sectors[sector].ceilRaw = target
                } else {
                    addMover(Mover(sector, true, target, def.speedRaw, def.waitTics,
                        if (def.waitTics >= 0) sectors[sector].ceilRaw else null,
                        crush = def.boom?.crush == true,
                        silent = def.boom?.silent == true))
                }
                acted = true
            }
            SpecialKind.STAIRS -> for (sector in targets) {
                startStairs(lineIndex, sector, def)
                acted = true
            }
            SpecialKind.ELEVATOR -> for (sector in targets) {
                startElevator(sector, def)
                acted = true
            }
            SpecialKind.DONUT -> for (sector in targets) {
                startDonut(sector, def)
                acted = true
            }
            SpecialKind.TEXTURE_CHANGE -> for (sector in targets) {
                applyChangeMode(lineIndex, sector, def, ceiling = false, force = true)
                acted = true
            }
            SpecialKind.TOGGLE_FLOOR -> for (sector in targets) {
                val state = sectors[sector]
                state.floorRaw = if (state.floorRaw < state.ceilRaw) state.ceilRaw
                    else neighborSectors(sector).minOfOrNull { sectors[it].floorRaw }
                        ?: state.floorRaw
                acted = true
            }
            SpecialKind.LIFT_STOP -> {
                movers.removeAll { !it.ceiling && it.sector in targets }
                acted = true
            }
            SpecialKind.TELEPORT_SILENT -> {
                val dest = landingPad(line.tag)
                if (dest != null) {
                    if (actor != null) {
                        // Monster silent teleport (M8-7 routing).
                        actor.xRaw = dest.x shl 16; actor.yRaw = dest.y shl 16
                        actor.zRaw = sectors.getOrNull(
                            sectorIndexAt(actor.xRaw, actor.yRaw))?.floorRaw ?: actor.zRaw
                    } else {
                        xRaw = dest.x shl 16; yRaw = dest.y shl 16
                        // Preserve angle/momentum; no fog/sound event.
                        zRaw = sectors.getOrNull(playerSector)?.floorRaw ?: zRaw
                    }
                    acted = true
                }
            }
            SpecialKind.TELEPORT_LINE -> {
                acted = teleportLine(lineIndex, def, actor)
            }
            SpecialKind.STATIC_TRANSFER, SpecialKind.STATIC_SCROLL,
            SpecialKind.STATIC_PUSHER, SpecialKind.SKY_TRANSFER,
            SpecialKind.TRANSLUCENT -> Unit // applied at map load
            SpecialKind.CRUSHER -> {
                if (def.amount == Markers.STOP) {
                    movers.removeAll { it.repeat && it.ceiling && it.sector in targets }
                } else for (sector in targets) {
                    // A crusher that is already running keeps running: a
                    // second start line must not take the height it
                    // happens to be at as its new top. One that was
                    // stopped halfway goes back up to its own top.
                    if (movers.any { it.sector == sector && it.ceiling && it.repeat }) continue
                    // Boom restart returns to its own top; vanilla
                    // keeps the height it was stopped at.
                    val top = if (boomActive) maxOf(
                        sectors[sector].ceilRaw,
                        map.sectors[sector].ceilingHeight shl 16)
                    else sectors[sector].ceilRaw
                    addMover(Mover(sector, true, sectors[sector].floorRaw + (8 shl 16),
                        def.speedRaw, 0, top, repeat = true,
                        crush = true, silent = def.boom?.silent == true))
                }
                acted = true
            }
            SpecialKind.TELEPORT -> {
                val dest = landingPad(line.tag)
                if (dest != null) {
                    if (actor != null) {
                        actor.xRaw = dest.x shl 16; actor.yRaw = dest.y shl 16
                        actor.angleDegrees = dest.angle
                        actor.momXRaw = 0; actor.momYRaw = 0; actor.momZRaw = 0
                        actor.zRaw = sectors.getOrNull(
                            sectorIndexAt(actor.xRaw, actor.yRaw))?.floorRaw ?: actor.zRaw
                    } else {
                        xRaw = dest.x shl 16; yRaw = dest.y shl 16
                        angle = Angles.fromDegrees(dest.angle.toDouble())
                        momXRaw = 0; momYRaw = 0; momZRaw = 0
                        zRaw = sectors.getOrNull(playerSector)?.floorRaw ?: zRaw
                        events += Event.Teleported
                    }
                    acted = true
                }
            }
            SpecialKind.EXIT_NORMAL, SpecialKind.EXIT_SECRET -> {
                if (actor != null) return
                levelComplete = true
                secretExit = def.kind == SpecialKind.EXIT_SECRET
                events += Event.LevelComplete(secretExit)
                acted = true
            }
            SpecialKind.LIGHT_SET -> for (sector in targets) {
                if (def.amount == -3) {
                    // Boom light blink start: set lighting code 17,
                    // preserving generalized damage/secret/etc bits.
                    val state = sectors[sector]
                    state.special = if (boomActive &&
                        BoomSectorSpecial.isGeneralized(state.special)
                    ) (state.special and 0x1F.inv()) or 17 else 17
                } else {
                    sectors[sector].light = when (def.amount) {
                        -1 -> neighborLights(sector).maxOrNull() ?: sectors[sector].baseLight
                        -2 -> neighborLights(sector).minOrNull() ?: sectors[sector].baseLight
                        else -> def.amount
                    }
                }
                acted = true
            }
            SpecialKind.SCROLL, SpecialKind.NONE -> Unit
            // ---- M9 ID24 interactive kinds (player-triggered) ----
            SpecialKind.MUSIC_CHANGE -> {
                if (actor != null) return
                id24StatePresent = true
                val lump = musicNameFor(lineIndex)
                when (def.amount) {
                    0 -> if (lump != null) { // loop if defined
                        currentMusicLump = lump; currentMusicLoop = true
                        events += Event.MusicChange(lump, true, false)
                    }
                    1 -> if (lump != null) { // play once
                        currentMusicLump = lump; currentMusicLoop = false
                        events += Event.MusicChange(lump, false, false)
                    }
                    2 -> { // loop or reset to default
                        if (lump != null) {
                            currentMusicLump = lump; currentMusicLoop = true
                            events += Event.MusicChange(lump, true, false)
                        } else {
                            currentMusicLump = umapInfo?.music ?: defaultMusicLump
                            currentMusicLoop = true
                            events += Event.MusicChange(
                                currentMusicLump, true, true)
                        }
                    }
                    else -> { // once or reset to default
                        if (lump != null) {
                            currentMusicLump = lump; currentMusicLoop = false
                            events += Event.MusicChange(lump, false, false)
                        } else {
                            currentMusicLump = umapInfo?.music ?: defaultMusicLump
                            currentMusicLoop = true
                            events += Event.MusicChange(
                                currentMusicLump, true, true)
                        }
                    }
                }
                acted = true
            }
            SpecialKind.EXIT_RESET -> {
                if (actor != null) return
                id24StatePresent = true
                levelComplete = true
                secretExit = def.amount == 1
                resetInventoryOnExit = true
                events += Event.LevelComplete(secretExit)
                acted = true
            }
            SpecialKind.SECTOR_TINT -> {
                if (def.amount == 1) {
                    id24StatePresent = true
                    val name = tintNameFor(lineIndex)
                    for (sector in targets) {
                        sectors[sector].colormapName = name
                        acted = true
                    }
                }
            }
            SpecialKind.FLOOR_CEIL_TRANSFORM,
            SpecialKind.SCROLL_BOTH_SIDES -> Unit // statics at map load
        }
        if (acted) {
            events += Event.SpecialActivated(lineIndex, def.number)
            swapSwitchTexture(lineIndex, def.repeatable)
            if (!def.repeatable) lineSpecials[lineIndex] = 0
        }
    }

    private fun instantOpposite(def: LinedefSpecial, current: Int, target: Int): Boolean {
        val boom = def.boom ?: return false
        if (!boomActive || !boom.instantIfOpposite) return false
        return if (boom.directionUp) target < current else target > current
    }

    /** Texture/type change from model sector (Boom generalized change
     *  field + texture-change types). Applied at activation (labeled
     *  approximation of completion-time change). */
    private fun applyChangeMode(
        lineIndex: Int, sector: Int, def: LinedefSpecial,
        ceiling: Boolean, force: Boolean = false, targetRaw: Int? = null,
    ) {
        val boom = def.boom ?: return
        if (boom.boom && !boomActive) return
        val mode = if (force) maxOf(boom.changeMode, 3) else boom.changeMode
        if (mode == 0) return
        val line = map.linedefs[lineIndex]
        val model = when {
            // Numeric model (documented): the sector across the
            // lowest-numbered two-sided line whose floor lies at the
            // height this one goes to. None there, no change.
            boom.numericModel && !boom.boom ->
                neighborSectors(sector).firstOrNull { sectors[it].floorRaw == targetRaw }
            // Boom types: approximated by first neighbor (labeled).
            boom.numericModel -> neighborSectors(sector).minOrNull()
            else -> sides.getOrNull(line.side0)?.sector
        } ?: return
        val state = sectors[sector]
        val modelState = sectors[model]
        // Every change takes the picture; what differs is the type
        // (documented): 1 clears it, 2 leaves it, 3 copies it too.
        if (ceiling) state.ceilFlat = modelState.ceilFlat
        else state.floorFlat = modelState.floorFlat
        if (mode == 1) state.special = 0
        if (mode == 3) state.special = modelState.special
    }

    /** Stairs (vanilla 7/8/100/127 and Boom generalized/extended):
     *  chain through adjacent sectors sharing the first step's
     *  floor texture (Boom ignore-texture lifts that), each step
     *  rising [def.amount] more than the previous; repeatable Boom
     *  stairs alternate direction (documented). Vanilla types
     *  previously raised only the tagged sector, leaving flights
     *  whose exit sits up the chain (E1M3 special 8) unfinishable
     *  outside generalized specials. */
    private fun startStairs(lineIndex: Int, sector: Int, def: LinedefSpecial) {
        // A step that is already on its way belongs to the flight that
        // moved it (documented: a sector that is moving is passed
        // over). E2M4 numbers every second step of a flight, so
        // without this each of them would start the flight again and
        // leave it upside down.
        fun moving(s: Int) = movers.any { it.sector == s && !it.ceiling }
        if (moving(sector)) return
        var amount = def.amount
        if (boomActive && def.boom != null && def.repeatable) {
            val dir = stairsDirection[lineIndex] ?: 1
            amount *= dir
            stairsDirection[lineIndex] = -dir
        }
        val baseFlat = sectors[sector].floorFlat
        val visited = mutableSetOf(sector)
        // The next step is the room behind a line whose front side
        // faces this step (documented), and there is only one. A room
        // that faces the step from its own side is not part of the
        // flight: on E3M3 that is the room the player stands in, and
        // raising it leaves 48 units of headroom.
        var current = sector
        var stepIndex = 0
        // Every step goes to the height of the step before it plus one
        // more (documented), wherever its own floor lay. The room at
        // the top of E4M8's flight lies 96 units above the foot
        // already: measured from its own floor it would rise another
        // 96 and shut the only way to the last yard. A step that has
        // to go against the flight's direction gets there at once
        // (documented).
        val foot = sectors[sector].floorRaw
        while (stepIndex < 64) {
            val goal = foot + (amount * (stepIndex + 1) shl 16)
            val way = goal - sectors[current].floorRaw
            addMover(Mover(current, false, goal,
                if (way > 0 == amount > 0) def.speedRaw else maxOf(kotlin.math.abs(way), 1),
                -1, null, crush = def.boom?.crush == true))
            val from = current
            current = map.linedefs.firstNotNullOfOrNull { l ->
                if (l.side1 < 0 || sides[l.side0].sector != from) return@firstNotNullOfOrNull null
                sides[l.side1].sector.takeIf { next ->
                    next !in visited && !moving(next) &&
                        (def.boom?.ignoreTexture == true || sectors[next].floorFlat == baseFlat)
                }
            } ?: break
            visited += current
            stepIndex++
        }
    }

    /** Boom elevator: floor and ceiling move together to a neighbor
     *  floor height (higher/lower/current per type). */
    private fun startElevator(sector: Int, def: LinedefSpecial) {
        val state = sectors[sector]
        val neighborFloors = neighborSectors(sector).map { sectors[it].floorRaw }
        val targetFloor = when (def.boom?.elevatorTarget ?: 0) {
            0 -> neighborFloors.filter { it > state.floorRaw }.minOrNull()
            1 -> neighborFloors.filter { it < state.floorRaw }.maxOrNull()
            else -> neighborFloors.minByOrNull { kotlin.math.abs(it - state.floorRaw) }
        } ?: return
        val delta = targetFloor - state.floorRaw
        if (delta == 0) return
        addMover(Mover(sector, false, targetFloor, def.speedRaw, -1, null))
        addMover(Mover(sector, true, state.ceilRaw + delta, def.speedRaw, -1, null))
        events += Event.PlatformMoving(sector)
    }

    /** Boom donut raise (approximation): tagged pillar sector floor
     *  moves to lowest neighbor floor with neighbor texture/type;
     *  surrounding sectors move to that height too. */
    private fun startDonut(sector: Int, def: LinedefSpecial) {
        val neighbors = neighborSectors(sector)
        val lowest = neighbors.minByOrNull { sectors[it].floorRaw } ?: return
        val target = sectors[lowest].floorRaw
        sectors[sector].floorFlat = sectors[lowest].floorFlat
        sectors[sector].special = sectors[lowest].special
        addMover(Mover(sector, false, target, def.speedRaw, -1, null))
        for (neighbor in neighbors) {
            if (sectors[neighbor].floorRaw != target) {
                addMover(Mover(neighbor, false, target, def.speedRaw, -1, null))
            }
        }
    }

    /** Boom line teleport: exit at the other same-tag teleport line,
     *  preserving relative position/orientation/momentum (reversed
     *  variant flips). Silent: no fog/sound event. */
    private fun teleportLine(
        lineIndex: Int, def: LinedefSpecial, actor: ThingState? = null,
    ): Boolean {
        val line = map.linedefs[lineIndex]
        val exitIndex = map.linedefs.indices.firstOrNull { other ->
            other != lineIndex && map.linedefs[other].tag == line.tag &&
                resolveSpecial(lineSpecials[other])?.kind == SpecialKind.TELEPORT_LINE
        } ?: return false
        val exit = map.linedefs[exitIndex]
        val a1 = map.vertexes[line.v1]; val a2 = map.vertexes[line.v2]
        val b1 = map.vertexes[exit.v1]; val b2 = map.vertexes[exit.v2]
        val ax = (a2.x - a1.x).toLong(); val ay = (a2.y - a1.y).toLong()
        val bx = (b2.x - b1.x).toLong(); val by = (b2.y - b1.y).toLong()
        val aLen2 = ax * ax + ay * ay
        if (aLen2 == 0L) return false
        val srcX = actor?.xRaw ?: xRaw
        val srcY = actor?.yRaw ?: yRaw
        val relX = (srcX shr 16) - a1.x.toLong()
        val relY = (srcY shr 16) - a1.y.toLong()
        // Along/perpendicular fractions in fixed point.
        val along = (relX * ax + relY * ay) * 65536 / aLen2
        val perp = (relX * -ay + relY * ax) * 65536 / aLen2
        val sign = if (def.boom?.reversed == true) -1L else 1L
        // Emerge on the opposite side of the exit line (portal
        // shape): perpendicular offset mirrors (M8-7 fix; M7 had
        // same-side emergence, untested).
        val exitX = b1.x + (bx * along / 65536) - (-by * perp * sign / 65536)
        val exitY = b1.y + (by * along / 65536) - (bx * perp * sign / 65536)
        // Rotate angle + momentum by exit-entry orientation delta.
        val entryAngle = Math.atan2(ay.toDouble(), ax.toDouble())
        val exitAngle = Math.atan2(by.toDouble(), bx.toDouble())
        val deltaDeg = Math.toDegrees(exitAngle - entryAngle) +
            if (def.boom?.reversed == true) 180.0 else 0.0
        val cos = kotlin.math.cos(Math.toRadians(deltaDeg))
        val sin = kotlin.math.sin(Math.toRadians(deltaDeg))
        if (actor != null) {
            actor.angleDegrees =
                ((actor.angleDegrees + deltaDeg.toInt()) % 360 + 360) % 360
            val momX = actor.momXRaw; val momY = actor.momYRaw
            actor.momXRaw = (momX * cos - momY * sin).toInt()
            actor.momYRaw = (momX * sin + momY * cos).toInt()
            actor.xRaw = (exitX shl 16).toInt(); actor.yRaw = (exitY shl 16).toInt()
            actor.zRaw = sectors.getOrNull(
                sectorIndexAt(actor.xRaw, actor.yRaw))?.floorRaw ?: actor.zRaw
        } else {
            angle += Angles.fromDegrees(deltaDeg)
            val momX = momXRaw; val momY = momYRaw
            momXRaw = (momX * cos - momY * sin).toInt()
            momYRaw = (momX * sin + momY * cos).toInt()
            xRaw = (exitX shl 16).toInt(); yRaw = (exitY shl 16).toInt()
            zRaw = sectors.getOrNull(playerSector)?.floorRaw ?: zRaw
        }
        if (def.boom?.silent != true) events += Event.Teleported
        return true
    }

    private fun startDoor(sector: Int, def: LinedefSpecial) {
        val state = sectors[sector]
        val lowestNeighborCeil = neighborSectors(sector)
            .minOfOrNull { sectors[it].ceilRaw } ?: state.ceilRaw
        val openTarget = lowestNeighborCeil - (4 shl 16)
        // Boom generalized door kinds: 2 close-delay-open,
        // 3 close-stay (1 open-stay = waitTics -1 shape below).
        val doorKind = if (boomActive) def.boom?.doorKind ?: 0 else 0
        if (doorKind == 2 || doorKind == 3) {
            addMover(Mover(sector, true, state.floorRaw, def.speedRaw,
                if (doorKind == 2) def.waitTics else -1,
                if (doorKind == 2) openTarget else null, isDoor = true))
            events += Event.DoorMoving(sector, opening = false,
                blaze = def.speedRaw >= (4 shl 16))
            return
        }
        if (def.kind == SpecialKind.DOOR && def.amount == LinedefSpecial.CLOSE_WAIT_OPEN) {
            // Specials 16 and 76: shut, stay shut for 30 s, then
            // reopen to lowest-neighbor-ceiling - 4 (vanilla door
            // target, same as Boom close-delay-open above). A
            // door that is already moving is left to finish.
            if (movers.any { it.sector == sector && it.ceiling }) return
            if (state.ceilRaw <= state.floorRaw) return
            addMover(Mover(sector, true, state.floorRaw, def.speedRaw,
                def.waitTics, openTarget, isDoor = true,
                closeWaitOpen = true))
            events += Event.DoorMoving(sector, opening = false, blaze = false)
            return
        }
        val existing = movers.firstOrNull { it.sector == sector && it.ceiling }
        if (existing != null) {
            // Re-trigger while moving: reopen (documented door behavior).
            existing.targetRaw = openTarget
            existing.waiting = 0
            existing.waitTics = def.waitTics
            existing.returnRaw = if (def.waitTics >= 0) state.floorRaw else null
            events += Event.DoorMoving(sector, opening = true, blaze = def.speedRaw >= (4 shl 16))
            return
        }
        if (def.waitTics < 0 && state.ceilRaw >= openTarget) return // already open, stays
        addMover(Mover(sector, true, openTarget, def.speedRaw, def.waitTics,
            if (def.waitTics >= 0) state.floorRaw else null, isDoor = true))
        events += Event.DoorMoving(sector, opening = true, blaze = def.speedRaw >= (4 shl 16))
    }

    private fun startLift(sector: Int, def: LinedefSpecial) {
        val state = sectors[sector]
        if (movers.any { it.sector == sector && !it.ceiling }) return
        val neighbors = neighborSectors(sector).map { sectors[it] }
        val lowestNeighborFloor = neighbors.minOfOrNull { it.floorRaw } ?: state.floorRaw
        val highestNeighborFloor = neighbors.maxOfOrNull { it.floorRaw } ?: state.floorRaw
        val wait = if (def.waitTics >= 0) def.waitTics else 105
        when (if (boomActive) def.boom?.staticKind else "") {
            "liftPerpetual" -> addMover(Mover(sector, false, lowestNeighborFloor,
                def.speedRaw, wait, highestNeighborFloor, repeat = true))
            "liftNextLower" -> {
                val nextLower = neighbors.map { it.floorRaw }
                    .filter { it < state.floorRaw }.maxOrNull() ?: state.floorRaw
                addMover(Mover(sector, false, nextLower, def.speedRaw, wait, state.floorRaw))
            }
            "liftToCeiling" -> {
                val lowestCeil = neighbors.minOfOrNull { it.ceilRaw } ?: state.ceilRaw
                addMover(Mover(sector, false, lowestCeil, def.speedRaw, wait, state.floorRaw))
            }
            else -> addMover(Mover(sector, false, lowestNeighborFloor, def.speedRaw,
                wait, state.floorRaw))
        }
        events += Event.PlatformMoving(sector)
    }

    /** Specials 53 and 87 (documented): the floor runs up and down for
     *  good between the lowest and the highest floor around it, its own
     *  included, and rests at both ends. Starting it while it runs
     *  changes nothing; 54 and 89 stop it where it is, and starting it
     *  after that carries on. Which way it sets off is not documented:
     *  down first, own choice. */
    private fun startMovingFloor(sector: Int, def: LinedefSpecial) {
        if (movers.any { it.sector == sector && !it.ceiling }) return
        val floors = (neighborSectors(sector) + sector).map { sectors[it].floorRaw }
        val low = floors.min(); val high = floors.max()
        if (low == high) return
        val down = sectors[sector].floorRaw > low
        addMover(Mover(sector, false, if (down) low else high, def.speedRaw,
            def.waitTics, if (down) high else low, repeat = true))
        events += Event.PlatformMoving(sector)
    }

    private fun moveTarget(sector: Int, def: LinedefSpecial, ceiling: Boolean): Int {
        val state = sectors[sector]
        val neighbors = neighborSectors(sector).map { sectors[it] }
        if (boomActive) {
            when (def.boom?.staticKind) {
                "floorToOwnCeiling" -> return state.ceilRaw
                "ceilingToOwnFloor" -> return state.floorRaw
                "ceilingAboveOwnFloor" -> return state.floorRaw + (def.amount shl 16)
                "floorNextLower" -> return neighbors.map { it.floorRaw }
                    .filter { it < state.floorRaw }.maxOrNull() ?: state.floorRaw
                "ceilingNextNeighbor" -> return neighbors.map { it.ceilRaw }
                    .filter { it > state.ceilRaw }.minOrNull() ?: state.ceilRaw
            }
        }
        return when (def.target) {
            MoveTarget.LOWEST_NEIGHBOR_FLOOR ->
                (neighbors.minOfOrNull { it.floorRaw } ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.HIGHEST_NEIGHBOR_FLOOR ->
                (neighbors.maxOfOrNull { it.floorRaw } ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.NEXT_HIGHER_FLOOR ->
                (neighbors.map { it.floorRaw }.filter { it > state.floorRaw }.minOrNull()
                    ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.LOWEST_NEIGHBOR_CEILING ->
                (neighbors.minOfOrNull { it.ceilRaw } ?: state.ceilRaw) + (def.amount shl 16)
            MoveTarget.HIGHEST_NEIGHBOR_CEILING ->
                (neighbors.maxOfOrNull { it.ceilRaw } ?: state.ceilRaw) + (def.amount shl 16)
            MoveTarget.FLOOR_PLUS -> state.floorRaw + (def.amount shl 16)
            MoveTarget.CEILING_MINUS -> state.ceilRaw - (def.amount shl 16)
            MoveTarget.ABOVE_HIGHEST_FLOOR ->
                (neighbors.maxOfOrNull { it.floorRaw } ?: state.floorRaw) + (def.amount shl 16)
            MoveTarget.BELOW_LOWEST_CEILING ->
                (neighbors.minOfOrNull { it.ceilRaw } ?: state.ceilRaw) - (def.amount shl 16)
            MoveTarget.SHORTEST_LOWER_TEXTURE -> state.floorRaw + (def.amount shl 16)
        }
    }

    // D5 round 6: cached adjacency (same semantics as
    // MapData.neighborSectors; was a full linedef scan per sector
    // per tic in the light update).
    private fun neighborSectors(sector: Int): List<Int> =
        if (sector in sectors.indices)
            sectorAdjacency[sector].map { it.first }
                .filter { it != sector }.distinct()
        else emptyList()

    private val sectorCenters = HashMap<Int, Pair<Double, Double>?>()
    /** Vertex centroid of a sector in map units (cosmetic audio
     *  positioning for door/platform sounds; labeled approximation). */
    fun sectorCenterUnits(sector: Int): Pair<Double, Double>? =
        sectorCenters.getOrPut(sector) {
            var sx = 0.0; var sy = 0.0; var n = 0
            for (line in map.linedefs) {
                val touches = listOf(line.side0, line.side1).any { side ->
                    side >= 0 && map.sidedefs.getOrNull(side)?.sector == sector
                }
                if (!touches) continue
                for (v in listOf(line.v1, line.v2)) {
                    map.vertexes.getOrNull(v)?.let { sx += it.x; sy += it.y; n++ }
                }
            }
            if (n == 0) null else (sx / n) to (sy / n)
        }
    private fun neighborLights(sector: Int): List<Int> =
        neighborSectors(sector).map { sectors[it].baseLight }

    private fun addMover(mover: Mover) {
        movers.removeAll { it.sector == mover.sector && it.ceiling == mover.ceiling }
        movers += mover
    }

    private fun updateMovers() {
        val iterator = movers.iterator()
        while (iterator.hasNext()) {
            val mover = iterator.next()
            val state = sectors[mover.sector]
            if (mover.waiting > 0) {
                mover.waiting--
                if (mover.waiting == 0) {
                    val back = mover.returnRaw
                    if (back == null) iterator.remove()
                    else {
                        mover.returnRaw = if (mover.repeat) mover.targetRaw else null
                        val wasTarget = mover.targetRaw
                        mover.targetRaw = back
                        if (!mover.repeat) mover.waitTics = -1
                        if (mover.isDoor) events += Event.DoorMoving(
                            mover.sector, opening = back > wasTarget,
                            blaze = mover.speedRaw >= (4 shl 16))
                        else if (!mover.ceiling) events += Event.PlatformMoving(mover.sector)
                    }
                }
                continue
            }
            val current = if (mover.ceiling) state.ceilRaw else state.floorRaw
            val delta = mover.targetRaw - current
            if (delta == 0) {
                if (mover.waitTics > 0) mover.waiting = mover.waitTics
                else if (mover.returnRaw != null) mover.waiting = 1
                else iterator.remove()
                continue
            }
            val step = delta.coerceIn(-mover.speedRaw, mover.speedRaw)
            val next = current + step
            // A closing door reopens on the player instead of crushing (M2).
            // Any part of the player counts (documented): one shut on a
            // shoulder holds the player there, since no step out of the
            // doorway has headroom until the whole body is clear of it.
            if (mover.isDoor && step < 0 && playerIn(mover.sector) &&
                next - zRaw < PLAYER_HEIGHT shl 16
            ) {
                val back = mover.returnRaw
                if (mover.closeWaitOpen && back != null &&
                    back > state.ceilRaw) {
                    // It was going to open again anyway: open now and
                    // stay open, so the player is never shut in.
                    mover.targetRaw = back
                    mover.returnRaw = null
                    mover.waitTics = -1
                    events += Event.DoorMoving(mover.sector, opening = true,
                        blaze = mover.speedRaw >= (4 shl 16))
                    continue
                }
                val lowestNeighborCeil = neighborSectors(mover.sector)
                    .minOfOrNull { sectors[it].ceilRaw } ?: state.ceilRaw
                mover.targetRaw = lowestNeighborCeil - (4 shl 16)
                mover.waitTics = 150
                mover.returnRaw = state.floorRaw
                events += Event.DoorMoving(mover.sector, opening = true,
                    blaze = mover.speedRaw >= (4 shl 16))
                continue
            }
            // Any other ceiling that does not crush waits above the player,
            // and a floor that does not crush waits below the point where
            // the player no longer fits. A body half on a lift counts, with
            // the lower ceiling it reaches under: shut in there, no step out
            // has headroom.
            if (!mover.isDoor && !mover.crush && playerIn(mover.sector)) {
                if (mover.ceiling && step < 0 && next - zRaw < PLAYER_HEIGHT shl 16) continue
                if (!mover.ceiling && step > 0 && next > zRaw) {
                    val room = bboxFloorCeil(xRaw, yRaw)
                    if (room != null && room.second - next < PLAYER_HEIGHT shl 16 &&
                        room.second - room.first >= PLAYER_HEIGHT shl 16) continue
                }
            }
            if (mover.ceiling) state.ceilRaw = next else {
                state.floorRaw = next
                carryItems(mover.sector, current, next)
            }
            // Boom/vanilla crusher damage (basic): occupants under a
            // crushing ceiling take periodic damage.
            if (mover.crush && mover.ceiling && tic % 4 == 0 &&
                state.ceilRaw - state.floorRaw < PLAYER_HEIGHT shl 16
            ) {
                if (playerSector == mover.sector) damagePlayer(10, -1)
                // A copy: a crushed zombie drops its gun, which adds to
                // the list while it is being read.
                for (thing in things.toList()) {
                    if (thing.isMonster && thing.alive &&
                        sectorIndexAt(thing.xRaw, thing.yRaw) == mover.sector
                    ) damageThing(thing, 10, -1)
                }
            }
        }
    }

    /** Whether any part of the player stands in this sector. */
    private fun playerIn(sector: Int): Boolean = playerSector == sector ||
        linesNear(xRaw, yRaw, xRaw, yRaw, PLAYER_RADIUS + 1).any { i ->
            val line = map.linedefs[i]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            line.twoSided && (sides[line.side0].sector == sector || sides[line.side1].sector == sector) &&
                segmentHitsBox(xRaw, yRaw, PLAYER_RADIUS shl 16, v1.x, v1.y, v2.x, v2.y)
        }

    /** Keys, ammo and other pickups that lie on a moving floor go up
     *  and down with it. Without this a key on a pedestal stays in the
     *  air when the pedestal sinks (E2M7's red key) and is out of
     *  reach. By the floor under the item's middle, as at level start. */
    private fun carryItems(sector: Int, fromRaw: Int, toRaw: Int) {
        for (thing in things) {
            if (thing.zRaw != fromRaw || thing.phase == ThingPhase.REMOVED) continue
            val kind = thing.definition?.pickupKind ?: continue
            if (kind == PickupKind.NONE) continue
            if (sectorIndexAt(thing.xRaw, thing.yRaw) == sector) thing.zRaw = toRaw
        }
    }

    private fun updateVertical() {
        val (floorRaw, ceilRaw) = bboxFloorCeil(xRaw, yRaw) ?: return
        if (zRaw > floorRaw) {
            // D5r15 experiment, reverted: z-move before gravity
            // worsened PLAYER_ONLY (sectors 166->164, stuck +237).
            momZRaw -= GRAVITY_RAW
            zRaw += momZRaw
            if (zRaw <= floorRaw) {
                zRaw = floorRaw; momZRaw = 0; onGround = true
            } else onGround = false
        } else {
            zRaw = floorRaw; momZRaw = 0; onGround = true
        }
        val maxZ = ceilRaw - (PLAYER_HEIGHT shl 16)
        if (zRaw > maxZ && ceilRaw - floorRaw >= PLAYER_HEIGHT shl 16) zRaw = maxZ
    }

    private fun updateSectorLights() {
        for ((index, state) in sectors.withIndex()) {
            val lighting = if (boomActive &&
                BoomSectorSpecial.isGeneralized(state.special)
            ) BoomSectorSpecial.decode(state.special).lighting else state.special
            // Documented: light effects alternate between the sector
            // level and the darkest adjacent sector (D5 round 4;
            // was baseLight/2 for strobe/glow).
            val minNeighbor = neighborSectors(index)
                .minOfOrNull { sectors[it].baseLight } ?: state.baseLight
            val dark = minOf(state.baseLight, minNeighbor)
            state.light = when (lighting) {
                // Fire flicker: every 4 tics, random 16-steps between
                // base and darkest neighbor + 16, playsim RNG in
                // sector order (documented; round 3).
                17 -> if (tic % 4 == 0) {
                    val floorLight = minOf(state.baseLight, minNeighbor + 16)
                    maxOf(floorLight,
                        state.baseLight - (rngPlaysim.nextByte() and 3) * 16)
                } else state.light
                // Random blink: briefly drops to darkest neighbor.
                // Exact probability undocumented in allowed sources;
                // 4-tic cadence + draw kept, shape labeled approx.
                1 -> if (tic % 4 == 0) {
                    if (rngPlaysim.nextByte() and 3 == 0) dark else state.baseLight
                } else state.light
                // Fast strobe (2, 4 = +damage, 13 synchronized):
                // dark, flashing bright every 15 tics (documented).
                // Slow strobe (3, 12 synchronized): every 35 tics.
                // Unsynchronized initial phase undocumented in
                // allowed sources; deterministic phase labeled.
                2, 4, 13 -> if (tic % 15 == 0) state.baseLight else dark
                3, 12 -> if (tic % 35 == 0) state.baseLight else dark
                // Glow: oscillates base <-> darkest neighbor.
                8 -> {
                    val phase = tic % 70
                    val tri = if (phase < 35) phase else 70 - phase
                    dark + (state.baseLight - dark) * tri / 35
                }
                else -> state.light
            }
        }
    }

    /** Pending repeatable-switch texture reverts (Round7 lane06):
     *  (sideIndex, slot 0=upper/1=lower/2=middle, revertTic). The
     *  on-name is whatever the slot holds at revert time; the
     *  off-name resolves through registries.boomLumps then, so a
     *  slot re-textured by another system is left alone. */
    private val switchReverts = mutableListOf<Triple<Int, Int, Int>>()

    private fun updateAnimation() {
        val frame = tic / 8 // documented ~8 tics per animation frame
        // Boom ANIMATED sequences (lane06) take precedence over the
        // hardcoded vanilla table for names they cover; kind is
        // enforced (texture sequences never rewrite flats and vice
        // versa). Inert unless boomActive, so strict/vanilla-compat
        // animation is bit-identical with or without the lump.
        val lump = if (boomActive) registries.boomLumps else null
        for (state in sectors) {
            state.floorFlat = lump?.flatSequences?.get(state.floorFlat.uppercase())
                ?.frameAt(tic) ?: animatedName(state.floorFlat, frame)
            state.ceilFlat = lump?.flatSequences?.get(state.ceilFlat.uppercase())
                ?.frameAt(tic) ?: animatedName(state.ceilFlat, frame)
        }
        for (side in sides) {
            side.upper = lump?.textureSequences?.get(side.upper.uppercase())
                ?.frameAt(tic) ?: animatedName(side.upper, frame)
            side.lower = lump?.textureSequences?.get(side.lower.uppercase())
                ?.frameAt(tic) ?: animatedName(side.lower, frame)
            side.middle = lump?.textureSequences?.get(side.middle.uppercase())
                ?.frameAt(tic) ?: animatedName(side.middle, frame)
        }
        updateSwitchReverts()
        for (lineIndex in scrollLines) {
            val line = map.linedefs[lineIndex]
            sides[line.side0].xOffset -= 1
            if (line.side1 >= 0) sides[line.side1].xOffset -= 1
        }
    }

    private fun animatedName(name: String, frame: Int): String {
        val sequence = Markers.ANIMATIONS[name.uppercase()] ?: return name
        return sequence[frame % sequence.size]
    }

    /**
     * Boom SWITCHES texture swap (lane06) on successful activation:
     * every slot on the line's sidedefs holding an off-name flips to
     * its on-name. Repeatable switches revert after
     * [SWITCH_REVERT_TICS] (documented ~1 second button behavior;
     * exact tic count labeled approximation); once switches stay
     * on. Pressing an already-on repeatable switch re-arms the
     * revert, so a save that dropped the pending timer (pre-codec
     * pre-v15 saves, see Snapshot.switchReverts) self-heals on next use.
     * Inert unless boomActive with a SWITCHES lump loaded; the
     * vanilla SW1->SW2 naming convention is deliberately NOT
     * synthesized here (no lump, no swap — strict hashes and the
     * anchor cannot move).
     */
    private fun swapSwitchTexture(lineIndex: Int, repeatable: Boolean) {
        if (!boomActive) return
        val data = registries.boomLumps
        if (data.switchOnByOff.isEmpty()) return
        val line = map.linedefs[lineIndex]
        for (sideIndex in listOf(line.side0, line.side1)) {
            if (sideIndex !in sides.indices) continue
            val side = sides[sideIndex]
            val slots = listOf(side.upper, side.lower, side.middle)
            for ((slot, name) in slots.withIndex()) {
                val on = data.switchOnByOff[name.uppercase()]
                if (on != null) {
                    when (slot) {
                        0 -> side.upper = on
                        1 -> side.lower = on
                        else -> side.middle = on
                    }
                    if (repeatable) armSwitchRevert(sideIndex, slot)
                } else if (repeatable &&
                    name.uppercase() in data.switchOffByOn
                ) {
                    armSwitchRevert(sideIndex, slot)
                }
            }
        }
    }

    private fun armSwitchRevert(sideIndex: Int, slot: Int) {
        switchReverts.removeAll { it.first == sideIndex && it.second == slot }
        switchReverts += Triple(sideIndex, slot, tic + SWITCH_REVERT_TICS)
    }

    private fun updateSwitchReverts() {
        if (switchReverts.isEmpty()) return
        val data = registries.boomLumps
        val due = switchReverts.filter { it.third <= tic }
        if (due.isEmpty()) return
        switchReverts.removeAll(due.toSet())
        for ((sideIndex, slot, _) in due) {
            val side = sides.getOrNull(sideIndex) ?: continue
            val current = when (slot) {
                0 -> side.upper
                1 -> side.lower
                else -> side.middle
            }
            val off = data.switchOffByOn[current.uppercase()] ?: continue
            when (slot) {
                0 -> side.upper = off
                1 -> side.lower = off
                else -> side.middle = off
            }
        }
    }

    /**
     * Render-only sprite frame for a thing (lane07). Cosmetic: reads
     * playsim state, writes nothing, consumes no RNG, excluded from
     * hash/snapshot/save. Frame-driven (DEH/MBF21) things resolve
     * exactly through their frame definition: sprite name from the
     * DEH sprite table, letter = subnumber low bits, bright = the
     * documented 32768 subnumber bit. Table-AI monsters use the
     * documented idle (first two walking frames) and chase (A-D)
     * cycles at the definition's frame tics; attack/pain letters
     * E/G are a labeled approximation and the renderer falls back
     * to frame A when that lump is absent, so a wrong letter can
     * never hide a thing. Dead things draw their documented final
     * corpse frame (last letter of each monster's dying sequence,
     * DoomWiki data tables): a generic mid-death letter left the
     * cacodemon corpse standing 66u tall instead of the squashed
     * 49u HEADL heap on the floor (Glenn, 29 Dec 2026).
     */
    private fun renderSprite(thing: ThingState): Triple<Char, Boolean, String?> {
        val def = thing.definition
        if (thing.frameDriven) {
            registries.dehacked.frameDefs[thing.frame]?.let { fd ->
                val prefix = registries.dehacked.sprites[fd.sprite]
                    ?.takeIf { it.length >= 4 }?.substring(0, 4)
                val letter = 'A' + (fd.subnumber and 0x7FFF).coerceIn(0, 25)
                return Triple(letter, fd.subnumber and 32768 != 0, prefix)
            }
        }
        if (def?.monster != true) return Triple('A', false, def?.spritePrefix)
        val frame = when {
            thing.phase == ThingPhase.DEAD -> CORPSE_FRAME[thing.type] ?: 'K'
            thing.phase == ThingPhase.PAIN -> 'G'
            thing.pendingAttackTics > 0 -> 'E'
            thing.phase == ThingPhase.CHASE -> {
                val tics = def.chaseFrameTics.takeIf { it > 0 } ?: 4
                'A' + ((tic + thing.id) / tics) % 4
            }
            else -> {
                val tics = def.idleFrameTics.coerceAtLeast(1)
                'A' + ((tic + thing.id) / tics) % 2
            }
        }
        return Triple(frame, thing.pendingAttackTics > 0, def.spritePrefix)
    }

    /** Current world as a renderable MapData copy. Sprite frame/z/
     *  bright/prefix ride the render-only Thing fields (lane07);
     *  projectiles still excluded (no projectile sprite identity in
     *  playsim state yet — labeled gap, see lane07 REPORT). */
    fun toMapData(): MapData = MapData(
        map.name,
        things.filter { it.phase != ThingPhase.REMOVED && it.phase != ThingPhase.PROJECTILE }
            .map {
                val (frame, bright, prefix) = renderSprite(it)
                Thing(
                    it.xRaw shr 16, it.yRaw shr 16, it.angleDegrees,
                    it.type, it.flags,
                    spriteFrame = frame,
                    spriteZ = it.zRaw / 65536.0,
                    fullBright = bright,
                    spritePrefix = prefix?.takeIf { p -> p.isNotEmpty() },
                )
            },
        map.linedefs.mapIndexed { index, line ->
            if (index in translucentLines) line.copy(translucent = true) else line
        },
        sides.mapIndexed { i, side ->
            Sidedef(side.xOffset, side.yOffset, side.upper, side.lower, side.middle, side.sector)
        },
        map.vertexes, map.segs, map.subsectors, map.nodes,
        sectors.map {
            // Boom transfer heights: fake floor/ceiling render copy
            // (deep water visual); physics keeps real heights.
            Sector(
                (it.fakeFloorRaw ?: it.floorRaw) shr 16,
                (it.fakeCeilRaw ?: it.ceilRaw) shr 16,
                it.fakeFloorFlat ?: it.floorFlat,
                it.fakeCeilFlat ?: it.ceilFlat,
                it.light, it.special, it.tag, it.skyTexture, it.skyFlipped,
                // M8-7: transfer lights + floor/ceiling scroll offsets
                // reach the renderer (defaults keep golden frames).
                floorLight = it.floorLight, ceilLight = it.ceilLight,
                scrollFloorX = it.scrollFloorXRaw / 65536.0,
                scrollFloorY = it.scrollFloorYRaw / 65536.0,
                scrollCeilX = it.scrollCeilXRaw / 65536.0,
                scrollCeilY = it.scrollCeilYRaw / 65536.0,
                // M9 ID24 transforms + tint (defaults = golden frames).
                floorOffsetX = it.floorOffsetXRaw / 65536.0,
                floorOffsetY = it.floorOffsetYRaw / 65536.0,
                ceilOffsetX = it.ceilOffsetXRaw / 65536.0,
                ceilOffsetY = it.ceilOffsetYRaw / 65536.0,
                floorRotationDeg = it.floorRotationDeg.toDouble(),
                ceilRotationDeg = it.ceilRotationDeg.toDouble(),
                colormapName = it.colormapName,
            )
        },
        map.rejectSize, map.blockmap, map.reject,
    )


    // ================= M4 snapshot / carryover =================
    /** Full playsim snapshot for save/load (M4-5). Cosmetic state
     *  (bob, flashes, messages) excluded; everything hash-relevant kept. */
    data class ThingSnap(
        val id: Int, val type: Int, val flags: Int, val radius: Int, val solid: Boolean,
        val xRaw: Int, val yRaw: Int, val zRaw: Int, val angleDegrees: Int,
        val momXRaw: Int, val momYRaw: Int, val momZRaw: Int, val health: Int,
        val phase: Int, val targetId: Int, val lastKnownXRaw: Int, val lastKnownYRaw: Int,
        val reactionTics: Int, val attackCooldown: Int, val painTics: Int, val stateTics: Int,
        val eliteGraft: String?, val splitDone: Boolean,
        val projDamageMax: Int, val projSplashRadius: Int, val projSplashDamage: Int,
        val projOwnerId: Int, val projHoming: Boolean, val projBfgTracers: Int, val projLifeTics: Int,
    )
    data class MoverSnap(
        val sector: Int, val ceiling: Boolean, val targetRaw: Int, val speedRaw: Int,
        val waitTics: Int, val returnRaw: Int?, val repeat: Boolean, val waiting: Int, val isDoor: Boolean,
    )
    data class Snapshot(
        val tic: Int, val rngState: Int, val xRaw: Int, val yRaw: Int, val zRaw: Int,
        val momXRaw: Int, val momYRaw: Int, val momZRaw: Int, val angle: Int,
        val health: Int, val armor: Int, val armorType: Int, val backpack: Boolean,
        val ammo: Map<AmmoType, Int>, val ownedWeapons: Set<String>, val currentWeapon: String,
        val weaponCooldown: Int, val weaponRaiseTics: Int, val keysHeld: Set<KeyColor>,
        val powerupTics: Map<String, Int>, val killCount: Int, val itemCount: Int, val secretCount: Int,
        val playerDead: Boolean, val levelComplete: Boolean, val secretExit: Boolean,
        val sectorFloorRaw: List<Int>, val sectorCeilRaw: List<Int>, val sectorLight: List<Int>,
        val sectorFloorFlat: List<String>, val sectorCeilFlat: List<String>,
        val sideXOffset: List<Int>, val sideYOffset: List<Int>,
        val sideUpper: List<String>, val sideLower: List<String>, val sideMiddle: List<String>,
        val lineSpecials: List<Int>, val things: List<ThingSnap>, val movers: List<MoverSnap>,
        val directorDecisions: List<DirectorDecision>, val directorTriggersFired: Set<String>,
        val secretsFound: Set<Int>, val exploredSectors: Set<Int>, val nextThingId: Int,
        val deadTics: Int = 0, val prevUse: Boolean = false,
        val noiseSector: Int = -1, val noiseTic: Int = -1000,
        val muzzleFlashTics: Int = 0, val onGround: Boolean = true,
        // M7 Boom state (empty/default on vanilla maps).
        val sectorSpecial: List<Int> = emptyList(),
        val boomScroll: List<Int> = emptyList(),
        val voodoo: List<Int> = emptyList(),
        val stairsDirection: Map<Int, Int> = emptyMap(),
        // M8 fields (empty/default on pre-M8 saves).
        /** "COLOR:KIND" entries for the card/skull split. */
        val keyKinds: List<String> = emptyList(),
        /** Per-thing MBF21 runtime, 8 ints each: frame, frameTics,
         *  tracerId, friendly, extraStdFlags, removedStdFlags,
         *  mbf21FlagsOverride, thresholdTics. */
        val mbf21Things: List<Int> = emptyList(),
        val weaponFrame: Int = -1,
        val weaponFrameTics: Int = 0,
        // M9 ID24 state (empty/default on pre-M9 saves).
        /** Per-sector ID24: floorOffX, floorOffY, ceilOffX, ceilOffY,
         *  floorRot, ceilRot (6 ints each). */
        val id24Sectors: List<Int> = emptyList(),
        val sectorColormaps: List<String?> = emptyList(),
        /** Per-thing burn tics + dead tics (2 ints each). */
        val id24Things: List<Int> = emptyList(),
        val currentMusicLump: String? = null,
        val currentMusicLoop: Boolean = true,
        val resetInventoryOnExit: Boolean = false,
        val bossActionsFired: List<Int> = emptyList(),
        val wallScrollerOffsets: List<Int> = emptyList(),
        // M10 Sovereign state (empty/default on pre-M10 saves).
        /** Per-thing sovereign state+tics (2 ints each). */
        val sovereignThings: List<Int> = emptyList(),
        /** D5 per-thing: stepCounter, stepTics, pendingAttackTics,
         *  pendingAttackKind (4 ints each; empty on pre-v6 saves). */
        val d5Things: List<Int> = emptyList(),
        /** D5 round 3 per-thing: justHit, justAttacked, moveDir,
         *  lookTics (4 ints each; empty on pre-v7 saves). */
        val d5r3Things: List<Int> = emptyList(),
        /** D5 round 4 per-thing: alerted, volleyLeft, volleyTics,
         *  volleyIndex (4 ints each; empty on pre-v8 saves). */
        val d5r4Things: List<Int> = emptyList(),
        /** D5 round 8 per-thing moveCount (1 int each; empty on
         *  pre-v9 saves). */
        val d5r8Things: List<Int> = emptyList(),
        /** D5 round 10 per-thing flying ceiling maxAltitudeRaw
         *  (1 int each; empty on pre-v10 saves). */
        val d5r10Things: List<Int> = emptyList(),
        /** D5 round 11 per-thing lost-soul charging flag
         *  (1 int each; empty on pre-v11 saves). */
        val d5r11Things: List<Int> = emptyList(),
        /** D5 round 13 persistent sound-target sectors
         *  (empty on pre-v12 saves). */
        val d5r13SoundSectors: List<Int> = emptyList(),
        // v13 save/seam hardening (empty/default on pre-v13 saves).
        // Trigger-edge state: prevUse was saved, these were not.
        val prevFire: Boolean = false,
        val heldFire: Boolean = false,
        val prevWeaponSlot: Int = 0,
        /** Per-thing spawn xyz raw (3 ints each). */
        val thingSpawnRaw: List<Int> = emptyList(),
        /** Per-thing burnSourceId, projBurnTics, projRip, projOwnerDefType (4 each). */
        val thingProjExtra: List<Int> = emptyList(),
        /** Per-thing ripping-projectile already-hit ids, sorted. */
        val projHitIds: List<List<Int>> = emptyList(),
        /** Per-mover crush, silent, pairedSector (3 each). */
        val moverExtra: List<Int> = emptyList(),
        /** Per-wall-scroller velocityRaw, lastSectorScrollRaw, lastSectorFloorRaw (3 each). */
        val wallScrollerExtra: List<Int> = emptyList(),
        /** Round2 DirectorZones recorded state (empty pre-v14 / inert). */
        val zoneDirectorState: String = "",
        /** Pending repeatable-switch reverts (lane06): flat triples
         *  sideIndex, slot, revertTic. Persisted in SNSV v15
         *  (folded in at Round7 integration with lane01's v15);
         *  older saves decode empty = no pending revert, which
         *  self-heals on next switch use. Boom-inert simulators
         *  snapshot empty and reject non-empty on restore. */
        val switchReverts: List<Int> = emptyList(),
    )

    fun snapshot(): Snapshot = Snapshot(
        tic, rngPlaysim.state, xRaw, yRaw, zRaw, momXRaw, momYRaw, momZRaw, angle,
        health, armor, armorType, backpack, ammo.toMap(), ownedWeapons.toSet(), currentWeapon,
        weaponCooldown, weaponRaiseTics, keysHeld.toSet(), powerupTics.toMap(),
        killCount, itemCount, secretCount, playerDead, levelComplete, secretExit,
        sectors.map { it.floorRaw }, sectors.map { it.ceilRaw }, sectors.map { it.light },
        sectors.map { it.floorFlat }, sectors.map { it.ceilFlat },
        sides.map { it.xOffset }, sides.map { it.yOffset },
        sides.map { it.upper }, sides.map { it.lower }, sides.map { it.middle },
        lineSpecials.toList(),
        things.map { t -> ThingSnap(t.id, t.type, t.flags, t.radius, t.solid, t.xRaw, t.yRaw, t.zRaw,
            t.angleDegrees, t.momXRaw, t.momYRaw, t.momZRaw, t.health, t.phase.ordinal, t.targetId,
            t.lastKnownXRaw, t.lastKnownYRaw, t.reactionTics, t.attackCooldown, t.painTics, t.stateTics,
            t.eliteGraft, t.splitDone, t.projDamageMax, t.projSplashRadius, t.projSplashDamage,
            t.projOwnerId, t.projHoming, t.projBfgTracers, t.projLifeTics) },
        movers.map { MoverSnap(it.sector, it.ceiling, it.targetRaw, it.speedRaw, it.waitTics,
            it.returnRaw, it.repeat, it.waiting, it.isDoor) },
        // Q5 save isolation: a director-inert simulator (strict /
        // Classic / Power Fantasy) snapshots no Director state, so
        // it can never leak into a strict save/replay/hash even if
        // the live list was touched outside the director gates.
        if (directorActive) directorDecisions.toList() else emptyList(),
        if (directorActive) directorTriggersFired.toSet() else emptySet(),
        secretsFound.toSet(),
        exploredSectors.toSet(), nextThingId,
        deadTics, prevUse, noiseSector, noiseTic, muzzleFlashTics, onGround,
        sectors.map { it.special },
        sectors.flatMap {
            listOf(it.scrollFloorXRaw, it.scrollFloorYRaw,
                it.scrollCeilXRaw, it.scrollCeilYRaw)
        },
        voodooDolls.flatMap { listOf(it.xRaw, it.yRaw) },
        stairsDirection.toMap(),
        keyKindsHeld.map { "${it.first.name}:${it.second.name}" }.sorted(),
        things.flatMap {
            listOf(it.frame, it.frameTics, it.tracerId,
                if (it.friendly) 1 else 0, it.extraStdFlags,
                it.removedStdFlags, it.mbf21FlagsOverride, it.thresholdTics)
        },
        weaponFrame, weaponFrameTics,
        sectors.flatMap {
            listOf(it.floorOffsetXRaw, it.floorOffsetYRaw,
                it.ceilOffsetXRaw, it.ceilOffsetYRaw,
                it.floorRotationDeg, it.ceilRotationDeg)
        },
        sectors.map { it.colormapName },
        things.flatMap { listOf(it.burnTics, it.deadTics) },
        currentMusicLump, currentMusicLoop, resetInventoryOnExit,
        bossActionsFired.sorted(),
        wallScrollers.map { it.offsetRaw },
        things.flatMap { listOf(it.sovereignState, it.sovereignTics) },
        things.flatMap {
            listOf(it.stepCounter, it.stepTics,
                it.pendingAttackTics, it.pendingAttackKind)
        },
        things.flatMap {
            listOf(if (it.justHit) 1 else 0,
                if (it.justAttacked) 1 else 0, it.moveDir, it.lookTics)
        },
        things.flatMap {
            listOf(if (it.alerted) 1 else 0,
                it.volleyLeft, it.volleyTics, it.volleyIndex)
        },
        things.map { it.moveCount },
        things.map { it.maxAltitudeRaw },
        things.map { if (it.charging) 1 else 0 },
        soundTargetSectors.sorted(),
        prevFire, heldFire, prevWeaponSlot,
        things.flatMap { listOf(it.spawnXRaw, it.spawnYRaw, it.spawnZRaw) },
        things.flatMap {
            listOf(it.burnSourceId, it.projBurnTics,
                if (it.projRip) 1 else 0,
                it.projOwnerDef?.id?.editorNumber ?: -1)
        },
        things.map { it.projHitIds.sorted() },
        movers.flatMap {
            listOf((if (it.crush) 1 else 0) +
                (if (it.closeWaitOpen) 2 else 0),
                if (it.silent) 1 else 0, it.pairedSector)
        },
        wallScrollers.flatMap {
            listOf(it.velocityRaw, it.lastSectorScrollRaw, it.lastSectorFloorRaw)
        },
        zoneDirectorStateString(),
        if (boomActive) switchReverts.flatMap { listOf(it.first, it.second, it.third) }
        else emptyList(),
    )

    /** Restore into a fresh Simulator built from the same map/registries/
     *  seed/skill/profile. Returns false on shape mismatch (typed at save layer). */
    fun restore(snap: Snapshot): Boolean {
        // Validate every parallel/optional shape BEFORE mutating: a
        // crafted-but-CRC-valid save must be a typed ShapeMismatch,
        // never a crash or a silently half-restored sim. Empty
        // optional lists are the legacy (pre-field) default; a
        // non-empty wrong-size list is corruption, not a default.
        fun opt(size: Int, expected: Int) = size == 0 || size == expected
        // Q5: Director state is not inert-simulator state. Reject
        // before any mutation instead of restoring decisions /
        // fired triggers a strict/Classic run could never produce.
        // This also covers a dzs0 pre-arm carry record (lane07):
        // zoneDirectorState is non-empty, so inert sims fail closed
        // here; switchReverts likewise require boomActive.
        if (!boomActive && snap.switchReverts.isNotEmpty()) return false
        if (!directorActive && (snap.directorDecisions.isNotEmpty() ||
                snap.directorTriggersFired.isNotEmpty() ||
                snap.zoneDirectorState.isNotEmpty())
        ) return false
        // dzs0: pre-arm carry record only (lane07), reachable only
        // director-active after the Q5 reject above.
        val preArmCarryIn: Int? = if (
            snap.zoneDirectorState.startsWith("dzs0\n")) {
            val lines = snap.zoneDirectorState.split("\n")
            val value = if (lines.size == 2) lines[1].toIntOrNull()
                else null
            if (value == null ||
                value !in 1..DirectorFairness.CARRY_CAP) return false
            value
        } else null
        val parsedZoneState = if (snap.zoneDirectorState.isEmpty() ||
            preArmCarryIn != null) null
            else parseZoneDirectorState(snap.zoneDirectorState) ?: return false
        // Replay the recorded zone inputs BEFORE mutating: a
        // crafted budget/seed/input set that parses but fails
        // director validation must be a clean false with the
        // target untouched, not a half-restored sim.
        val preparedZoneDirector = parsedZoneState?.let {
            prepareZoneDirector(it) ?: return false
        }
        // Identity/shape invariants a real snapshot always holds;
        // silently repairing them (dropping key kinds, clamping
        // phase to IDLE, filtering sound sectors, duplicate thing
        // ids sharing target/projHit lookups) would restore a
        // different game than the bytes describe.
        val thingIds = snap.things.map { it.id }
        if (thingIds.size != thingIds.toSet().size ||
            snap.nextThingId < 0 ||
            (thingIds.isNotEmpty() && snap.nextThingId <= thingIds.max()) ||
            snap.things.any { it.phase !in ThingPhase.entries.indices } ||
            // Out-of-range radius defeats the melee-range early-out
            // in moveMonsterToward (negative, or radius+24 overflow
            // at Int.MAX_VALUE) and divides by distUnits == 0.
            // Legit radii are <=128 map units; cap generously.
            snap.things.any { it.radius !in 0..8192 } ||
            snap.keyKinds.any { entry ->
                val parts = entry.split(":")
                parts.size != 2 ||
                    KeyColor.entries.none { it.name == parts[0] } ||
                    KeyKind.entries.none { it.name == parts[1] }
            } ||
            snap.d5r13SoundSectors.any { it !in sectors.indices } ||
            snap.stairsDirection.keys.any { it !in lineSpecials.indices } ||
            snap.switchReverts.size % 3 != 0 ||
            snap.switchReverts.chunked(3).any { (side, slot, revertTic) ->
                side !in sides.indices || slot !in 0..2 || revertTic < 0
            } ||
            (snap.moverExtra.size == snap.movers.size * 3 &&
                snap.movers.indices.any { i ->
                    val paired = snap.moverExtra[i * 3 + 2]
                    paired != -1 && paired !in sectors.indices
                })
        ) return false
        val nThings = snap.things.size
        if (snap.sectorFloorRaw.size != sectors.size ||
            snap.sectorCeilRaw.size != sectors.size ||
            snap.sectorLight.size != sectors.size ||
            snap.sectorFloorFlat.size != sectors.size ||
            snap.sectorCeilFlat.size != sectors.size ||
            snap.sideXOffset.size != sides.size ||
            snap.sideYOffset.size != sides.size ||
            snap.sideUpper.size != sides.size ||
            snap.sideLower.size != sides.size ||
            snap.sideMiddle.size != sides.size ||
            snap.lineSpecials.size != lineSpecials.size ||
            !opt(snap.sectorSpecial.size, sectors.size) ||
            !opt(snap.boomScroll.size, sectors.size * 4) ||
            !opt(snap.voodoo.size, voodooDolls.size * 2) ||
            !opt(snap.mbf21Things.size, nThings * 8) ||
            !opt(snap.id24Sectors.size, sectors.size * 6) ||
            !opt(snap.sectorColormaps.size, sectors.size) ||
            !opt(snap.id24Things.size, nThings * 2) ||
            !opt(snap.wallScrollerOffsets.size, wallScrollers.size) ||
            !opt(snap.sovereignThings.size, nThings * 2) ||
            !opt(snap.d5Things.size, nThings * 4) ||
            !opt(snap.d5r3Things.size, nThings * 4) ||
            !opt(snap.d5r4Things.size, nThings * 4) ||
            !opt(snap.d5r8Things.size, nThings) ||
            !opt(snap.d5r10Things.size, nThings) ||
            !opt(snap.d5r11Things.size, nThings) ||
            !opt(snap.thingSpawnRaw.size, nThings * 3) ||
            !opt(snap.thingProjExtra.size, nThings * 4) ||
            !opt(snap.projHitIds.size, nThings) ||
            !opt(snap.moverExtra.size, snap.movers.size * 3) ||
            !opt(snap.wallScrollerExtra.size, wallScrollers.size * 3) ||
            snap.movers.any { it.sector !in sectors.indices }
        ) return false
        tic = snap.tic; rngPlaysim.restoreState(snap.rngState)
        xRaw = snap.xRaw; yRaw = snap.yRaw; zRaw = snap.zRaw
        momXRaw = snap.momXRaw; momYRaw = snap.momYRaw; momZRaw = snap.momZRaw; angle = snap.angle
        health = snap.health; armor = snap.armor; armorType = snap.armorType; backpack = snap.backpack
        ammo.clear(); ammo.putAll(snap.ammo)
        ownedWeapons.clear(); ownedWeapons += snap.ownedWeapons
        currentWeapon = snap.currentWeapon; weaponCooldown = snap.weaponCooldown
        weaponRaiseTics = snap.weaponRaiseTics
        keysHeld.clear(); keysHeld += snap.keysHeld
        powerupTics.clear(); powerupTics.putAll(snap.powerupTics)
        killCount = snap.killCount; itemCount = snap.itemCount; secretCount = snap.secretCount
        playerDead = snap.playerDead; levelComplete = snap.levelComplete; secretExit = snap.secretExit
        sectors.forEachIndexed { i, st ->
            st.floorRaw = snap.sectorFloorRaw[i]; st.ceilRaw = snap.sectorCeilRaw[i]
            st.light = snap.sectorLight[i]; st.floorFlat = snap.sectorFloorFlat[i]; st.ceilFlat = snap.sectorCeilFlat[i]
        }
        sides.forEachIndexed { i, sd ->
            sd.xOffset = snap.sideXOffset[i]; sd.yOffset = snap.sideYOffset[i]
            sd.upper = snap.sideUpper[i]; sd.lower = snap.sideLower[i]; sd.middle = snap.sideMiddle[i]
        }
        snap.lineSpecials.forEachIndexed { i, v -> lineSpecials[i] = v }
        things.clear()
        for (t in snap.things) {
            val def = registries.things[ThingId(t.type)]
            val state = ThingState(t.id, t.xRaw, t.yRaw, t.angleDegrees, t.type, t.flags, t.radius, t.solid, def)
            state.zRaw = t.zRaw; state.momXRaw = t.momXRaw; state.momYRaw = t.momYRaw; state.momZRaw = t.momZRaw
            state.health = t.health
            state.phase = ThingPhase.entries.getOrElse(t.phase) { ThingPhase.IDLE }
            state.targetId = t.targetId; state.lastKnownXRaw = t.lastKnownXRaw; state.lastKnownYRaw = t.lastKnownYRaw
            state.reactionTics = t.reactionTics; state.attackCooldown = t.attackCooldown
            state.painTics = t.painTics; state.stateTics = t.stateTics
            state.eliteGraft = t.eliteGraft; state.splitDone = t.splitDone
            state.projDamageMax = t.projDamageMax; state.projSplashRadius = t.projSplashRadius
            state.projSplashDamage = t.projSplashDamage; state.projOwnerId = t.projOwnerId
            state.projHoming = t.projHoming; state.projBfgTracers = t.projBfgTracers; state.projLifeTics = t.projLifeTics
            things += state
        }
        movers.clear()
        for (m in snap.movers) movers += Mover(m.sector, m.ceiling, m.targetRaw, m.speedRaw,
            m.waitTics, m.returnRaw, m.repeat, m.waiting, m.isDoor)
        directorDecisions.clear(); directorDecisions += snap.directorDecisions
        directorTriggersFired.clear(); directorTriggersFired += snap.directorTriggersFired
        secretsFound.clear(); secretsFound += snap.secretsFound
        exploredSectors.clear(); exploredSectors += snap.exploredSectors
        nextThingId = snap.nextThingId
        deadTics = snap.deadTics; prevUse = snap.prevUse
        noiseSector = snap.noiseSector; noiseTic = snap.noiseTic
        muzzleFlashTics = snap.muzzleFlashTics; onGround = snap.onGround
        if (snap.sectorSpecial.size == sectors.size) {
            sectors.forEachIndexed { i, st -> st.special = snap.sectorSpecial[i] }
        }
        if (snap.boomScroll.size == sectors.size * 4) {
            sectors.forEachIndexed { i, st ->
                st.scrollFloorXRaw = snap.boomScroll[i * 4]
                st.scrollFloorYRaw = snap.boomScroll[i * 4 + 1]
                st.scrollCeilXRaw = snap.boomScroll[i * 4 + 2]
                st.scrollCeilYRaw = snap.boomScroll[i * 4 + 3]
            }
        }
        if (snap.voodoo.size == voodooDolls.size * 2) {
            voodooDolls.forEachIndexed { i, doll ->
                doll.xRaw = snap.voodoo[i * 2]; doll.yRaw = snap.voodoo[i * 2 + 1]
            }
        }
        stairsDirection.clear(); stairsDirection += snap.stairsDirection
        switchReverts.clear()
        snap.switchReverts.chunked(3).forEach { (side, slot, revertTic) ->
            switchReverts += Triple(side, slot, revertTic)
        }
        keyKindsHeld.clear()
        if (snap.keyKinds.isNotEmpty()) {
            for (entry in snap.keyKinds) {
                val parts = entry.split(":")
                val color = KeyColor.entries.firstOrNull { it.name == parts.getOrNull(0) }
                val kind = KeyKind.entries.firstOrNull { it.name == parts.getOrNull(1) }
                if (color != null && kind != null) keyKindsHeld += color to kind
            }
        } else {
            // Pre-M8 save: held colors count as both kinds.
            for (color in keysHeld) {
                keyKindsHeld += color to KeyKind.CARD
                keyKindsHeld += color to KeyKind.SKULL
            }
        }
        if (snap.mbf21Things.size == things.size * 8) {
            things.forEachIndexed { i, t ->
                val o = i * 8
                t.frame = snap.mbf21Things[o]
                t.frameTics = snap.mbf21Things[o + 1]
                t.tracerId = snap.mbf21Things[o + 2]
                t.friendly = snap.mbf21Things[o + 3] != 0
                t.extraStdFlags = snap.mbf21Things[o + 4]
                t.removedStdFlags = snap.mbf21Things[o + 5]
                t.mbf21FlagsOverride = snap.mbf21Things[o + 6]
                t.thresholdTics = snap.mbf21Things[o + 7]
                if (t.frame >= 0 || t.friendly) mbf21StatePresent = true
            }
        }
        weaponFrame = snap.weaponFrame
        weaponFrameTics = snap.weaponFrameTics
        if (snap.id24Sectors.size == sectors.size * 6) {
            sectors.forEachIndexed { i, st ->
                val o = i * 6
                st.floorOffsetXRaw = snap.id24Sectors[o]
                st.floorOffsetYRaw = snap.id24Sectors[o + 1]
                st.ceilOffsetXRaw = snap.id24Sectors[o + 2]
                st.ceilOffsetYRaw = snap.id24Sectors[o + 3]
                st.floorRotationDeg = snap.id24Sectors[o + 4]
                st.ceilRotationDeg = snap.id24Sectors[o + 5]
                if (snap.id24Sectors[o] != 0 || snap.id24Sectors[o + 4] != 0) {
                    id24StatePresent = true
                }
            }
        }
        if (snap.sectorColormaps.size == sectors.size) {
            sectors.forEachIndexed { i, st ->
                st.colormapName = snap.sectorColormaps[i]
                if (st.colormapName != null) id24StatePresent = true
            }
        }
        if (snap.id24Things.size == things.size * 2) {
            things.forEachIndexed { i, t ->
                t.burnTics = snap.id24Things[i * 2]
                t.deadTics = snap.id24Things[i * 2 + 1]
                t.spawnXRaw = t.xRaw; t.spawnYRaw = t.yRaw; t.spawnZRaw = t.zRaw
            }
        }
        currentMusicLump = snap.currentMusicLump
        currentMusicLoop = snap.currentMusicLoop
        resetInventoryOnExit = snap.resetInventoryOnExit
        bossActionsFired.clear(); bossActionsFired += snap.bossActionsFired
        if (snap.wallScrollerOffsets.size == wallScrollers.size) {
            wallScrollers.forEachIndexed { i, sc ->
                sc.offsetRaw = snap.wallScrollerOffsets[i]
            }
        }
        if (snap.d5Things.size == things.size * 4) {
            things.forEachIndexed { i, t ->
                t.stepCounter = snap.d5Things[i * 4]
                t.stepTics = snap.d5Things[i * 4 + 1]
                t.pendingAttackTics = snap.d5Things[i * 4 + 2]
                t.pendingAttackKind = snap.d5Things[i * 4 + 3]
            }
        }
        if (snap.d5r3Things.size == things.size * 4) {
            things.forEachIndexed { i, t ->
                t.justHit = snap.d5r3Things[i * 4] != 0
                t.justAttacked = snap.d5r3Things[i * 4 + 1] != 0
                t.moveDir = snap.d5r3Things[i * 4 + 2]
                t.lookTics = snap.d5r3Things[i * 4 + 3]
            }
        }
        if (snap.d5r4Things.size == things.size * 4) {
            things.forEachIndexed { i, t ->
                t.alerted = snap.d5r4Things[i * 4] != 0
                t.volleyLeft = snap.d5r4Things[i * 4 + 1]
                t.volleyTics = snap.d5r4Things[i * 4 + 2]
                t.volleyIndex = snap.d5r4Things[i * 4 + 3]
            }
        }
        if (snap.d5r8Things.size == things.size) {
            things.forEachIndexed { i, t -> t.moveCount = snap.d5r8Things[i] }
        }
        if (snap.d5r10Things.size == things.size) {
            things.forEachIndexed { i, t -> t.maxAltitudeRaw = snap.d5r10Things[i] }
        } else {
            // Pre-v10 save: ceiling restarts at current altitude.
            things.forEach { it.maxAltitudeRaw = it.zRaw }
        }
        if (snap.d5r11Things.size == things.size) {
            things.forEachIndexed { i, t -> t.charging = snap.d5r11Things[i] != 0 }
        }
        if (snap.sovereignThings.size == things.size * 2) {
            things.forEachIndexed { i, t ->
                t.sovereignState = snap.sovereignThings[i * 2]
                t.sovereignTics = snap.sovereignThings[i * 2 + 1]
                if (sovereignActive &&
                    t.definition?.sovereignBehavior != null &&
                    t.definition.sovereignBehavior != SovereignBehavior.NONE
                ) sovereignStatePresent = true
            }
        }
        soundTargetSectors.clear()
        soundTargetSectors += snap.d5r13SoundSectors.filter { it in sectors.indices }
        prevFire = snap.prevFire; heldFire = snap.heldFire
        prevWeaponSlot = snap.prevWeaponSlot
        if (snap.thingSpawnRaw.size == things.size * 3) {
            things.forEachIndexed { i, t ->
                t.spawnXRaw = snap.thingSpawnRaw[i * 3]
                t.spawnYRaw = snap.thingSpawnRaw[i * 3 + 1]
                t.spawnZRaw = snap.thingSpawnRaw[i * 3 + 2]
            }
        }
        if (snap.thingProjExtra.size == things.size * 4) {
            things.forEachIndexed { i, t ->
                val o = i * 4
                t.burnSourceId = snap.thingProjExtra[o]
                t.projBurnTics = snap.thingProjExtra[o + 1]
                t.projRip = snap.thingProjExtra[o + 2] != 0
                val ownerType = snap.thingProjExtra[o + 3]
                t.projOwnerDef = if (ownerType >= 0)
                    registries.things[ThingId(ownerType)] else null
            }
        }
        if (snap.projHitIds.size == things.size) {
            things.forEachIndexed { i, t ->
                t.projHitIds.clear(); t.projHitIds += snap.projHitIds[i]
            }
        }
        if (snap.moverExtra.size == movers.size * 3) {
            // Mover crush/silent are constructor vals: rebuild.
            val rebuilt = movers.mapIndexed { i, m ->
                Mover(m.sector, m.ceiling, m.targetRaw, m.speedRaw, m.waitTics,
                    m.returnRaw, m.repeat, m.waiting, m.isDoor,
                    crush = snap.moverExtra[i * 3] and 1 != 0,
                    closeWaitOpen = snap.moverExtra[i * 3] and 2 != 0,
                    silent = snap.moverExtra[i * 3 + 1] != 0,
                    pairedSector = snap.moverExtra[i * 3 + 2])
            }
            movers.clear(); movers += rebuilt
        }
        if (snap.wallScrollerExtra.size == wallScrollers.size * 3) {
            wallScrollers.forEachIndexed { i, sc ->
                sc.velocityRaw = snap.wallScrollerExtra[i * 3]
                sc.lastSectorScrollRaw = snap.wallScrollerExtra[i * 3 + 1]
                sc.lastSectorFloorRaw = snap.wallScrollerExtra[i * 3 + 2]
            }
        }
        // Hash-section presence: any non-default section state must
        // keep its section after load, or the hash moves with no
        // playsim change.
        if (weaponFrame >= 0) mbf21StatePresent = true
        if (currentMusicLump != null || resetInventoryOnExit ||
            bossActionsFired.isNotEmpty() ||
            wallScrollers.any { it.offsetRaw != 0 || it.velocityRaw != 0 } ||
            things.any { it.burnTics != 0 || it.deadTics != 0 }
        ) id24StatePresent = true
        if (snap.sovereignThings.any { it != 0 }) sovereignStatePresent = true
        lastPlayerSector = playerSector
        if (parsedZoneState != null) {
            restoreZoneDirectorState(
                parsedZoneState, preparedZoneDirector!!)
        } else {
            // Pre-v14 / inert save: any armed director from this fresh
            // sim is discarded; zones re-arm dormant on next trigger
            // with budget from restored power (labeled approximation).
            zoneDirector = null; zoneArmed = false; zoneLegacyMode = false
            recordedZoneInputs.clear(); pendingDirectorSpawns.clear()
            zoneWaveThingIds.clear(); zoneWaveAwaitingClear.clear()
            eliteThingIds.clear(); pendingEliteSlain.clear()
            slainEliteIds.clear(); directorThingIds.clear()
            authoredKillCount = 0; playerDeathsOnMap = 0
            lastKillPermilleFed = 0; zoneExitFed = false
            directorExitCarry = -1
            // Pre-arm carry survives restore; a plain legacy/inert
            // snapshot clears any constructor carry on the candidate
            // so it cannot be consumed twice across a load.
            directorCarryInRecorded = preArmCarryIn ?: 0
        }
        return true
    }

    /** Apply campaign carryover at map start (M4-6). Keys/powerups never carry. */
    fun applyCarryover(
        newHealth: Int, newArmor: Int, newArmorType: Int, newBackpack: Boolean,
        newAmmo: Map<AmmoType, Int>, newWeapons: Set<String>, newCurrentWeapon: String,
    ) {
        health = newHealth.coerceIn(1, 200); armor = newArmor.coerceIn(0, 200)
        armorType = if (armor == 0) 0 else newArmorType.coerceIn(1, 2)
        backpack = newBackpack
        for (type in AmmoType.entries) ammo[type] = (newAmmo[type] ?: 0).coerceAtLeast(0)
        ownedWeapons.clear(); ownedWeapons += newWeapons.ifEmpty { setOf("fist", "pistol") }
        currentWeapon = if (newCurrentWeapon in ownedWeapons) newCurrentWeapon else "pistol"
        keysHeld.clear(); keyKindsHeld.clear(); powerupTics.clear()
    }

    /** Deterministic hash of simulation state (bob/cosmetic excluded). */
    fun stateHash(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun put(value: Int) {
            digest.update((value and 0xFF).toByte())
            digest.update(((value shr 8) and 0xFF).toByte())
            digest.update(((value shr 16) and 0xFF).toByte())
            digest.update(((value shr 24) and 0xFF).toByte())
        }
        put(tic); put(xRaw); put(yRaw); put(zRaw)
        put(momXRaw); put(momYRaw); put(momZRaw); put(angle)
        put(rngPlaysim.state)
        put(if (levelComplete) 1 else 0)
        put(health); put(armor); put(armorType)
        put(currentWeapon.hashCode()); put(weaponCooldown); put(weaponRaiseTics)
        for (type in AmmoType.entries) put(ammo[type] ?: 0)
        put(killCount); put(itemCount); put(secretCount)
        put(if (playerDead) 1 else 0)
        // Q5: Director decisions enter the hash only where the
        // director is active; strict/Classic hashes stay inert.
        put(if (directorActive) directorDecisions.size else 0)
        for (thing in things) {
            put(thing.id); put(thing.type); put(thing.xRaw); put(thing.yRaw); put(thing.zRaw)
            put(thing.momXRaw); put(thing.momYRaw); put(thing.health)
            put(thing.phase.ordinal); put(thing.targetId); put(thing.attackCooldown)
                put(thing.stepCounter); put(thing.stepTics)
            put(thing.pendingAttackTics); put(thing.pendingAttackKind)
            put(if (thing.justHit) 1 else 0)
            put(if (thing.justAttacked) 1 else 0)
            put(thing.moveDir); put(thing.lookTics)
            put(if (thing.alerted) 1 else 0)
            put(thing.volleyLeft); put(thing.volleyTics); put(thing.volleyIndex)
            put(thing.moveCount); put(thing.maxAltitudeRaw)
            put(if (thing.charging) 1 else 0)
            put(thing.eliteGraft?.hashCode() ?: 0)
        }
        for (sector in sectors) { put(sector.floorRaw); put(sector.ceilRaw); put(sector.light) }
        put(soundTargetSectors.size)
        for (sector in soundTargetSectors.sorted()) put(sector)
        for (mover in movers) { put(mover.sector); put(mover.targetRaw); put(mover.waiting) }
        if (boomActive && boomStatePresent) {
            // Boom section: only present when the map uses Boom
            // features, so vanilla/strict hashes never move (M7).
            put(0xB001)
            for (sector in sectors) {
                put(sector.special); put(sector.frictionRaw)
                put(sector.windXRaw); put(sector.windYRaw)
                put(sector.currentXRaw); put(sector.currentYRaw)
                put(sector.fakeFloorRaw ?: Int.MIN_VALUE)
                put(sector.fakeCeilRaw ?: Int.MIN_VALUE)
                put(sector.floorLight); put(sector.ceilLight)
                put(sector.skyTexture?.hashCode() ?: 0)
                put(sector.scrollFloorXRaw); put(sector.scrollFloorYRaw)
                put(sector.scrollCeilXRaw); put(sector.scrollCeilYRaw)
            }
            for (doll in voodooDolls) { put(doll.xRaw); put(doll.yRaw) }
            for ((line, dir) in stairsDirection.toSortedMap()) { put(line); put(dir) }
        }
        if (mbf21Active && mbf21StatePresent) {
            // MBF21 section: only when MBF21 features are in play, so
            // strict/Boom hashes never move (M8 three-level proof).
            put(0xB021)
            put(weaponFrame); put(weaponFrameTics)
            put(keyKindsHeld.size)
            for ((color, kind) in keyKindsHeld.sortedWith(
                compareBy({ it.first.ordinal }, { it.second.ordinal })
            )) { put(color.ordinal); put(kind.ordinal) }
            for (thing in things) {
                put(thing.frame); put(thing.frameTics); put(thing.tracerId)
                put(if (thing.friendly) 1 else 0)
                put(thing.extraStdFlags); put(thing.removedStdFlags)
                put(thing.mbf21FlagsOverride); put(thing.thresholdTics)
            }
        }
        if (id24Active && id24StatePresent) {
            // ID24 section: only when ID24 features are in play, so
            // strict/Boom/MBF21 hashes never move (M9 four-level proof).
            put(0x1D24)
            put(currentMusicLump?.hashCode() ?: 0)
            put(if (currentMusicLoop) 1 else 0)
            put(if (resetInventoryOnExit) 1 else 0)
            put(bossActionsFired.size)
            for (index in bossActionsFired.sorted()) put(index)
            for (sector in sectors) {
                put(sector.floorOffsetXRaw); put(sector.floorOffsetYRaw)
                put(sector.ceilOffsetXRaw); put(sector.ceilOffsetYRaw)
                put(sector.floorRotationDeg); put(sector.ceilRotationDeg)
                put(sector.colormapName?.hashCode() ?: 0)
            }
            for (scroller in wallScrollers) {
                put(scroller.lineIndex); put(scroller.offsetRaw)
                put(scroller.velocityRaw)
            }
            for (thing in things) {
                put(thing.burnTics); put(thing.deadTics)
            }
            put(ambientEmitters.size)
        }
        if (zoneDirectorEnabled) {
            // DirectorZones section: only when the zone director is
            // armed+enabled, so strict/Classic hashes never move.
            put(0xD20E)
            put(zoneDirector!!.stateHash().hashCode())
            put(recordedZoneInputs.size); put(authoredKillCount)
            put(playerDeathsOnMap); put(directorExitCarry)
            for (pending in pendingDirectorSpawns) {
                put(pending.dueTic); put(pending.zoneId.hashCode())
                put(pending.decision.thing.editorNumber)
                put(pending.eliteId.hashCode())
            }
            for (thing in things) put(thing.eliteGraft2?.hashCode() ?: 0)
        }
        if (directorActive && directorCarryInPoints > 0) {
            // Carry-in section: only a director-active map that
            // actually consumed carry, so strict/Classic/Power
            // Fantasy and no-carry hashes never move (Q5).
            put(0xCA22); put(directorCarryInPoints)
        }
        if (sovereignActive && sovereignStatePresent) {
            // Sovereign section: only when Sovereign content is in
            // play, so strict/vanilla hashes never move (M10).
            put(0x5010)
            for (thing in things) {
                put(thing.sovereignState); put(thing.sovereignTics)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    // ================= M3 combat =================
    // Documented behavior shapes (DoomWiki monster/weapon/damage
    // articles); cadence and dice-band details are approximations
    // labeled here and in docs/clean-room/SOURCE-LOG.md.

    private fun rollDamage(maxDamage: Int): Int {
        if (maxDamage <= 0) return 0
        // Documented dice bands: monster bullet 3-15 (1d5*3),
        // most others 1d8*n.
        return if (maxDamage <= 15) (1 + rngPlaysim.nextInt(5)) * 3
        else (1 + rngPlaysim.nextInt(8)) * (maxDamage / 8).coerceAtLeast(1)
    }

    /** D5: player weapon dice differ from monster dice (documented):
     *  bullets 5*(1+byte%3) = 5..15; fist/chainsaw 2*(1+byte%10)
     *  = 2..20. Other player weapons share the 1d8*n bands. */
    private fun rollPlayerDamage(weapon: WeaponDefinition): Int = when {
        weapon.meleeRange > 0 && weapon.damageMax == 20 ->
            2 * (1 + rngPlaysim.nextByte() % 10)
        weapon.projectileSpeed == 0 && weapon.meleeRange == 0 &&
            weapon.damageMax == 15 -> 5 * (1 + rngPlaysim.nextByte() % 3)
        else -> rollDamage(weapon.damageMax)
    }

    /** D5: documented hitscan dispersal = difference of two random
     *  bytes shifted into binary angle (triangular, ~+-5.6 deg). */
    private fun spreadAngle(scaleShift: Int = 18): Int =
        (rngPlaysim.nextByte() - rngPlaysim.nextByte()) shl scaleShift

    private fun distRaw(ax: Int, ay: Int, bx: Int, by: Int): Int {
        val dx = ((ax - bx).toLong() shr 16); val dy = ((ay - by).toLong() shr 16)
        return (isqrt(dx * dx + dy * dy) shl 16).toInt()
    }

    /** REJECT quick-reject: bit set => sectors cannot see each other. */
    private fun rejectBlocks(sectorA: Int, sectorB: Int): Boolean {
        if (map.reject.isEmpty() || sectorA < 0 || sectorB < 0) return false
        val index = sectorA * sectors.size + sectorB
        val byte = map.reject.getOrNull(index / 8) ?: return false
        return byte.toInt() and (1 shl (index % 8)) != 0
    }

    /** Geometric line of sight between two eye points (raw coords). */
    fun lineOfSight(ax: Int, ay: Int, az: Int, bx: Int, by: Int, bz: Int): Boolean {
        if (rejectBlocks(sectorIndexAt(ax, ay), sectorIndexAt(bx, by))) return false
        for (line in map.linedefs) {
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val hit = segmentIntersectParam(
                ax, ay, bx, by, v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
            ) ?: continue
            if (!line.twoSided) return false
            val a = sectors[sides[line.side0].sector]
            val b = sectors[sides[line.side1].sector]
            val openingFloor = maxOf(a.floorRaw, b.floorRaw)
            val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
            val sightZ = az + ((bz - az).toLong() * hit shr 16).toInt()
            if (sightZ < openingFloor || sightZ > openingCeil) return false
        }
        return true
    }

    /** Intersection parameter t (16.16, 0..1) of segment AB with CD, or null. */
    private fun segmentIntersectParam(
        ax: Int, ay: Int, bx: Int, by: Int,
        cx: Int, cy: Int, dx: Int, dy: Int,
    ): Int? {
        val rX = (bx - ax).toLong(); val rY = (by - ay).toLong()
        val sX = (dx - cx).toLong(); val sY = (dy - cy).toLong()
        val denom = rX * sY - rY * sX
        if (denom == 0L) return null
        val qpx = (cx - ax).toLong(); val qpy = (cy - ay).toLong()
        // t = (qp x s) / (r x s), u = (qp x r) / (r x s); fixed-point safe
        // via scaling down by 2^16 before division.
        val tNum = (qpx * sY - qpy * sX) shr 16
        val uNum = (qpx * rY - qpy * rX) shr 16
        val den = denom shr 16
        if (den == 0L) return null
        val t = (tNum shl 16) / den
        val u = (uNum shl 16) / den
        if (t in 1..65535 && u in 0..65536) return t.toInt()
        return null
    }

    /** Sectors reachable by sound from [from]. Documented: sound
     *  propagates through openings and is stopped only after
     *  crossing TWO sound-blocking lines (D5 round 3; was one).
     *  A closed door sector (no opening) blocks (D5 round 2). */
    /** Sector adjacency via two-sided linedefs, built once
     *  (D5 round 6: behavior-identical speed fix — the old flood
     *  rescanned every linedef for every sector on every shot). */
    private val sectorAdjacency: List<List<Pair<Int, Boolean>>> by lazy {
        val adj = List(sectors.size) { mutableListOf<Pair<Int, Boolean>>() }
        for (line in map.linedefs) {
            if (!line.twoSided) continue
            val a = sides[line.side0].sector; val b = sides[line.side1].sector
            if (a !in sectors.indices || b !in sectors.indices) continue
            adj[a] += b to line.soundBlock
            adj[b] += a to line.soundBlock
        }
        adj
    }

    private fun soundSectors(from: Int): Set<Int> {
        if (from < 0) return emptySet()
        // sector -> fewest sound-block crossings used to reach it.
        val best = mutableMapOf(from to 0)
        val queue = ArrayDeque<Int>(); queue += from
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val used = best[current] ?: continue
            for ((next, soundBlock) in sectorAdjacency[current]) {
                val opening = minOf(sectors[current].ceilRaw, sectors[next].ceilRaw) -
                    maxOf(sectors[current].floorRaw, sectors[next].floorRaw)
                if (opening <= 0) continue
                val cost = used + if (soundBlock) 1 else 0
                if (cost > 1) continue
                if (cost < (best[next] ?: Int.MAX_VALUE)) {
                    best[next] = cost; queue += next
                }
            }
        }
        return best.keys
    }

    private fun makeNoise() {
        noiseSector = playerSector
        noiseTic = tic
    }

    private fun wakeThing(thing: ThingState, targetId: Int, byDamage: Boolean = false) {
        // D5r5 ladder: inert-monster rungs never wake.
        if (isolation == DemoIsolation.PLAYER_ONLY ||
            isolation == DemoIsolation.WEAPON) return
        if (!thing.isMonster || !thing.alive) return
        if (thing.phase == ThingPhase.IDLE) {
            thing.phase = ThingPhase.CHASE
            // Documented: sight/hearing wake delays the first attack
            // by reaction time (8 tics); damage wake and Nightmare
            // set reaction to zero (D5 round 3).
            thing.reactionTics = if (byDamage || skill >= 5) 0
                else thing.definition?.reactionTics ?: 8
            // Documented: step counter random 0..15 generated on
            // the first successful chase step (-1 = not yet rolled).
            thing.stepCounter = -1
            // D5 round 23 experiments, reverted: reaction
            // decrement per Chase call instead of per tic
            // (undocumented cadence) left WAKE identical but
            // collapsed FULL 6977->5020; first Chase call delayed
            // by one chase interval (both counter mappings)
            // mixed WAKE (kills/sectors up, stuck/items/contact
            // worse) with FULL 5708/4009. Per-tic reaction and
            // immediate first Chase stand.
            // See docs/phase01/D5-ROUND23.md.
            thing.stepTics = 0
            events += Event.MonsterWoke(thing.id, thing.type)
            if (mbf21Active && mbf21BitsOf(thing) and
                (Mbf21ThingBits.FULLVOLSOUND or Mbf21ThingBits.BOSS) != 0
            ) lastFullVolumeTic = tic
            // Frame machine: waking enters first-moving frame.
            if (mbf21Active && thing.frameDriven) {
                thing.definition?.firstMovingFrame?.takeIf { it >= 0 }
                    ?.let { enterFrame(thing, it) }
            }
        }
        if (thing.targetId == -1) {
            // Friendly monsters never target the player (M8-6).
            thing.targetId = if (mbf21Active && thing.friendly && targetId == -2) {
                acquireHostileTarget(thing)
            } else targetId
        }
    }

    /** Nearest living hostile monster for a friendly (M8-6).
     *  Deterministic scan in thing-id order; playsim RNG untouched. */
    private fun acquireHostileTarget(thing: ThingState): Int {
        var best = -1; var bestDist = Int.MAX_VALUE
        for (other in things) {
            if (other === thing || !other.isMonster || !other.alive) continue
            if (other.friendly) continue
            val dist = distRaw(thing.xRaw, thing.yRaw, other.xRaw, other.yRaw)
            if (dist < bestDist && dist <= (2048 shl 16)) {
                bestDist = dist; best = other.id
            }
        }
        return best
    }

    private fun targetPos(targetId: Int): Triple<Int, Int, Int>? = when {
        targetId == -2 -> Triple(xRaw, yRaw, zRaw)
        targetId >= 0 -> things.firstOrNull { it.id == targetId && it.alive }
            ?.let { Triple(it.xRaw, it.yRaw, it.zRaw) }
        else -> null
    }

    private fun updateThings() {
        // Snapshot: spawning during iteration appends to `things`.
        for (thing in things.toList()) {
            when (thing.phase) {
                ThingPhase.REMOVED -> continue
                ThingPhase.DEAD -> {
                    updateCorpse(thing)
                    // Death frame chain keeps running (M8 frame machine).
                    if (mbf21Active && thing.frameDriven) updateFrameThing(thing)
                }
                ThingPhase.PROJECTILE -> {
                    updateProjectile(thing)
                    if (mbf21Active && thing.frameDriven &&
                        thing.phase == ThingPhase.PROJECTILE
                    ) updateFrameThing(thing)
                }
                else -> {
                    // D5r5 ladder: inert monsters do not think.
                    val inert = isolation == DemoIsolation.PLAYER_ONLY ||
                        isolation == DemoIsolation.WEAPON
                    val skip = inert || (sovereignActive && sovereignTick(thing))
                    if (!skip && thing.isMonster) {
                        if (mbf21Active && thing.frameDriven) updateFrameThing(thing)
                        else updateMonster(thing)
                    }
                    if (sovereignActive) sovereignPostMove(thing)
                }
            }
        }
        // Sound propagation (D5r13): gunfire floods connected
        // sectors and sets their persistent sound target.
        // Experiment: deferring all sound waking to look expiry
        // regressed FULL 4152 -> 3887; instant waking for present
        // hearers stands, persistence covers later arrivals via
        // the look check in updateMonster.
        if (noiseTic == tic && noiseSector >= 0 &&
            isolation != DemoIsolation.PLAYER_ONLY &&
            isolation != DemoIsolation.WEAPON) {
            val heard = soundSectors(noiseSector)
            soundTargetSectors += heard
            for (thing in things) {
                if (!thing.isMonster) continue
                if (sectorIndexAt(thing.xRaw, thing.yRaw) !in heard) continue
                if (thing.flags and 0x08 != 0) thing.alerted = true
                else wakeThing(thing, -2)
            }
        }
    }

    /** M10 Sovereign behavior tick. Returns true to skip normal AI
     *  this tic (burrowed Graver). All gated by caller. */
    private fun sovereignTick(thing: ThingState): Boolean {
        val def = thing.definition ?: return false
        val distUnits = distRaw(thing.xRaw, thing.yRaw, xRaw, yRaw) shr 16
        when (def.sovereignBehavior) {
            SovereignBehavior.GRAVER -> {
                if (thing.sovereignState == 0) {
                    thing.solid = false
                    if (!playerDead && (distUnits < 192 ||
                            thing.health < def.hitPoints)
                    ) {
                        thing.sovereignState = 1
                        thing.solid = true
                        thing.targetId = -2
                        thing.phase = ThingPhase.CHASE
                        events += Event.SovereignEmerged(thing.id, thing.type)
                    } else return true
                }
            }
            SovereignBehavior.WAILER -> {
                if (thing.phase == ThingPhase.CHASE && thing.targetId == -2 &&
                    !playerDead && def.auraRadiusUnits > 0 &&
                    distUnits < def.auraRadiusUnits &&
                    (tic + thing.id) % 105 == 0 &&
                    lineOfSight(thing.xRaw, thing.yRaw,
                        thing.zRaw + ((def.height - 8) shl 16),
                        xRaw, yRaw, zRaw + (41 shl 16))
                ) {
                    val dmg = def.auraDamage *
                        (def.auraRadiusUnits - distUnits) / def.auraRadiusUnits
                    damagePlayer(maxOf(1, dmg), thing.id)
                    // Sonic knockback away from the Wailer.
                    val dx = (xRaw - thing.xRaw).toLong()
                    val dy = (yRaw - thing.yRaw).toLong()
                    val d = isqrt((dx shr 16) * (dx shr 16) +
                        (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
                    momXRaw += (dx / d * 6).toInt()
                    momYRaw += (dy / d * 6).toInt()
                    events += Event.SovereignWail(thing.id)
                }
            }
            SovereignBehavior.BREACHER -> {
                if (thing.phase == ThingPhase.CHASE &&
                    ++thing.sovereignTics >= 175
                ) {
                    thing.sovereignTics = 0
                    thing.sovereignState = 1 - thing.sovereignState
                }
            }
            SovereignBehavior.CHAINBREAKER -> {
                if (thing.phase == ThingPhase.CHASE && thing.targetId == -2 &&
                    !playerDead && distUnits in 96..640 &&
                    (tic + thing.id * 13) % 140 == 0
                ) {
                    chargeAt(thing, xRaw, yRaw, zRaw)
                    // Breaks formations: nearby monsters shoved aside.
                    for (other in things) {
                        if (other === thing || !other.isMonster || !other.alive) continue
                        val od = distRaw(thing.xRaw, thing.yRaw,
                            other.xRaw, other.yRaw) shr 16
                        if (od < 128) {
                            other.momXRaw += (other.xRaw - thing.xRaw) / 16
                            other.momYRaw += (other.yRaw - thing.yRaw) / 16
                        }
                    }
                }
            }
            SovereignBehavior.ARCHIVIST -> {
                // Enraged while the player nears a guarded record.
                val recordNear = things.any {
                    it.type == def.recordDropEditor && it.alive &&
                        (distRaw(it.xRaw, it.yRaw, xRaw, yRaw) shr 16) < 160
                }
                if (recordNear && thing.attackCooldown > 4) {
                    thing.attackCooldown = 4
                }
            }
            SovereignBehavior.WARDEN -> {
                // Consent aura: pushes the player around, never harms.
                if (!playerDead && def.auraRadiusUnits > 0 &&
                    distUnits < def.auraRadiusUnits
                ) {
                    val dx = (xRaw - thing.xRaw).toLong()
                    val dy = (yRaw - thing.yRaw).toLong()
                    val d = isqrt((dx shr 16) * (dx shr 16) +
                        (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
                    momXRaw += (dx / d * 4).toInt()
                    momYRaw += (dy / d * 4).toInt()
                }
            }
            else -> Unit
        }
        return false
    }

    /** Trustbound leash: never leaves its parcel radius (M10). */
    private fun sovereignPostMove(thing: ThingState) {
        val def = thing.definition ?: return
        if (def.sovereignBehavior != SovereignBehavior.TRUSTBOUND ||
            def.anchorRadiusUnits <= 0 || !thing.alive
        ) return
        val dx = ((thing.xRaw - thing.spawnXRaw).toLong() shr 16)
        val dy = ((thing.yRaw - thing.spawnYRaw).toLong() shr 16)
        val dist = isqrt(dx * dx + dy * dy)
        if (dist > def.anchorRadiusUnits) {
            thing.xRaw = thing.spawnXRaw +
                (dx * def.anchorRadiusUnits / dist shl 16).toInt()
            thing.yRaw = thing.spawnYRaw +
                (dy * def.anchorRadiusUnits / dist shl 16).toInt()
            thing.momXRaw = 0; thing.momYRaw = 0
        }
    }

    private fun updateMonster(thing: ThingState) {
        val def = thing.definition ?: return
        if (thing.attackCooldown > 0) thing.attackCooldown--
        if (thing.reactionTics > 0) thing.reactionTics--
        // D5 round 3: targeting threshold decrements per chase step
        // (documented), not per tic; see step handling below.
        if (thing.phase == ThingPhase.PAIN) {
            if (--thing.painTics <= 0) thing.phase = ThingPhase.CHASE
            applyThingMomentum(thing)
            return
        }
        // D5 round 11 skull-fly: a charging lost soul does nothing
        // but careen until collision ends the charge (documented).
        if (thing.charging) {
            updateCharging(thing)
            return
        }
        // Attack state: windup frames elapse before damage/projectile
        // (per-monster registry timing, D5 round 3; was per-kind
        // windup + invented cooldown dice). Continuous-fire types
        // re-queue while the target stays in sight (documented
        // chaingunner/spiderdemon behavior); others enter recovery
        // for the remainder of the attack state and must take a
        // chase step before attacking again (justAttacked).
        if (thing.pendingAttackTics > 0) {
            if (--thing.pendingAttackTics == 0) {
                val kind = thing.pendingAttackKind
                thing.pendingAttackKind = 0
                val pos = targetPos(thing.targetId)
                // el-gt256-player (D5 round 37, Glenn keep-call
                // 18 Dec 2026): recheck LOS at attack execution;
                // a far (>256u) player-target attack whose line of
                // sight is blocked at execution does not fire.
                // Near attacks and monster-target attacks keep the
                // decision-time sight check only.
                // el-top44 (D5 round 39 strict survivor, integrated
                // round 40): exec-LOS target point raised z+41 ->
                // z+44. FULL 10091 -> 10158, zero regression cells.
                // el-top46 (round 40 candidate, Glenn keep-call
                // stack integrated round 41): z+44 -> z+46.
                // Stack FULL 10158 -> 10823 (+665: E1M6 +26,
                // E3M9 +639 via lk-sg below), 5 post-death/survival
                // artifact cells, zero death regression,
                // PLAYER_ONLY byte-identical, WAKE items -7
                // (kills/sectors/stuck better). Corpus 0/8.
                // Rollback: revert this commit (z back to 44,
                // shotgun lastKnown back to every-tic).
                val execBlocked = pos != null && thing.targetId == -2 &&
                    (distRaw(thing.xRaw, thing.yRaw, pos.first, pos.second) shr 16) > 256 &&
                    !lineOfSight(
                        thing.xRaw, thing.yRaw,
                        thing.zRaw + ((def.height - 8) shl 16),
                        pos.first, pos.second, pos.third + (46 shl 16))
                if (pos != null && thing.alive && !execBlocked) {
                    when (kind) {
                        1 -> monsterMelee(thing, def)
                        2 -> monsterHitscan(thing, def)
                        3 -> monsterMissile(thing, def, pos.first, pos.second, pos.third)
                    }
                }
                val contSees = pos != null && lineOfSight(
                    thing.xRaw, thing.yRaw,
                    thing.zRaw + ((def.height - 8) shl 16),
                    pos.first, pos.second, pos.third + (41 shl 16))
                // D5r18 shadow: continuous-fire re-queue flip.
                if (pos != null && def.continuousFire && kind == 2) {
                    shadowLos(thing, def, pos.first, pos.second,
                        pos.third + (41 shl 16), contSees, 2)
                }
                if (thing.alive && def.continuousFire && kind == 2 &&
                    pos != null && contSees
                ) {
                    thing.pendingAttackKind = 2
                    thing.pendingAttackTics = def.missileWindupTics
                } else if (thing.alive) {
                    val total = if (kind == 1) def.meleeTotalTics
                        else def.missileTotalTics
                    val windup = if (kind == 1) def.meleeWindupTics
                        else def.missileWindupTics
                    thing.attackCooldown = maxOf(0, total - windup)
                    thing.justAttacked = true
                }
            }
            applyThingMomentum(thing)
            return
        }
        // Staggered volley (D5 round 4): mancubus three bursts of
        // two, cyberdemon three rockets, fired over the attack
        // state even if the target leaves sight (documented).
        // Pain/death cancel (damageThing/killThing clear volley).
        if (thing.volleyLeft > 0) {
            if (--thing.volleyTics <= 0) {
                thing.volleyLeft--
                thing.volleyIndex++
                val pos = targetPos(thing.targetId)
                monsterVolley(thing, def, thing.volleyIndex,
                    pos?.first ?: thing.lastKnownXRaw,
                    pos?.second ?: thing.lastKnownYRaw,
                    pos?.third ?: thing.zRaw)
                thing.volleyTics = volleyInterval(thing.type)
            }
            applyThingMomentum(thing)
            return
        }
        // Sight waking on look-state expiry (documented idle frames
        // ~10 tics, spawn-reduced; D5 round 3 replaces the invented
        // (tic+id)%4 stagger). Friendly monsters wake on sight of a
        // hostile instead (M8-6).
        if (thing.phase == ThingPhase.IDLE) {
            if (thing.lookTics > 0) {
                thing.lookTics--
                applyThingMomentum(thing)
                return
            }
            thing.lookTics = def.idleFrameTics.coerceAtLeast(1) - 1
            // D5r13 sound waking at look expiry: a persistent
            // sector sound target wakes the monster (ambush
            // monsters instead gain full spatial alertness and
            // then wake on line of sight regardless of facing,
            // D5 round 4).
            if (!thing.friendly &&
                sectorIndexAt(thing.xRaw, thing.yRaw) in soundTargetSectors
            ) {
                if (thing.flags and 0x08 != 0) thing.alerted = true
                else wakeThing(thing, -2)
            }
            if (thing.phase == ThingPhase.IDLE) {
            val seesFoe = if (mbf21Active && thing.friendly) {
                val foe = acquireHostileTarget(thing)
                foe >= 0 && targetPos(foe)?.let { (fx, fy, fz) ->
                    lineOfSight(thing.xRaw, thing.yRaw,
                        thing.zRaw + ((def.height - 8) shl 16),
                        fx, fy, fz + (41 shl 16))
                } == true
            } else false
            if (!playerDead &&
                (seesFoe || (!thing.friendly &&
                    canSeePlayer(thing, ignoreFacing = thing.alerted || def.attackKind == AttackKind.ICON_SPAWN)))
            ) {
                wakeThing(thing, -2)
            } else {
                applyThingMomentum(thing)
                return
            }
            }
        }
        // Summoner elite graft: periodic Lost Soul, lifetime-capped
        // (was uncapped: ~12 free Lost Souls/min off-ledger).
        if (thing.hasGraft("Summoner") && tic % 175 == 0 && thing.targetId == -2 &&
            thing.eliteSummons < 4
        ) {
            thing.eliteSummons++
            spawnMonster(3006, thing.xRaw, thing.yRaw, elite = null, split = true)
        }
        // M6 active sound: deterministic stagger (~every 8s per
        // monster while chasing), no playsim RNG consumed.
        // D5 round 19 ran the documented active draw (3/256 per
        // Chase call, Eternity Wiki) isolated, blood excluded:
        // every placement collapsed FULL eight-death from 6977
        // (early 4167, no-attack-only 4934, late 3810) with mixed
        // WAKE, so the draw was reverted under the falsification
        // rule; see docs/phase01/D5-ROUND19.md. The activeSound
        // registry data (documented per-monster presence) is kept
        // inert. D5 round 20 blood sweep (assumed N=1/2/3 draws
        // per damaging hit on a monster, after pain roll; puff
        // parity at N=3; blood + this late active draw as the
        // compensating-consumer test at N=3 and N=1) falsified
        // every form on mixed WAKE (FULL 4594/4840/3875/3849/
        // 4662/6531 vs baseline 6977), all reverted; blood and
        // active draws remain unmodeled. See D5-ROUND20.md.
        // D5 round 25 runtime spawn scope (research candidate
        // 6, assumed one draw per runtime spawn): non-blood
        // spawns only (soul/boss/director spawnMonster, drop,
        // teleport fog, arch-vile flame) FULL 6977->5070;
        // blood+puff N=1 (after pain/kill, miss/wall/inanimate
        // puff) FULL 4082; full scope FULL 4167; full scope
        // with blood/puff before pain/kill FULL 4136. All
        // mixed WAKE, all reverted; runtime spawn draws remain
        // unmodeled beyond missile (round 11) and smoke
        // (round 12). See D5-ROUND25.md.
        if (thing.phase == ThingPhase.CHASE && thing.targetId != -1 &&
            (tic + thing.id * 37) % 280 == 0) {
            events += Event.MonsterActive(thing.id, thing.type)
        }
        val target = targetPos(thing.targetId)
        if (target == null) {
            // Target died/gone: friendly re-acquires a hostile;
            // hostile falls back to player if visible, else idle.
            thing.targetId = -1
            if (mbf21Active && thing.friendly) {
                thing.targetId = acquireHostileTarget(thing)
                if (thing.targetId < 0) {
                    thing.phase = ThingPhase.IDLE; applyThingMomentum(thing); return
                }
            } else if (!playerDead && canSeePlayer(thing)) thing.targetId = -2
            else { thing.phase = ThingPhase.IDLE; applyThingMomentum(thing); return }
        }
        val (tx, ty, tz) = targetPos(thing.targetId) ?: return
        val dist = distRaw(thing.xRaw, thing.yRaw, tx, ty)
        val eyeZ = thing.zRaw + ((def.height - 8) shl 16)
        val targetEyeZ = tz + (41 shl 16)
        val sees = lineOfSight(thing.xRaw, thing.yRaw, eyeZ, tx, ty, targetEyeZ)
        // D5r18 shadow: would footprint-elevated eye z flip sight?
        val shadowSees = shadowLos(thing, def, tx, ty, targetEyeZ, sees, 1)
        // lk-sg (D5 round 40 candidate, Glenn keep-call stack
        // integrated round 41): shotgun (type 9) hitscan monsters
        // refresh lastKnown only on chase-step tics, not every
        // tic; all other monsters keep every-tic refresh. The
        // refresh itself happens after stepDue is computed below.
        val lkSgDefer = thing.type == 9 && def.attackKind == AttackKind.HITSCAN
        val bits = if (mbf21Active) mbf21BitsOf(thing) else 0
        // Documented (D5 round 4): melee used under 64 units;
        // revenant decides under 196 but punches under 64.
        var meleeReach = (if (thing.type == 66) 196 else 64) shl 16
        if (mbf21Active && def.meleeRange > 0) {
            meleeReach = (thing.radius + def.meleeRange) shl 16
        }
        // LONGMELEE: revenant-style extended melee reach (approx).
        if (bits and Mbf21ThingBits.LONGMELEE != 0) meleeReach *= 2
        // D5 chase-step cadence: movement + attack decisions happen
        // on chase-frame steps, not every tic (documented state
        // cadence; frame duration is registry data). Legacy content
        // (chaseFrameTics=0) keeps continuous movement, decisions
        // staggered every 4 tics.
        val frameTics = def.chaseFrameTics
        val stepDue: Boolean = if (frameTics > 0) {
            if (thing.stepTics > 0) { thing.stepTics--; false }
            else {
                val fast = skill >= 5
                thing.stepTics = (if (fast) maxOf(1, frameTics / 2) else frameTics) - 1
                true
            }
        } else (tic + thing.id) % 4 == 0
        if (sees && (!lkSgDefer || stepDue)) {
            thing.lastKnownXRaw = tx; thing.lastKnownYRaw = ty
        }
        // Missile probability threshold (byte scale, documented
        // shape): falls with distance. D5 round 10: documented
        // half-distance form — cyberdemon, spiderdemon, revenant
        // and lost soul consider only half the distance (MBF21
        // RANGEHALF description of the vanilla hardcoding), and
        // the cyberdemon gets an additional boost at distance
        // (HIGHERMPROB); replaces the invented +48/+96 bonuses.
        // Curve constants labeled approximation.
        fun missileThreshold(): Int {
            var distUnits = dist shr 16
            if ((mbf21Active && bits and Mbf21ThingBits.RANGEHALF != 0) ||
                thing.type in setOf(7, 16, 66, 3006)) distUnits /= 2
            var t = (200 - distUnits / 8).coerceIn(16, 200)
            if (thing.type == 16) t += 48
            if (mbf21Active && bits and Mbf21ThingBits.HIGHERMPROB != 0) t += 48
            return t.coerceAtMost(240)
        }
        // SHORTMRANGE: no missile attack beyond 14*64 units.
        val missileInRange = bits and Mbf21ThingBits.SHORTMRANGE == 0 ||
            dist <= (896 shl 16)
        val fast = skill >= 5
        // Decision gates (D5 round 3): reaction time (justHit skips
        // it), attack-state recovery, and must-move-before-attacking
        // again (Nightmare exempt). Melee is checked on every chase
        // step; missile only at step-counter zero (documented).
        val reactionOk = thing.reactionTics <= 0 || thing.justHit
        val canDecide = stepDue && reactionOk && thing.attackCooldown <= 0 &&
            (!thing.justAttacked || fast) &&
            // D5r5 wake rung: chase only, never decide an attack.
            isolation != DemoIsolation.WAKE
        val decisionStep = canDecide && thing.stepCounter == 0
        // D5r18 shadow: attack-decision gate flip at elevated z.
        if (canDecide && shadowSees != null && shadowSees != sees) {
            zShadow.attackGateFlip++
        }

        // Icon of Sin spawner: periodic, not step-counter gated.
        if (def.attackKind == AttackKind.ICON_SPAWN) {
            if (sees && tic % 35 == 0) iconSpawn(thing)
            applyThingMomentum(thing)
            return
        }
        // Arch-vile: resurrect a nearby corpse before attacking.
        if (def.attackKind == AttackKind.ARCHVILE && decisionStep && sees) {
            val corpse = things.firstOrNull {
                it.phase == ThingPhase.DEAD && it.isMonster && it.type != 64 &&
                    distRaw(thing.xRaw, thing.yRaw, it.xRaw, it.yRaw) < (192 shl 16)
            }
            if (corpse != null) {
                corpse.health = corpse.definition?.hitPoints ?: 1
                corpse.phase = ThingPhase.CHASE
                corpse.solid = true
                corpse.targetId = thing.targetId
                if (mbf21Active) {
                    corpse.definition?.respawnFrame?.takeIf { it >= 0 }
                        ?.let { enterFrame(corpse, it) }
                }
                thing.attackCooldown = 35
                thing.justAttacked = true
                thing.justHit = false
                thing.stepCounter = rngPlaysim.nextInt(16)
                return
            }
        }
        if (canDecide && sees) {
            // Contract Breacher timeline 1: charge pattern (M10).
            val effectiveKind = if (sovereignActive &&
                def.sovereignBehavior == SovereignBehavior.BREACHER &&
                thing.sovereignState == 1
            ) AttackKind.CHARGE else def.attackKind
            // Queue an attack state; decision consumes the step
            // counter (re-roll 0..15) and justHit (documented).
            fun queueAttack(kind: Int, windup: Int) {
                thing.pendingAttackKind = kind
                thing.pendingAttackTics = windup
                thing.stepCounter = rngPlaysim.nextInt(16)
                thing.justHit = false
            }
            // Missile gate: justHit auto-passes with NO draw
            // (documented pain retaliation); otherwise one byte
            // against the distance threshold.
            fun missileGate(): Boolean =
                decisionStep && missileInRange &&
                    // Documented: arch-vile does not target beyond
                    // 896 units except in retaliation (justHit).
                    (def.attackKind != AttackKind.ARCHVILE ||
                        dist <= (896 shl 16) || thing.justHit) &&
                    (thing.justHit || rngPlaysim.nextByte() < missileThreshold())
            when (effectiveKind) {
                AttackKind.MELEE, AttackKind.EXPLODE -> {
                    if (dist <= meleeReach) {
                        queueAttack(1, def.meleeWindupTics); return
                    }
                }
                AttackKind.CHARGE -> {
                    if (dist <= meleeReach) {
                        monsterMelee(thing, def)
                        // D5 round 10 lost-soul target amnesia
                        // (documented): after attacking a monster,
                        // a lost soul forgets it and pursues the
                        // player again (single counterattack).
                        if (thing.type == 3006 && thing.targetId >= 0 &&
                            !thing.friendly) thing.targetId = -2
                        thing.attackCooldown = 24
                        thing.justAttacked = true
                        thing.justHit = false
                        return
                    }
                    if (dist < (512 shl 16) && missileGate()) {
                        chargeAt(thing, tx, ty, tz)
                        // D5r10 amnesia: counterattack launched,
                        // successful or not, monster target forgotten.
                        if (thing.type == 3006 && thing.targetId >= 0 &&
                            !thing.friendly) thing.targetId = -2
                        thing.attackCooldown = 35
                        thing.justAttacked = true
                        thing.stepCounter = rngPlaysim.nextInt(16)
                        thing.justHit = false
                        return
                    }
                }
                AttackKind.HITSCAN -> {
                    if (dist <= meleeReach && def.meleeDamage > 0) {
                        queueAttack(1, def.meleeWindupTics); return
                    }
                    if (missileGate()) {
                        queueAttack(2, def.missileWindupTics); return
                    }
                }
                AttackKind.PROJECTILE, AttackKind.PAIN_SPAWN, AttackKind.ARCHVILE -> {
                    if (dist <= meleeReach && def.meleeDamage > 0) {
                        queueAttack(1, def.meleeWindupTics); return
                    }
                    if (missileGate()) {
                        queueAttack(3, def.missileWindupTics); return
                    }
                }
                AttackKind.ICON_SPAWN -> {
                    if (tic % 35 == 0) iconSpawn(thing)
                    return
                }
                AttackKind.NONE -> Unit
            }
        }
        // Chase step: move toward target / last known position, then
        // step-counter bookkeeping (documented): counter decrements
        // per chase step; at zero the decision step re-rolls 0..15;
        // blocked at zero it goes negative (paralysis shape) until a
        // step succeeds, which re-rolls. A successful step clears
        // justAttacked and decrements the targeting threshold.
        // D5 keep-candidate integration (Glenn, 17 Dec 2026):
        // jhnonproj — at a decision step, non-projectile monsters
        // consume justHit before the chase step. Projectile-kind
        // monsters retain retaliation state. Census-justified keep:
        // FULL 6977 -> 9845, zero death regression, PLAYER/WAKE
        // byte-identical; 2 stuck cells are survival/divergence
        // artifacts (docs/phase01/D5-INTEGRATION-D3FAR256.md).
        if (decisionStep && def.attackKind != AttackKind.PROJECTILE) {
            thing.justHit = false
        }
        val goalX = if (sees) tx else thing.lastKnownXRaw
        val goalY = if (sees) ty else thing.lastKnownYRaw
        if (frameTics == 0 || stepDue) {
            val counterAtStart = thing.stepCounter
            val moved = moveMonsterToward(thing, def, goalX, goalY, tz)
            if (stepDue) {
                when {
                    counterAtStart < 0 ->
                        if (moved) thing.stepCounter = rngPlaysim.nextInt(16)
                    counterAtStart == 0 ->
                        thing.stepCounter =
                            if (moved) rngPlaysim.nextInt(16) else -1
                    else -> thing.stepCounter--
                }
                if (moved) {
                    thing.justAttacked = false
                    if (thing.thresholdTics > 0) thing.thresholdTics--
                }
            }
        }
        applyThingMomentum(thing)
    }





    private fun canSeePlayer(thing: ThingState, ignoreFacing: Boolean = false): Boolean {
        val def = thing.definition ?: return false
        val dist = distRaw(thing.xRaw, thing.yRaw, xRaw, yRaw)
        if (dist > (2048 shl 16)) return false
        // D5 round 3: partial invisibility does NOT affect sight
        // (documented); it offsets monster aim at attack execution
        // (monsterHitscan/monsterMissile). The invented sight draw
        // is removed.
        // Facing check unless close (documented sight behavior, approx).
        if (!ignoreFacing && dist > (64 shl 16)) {
            val facing = Angles.fromDegrees(thing.angleDegrees.toDouble())
            val dx = (xRaw - thing.xRaw).toLong(); val dy = (yRaw - thing.yRaw).toLong()
            val dot = dx * Angles.cos(facing).raw + dy * Angles.sin(facing).raw
            if (dot <= 0) return false
        }
        val eyeZ = thing.zRaw + ((def.height - 8) shl 16)
        val sees = lineOfSight(thing.xRaw, thing.yRaw, eyeZ, xRaw, yRaw, zRaw + (41 shl 16))
        // D5r18 shadow: wake-sight flip at footprint-elevated z.
        shadowLos(thing, def, xRaw, yRaw, zRaw + (41 shl 16), sees, 0)
        return sees
    }

    /** One chase step toward (gx, gy). Returns true if the thing
     *  actually displaced. D5 round 3 vanilla direction model:
     *  cadence monsters move in one of 8 directions, keep their
     *  current direction while it makes progress, and when blocked
     *  randomly pick another direction (one playsim draw) for a
     *  short while before reverting toward the target (documented
     *  monster movement). No axis-slide/sidestep pathfinding.
     *  Legacy continuous content keeps the pre-D5 slide. */
    private fun moveMonsterToward(
        thing: ThingState, def: ThingDefinition, gx: Int, gy: Int, gz: Int,
    ): Boolean {
        val dx = (gx - thing.xRaw).toLong(); val dy = (gy - thing.yRaw).toLong()
        val distUnits = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16))
        val oldX = thing.xRaw; val oldY = thing.yRaw
        var moved = false
        var desiredBlocked = false
        if (def.chaseFrameTics > 0) {
            var step = def.speed shl 16
            if (thing.hasGraft("Frenzied")) step = step * 3 / 2
            // Desired 8-way direction (diagonal unless one axis
            // dominates 2:1; threshold labeled approximation).
            // D5 round 9 experiments, both reverted: nearest-
            // direction quantization (22.5-degree half-sector)
            // regressed FULL 3603 -> 3127 (E4M6 554 -> 339), and
            // diagonal components scaled by 1/sqrt(2) regressed
            // FULL 3603 -> 2968; see docs/phase01/D5-ROUND9.md.
            // Full-component diagonal steps and the 2:1 threshold
            // stand until documented evidence says otherwise.
            val adx = kotlin.math.abs(dx); val ady = kotlin.math.abs(dy)
            val wantX = when {
                adx * 2 < ady -> 0
                dx > 0 -> 1; dx < 0 -> -1; else -> 0
            }
            val wantY = when {
                ady * 2 < adx -> 0
                dy > 0 -> 1; dy < 0 -> -1; else -> 0
            }
            val desired = DIR_INDEX[wantX + 1][wantY + 1]
            // D5 round 8 direction-persistence (move-count) model:
            // a chosen direction — desired toward the target, or a
            // random detour when blocked — is held for a short
            // while (moveCount steps) before re-choosing, per the
            // documented "randomly picks another direction to move
            // in for a short while until it reverts to heading
            // straight toward its target" (DoomWiki monster
            // behavior prose). One committed direction per step;
            // trial of alternatives happens only on re-choice after
            // a block. Duration draw labeled approximation.
            val candidates = mutableListOf<Int>()
            val current = thing.moveDir
            val persisting = thing.moveCount > 0 && current >= 0
            if (persisting) candidates += current
            else if (desired >= 0) candidates += desired
            var randomTried = false
            var pickDir = -1
            chaseStats.steps++
            chaseStats.holdBeforeSum += thing.moveCount
            var index = 0
            while (!moved) {
                if (index >= candidates.size) {
                    if (randomTried) break
                    randomTried = true
                    val startDir = rngPlaysim.nextInt(8)
                    // D5 round 7 experiment, reverted: trying the
                    // reverse direction last (documented 180-turn
                    // discouragement) worsened FULL aggregate
                    // survival in this candidate-trial model
                    // (3212 -> 2855 death tics); see
                    // docs/phase01/D5-ROUND7.md. The documented
                    // behavior needs the direction-persistence
                    // model, not candidate reordering.
                    chaseStats.sweep++
                    for (i in 0 until 8) {
                        val d = (startDir + i) % 8
                        if (d !in candidates) {
                            if (pickDir < 0) pickDir = d
                            candidates += d
                        }
                    }
                    if (index >= candidates.size) break
                }
                val dir = candidates[index++]
                chaseStats.trials++
                val nx = thing.xRaw + DIR_X[dir] * step
                val ny = thing.yRaw + DIR_Y[dir] * step
                if (tryMoveEntity(nx, ny, thing)) {
                    thing.xRaw = nx; thing.yRaw = ny
                    thing.moveDir = dir
                    thing.angleDegrees = dir * 45
                    moved = true
                    // Holding counts down per successful step; a
                    // freshly chosen direction starts a new short
                    // hold (0..15 draw, labeled approximation).
                    // D5 round 24 experiments, reverted: shared
                    // counter (hold from stepCounter, no re-choice
                    // draw) mixed WAKE, FULL 6977->3864; zero-
                    // crossing step-counter reset only when the
                    // attack check ran mixed WAKE, FULL 4430.
                    // Independent hold draw + reset on any
                    // successful step stand. See D5-ROUND24.md.
                    if (persisting && dir == current) thing.moveCount--
                    else thing.moveCount = rngPlaysim.nextInt(16)
                    when {
                        persisting && dir == current -> chaseStats.persist++
                        !randomTried && dir == desired -> chaseStats.desired++
                        else -> chaseStats.detour++
                    }
                    if (randomTried) {
                        if (dir == pickDir) chaseStats.pickHit++
                        else chaseStats.pickMissSaved++
                    }
                } else if (persisting && dir == current) {
                    chaseStats.blockedPersist++
                    if (dir == desired) desiredBlocked = true
                } else if (dir == desired) {
                    // D5r10: obstacle in the desired direction —
                    // a flyer climbs against it (see vertical).
                    desiredBlocked = true
                }
            }
            if (!moved) {
                chaseStats.noMove++
                if (randomTried) chaseStats.pickMissNoMove++
            }
            chaseStats.holdAfterSum += thing.moveCount
            if (!moved && desired >= 0) thing.angleDegrees = desired * 45
        } else {
            if (distUnits <= 0 || distUnits <= (thing.radius + 24)) {
                return false
            }
            // Legacy continuous scaling for extension content.
            var speedRaw = def.speed * 22937 // ~0.35 * 65536
            if (thing.hasGraft("Frenzied")) speedRaw = speedRaw * 3 / 2
            val stepX = (dx / distUnits * speedRaw / 65536).toInt()
            val stepY = (dy / distUnits * speedRaw / 65536).toInt()
            thing.angleDegrees = Math.toDegrees(
                kotlin.math.atan2(dy.toDouble(), dx.toDouble())
            ).toInt().let { if (it < 0) it + 360 else it }
            val nx = thing.xRaw + stepX; val ny = thing.yRaw + stepY
            when {
                tryMoveEntity(nx, ny, thing) -> { thing.xRaw = nx; thing.yRaw = ny; moved = true }
                tryMoveEntity(nx, thing.yRaw, thing) -> { thing.xRaw = nx; moved = true }
                tryMoveEntity(thing.xRaw, ny, thing) -> { thing.yRaw = ny; moved = true }
            }
        }
        checkWalkTriggers(oldX, oldY, thing.xRaw, thing.yRaw, monster = true, actor = thing)
        // Documented: monsters try to open doors they bump into
        // (manual non-key doors; locked doors stay locked here —
        // the documented locked-door opening is a linedef-side
        // quirk, labeled unmodeled).
        if (!moved && def.chaseFrameTics > 0) tryMonsterDoor(thing)
        // Vertical: flying things drift toward target height; others floor.
        // D5 round 9: documented flying restriction — elevation
        // change no faster than base movement speed (DoomWiki
        // monster behavior, flying movement), replacing the
        // invented 4-units-per-step cap.
        // D5 round 10: documented ceiling + climb-to-gain — a
        // flyer can only fly as high as the highest height it has
        // been on, and gains new altitude only by climbing up
        // against an obstacle. Modeled: rising above the attained
        // ceiling is allowed only on a step where horizontal
        // movement was blocked (climbing against the obstacle);
        // entering a higher-floor sector raises the ceiling to
        // that floor (height it has been on). Blocked-step form
        // labeled approximation.
        val sector = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw))
        if (sector != null) {
            if (def.flying) {
                if (thing.maxAltitudeRaw == Int.MIN_VALUE) {
                    thing.maxAltitudeRaw = thing.zRaw
                }
                // D5 round 16: flying bounds from
                // footprint floor/ceiling (opening form).
                val (floorRaw, ceilRaw) = bboxFloorCeil(
                    thing.xRaw, thing.yRaw, thing.radius, def.height,
                ) ?: (sector.floorRaw to sector.ceilRaw)
                // Height it has been on: footprint floor plus the
                // flyer's hover offset (spawn z form).
                if (floorRaw + (24 shl 16) > thing.maxAltitudeRaw) {
                    thing.maxAltitudeRaw = floorRaw + (24 shl 16)
                }
                // A room can be lower than the flyer for a while: a
                // ceiling that is still on its way up (E5M8), or a
                // floor that rose next to a low ceiling (E5M7).
                // There is no height to choose then: it rests on
                // the floor until there is room again.
                var want = (gz + (24 shl 16)).coerceIn(
                    floorRaw, maxOf(floorRaw, ceilRaw - (def.height shl 16)),
                )
                if (want > thing.maxAltitudeRaw && moved && !desiredBlocked) {
                    want = thing.maxAltitudeRaw.coerceAtLeast(floorRaw)
                }
                val rate = def.speed shl 16
                thing.zRaw += (want - thing.zRaw).coerceIn(-rate, rate)
                if (thing.zRaw > thing.maxAltitudeRaw) {
                    thing.maxAltitudeRaw = thing.zRaw
                }
            } else {
                // D5r16 experiment, reverted: chase settle on
                // footprint floor raised WAKE kills 45->57 and
                // earlier contact on MAP10/MAP22, but WAKE
                // sectors/stuck/items worsened and FULL
                // eight-death collapsed 6977->4334; mixed WAKE
                // signal does not carry it. Center settle stands.
                // D5 round 17 experiments, reverted: gravity
                // fall over tics (center step-up/footprint
                // landing FULL 6977->5510; center landing
                // 6977->5886; footprint fall with step-up only
                // on sector crossing 6977->5510) — WAKE kills
                // rose 40->47/50/48 and contact came earlier
                // on MAP10/MAP22, but WAKE sectors/stuck/items
                // worsened every form; mixed WAKE does not
                // carry it. Kept: center settle only when the
                // chase step actually displaced (ladder
                // identical), rise capped at documented step
                // height per chase step (ladder identical).
                if (moved) {
                    // D5 round 18 isolation (all reverted, see
                    // docs/phase01/D5-ROUND18.md): footprint
                    // settle alone reproduced the collapse
                    // (FULL 6977->4334); neutralizing LOS eye z
                    // to center floor did not recover it (4177);
                    // neutralizing the step gate to center floor
                    // recovered most (6216, WAKE sectors
                    // 162->194); both neutralized gave 7146 with
                    // 7/8 death tics identical to baseline and
                    // mixed WAKE. Elevated z harms through the
                    // step gate first, LOS eye second; center
                    // settle stands.
                    thing.zRaw = if (sector.floorRaw > thing.zRaw) {
                        minOf(sector.floorRaw,
                            thing.zRaw + (STEP_HEIGHT shl 16))
                    } else sector.floorRaw
                }
            }
        }
        return moved
    }



    private fun tryMoveEntity(nx: Int, ny: Int, self: ThingState): Boolean {
        val def = self.definition
        val height = def?.height ?: 56
        // D5 round 16: footprint floor/ceiling for
        // entity destination checks (same documented square
        // shape as round 15 player), judged on WAKE.
        val (floorRaw, ceilRaw) = bboxFloorCeil(nx, ny, self.radius, height) ?: return false
        if (ceilRaw - floorRaw < height shl 16) return false
        if (def?.flying != true && floorRaw - self.zRaw > STEP_HEIGHT shl 16) {
            // D5r18 shadow: step gate that footprint-elevated z
            // would pass (movement amplification candidate).
            if (self.isMonster) {
                val delta = footprintDeltaRaw(self)
                if (delta > 0) {
                    val center = sectors.getOrNull(
                        sectorIndexAt(self.xRaw, self.yRaw))
                    val elevatedZ = if (center == null) self.zRaw
                        else maxOf(self.zRaw, center.floorRaw + delta)
                    if (floorRaw - elevatedZ <= STEP_HEIGHT shl 16) {
                        zShadow.stepGateFlip++
                    }
                }
            }
            return false
        }
        for (lineIndex in linesNear(nx, ny, nx, ny, self.radius + 1)) {
            val line = map.linedefs[lineIndex]
            if (line.blockMonsters) {
                val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
                if (segmentHitsBox(nx, ny, self.radius shl 16, v1.x, v1.y, v2.x, v2.y)) return false
            }
            if (entityLineBlocks(lineIndex, nx, ny, self)) return false
        }
        for (other in things) {
            if (other === self || !other.solid || !other.alive) continue
            if (other.phase == ThingPhase.PROJECTILE) continue
            val ddx = kotlin.math.abs((nx - other.xRaw).toLong() shr 16)
            val ddy = kotlin.math.abs((ny - other.yRaw).toLong() shr 16)
            val r = (self.radius + other.radius).toLong()
            if (ddx < r && ddy < r) {
                // D5r18 experiment, reverted: documented 3D bbox
                // vertical-overlap requirement on the entity side
                // (round 6 player side) gave mixed WAKE (kills
                // 40->41, stuck 1490->1291, but sectors 163->156,
                // items 95->86; FULL 6977->7113). Mixed WAKE does
                // not carry it; z-insensitive entity collision
                // stands, shadow counter kept.
                val otherTop = other.zRaw +
                    ((other.definition?.height ?: 56) shl 16)
                if (otherTop <= self.zRaw ||
                    other.zRaw >= self.zRaw + (height shl 16)
                ) zShadow.thingBlockNoZOverlap++
                return false
            }
        }
        // Player blocks monsters (and vice versa handled in tryMove).
        val pdx = kotlin.math.abs((nx - xRaw).toLong() shr 16)
        val pdy = kotlin.math.abs((ny - yRaw).toLong() shr 16)
        val pr = (self.radius + PLAYER_RADIUS).toLong()
        if (pdx < pr && pdy < pr) {
            if (zRaw + (PLAYER_HEIGHT shl 16) <= self.zRaw ||
                zRaw >= self.zRaw + (height shl 16)
            ) zShadow.thingBlockNoZOverlap++
            return false
        }
        return true
    }

    private fun entityLineBlocks(lineIndex: Int, px: Int, py: Int, self: ThingState): Boolean {
        val line = map.linedefs[lineIndex]
        val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
        val radiusRaw = self.radius shl 16
        if (px < (minOf(v1.x, v2.x) shl 16) - radiusRaw) return false
        if (px > (maxOf(v1.x, v2.x) shl 16) + radiusRaw) return false
        if (py < (minOf(v1.y, v2.y) shl 16) - radiusRaw) return false
        if (py > (maxOf(v1.y, v2.y) shl 16) + radiusRaw) return false
        if (!segmentHitsBox(px, py, radiusRaw, v1.x, v1.y, v2.x, v2.y)) return false
        if (line.impassable || !line.twoSided) return true
        // MBF21 linedef flag 4096: block land monsters (flyers pass).
        if (mbf21Active && line.flags and 4096 != 0 &&
            self.definition?.flying != true
        ) return true
        val height = self.definition?.height ?: 56
        val a = sectors[sides[line.side0].sector]
        val b = sectors[sides[line.side1].sector]
        val openingFloor = maxOf(a.floorRaw, b.floorRaw)
        val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
        if (openingCeil - openingFloor < height shl 16) return true
        if (self.definition?.flying != true && openingFloor - self.zRaw > STEP_HEIGHT shl 16) return true
        return false
    }

    /**
     * Corpse physics (Glenn, 29 Dec 2026: dead enemies floated
     * mid-air). The DEAD phase previously ran no momentum or
     * gravity at all, so a flying monster killed at its +24 spawn
     * altitude (or any monster killed with upward momentum / over
     * a floor that later dropped) hung in the air forever.
     * Corpses now slide with friction and fall under gravity to
     * the center-sector floor; a floor rising under a corpse
     * carries it up. Center floor, not footprint (reviewer r80):
     * footprint is the highest floor touching the radius, so a
     * grounded corpse beside a step would pop up onto it.
     */
    private fun updateCorpse(thing: ThingState) {
        if (thing.momXRaw != 0 || thing.momYRaw != 0) {
            val nx = thing.xRaw + thing.momXRaw
            val ny = thing.yRaw + thing.momYRaw
            if (tryMoveEntity(nx, ny, thing)) { thing.xRaw = nx; thing.yRaw = ny }
            else { thing.momXRaw = 0; thing.momYRaw = 0 }
            thing.momXRaw = (thing.momXRaw.toLong() * 59392 shr 16).toInt()
            thing.momYRaw = (thing.momYRaw.toLong() * 59392 shr 16).toInt()
        }
        val sector = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw)) ?: return
        val floorRaw = sector.floorRaw
        if (thing.zRaw > floorRaw || thing.momZRaw > 0) {
            val gravity = if (mbf21Active &&
                mbf21BitsOf(thing) and Mbf21ThingBits.LOGRAV != 0
            ) GRAVITY_RAW / 8 else GRAVITY_RAW
            thing.momZRaw -= gravity
            thing.zRaw += thing.momZRaw
            val ceilRaw = sector.ceilRaw - ((thing.definition?.height ?: 56) shl 16)
            if (thing.zRaw > ceilRaw && ceilRaw > floorRaw) {
                thing.zRaw = ceilRaw; thing.momZRaw = minOf(thing.momZRaw, 0)
            }
            if (thing.zRaw <= floorRaw) {
                thing.zRaw = floorRaw; thing.momZRaw = 0
            }
        } else if (thing.zRaw < floorRaw) {
            // Floor rose under the corpse (lift): carry it up.
            thing.zRaw = floorRaw; thing.momZRaw = 0
        } else {
            thing.momZRaw = 0
        }
    }

    private fun applyThingMomentum(thing: ThingState) {
        if (thing.momXRaw == 0 && thing.momYRaw == 0 && thing.momZRaw == 0) return
        val nx = thing.xRaw + thing.momXRaw; val ny = thing.yRaw + thing.momYRaw
        if (tryMoveEntity(nx, ny, thing)) { thing.xRaw = nx; thing.yRaw = ny }
        else { thing.momXRaw = 0; thing.momYRaw = 0 }
        thing.momXRaw = (thing.momXRaw.toLong() * 59392 shr 16).toInt()
        thing.momYRaw = (thing.momYRaw.toLong() * 59392 shr 16).toInt()
        val sector = sectors.getOrNull(sectorIndexAt(thing.xRaw, thing.yRaw)) ?: return
        if (thing.definition?.flying != true) {
            // D5 round 16: momentum support on
            // footprint floor (opening form), not center floor.
            val floorRaw = bboxFloorCeil(
                thing.xRaw, thing.yRaw, thing.radius,
                thing.definition?.height ?: 56,
            )?.first ?: sector.floorRaw
            thing.zRaw = maxOf(floorRaw, thing.zRaw + thing.momZRaw)
            if (thing.zRaw <= floorRaw) thing.momZRaw = 0
            else {
                // LOGRAV: 1/8 gravity (documented MBF21 value).
                val gravity = if (mbf21Active &&
                    mbf21BitsOf(thing) and Mbf21ThingBits.LOGRAV != 0
                ) GRAVITY_RAW / 8 else GRAVITY_RAW
                thing.momZRaw -= gravity
            }
        }
    }

    private fun chargeAt(thing: ThingState, tx: Int, ty: Int, tz: Int) {
        val dx = (tx - thing.xRaw).toLong(); val dy = (ty - thing.yRaw).toLong()
        val dist = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
        val speed = 20 shl 16 // documented lost-soul charge, approx
        thing.momXRaw = (dx / dist * speed / 65536).toInt()
        thing.momYRaw = (dy / dist * speed / 65536).toInt()
        thing.momZRaw = (((tz - thing.zRaw).toLong() / dist) * 20).toInt()
        // D5 round 11: lost souls enter skull-fly charge state
        // (documented); extension chargers (Chainbreaker) keep
        // plain momentum behavior.
        if (thing.type == 3006) thing.charging = true
    }

    /** End a lost-soul charge on collision (D5 round 11,
     *  documented): momentum zeroed, back to spawn (idle) state
     *  with a fresh look countdown before it can re-acquire. */
    private fun endCharge(thing: ThingState) {
        thing.charging = false
        thing.momXRaw = 0; thing.momYRaw = 0; thing.momZRaw = 0
        thing.phase = ThingPhase.IDLE
        thing.lookTics = (thing.definition?.idleFrameTics ?: 10).coerceAtLeast(1) - 1
        thing.justAttacked = true
    }

    /** Skull-fly movement (D5 round 11, documented): missile-like,
     *  no friction, no decisions; collision with a wall, actor or
     *  object ends the charge (actor takes charge damage 3-24);
     *  floor/ceiling contact bounces. Two half-steps so the
     *  20 u/tic charge cannot tunnel past thin obstacles. */
    private fun updateCharging(thing: ThingState) {
        val oldX = thing.xRaw; val oldY = thing.yRaw
        repeat(2) {
            if (!thing.charging) return@repeat
            val nx = thing.xRaw + thing.momXRaw / 2
            val ny = thing.yRaw + thing.momYRaw / 2
            val nz = thing.zRaw + thing.momZRaw / 2
            // Actor/object collision at the destination (bbox
            // overlap with vertical overlap, D5 round 4 shape).
            // Pickups/decorations stop the charge without damage
            // (documented object crossing).
            var hitActor = Int.MIN_VALUE
            var hitObject = false
            if (!playerDead) {
                val pdx = kotlin.math.abs((nx - xRaw).toLong() shr 16)
                val pdy = kotlin.math.abs((ny - yRaw).toLong() shr 16)
                if (pdx < thing.radius + PLAYER_RADIUS &&
                    pdy < thing.radius + PLAYER_RADIUS &&
                    nz < zRaw + (PLAYER_HEIGHT shl 16) &&
                    nz + ((thing.definition?.height ?: 56) shl 16) > zRaw
                ) hitActor = -2
            }
            if (hitActor == Int.MIN_VALUE) {
                for (other in things) {
                    if (other === thing || !other.alive) continue
                    if (other.phase == ThingPhase.PROJECTILE) continue
                    val ddx = kotlin.math.abs((nx - other.xRaw).toLong() shr 16)
                    val ddy = kotlin.math.abs((ny - other.yRaw).toLong() shr 16)
                    if (ddx >= thing.radius + other.radius ||
                        ddy >= thing.radius + other.radius) continue
                    val otherH = other.definition?.height ?: 56
                    if (nz >= other.zRaw + (otherH shl 16) ||
                        nz + ((thing.definition?.height ?: 56) shl 16) <= other.zRaw
                    ) continue
                    if (other.isMonster) { hitActor = other.id; break }
                    hitObject = true; break
                }
            }
            when {
                hitActor != Int.MIN_VALUE -> {
                    damageTarget(hitActor, rollDamage(24), thing.id)
                    endCharge(thing)
                }
                hitObject -> endCharge(thing)
                !tryMoveEntity(nx, ny, thing) -> endCharge(thing)
                else -> {
                    thing.xRaw = nx; thing.yRaw = ny; thing.zRaw = nz
                    val sector = sectors.getOrNull(
                        sectorIndexAt(thing.xRaw, thing.yRaw))
                    if (sector != null) {
                        val height = (thing.definition?.height ?: 56) shl 16
                        // D5 round 16: charge bounce on
                        // footprint floor/ceiling (opening form).
                        val (floorRaw, ceilRaw) = bboxFloorCeil(
                            thing.xRaw, thing.yRaw, thing.radius,
                            thing.definition?.height ?: 56,
                        ) ?: (sector.floorRaw to sector.ceilRaw)
                        if (thing.zRaw < floorRaw) {
                            thing.zRaw = floorRaw
                            thing.momZRaw = kotlin.math.abs(thing.momZRaw)
                        } else if (thing.zRaw > ceilRaw - height) {
                            thing.zRaw = ceilRaw - height
                            thing.momZRaw = -kotlin.math.abs(thing.momZRaw)
                        }
                        if (thing.zRaw > thing.maxAltitudeRaw) {
                            thing.maxAltitudeRaw = thing.zRaw
                        }
                    }
                }
            }
        }
        checkWalkTriggers(oldX, oldY, thing.xRaw, thing.yRaw,
            monster = true, actor = thing)
    }

    /** Monster bump-opens a manual non-key door (documented). */
    private fun tryMonsterDoor(thing: ThingState) {
        for (lineIndex in linesNear(
            thing.xRaw, thing.yRaw, thing.xRaw, thing.yRaw, thing.radius + 17)) {
            val special = lineSpecials[lineIndex]
            if (special == 0) continue
            val def = resolveSpecial(special) ?: continue
            if (def.trigger != SpecialTrigger.USE) continue
            if (def.kind != SpecialKind.DOOR || def.tagged || def.key != null) continue
            val line = map.linedefs[lineIndex]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            if (distanceToSegmentRaw(thing.xRaw, thing.yRaw, v1.x, v1.y, v2.x, v2.y) <=
                (thing.radius + 16) shl 16) {
                activate(lineIndex, def, actor = thing)
                return
            }
        }
    }

    /** Volley interval tics (frame-derived, labeled approx). */
    private fun volleyInterval(type: Int): Int = if (type == 67) 10 else 7

    /** One staggered volley burst. Mancubus documented pattern:
     *  burst 1 straight+right, 2 straight+left, 3 left+right
     *  (spread magnitude labeled approx). Cyberdemon/tyrant: one
     *  rocket per burst, three bursts. */
    private fun monsterVolley(
        thing: ThingState, def: ThingDefinition, index: Int,
        tx: Int, ty: Int, tz: Int,
    ) {
        val spreads = if (thing.type == 67) when (index) {
            0 -> listOf(0, -8); 1 -> listOf(0, 8); else -> listOf(8, -8)
        } else listOf(0)
        for (spread in spreads) {
            spawnProjectile(
                fromX = thing.xRaw, fromY = thing.yRaw,
                fromZ = thing.zRaw + ((def.height - 16) shl 16),
                targetX = tx, targetY = ty, targetZ = tz + (32 shl 16),
                speedUnits = def.missileSpeed.coerceAtLeast(1),
                damageMax = def.missileDamage,
                ownerId = thing.id,
                splashRadius = def.projectileSplashRadius,
                splashDamage = def.projectileSplashDamage,
                spreadDegrees = spread,
            )
        }
    }

    private fun monsterMelee(thing: ThingState, def: ThingDefinition) {
        // D5r18 shadow: z-insensitive execution at footprint delta.
        if (footprintDeltaRaw(thing) > 0) zShadow.execDeltaMelee++
        // Documented punch range under 64 units at execution
        // (revenant decision reach 196 does not extend the punch).
        val pos = targetPos(thing.targetId)
        if (pos != null && def.attackKind != AttackKind.EXPLODE &&
            distRaw(thing.xRaw, thing.yRaw, pos.first, pos.second) > (64 shl 16)) return
        val damage = rollDamage(def.meleeDamage)
        if (def.attackKind == AttackKind.EXPLODE) {
            explodeAt(thing.xRaw, thing.yRaw, thing.zRaw, 96, def.meleeDamage, thing.id)
            killThing(thing, thing.id, gib = true)
            return
        }
        damageTarget(thing.targetId, damage, thing.id)
    }

    private fun monsterHitscan(thing: ThingState, def: ThingDefinition) {
        if (footprintDeltaRaw(thing) > 0) zShadow.execDeltaHitscan++
        val (tx, ty, _) = targetPos(thing.targetId) ?: return
        val dist = distRaw(thing.xRaw, thing.yRaw, tx, ty) shr 16
        // Accuracy falls with distance (documented behavior, approx).
        // Pellet bursts are registry data (shotgun/chaingunner 3;
        // Mindweaver super-chaingun burst at ID24 compat, M9).
        val pellets = if (thing.type in 36864..36917 && !id24Active) 1
            else def.hitscanPellets.coerceAtLeast(1)
        val perPellet = maxOf(5, def.missileDamage / pellets)
        // D5 documented monster dispersal (std ~9 deg, max +-22 deg:
        // 4x the player dispersal scale) against target angular size: lateral offset at the
        // target must fall inside its radius. Sniper graft halves
        // the offset (extension behavior, labeled).
        val targetRadius = if (thing.targetId == -2) PLAYER_RADIUS
            else things.firstOrNull { it.id == thing.targetId }?.radius ?: 20
        // Documented partial invisibility: monster hitscan aim is
        // offset by an additional random +-45 degrees (D5 round 3).
        val invisibleTarget = thing.targetId == -2 &&
            powerupTics.containsKey("invisibility")
        repeat(pellets) {
            var lateral = dist.toLong() *
                kotlin.math.abs(rngPlaysim.nextByte() - rngPlaysim.nextByte()) / 652
            if (invisibleTarget) {
                lateral += dist.toLong() *
                    kotlin.math.abs(rngPlaysim.nextByte() - rngPlaysim.nextByte()) / 326
            }
            if (thing.hasGraft("Sniper")) lateral /= 2
            if (lateral <= targetRadius) {
                damageTarget(thing.targetId, rollDamage(perPellet), thing.id)
            }
        }
    }

    private fun monsterMissile(thing: ThingState, def: ThingDefinition, tx: Int, ty: Int, tz: Int) {
        if (footprintDeltaRaw(thing) > 0) zShadow.execDeltaMissile++
        when (def.attackKind) {
            AttackKind.PAIN_SPAWN -> {
                // D5 round 12: documented pain-elemental spawn —
                // the lost soul begins its existence with a charge
                // forward at the elemental's target (DoomWiki pain
                // elemental prose), in vanilla, not only under the
                // MBF beta emulation. Spawned just clear of the
                // elemental's bbox toward the target (offset form
                // labeled approximation) at the elemental's height.
                // Documented cap: with 21 or more lost souls in the
                // level the attack produces nothing.
                if (things.count { it.type == 3006 && it.alive } >= 21) return
                val goal = targetPos(thing.targetId)
                val (sx, sy) = if (goal != null) {
                    val dx = (goal.first - thing.xRaw).toLong()
                    val dy = (goal.second - thing.yRaw).toLong()
                    val dist = isqrt((dx shr 16) * (dx shr 16) +
                        (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
                    val off = (thing.radius + 17).toLong() shl 16
                    (thing.xRaw + (dx / dist * off / 65536).toInt()) to
                        (thing.yRaw + (dy / dist * off / 65536).toInt())
                } else thing.xRaw to thing.yRaw
                spawnMonster(3006, sx, sy, elite = null, split = true)
                    ?.also {
                        it.targetId = thing.targetId; it.phase = ThingPhase.CHASE
                        it.friendly = thing.friendly
                        it.zRaw = thing.zRaw
                        it.maxAltitudeRaw = maxOf(it.maxAltitudeRaw, it.zRaw)
                        goal?.let { (gx, gy, gz) -> chargeAt(it, gx, gy, gz) }
                    }
            }
            AttackKind.ARCHVILE -> {
                // Documented: flame always hits only if line of
                // sight holds when the attack finishes; hiding
                // behind an obstacle avoids it (D5 round 4).
                val eyeZ = thing.zRaw + ((def.height - 8) shl 16)
                val archSees = lineOfSight(thing.xRaw, thing.yRaw, eyeZ,
                    tx, ty, tz + (41 shl 16))
                // D5r18 shadow: arch-vile flame LOS flip.
                shadowLos(thing, def, tx, ty, tz + (41 shl 16), archSees, 3)
                if (archSees) {
                    damageTarget(thing.targetId, 20 + rollDamage(70), thing.id)
                }
            }
            else -> {
                // Staggered volleys (D5 round 4): mancubus 3 bursts
                // of 2, cyberdemon/tyrant 3 rockets — first burst
                // now, rest over the attack state.
                if (thing.type == 67 || thing.type == 16 ||
                    thing.type in 36869..36871) {
                    monsterVolley(thing, def, 0, tx, ty, tz)
                    thing.volleyLeft = 2
                    thing.volleyIndex = 0
                    thing.volleyTics = volleyInterval(thing.type)
                    return
                }
                // Volley/splash/homing/burn are registry data (M9);
                // ID24-range behavior polish gates on ID24 compat so
                // lower levels keep M8 behavior for the same map.
                val id24Thing = thing.type in 36864..36917
                val polish = !id24Thing || id24Active
                val count = if (polish) def.burstCount.coerceAtLeast(1) else 1
                // Documented partial invisibility: monster missile
                // aim offset by random +-22.5 degrees (not homing,
                // not arch-vile flame; D5 round 3).
                val invisSpread = if (thing.targetId == -2 &&
                    powerupTics.containsKey("invisibility") &&
                    !def.homingProjectile
                ) (rngPlaysim.nextByte() - rngPlaysim.nextByte()) * 45 / 512 else 0
                for (i in 0 until count) {
                    val spread = (i - (count - 1) / 2) * 8 + invisSpread
                    // D5 round 11 revenant missile parity
                    // (documented): the missile homes only when
                    // its initial state ends on an even tic. The
                    // initial state (duration 2) is shortened by
                    // up to three tics, floored to one, by a
                    // playsim draw — so a missile fired on an even
                    // tic is guided only 25% of the time and one
                    // fired on an odd tic unguided 25% (DoomWiki
                    // revenant prose). Draw form (byte and 3) and
                    // steering rate labeled approximation; smoke-
                    // trail draws unmodeled.
                    val homing = if (polish && def.homingProjectile &&
                        thing.type == 66) {
                        val duration = maxOf(1,
                            2 - (rngPlaysim.nextByte() and 3))
                        (tic + duration) % 2 == 0
                    } else polish && def.homingProjectile
                    spawnProjectile(
                        fromX = thing.xRaw, fromY = thing.yRaw,
                        // D5 round 12: revenant missiles uniquely spawn
                        // 16 units above the center of the body
                        // (documented, shoulder launchers): height 56
                        // -> z+44, not the generic z+(height-16)=z+40.
                        fromZ = thing.zRaw + ((if (thing.type == 66)
                            def.height / 2 + 16 else def.height - 16) shl 16),
                        targetX = tx, targetY = ty, targetZ = tz + (32 shl 16),
                        speedUnits = ((if (mbf21Active && skill >= 5 &&
                            def.fastSpeed > 0) def.fastSpeed else def.missileSpeed) *
                            if (thing.hasGraft("Sniper")) 3 else 2 / 2)
                            .coerceAtLeast(1),
                        damageMax = def.missileDamage,
                        ownerId = thing.id,
                        splashRadius = if (polish) def.projectileSplashRadius else 0,
                        splashDamage = if (polish) def.projectileSplashDamage else 0,
                        homing = homing,
                        spawnDrawConsumed = thing.type == 66 &&
                            polish && def.homingProjectile,
                        spreadDegrees = spread,
                        burnTics = if (polish) def.projectileBurnTics else 0,
                    )
                }
            }
        }
    }

    private fun iconSpawn(icon: ThingState) {
        val pool = listOf(3004, 9, 3001, 3002, 3006, 3005, 69, 65, 66, 67, 68, 71, 64)
            .filter { registries.things[ThingId(it)] != null }
        if (pool.isEmpty()) return
        val type = pool[rngPlaysim.nextInt(pool.size)]
        val anchors = map.things.filter { it.type == 89 }
        val anchor = anchors.getOrNull(rngPlaysim.nextInt(anchors.size.coerceAtLeast(1)))
        val sx = anchor?.let { it.x shl 16 } ?: icon.xRaw
        val sy = anchor?.let { it.y shl 16 } ?: icon.yRaw
        spawnMonster(type, sx, sy, elite = null, split = true)?.also {
            it.targetId = -2; it.phase = ThingPhase.CHASE
        }
    }

    fun spawnMonster(type: Int, xRawPos: Int, yRawPos: Int, elite: String?, split: Boolean): ThingState? {
        val def = registries.things[ThingId(type)] ?: return null
        val thing = ThingState(
            nextThingId++, xRawPos, yRawPos, 0, type, 7, def.radius,
            solid = true, definition = def,
        )
        val sector = sectorIndexAt(xRawPos, yRawPos)
        thing.zRaw = if (sector >= 0) sectors[sector].floorRaw else 0
        if (def.flying) thing.zRaw += 24 shl 16
        thing.maxAltitudeRaw = thing.zRaw
        thing.eliteGraft = elite
        thing.splitDone = split
        if (sovereignActive && def.sovereignBehavior != SovereignBehavior.NONE) {
            sovereignStatePresent = true
            // Director/fixture spawns arrive emerged, not burrowed.
            if (def.sovereignBehavior == SovereignBehavior.GRAVER) thing.sovereignState = 1
        }
        if (elite != null) thing.health = def.hitPoints * 3 / 2
        if (mbf21Active) {
            thing.friendly = def.friendly
            if (def.initialFrame >= 0 &&
                registries.dehacked.frameDefs.containsKey(def.initialFrame)
            ) {
                thing.frame = def.initialFrame
                thing.frameTics = frameDuration(def.initialFrame)
            }
            if (thing.friendly || thing.frameDriven) mbf21StatePresent = true
        }
        things += thing
        return thing
    }

    private fun spawnProjectile(
        fromX: Int, fromY: Int, fromZ: Int,
        targetX: Int, targetY: Int, targetZ: Int,
        speedUnits: Int, damageMax: Int, ownerId: Int,
        splashRadius: Int = 0, splashDamage: Int = 0,
        homing: Boolean = false, spreadDegrees: Int = 0, bfgTracers: Int = 0,
        burnTics: Int = 0, lifeTics: Int = 0,
        spawnDrawConsumed: Boolean = false,
    ): ThingState {
        // D5 round 11: documented missile spawn —
        // every missile's initial state is shortened by up to
        // three tics (floored to one) by a playsim draw, for
        // animation variation (DoomWiki revenant prose, stated
        // for missiles generally). Revenant parity above already
        // consumed this draw.
        if (!spawnDrawConsumed) rngPlaysim.nextByte()
        val proj = ThingState(
            nextThingId++, fromX, fromY, 0, -1, 0, 6, solid = false, definition = null,
        )
        proj.phase = ThingPhase.PROJECTILE
        proj.zRaw = fromZ
        val dx = (targetX - fromX).toLong(); val dy = (targetY - fromY).toLong()
        val dz = (targetZ - fromZ).toLong()
        val distSq = (dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16)
        val distXY = isqrt(distSq).coerceAtLeast(1)
        // D5 keep-candidate integration (Glenn, 17 Dec 2026):
        // d3far256 — monster projectiles (ownerId >= 0) launched
        // beyond 256 horizontal units use the 3D distance as the
        // momentum denominator (XY and Z), slowing far shots with
        // vertical separation. Player projectiles and near shots
        // keep the horizontal denominator exactly.
        val dist = if (ownerId >= 0 && distXY > 256) {
            isqrt(distSq + (dz shr 16) * (dz shr 16)).coerceAtLeast(1)
        } else distXY
        var momX = dx / dist * speedUnits
        var momY = dy / dist * speedUnits
        if (spreadDegrees != 0) {
            val a = Angles.fromDegrees(spreadDegrees.toDouble())
            val cos = Angles.cos(a).raw.toLong(); val sin = Angles.sin(a).raw.toLong()
            val rx = (momX * cos - momY * sin) shr 16
            val ry = (momX * sin + momY * cos) shr 16
            momX = rx; momY = ry
        }
        proj.momXRaw = momX.toInt(); proj.momYRaw = momY.toInt()
        proj.momZRaw = (dz / dist * speedUnits).toInt()
        proj.projDamageMax = damageMax
        proj.projSplashRadius = splashRadius
        proj.projSplashDamage = splashDamage
        proj.projOwnerId = ownerId
        proj.projHoming = homing
        proj.projBfgTracers = bfgTracers
        proj.projBurnTics = burnTics
        proj.projLifeTics = if (lifeTics > 0) lifeTics else 35 * 10
        if (mbf21Active) {
            val owner = things.firstOrNull { it.id == ownerId }
            proj.projOwnerDef = owner?.definition
            proj.friendly = owner?.friendly == true
            proj.projRip = owner != null &&
                mbf21BitsOf(owner) and Mbf21ThingBits.RIP != 0
            if (owner != null && owner.tracerId != -1) proj.tracerId = owner.tracerId
        }
        things += proj
        return proj
    }

    private fun updateProjectile(proj: ThingState) {
        if (--proj.projLifeTics <= 0) { proj.phase = ThingPhase.REMOVED; return }
        if (proj.projHoming && tic % 4 == 0) {
            // D5 round 12: revenant tracer steering acts only on
            // every fourth tic (documented parity behavior: the
            // seek action runs on tics divisible by four, which is
            // why spawn parity decides homing at all). Bend rate
            // toward the player remains labeled approximation.
            // The same action spawns the gray smoke puff; smoke
            // trail spawns consume playsim RNG (documented), one
            // draw per puff here (count/form labeled approximation).
            rngPlaysim.nextByte()
            val dx = (xRaw - proj.xRaw).toLong(); val dy = (yRaw - proj.yRaw).toLong()
            val dist = isqrt((dx shr 16) * (dx shr 16) + (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
            val wantX = (dx / dist * 10).toInt(); val wantY = (dy / dist * 10).toInt()
            proj.momXRaw += (wantX - proj.momXRaw) / 8
            proj.momYRaw += (wantY - proj.momYRaw) / 8
        }
        // Sub-step so fast projectiles cannot tunnel (M3-6 fuzz).
        val steps = 4
        repeat(steps) {
            if (proj.phase != ThingPhase.PROJECTILE) return
            val nx = proj.xRaw + proj.momXRaw / steps
            val ny = proj.yRaw + proj.momYRaw / steps
            val nz = proj.zRaw + proj.momZRaw / steps
            // Thing hit?
            for (other in things) {
                if (other === proj || !other.alive || other.phase == ThingPhase.PROJECTILE) continue
                if (other.id == proj.projOwnerId) continue
                if (other.definition?.pickupKind?.let { it != PickupKind.NONE } == true) continue
                if (mbf21Active) {
                    // Friendly projectiles pass friendly things.
                    if (proj.friendly && other.friendly) continue
                    // Projectile group: same positive group is immune;
                    // negative group harms species (no immunity).
                    val ownerGroup = proj.projOwnerDef?.projectileGroup ?: 0
                    if (ownerGroup > 0 &&
                        other.definition?.projectileGroup == ownerGroup
                    ) continue
                    if (proj.projRip && other.id in proj.projHitIds) continue
                }
                val ddx = (nx - other.xRaw).toLong() shr 16
                val ddy = (ny - other.yRaw).toLong() shr 16
                val r = (other.radius + 6).toLong()
                if (ddx * ddx + ddy * ddy < r * r &&
                    nz >= other.zRaw && nz <= other.zRaw + ((other.definition?.height ?: 56) shl 16)
                ) {
                    if (mbf21Active && proj.projRip) {
                        // RIP: damage and continue through the target.
                        proj.projHitIds += other.id
                        damageTarget(other.id, rollDamage(proj.projDamageMax), proj.projOwnerId)
                        continue
                    }
                    projectileImpact(proj, other.id)
                    return
                }
            }
            // Player hit? (friendly projectiles never hit the player)
            if (proj.projOwnerId != -2 && !playerDead &&
                !(mbf21Active && proj.friendly)
            ) {
                val ddx = (nx - xRaw).toLong() shr 16
                val ddy = (ny - yRaw).toLong() shr 16
                val r = (PLAYER_RADIUS + 6).toLong()
                if (ddx * ddx + ddy * ddy < r * r && nz >= zRaw && nz <= zRaw + (PLAYER_HEIGHT shl 16)) {
                    projectileImpact(proj, -2)
                    return
                }
            }
            // Wall/floor/ceiling hit?
            val sector = sectors.getOrNull(sectorIndexAt(nx, ny))
            if (sector == null || nz < sector.floorRaw || nz > sector.ceilRaw ||
                projectileLineBlocks(proj, nx, ny)
            ) {
                proj.xRaw = nx; proj.yRaw = ny; proj.zRaw = nz
                projectileImpact(proj, -1)
                return
            }
            proj.xRaw = nx; proj.yRaw = ny; proj.zRaw = nz
        }
    }

    private fun projectileLineBlocks(proj: ThingState, nx: Int, ny: Int): Boolean {
        for (lineIndex in linesNear(nx, ny, nx, ny)) {
            val line = map.linedefs[lineIndex]
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            if (segmentIntersectParam(
                    proj.xRaw, proj.yRaw, nx, ny,
                    v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
                ) == null
            ) continue
            // The impassable flag stops players and monsters, not shots
            // (documented linedef flag 1): a railing lets missiles by.
            if (!line.twoSided) return true
            val a = sectors[sides[line.side0].sector]
            val b = sectors[sides[line.side1].sector]
            val openingFloor = maxOf(a.floorRaw, b.floorRaw)
            val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
            if (proj.zRaw < openingFloor || proj.zRaw > openingCeil) return true
        }
        return false
    }

    private fun projectileImpact(proj: ThingState, hitTargetId: Int) {
        proj.phase = ThingPhase.REMOVED
        if (hitTargetId != -1) damageTarget(hitTargetId, rollDamage(proj.projDamageMax), proj.projOwnerId)
        if (proj.projBurnTics > 0 && hitTargetId >= 0) {
            things.firstOrNull { it.id == hitTargetId }?.let { hit ->
                if (hit.alive) {
                    hit.burnTics = maxOf(hit.burnTics, proj.projBurnTics)
                    hit.burnSourceId = proj.projOwnerId
                }
            }
        }
        if (proj.projSplashRadius > 0) {
            explodeAt(proj.xRaw, proj.yRaw, proj.zRaw, proj.projSplashRadius, proj.projSplashDamage, proj.projOwnerId)
        }
        if (proj.projBfgTracers > 0) bfgTracers(proj.projBfgTracers)
    }

    /** BFG tracers: rays fanning from the player on ball impact
     *  (documented mechanic, damage band approximated). */
    private fun bfgTracers(count: Int) {
        for (i in 0 until count) {
            val offsetDeg = -45.0 + 90.0 * i / count.coerceAtLeast(1)
            val dir = angle + Angles.fromDegrees(offsetDeg)
            hitscanFromPlayer(dir, rollDamage(128), maxRange = 1024)
        }
    }

    private fun explodeAt(cx: Int, cy: Int, cz: Int, radius: Int, maxDamage: Int, sourceId: Int, excludeId: Int = Int.MIN_VALUE) {
        val source = things.firstOrNull { it.id == sourceId }
        val sourceDef = source?.definition
            ?: things.firstOrNull { it.phase == ThingPhase.PROJECTILE && it.id == sourceId }
                ?.projOwnerDef
        val forceRadius = mbf21Active && source != null &&
            mbf21BitsOf(source) and Mbf21ThingBits.FORCERADIUSDMG != 0
        for (thing in things.toList()) {
            if (!thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            if (thing.id == excludeId) continue
            if (thing.definition?.pickupKind?.let { it != PickupKind.NONE } == true) continue
            if (mbf21Active && !forceRadius) {
                val bits = mbf21BitsOf(thing)
                if (bits and (Mbf21ThingBits.NORADIUSDMG or Mbf21ThingBits.BOSS) != 0) continue
                val group = thing.definition?.splashGroup ?: 0
                if (group > 0 && sourceDef?.splashGroup == group) continue
                if (source?.friendly == true && thing.friendly) continue
            }
            val dist = distRaw(cx, cy, thing.xRaw, thing.yRaw) shr 16
            if (dist < radius) {
                var damage = maxDamage * (radius - dist) / radius
                // ID24HACKED self-damage factor (M9).
                if (id24Active && thing.id == sourceId) {
                    damage = damage *
                        (thing.definition?.selfDamageFactorPercent ?: 100) / 100
                }
                if (damage > 0) damageTarget(thing.id, damage, sourceId)
            }
        }
        val pDist = distRaw(cx, cy, xRaw, yRaw) shr 16
        if (pDist < radius && !playerDead &&
            !(mbf21Active && source?.friendly == true)
        ) {
            damagePlayer(maxDamage * (radius - pDist) / radius, sourceId)
        }
        // Voodoo doll splash mirrors to the player (M8-7).
        if (boomActive) {
            for (doll in voodooDolls) {
                val dDist = distRaw(cx, cy, doll.xRaw, doll.yRaw) shr 16
                if (dDist < radius && !playerDead) {
                    damagePlayer(maxDamage * (radius - dDist) / radius, sourceId)
                }
            }
        }
    }

    private fun damageTarget(targetId: Int, damage: Int, attackerId: Int) {
        if (damage <= 0) return
        if (targetId == -2) { damagePlayer(damage, attackerId); return }
        val thing = things.firstOrNull { it.id == targetId } ?: return
        damageThing(thing, damage, attackerId)
    }

    fun damageThing(thing: ThingState, damage: Int, attackerId: Int) {
        if (!thing.alive || damage <= 0) return
        val def = thing.definition
        if (def != null && !def.killable) return // Warden: never a kill target
        var dealt = damage
        if (thing.hasGraft("Bulwark") && attackerId == -2) {
            // Frontal reduction: attacker in front of facing.
            val facing = Angles.fromDegrees(thing.angleDegrees.toDouble())
            val dx = (xRaw - thing.xRaw).toLong(); val dy = (yRaw - thing.yRaw).toLong()
            if (dx * Angles.cos(facing).raw + dy * Angles.sin(facing).raw > 0) dealt /= 2
        }
        thing.health -= dealt
        if (thing.health <= 0) {
            killThing(thing, attackerId, gib = thing.health < -(def?.hitPoints ?: 1))
            return
        }
        if (thing.isMonster) {
            // D5r5 ladder: inert monsters take damage/kills only —
            // no wake, retarget, or pain draw (rung RNG diverges
            // from FULL by design; kills/ammo are the metric).
            if (isolation == DemoIsolation.PLAYER_ONLY ||
                isolation == DemoIsolation.WEAPON) return
            // Wake + infight retarget (documented; arch-vile keeps target
            // approx: only retargets to player).
            val wasIdle = thing.phase == ThingPhase.IDLE
            wakeThing(thing, attackerId, byDamage = true)
            if (mbf21Active) {
                // MBF21 infighting rules: same infighting group (or
                // same species) never retargets; DMGIGNORED attackers
                // are ignored; threshold delays retargeting unless
                // NOTHRESHOLD; friendly never targets the player or
                // another friendly.
                val attacker = things.firstOrNull { it.id == attackerId }
                val attackerBits = attacker?.let { mbf21BitsOf(it) } ?: 0
                val sameGroup = (def?.infightingGroup ?: 0) > 0 &&
                    attacker?.definition?.infightingGroup == def?.infightingGroup
                val sameSpecies = attacker != null && attacker.type == thing.type
                val ignored = attackerBits and Mbf21ThingBits.DMGIGNORED != 0
                val thresholdBlocks = thing.thresholdTics > 0 &&
                    mbf21BitsOf(thing) and Mbf21ThingBits.NOTHRESHOLD == 0
                if (attackerId == -2) {
                    if (!thing.friendly) thing.targetId = -2
                } else if (!wasIdle && attackerId >= 0 && thing.type == 64) {
                    // Documented: arch-vile changes target
                    // immediately to whoever hurts it.
                    thing.targetId = attackerId
                } else if (!wasIdle && attackerId >= 0 &&
                    thing.type != 64 && thing.type != 71 &&
                    !sameGroup && !sameSpecies && !ignored && !thresholdBlocks &&
                    !(thing.friendly && attacker?.friendly == true)
                ) {
                    thing.targetId = attackerId
                    thing.thresholdTics = 100
                }
            } else {
                // Documented targeting threshold (D5 round 3, all
                // profiles): after retargeting to a monster, the
                // threshold (100 steps) blocks further monster
                // retargets until it counts down per chase step.
                // The player always retargets; arch-vile exempt.
                // Documented: arch-viles and pain elementals are
                // never another monster's target; arch-vile itself
                // retargets immediately to its attacker.
                if (!wasIdle && attackerId >= 0 && thing.type == 64) {
                    thing.targetId = attackerId
                } else if (!wasIdle && attackerId >= 0 &&
                    thing.type != 64 && thing.type != 71 &&
                    thing.thresholdTics <= 0
                ) {
                    thing.targetId = attackerId
                    thing.thresholdTics = 100
                }
                if (attackerId == -2) thing.targetId = -2
            }
            val painChance = if (thing.hasGraft("Frenzied")) 0 else (def?.painChance ?: 0)
            // D5 round 11: a charging lost soul cannot enter its
            // pain state (documented skull-fly); the pain draw is
            // still consumed (draw placement labeled approximation)
            // and impact thrust may negate its momentum, leaving
            // it drifting in charge until it collides.
            if (rngPlaysim.nextByte() < painChance && !thing.charging) {
                thing.phase = ThingPhase.PAIN
                // Documented per-monster pain time (registry data)
                // + justHit retaliation flag (D5 round 3).
                thing.painTics = def?.painTimeTics ?: 6
                thing.justHit = true
                thing.justAttacked = false
                thing.pendingAttackTics = 0; thing.pendingAttackKind = 0
                thing.volleyLeft = 0
                events += Event.MonsterPain(thing.id, thing.type)
                if (mbf21Active && thing.frameDriven) {
                    def?.injuryFrame?.takeIf { it >= 0 }
                        ?.let { enterFrame(thing, it) }
                }
            }
        }
    }

    private fun killThing(thing: ThingState, attackerId: Int, gib: Boolean) {
        val def = thing.definition
        thing.volleyLeft = 0
        thing.charging = false
        thing.phase = ThingPhase.DEAD
        thing.solid = false
        thing.health = minOf(thing.health, 0)
        if (thing.isMonster && !(mbf21Active && thing.friendly)) {
            killCount++
            if (thing.id < initialThingCount && thing.eliteGraft == null) {
                authoredKillCount++
            }
            events += Event.MonsterKilled(thing.id, thing.type)
        }
        for ((eliteId, thingId) in eliteThingIds) {
            if (thingId == thing.id && eliteId !in slainEliteIds &&
                eliteId !in pendingEliteSlain) {
                pendingEliteSlain += eliteId
            }
        }
        if (mbf21Active && thing.frameDriven) {
            val death = if (gib && (def?.explodingFrame ?: -1) >= 0) {
                def!!.explodingFrame
            } else def?.deathFrame ?: -1
            if (death >= 0) enterFrame(thing, death) else thing.frame = -1
        }
        thing.deadTics = 0
        checkBossTriggers(thing)
        checkBossActions()
        if (def?.explodesOnDeath == true || thing.hasGraft("Volatile") ||
            def?.attackKind == AttackKind.EXPLODE
        ) {
            explodeAt(
                thing.xRaw, thing.yRaw, thing.zRaw,
                def?.explosionRadius?.takeIf { it > 0 } ?: 96,
                def?.explosionDamage?.takeIf { it > 0 } ?: 64,
                thing.id,
            )
        }
        // Twin Shade splits once into weaker copies (M10, data-driven;
        // gated so VANILLA_STRICT never splits).
        if (sovereignActive && def != null && def.splitCount > 0 &&
            def.splitEditor > 0 && !thing.splitDone
        ) {
            var spawned = 0
            repeat(def.splitCount) { i ->
                spawnMonster(
                    def.splitEditor,
                    thing.xRaw + ((i * 48 - 24) shl 16), thing.yRaw,
                    elite = null, split = true,
                )?.also {
                    it.health = def.hitPoints * def.splitHealthPercent / 100
                    it.targetId = -2; it.phase = ThingPhase.CHASE
                    spawned++
                }
            }
            if (spawned > 0) events += Event.SovereignSplit(thing.id, spawned)
        }
        // D5 round 12: documented pain-elemental death — it
        // explodes spawning three lost souls (DoomWiki pain
        // elemental prose). Spawn offsets/targeting form labeled
        // approximation; souls pursue the elemental's target.
        if (thing.type == 71) {
            val offsets = listOf(48 to 0, -24 to 42, -24 to -42)
            for ((ox, oy) in offsets) {
                spawnMonster(
                    3006,
                    thing.xRaw + (ox shl 16), thing.yRaw + (oy shl 16),
                    elite = null, split = true,
                )?.also {
                    it.targetId = if (thing.targetId != -1) thing.targetId else -2
                    it.phase = ThingPhase.CHASE
                    it.friendly = thing.friendly
                    it.zRaw = thing.zRaw
                    it.maxAltitudeRaw = maxOf(it.maxAltitudeRaw, it.zRaw)
                }
            }
        }
        // Hollow Archivist drops the record it guarded (M10).
        if (sovereignActive && def != null && def.recordDropEditor > 0) {
            dropPickup(def.recordDropEditor, thing)
        }
        // Dropped ammo from former humans (documented). ID24HACKED
        // dropped-item override wins at ID24 compat (M9).
        val dropOverride = if (id24Active) def?.dropThingEditor ?: -1 else -1
        if (dropOverride >= 0) {
            dropPickup(dropOverride, thing)
        } else when (thing.type) {
            3004, 84 -> dropPickup(2007, thing)
            9 -> dropPickup(2001, thing)
            65 -> dropPickup(2002, thing)
        }
    }

    private fun dropPickup(type: Int, from: ThingState) {
        val def = registries.things[ThingId(type)] ?: return
        val drop = ThingState(
            nextThingId++, from.xRaw, from.yRaw, 0, type, 7, def.radius,
            solid = false, definition = def,
        )
        drop.zRaw = from.zRaw
        things += drop
    }

    fun damagePlayer(damage: Int, sourceId: Int) {
        // D5r5 ladder: attacks disabled on non-FULL rungs.
        if (isolation != DemoIsolation.FULL) return
        if (playerDead || damage <= 0) return
        if (powerupTics.containsKey("invulnerability")) return
        var dealt = damage
        if (armor > 0 && armorType > 0) {
            val absorbed = if (armorType == 2) dealt / 2 else dealt / 3
            val used = minOf(absorbed, armor)
            armor -= used
            dealt -= used
            if (armor <= 0) armorType = 0
        }
        health -= dealt
        val srcType = things.firstOrNull { it.id == sourceId }?.type ?: -1
        playerDamageByType[srcType] = (playerDamageByType[srcType] ?: 0) + dealt
        damageFlashTics = minOf(18, 4 + dealt / 4)
        if (dealt > 0 && health > 0) events += Event.PlayerPain
        if (health <= 0) {
            health = 0
            playerDead = true
            deadTics = 0
            playerDeathsOnMap++
            events += Event.PlayerDied
        }
    }

    private fun respawnPlayer() {
        val start = map.things.firstOrNull { it.type == 1 }
        if (start != null) {
            xRaw = start.x shl 16; yRaw = start.y shl 16
            angle = Angles.fromDegrees(start.angle.toDouble())
        }
        momXRaw = 0; momYRaw = 0; momZRaw = 0
        zRaw = sectors.getOrNull(playerSector)?.floorRaw ?: zRaw
        health = 100; armor = 0; armorType = 0
        ownedWeapons.clear(); ownedWeapons += setOf("fist", "pistol")
        currentWeapon = "pistol"
        ammo[AmmoType.BULLETS] = 50; ammo[AmmoType.SHELLS] = 0
        ammo[AmmoType.ROCKETS] = 0; ammo[AmmoType.CELLS] = 0
        powerupTics.clear()
        playerDead = false
        events += Event.PlayerRespawned
    }

    // ---- Weapons ----
    private fun updateWeapon(cmd: TicCmd) {
        if (weaponCooldown > 0) weaponCooldown--
        if (muzzleFlashTics > 0) muzzleFlashTics--
        if (mbf21Active && weaponFrame >= 0) updateWeaponFrame(cmd)
        val slot = cmd.weaponSlot
        // D5: demo weapon buttons persist for several tics; act on
        // the press edge only, or slot cycling re-triggers per tic.
        val slotPressed = slot in 1..9 && slot != prevWeaponSlot
        prevWeaponSlot = slot
        // Slots 8/9 are the ID24 weapons (M9); selection only finds
        // owned weapons, so lower compat is unaffected.
        if (slotPressed) {
            val candidates = registries.weapons.all()
                .filter { it.slot == slot && it.id.name in ownedWeapons }
                .sortedBy { it.id.name }
            // Repeated slot press cycles (shotgun <-> super, fist <-> saw).
            val next = candidates.firstOrNull { it.id.name != currentWeapon }
                ?: candidates.firstOrNull()
            if (next != null && next.id.name != currentWeapon) {
                currentWeapon = next.id.name
                weaponRaiseTics = 7
            }
        }
        if (weaponRaiseTics > 0) { weaponRaiseTics--; prevFire = cmd.fire; return }
        if (mbf21Active && weaponFrame >= 0) { prevFire = cmd.fire; return }
        if (!cmd.fire || weaponCooldown > 0) { prevFire = cmd.fire; return }
        val weapon = registries.weapons.all().firstOrNull { it.id.name == currentWeapon } ?: return
        // NOAUTOFIRE: one shot per trigger pull (MBF21 weapon bit).
        if (mbf21Active && prevFire &&
            weapon.mbf21Bits and Mbf21WeaponBits.NOAUTOFIRE != 0
        ) { prevFire = cmd.fire; return }
        heldFire = prevFire
        prevFire = cmd.fire
        if (weapon.ammoType != AmmoType.NONE &&
            (ammo[weapon.ammoType] ?: 0) < weapon.ammoPerShot
        ) {
            // Auto-switch to a usable weapon (documented behavior, approx).
            val fallback = listOf("chaingun", "shotgun", "pistol", "fist")
                .firstOrNull { id ->
                    id in ownedWeapons && registries.weapons.all().any {
                        it.id.name == id &&
                            (it.ammoType == AmmoType.NONE || (ammo[it.ammoType] ?: 0) >= it.ammoPerShot)
                    }
                }
            if (fallback != null && fallback != currentWeapon) {
                currentWeapon = fallback; weaponRaiseTics = 7
            }
            return
        }
        fireWeapon(weapon)
    }

    private fun fireWeapon(weapon: WeaponDefinition) {
        // MBF21 weapon frame chain: the chain's codepointers do the
        // work (ConsumeAmmo included); table fire is suppressed.
        if (mbf21Active && weapon.shootingFrame >= 0 &&
            registries.dehacked.frameDefs.containsKey(weapon.shootingFrame)
        ) {
            weaponCooldown = weapon.refireTics
            muzzleFlashTics = 3
            if (weapon.mbf21Bits and Mbf21WeaponBits.SILENT == 0) makeNoise()
            events += Event.WeaponFired(weapon.id.name)
            mbf21StatePresent = true
            enterWeaponFrame(weapon.shootingFrame, fireHeld = true)
            return
        }
        if (weapon.ammoType != AmmoType.NONE) {
            ammo[weapon.ammoType] = (ammo[weapon.ammoType] ?: 0) - weapon.ammoPerShot
        }
        weaponCooldown = weapon.refireTics
        muzzleFlashTics = 3
        if (!(mbf21Active &&
                weapon.mbf21Bits and Mbf21WeaponBits.SILENT != 0)
        ) makeNoise()
        events += Event.WeaponFired(weapon.id.name)
        val eyeZ = zRaw + (41 shl 16)
        when {
            weapon.meleeRange > 0 -> {
                val inRange = things
                    .filter { it.alive && it.phase != ThingPhase.PROJECTILE && it.definition?.killable != false }
                    .filter { distRaw(xRaw, yRaw, it.xRaw, it.yRaw) <= (weapon.meleeRange + it.radius) shl 16 }
                if (weapon.meleeArc && id24Active) {
                    // Calamity Blade sweep (M9): every killable thing
                    // in the front arc takes the swing.
                    val facingX = Angles.cos(angle).raw.toLong()
                    val facingY = Angles.sin(angle).raw.toLong()
                    for (target in inRange) {
                        val dx = (target.xRaw - xRaw).toLong()
                        val dy = (target.yRaw - yRaw).toLong()
                        if (dx * facingX + dy * facingY <= 0) continue
                        damageThing(target, rollPlayerDamage(weapon), -2)
                    }
                    // Energy wave rides the swing (labeled shape).
                    if (weapon.waveProjectileSpeed > 0) {
                        val range = 2048 shl 16
                        val tx = xRaw + (Angles.cos(angle).raw.toLong() * range shr 16).toInt()
                        val ty = yRaw + (Angles.sin(angle).raw.toLong() * range shr 16).toInt()
                        spawnProjectile(
                            xRaw, yRaw, eyeZ, tx, ty, eyeZ,
                            speedUnits = weapon.waveProjectileSpeed,
                            damageMax = weapon.waveDamageMax,
                            ownerId = -2,
                        )
                    }
                } else {
                    val target = inRange
                        .minByOrNull { distRaw(xRaw, yRaw, it.xRaw, it.yRaw) }
                    if (target != null) {
                        var damage = rollPlayerDamage(weapon)
                        if (weapon.id.name == "fist" && powerupTics.containsKey("berserk")) damage *= 10
                        damageThing(target, damage, -2)
                    }
                }
            }
            weapon.projectileSpeed > 0 -> {
                // Documented horizontal+vertical autoaim (D5 round
                // 3): traces ahead, then +-5.625 degrees, 1024 units;
                // first shootable thing found becomes the aim point.
                // No target: level shot along facing.
                val aim = autoaimTarget()
                val range = 2048 shl 16
                val tx = aim?.first ?: xRaw +
                    (Angles.cos(angle).raw.toLong() * range shr 16).toInt()
                val ty = aim?.second ?: yRaw +
                    (Angles.sin(angle).raw.toLong() * range shr 16).toInt()
                val tz = aim?.third ?: eyeZ
                spawnProjectile(
                    xRaw, yRaw, eyeZ, tx, ty, tz,
                    speedUnits = weapon.projectileSpeed,
                    damageMax = weapon.damageMax,
                    ownerId = -2,
                    splashRadius = weapon.splashRadius,
                    splashDamage = weapon.splashDamage,
                    bfgTracers = weapon.tracers,
                    // Flamethrower stream (M9): burn + short lifetime,
                    // ID24-gated so lower compat keeps M3 behavior.
                    burnTics = if (id24Active) weapon.burnTics else 0,
                    lifeTics = if (id24Active) weapon.projectileLifeTics else 0,
                )
            }
            else -> {
                // Documented: pistol first shot / chaingun first pair
                // accurate; held fire disperses. Shotgun pellets
                // always disperse; super shotgun wider (approx x2).
                val accurate = (weapon.id.name == "pistol" && !heldFire) ||
                    (weapon.id.name == "chaingun" && !heldFire)
                // Documented vertical autoaim slope, computed once
                // per shot (bullets keep facing, take only slope).
                val slope = autoaimSlopeRaw()
                repeat(weapon.pellets) {
                    val dir = if (accurate) angle else angle +
                        spreadAngle(if (weapon.id.name == "super-shotgun") 19 else 18)
                    // Documented: SSG pellets also spread vertically
                    // (other hitscans horizontal only). Slope draw
                    // after horizontal, magnitude labeled approx.
                    val pelletSlope = if (weapon.id.name == "super-shotgun") {
                        slope + (rngPlaysim.nextByte() - rngPlaysim.nextByte()) * 101
                    } else slope
                    hitscanFromPlayer(dir, rollPlayerDamage(weapon),
                        maxRange = 2048, slopeRaw = pelletSlope)
                }
            }
        }
    }

    /** What a shot is drawn to and stops at: monsters and all else that can
     *  be killed, and barrels. Torches, lamps, pillars, hanging bodies and
     *  evil eyes are not "shootable" (documented thing flag): shots go by. */
    private fun takesShots(thing: ThingState): Boolean {
        val def = thing.definition ?: return thing.type in Markers.SHOOTABLE_SCENERY
        return def.killable && def.pickupKind == PickupKind.NONE
    }

    /** Documented vertical autoaim slope (16.16 raw, clamped to
     *  +-100/160): nearest shootable thing within 1024 units along
     *  facing whose height span intersects the slope band; slope
     *  aims at its center, clamped. 0 = level. No RNG consumed. */
    private fun autoaimSlopeRaw(): Int {
        val cos = Angles.cos(angle).raw.toLong()
        val sin = Angles.sin(angle).raw.toLong()
        val eyeZ = zRaw + (41 shl 16)
        val maxSlope = (100 shl 16) / 160
        // D5 round 28: slope-occlusion form (candidate rejected
        // when a blocking wall crosses facing before its center)
        // falsified — WEAPON kills 18->16, E2M4 pellet hits
        // 31->11, WAKE sectors 163->160; reverted, see
        // docs/phase01/D5-ROUND28.md. Occlusion-free stands.
        var bestAlong = Long.MAX_VALUE
        var bestSlope = 0
        for (thing in things) {
            if (!thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            if (!takesShots(thing)) continue
            val relX = (thing.xRaw - xRaw).toLong()
            val relY = (thing.yRaw - yRaw).toLong()
            val along = (relX * cos + relY * sin) shr 16
            if (along <= 0 || along > (1024 shl 16)) continue
            val lateral = kotlin.math.abs((relX * sin - relY * cos) shr 16)
            if (lateral > (thing.radius shl 16)) continue
            val height = (thing.definition?.height ?: 56) shl 16
            val slopeBot = ((thing.zRaw - eyeZ).toLong() shl 16) / along
            val slopeTop = ((thing.zRaw + height - eyeZ).toLong() shl 16) / along
            if (slopeTop < -maxSlope || slopeBot > maxSlope) continue
            if (along < bestAlong) {
                bestAlong = along
                val midZ = thing.zRaw + height / 2
                bestSlope = (((midZ - eyeZ).toLong() shl 16) / along)
                    .toInt().coerceIn(-maxSlope, maxSlope)
            }
        }
        return bestSlope
    }

    /** Documented projectile autoaim: traces ahead, left 5.625
     *  degrees, right 5.625 degrees (1024 units); first trace with
     *  a shootable thing wins, aim at its center. Null = level. */
    private fun autoaimTarget(): Triple<Int, Int, Int>? {
        val side = Angles.fromDegrees(5.625)
        for (dir in listOf(angle, angle + side, angle - side)) {
            val cos = Angles.cos(dir).raw.toLong()
            val sin = Angles.sin(dir).raw.toLong()
            var best: ThingState? = null
            var bestAlong = Long.MAX_VALUE
            for (thing in things) {
                if (!thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
                if (!takesShots(thing)) continue
                val relX = (thing.xRaw - xRaw).toLong()
                val relY = (thing.yRaw - yRaw).toLong()
                val along = (relX * cos + relY * sin) shr 16
                if (along <= 0 || along > (1024 shl 16)) continue
                val lateral = kotlin.math.abs((relX * sin - relY * cos) shr 16)
                if (lateral > (thing.radius shl 16)) continue
                if (along < bestAlong) { bestAlong = along; best = thing }
            }
            val hit = best ?: continue
            val height = (hit.definition?.height ?: 56) shl 16
            return Triple(hit.xRaw, hit.yRaw, hit.zRaw + height / 2)
        }
        return null
    }

    /** Hitscan ray from player; nearest thing vs wall decides. */
    private fun hitscanFromPlayer(
        dirAngle: Int, damage: Int, maxRange: Int, slopeRaw: Int = 0,
    ) {
        val cos = Angles.cos(dirAngle).raw.toLong()
        val sin = Angles.sin(dirAngle).raw.toLong()
        val endX = xRaw + (cos * (maxRange shl 16) shr 16).toInt()
        val endY = yRaw + (sin * (maxRange shl 16) shr 16).toInt()
        var wallT = Int.MAX_VALUE
        for (line in map.linedefs) {
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val t = segmentIntersectParam(
                xRaw, yRaw, endX, endY, v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
            ) ?: continue
            // The impassable flag stops players and monsters, not shots
            // (documented linedef flag 1): bars and railings let them by.
            if (!line.twoSided) {
                if (t < wallT) wallT = t
            } else {
                val a = sectors[sides[line.side0].sector]
                val b = sectors[sides[line.side1].sector]
                // Floor and ceiling go on level across this line, so
                // there is no edge for a shot to hit. The gun lines
                // of an eye are such lines: a shot that leans towards
                // a monster behind the wall has to pass all of them.
                if (a.floorRaw == b.floorRaw && a.ceilRaw == b.ceilRaw &&
                    a.ceilRaw > a.floorRaw
                ) continue
                val openingFloor = maxOf(a.floorRaw, b.floorRaw)
                val openingCeil = minOf(a.ceilRaw, b.ceilRaw)
                val eyeZ = zRaw + (41 shl 16)
                // Shot height at the line under the autoaim slope.
                val alongWall = t.toLong() * (maxRange shl 16) / 65536
                val shotZ = eyeZ + (slopeRaw.toLong() * alongWall shr 16).toInt()
                if (shotZ < openingFloor || shotZ > openingCeil) {
                    if (t < wallT) wallT = t
                }
            }
        }
        var bestThing: ThingState? = null
        var bestDist = Int.MAX_VALUE
        // D5 round 28 diagnostic outcome flags (no behavior change).
        var diagVert = false; var diagWall = false; var diagRange = false
        var diagLatExcess = Long.MAX_VALUE
        for (thing in things.toList()) {
            if (!thing.alive || thing.phase == ThingPhase.PROJECTILE) continue
            if (!takesShots(thing) && thing.definition?.pickupKind != PickupKind.NONE) continue
            val relX = (thing.xRaw - xRaw).toLong(); val relY = (thing.yRaw - yRaw).toLong()
            val along = (relX * cos + relY * sin) shr 16 // raw distance along ray
            if (along <= 0) continue
            val lateral = kotlin.math.abs((relX * sin - relY * cos) shr 16)
            if (lateral > (thing.radius shl 16)) {
                val excess = lateral - (thing.radius shl 16)
                if (along <= (maxRange shl 16) && excess < diagLatExcess) {
                    diagLatExcess = excess
                }
                continue
            }
            // D5 round 28 fix 4 (documented range): thing
            // selection capped at maxRange like the wall ray;
            // previously a thing past 2048 with no wall between
            // could be hit.
            if (along > (maxRange shl 16)) { diagRange = true; continue }
            // D5 round 28: entry-distance ordering (along -
            // sqrt(radius^2-lateral^2)) falsified — WEAPON/WAKE
            // identical but FULL MAP10 death 1817->898, total
            // 6977->6058; center-distance ordering stands.
            val t = (along * 65536 / (maxRange shl 16)).toInt()
            if (t >= wallT) { diagWall = true; continue }
            // Vertical span under the autoaim slope (D5 round 3):
            // the shot must pass through the thing's height.
            val eyeZ = zRaw + (41 shl 16)
            val shotZ = eyeZ + (slopeRaw.toLong() * along shr 16).toInt()
            val thingHeight = (thing.definition?.height ?: 56) shl 16
            if (shotZ < thing.zRaw || shotZ > thing.zRaw + thingHeight) {
                diagVert = true; continue
            }
            if (along.toInt() < bestDist) { bestDist = along.toInt(); bestThing = thing }
        }
        // D5 round 28: shootable (G-trigger) specials crossed;
        // nearest one is a termination candidate (fix 1 below).
        val gunLines = ArrayList<Triple<Int, Int, LinedefSpecial>>(2)
        for ((index, line) in map.linedefs.withIndex()) {
            val special = lineSpecials[index]
            if (special == 0) continue
            val def = resolveSpecial(special) ?: continue
            if (def.trigger != SpecialTrigger.SHOOT) continue
            val v1 = map.vertexes[line.v1]; val v2 = map.vertexes[line.v2]
            val gt = segmentIntersectParam(
                xRaw, yRaw, endX, endY, v1.x shl 16, v1.y shl 16, v2.x shl 16, v2.y shl 16,
            ) ?: continue
            gunLines += Triple(gt, index, def)
        }
        shotStats.pellets++
        if (slopeRaw != 0) shotStats.slopeNonzero++
        shotStats.gCrossed += gunLines.size
        when {
            bestThing != null -> shotStats.hit++
            diagVert -> shotStats.vertReject++
            diagWall -> shotStats.wallBlock++
            diagRange -> shotStats.beyondRange++
            diagLatExcess <= (64 shl 16) -> shotStats.lateralNear++
            else -> shotStats.cleanMiss++
        }
        // Voodoo doll in the line of fire mirrors damage (M8-7).
        if (boomActive) {
            for (doll in voodooDolls) {
                val relX = (doll.xRaw - xRaw).toLong()
                val relY = (doll.yRaw - yRaw).toLong()
                val along = (relX * cos + relY * sin) shr 16
                if (along <= 0) continue
                val lateral = kotlin.math.abs((relX * sin - relY * cos) shr 16)
                if (lateral > (PLAYER_RADIUS shl 16)) continue
                val t = (along * 65536 / (maxRange shl 16)).toInt()
                if (t >= wallT) continue
                if (bestThing == null || along.toInt() < bestDist) {
                    damagePlayer(damage, -2)
                    return
                }
            }
        }
        // D5 round 28 fix 1 (documented G-trigger shape): the
        // shootable specials the ray crosses before any wall/thing
        // termination activate, nearest first, including on a clean
        // miss; nothing past the terminating hit activates, and
        // a switch in front of a thing absorbs the pellet.
        // All of them, not only the nearest: every eye in SIGIL is
        // two gun lines one unit apart, one shuts the eye and the
        // other opens the way, and a single shot has to do both.
        val thingT = if (bestThing == null) Int.MAX_VALUE
            else (bestDist.toLong() * 65536 / (maxRange shl 16)).toInt()
        val reached = gunLines.filter { it.first <= wallT && it.first < thingT }.sortedBy { it.first }
        if (reached.isNotEmpty()) {
            shotStats.gActivated += reached.size
            for ((_, index, gun) in reached) activate(index, gun)
            return
        }
        val hit = bestThing ?: return
        damageThing(hit, damage, -2)
        if (mbf21Active) {
            val weapon = registries.weapons.all()
                .firstOrNull { it.id.name == currentWeapon }
            if (weapon != null &&
                weapon.mbf21Bits and Mbf21WeaponBits.NOTHRUST == 0 &&
                hit.alive
            ) {
                // Hitscan thrust (approximation; NOTHRUST suppresses).
                hit.momXRaw += (cos * damage / 4).toInt()
                hit.momYRaw += (sin * damage / 4).toInt()
            }
        }
    }

    // ---- Pickups / powerups / floor damage ----
    private fun ammoCap(type: AmmoType): Int {
        if (boomActive) {
            val index = when (type) {
                AmmoType.BULLETS -> 0; AmmoType.SHELLS -> 1
                AmmoType.CELLS -> 2; AmmoType.ROCKETS -> 3
                else -> -1
            }
            registries.dehacked.ammoMax[index]?.let {
                return if (backpack) it * 2 else it
            }
        }
        val base = when (type) {
            AmmoType.BULLETS -> 200; AmmoType.SHELLS -> 50
            AmmoType.ROCKETS -> 50; AmmoType.CELLS -> 300
            AmmoType.FUEL -> 200; AmmoType.NONE -> 0
        }
        return if (backpack) base * 2 else base
    }

    private fun updatePickups() {
        for (thing in things.toList()) {
            if (thing.phase == ThingPhase.REMOVED || thing.phase == ThingPhase.DEAD) continue
            val def = thing.definition ?: continue
            if (def.pickupKind == PickupKind.NONE) continue
            val dist = distRaw(xRaw, yRaw, thing.xRaw, thing.yRaw)
            if (dist > (PLAYER_RADIUS + thing.radius) shl 16) continue
            if (kotlin.math.abs(zRaw - thing.zRaw) > (48 shl 16)) continue
            if (applyPickup(def)) {
                thing.phase = ThingPhase.REMOVED
                itemCount++
                pickupFlashTics = 6
                hudMessage = def.name.uppercase()
                hudMessageTics = 105
                events += Event.PickupTaken(thing.type, def.name)
                if (def.pickupKind == PickupKind.KEY) {
                    feedZoneInput(ZoneInput.Kind.KEY_ACQUIRED)
                    checkDirectorTrigger(DirectorTrigger.KEY_ACQUIRED, "key-${def.pickupKey}")
                }
            }
        }
        // Secret sectors.
        val sector = playerSector
        val isSecret = sector >= 0 && (sectors[sector].special == 9 ||
            boomSectorSpecial(sector)?.secret == true)
        if (isSecret && secretsFound.add(sector)) {
            secretCount++
            events += Event.SecretFound(sector)
        }
    }

    private fun applyPickup(def: ThingDefinition): Boolean {
        return when (def.pickupKind) {
            PickupKind.HEALTH -> {
                val cap = if (def.pickupAmount >= 100) 200 else if (def.pickupAmount == 1) 200 else 100
                if (health >= cap) false
                else { health = minOf(cap, health + def.pickupAmount); true }
            }
            PickupKind.ARMOR -> {
                when {
                    def.pickupAmount >= 200 -> {
                        if (armor >= 200 && armorType == 2) false
                        else { armor = 200; armorType = 2; true }
                    }
                    def.pickupAmount >= 100 -> {
                        if (armor >= 100) false
                        else { armor = 100; armorType = 1; true }
                    }
                    else -> {
                        if (armor >= 200) false
                        else {
                            armor = minOf(200, armor + def.pickupAmount)
                            if (armorType == 0) armorType = 1
                            true
                        }
                    }
                }
            }
            PickupKind.AMMO -> {
                val cap = ammoCap(def.pickupAmmo)
                val current = ammo[def.pickupAmmo] ?: 0
                if (current >= cap) false
                else { ammo[def.pickupAmmo] = minOf(cap, current + def.pickupAmount); true }
            }
            PickupKind.WEAPON -> {
                val weaponId = def.pickupWeapon ?: return false
                val isNew = ownedWeapons.add(weaponId)
                if (def.pickupAmmo != AmmoType.NONE) {
                    val cap = ammoCap(def.pickupAmmo)
                    ammo[def.pickupAmmo] = minOf(cap, (ammo[def.pickupAmmo] ?: 0) + def.pickupAmount)
                }
                if (isNew) {
                    // MBF21 autoswitch bits (M8): NOAUTOSWITCHTO on
                    // the new weapon blocks the switch; otherwise
                    // vanilla autoswitch applies.
                    val newDef = registries.weapons.all()
                        .firstOrNull { it.id.name == weaponId }
                    val blocked = mbf21Active && newDef != null &&
                        newDef.mbf21Bits and Mbf21WeaponBits.NOAUTOSWITCHTO != 0
                    if (!blocked) { currentWeapon = weaponId; weaponRaiseTics = 7 }
                }
                true
            }
            PickupKind.KEY -> {
                val key = def.pickupKey ?: return false
                val colorNew = keysHeld.add(key)
                val kindNew = keyKindsHeld.add(key to def.pickupKeyKind)
                colorNew || kindNew
            }
            PickupKind.BACKPACK -> {
                val wasBackpack = backpack
                backpack = true
                ammo[AmmoType.BULLETS] = minOf(ammoCap(AmmoType.BULLETS), (ammo[AmmoType.BULLETS] ?: 0) + 10)
                ammo[AmmoType.SHELLS] = minOf(ammoCap(AmmoType.SHELLS), (ammo[AmmoType.SHELLS] ?: 0) + 4)
                ammo[AmmoType.ROCKETS] = minOf(ammoCap(AmmoType.ROCKETS), (ammo[AmmoType.ROCKETS] ?: 0) + 1)
                ammo[AmmoType.CELLS] = minOf(ammoCap(AmmoType.CELLS), (ammo[AmmoType.CELLS] ?: 0) + 20)
                !wasBackpack
            }
            PickupKind.POWERUP -> {
                when (def.pickupPowerup) {
                    "megasphere" -> { health = 200; armor = 200; armorType = 2 }
                    "berserk" -> {
                        health = maxOf(health, 100)
                        currentWeapon = "fist"; weaponRaiseTics = 7
                        powerupTics["berserk"] = Int.MAX_VALUE / 2
                    }
                    "invulnerability" -> powerupTics["invulnerability"] = 30 * 35
                    "invisibility" -> powerupTics["invisibility"] = 60 * 35
                    "radsuit" -> powerupTics["radsuit"] = 60 * 35
                    "lightamp" -> powerupTics["lightamp"] = 120 * 35
                    "automap" -> powerupTics["automap"] = Int.MAX_VALUE / 2
                    else -> return false
                }
                true
            }
            PickupKind.NONE -> false
        }
    }

    private fun updatePowerupsAndFloor() {
        val expired = mutableListOf<String>()
        for ((name, tics) in powerupTics) {
            if (tics < Int.MAX_VALUE / 4) {
                if (tics <= 1) expired += name else powerupTics[name] = tics - 1
            }
        }
        expired.forEach { powerupTics.remove(it) }
        // Damaging floors: documented percents applied as points every
        // 32 tics (approximation); radsuit/invulnerability protect.
        // Sector special 11 (documented damaging-exit sector,
        // DoomWiki sector-type table) is the exception on every
        // axis: 20 points per 32 tics regardless of radsuit
        // (invulnerability powerup still protects, via
        // damagePlayer), health cannot drop below 1 while in the
        // sector, and the level ends when health is below 11
        // with the player touching the floor. Note this is the
        // SECTOR special namespace; linedef special 11 is the
        // switch exit. In a stitched lump the bake records
        // special-11 seam triggers and the host suppresses the
        // level-complete firing per sector
        // ([sectorExitSuppressed]); damage/clamp are unchanged
        // and the host owns the crossing, so exit gating (the
        // health drain) is never bypassed.
        val sector = playerSector
        val special = sectors.getOrNull(sector)?.special ?: 0
        if (special == SECTOR_SPECIAL_EXIT) {
            if (onGround && tic % 32 == 0 && health > 1) {
                // Cap the chunk so health floors at 1: this
                // floor can never kill, it exits instead.
                damagePlayer(minOf(20, health - 1), -1)
            }
            if (onGround && !playerDead && health < 11 &&
                isolation == DemoIsolation.FULL &&
                sector !in sectorExitSuppressed
            ) {
                levelComplete = true
                secretExit = false
                events += Event.LevelComplete(false)
            }
            return
        }
        val percent = playerSectorDamagePercent
        if (percent > 0 && onGround && tic % 32 == 0 &&
            !powerupTics.containsKey("radsuit")
        ) {
            damagePlayer(percent, -1)
        }
    }

    // ---- Director (M3-7) ----
    val directorActive: Boolean
        get() = profile == EngineProfile.SOVEREIGN_EXTENDED && settings.mode.directorEnabled

    /** Deterministic genealogy plan (M11 wiring of M10 planner):
     *  planned once from seed+state+anchors, partitioned across
     *  trigger types; Wardens guard on chapter entry. */
    private val genealogyPlan: List<DirectorDecision> by lazy {
        val state = genealogyState
        if (state == null || !sovereignActive) emptyList()
        else GenealogyDirector.plan(
            seed.toLong(), state, directorAnchors, registries.things.all())
    }

    private fun genealogyPartition(trigger: DirectorTrigger): List<DirectorDecision> {
        val order = listOf(
            DirectorTrigger.AREA_ENTERED,
            DirectorTrigger.KEY_ACQUIRED,
            DirectorTrigger.KILL_FRACTION,
        )
        return genealogyPlan.filterIndexed { index, decision ->
            if (decision.thing.editorNumber == GenealogyGap.SEALED_LIVING.editorNumber) {
                trigger == DirectorTrigger.AREA_ENTERED
            } else order[index % order.size] == trigger
        }
    }

    /** Zone director armed and enabled (profile+mode+valid overlay). */
    val zoneDirectorEnabled: Boolean
        get() = zoneDirector?.enabled == true

    /** Fail-closed overlay errors; empty when enabled or not armed. */
    val zoneDirectorValidationErrors: List<String>
        get() = zoneDirector?.validationErrors ?: emptyList()

    fun zoneLedger(): ZoneLedger? = zoneDirector?.ledger()

    /** Recorded inputs for demo/save replay (defensive copy). */
    fun recordedZoneInputs(): List<ZoneInput> = recordedZoneInputs.toList()

    /** Names of named elites slain this map (trophy case input). */
    val directorTrophyNames: List<String>
        get() {
            val overlay = zoneOverlayUsed ?: return emptyList()
            return overlay.namedElites
                .filter { it.id in slainEliteIds }.map { it.name }
        }

    private fun effectiveZoneOverlay(
        chapter: Int = chapterIndex,
        eliteName: String? = directorNamedEliteName,
        ngTier: Int = directorNgPlusTier,
    ): ZoneDirectorOverlay =
        zoneDirectorOverlay ?: autoZoneOverlay(
            directorAnchors, registries.things.all(), chapter,
            derivedZoneSeed(chapter), namedEliteName = eliteName,
            ngPlusTier = ngTier,
            hellEscalates = settings.hellEscalates,
            placedCost = placedMonsterCosts.sum(), skill = skill,
        )

    private fun derivedZoneSeed(chapter: Int = chapterIndex): Long =
        (seed.toLong() * 2654435761L) xor (chapter.toLong() shl 32) xor
            map.name.hashCode().toLong()

    /**
     * Arm on first director activity (after host carryover, which is
     * applied before tic 1 in EngineHost): budget/seed/dominant-ammo
     * freeze here and are recorded in the snapshot, so replay is a
     * pure function of (overlay, recorded inputs) -- never of
     * rngPlaysim state (the legacy prototype's seed source).
     */
    private fun armZoneDirector() {
        if (zoneArmed || !directorActive) return
        zoneArmed = true
        val overlay = effectiveZoneOverlay()
        zoneOverlayUsed = overlay
        if (overlay.zones.isEmpty() && overlay.namedElites.isEmpty()) {
            zoneLegacyMode = true // explicit legacy opt-out / no anchors
            return
        }
        val power = DirectorMath.powerScore(
            health, armor, ownedWeapons.size, ammo, backpack)
        // Carry consumption (lane07): previous map's capped exit
        // carry lands on top of priced/authored points, frozen and
        // recorded in the snapshot budget, so replay never re-adds.
        zoneBudgetPoints = DirectorFairness.budgetPoints(
            power, placedMonsterCosts, overlay.totalBudgetPoints,
            skill = skill, ngPlusTier = overlay.ngPlusTier) +
            directorCarryInPoints
        zoneSeedUsed = overlay.seed ?: derivedZoneSeed()
        zoneDominantAmmo = ammo.entries
            .filter { it.key != AmmoType.NONE }
            .maxByOrNull { it.value }?.key ?: AmmoType.NONE
        zoneDirector = DormantZoneDirector(
            ZoneDirectorConfig(
                profile = profile, mode = settings.mode,
                seed = zoneSeedUsed, chapterIndex = chapterIndex,
                totalBudget = dev.sovereign.nodesengine.core.DirectorBudget(
                    zoneBudgetPoints),
                zones = overlay.zones, namedElites = overlay.namedElites,
                roster = registries.things.all(),
                hellEscalates = settings.hellEscalates,
                dominantAmmo = zoneDominantAmmo,
                ngPlusTier = overlay.ngPlusTier,
                globalMaxConcurrent = overlay.globalMaxConcurrent,
                directorVersion = overlay.directorVersion,
            )
        )
        // Starting sector counts as entered.
        val sector = playerSector
        if (zoneDirectorEnabled && sector >= 0 && sectors[sector].tag != 0) {
            feedZoneInput(ZoneInput.Kind.AREA_ENTERED, value = sectors[sector].tag)
        }
    }

    private fun liveDirectorMonsters(): Int =
        pendingDirectorSpawns.size +
            things.count { it.id in directorThingIds && it.alive }

    /** Feed one recorded input; spawn events become telegraphed
     *  pending spawns (fairness: nothing lands without warning). */
    private fun feedZoneInput(
        kind: ZoneInput.Kind, zoneId: String = "", value: Int = 0,
    ) {
        if (!directorActive) return
        armZoneDirector()
        val director = zoneDirector ?: return
        if (!director.enabled) return // fail closed, no legacy fallback
        val input = ZoneInput(
            tic = tic.toLong(), kind = kind, zoneId = zoneId, value = value,
            playerHp = health, deathsOnMap = playerDeathsOnMap,
            liveDirectorMonsters = liveDirectorMonsters(),
        )
        recordedZoneInputs += input
        applyZoneEvents(director.onInput(input))
    }

    private fun applyZoneEvents(zoneEvents: List<ZoneEvent>) {
        for (event in zoneEvents) {
            when (event) {
                is ZoneEvent.WaveSpawned -> {
                    zoneWaveAwaitingClear += event.zoneId
                    for (decision in event.decisions) {
                        directorDecisions += decision
                        telegraph(PendingDirectorSpawn(
                            dueTic = tic + DirectorFairness.TELEGRAPH_TICS,
                            zoneId = event.zoneId, decision = decision,
                        ))
                    }
                    events += Event.DirectorWave(
                        event.decisions.firstOrNull()?.trigger
                            ?: DirectorTrigger.AREA_ENTERED,
                        event.decisions.size,
                    )
                }
                is ZoneEvent.NamedEliteSpawned -> {
                    val decision = DirectorDecision(
                        trigger = DirectorTrigger.KEY_ACQUIRED,
                        thing = event.thing, anchor = event.anchor,
                        eliteGraft = event.grafts.firstOrNull(),
                    )
                    directorDecisions += decision
                    telegraph(PendingDirectorSpawn(
                        dueTic = tic + DirectorFairness.TELEGRAPH_TICS,
                        zoneId = "", decision = decision,
                        eliteId = event.eliteId, eliteName = event.name,
                        grafts = event.grafts,
                        hpScalePermille = event.hpScalePermille,
                    ))
                }
                is ZoneEvent.TrophyChanged -> {
                    if (event.state ==
                        dev.sovereign.nodesengine.core.TrophyState.SLAIN) {
                        slainEliteIds += event.eliteId
                        val name = zoneOverlayUsed?.namedElites
                            ?.firstOrNull { it.id == event.eliteId }?.name ?: ""
                        events += Event.NamedEliteSlain(event.eliteId, name)
                    }
                }
                is ZoneEvent.MapExitLedger -> {
                    directorExitCarry = event.carryToNextMap
                }
                else -> Unit // Activated/Deferred/Cleared/Rejected: ledger only
            }
        }
    }

    private fun telegraph(pending: PendingDirectorSpawn) {
        pendingDirectorSpawns += pending
        events += Event.DirectorTelegraph(
            zoneId = pending.zoneId,
            eliteName = pending.eliteName.ifEmpty { null },
            x = pending.decision.anchor.x, y = pending.decision.anchor.y,
            spawnTic = pending.dueTic,
        )
    }

    /** Land due telegraphed spawns. Named-elite HP scale REPLACES
     *  spawnMonster's elite x1.5 (no double-apply); second graft is
     *  stored on the thing and honored by hasGraft checks. */
    private fun landDueDirectorSpawns() {
        if (pendingDirectorSpawns.isEmpty()) return
        val due = pendingDirectorSpawns.filter { it.dueTic <= tic }
        if (due.isEmpty()) return
        pendingDirectorSpawns.removeAll(due)
        for (pending in due) {
            val decision = pending.decision
            val thing = spawnMonster(
                decision.thing.editorNumber,
                decision.anchor.x shl 16, decision.anchor.y shl 16,
                elite = decision.eliteGraft, split = false,
            ) ?: continue
            thing.targetId = -2
            thing.phase = ThingPhase.CHASE
            directorThingIds += thing.id
            if (pending.zoneId.isNotEmpty()) {
                zoneWaveThingIds.getOrPut(pending.zoneId) { mutableSetOf() } += thing.id
            }
            if (pending.eliteId.isNotEmpty()) {
                eliteThingIds[pending.eliteId] = thing.id
                thing.eliteGraft2 = pending.grafts.getOrNull(1)
                val baseHp = thing.definition?.hitPoints ?: thing.health
                thing.health = baseHp * pending.hpScalePermille / 1000
                events += Event.NamedEliteSpawned(pending.eliteId, pending.eliteName)
            }
        }
    }

    private fun feedMapExitIfNeeded() {
        if (!levelComplete || zoneExitFed || !directorActive) return
        armZoneDirector()
        if (!zoneDirectorEnabled) return
        zoneExitFed = true
        feedZoneInput(ZoneInput.Kind.MAP_EXIT)
    }

    private fun spawnDecision(decision: DirectorDecision): Boolean {
        val thing = spawnMonster(
            decision.thing.editorNumber,
            decision.anchor.x shl 16, decision.anchor.y shl 16,
            elite = decision.eliteGraft, split = false,
        ) ?: return false
        thing.targetId = -2
        thing.phase = ThingPhase.CHASE
        directorThingIds += thing.id
        directorDecisions += decision
        return true
    }

    private fun checkDirectorTriggers() {
        if (!directorActive) return
        armZoneDirector()
        landDueDirectorSpawns()
        // Named-elite deaths queued by killThing (same tic normally).
        while (pendingEliteSlain.isNotEmpty()) {
            feedZoneInput(
                ZoneInput.Kind.NAMED_ELITE_SLAIN,
                zoneId = pendingEliteSlain.removeAt(0),
            )
        }
        // Wave cleared: every wave body in the zone dead/removed and
        // nothing still telegraphing into it -> next tranche.
        if (zoneDirectorEnabled) {
            for (zoneId in zoneWaveAwaitingClear.toList()) {
                val ids = zoneWaveThingIds[zoneId] ?: emptySet()
                val anyAlive = things.any { it.id in ids && it.alive }
                val anyPending = pendingDirectorSpawns.any { it.zoneId == zoneId }
                if (!anyAlive && !anyPending) {
                    zoneWaveAwaitingClear -= zoneId
                    zoneWaveThingIds.remove(zoneId)
                    if (zoneDirector?.zoneState(zoneId) == ZoneState.ACTIVE) {
                        feedZoneInput(ZoneInput.Kind.WAVE_CLEARED, zoneId = zoneId)
                    }
                }
            }
        }
        // M11: chapter entry fires the genealogy area partition once.
        if (genealogyState != null &&
            "genealogy-${DirectorTrigger.AREA_ENTERED}" !in directorTriggersFired) {
            checkDirectorTrigger(DirectorTrigger.AREA_ENTERED, "genealogy-area-entry")
        }
        val total = totalMonsters
        if (total > 0) {
            // Zone kill fraction counts authored kills only; director
            // bodies cannot inflate their own trigger.
            val permille = authoredKillCount * 1000 / total
            if (permille > lastKillPermilleFed) {
                lastKillPermilleFed = permille
                feedZoneInput(ZoneInput.Kind.KILL_FRACTION, value = permille)
            }
            for (fraction in listOf(25, 50, 75)) {
                if (killCount * 100 >= total * fraction) {
                    checkDirectorTrigger(DirectorTrigger.KILL_FRACTION, "kill-$fraction")
                }
            }
        }
        val sector = playerSector
        if (sector >= 0 && sector != lastPlayerSector) {
            lastPlayerSector = sector
            if (sectors[sector].tag != 0) {
                feedZoneInput(
                    ZoneInput.Kind.AREA_ENTERED, value = sectors[sector].tag)
                checkDirectorTrigger(
                    DirectorTrigger.AREA_ENTERED, "area-${sectors[sector].tag}")
            }
        }
        // Bounded retry clock for deferred waves / timed zones.
        if (zoneDirector?.hasPendingWork() == true && tic % 35 == 0) {
            feedZoneInput(ZoneInput.Kind.TICK)
            landDueDirectorSpawns()
        }
    }

    private fun checkDirectorTrigger(trigger: DirectorTrigger, key: String) {
        if (!directorActive) return
        armZoneDirector()
        if (!directorTriggersFired.add(key)) return
        // M11 genealogy wiring: first firing of each trigger type
        // spends its genealogy partition. With the zone director
        // enabled the partition is telegraphed like every director
        // spawn and counts toward the live concurrency cap; the
        // campaign budget itself belongs to the zones.
        if (genealogyState != null &&
            directorTriggersFired.add("genealogy-$trigger")) {
            var spawned = 0
            for (decision in genealogyPartition(trigger)) {
                val d = decision.copy(trigger = trigger)
                if (zoneDirectorEnabled) {
                    directorDecisions += d
                    telegraph(PendingDirectorSpawn(
                        dueTic = tic + DirectorFairness.TELEGRAPH_TICS,
                        zoneId = "", decision = d,
                    ))
                    spawned++
                } else if (spawnDecision(d)) spawned++
            }
            if (spawned > 0) events += Event.DirectorWave(trigger, spawned)
            return
        }
        if (zoneDirectorEnabled || !zoneLegacyMode) {
            // Zones own the campaign budget; an invalid authored
            // overlay fails closed. Legacy prototype runs only on
            // explicit empty-overlay opt-out.
            return
        }
        val power = DirectorMath.powerScore(health, armor, ownedWeapons.size, ammo, backpack)
        val baseline = DirectorMath.baselineThreat(placedMonsterCosts)
        val budget = dev.sovereign.nodesengine.core.DirectorBudget.compute(power, baseline)
        val dominant = ammo.entries.maxByOrNull { it.value }?.key ?: AmmoType.NONE
        val director = PrototypeDirector(
            hellEscalates = settings.hellEscalates,
            dominantAmmo = dominant,
        )
        val seed = (rngPlaysim.state.toLong() shl 32) or (tic.toLong() and 0xFFFFFFFFL)
        val decisions = director.plan(
            seed, budget, chapterIndex,
            registries.things.all(), directorAnchors,
        ).map { it.copy(trigger = trigger) }
        var spawned = 0
        for (decision in decisions) {
            if (spawnDecision(decision)) spawned++
        }
        if (spawned > 0) events += Event.DirectorWave(trigger, spawned)
    }

    // ---- DirectorZones snapshot state (SNSV v14) ----
    // Line format; ids/grafts are separator-safe by validation.
    // dzs1 / budget / seed / ammo / fingerprint / counters /
    // encodedInputs / pending / zoneThings / eliteThings / graft2 /
    // slainElites / exitCarry+exitFed / awaiting / directorThings /
    // chapter / eliteName / ngTier / carryIn (line 18, lane07;
    // 15/18-line legacy states parse with carryIn = 0, which is
    // exact: pre-lane budgets never included carry).
    // Pre-arm (or invalid-overlay) director-active maps with carry
    // record the minimal "dzs0\n<carryIn>" so a save taken before
    // the first trigger cannot silently drop the recorded input.
    // Inert profiles record nothing (Q5 isolation).
    private fun zoneDirectorStateString(): String {
        if (!directorActive) return ""
        val director = zoneDirector
        if (director == null || !director.enabled) {
            // Legacy empty-overlay opt-out never consumes carry
            // (arm returns before budgeting), but the record is
            // preserved so snapshot/hash survive save/restore.
            return if (directorCarryInPoints > 0) {
                "dzs0\n$directorCarryInPoints"
            } else ""
        }
        val overlay = zoneOverlayUsed ?: return ""
        val config = ZoneDirectorConfig(
            profile = profile, mode = settings.mode, seed = zoneSeedUsed,
            chapterIndex = chapterIndex,
            totalBudget = dev.sovereign.nodesengine.core.DirectorBudget(zoneBudgetPoints),
            zones = overlay.zones, namedElites = overlay.namedElites,
            roster = registries.things.all(),
            directorVersion = overlay.directorVersion,
        )
        fun decisionFields(d: DirectorDecision) =
            "${d.trigger.name},${d.thing.editorNumber},${d.anchor.x}," +
                "${d.anchor.y},${d.anchor.sectorTag},${d.eliteGraft ?: ""}"
        return listOf(
            "dzs1",
            zoneBudgetPoints.toString(),
            zoneSeedUsed.toString(),
            zoneDominantAmmo.name,
            overlay.fingerprint(),
            "$authoredKillCount,$playerDeathsOnMap,$lastKillPermilleFed",
            DormantZoneDirector.encodeInputs(config, recordedZoneInputs),
            pendingDirectorSpawns.joinToString(";") {
                "${it.dueTic},${it.zoneId},${decisionFields(it.decision)}," +
                    "${it.eliteId},${it.grafts.joinToString("+")}," +
                    "${it.hpScalePermille}"
            },
            zoneWaveThingIds.entries.sortedBy { it.key }.joinToString(";") {
                "${it.key}:${it.value.sorted().joinToString(",")}"
            },
            eliteThingIds.entries.sortedBy { it.key }.joinToString(";") {
                "${it.key}:${it.value}"
            },
            things.filter { it.eliteGraft2 != null }
                .joinToString(";") { "${it.id}:${it.eliteGraft2}" },
            slainEliteIds.sorted().joinToString(","),
            "$directorExitCarry,${if (zoneExitFed) 1 else 0}",
            zoneWaveAwaitingClear.sorted().joinToString(","),
            directorThingIds.sorted().joinToString(","),
            // Recorded overlay identity (lines 15-17): a seam save's
            // candidate simulator is built from the NEXT position, so
            // restore rebuilds this map's overlay from these, not
            // from the candidate's chapter/elite.
            chapterIndex.toString(),
            directorNamedEliteName ?: "",
            directorNgPlusTier.toString(),
            directorCarryInPoints.toString(),
        ).joinToString("\n")
    }

    private data class ParsedZoneState(
        val budget: Int, val seed: Long, val ammo: AmmoType,
        val fingerprint: String, val authoredKills: Int,
        val deaths: Int, val lastPermille: Int,
        val inputs: List<ZoneInput>,
        val pending: List<PendingDirectorSpawn>,
        val zoneThings: Map<String, Set<Int>>,
        val eliteThings: Map<String, Int>,
        val graft2: Map<Int, String>,
        val slain: Set<String>, val exitCarry: Int, val exitFed: Boolean,
        val awaitingClear: Set<String>, val directorThings: Set<Int>,
        val chapter: Int, val overlay: ZoneDirectorOverlay,
        val carryIn: Int = 0,
    )

    private fun parseZoneDirectorState(raw: String): ParsedZoneState? {
        return try {
            val lines = raw.split("\n")
            if ((lines.size != 15 && lines.size != 18 &&
                    lines.size != 19) ||
                lines[0] != "dzs1") return null
            // Carry-in is part of the recorded budget: a crafted
            // value outside the cap, or above the budget it was
            // supposedly folded into, fails closed.
            val carryIn = if (lines.size == 19) lines[18].toInt() else 0
            if (carryIn !in 0..DirectorFairness.CARRY_CAP ||
                carryIn > lines[1].toInt()) return null
            val counters = lines[5].split(",").map { it.toInt() }
            if (counters.size != 3) return null
            val recChapter = if (lines.size >= 18) lines[15].toInt()
                else chapterIndex
            val overlay = if (lines.size >= 18) effectiveZoneOverlay(
                chapter = recChapter,
                eliteName = lines[16].ifEmpty { null },
                ngTier = lines[17].toInt(),
            ) else effectiveZoneOverlay()
            if (!directorActive) return null
            if (overlay.fingerprint() != lines[4]) return null
            val (_, inputs) = DormantZoneDirector.decodeInputs(
                lines[6], overlay.directorVersion)
            val pending = if (lines[7].isEmpty()) emptyList()
            else lines[7].split(";").map { row ->
                val f = row.split(",")
                // due,zone,trigger,thing,x,y,tag,graft,elite,grafts,hp
                if (f.size != 11) return null
                val eliteId = f[8]
                val eliteName = overlay.namedElites
                    .firstOrNull { it.id == eliteId }?.name ?: ""
                PendingDirectorSpawn(
                    dueTic = f[0].toInt(), zoneId = f[1],
                    decision = DirectorDecision(
                        trigger = DirectorTrigger.valueOf(f[2]),
                        thing = ThingId(f[3].toInt()),
                        anchor = SpawnAnchor(
                            map.name, f[4].toInt(), f[5].toInt(), f[6].toInt()),
                        eliteGraft = f[7].ifEmpty { null },
                    ),
                    eliteId = eliteId, eliteName = eliteName,
                    grafts = if (f[9].isEmpty()) emptyList() else f[9].split("+"),
                    hpScalePermille = f[10].toInt(),
                )
            }
            fun idMap(line: String): Map<String, Set<Int>> =
                if (line.isEmpty()) emptyMap()
                else line.split(";").associate { entry ->
                    val kv = entry.split(":", limit = 2)
                    kv[0] to if (kv[1].isEmpty()) emptySet()
                    else kv[1].split(",").map { it.toInt() }.toSet()
                }
            val exit = lines[12].split(",")
            ParsedZoneState(
                budget = lines[1].toInt(), seed = lines[2].toLong(),
                ammo = AmmoType.valueOf(lines[3]),
                fingerprint = lines[4],
                authoredKills = counters[0], deaths = counters[1],
                lastPermille = counters[2], inputs = inputs,
                pending = pending, zoneThings = idMap(lines[8]),
                eliteThings = idMap(lines[9]).mapValues { it.value.single() },
                graft2 = if (lines[10].isEmpty()) emptyMap()
                else lines[10].split(";").associate {
                    val kv = it.split(":", limit = 2)
                    kv[0].toInt() to kv[1]
                },
                slain = if (lines[11].isEmpty()) emptySet()
                else lines[11].split(",").toSet(),
                exitCarry = exit[0].toInt(), exitFed = exit[1] == "1",
                awaitingClear = if (lines[13].isEmpty()) emptySet()
                else lines[13].split(",").toSet(),
                directorThings = if (lines[14].isEmpty()) emptySet()
                else lines[14].split(",").map { it.toInt() }.toSet(),
                chapter = recChapter, overlay = overlay,
                carryIn = carryIn,
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Rebuild reducer by replaying recorded inputs (events
     *  discarded: things/pending come from the snapshot itself).
     *  Pure: called during restore validation, before any sim
     *  state mutates, so a validation failure is a clean false. */
    private fun prepareZoneDirector(
        parsed: ParsedZoneState,
    ): DormantZoneDirector? {
        if (!directorActive) return null
        val overlay = parsed.overlay
        if (overlay.fingerprint() != parsed.fingerprint) return null
        val config = ZoneDirectorConfig(
            profile = profile, mode = settings.mode, seed = parsed.seed,
            chapterIndex = parsed.chapter,
            totalBudget = dev.sovereign.nodesengine.core.DirectorBudget(parsed.budget),
            zones = overlay.zones, namedElites = overlay.namedElites,
            roster = registries.things.all(),
            hellEscalates = settings.hellEscalates,
            dominantAmmo = parsed.ammo, ngPlusTier = overlay.ngPlusTier,
            globalMaxConcurrent = overlay.globalMaxConcurrent,
            directorVersion = overlay.directorVersion,
        )
        val director = try {
            DormantZoneDirector.replay(config, parsed.inputs).first
        } catch (e: Exception) {
            return null
        }
        return director.takeIf { it.enabled }
    }

    private fun restoreZoneDirectorState(
        parsed: ParsedZoneState,
        director: DormantZoneDirector,
    ) {
        val overlay = parsed.overlay
        zoneDirector = director
        zoneArmed = true; zoneLegacyMode = false
        zoneOverlayUsed = overlay
        zoneBudgetPoints = parsed.budget; zoneSeedUsed = parsed.seed
        zoneDominantAmmo = parsed.ammo
        recordedZoneInputs.clear(); recordedZoneInputs += parsed.inputs
        pendingDirectorSpawns.clear(); pendingDirectorSpawns += parsed.pending
        zoneWaveThingIds.clear()
        for ((zoneId, ids) in parsed.zoneThings) {
            zoneWaveThingIds[zoneId] = ids.toMutableSet()
        }
        zoneWaveAwaitingClear.clear(); zoneWaveAwaitingClear += parsed.awaitingClear
        eliteThingIds.clear(); eliteThingIds += parsed.eliteThings
        pendingEliteSlain.clear()
        slainEliteIds.clear(); slainEliteIds += parsed.slain
        directorThingIds.clear(); directorThingIds += parsed.directorThings
        authoredKillCount = parsed.authoredKills
        playerDeathsOnMap = parsed.deaths
        lastKillPermilleFed = parsed.lastPermille
        directorExitCarry = parsed.exitCarry
        zoneExitFed = parsed.exitFed
        directorCarryInRecorded = parsed.carryIn
        for (thing in things) thing.eliteGraft2 = parsed.graft2[thing.id]
    }

    private fun solidRadius(type: Int): Int {
        registries.things[ThingId(type)]?.let { return it.radius }
        return Markers.DECORATION_RADII[type] ?: 0
    }

    private fun isqrt(value: Long): Long {
        if (value <= 0) return 0
        var root = kotlin.math.sqrt(value.toDouble()).toLong()
        while ((root + 1) * (root + 1) <= value) root++
        while (root * root > value) root--
        return root
    }

    // ================= M8 MBF21 frame machine + sectors =================
    // Frame chains execute only when MBF21 features are active.
    // Codepointers dispatch through registries.actions (registry
    // data, Sovereign-extensible), never a hardcoded switch.
    // Zero-duration chains are guarded (16 steps/tic, Codex Brain
    // game-ai trap). Movement for frame-driven monsters reuses the
    // chase mover as a labeled approximation (no A_Chase in the
    // MBF21 set; documented chains drive attacks via codepointers).

    fun frameDuration(frame: Int): Int {
        val def = registries.dehacked.frameDefs[frame] ?: return 1
        var duration = def.duration
        if (skill >= 5 && duration > 0 &&
            def.mbf21Bits and Mbf21FrameBits.SKILL5FAST != 0
        ) duration = (duration + 1) / 2
        return duration
    }

    private fun enterFrame(thing: ThingState, frame: Int) {
        var current = frame
        var guard = 0
        while (current >= 0 && guard++ < 16) {
            val def = registries.dehacked.frameDefs[current]
            if (def == null) { thing.frame = -1; return }
            thing.frame = current
            thing.frameTics = frameDuration(current)
            val result = executeFrameAction(def, thing, null, fireHeld = false)
            if (result is ActionResult.Jump) {
                current = result.frame
                continue
            }
            return
        }
    }

    private fun updateFrameThing(thing: ThingState) {
        val def = thing.definition ?: return
        if (thing.attackCooldown > 0) thing.attackCooldown--
        if (thing.reactionTics > 0) thing.reactionTics--
        if (thing.thresholdTics > 0) thing.thresholdTics--
        if (thing.phase == ThingPhase.PAIN) {
            if (--thing.painTics <= 0) thing.phase = ThingPhase.CHASE
        }
        // Sight waking for frame-driven monsters (table-AI parity).
        if (thing.phase == ThingPhase.IDLE && thing.isMonster) {
            if (thing.friendly) {
                val foe = acquireHostileTarget(thing)
                if (foe >= 0) wakeThing(thing, foe)
            } else if (!playerDead && (tic + thing.id) % 4 == 0 &&
                canSeePlayer(thing)
            ) {
                wakeThing(thing, -2)
            }
        }
        if (thing.frameTics > 0) thing.frameTics--
        if (thing.frameTics == 0 && thing.frame >= 0) {
            val current = registries.dehacked.frameDefs[thing.frame]
            val next = current?.next ?: 0
            if (next <= 0) {
                // Chain ended: dead things stay dead; living things
                // fall back to table AI (labeled approximation).
                thing.frame = -1
            } else {
                enterFrame(thing, next)
            }
        }
        // Chase movement while awake (approximation, see header).
        if (thing.isMonster && thing.phase == ThingPhase.CHASE) {
            if (thing.targetId == -1) {
                thing.targetId = if (thing.friendly) acquireHostileTarget(thing)
                    else if (!playerDead && canSeePlayer(thing)) -2 else -1
            }
            val target = targetPos(thing.targetId)
            if (target != null) {
                moveMonsterToward(thing, def, target.first, target.second, target.third)
            }
        }
        applyThingMomentum(thing)
    }

    private fun enterWeaponFrame(frame: Int, fireHeld: Boolean) {
        var current = frame
        var guard = 0
        while (current >= 0 && guard++ < 16) {
            val def = registries.dehacked.frameDefs[current]
            if (def == null) { weaponFrame = -1; return }
            weaponFrame = current
            weaponFrameTics = frameDuration(current)
            val weapon = registries.weapons.all()
                .firstOrNull { it.id.name == currentWeapon }
            val result = executeFrameAction(def, null, weapon, fireHeld)
            if (result is ActionResult.Jump) {
                // RefireTo only jumps while fire is held (documented).
                if (def.action == "RefireTo" && !fireHeld) return
                current = result.frame
                continue
            }
            return
        }
    }

    private fun updateWeaponFrame(cmd: TicCmd) {
        if (weaponFrameTics > 0) weaponFrameTics--
        if (weaponFrameTics == 0 && weaponFrame >= 0) {
            val next = registries.dehacked.frameDefs[weaponFrame]?.next ?: 0
            if (next <= 0) weaponFrame = -1
            else enterWeaponFrame(next, cmd.fire)
        }
    }

    private fun executeFrameAction(
        def: FrameDef, thing: ThingState?, weapon: WeaponDefinition?,
        fireHeld: Boolean,
    ): ActionResult {
        val name = def.action ?: return ActionResult.Continue
        val action = registries.actions[name] ?: return ActionResult.Continue
        var args = def.args
        if (args.all { it == 0 }) {
            // Thing/weapon block Args act as defaults (documented
            // shape in BEX examples; frame Args win when present).
            val fallback = when {
                thing?.definition?.dehNumber?.let {
                    registries.dehacked.thingArgs[it]
                } != null -> registries.dehacked.thingArgs[thing.definition!!.dehNumber]
                weapon != null && weapon.dehIndex >= 0 ->
                    registries.dehacked.weaponArgs[weapon.dehIndex]
                else -> null
            }
            if (fallback != null) args = fallback
        }
        return action.handler(SimActionContext(thing, weapon), args)
    }

    /** Resolve a DeHackEd thing number to a definition: explicit
     *  dehNumber first, then the documented editor table. */
    private fun dehThingDef(dehNumber: Int): ThingDefinition? =
        registries.things.all().firstOrNull { it.dehNumber == dehNumber }
            ?: dev.sovereign.nodesengine.core.DehackedPatch.THING_EDITOR[dehNumber]
                ?.let { registries.things[ThingId(it)] }

    private fun standardFlagsOf(thing: ThingState): Int {
        var flags = 0
        if (thing.solid) flags = flags or 0x2
        if (thing.isMonster) flags = flags or 0x4 or 0x400000
        if (thing.definition?.flying == true) flags = flags or 0x200 or 0x4000
        if (thing.friendly) flags = flags or Int.MIN_VALUE
        flags = flags or thing.extraStdFlags
        flags = flags and thing.removedStdFlags.inv()
        return flags
    }

    /** MBF21 sector bits: alternate instant-death damage (4096) and
     *  instant grounded-monster death (8192), documented semantics. */
    private fun updateMbf21Sectors() {
        val sectorIndex = playerSector
        if (sectorIndex >= 0 && onGround && !playerDead) {
            val decoded = boomSectorSpecial(sectorIndex)
            if (decoded?.alternateDamage == true) {
                val protected_ = powerupTics.containsKey("radsuit") ||
                    powerupTics.containsKey("invulnerability")
                when (decoded.alternateMode) {
                    0 -> if (!protected_) killPlayerInstant()
                    1 -> killPlayerInstant()
                    2 -> { killPlayerInstant(); levelComplete = true; secretExit = false
                        events += Event.LevelComplete(false) }
                    3 -> { killPlayerInstant(); levelComplete = true; secretExit = true
                        events += Event.LevelComplete(true) }
                }
            }
        }
        for (thing in things.toList()) {
            if (!thing.isMonster || !thing.alive) continue
            if (thing.definition?.flying == true) continue
            val idx = sectorIndexAt(thing.xRaw, thing.yRaw)
            if (idx < 0) continue
            val decoded = boomSectorSpecial(idx) ?: continue
            if (decoded.killGroundedMonsters &&
                thing.zRaw <= sectors[idx].floorRaw + (4 shl 16)
            ) {
                damageThing(thing, Int.MAX_VALUE / 2, -1)
            }
        }
    }

    private fun killPlayerInstant() {
        if (playerDead) return
        playerDeathsOnMap++
        health = 0
        playerDead = true
        deadTics = 0
        events += Event.PlayerDied
    }

    /** Voodoo doll damage mirroring (M8-7): damaging floors and
     *  crushers acting on a doll damage the player. Hitscan/splash
     *  mirroring lives in hitscanFromPlayer/explodeAt. */
    private fun updateVoodooDamage() {
        if (voodooDolls.isEmpty() || playerDead) return
        for (doll in voodooDolls) {
            val idx = sectorIndexAt(doll.xRaw, doll.yRaw)
            if (idx < 0) continue
            val state = sectors[idx]
            val percent = if (BoomSectorSpecial.isGeneralized(state.special)) {
                BoomSectorSpecial.decode(state.special).damagePercent
            } else when (state.special) {
                5 -> 10; 7 -> 5; 4, 11, 16 -> 20; else -> 0
            }
            if (percent > 0 && tic % 32 == 0 &&
                !powerupTics.containsKey("radsuit")
            ) {
                damagePlayer(percent, -1)
            }
            if (tic % 4 == 0 && state.ceilRaw - state.floorRaw < PLAYER_HEIGHT shl 16 &&
                movers.any { it.crush && it.ceiling && it.sector == idx }
            ) {
                damagePlayer(10, -1)
            }
        }
    }

    /**
     * UMAPINFO boss actions (M9, ID24 only): when every thing of the
     * named type is dead, fire the linedef special on the tag.
     * bossaction addresses by DeHackEd number, bossactionednum by
     * editor number. Fires once per action.
     */
    private fun checkBossActions() {
        if (!id24Active) return
        val actions = umapInfo?.bossActions ?: return
        for ((index, action) in actions.withIndex()) {
            if (index in bossActionsFired) continue
            val types = when {
                action.editorNumber != null -> setOf(action.editorNumber)
                action.dehThingNumber != null -> registries.things.all()
                    .filter { it.dehNumber == action.dehThingNumber }
                    .map { it.id.editorNumber }.toSet()
                else -> emptySet()
            }
            if (types.isEmpty()) continue
            val spawned = things.filter { it.type in types && it.isMonster }
            if (spawned.isEmpty() || spawned.any { it.alive }) continue
            bossActionsFired += index
            id24StatePresent = true
            val def = resolveSpecial(action.lineSpecial) ?: continue
            val lineIndex = map.linedefs.indexOfFirst { it.tag == action.tag }
            if (lineIndex >= 0) activate(lineIndex, def)
        }
        // Tyrant Boss1/Boss2 MAP07 shape (666 lower / 667 raise),
        // mirroring Mancubus/Arachnotron documented triggers.
        if (map.name.uppercase() == "MAP07") {
            fun allDead(type: Int): Boolean {
                val spawned = things.filter { it.type == type }
                return spawned.isNotEmpty() && spawned.none { it.alive }
            }
            if (allDead(36870)) {
                for ((i, state) in sectors.withIndex()) {
                    if (state.tag == 666) {
                        val target = neighborSectors(i)
                            .minOfOrNull { sectors[it].floorRaw } ?: state.floorRaw
                        addMover(Mover(i, false, target, 1 shl 16, -1, null))
                    }
                }
            }
            if (allDead(36871)) {
                for ((i, state) in sectors.withIndex()) {
                    if (state.tag == 667) {
                        val target = neighborSectors(i)
                            .maxOfOrNull { sectors[it].floorRaw } ?: state.floorRaw
                        addMover(Mover(i, false, target, 1 shl 16, -1, null))
                    }
                }
            }
        }
    }

    /**
     * Monster respawn: Nightmare (skill 5) documented respawn after
     * ~12 s at the spawn point; ID24HACKED respawn behavior overrides
     * at ID24 compat (1 = never, 2 = always). Deterministic, no RNG.
     */
    private fun updateRespawn() {
        for (thing in things) {
            if (thing.phase != ThingPhase.DEAD || !thing.isMonster) continue
            val behavior = thing.definition?.respawnBehavior ?: 0
            val shouldRespawn = when {
                id24Active && behavior == 1 -> false
                id24Active && behavior == 2 -> true
                else -> skill >= 5
            }
            if (!shouldRespawn) continue
            if (++thing.deadTics >= 12 * TICS_PER_SECOND) {
                thing.deadTics = 0
                thing.health = thing.definition?.hitPoints ?: 1
                thing.phase = ThingPhase.IDLE
                thing.solid = true
                thing.targetId = -1
                thing.xRaw = thing.spawnXRaw; thing.yRaw = thing.spawnYRaw
                thing.zRaw = thing.spawnZRaw
                thing.momXRaw = 0; thing.momYRaw = 0; thing.momZRaw = 0
                thing.burnTics = 0
                if (id24Active && behavior == 2) id24StatePresent = true
            }
        }
    }

    /** What the last boss's death does on the boss levels
     *  (documented): E1M8 and E4M8 lower the floors tagged 666 to
     *  the lowest one beside them, E4M6 opens the rooms tagged 666
     *  like a fast door, E2M8 and E3M8 end the level, MAP07 lowers
     *  666 and raises 667. MAP30 has no exit line at all: the
     *  Boss Brain's (type 88) death ends the level -- as a
     *  singleton, inside a joined lump whose [bossRegions] name
     *  a MAP30 origin, or through a host-supplied [bossDeathGate]
     *  (the generic form a merged lump's definition declares;
     *  shooter/target/spawned-monster deaths never fire it, and
     *  neither does a brain spawning outside the gate origin).
     *  The levels need it to be finished, so it works in every
     *  profile -- never ID24- or director-gated. In a joined
     *  lump each map keeps its own bosses and its own numbers
     *  (see [bossRegions]). Completion is immediate, so a
     *  Nightmare respawn of the brain can never resurrect past
     *  the advance (tick stops at levelComplete), and the
     *  endLevel guard makes the event exactly-once. */
    private fun checkBossTriggers(dead: ThingState) {
        fun home(thing: ThingState): BossRegion? {
            val sector = sectorIndexAt(thing.spawnXRaw, thing.spawnYRaw)
            return bossRegions.firstOrNull { sector in it.sectors }
        }
        fun endLevel() {
            if (levelComplete) return
            levelComplete = true; events += Event.LevelComplete(false)
        }
        // Boss-death advance gate, before the boss-bits early
        // return: the Boss Brain carries none of those bits.
        // Scope is the gate's sector range when the host gave
        // one, else the origin's boss region when regions are
        // known, else the whole lump (singleton). A dead thing
        // outside the scope, of the wrong type, or with a
        // same-type survivor inside the scope never fires it.
        // MAP30 is a property of the origin, not the lump: the
        // singleton map name, or a MAP30 boss region inside a
        // joined lump, both arm the same gate even when the
        // host passed none.
        val gate = bossDeathGate ?: if (
            map.name.equals("MAP30", ignoreCase = true) ||
            bossRegions.any {
                it.map.equals("MAP30", ignoreCase = true)
            }
        ) {
            BossDeathGate(originMap = "MAP30")
        } else {
            null
        }
        if (gate != null && dead.type == gate.thingType) {
            val scope: IntRange? = gate.sectors
                ?: bossRegions.firstOrNull {
                    it.map.equals(gate.originMap, ignoreCase = true)
                }?.sectors
            fun inScope(thing: ThingState): Boolean {
                if (scope != null) {
                    return sectorIndexAt(
                        thing.spawnXRaw, thing.spawnYRaw) in scope
                }
                // No range and no origin region: whole lump only
                // when no regions claim the thing for another
                // origin (fail closed inside a joined lump whose
                // facts omitted the gate origin -- the host
                // definition's marker is the fix, see
                // MergedOperationHost.parseFacts synthesis).
                return bossRegions.isEmpty() || home(thing)?.map
                    ?.equals(gate.originMap, ignoreCase = true) == true
            }
            if (inScope(dead) && things.none {
                    it !== dead && it.alive &&
                        it.type == gate.thingType && inScope(it)
                }
            ) {
                endLevel()
                return
            }
        }
        val bits = mbf21BitsOf(dead)
        if (bits and BOSS_LEVEL_BITS == 0) return
        val region = if (bossRegions.isEmpty()) null else home(dead) ?: return
        fun lastOf(bit: Int): Boolean = bits and bit != 0 && things.none {
            it !== dead && it.alive && it.isMonster && mbf21BitsOf(it) and bit != 0 &&
                (region == null || home(it) == region)
        }
        fun tagged(tag: Int) = sectors.indices.filter {
            sectors[it].tag == tag + (region?.tagBase ?: 0) && (region == null || it in region.sectors)
        }
        fun lowerTag(tag: Int) {
            for (index in tagged(tag)) {
                val target = neighborSectors(index)
                    .minOfOrNull { sectors[it].floorRaw } ?: sectors[index].floorRaw
                addMover(Mover(index, false, target, 1 shl 16, -1, null))
            }
        }
        fun raiseTag(tag: Int) {
            for (index in tagged(tag)) {
                val target = neighborSectors(index)
                    .maxOfOrNull { sectors[it].floorRaw } ?: sectors[index].floorRaw
                addMover(Mover(index, false, target, 1 shl 16, -1, null))
            }
        }
        when ((region?.map ?: map.name).uppercase()) {
            "MAP07" -> {
                if (lastOf(Mbf21ThingBits.MAP07BOSS1)) lowerTag(666)
                if (lastOf(Mbf21ThingBits.MAP07BOSS2)) raiseTag(667)
            }
            "E1M8" -> if (lastOf(Mbf21ThingBits.E1M8BOSS)) lowerTag(666)
            "E2M8" -> if (lastOf(Mbf21ThingBits.E2M8BOSS)) endLevel()
            "E3M8" -> if (lastOf(Mbf21ThingBits.E3M8BOSS)) endLevel()
            "E4M6" -> if (lastOf(Mbf21ThingBits.E4M6BOSS)) {
                for (index in tagged(666)) startDoor(index, BOSS_DOOR)
            }
            "E4M8" -> if (lastOf(Mbf21ThingBits.E4M8BOSS)) lowerTag(666)
        }
    }

    /** Codepointer surface implementation (see ActionContext). */
    private inner class SimActionContext(
        private val thing: ThingState?,
        private val weapon: WeaponDefinition?,
    ) : ActionContext {
        override val actorHealth: Int get() = thing?.health ?: health
        override val actorMaxHealth: Int
            get() = thing?.definition?.hitPoints ?: 100
        override val actorId: Int get() = thing?.id ?: -2
        override val hasTarget: Boolean
            get() = thing != null && targetPos(thing.targetId) != null
        override val hasTracer: Boolean
            get() = thing != null && thing.tracerId != -1
        override val targetDistanceUnits: Int
            get() {
                val t = thing ?: return -1
                val pos = targetPos(t.targetId) ?: return -1
                return distRaw(t.xRaw, t.yRaw, pos.first, pos.second) shr 16
            }
        override val targetVisible: Boolean
            get() {
                val t = thing ?: return false
                val pos = targetPos(t.targetId) ?: return false
                val eyeZ = t.zRaw + (((t.definition?.height ?: 56) - 8) shl 16)
                return lineOfSight(t.xRaw, t.yRaw, eyeZ,
                    pos.first, pos.second, pos.third + (41 shl 16))
            }
        override val standardFlags: Int
            get() = thing?.let { standardFlagsOf(it) } ?: 0
        override val mbf21Flags: Int
            get() = thing?.let { mbf21BitsOf(it) } ?: 0

        private fun actorPos(): Triple<Int, Int, Int> =
            thing?.let { Triple(it.xRaw, it.yRaw, it.zRaw) }
                ?: Triple(xRaw, yRaw, zRaw + (41 shl 16))
        private fun actorAngleDeg(): Double =
            thing?.angleDegrees?.toDouble() ?: angleDegrees

        override fun spawnObject(
            dehType: Int, angleFixed: Int, xOfs: Int, yOfs: Int, zOfs: Int,
            xVel: Int, yVel: Int, zVel: Int,
        ): Boolean {
            val def = dehThingDef(dehType) ?: return false
            val (ax, ay, az) = actorPos()
            val facing = Angles.fromDegrees(actorAngleDeg())
            val cos = Angles.cos(facing).raw.toLong()
            val sin = Angles.sin(facing).raw.toLong()
            // x = forward, y = left (documented SpawnObject axes).
            val ox = ((xOfs.toLong() * cos - yOfs.toLong() * sin) shr 16).toInt()
            val oy = ((xOfs.toLong() * sin + yOfs.toLong() * cos) shr 16).toInt()
            val vx = ((xVel.toLong() * cos - yVel.toLong() * sin) shr 16).toInt()
            val vy = ((xVel.toLong() * sin + yVel.toLong() * cos) shr 16).toInt()
            val spawned = spawnMonster(
                def.id.editorNumber, ax + ox, ay + oy,
                elite = null, split = true,
            ) ?: return false
            spawned.zRaw = az + zOfs
            spawned.momXRaw = vx; spawned.momYRaw = vy; spawned.momZRaw = zVel
            spawned.angleDegrees =
                ((actorAngleDeg() + angleFixed / 65536.0).toInt() % 360 + 360) % 360
            spawned.friendly = thing?.friendly ?: def.friendly
            if (thing != null) {
                spawned.targetId = thing.targetId
                spawned.tracerId = thing.tracerId
                if (spawned.isMonster && thing.phase == ThingPhase.CHASE) {
                    spawned.phase = ThingPhase.CHASE
                }
            }
            // Non-monster with velocity behaves as a projectile.
            if (!def.monster && (vx != 0 || vy != 0)) {
                spawned.phase = ThingPhase.PROJECTILE
                spawned.solid = false
                spawned.projDamageMax = def.missileDamage
                spawned.projSplashRadius = def.explosionRadius
                spawned.projSplashDamage = def.explosionDamage
                spawned.projOwnerId = actorId
                spawned.projOwnerDef = thing?.definition ?: def
                spawned.projLifeTics = 35 * 10
            }
            mbf21StatePresent = true
            return true
        }

        override fun monsterProjectile(
            dehType: Int, angleFixed: Int, pitchFixed: Int, hOfs: Int, vOfs: Int,
        ) {
            val t = thing ?: return
            val projDef = dehThingDef(dehType)
            val target = targetPos(t.targetId)
            val (ax, ay, az) = actorPos()
            val tx = target?.first ?: ax + (Angles.cos(
                Angles.fromDegrees(actorAngleDeg())).raw * 16)
            val ty = target?.second ?: ay + (Angles.sin(
                Angles.fromDegrees(actorAngleDeg())).raw * 16)
            val tz = (target?.third ?: az) + (32 shl 16) + vOfs
            val speed = (projDef?.missileSpeed?.takeIf { it > 0 }
                ?: t.definition?.missileSpeed ?: 10)
            spawnProjectile(
                fromX = ax, fromY = ay,
                fromZ = az + (((t.definition?.height ?: 56) - 16) shl 16) + vOfs,
                targetX = tx, targetY = ty, targetZ = tz,
                speedUnits = speed.coerceAtLeast(1),
                damageMax = projDef?.missileDamage?.takeIf { it > 0 }
                    ?: t.definition?.missileDamage ?: 24,
                ownerId = t.id,
                splashRadius = projDef?.explosionRadius ?: 0,
                splashDamage = projDef?.explosionDamage ?: 0,
                spreadDegrees = angleFixed / 65536,
            )
        }

        override fun monsterBullet(
            hSpreadFixed: Int, vSpreadFixed: Int, numBullets: Int,
            damageBase: Int, damageDice: Int,
        ) {
            val t = thing ?: return
            val target = targetPos(t.targetId) ?: return
            val dist = distRaw(t.xRaw, t.yRaw, target.first, target.second) shr 16
            val pellets = if (numBullets == 0) 1 else numBullets
            val base = if (damageBase == 0) 3 else damageBase
            val dice = if (damageDice == 0) 5 else damageDice
            val hitChance = (115 - dist / 5).coerceIn(20, 125)
            repeat(pellets.coerceIn(1, 64)) {
                // Spread consumes playsim RNG deterministically.
                if (hSpreadFixed != 0) rngPlaysim.nextInt(256)
                if (vSpreadFixed != 0) rngPlaysim.nextInt(256)
                if (rngPlaysim.nextByte() < hitChance) {
                    damageTarget(t.targetId,
                        base * (1 + rngPlaysim.nextInt(dice.coerceAtLeast(1))), t.id)
                }
            }
        }

        override fun monsterMelee(
            damageBase: Int, damageDice: Int, soundDeh: Int, rangeFixed: Int,
        ) {
            val t = thing ?: return
            val target = targetPos(t.targetId) ?: return
            val reach = if (rangeFixed > 0) rangeFixed
                else (t.radius + 48) shl 16
            if (distRaw(t.xRaw, t.yRaw, target.first, target.second) > reach) return
            val base = if (damageBase == 0) 3 else damageBase
            val dice = if (damageDice == 0) 8 else damageDice
            damageTarget(t.targetId,
                base * (1 + rngPlaysim.nextInt(dice.coerceAtLeast(1))), t.id)
        }

        override fun radiusDamage(damage: Int, radius: Int) {
            val (ax, ay, az) = actorPos()
            explodeAt(ax, ay, az, radius, damage, actorId, excludeId = actorId)
        }

        override fun noiseAlert() {
            val (ax, ay, _) = actorPos()
            noiseSector = sectorIndexAt(ax, ay)
            noiseTic = tic
        }

        override fun healChase() {
            val t = thing ?: return
            val corpse = things.firstOrNull {
                it.phase == ThingPhase.DEAD && it.isMonster && it.type != 64 &&
                    distRaw(t.xRaw, t.yRaw, it.xRaw, it.yRaw) < (192 shl 16)
            }
            if (corpse != null) {
                corpse.health = corpse.definition?.hitPoints ?: 1
                corpse.phase = ThingPhase.CHASE
                corpse.solid = true
                corpse.targetId = t.targetId
                corpse.definition?.respawnFrame?.takeIf { it >= 0 }
                    ?.let { enterFrame(corpse, it) }
            }
        }

        override fun seekTracer(thresholdFixed: Int, maxTurnFixed: Int) {
            val t = thing ?: return
            val pos = targetPos(if (t.tracerId != -1) t.tracerId else -2)
                ?: return
            val dx = (pos.first - t.xRaw).toLong()
            val dy = (pos.second - t.yRaw).toLong()
            val dist = isqrt((dx shr 16) * (dx shr 16) +
                (dy shr 16) * (dy shr 16)).coerceAtLeast(1)
            val speed = isqrt(
                (t.momXRaw.toLong() * t.momXRaw +
                    t.momYRaw.toLong() * t.momYRaw) shr 16
            ).coerceAtLeast(1)
            val wantX = (dx / dist * speed).toInt()
            val wantY = (dy / dist * speed).toInt()
            // Turn rate approximation (threshold/maxturn scaling).
            t.momXRaw += (wantX - t.momXRaw) / 4
            t.momYRaw += (wantY - t.momYRaw) / 4
        }

        override fun findTracer() {
            val t = thing ?: return
            t.tracerId = if (t.friendly) acquireHostileTarget(t) else -2
        }

        override fun clearTracer() {
            thing?.tracerId = -1
        }

        override fun addFlags(standard: Int, mbf21: Int) {
            val t = thing ?: return
            t.extraStdFlags = t.extraStdFlags or standard
            t.removedStdFlags = t.removedStdFlags and standard.inv()
            if (standard and 0x2 != 0) t.solid = true
            if (standard and Int.MIN_VALUE != 0) t.friendly = true
            if (mbf21 != 0) {
                t.mbf21FlagsOverride = mbf21BitsOf(t) or mbf21
            }
            mbf21StatePresent = true
        }

        override fun removeFlags(standard: Int, mbf21: Int) {
            val t = thing ?: return
            t.removedStdFlags = t.removedStdFlags or standard
            t.extraStdFlags = t.extraStdFlags and standard.inv()
            if (standard and 0x2 != 0) t.solid = false
            if (standard and Int.MIN_VALUE != 0) t.friendly = false
            if (mbf21 != 0) {
                t.mbf21FlagsOverride = mbf21BitsOf(t) and mbf21.inv()
            }
            mbf21StatePresent = true
        }

        override fun lineEffect(lineType: Int, tag: Int) {
            val def = resolveSpecial(lineType) ?: return
            val lineIndex = map.linedefs.indices.firstOrNull {
                map.linedefs[it].tag == tag
            } ?: map.linedefs.indices.firstOrNull() ?: return
            activate(lineIndex, def, thing)
        }

        override fun weaponProjectile(
            dehType: Int, angleFixed: Int, pitchFixed: Int, hOfs: Int, vOfs: Int,
        ) {
            val projDef = dehThingDef(dehType)
            val dir = angle + Angles.fromDegrees(angleFixed / 65536.0)
            val range = 2048 shl 16
            val tx = xRaw + (Angles.cos(dir).raw.toLong() * range shr 16).toInt()
            val ty = yRaw + (Angles.sin(dir).raw.toLong() * range shr 16).toInt()
            val eyeZ = zRaw + (41 shl 16) + vOfs
            spawnProjectile(
                xRaw, yRaw, eyeZ, tx, ty, eyeZ,
                speedUnits = (projDef?.missileSpeed?.takeIf { it > 0 }
                    ?: weapon?.projectileSpeed?.takeIf { it > 0 } ?: 20),
                damageMax = projDef?.missileDamage?.takeIf { it > 0 }
                    ?: weapon?.damageMax ?: 24,
                ownerId = -2,
                splashRadius = projDef?.explosionRadius
                    ?: weapon?.splashRadius ?: 0,
                splashDamage = projDef?.explosionDamage
                    ?: weapon?.splashDamage ?: 0,
            )
        }

        override fun weaponBullet(
            hSpreadFixed: Int, vSpreadFixed: Int, numBullets: Int,
            damageBase: Int, damageDice: Int,
        ) {
            val pellets = if (numBullets == 0) 1 else numBullets
            val base = if (damageBase == 0) 3 else damageBase
            val dice = if (damageDice == 0) 5 else damageDice
            val spreadDeg = hSpreadFixed / 65536.0
            repeat(pellets.coerceIn(1, 64)) {
                val offset = if (spreadDeg > 0) {
                    (rngPlaysim.nextInt(2001) - 1000) / 1000.0 * spreadDeg
                } else 0.0
                hitscanFromPlayer(
                    angle + Angles.fromDegrees(offset),
                    base * (1 + rngPlaysim.nextInt(dice.coerceAtLeast(1))),
                    maxRange = 2048,
                )
            }
        }

        override fun weaponMelee(
            damageBase: Int, damageDice: Int, berserkFactor: Int,
            soundDeh: Int, rangeFixed: Int,
        ) {
            val reach = if (rangeFixed > 0) rangeFixed else 64 shl 16
            val target = things
                .filter { it.alive && it.phase != ThingPhase.PROJECTILE &&
                    it.definition?.killable != false }
                .filter { distRaw(xRaw, yRaw, it.xRaw, it.yRaw) <=
                    reach + (it.radius shl 16) }
                .minByOrNull { distRaw(xRaw, yRaw, it.xRaw, it.yRaw) }
                ?: return
            val base = if (damageBase == 0) 2 else damageBase
            val dice = if (damageDice == 0) 10 else damageDice
            var damage = base * (1 + rngPlaysim.nextInt(dice.coerceAtLeast(1)))
            if (powerupTics.containsKey("berserk") && berserkFactor > 0) {
                damage *= berserkFactor
            }
            damageThing(target, damage, -2)
        }

        override fun weaponSound(soundDeh: Int) {
            // Cosmetic: recorded for the audio layer; no playsim RNG.
            lastWeaponSoundDeh = soundDeh
        }

        override fun weaponAlert() = makeNoise()

        override fun consumeAmmo(amount: Int) {
            val w = weapon ?: return
            if (w.ammoType == AmmoType.NONE) return
            val use = if (amount == 0) w.ammoPerShot else amount
            ammo[w.ammoType] = maxOf(0, (ammo[w.ammoType] ?: 0) - use)
        }

        override fun ammoBelow(amount: Int): Boolean {
            val w = weapon ?: return false
            if (w.ammoType == AmmoType.NONE) return false
            val need = if (amount == 0) w.ammoPerShot else amount
            return (ammo[w.ammoType] ?: 0) < need
        }

        override fun randomByte(): Int = rngPlaysim.nextByte()
    }

    /** Cosmetic weapon-sound DeHackEd number (WeaponSound). */
    var lastWeaponSoundDeh: Int = -1
        private set

    // Marker amounts for special mover modes (registry data conventions).
    private object Markers {
        const val PERPETUAL = -9999
        const val STOP = -9998

        /** Documented animated flat/texture sequences (subset; frame
         *  names from DoomWiki animation tables). */
        val ANIMATIONS: Map<String, List<String>> = buildMap {
            fun seq(vararg names: String) {
                val list = names.toList()
                for (name in names) put(name, list)
            }
            seq("NUKAGE1", "NUKAGE2", "NUKAGE3")
            seq("FWATER1", "FWATER2", "FWATER3", "FWATER4")
            seq("SWATER1", "SWATER2", "SWATER3", "SWATER4")
            seq("LAVA1", "LAVA2", "LAVA3", "LAVA4")
            seq("BLOOD1", "BLOOD2", "BLOOD3")
            seq("RROCK05", "RROCK06", "RROCK07", "RROCK08")
            seq("SLIME01", "SLIME02", "SLIME03", "SLIME04")
            seq("SLIME05", "SLIME06", "SLIME07", "SLIME08")
            seq("BFALL1", "BFALL2", "BFALL3", "BFALL4")
            seq("SFALL1", "SFALL2", "SFALL3", "SFALL4")
            seq("WFALL1", "WFALL2", "WFALL3", "WFALL4")
            seq("DBRAIN1", "DBRAIN2", "DBRAIN3", "DBRAIN4")
            seq("FIREBLU1", "FIREBLU2")
            seq("FIRELAV3", "FIRELAVA")
            seq("FIREMAG1", "FIREMAG2", "FIREMAG3")
            seq("FIREWALA", "FIREWALB", "FIREWALL")
            seq("GSTFONT1", "GSTFONT2", "GSTFONT3")
            seq("ROCKRED1", "ROCKRED2", "ROCKRED3")
            seq("SLADRIP1", "SLADRIP2", "SLADRIP3")
            seq("BLODGR1", "BLODGR2", "BLODGR3", "BLODGR4")
            seq("BLODRIP1", "BLODRIP2", "BLODRIP3", "BLODRIP4")
        }

        /** Scenery that shots do hit: the barrel, and the two figures of the
         *  second game that a level can wait for. */
        val SHOOTABLE_SCENERY = setOf(2035, 72, 88)

        /** Documented radii for solid decorations (subset). */
        val DECORATION_RADII = mapOf(
            2035 to 10, 48 to 16, 30 to 16, 31 to 16, 32 to 16, 33 to 16,
            35 to 16, 36 to 16, 37 to 16, 43 to 16, 44 to 16,
            45 to 16, 46 to 16, 47 to 16, 54 to 32, 55 to 16, 56 to 16,
            57 to 16, 2028 to 16, 53 to 16, 70 to 16, 73 to 16, 74 to 16, 75 to 16,
            76 to 16, 77 to 16, 78 to 16, 79 to 16, 80 to 16, 81 to 16,
            82 to 16, 83 to 16, 85 to 16, 86 to 16,
        )
    }
}
