package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.DirectorBudget
import dev.sovereign.nodesengine.core.DirectorFairness
import dev.sovereign.nodesengine.core.DirectorMath
import dev.sovereign.nodesengine.core.MapBaselineThreat
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32

/**
 * Virtual seam prototype (Operations hybrid design, 16 Dec 2026):
 * mission exit -> generated door/elevator chamber -> next mission
 * streams during the ride -> far door opens on the next start room.
 *
 * The seam is the mission boundary made physical. Checkpoint capture,
 * carryover toll, and director budgeting all happen exactly once, at
 * chamber entry, so death/restart, saves, and replay speak the same
 * boundary the player walked through. VANILLA_STRICT never constructs
 * this (host gate); Classic mode carries no director budget.
 */
enum class SeamPhase { IDLE, CHAMBER, STREAMING, READY, ENTERED, FAILED }

data class SeamCheckpoint(
    val fromMap: String,
    val toMap: String,
    val chapterBoundary: Boolean,
    val tollApplied: Boolean,
    val carryover: PlayerCarryover,
    val directorBudget: DirectorBudget,
    val exitStateHash: String,
    val seed: Long,
    /** Mode is part of the boundary: a restored checkpoint must not
     *  re-derive toll/budget under a different mode. */
    val mode: CampaignMode = CampaignMode.CONTINUOUS,
    /** Previous map's capped MAP_EXIT carry (lane07), recorded at
     *  the boundary and consumed by the next map's zone director.
     *  Zero in director-disabled modes. */
    val directorCarryIn: Int = 0,
)

/**
 * Resumable transit state: checkpoint plus ride progress. This is
 * what a production save inside the chamber must persist — the
 * checkpoint alone loses streamedTics/rideTics, so a restored ride
 * would restart streaming and diverge from the uninterrupted run.
 * Only CHAMBER/STREAMING/READY are resumable; IDLE has no checkpoint
 * and ENTERED/FAILED are terminal boundary outcomes, not saves.
 */
data class SeamTransitState(
    val checkpoint: SeamCheckpoint,
    val phase: SeamPhase,
    val streamedTics: Int,
    val rideTics: Int,
) {
    val resumable: Boolean get() = phase == SeamPhase.CHAMBER ||
        phase == SeamPhase.STREAMING || phase == SeamPhase.READY
}

