# D5 Round 4 — Volley/Door/BBox/Ambush (14 Dec 2026)

Glenn authorized 14 Dec 2026 12:53 CST: "Continue D5 round 4 next."
Clean-room documentation/black-box only (DoomWiki behavioral
prose/data tables; no Doom/Boom/MBF/OPL source consulted; search
results that surfaced code listings were not used). Freedoom 0.13.0
workspace-only; no WAD/demo data committed. Baseline reproduced
before edits: 165/165, corpus table = round 3, E1M1 `de42ccea…`
tic 1356 HP 100.

## Honest corpus verdict: still NOT passing (0/8 complete)

| Demo | Map | Skill/players | Death tic before → after | Kills before → after |
|---|---|---|---|---|
| freedoom1 DEMO1 | E1M6 | 3 / 1P | 483 → 317 | 7 → 9 |
| freedoom1 DEMO2 | E2M4 | 4 / 3P | 169 → 190 | 9 → 5 |
| freedoom1 DEMO3 | E3M9 | 4 / 3P | 459 → 497 | 7 → 8 |
| freedoom1 DEMO4 | E4M6 | 4 / 3P | 291 → 712 | 8 → 9 |
| freedoom2 DEMO1 | MAP03 | 3 / 1P | 806 → 566 | 7 → 6 |
| freedoom2 DEMO2 | MAP10 | 4 / 2P | 290 → 318 | 3 → 3 |
| freedoom2 DEMO3 | MAP22 | 4 / 1P | 442 → 417 | 6 → 6 |
| freedoom2 DEMO4 | MAP23 | 4 / 2P | survived → survived full 4662 (HP 16 → 45) | 0 → 0 |

MAP23 survival remains desync, not sync (0 kills, stuck=130,
awake=0). Seven death tics total 2940 → 3017. Single-player demos
still die at 317–566 tics. Mixed movement, fixes kept on
documented-correctness grounds. Strict D5 still gates v1.0.
Diagnostics after: stuck 0–130, awake at death 5–64, dmgBy still
dominated by shotgun guys (9), zombiemen (3004), imps (3001).

## Documented fixes

1. **Ambush alertness**: hearing a shot puts an ambush monster in
   full spatial alertness; it wakes on line of sight regardless of
   facing (was: sound ignored entirely).
2. **Targeting**: arch-viles and pain elementals are never another
   monster's target; arch-vile retargets immediately to whoever
   hurts it (was: exempt = never retargeted to a monster).
3. **Melee range**: decision under 64 units, revenant decides
   under 196 but punches under 64; execution re-checks range
   (was radius+48, no execution check).
4. **Arch-vile**: flame hits only if line of sight holds when the
   attack finishes; no targeting beyond 896 units except
   retaliation (justHit).
5. **Staggered volleys**: mancubus three bursts of two
   (straight+right, straight+left, left+right), cyberdemon/tyrant
   three rockets over the attack state, continuing out of sight;
   pain/death cancel. Interval (10/7 tics) and spread magnitude
   labeled approximations. Chaingunner continuous fire registered
   (was missing).
6. **Monster doors/lifts**: bump-open manual non-key doors;
   walk-trigger door/lift/teleport lines in vanilla (was
   Boom-only / monstersOnly-only). Locked-door opening quirk
   labeled unmodeled.
7. **Collision bounding-box model**: square bbox vs segment and
   bbox thing overlap replace circle model; blockmap line pad by
   mover radius (large monsters were missing lines).
8. **Sector lights**: strobe dark = darkest neighbor, bright
   flash every 15 (fast 2/4/13) / 35 (slow 3/12) tics — type
   mapping corrected; glow oscillates base ↔ darkest neighbor;
   random blink drops to darkest neighbor. Unsynchronized initial
   phase and random-blink probability labeled approximations.
9. **SSG vertical spread**: per-pellet slope draw after horizontal
   (documented existence; magnitude/draw order labeled approx).
10. Snapshot/SNSV **v8**: alerted + volley state per thing
    (v1–v7 decode with defaults); hash includes them.
    ConstantAudit + source log updated.

## ⚠️ Hash changes (deliberate, loud)

- E1M1 completion: `de42ccea…` tic 1356 HP 100 →
  **`e50d3691…` tic 1376 HP 100, kills 5/17, levelComplete,
  replay match**. Pre-round-4 state hashes superseded.
- Suite **168/168** (165 + 3 new D5r4 tests: ambush alertness,
  arch-vile/pain-elemental targeting, mancubus 3×2 volley;
  2 save-version assertions updated SNSV v7 → v8 deliberately).
  Manual kotlinc + JUnit Console; Gradle test still laptop/CI leg.

## Remaining approximations (labeled, next rounds)

- RNG call order/count still not call-site exact: blood-splat and
  active-sound draws unmodeled (probability not in allowed
  documentation); spawn draw exact form (byte % 10); sound waking
  applied after things think; strobe unsync initial phase;
  crusher/sector damage cadence; icon spawn pool/anchor draws.
- Attack windup/total per-frame tic values approx; volley
  interval/spread approx; lost-soul charge cooldown 24/35
  invented; arch-vile flame splash/thrust shape approx.
- Monster movement: desired-direction 2:1 threshold approx;
  facing = movement direction; projectile aim at target center;
  flying altitude rules (cap/climb) unmodeled; lost-soul target
  amnesia unmodeled.
- Collision: bbox model landed; exact blockmap iteration order
  and slide corner behavior still ours.
- Missile probability byte curve approx; BFG tracers no slope.

Next round impact order: blood/active-sound draw evidence,
flying altitude + lost-soul amnesia, missile curve refinement,
sound-wake ordering, spawn-draw form.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
