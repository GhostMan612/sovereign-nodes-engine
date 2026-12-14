# D5 Round 3 — RNG Thinker Order (14 Dec 2026)

Glenn authorized 14 Dec 2026 12:09 CST: "Continue D5 round 3: RNG
thinker order." Clean-room documentation/black-box only (DoomWiki
behavioral prose/data tables; no Doom/Boom/MBF/OPL source consulted;
search results that surfaced code listings were not used). Freedoom
0.13.0 workspace-only; no WAD/demo data committed. Baseline
reproduced before edits: 162/162, corpus deaths total 3632, E1M1
`42107783…` tic 1379 HP 106.

## Honest corpus verdict: still NOT passing (0/8 complete)

| Demo | Map | Skill/players | Death tic before → after | Kills before → after |
|---|---|---|---|---|
| freedoom1 DEMO1 | E1M6 | 3 / 1P | 641 → 483 | 5 → 7 |
| freedoom1 DEMO2 | E2M4 | 4 / 3P | 164 → 169 | 12 → 9 |
| freedoom1 DEMO3 | E3M9 | 4 / 3P | 327 → 459 | 5 → 7 |
| freedoom1 DEMO4 | E4M6 | 4 / 3P | 378 → 291 | 7 → 8 |
| freedoom2 DEMO1 | MAP03 | 3 / 1P | 814 → 806 | 7 → 7 |
| freedoom2 DEMO2 | MAP10 | 4 / 2P | 327 → 290 | 6 → 3 |
| freedoom2 DEMO3 | MAP22 | 4 / 1P | 426 → 442 | 6 → 6 |
| freedoom2 DEMO4 | MAP23 | 4 / 2P | 555 → **survived full demo** (4662 tics, HP 16) | 2 → 0 |

MAP23 survival is desync, not sync: 0 kills, stuck=146, awake=0 —
the console player ends somewhere safe having woken nothing.
Single-player demos still die at 442–806 tics. Death-tic remains a
noisy metric; fixes kept on documented-correctness grounds. Strict
D5 still gates v1.0.

Diagnostics after: stuck 0–146 (MAP23 outlier), awake at death
5–60, dmgBy still dominated by shotgun guys (9), zombiemen (3004),
imps (3001), cacodemons (3005).

## Thinker-order audit (documented shape)

Per-tic order now explicitly: player turn/thrust/move/friction →
use → weapon (spread draws, damage dice, pain draws inside damage)
→ things in spawn/list order (projectiles interleaved by spawn;
new spawns think next tic) → sound waking → pickups →
powerups/floor → movers → sector lights (playsim flicker draws) →
animation → vertical. Spawn draws: one per monster in map thing
order, offsetting look-state expiry.

## Documented fixes

1. **Invented RNG draws removed**: attack-cooldown dice
   (18+rand12 / 30+rand20 / 26+rand18) and the invisibility
   sight-check draw are gone.
2. **Attack states as data**: per-monster melee/missile windup +
   total tics in the registry (frame counts documented, per-frame
   tics labeled approx). Recovery = total − windup, no dice.
   **Must-move**: after attacking, a monster must take a chase step
   before attacking again (Nightmare exempt). **Continuous fire**:
   chaingunner/spiderdemon/arachnotron re-queue while target in
   sight. Spiderdemon pellets 1 → 3 (documented). Melee checked
   every chase step, missile only at step-counter zero.
3. **Reaction**: 8 tics for every vanilla monster (cyber/spider/
   chaingunner/arch-vile 6 and mancubus 10 were invented); zero on
   damage wake and Nightmare (documented).
4. **Pain**: per-monster pain time from data tables (4/6/10/12);
   **justHit** retaliation — next missile check auto-passes with no
   draw, skipping reaction + distance randomization.
5. **Targeting threshold**: 100 steps, decrements per successful
   chase step (was per tic, MBF21-only); applies in vanilla,
   player always retargets, arch-vile exempt.
6. **Direction/blocked model**: persistent 8-way direction, kept
   while it makes progress; blocked → desired direction, then
   random re-pick (one draw). Axis-slide/sidestep pathfinding
   removed for cadence monsters. Blocked at step-counter zero →
   counter goes negative (paralysis shape) until a step succeeds.
7. **Look cadence**: sight checked on look-state expiry (~10 tics,
   spawn-reduced by the level-start draw); invented (tic+id)%4
   stagger removed.
8. **Sound**: stopped only after crossing **two** sound-blocking
   lines (was one); closed-door opening rule kept.
9. **Partial invisibility**: no sight effect; monster hitscan aim
   +random ±45°, missile ±22.5° (not homing/arch-vile), documented.
10. **Autoaim**: vertical slope ±100/160 over 1024-unit trace,
    computed once per shot; hitscan z-span + wall-opening height
    checks; projectile traces ahead/±5.625° and aims at center.
11. **Sector lights**: fire flicker/random blink every 4 tics,
    random 16-steps toward darkest neighbor + 16, **playsim** RNG
    in sector order. Round 2's move to cosmetic RNG reverted:
    flickering lights are a documented randomized phenomenon in
    the playsim sequence.
12. **Projectile damage rolled at impact**, not spawn (dice timing).
13. Snapshot/SNSV **v7**: justHit/justAttacked/moveDir/lookTics
    per thing (v1–v6 decode with defaults); hash includes them.
14. ConstantAudit entries updated to round-3 state.

## ⚠️ Hash changes (deliberate, loud)

- E1M1 completion: `42107783…` tic 1379 HP 106 →
  **`de42ccea…` tic 1356 HP 100, kills 5/17, levelComplete,
  replay match**. Pre-round-3 state hashes superseded.
- Suite **165/165** (162 + 3 new D5r3 tests: damage-wake reaction
  + pain/justHit, threshold retarget block, 8-way direction;
  2 save-version assertions updated SNSV v6 → v7 deliberately).
  Manual kotlinc + JUnit Console; Gradle test still laptop/CI leg.

## Remaining approximations (labeled, next rounds)

- RNG call order/count still not call-site exact: blood-splat and
  active-sound draws unmodeled (probability not in allowed
  documentation); spawn draw exact form (byte % 10); sound waking
  applied after things think; strobe initial phase; crusher/sector
  damage cadence; icon spawn pool/anchor draws.
- Attack windup/total per-frame tic values approx; mancubus/cyber
  volleys spawn at once instead of staggered frames; lost-soul
  charge cooldown 24/35 invented; arch-vile flame instant at
  windup end (no line-of-sight recheck shape beyond target pos).
- Monster movement: desired-direction 2:1 threshold approx; no
  monster door/lift activation attempts; facing = movement
  direction; melee reach radius+48 approx; projectile aim at
  target center.
- Collision: circle-vs-segment vs vanilla bounding-box/blockmap
  behavior; corner cases will diverge. Player slide unchanged.
- Missile probability byte curve approx; SSG vertical spread not
  implemented; BFG tracers no slope.

Next round impact order: blood/active-sound draw evidence,
monster door activation, volley stagger + arch-vile LOS shape,
collision bounding-box model, missile curve refinement.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
