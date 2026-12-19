# D5 Round 15 — Player Path-Drift, PLAYER_ONLY Judged (14 Dec 2026)

Glenn authorized 14 Dec 2026 22:04 CST: "Continue D5 round 15
next." Clean-room documentation/black-box only; no Doom/Boom/
MBF/OPL source consulted (search snippets surfacing code
listings were not used). Freedoom 0.13.0 workspace-only,
SHA-256 verified (`freedoom1 7323bcc1…`, `freedoom2
a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder identical to round 14
final; FULL deaths 1006/253/1027/519/868/377/645/566,
eight-death total 5261; PLAYER_ONLY sectors total 166, stuck
3913 (single-player: E1M6 11 sectors/stuck 106, MAP03 27/40,
MAP22 14/8); E1M1 `aa1b6949…` tic 1448 HP 106. One variable
per ladder run, falsification rule throughout, judged on
PLAYER_ONLY metrics (sectors/stuck/items), not death tic.

## 1. Bbox footprint floor/ceiling — kept, largest gain yet

Documented square thing shape (radius = half-width): the
player's floor is the highest floor under the whole square
footprint, ceiling the lowest ceiling over it — computed from
the center sector plus both sides of every two-sided linedef
whose segment intersects the bbox. Previously only the center
sector's floor/ceiling counted, so the player fell off ledge
edges his bbox still stood on and could not step where his
footprint already reached. Applied in `tryMove` (opening
height, step, headroom) and `updateVertical` (support/gravity
landing); center sector still drives specials/damage.

PLAYER_ONLY: sectors **166 → 198 (+32)**, stuck **3913 →
1004 (−2909)**. E3M9 sectors 27→51, stuck 3282→150 (the
multiplayer console path was wedged below a ledge for ~94
seconds of demo); MAP10 sectors 27→44; MAP23 9→13. Honest
mixed single-player: E1M6 sectors 11→11, MAP03 27→26,
MAP22 14→10 with stuck 8→74 — the SP paths still drift, but
the aggregate PLAYER_ONLY signal is overwhelming and the
mechanism is documented-shape, not oracle-shaped.

FULL eight-death **5261 → 6977 (+1716)**: MAP10 377→1817,
E3M9 1027→1659, MAP03 868→922, E4M6 519→604; E1M6 1006→739
and MAP22 645→473 regressed. Final FULL deaths
739/253/1659/604/922/1817/473/510. No demo completes.

## 2. Corner-sampled bbox variant — rejected on PLAYER_ONLY

Floor/ceiling from center + four bbox corner sectors instead
of line-intersect sectors: PLAYER_ONLY sectors 198 → 177
(−21), stuck 1004 → 1523, despite FULL eight-death
6977 → 7734 (+757, MAP10 death 3598). **Rejected**: this
round is judged on PLAYER_ONLY, and a FULL-only gain from a
coarser footprint sample is exactly the oracle-fitting the
falsification rule blocks. Line-intersect form stands.

## 3. Approach-then-slide — reverted

Binary-search the largest fitting fraction of a blocked step,
move up to the wall, then slide tangentially (leading-edge
trace form): PLAYER_ONLY sectors 166 → 159 (−7), stuck
3913 → 4315; FULL 5261 → 4439 (−822). **Reverted**;
slide-from-origin stands.

## 4. Z-move before gravity — reverted

Vertical order flipped (z += momZ, then momZ −= gravity):
PLAYER_ONLY sectors 166 → 164, stuck 3913 → 4150; E4M6
sectors 22→13. **Reverted**; gravity-before-z-move stands.

## 5. Separate forward/side thrust truncation — reverted

Forward and side thrust truncated separately instead of
combined: alone, PLAYER_ONLY sectors 166→167, stuck +20,
FULL deaths identical 5261. On top of bbox: PLAYER_ONLY
sectors 198 → 188 (−10, MAP10 44→27), FULL deaths identical
6977. **Reverted** on PLAYER_ONLY; combined truncation stands.

## Verification

- Suite **186/186** (185 + 1 new D5r15 ledge-edge test),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- ⚠️ **E1M1 hash changed loudly**: `aa1b6949…` tic 1448
  HP 106 → **`5eefbb22…` tic 1244, HP 100, kills 5/17,
  levelComplete, replay match** — the script route completes
  ~200 tics sooner with footprint step support.
- Final ladder identical to the bbox run: PLAYER_ONLY
  sectors 198 / stuck 1004; FULL eight-death **6977**.
  Report this file; QA
  `docs/qa/runs/2026-12-14_d5round15.json`; constant audit
  updated. Banned-symbol scan of the diff: 0. No
  WAD/demo/commercial data committed.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 15 found the upstream
player bug rounds 5–14 pointed at: center-sector floor.
PLAYER_ONLY still completes nothing and single-player paths
still drift (MAP22 worse), so more divergence remains —
likely the same footprint treatment for things/monsters,
thing-vs-line opening checks, and draw ordering.

Next impact order: bbox footprint floor/ceiling for monsters
and things (same documented shape, judged WAKE/PLAYER_ONLY);
blood/active draws only with documented probability
evidence; spawn-draw form only with new documentation;
steering bend rate needs a corpus that survives to a revenant
shot.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
