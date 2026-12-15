package dev.sovereign.nodesengine.sim

/**
 * D5 constant audit as code: every playsim constant that can move a
 * demo out of sync, its current value, the documented value, source,
 * and confidence. Mirrored in docs/phase01/D5-CONSTANT-AUDIT.md;
 * a test keeps the two in step (entry count + names).
 *
 * Confidence: EXACT = documentation gives the value and code uses
 * it; DOCUMENTED-RANGE = band documented, dice/cadence ours;
 * APPROX = our approximation, divergence source until corpus
 * evidence or better documentation settles it.
 */
data class ConstantAuditEntry(
    val name: String,
    val current: String,
    val documented: String,
    val source: String,
    val confidence: String,
    val status: String,
)

object ConstantAudit {
    val entries: List<ConstantAuditEntry> = listOf(
        ConstantAuditEntry("tic rate", "35/s", "35/s", "DoomWiki Tic/demo prose", "EXACT", "ok"),
        ConstantAuditEntry("player radius/height/view/step", "16/56/41/24", "16/56/41/24", "DoomWiki player tables", "EXACT", "ok"),
        ConstantAuditEntry("forward walk/run", "25/50", "25/50 (demo article says 24 walk in one table; gameplay tables 25)", "DoomWiki demo + straferunning prose", "EXACT", "note discrepancy in demo table"),
        ConstantAuditEntry("strafe walk/run/SR50", "24/40/50", "24/40/50", "DoomWiki demo + straferunning prose", "EXACT", "side clamp fixed 40->50 in D5"),
        ConstantAuditEntry("friction", "59392 (0xE800)", "0xE800 = 90.625%/tic", "DoomWiki Friction prose", "EXACT", "was already exact; comment corrected"),
        ConstantAuditEntry("thrust per ticcmd unit", "2048 raw (1/32 u/tic)", "2048 raw", "secondary behavioral documentation (movement mechanics)", "EXACT", "FIXED in D5 (was tuned 2294)"),
        ConstantAuditEntry("thrust/friction order", "thrust, move, friction", "move, then friction", "secondary behavioral documentation", "EXACT", "FIXED in D5 (was friction before move)"),
        ConstantAuditEntry("air control", "none", "no thrust in air", "secondary behavioral documentation", "EXACT", "FIXED in D5 (was 1/8 thrust)"),
        ConstantAuditEntry("stop speed", "4096 raw (1/16 u/tic), no cmd", "1/16 u/tic both axes, no move cmd", "secondary behavioral documentation", "EXACT", "ADDED in D5"),
        ConstantAuditEntry("momentum cap per axis", "30 u/tic", "30 u/tic", "secondary behavioral documentation", "EXACT", "ok"),
        ConstantAuditEntry("terminal run/walk speed", "~16.7 / ~8.3 u/tic derived", "~16.7 / ~8.3 u/tic", "DoomWiki movement prose + derivation", "EXACT", "now derived, not tuned"),
        ConstantAuditEntry("turn conversion", "demo byte <<24; live exact 2^32/36000; 8192 fine-angle trig entries generated at interval midpoint, truncated", "angleturn byte = 1/256 turn; trig table entries at middle of each fine interval", "Unofficial LMP description; DoomWiki demo + inaccurate trigonometry table prose", "EXACT", "FIXED in D5 (was *119305 approx); round 11 midpoint trig entries (FULL 3638->3734, MAP03 568->868); round 12 tangent-table midpoint (2048 entries, corpus neutral identical, tan unused in playsim)"),
        ConstantAuditEntry("RNG table", "generated: LCG 134775813/+1 mod 2^24, seed 1, high byte", "256-byte table, LCG multiplier/increment documented", "DoomWiki RNG prose", "EXACT", "FIXED in D5 (was Numerical Recipes LCG); first entries match documented values"),
        ConstantAuditEntry("RNG index/reset", "advance-then-read, wrap 256, seed=index, demo seed 0", "advance-then-read, reset 0 at level start, separate playsim/cosmetic", "DoomWiki RNG prose", "EXACT", "FIXED in D5"),
        ConstantAuditEntry("RNG call order/count", "player, weapon, things in spawn order, pickups, movers, sector lights; invented draws removed round 3 (cooldown dice, invisibility sight)", "vanilla thinker order", "DoomWiki monster/pain/lighting prose; call-site granularity not documented", "APPROX", "round 8: blood+active draw experiment reverted (FULL 3603->3140); draws unmodeled, probability undocumented; spawn draw byte%10 approx; round 10: 10-draw%10 min-1 form reverted (3638->3319); round 11: missile spawn initial-state shortening draw for every missile + revenant parity (seven-death 3735->4152, MAP23 desync survival ended death 566); round 12 revenant smoke-puff draw per 4-tic steering action (documented consumption, 1 draw/puff approx, corpus neutral); round 13 spawn draw for every map thing reverted (4152->3344 seven-death); round 14 sector lights before things reverted (5261->3635), movers before things +60 MAP23 only rejected as oracle-only"),
        ConstantAuditEntry("gravity", "1 u/tic^2, applied before z move (player) / after (things)", "1 u/tic^2 nominal", "gameplay documentation, order not pinned", "DOCUMENTED-RANGE", "round 15 z-move-before-gravity experiment reverted on PLAYER_ONLY (sectors 166->164, stuck +237); gravity-before-z-move stands"),
        ConstantAuditEntry("use range", "64", "64 (melee/use reach)", "DoomWiki gameplay prose", "EXACT", "round 6: facing ray, front-side only, first-special absorb"),
        ConstantAuditEntry("hitscan range", "2048", "2048", "DoomWiki weapon prose", "EXACT", "ok"),
        ConstantAuditEntry("damage dice", "bullet (1..5)*3; others (1..8)*(max/8)", "bands documented (bullet 3-15 etc.)", "DoomWiki weapon/monster tables", "DOCUMENTED-RANGE", "dice shape ours; per-attack exact dice not all documented"),
        ConstantAuditEntry("monster pain chance", "byte draw vs registry pain chance; per-monster pain time; justHit retaliation", "pain chance + pain time per monster documented", "DoomWiki monster tables + pain-stun prose", "EXACT", "round 3: pain times 4/6/10/12 per type, justHit skips reaction+distance roll"),
        ConstantAuditEntry("monster missile/melee cadence", "step counter 0..15, reaction 8 (0 on damage/Nightmare), per-monster attack windup/total, must-move, continuous fire types", "step counter/reaction/must-move/continuous documented; attack frame counts documented", "DoomWiki monster behavior + data tables", "DOCUMENTED-RANGE", "round 3; per-frame tic values approx"),
        ConstantAuditEntry("monster speed", "speed units per chase frame, 8-way committed direction held moveCount 0..15 steps, random detour when blocked", "speed per frame + 8-way + random direction held a short while documented", "DoomWiki monster behavior + tables", "DOCUMENTED-RANGE", "round 8 move-count persistence (FULL 3212->3603); hold duration draw + desired 2:1 threshold approx; round 9 nearest-direction + diagonal 1/sqrt(2) experiments reverted (3127/2968); flying elevation rate = base speed documented; round 10 altitude ceiling + climb-against-obstacle kept (FULL 3603->3638, blocked-desired form; strict blocked-only form 3521), lost-soul amnesia kept neutral, missile half-distance form (cyber/spider/revenant/lost soul) kept neutral; round 11 lost-soul skull-fly charge (no friction/pain/decisions until collision, spawn-state return, +1 neutral) and revenant missile parity (homing only when shortened initial state ends even, neutral in corpus; steering rate approx); round 12 revenant spawn z+44 center+16 documented, steering only on tic%4, pain souls charge on spawn + 21-soul cap + three souls on death documented (all corpus neutral identical; spawn offset/death form approx)"),
        ConstantAuditEntry("hitscan accuracy", "player (byte-byte) shl 18 dispersal + autoaim slope +-100/160/1024; monster lateral dispersal, invisibility +45deg hitscan/+22.5 missile", "dispersal/autoaim/invisibility documented", "DoomWiki weapon/monster/invisibility prose", "DOCUMENTED-RANGE", "round 3 autoaim + invisibility aim offsets"),
        ConstantAuditEntry("door speed/wait", "2 u/tic, wait 150 (blaze faster)", "wait ~150 tics documented", "DoomWiki linedef prose", "DOCUMENTED-RANGE", "speeds approx"),
        ConstantAuditEntry("lift speed/wait", "4 u/tic, wait 105", "wait ~105 tics documented", "DoomWiki linedef prose", "DOCUMENTED-RANGE", "speeds approx"),
        ConstantAuditEntry("sector damage cadence", "percent points every 32 tics", "damage percents documented", "DoomWiki sector tables", "APPROX", "cadence ours"),
        ConstantAuditEntry("projectile speeds", "registry (rocket/plasma/BFG 20/25/25)", "20/25/25 u/tic", "DoomWiki weapon prose", "EXACT", "substep collision ours"),
        ConstantAuditEntry("splash falloff", "linear to radius", "radius/damage documented, curve not", "DoomWiki weapon prose", "APPROX", "desync source"),
        ConstantAuditEntry("thing friction", "59392 after move; charging lost soul exempt", "0xE800, projectiles/airborne/charging lost souls exempt", "DoomWiki Friction prose", "DOCUMENTED-RANGE", "round 11 skull-fly friction exemption"),
        ConstantAuditEntry("collision/slide", "square bbox vs segment + bbox thing overlap with z, wall-slide projection, blockmap cells iterated, >15 north/east momentum split into two half-steps", "thing radius = half-width; BLOCKMAP + slide + movement-split behavior prose", "Unofficial Doom Specs + DoomWiki prose", "DOCUMENTED-RANGE", "round 4 bbox, round 6 slide/blockmap/z-overlap, round 7 half-step split, round 11 wallrun double-slide from original momentum (aggregate neutral, kills shuffled); round 13 full fixed-point player-thing bbox overlap reverted (5261->4898); round 15 bbox footprint floor/ceiling (highest floor/lowest ceiling under square bbox via two-sided lines intersecting it) kept: PLAYER_ONLY sectors 166->198 stuck 3913->1004, FULL eight-death 5261->6977; corner-sampled variant rejected on PLAYER_ONLY (198->177) despite FULL +757; approach-then-slide reverted (PLAYER_ONLY sectors -7, FULL 5261->4439); round 16 entity footprint (opening form) destination/momentum/flying/charge bounds kept FULL-identical 6977, WAKE contact identical kills 45->40; chase settle on footprint floor reverted (WAKE kills 45->57 but sectors/stuck/items worse, FULL 6977->4334); round 17 monster gravity-fall forms reverted (center step-up/footprint landing FULL 6977->5510, center landing 6977->5886, footprint fall + step-up only on sector crossing 6977->5510; WAKE kills 40->47/50/48 but sectors/stuck/items worse), moved-only center settle + step-height rise cap kept ladder-identical 6977; iteration order ours"),
        ConstantAuditEntry("walk triggers", "center-segment crossing, checked per movement step", "walk-over activates on crossing; trigger check considers lines overlapping new bbox (line-skip documented)", "DoomWiki linedef type + noclip bug prose", "DOCUMENTED-RANGE", "round 7 instrumentation: 0 bbox-skip cases in corpus, model unchanged per falsification rule"),
        ConstantAuditEntry("volley stagger", "mancubus 3 bursts of 2 (straight+right, straight+left, left+right), cyberdemon 3 rockets, pain cancels", "burst count/pattern documented", "DoomWiki mancubus/cyberdemon prose", "DOCUMENTED-RANGE", "round 4; interval 10/7 tics + spread magnitude approx"),
        ConstantAuditEntry("ambush alertness", "sound sets alerted; wakes on LOS regardless of facing; sector sound target persists and wakes later idle monsters at look expiry", "full spatial alertness + persistent sector soundtarget documented", "DoomWiki monster behavior + sound propagation prose", "EXACT", "round 4; round 13 persistent sound-target sectors kept (eight-death 4718->5261, E1M6 463->1006); deferring all sound waking to look expiry reverted (4152->3887 seven-death); round 14 per-monster idle frame duration (10 common, cacodemon 15 approx) kept corpus-neutral deaths, MAP22 kills 7->8"),
        ConstantAuditEntry("monster doors/lifts", "bump manual non-key doors; walk door/lift/teleport lines", "monsters open doors/activate lifts/use teleporters documented", "DoomWiki monster behavior prose", "DOCUMENTED-RANGE", "round 4; locked-door quirk unmodeled"),
        ConstantAuditEntry("sector lights", "strobe dark=darkest neighbor flash 15/35 tics; glow base<->darkest; fire flicker 4-tic playsim", "lighting effects documented", "DoomWiki lighting effects prose", "DOCUMENTED-RANGE", "round 4; unsync initial phase + random-blink probability approx"),
        ConstantAuditEntry("SSG vertical spread", "per-pellet slope draw after horizontal", "SSG pellets spread vertically documented", "DoomWiki super shotgun prose", "DOCUMENTED-RANGE", "round 4; magnitude/draw order approx"),
    )
}