class VirtualSeamTransit(
    val fromMap: String,
    val toMap: String,
    val mode: CampaignMode,
    val chapterBoundary: Boolean,
    /** Elevator ride length; next-mission streaming must finish inside it. */
    val rideTics: Int = 105,
    val seed: Long = 42,
) {
    init {
        // Fail fast at construction: a ride the checkpoint codec
        // cannot persist (negative, or over the codec cap) would
        // otherwise be silently dropped by capture(), losing the
        // boundary with no error anywhere. Empty map names are
        // likewise undecodable in the blob.
        require(rideTics in 0..SeamCheckpointCodec.MAX_RIDE_TICS) {
            "rideTics $rideTics outside 0..${SeamCheckpointCodec.MAX_RIDE_TICS}"
        }
        require(fromMap.isNotEmpty() && toMap.isNotEmpty()) {
            "seam maps must be named: '$fromMap' -> '$toMap'"
        }
    }

    var phase: SeamPhase = SeamPhase.IDLE
        private set
    var checkpoint: SeamCheckpoint? = null
        private set
    var streamedTics: Int = 0
        private set
    var failure: String? = null
        private set

    val streamProgress: Double
        get() = if (rideTics <= 0) 1.0 else (streamedTics.toDouble() / rideTics).coerceIn(0.0, 1.0)

    /**
     * Exit switch fired on [fromMap]: capture the checkpoint, apply the
     * boundary toll exactly once (chapter boundary + Continuous), and
     * price the director budget for [toMap] from post-toll power vs the
     * next mission's authored baseline. Within-chapter seams (the
     * E1M1->E1M2 prototype) carry fully: no toll, weapons/ammo intact.
     */
    fun begin(
        finished: PlayerCarryover,
        exitStateHash: String,
        nextBaseline: MapBaselineThreat,
        settings: CampaignSettings = CampaignSettings(),
        newGamePlus: Boolean = false,
        directorCarryIn: Int = 0,
    ): SeamCheckpoint {
        check(phase == SeamPhase.IDLE) { "seam already begun: $phase" }
        // Defensive copy: the checkpoint is the boundary record and
        // must not alias caller-owned mutable ammo/weapons.
        val finishedCopy = finished.copy(
            ammo = finished.ammo.toMap(), weapons = finished.weapons.toSet())
        val enteringRaw = CarryoverRules.entering(finishedCopy, mode, chapterBoundary,
            newGamePlus = newGamePlus, settings = settings)
        val entering = enteringRaw.copy(
            // NONE is not a real ammo pool and the codec does not
            // carry it; strip here so the checkpoint is exact.
            ammo = enteringRaw.ammo.filterKeys { it != AmmoType.NONE },
            weapons = enteringRaw.weapons.toSet())
        // Carry is part of the boundary record: clamped here,
        // zeroed in director-disabled modes, and folded into the
        // checkpoint budget so the priced total is auditable.
        val carryIn = if (mode.directorEnabled) {
            DirectorFairness.carryInPoints(directorCarryIn)
        } else 0
        val budget = if (mode.directorEnabled) {
            DirectorBudget(DirectorBudget.compute(
                DirectorMath.powerScore(
                    entering.health, entering.armor, entering.weapons.size,
                    entering.ammo, entering.backpack,
                ),
                nextBaseline,
            ).points + carryIn)
        } else DirectorBudget(0)
        val cp = SeamCheckpoint(
            fromMap = fromMap, toMap = toMap,
            chapterBoundary = chapterBoundary,
            tollApplied = chapterBoundary && mode == CampaignMode.CONTINUOUS,
            carryover = entering, directorBudget = budget,
            exitStateHash = exitStateHash, seed = seed, mode = mode,
            directorCarryIn = carryIn,
        )
        checkpoint = cp
        // A zero-length ride has nothing to stream: ready at once,
        // matching streamProgress == 1.0.
        phase = if (rideTics <= 0) SeamPhase.READY else SeamPhase.CHAMBER
        return cp
    }

    /** One tic inside the chamber/elevator; streaming advances with it. */
    fun tickRide(): SeamPhase {
        check(phase == SeamPhase.CHAMBER || phase == SeamPhase.STREAMING) {
            "ride tick outside chamber: $phase"
        }
        phase = SeamPhase.STREAMING
        streamedTics++
        if (streamedTics >= rideTics) phase = SeamPhase.READY
        return phase
    }

    /** Far door opens only when streaming finished; returns checkpoint
     *  for the host to load [toMap] and apply carryover exactly once. */
    fun enterNext(): SeamCheckpoint {
        check(phase == SeamPhase.READY) { "next mission not streamed: $phase" }
        phase = SeamPhase.ENTERED
        return checkpoint!!
    }

    /** Persistable state, or null when there is nothing to resume
     *  (not begun, already entered, or failed). */
    fun snapshotState(): SeamTransitState? {
        val cp = checkpoint ?: return null
        val state = SeamTransitState(cp, phase, streamedTics, rideTics)
        return state.takeIf { it.resumable }
    }

    fun fail(reason: String) {
        check(phase == SeamPhase.CHAMBER || phase == SeamPhase.STREAMING ||
            phase == SeamPhase.READY) { "seam cannot fail from $phase" }
        phase = SeamPhase.FAILED
        failure = reason
    }

    companion object {
        /** Resume a persisted checkpoint mid-ride (save/death in the
         *  chamber) without re-applying the toll or re-pricing the
         *  director budget: both already happened at begin(). */
        fun restored(
            checkpoint: SeamCheckpoint,
            rideTics: Int = 105,
            streamedTics: Int = 0,
        ): VirtualSeamTransit {
            val seam = VirtualSeamTransit(
                checkpoint.fromMap, checkpoint.toMap, checkpoint.mode,
                checkpoint.chapterBoundary, rideTics, checkpoint.seed)
            seam.checkpoint = checkpoint
            seam.streamedTics = streamedTics.coerceIn(0, maxOf(rideTics, 0))
            seam.phase = when {
                rideTics <= 0 || seam.streamedTics >= rideTics -> SeamPhase.READY
                seam.streamedTics > 0 -> SeamPhase.STREAMING
                else -> SeamPhase.CHAMBER
            }
            return seam
        }

        /** Resume exact persisted ride progress (production load). */
        fun restored(state: SeamTransitState): VirtualSeamTransit =
            restored(state.checkpoint, state.rideTics, state.streamedTics)
    }
}

/**
 * Deterministic checkpoint blob for SaveGame.extensionBlobs
 * (namespace "seam"): sorted weapons, fixed ammo order, CRC32
 * trailer, toll-consistency checked on decode. Corruption decodes
 * to null, never a half-checkpoint. This is what lets a save taken
 * inside the chamber resume the same boundary after load.
 */
