# D5 Round 5 — Isolation Ladder (14 Dec 2026)

Glenn authorized 14 Dec 2026 13:18 CST: "Continue D5 round 5 with
the isolation-ladder plan." Method change per plan: bisect desync
by subsystem before touching undocumented blood/active-sound draws.
Clean-room documentation/black-box only; no Doom/Boom/MBF/OPL
source consulted. Freedoom 0.13.0 workspace-only; no WAD/demo data
committed. Baseline reproduced before edits: corpus = round 4
table exactly (death tics 317/190/497/712/566/318/417, MAP23
survived HP 45 kills 0), E1M1 `e50d3691…`.

## What landed (harness-only; gameplay unchanged)

- `DemoIsolation` rungs behind corpus flags: FULL (normal),
  PLAYER_ONLY (monsters + weapons inert), WEAPON (monsters inert
  but damageable), WAKE (monsters wake/chase, attacks disabled).
  Simulator gates default to FULL; no host uses other rungs.
- New corpus metrics: first-damage tic, kills every 350 tics,
  awake peak + tic, first-awake tic, first-contact tic (awake
  monster within 64u), sectors visited, final position, shots
  fired, final ammo.
- CLI: `tools-wad demo <wad> --ladder [DEMO1 ...]`.
- **FULL rung hashes identical to baseline for all 8 demos** and
  E1M1 hash unchanged `e50d3691…` tic 1376 HP 100, replay match.
  Suite **170/170** (168 + 2 ladder tests). Manual kotlinc +
  JUnit Console; Gradle test still laptop/CI leg.

## Honest corpus verdict: still NOT passing (0/8 complete)

FULL before → after is identical by construction (hash-verified).
Death tics unchanged: E1M6 317, E2M4 190, E3M9 497, E4M6 712,
MAP03 566, MAP10 318, MAP22 417, MAP23 survived full 4662
(HP 45, kills 0 — desync, not sync). Strict D5 still gates v1.0.

## Ladder table (stuck / sectors / kills / shots / awake peak)

| Demo | FULL | PLAYER_ONLY | WEAPON | WAKE |
|---|---|---|---|---|
| E1M6 3/1P | 9 / 7 / 9 / 148 / 39@490 | 273 / 7 / 0 / 0 / 0 | 218 / 12 / 5 / 179 / 0 | 512 / 7 / 10 / 180 / 43@837 |
| E2M4 4/3P | 19 / 27 / 5 / 147 / 14@6197 | 225 / 32 / 0 / 0 / 0 | 225 / 32 / 1 / 154 / 0 | 628 / 32 / 7 / 147 / 15@6211 |
| E3M9 4/3P | 0 / 33 / 8 / 144 / 64@268 | 514 / 37 / 0 / 0 / 0 | 552 / 34 / 4 / 163 / 0 | 942 / 32 / 12 / 163 / 63@982 |
| E4M6 4/3P | 6 / 11 / 9 / 58 / 11@95 | 167 / 20 / 0 / 0 / 0 | 166 / 20 / 1 / 75 / 0 | 346 / 15 / 7 / 73 / 14@2004 |
| MAP03 3/1P | 5 / 14 / 6 / 39 / 8@362 | 70 / 26 / 0 / 0 / 0 | 44 / 32 / 5 / 51 / 0 | 168 / 24 / 7 / 52 / 8@362 |
| MAP10 4/2P | 0 / 29 / 3 / 192 / 42@1689 | 343 / 43 / 0 / 0 / 0 | 322 / 45 / 0 / 199 / 0 | 486 / 23 / 4 / 189 / 40@3329 |
| MAP22 4/1P | 0 / 7 / 6 / 46 / 44@309 | 65 / 13 / 0 / 0 / 0 | 47 / 13 / 1 / 48 / 0 | 90 / 14 / 2 / 49 / 45@601 |
| MAP23 4/2P | 130 / 14 / 0 / 80 / 5@343 | 188 / 13 / 0 / 0 / 0 | 130 / 14 / 0 / 80 / 0 | 130 / 14 / 0 / 80 / 5@343 |

First-awake / first-contact / first-damage (FULL): E1M6
34/145/157, E2M4 11/102/46, E3M9 37/66/135, E4M6 35/107/144,
MAP03 323/366/354, MAP10 49/232/136, MAP22 213/306/327,
MAP23 232/never/192. WAKE first-awake matches FULL on all 8;
first-contact within 2 tics except MAP22 (306 FULL vs 395 WAKE).

## What the ladder says (labeled inference, not proof)

1. **Rung 1 does not pass.** No demo completes player-only;
   stuck 65–514 tics on every demo, sectors visited only 7–43.
   Caveats: inert solid monsters block paths the recorded player
   cleared by killing/moving them; player-only cannot shoot
   switches (MAP23 player-only path diverges from FULL/WEAPON/
   WAKE, which are path-identical, and finds a secret FULL
   misses); multiplayer demos run console-player only; attract
   demos may not complete their level even in sync. Strongest
   single-player signal: E1M6 — 273 stuck tics, only 7 sectors
   in 7117 tics. Movement/collision/trigger divergence is
   upstream of everything else and cannot be ruled out; it is
   now the first thing to trace (first stuck segment, door/use
   timing), ahead of undocumented RNG draws.
2. **Rung 2 is confounded by rung 1.** Weapon-only kills are low
   (0–5) against 48–199 shots, but inert monsters never approach
   and the player path is already desynced, so this does not
   isolate hitscan/autoaim error. MAP03 is the cleanest weapon
   signal: kills350 [0,2,2,2,2,4,4] vs FULL [0,0,0,0,1,4,4] —
   weapons kill on schedule when the path holds; FULL stalls
   because the player dies at 566.
3. **Rung 3 wake timing matches FULL** (first-awake identical,
   contact ~identical), so wake ordering is not where FULL and
   WAKE diverge — attacks/damage are. But awake peaks are huge
   and early on open maps (E3M9 64@268, MAP22 44@309, MAP10
   42@1689, E1M6 39@490): sound flood through the connected
   sector graph wakes most of the map within ~10 seconds.
   Whether vanilla floods that far on these maps is the open
   question — labeled UNVERIFIED against a reference trace.
   If over-wake is real, it explains early death better than
   RNG draw order: the recorded player fights a trickle, ours
   fights the map.
4. **MAP23 is a pure path desync**: FULL/WEAPON/WAKE identical
   path, 0 kills in 80 shots, first damage 192 with no contact
   ever (ranged/floor), stuck 130. Player is simply not where
   the demo thinks, from early on.

## Next impact order (round 6 candidates)

1. Player-only trace: first stuck segment per single-player demo
   (position/sector/use-events over time) — find the first
   door/lift/teleport/switch the recorded inputs expect and we
   miss. Fix movement/collision/trigger divergence first.
2. Sound-flood verification: awake-count curve vs documented
   propagation shape; check door-sector opening computation and
   whether noise should re-flood on every shot.
3. Only then: blood/active-sound draw sweep, flying altitude,
   lost-soul amnesia, missile curve, spawn-draw form.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
