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
        ConstantAuditEntry("turn conversion", "demo byte <<24; live exact 2^32/36000", "angleturn byte = 1/256 turn", "Unofficial LMP description; DoomWiki demo prose", "EXACT", "FIXED in D5 (was *119305 approx)"),
        ConstantAuditEntry("RNG table", "generated: LCG 134775813/+1 mod 2^24, seed 1, high byte", "256-byte table, LCG multiplier/increment documented", "DoomWiki RNG prose", "EXACT", "FIXED in D5 (was Numerical Recipes LCG); first entries match documented values"),
        ConstantAuditEntry("RNG index/reset", "advance-then-read, wrap 256, seed=index, demo seed 0", "advance-then-read, reset 0 at level start, separate playsim/cosmetic", "DoomWiki RNG prose", "EXACT", "FIXED in D5"),
        ConstantAuditEntry("RNG call order/count", "our AI/combat structure", "vanilla thinker order", "not documented at call-site granularity", "APPROX", "main remaining desync source; corpus divergence reports localize it"),
        ConstantAuditEntry("gravity", "1 u/tic^2, applied before z move (player) / after (things)", "1 u/tic^2 nominal", "gameplay documentation, order not pinned", "DOCUMENTED-RANGE", "order inconsistency flagged, not changed without evidence"),
        ConstantAuditEntry("use range", "64", "64 (melee/use reach)", "DoomWiki gameplay prose", "EXACT", "ok; line-pick algorithm ours"),
        ConstantAuditEntry("hitscan range", "2048", "2048", "DoomWiki weapon prose", "EXACT", "ok"),
        ConstantAuditEntry("damage dice", "bullet (1..5)*3; others (1..8)*(max/8)", "bands documented (bullet 3-15 etc.)", "DoomWiki weapon/monster tables", "DOCUMENTED-RANGE", "dice shape ours; per-attack exact dice not all documented"),
        ConstantAuditEntry("monster pain chance", "registry percent vs byte draw", "pain chance per monster documented", "DoomWiki monster tables", "DOCUMENTED-RANGE", "threshold scaling ours"),
        ConstantAuditEntry("monster missile/melee cadence", "cooldowns 18-50 tics + RNG", "reaction/attack timing behavior prose only", "DoomWiki monster prose", "APPROX", "desync source"),
        ConstantAuditEntry("monster speed", "registry speed scaled to u/tic in chase", "speed values in monster tables (units/tic at state cadence)", "DoomWiki monster tables", "APPROX", "state-cadence chase not modeled; continuous chase ours"),
        ConstantAuditEntry("hitscan accuracy", "hitChance 115-dist/5 clamp 20..125", "spread angles documented per weapon/monster", "DoomWiki weapon prose", "APPROX", "desync source"),
        ConstantAuditEntry("door speed/wait", "2 u/tic, wait 150 (blaze faster)", "wait ~150 tics documented", "DoomWiki linedef prose", "DOCUMENTED-RANGE", "speeds approx"),
        ConstantAuditEntry("lift speed/wait", "4 u/tic, wait 105", "wait ~105 tics documented", "DoomWiki linedef prose", "DOCUMENTED-RANGE", "speeds approx"),
        ConstantAuditEntry("sector damage cadence", "percent points every 32 tics", "damage percents documented", "DoomWiki sector tables", "APPROX", "cadence ours"),
        ConstantAuditEntry("projectile speeds", "registry (rocket/plasma/BFG 20/25/25)", "20/25/25 u/tic", "DoomWiki weapon prose", "EXACT", "substep collision ours"),
        ConstantAuditEntry("splash falloff", "linear to radius", "radius/damage documented, curve not", "DoomWiki weapon prose", "APPROX", "desync source"),
        ConstantAuditEntry("thing friction", "59392 after move", "0xE800, projectiles/airborne exempt", "DoomWiki Friction prose", "DOCUMENTED-RANGE", "exemptions partial (lost-soul charge)"),
        ConstantAuditEntry("collision/slide", "circle vs segment, axis slide", "BLOCKMAP + slide behavior prose", "Unofficial Doom Specs + DoomWiki prose", "APPROX", "corner cases will diverge; corpus localizes"),
    )
}
