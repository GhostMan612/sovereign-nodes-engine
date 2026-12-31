# D5 Round 7 — Trigger/Slide First, Draws Last (14 Dec 2026)

Glenn authorized 14 Dec 2026 15:12 CST: "Continue D5 round 7 with
the trigger/slide-first plan." Plan:
`workspace/proactivity/doom-d5-round7-2026-12-14/`. Clean-room
documentation/black-box only; no Doom/Boom/MBF/OPL source consulted
(search results surfacing code listings were not used). Freedoom
0.13.0 workspace-only, SHA-256 verified (`freedoom1 7323bcc1…`,
`freedoom2 a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: corpus death tics
317/190/443/761/566/334/601, MAP23 survived 0 kills (desync);
ladder 32 rungs; E1M1 `34c36648…`.

## 1. Walk-trigger instrumentation — negative result

Workspace trace compared, per tic, four verdicts for every
WALK-special linedef near the player segment: center-segment
crossing (current model), center crossing + new-bbox overlap
(documented line-skip shape: trigger check considers lines
overlapping the bbox at the new position), bbox-corner side-set
change, and center side change.

- Single-player PLAYER_ONLY (E1M6/MAP03/MAP22): **zero** walk
  lines crossed, zero bbox-skip cases, zero bbox-side-only cases.
  The desynced paths never reach a walk trigger at all.
- All 8 FULL demos: exactly one center crossing (MAP23, models
  agree) and one bbox-side-only approach (MAP23 tic 161, special
  38, center never crosses — desync path, not in-sync evidence).

Per the plan's falsification rule the trigger model was **not**
changed. The documented bbox-overlap/line-skip refinement remains
a known unmodeled shape with zero corpus occurrences; it cannot
explain current desync. Walk-trigger absence is itself a signal:
path divergence happens before any walk trigger is reached.

## 2. Monster slide — not documented; 180 experiment reverted

Documentation supports slide for the player only; monsters move
in 8 discrete directions and pick another direction when blocked
(DoomWiki monster behavior / wallrunning prose). No monster slide
was added; momentum zeroing on block stands.

One documented monster behavior was tried as an experiment:
180-degree turn discouragement (reverse direction tried last in
the blocked re-pick). Result: FULL aggregate death tics worsened
3212 -> 2855 (E4M6 761 -> 324), WAKE contact tics essentially
unchanged, awake peaks shuffled. **Reverted.** The documented
behavior presumably needs a direction-persistence (move-count)
model rather than candidate reordering in our trial-all-directions
step; that is the next monster-movement target, not this.

Note: round 6's report printed the seven-death total as 3116;
the table sums to 3212. Corrected here.

## 3. Next trace target taken: movement half-step split

Documented movement splitting: when north or east momentum
exceeds 15 units/tic, movement applies as two half-steps, each
collision- and trigger-checked (positive-only split; DoomWiki
wallrunning / coarse south-west collision prose). Implemented in
`movePlayer`; slide distance per half-step uses halved momentum —
the documented wallrun double-slide (slide from original momentum
twice) is labeled unmodeled.

Player-only oracle (single-player): unchanged — E1M6 sectors 11
stuck 120, MAP03 sectors 28 stuck 38, MAP22 sectors 14 stuck 13;
use presses/hits unchanged (2/0, 4/1, 3/2). Only multiplayer
E2M4 PLAYER_ONLY moved (sectors 38 -> 37, stuck 179 -> 200;
console-only caveat). Kept as documented shape, not as a corpus
win. First-stuck context trace: MAP03/MAP22 have no stuck segment
>= 20 tics; E1M6's are ~21-tic door-wait shapes. Divergence is
path drift, not sticking.

## 4. Draws deferred

Trigger/slide work did not move player-only metrics, so per plan
the blood/active-sound draw sweep was **not** run. Deferring
again is the falsification rule working as intended.

## Ladder after (32 rungs)

PLAYER_ONLY identical to baseline except E2M4 above. WEAPON/WAKE
contact and awake peaks unchanged in shape. FULL identical to
baseline:

| Demo | Death tic | Kills |
|---|---|---|
| E1M6 3/1P | 317 | 9 |
| E2M4 4/3P | 190 | 6 |
| E3M9 4/3P | 443 | 6 |
| E4M6 4/3P | 761 | 7 |
| MAP03 3/1P | 566 | 6 |
| MAP10 4/2P | 334 | 6 |
| MAP22 4/1P | 601 | 7 |
| MAP23 4/2P | survived, 0 kills (desync) | 0 |

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 7's value is elimination:
walk triggers, monster slide, and movement splitting are not the
desync source at current path divergence; 180-reordering is
actively harmful in the current direction model.

## Verification

- Suite **175/175** (173 + 2 new D5r7 tests: half-step split,
  walk-trigger center crossing), manual kotlinc + JUnit Console,
  TMPDIR in workspace. Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged**: `34c36648…` tic 1423, HP 100, kills
  5/17, levelComplete, replay match.
- No WAD/demo/commercial data tracked; Freedoom workspace-only.

## Next impact order

1. Monster direction-persistence (move-count) model, judged on
   WAKE contact/awake metrics.
2. Player path-drift trace: sector-entry timeline vs use-press
   timing on single-player demos (where does drift start?).
3. Only then blood/active-sound draws, flying altitude,
   lost-soul amnesia, missile curve, spawn-draw form.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
