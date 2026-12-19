// Lane3 prototype integrated 18 Dec 2026 swarm-all — state machine only, not wired into Simulator/host, no payload.
// Target: sovereign-nodes-engine PR #11 (18e2f4e, suite 209) as VirtualSeamTransit sibling.
// Verify thing registry before allocating: 3110/3111/3112 proposed, 3109 = record pickup.
// No ID24-reserved linedef special (2048-4095 stays reserved); transit = engine connective state.
package dev.sovereign.nodesengine.core

enum class PadProfile { VANILLA_STRICT, SOVEREIGN_EXTENDED }
enum class PadMode { CLASSIC, CONTINUOUS, POWER_FANTASY }
enum class PadPermission { UNKNOWN, PERSONAL_ONLY, DISTRIBUTE_UNMODIFIED_WITH_TXT, REUSE_WITH_CREDIT, CC_BY_NC_ND }
enum class BuildKind { PERSONAL, DISTRIBUTABLE }
enum class PadState { INERT, UNDISCOVERED, WHISPER, SIGIL, TRANSIT_IN, ARENA, RELIEF,
                      EXIT_FLARED, TRANSIT_OUT, COMPLETED, RETREATED, DEAD_CORPSE }
enum class PadEvent { SECRET_ENTERED, PAD_SEEN, STEP_ENTRY, ARRIVED_ARENA, WAVE_CLEARED,
                      RELIEF_DONE, STEP_EXIT, STEP_RETREAT, ARRIVED_HOST, PLAYER_DIED, REENTER_PAD }

data class Plaque(val mapName: String, val author: String, val year: Int, val sourceWad: String,
                  val honourLine: String, val txtSha256: String?) // verbatim txt in pack, readable in-game
data class PadDef(val padId: String, val hostMap: String, val arenaMap: String, val plaque: Plaque,
                  val permission: PadPermission, val eraPool: List<String>,
                  val aliveCap: Int = 12, val hitscanCap: Int = 4,
                  val namedEliteAllowed: Boolean = false) // era-band: never

object PadThings { const val ENTRY = 3110; const val EXIT = 3111; const val PLAQUE = 3112
                  const val FOOTPRINT = 64; const val FRAMES = 4 // PLAYPAL green->blue, no custom palette
                  const val COOP_HOLD_TICS = 350; const val COOP_BUDGET_X = 1.6 }

fun permissionGate(pad: PadDef, build: BuildKind, extractsMap: Boolean = true): Pair<Boolean, String> {
    if (pad.plaque.txtSha256 == null) return false to "verbatim author txt missing/unhashed"
    if (build == BuildKind.PERSONAL) return true to "personal build; plaque+txt preserved, never shared"
    return when (pad.permission) {
        PadPermission.UNKNOWN, PadPermission.PERSONAL_ONLY ->
            false to "no reuse permission — personal only"
        PadPermission.DISTRIBUTE_UNMODIFIED_WITH_TXT ->
            if (extractsMap) false to "unmodified-distribution does not cover map extraction"
            else true to "distribute whole, unmodified, with txt"
        PadPermission.CC_BY_NC_ND ->
            if (extractsMap) false to "CC BY-NC-ND bars modified/extracted distribution"
            else true to "whole/unmodified, non-commercial, with credit"
        PadPermission.REUSE_WITH_CREDIT -> true to "reuse-with-credit; plaque+txt ship"
    }
}

// Director seam (EXISTING engine API unknown from this lane — adapt, do not duplicate):
// planWaves(pad, arrivalPower, seed=run+map, coop, anchors=DM spawns+item alcoves, inSight)
//   -> waves respecting alive/hitscan caps, era pool, no in-sight spawn, drops=nothing,
//      relief before final pulse, pistol arrival = honour-guard minimum (2 waves).
// Exit seam: authored exit if present (switch inerted by overlay, lump unedited), else
//   BFS-farthest reachable point; ties centrality-low, LOS-false, |floorDelta|-low;
//   validator: reachable, corpse-reachable, no key/switch dep; damaging -> overlay-safe sector.

class ArenaTrial(val pad: PadDef, profile: PadProfile, mode: PadMode) {
    var state: PadState = if (profile == PadProfile.VANILLA_STRICT || mode == PadMode.CLASSIC)
        PadState.INERT else PadState.UNDISCOVERED // Classic: pad absent, playsim hash unchanged
        private set
    var discovered = false; private set   // automap green-blue diamond only after secret entered
    var scar = false; private set         // permanent brighter core after completion
    var trophy = false; private set       // once per author
    var rewardPaid = false; private set   // sustain + heavy-ammo top-up, post-toll; never key/weapon debut
    var corpseInArena = false; private set
    var segmentTimerDormant = false; private set
    val secretDenominatorDelta = 0        // community tick separate; never inflates authored counts
    val exitPadLit get() = state == PadState.EXIT_FLARED // dormant-dim until final wave breaks
    private var pendingComplete = false
    private var waveIdx = 0; private var waveCount = 0

    fun fire(ev: PadEvent, planWaves: () -> Int = { 0 }): PadState {
        if (state == PadState.INERT) return state
        state = when (state to ev) {
            PadState.UNDISCOVERED to PadEvent.SECRET_ENTERED -> { discovered = true; PadState.WHISPER }
            PadState.WHISPER to PadEvent.PAD_SEEN -> PadState.SIGIL
            PadState.SIGIL to PadEvent.STEP_ENTRY,
            PadState.COMPLETED to PadEvent.STEP_ENTRY,
            PadState.RETREATED to PadEvent.STEP_ENTRY -> { waveCount = planWaves(); waveIdx = 0
                                                           pendingComplete = false; PadState.TRANSIT_IN }
            PadState.DEAD_CORPSE to PadEvent.REENTER_PAD -> { waveCount = planWaves(); waveIdx = 0
                                                              segmentTimerDormant = false; PadState.TRANSIT_IN }
            PadState.TRANSIT_IN to PadEvent.ARRIVED_ARENA -> PadState.ARENA
            PadState.ARENA to PadEvent.WAVE_CLEARED ->
                if (waveIdx >= waveCount - 1) PadState.EXIT_FLARED
                else if (waveIdx == waveCount - 2) PadState.RELIEF
                else { waveIdx++; PadState.ARENA }
            PadState.RELIEF to PadEvent.RELIEF_DONE -> { waveIdx++; PadState.ARENA }
            PadState.ARENA to PadEvent.STEP_RETREAT -> { pendingComplete = false; PadState.TRANSIT_OUT }
            PadState.EXIT_FLARED to PadEvent.STEP_EXIT -> { pendingComplete = true; PadState.TRANSIT_OUT }
            PadState.TRANSIT_OUT to PadEvent.ARRIVED_HOST ->
                if (pendingComplete) { if (!rewardPaid) { rewardPaid = true; scar = true; trophy = true }
                                       PadState.COMPLETED } else PadState.RETREATED
            PadState.ARENA to PadEvent.PLAYER_DIED,
            PadState.RELIEF to PadEvent.PLAYER_DIED,
            PadState.EXIT_FLARED to PadEvent.PLAYER_DIED ->
                { corpseInArena = true; segmentTimerDormant = true; PadState.DEAD_CORPSE } // keys never drop
            else -> error("Illegal pad transition: $state + $ev")
        }
        return state
    }
}
