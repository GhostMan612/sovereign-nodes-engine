# D5 Round 8 — Direction Persistence + Path Drift (14 Dec 2026)

Glenn authorized 14 Dec 2026 15:53 CST: "Continue D5 round 8
next." Clean-room documentation/black-box only; no Doom/Boom/MBF/
OPL source consulted (search results surfacing code listings were
not used). Freedoom 0.13.0 workspace-only, SHA-256 verified
(`freedoom1 7323bcc1…`, `freedoom2 a8772e08…`); no WAD/demo data
committed.

Baseline reproduced before edits: ladder 32 rungs identical to
round 7 final; FULL death tics 317/190/443/761/566/334/601
(seven-death total 3212), MAP23 survived 0 kills (desync);
E1M1 `34c36648…`.

## 1. Player path-drift trace (sector-entry vs use-press)

Workspace trace, PLAYER_ONLY single-player demos: every sector
entry (new-sector marked) and every use press with hit/miss and
nearest special-line distance.

- **MAP22**: use hits at tic 40 (angle exactly 0.0, switch at
  33u) and tic 667 (54u); miss at tic 1706, nearest special
  297u away. Last new sector tic 1494; 55 entries / 14 sectors.
- **MAP03**: hit tic 299 (43u); misses tic 1083/1232/2415,
  nearest specials 276u/238u/382u. New-sector stalls
  582→1123 and 1140→2392 (1252 tics, no new sector).
- **E1M6**: only uses at tic 6667/6712, both miss, nearest
  special 184u. New-sector stall 2847→6104 (3257 tics).

Use misses are hundreds of units from any special: the use model
is not the divergence; the path is already drifted long before
the press. Drift onset is bounded by the last hit / last
new-sector run, not by sticking (round 7). PLAYER_ONLY caveats
stand (inert solid monsters block, no shooting switches), so
drift magnitude in FULL is not directly read off this rung.

## 2. Monster direction-persistence (move-count), judged on WAKE

Documented prose (DoomWiki monster behavior): monsters close via
the shortest route; if blocked, a monster "randomly picks another
direction to move in for a short while until it reverts to heading
straight toward its target." Exact hold duration is not in the
allowed documentation; duration draw 0..15 is a labeled
approximation.

Two shapes tried:

- **Variant A (detour-only hold inside the round-3 trial-all
  model)**: FULL aggregate worsened 3212 → 2960 death tics;
  WAKE kills fell on every demo. Rejected.
- **Variant B (kept)**: one committed direction per chase step.
  A chosen direction — desired toward target, or a random detour
  chosen by trial only after a block — is held for `moveCount`
  steps before re-choosing. Trial-of-alternatives every step
  (round-3 model) removed.

Variant B results vs baseline:

| Demo | FULL death | FULL kills | WAKE contact | WAKE kills |
|---|---|---|---|---|
| E1M6 | 317 → **421** | 9 → 11 | 141 → 138 | 12 → 10 |
| E2M4 | 190 → **253** | 6 → 6 | 100 → 100 | 6 → 4 |
| E3M9 | 443 → **453** | 6 → 7 | 66 → 66 | 8 → 5 |
| E4M6 | 761 → 554 | 7 → 8 | 109 → 115 | 3 → 2 |
| MAP03 | 566 → **568** | 6 → 10 | 364 → 364 | 7 → 8 |
| MAP10 | 334 → **699** | 6 → 5 | 204 → **188** | 7 → 9 |
| MAP22 | 601 → **655** | 7 → 9 | 395 → **386** | 2 → 4 |
| MAP23 | survived 0 kills (desync) | 0 | none | 0 |

Seven-death FULL total **3212 → 3603 (+12%)**; six of seven
demos survive longer (E4M6 regresses). WAKE first-contact
earlier or equal on 6/8; first-awake unchanged on all 8 (wake
model untouched, as expected). PLAYER_ONLY identical to baseline
on all 8 (player physics untouched). Kept on documented shape +
measured movement, not as sync: corpus still 0/8.

`moveCount` persisted: snapshot field + SNSV **v9** (v1–v8
decode preserved), included in state hash.

## 3. Blood/active-sound draws — experimented, reverted

Metrics moved, so per the falsification rule the draw sweep was
unlocked. One bounded experiment: active-sound draw per chase
step (byte < 3, ~1.2%/step) + blood-splat draw per damaging hit
on a monster (both documented as random call sites; probability
and placement undocumented in allowed sources). Result: FULL
aggregate worsened **3603 → 3140** death tics. **Reverted**;
draws remain unmodeled. No parameter sweep against the death-tic
oracle.

## Verification

- Suite **177/177** (175 + 2 new D5r8 tests: detour hold,
  moveCount snapshot restore), manual kotlinc + JUnit Console,
  TMPDIR in workspace. Gradle test remains laptop/CI leg.
- ⚠️ **E1M1 hash changed loudly**: `34c36648…` tic 1423 HP 100 →
  **`dd986f48…` tic 1364, HP 106, kills 5/17, levelComplete,
  replay match.** Pre-round-8 hashes superseded.
- Final ladder identical to variant-B run (draws reverted).
- Report this file; QA `docs/qa/runs/2026-12-14_d5round8.json`;
  constant audit updated (monster speed, RNG call order). No
  WAD/demo/commercial data committed; Freedoom workspace-only.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 8 is the first monster-model
change to move FULL aggregate materially (+12% survival), and
the drift trace bounds player-path divergence to before the
first missed use press — but no demo completes and MAP23
survival remains desync (0 kills).

Next impact order: desired-direction choice threshold (2:1
approx) + diagonal step length; flying altitude / lost-soul
amnesia; missile curve; spawn-draw form; blood/active draws only
with documented probability evidence.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
