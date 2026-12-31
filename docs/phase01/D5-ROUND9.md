# D5 Round 9 — Threshold-First, Diagonal, Flying Rate (14 Dec 2026)

Glenn authorized 14 Dec 2026 16:58 CST: "Continue D5 round 9
with the threshold-first plan." Clean-room documentation/
black-box only; no Doom/Boom/MBF/OPL source consulted (a search
result surfacing a code listing was not used). Freedoom 0.13.0
workspace-only, SHA-256 verified (`freedoom1 7323bcc1…`,
`freedoom2 a8772e08…`); no WAD/demo data committed.

Baseline reproduced before edits: ladder 32 rungs identical to
round 8 final; FULL death tics 421/253/453/554/568/699/655
(seven-death total 3603), MAP23 survived 0 kills (desync);
E1M1 `dd986f48…` tic 1364 HP 106.

Documentation check (DoomWiki monster behavior prose): monsters
move in eight cardinal/ordinal directions, head straight toward
the target via the shortest route, randomly pick another
direction for a short while when blocked. The desired-direction
quantization threshold and the diagonal component form are not
stated in the allowed documentation; both experiments below are
labeled assumed forms judged on the ladder, one variable at a
time, E4M6 as regression watch.

## 1. Desired-direction threshold — experimented, reverted

Nearest-direction quantization (cardinal only inside the
22.5-degree half-sector, tan 22.5 ≈ 0.4142) replacing the 2:1
approximation:

| Demo | FULL death | FULL kills | WAKE contact | WAKE kills |
|---|---|---|---|---|
| E1M6 | 421 → 502 | 11 → 12 | 138 → 138 | 10 → 9 |
| E2M4 | 253 → 219 | 6 → 7 | 100 → 100 | 4 → 6 |
| E3M9 | 453 → 555 | 7 → 8 | 66 → 66 | 5 → 5 |
| E4M6 | 554 → 339 | 8 → 8 | 115 → 107 | 2 → 5 |
| MAP03 | 568 → 495 | 10 → 7 | 364 → 364 | 8 → 8 |
| MAP10 | 699 → 488 | 5 → 7 | 188 → 186 | 9 → 6 |
| MAP22 | 655 → 529 | 9 → 8 | 386 → 386 | 4 → 4 |
| MAP23 | survived 0 kills (desync) | 0 | none | 0 |

Seven-death FULL total **3603 → 3127 (−476)**; E4M6 regressed
hardest. **Reverted** per falsification rule; no intermediate
threshold sweep against the death-tic oracle. The 2:1 form
stands as the closer approximation until documented evidence
says otherwise.

## 2. Diagonal step length — experimented, reverted

Diagonal components scaled by 1/√2 (constant step magnitude in
all eight directions; geometry, labeled assumed) replacing
full-component diagonal steps:

| Demo | FULL death | FULL kills | WAKE contact | WAKE kills |
|---|---|---|---|---|
| E1M6 | 421 → 322 | 11 → 13 | 138 → 249 | 10 → 8 |
| E2M4 | 253 → 155 | 6 → 9 | 100 → 100 | 4 → 5 |
| E3M9 | 453 → 664 | 7 → 6 | 66 → 66 | 5 → 6 |
| E4M6 | 554 → 397 | 8 → 10 | 115 → 106 | 2 → 3 |
| MAP03 | 568 → 534 | 10 → 4 | 364 → 364 | 8 → 9 |
| MAP10 | 699 → 415 | 5 → 7 | 188 → 189 | 9 → 7 |
| MAP22 | 655 → 481 | 9 → 7 | 386 → 391 | 4 → 5 |
| MAP23 | survived → died 612, 1 kill | 0 → 1 | none | 0 |

Seven-death FULL total **3603 → 2968 (−635)**. **Reverted.**
Full-component diagonal steps stand; the recorded demos behave
as if diagonal monsters cover full speed per axis. Both
geometry levers falsified cleanly, so per plan flying altitude
became the round's real work. Blood/active draws stayed out.

## 3. Flying elevation rate — kept (documented)

Documented flying restrictions (DoomWiki): a flying monster
can only change elevation as fast as its base movement speed;
it can only fly as high as the highest height it has been on,
gaining altitude by climbing against an obstacle. The invented
4-units-per-step elevation cap was replaced with the documented
base-speed cap. Highest-altitude ceiling and climb-to-gain
remain unmodeled, labeled in code and constant audit.

Result: FULL death tics identical on all seven death demos
(total **3603 → 3603**), WAKE contact identical on all 8;
kills shuffled slightly (E1M6 FULL 11 → 10, MAP22 FULL 9 → 7).
Kept on documented shape with no aggregate regression, not as
a corpus win. New test: elevation drop per chase step is
5–8 units for a speed-8 lost soul (old cap was 4).

## Verification

- Suite **178/178** (177 + 1 new D5r9 flying-rate test),
  manual kotlinc + JUnit Platform Console, TMPDIR in workspace.
  Gradle test remains laptop/CI leg.
- **E1M1 hash unchanged** `dd986f48…` tic 1364, HP 106,
  kills 5/17, levelComplete, replay match (no flying monsters
  in E1M1; threshold/diagonal experiments reverted).
- Final ladder = flying-rate run above. Report this file;
  QA `docs/qa/runs/2026-12-14_d5round9.json`; constant audit
  updated. No WAD/demo/commercial data committed; Freedoom
  workspace-only, SHA-256 verified.
- Transient workspace EDQUOT hit once mid-round on a file
  write; file verified intact via git diff, retry after wait
  succeeded (standing lesson).

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 9 falsified both movement-
geometry levers the plan targeted — the 2:1 threshold and
full-component diagonals are closer to the recorded behavior
than the geometrically tidy forms — and landed the documented
flying elevation rate with no aggregate change. MAP23 survival
remains desync (0 kills).

Next impact order: flying altitude ceiling + climb-to-gain and
lost-soul amnesia (documented: lost souls forget targets after
a single counterattack); missile curve; spawn-draw form;
blood/active draws only with documented probability evidence.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
