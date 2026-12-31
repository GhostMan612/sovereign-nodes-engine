# D5 Round 2 — Desync Stack (14 Dec 2026)

Glenn authorized 14 Dec 2026 11:26 CST: "Continue D5: close desync
stack next." Clean-room documentation/black-box only (DoomWiki
behavioral prose/tables; no Doom/Boom/MBF/OPL source consulted).
Freedoom 0.13.0 workspace-only; no WAD/demo data committed.

## Honest corpus verdict: still NOT passing

8/8 Freedoom attract demos decode and run to final tic; **0/8
complete; console player dies in all 8.** Per-demo first-death tic
(survival measure; player respawns after death in-sim, so final
health/kills continue past it), baseline = pre-round-2 code:

| Demo | Map | Skill/players | Death tic before → after | Kills before → after |
|---|---|---|---|---|
| freedoom1 DEMO1 | E1M6 | 3 / 1P | 449 → 641 | 8 → 5 |
| freedoom1 DEMO2 | E2M4 | 4 / 3P | 148 → 164 | 9 → 12 |
| freedoom1 DEMO3 | E3M9 | 4 / 3P | 773 → 327 | 5 → 5 |
| freedoom1 DEMO4 | E4M6 | 4 / 3P | 423 → 378 | 7 → 7 |
| freedoom2 DEMO1 | MAP03 | 3 / 1P | 674 → 814 | 3 → 7 |
| freedoom2 DEMO2 | MAP10 | 4 / 2P | 501 → 327 | 8 → 6 |
| freedoom2 DEMO3 | MAP22 | 4 / 1P | 536 → 426 | 7 → 6 |
| freedoom2 DEMO4 | MAP23 | 4 / 2P | 744 → 555 | 2 → 2 |

Total survival tics 4248 → 3632 (worse in aggregate; two demos
improve materially, E1M6 +43% and MAP03 +21% with kills up).
Multiplayer demos run console-player only (other players absent,
all monsters target console) — inherently harder than recorded.
Single-player demos still die at 426–814 tics of 2664–7117: real
desync remains. Death-tic is a noisy metric under RNG-order
changes; the fixes below are documented-behavior corrections kept
on correctness grounds, not corpus luck.

Diagnostics added to corpus report: `deathTic`, `stuck` (input
tics with <0.1 unit displacement before death: 0–79, movement is
not wall-stuck), `awake` (monsters awake at death: 3–56, down
from 26–142 before the sound-opening fix), `dmgBy` (damage to
player by source thing type; imps 3001 and shotgun guys 9
dominate).

## Documented-exact / documented-shape fixes

1. **Player damage dice**: bullets 5×(byte%3+1) = 5/10/15 (was
   monster dice 3–15); fist/chainsaw 2×(byte%10+1) = 2–20 (was
   2–16). Rocket/plasma/BFG bands already correct.
2. **Chaingun**: 2 pellets / 2 ammo per 4-tic pair (was 1/1, half
   DPS). Shotgun refire 32 → 37. Hitscan ranges shotgun/SSG/
   chaingun 560/1120/560 → 2048.
3. **Dispersal**: pistol/chaingun first shot accurate, held fire
   (byte−byte) shl 18; shotgun always that dispersal; SSG wider
   (shl 19, labeled approx; SSG vertical spread not implemented).
   Monster hitscan: geometric lateral offset at documented
   monster dispersal scale (±22°, 4× player) vs target radius,
   2 RNG draws/pellet (was invented hit-chance curve, 1 draw).
4. **Monster cadence**: registry `chaseFrameTics` per type from
   documented units/sec (imp/demon/spectre/lost soul/arch-vile/
   revenant 2–3, cacodemon/cyberdemon/spider/arachnotron/pain
   elemental/shotgun guy 3, rest 4; ID24 roster default 4 labeled
   approx). Movement = one discrete step of `speed` units per
   chase frame, 8-way quantized (diagonal steps both axes), was
   continuous speed×0.35 every tic (~40% fast for zombieman).
   Nightmare halves frame tics.
5. **Step counter**: random 0–15 rolled on first chase step,
   decremented per step, attack decision only at zero with LOS,
   re-rolled after decision (was: probability retry every tic).
   Missile probability falls with distance (byte threshold
   approx of documented curve; spider/lost soul higher,
   cyberdemon highest, RANGEHALF/HIGHERMPROB preserved).
   Revenant missile suppressed <196 units was already present.
6. **Attack windup**: aim frames before damage/projectile
   (hitscan/missile 10 tics, melee 6; per-kind approx of
   documented attack states), pain interrupts. Was instant.
7. **RNG call order**: sector light flicker moved to cosmetic RNG
   (was playsim draw per tic per flicker sector); per-monster
   spawn-state random reduction draw at level start in map thing
   order, offsetting first chase step (documented).
8. **Sound propagation**: requires a physical opening
   (min ceiling − max floor > 0); closed door sectors block
   (was: flood through closed doors, whole map awake).
9. **Weapon slot edge**: demo weapon buttons persist 3–6 tics;
   act on press edge only (was: slot cycling re-triggered per
   tic when two weapons share a slot).
10. **Snapshot/save**: step counter/cadence/pending attack now in
    snapshot + SNSV **v6** (v1–v5 still decode; defaults apply).
    Save/load/continue bit-exactness restored (caught by suite).

## ⚠️ Hash changes (deliberate, loud)

- E1M1 completion (Freedoom, e1m1-complete.txt): `8e14ac79…`
  tic 1309 health 73 → **`42107783…` tic 1379 health 106,
  kills 5/17, levelComplete, replay match**. Pre-round-2 state
  hashes superseded everywhere cited.
- Suite golden hashes moved only where save-version assertions
  pin SNSV v6 (2 tests updated deliberately); no other golden
  edits. Suite **162/162** (manual kotlinc + JUnit console;
  Gradle test still laptop/CI leg).

## Remaining approximations (labeled, next rounds)

- RNG call order/count still not exact: invisibility draw in
  sight check, pain-chance draw timing, attack cooldown dice
  (invented ranges), light-effect thinker timing, spawn draw
  exact form (byte % frameTics is approx).
- Monster movement: no vanilla direction-try/blocked-turn model
  (axis-slide + sidestep is more effective pathing than vanilla);
  stuck-monster negative step counter not modeled; counter stalls
  at 0 during cooldown/reaction instead of going negative.
- Attack state durations per kind, not per monster; pain time
  fixed 6 tics all types; reactiontime per-type values unverified.
- No vertical autoaim slope for player hitscan (2D ray, no z
  check — generous vertically); monster melee reach radius+48
  approx; projectile aim at player center exact.
- Collision corners/sliding unchanged this round (stuck-tic
  diagnostic shows low wall-stuck; corner behavior still
  circle-vs-segment, endpoint cap >64 units).
- Sight wake stagger (tic+id)%4 and 180° facing cone approx;
  sound-block single-line full block (documented: two lines).

Next round impact order: exact RNG call-order audit against
documented thinker order, vanilla monster direction/blocked
model, per-monster attack/pain/reaction state durations from
documentation tables, autoaim slope, collision corner cases.
