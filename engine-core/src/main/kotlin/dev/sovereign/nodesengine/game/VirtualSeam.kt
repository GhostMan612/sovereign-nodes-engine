package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.DirectorBudget
import dev.sovereign.nodesengine.core.DirectorMath
import dev.sovereign.nodesengine.core.MapBaselineThreat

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
)

class VirtualSeamTransit(
    val fromMap: String,
    val toMap: String,
    val mode: CampaignMode,
    val chapterBoundary: Boolean,
    /** Elevator ride length; next-mission streaming must finish inside it. */
    val rideTics: Int = 105,
    val seed: Long = 42,
) {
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
    ): SeamCheckpoint {
        check(phase == SeamPhase.IDLE) { "seam already begun: $phase" }
        val entering = CarryoverRules.entering(finished, mode, chapterBoundary)
        val budget = if (mode.directorEnabled) {
            DirectorBudget.compute(
                DirectorMath.powerScore(
                    entering.health, entering.armor, entering.weapons.size,
                    entering.ammo, entering.backpack,
                ),
                nextBaseline,
            )
        } else DirectorBudget(0)
        val cp = SeamCheckpoint(
            fromMap = fromMap, toMap = toMap,
            chapterBoundary = chapterBoundary,
            tollApplied = chapterBoundary && mode == CampaignMode.CONTINUOUS,
            carryover = entering, directorBudget = budget,
            exitStateHash = exitStateHash, seed = seed,
        )
        checkpoint = cp
        phase = SeamPhase.CHAMBER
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

    fun fail(reason: String) {
        phase = SeamPhase.FAILED
        failure = reason
    }
}