object SeamCheckpointCodec {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'N'.code.toByte(),
        'S'.code.toByte(), 'M'.code.toByte())
    private const val VERSION = 1
    /** v2 appends phase/streamedTics/rideTics after the v1 body. */
    private const val STATE_VERSION = 2
    /** v3/v4 (lane07) append directorCarryIn after the v1/v2 body.
     *  Encoders always write v3/v4; v1/v2 blobs decode carry = 0
     *  (exact: pre-lane checkpoints never recorded carry). */
    private const val CARRY_VERSION = 3
    private const val CARRY_STATE_VERSION = 4
    const val DEFAULT_RIDE_TICS = 105
    const val MAX_RIDE_TICS = 35 * 60 * 10

    fun encode(cp: SeamCheckpoint): ByteArray = encodeBody(cp, null)

    /** Canonical v2 blob for a resumable transit; null if the state
     *  is terminal/inconsistent (never write an unresumable seam). */
    fun encodeState(state: SeamTransitState): ByteArray? =
        if (validState(state)) encodeBody(state.checkpoint, state) else null

    private fun validState(state: SeamTransitState): Boolean {
        if (!state.resumable) return false
        if (state.rideTics < 0 || state.rideTics > MAX_RIDE_TICS) return false
        if (state.streamedTics < 0 || state.streamedTics > state.rideTics) return false
        return when (state.phase) {
            SeamPhase.CHAMBER -> state.streamedTics == 0 && state.rideTics > 0
            SeamPhase.STREAMING ->
                state.streamedTics in 1 until state.rideTics
            SeamPhase.READY ->
                state.rideTics <= 0 || state.streamedTics >= state.rideTics
            else -> false
        }
    }

    private fun encodeBody(cp: SeamCheckpoint, state: SeamTransitState?): ByteArray {
        val out = ByteArrayOutputStream()
        fun i32(v: Int) { for (s in 0..24 step 8) out.write((v shr s) and 0xFF) }
        fun i64(v: Long) { for (s in 0..56 step 8) out.write(((v shr s) and 0xFF).toInt()) }
        fun str(v: String) { val b = v.toByteArray(Charsets.UTF_8); i32(b.size); out.write(b) }
        out.write(MAGIC)
        out.write(if (state == null) CARRY_VERSION else CARRY_STATE_VERSION)
        str(cp.fromMap); str(cp.toMap); str(cp.mode.name)
        out.write(if (cp.chapterBoundary) 1 else 0)
        out.write(if (cp.tollApplied) 1 else 0)
        val c = cp.carryover
        i32(c.health); i32(c.armor); i32(c.armorType)
        out.write(if (c.backpack) 1 else 0)
        for (type in AmmoType.entries) i32(c.ammo[type] ?: 0)
        val weapons = c.weapons.sorted(); i32(weapons.size); weapons.forEach { str(it) }
        str(c.currentWeapon)
        i32(cp.directorBudget.points); str(cp.exitStateHash); i64(cp.seed)
        if (state != null) {
            str(state.phase.name); i32(state.streamedTics); i32(state.rideTics)
        }
        i32(DirectorFairness.carryInPoints(cp.directorCarryIn))
        val body = out.toByteArray()
        val crc = CRC32().apply { update(body) }.value.toInt()
        val full = ByteArrayOutputStream(); full.write(body)
        for (s in 0..24 step 8) full.write((crc shr s) and 0xFF)
        return full.toByteArray()
    }

    fun decode(bytes: ByteArray): SeamCheckpoint? = decodeState(bytes)?.checkpoint

    /**
     * Decode v1 (checkpoint only: CHAMBER, 0 streamed, default ride)
     * or v2 (exact ride progress). Any inconsistency — CRC, toll,
     * phase/streamed/ride shape, duplicate weapons, negative
     * ammo/budget, non-canonical booleans, trailing bytes — is null.
     */
    fun decodeState(bytes: ByteArray): SeamTransitState? {
        if (bytes.size < MAGIC.size + 1 + 4) return null
        if (!bytes.copyOfRange(0, 4).contentEquals(MAGIC)) return null
        val body = bytes.copyOfRange(0, bytes.size - 4)
        fun leInt(o: Int) = (0..3).fold(0) { acc, i ->
            acc or ((bytes[o + i].toInt() and 0xFF) shl (8 * i)) }
        if (leInt(bytes.size - 4) != CRC32().apply { update(body) }.value.toInt()) return null
        var pos = 4
        fun u8(): Int? = if (pos < body.size) body[pos++].toInt() and 0xFF else null
        fun i32(): Int? {
            if (pos + 4 > body.size) return null
            val v = (0..3).fold(0) { acc, i ->
                acc or ((body[pos + i].toInt() and 0xFF) shl (8 * i)) }
            pos += 4; return v
        }
        fun i64(): Long? {
            if (pos + 8 > body.size) return null
            val v = (0..7).fold(0L) { acc, i ->
                acc or ((body[pos + i].toLong() and 0xFF) shl (8 * i)) }
            pos += 8; return v
        }
        fun str(): String? {
            val size = i32() ?: return null
            if (size < 0 || size > 1_000_000 || pos + size > body.size) return null
            // Strict UTF-8: malformed bytes are corruption, not
            // U+FFFD replacements that re-encode differently.
            val v = try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(
                        body.copyOfRange(pos, pos + size))).toString()
            } catch (e: java.nio.charset.CharacterCodingException) {
                return null
            }
            pos += size; return v
        }
        val version = u8() ?: return null
        if (version !in VERSION..CARRY_STATE_VERSION) return null
        val fromMap = str() ?: return null
        val toMap = str() ?: return null
        val modeName = str() ?: return null
        val mode = CampaignMode.entries.firstOrNull { it.name == modeName } ?: return null
        fun bool(): Boolean? = when (u8()) { 0 -> false; 1 -> true; else -> null }
        val chapterBoundary = bool() ?: return null
        val tollApplied = bool() ?: return null
        if (tollApplied != (chapterBoundary && mode == CampaignMode.CONTINUOUS)) return null
        val health = i32() ?: return null
        val armor = i32() ?: return null
        val armorType = i32() ?: return null
        val backpack = bool() ?: return null
        val ammo = LinkedHashMap<AmmoType, Int>()
        for (type in AmmoType.entries) {
            val v = i32() ?: return null
            if (v < 0) return null
            // NONE is not carried; nonzero would silently vanish.
            if (type == AmmoType.NONE && v != 0) return null
            if (type != AmmoType.NONE) ammo[type] = v
        }
        val weaponCount = i32() ?: return null
        if (weaponCount < 0 || weaponCount > 10_000) return null
        val weapons = LinkedHashSet<String>()
        var prevWeapon: String? = null
        repeat(weaponCount) {
            val w = str() ?: return null
            // Canonical form only: encoder sorts weapons, so an
            // unsorted blob would not re-encode byte-identically.
            if (w.isEmpty() || (prevWeapon != null && w <= prevWeapon!!) ||
                !weapons.add(w)) return null
            prevWeapon = w
        }
        val currentWeapon = str() ?: return null
        val budget = i32() ?: return null
        if (budget < 0 || fromMap.isEmpty() || toMap.isEmpty() ||
            currentWeapon.isEmpty() || health < 0 || armor < 0 ||
            armorType !in 0..2 ||
            (weapons.isNotEmpty() && currentWeapon !in weapons)) return null
        val exitStateHash = str() ?: return null
        val seed = i64() ?: return null
        val stateFields = if (version == VERSION ||
            version == CARRY_VERSION) null else {
            val phaseName = str() ?: return null
            val phase = SeamPhase.entries.firstOrNull { it.name == phaseName }
                ?: return null
            Triple(phase, i32() ?: return null, i32() ?: return null)
        }
        // Carry-in (v3/v4): capped, director-mode only, and never
        // above the budget it was folded into. Crafted = null.
        val carryIn = if (version >= CARRY_VERSION) {
            i32() ?: return null
        } else 0
        if (carryIn !in 0..DirectorFairness.CARRY_CAP ||
            carryIn > budget ||
            (carryIn > 0 && !mode.directorEnabled)) return null
        val cp = SeamCheckpoint(fromMap, toMap, chapterBoundary, tollApplied,
            PlayerCarryover(health, armor, armorType, backpack, ammo, weapons, currentWeapon),
            DirectorBudget(budget), exitStateHash, seed, mode,
            directorCarryIn = carryIn)
        val state = if (stateFields == null) {
            SeamTransitState(cp, SeamPhase.CHAMBER, 0, DEFAULT_RIDE_TICS)
        } else {
            SeamTransitState(cp, stateFields.first, stateFields.second,
                stateFields.third)
        }
        if (pos != body.size || !validState(state)) return null
        return state
    }
}
