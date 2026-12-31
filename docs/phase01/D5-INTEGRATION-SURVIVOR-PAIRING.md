# D5 Integration — Survivor Pairing Kept (16 Dec 2026)

Glenn approved 16 Dec 2026: keep the D5 8-lane wave survivor
pairing. Integrated into the main clone on draft PR #11
(`feat/phase01-m0-kotlin-doom-scaffold`, starting head `f7dda3b`).
Route B clean-room: no Doom/Boom source consulted or copied;
forms from lane evidence only
(`~/workspace/d5-parallel3/CONSOLIDATED-REPORT.md`,
`lane4-halfstep/LANE-REPORT.md` + `.lane/patch.py`,
`lane6-blockmap` cols-descending bracket). Freedoom 0.13.0
workspace-only; no WAD/demo/commercial data committed. Draft
only, no merge (no CI), main untouched.

## The pairing (Simulator.kt, two sites)

1. **Shr remainder-to-second half-step division**
   (`movePlayer`, >15 u/tic positive-only split): first half
   `v shr 1` (floor, differs from truncating `v / 2` for
   negative components), second half `v - (v shr 1)` so the
   halves sum exactly to `v`; slide branch applies the same
   second-half form to the tangential component; failed-second
   restore is exact (full value, zero stays zero) instead of
   `*= 2`. Lane form `shrrem2exact`.
2. **Blockmap cols-descending** (candidate-line iteration):
   `for (col in colMax downTo colMin)`, rows still ascending.
   Lane-6 exp4 / lane-4 `colsdesc`.

Each half alone is a bracket (division 200/1005/70, E2M4 stuck
+1; cols-descending 197/936/77, E2M4 sectors −1); paired, each
cancels the other's regression.

## Verification (main clone, before/after, verified)

Baseline reproduced exact at `f7dda3b` before edits, then the
pairing only, full ladder re-run (`demo --ladder`, both WADs).

Totals: PLAYER_ONLY **198/1004/70 → 199/932/77** (sectors/
stuck/items, all improve, no per-demo regression); WAKE
**40/163/1490/95 → 40/165/1475/96** (kills/sectors/stuck/
items, contact identical 138/100/66/111/369/259/457/365);
FULL deaths **6977 → 6977 identical per demo**, kills 52→53,
sectors 112→111, stuck 191, items 73 — no oracle collapse.
WEAPON (recorded, not a gate): kills 18, sectors 187, stuck
950→936, items 79.

Per-demo (FULL death tic baseline → paired; PLAYER_ONLY
sectors/stuck/items baseline → paired; WAKE sectors/stuck/
items baseline → paired; verdict paired):

| demo | FULL death | PLAYER_ONLY | WAKE | verdict |
|---|---|---|---|---|
| E1M6 DEMO1 | 739 → 739 | 11/110/12 → 11/110/12 | 12/226/16 → 12/226/16 | DIED, no completion |
| E2M4 DEMO2 | 253 → 253 | 30/180/6 → 30/165/6 | 53/289/14 → 53/289/14 | DIED, no completion |
| E3M9 DEMO3 | 1659 → 1659 | 51/150/12 → 51/150/12 | 10/596/17 → 10/596/17 | DIED, no completion |
| E4M6 DEMO4 | 604 → 604 | 13/109/8 → 13/109/8 | 18/31/8 → 18/31/8 | DIED, no completion |
| MAP03 DEMO1 | 922 → 922 | 26/71/18 → 26/71/18 | 21/88/17 → 21/88/17 | DIED, no completion |
| MAP10 DEMO2 | 1817 → 1817 | 44/237/9 → 45/180/16 | 25/181/12 → 27/166/13 | DIED, no completion |
| MAP22 DEMO3 | 473 → 473 | 10/74/5 → 10/74/5 | 10/23/10 → 10/23/10 | DIED, no completion |
| MAP23 DEMO4 | 510 → 510 | 13/73/0 → 13/73/0 | 14/56/1 → 14/56/1 | DIED, no completion |

Corpus **0/8** — every demo still dies on FULL, none completes
on any rung. Not demo-sync; the pairing is path-shape
improvement (MAP10 PLAYER_ONLY stuck −57, items +7), not an
oracle fix. Numbers match the lane-4 paired run exactly
(199/932/77, WAKE 40/165/1475/96, FULL 6977 kills 53
sectors 111).

E1M1 anchor (`e1m1-complete.txt` walk): **unchanged**
`5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`
before and after, tic 1244, HP 100, kills 5/17,
levelComplete, replay match both runs. The pairing does not
perturb the scripted E1M1 path. Golden render: not applicable
(no render-path change; walk PNGs regenerated workspace-only,
not committed).

JVM suite: **205/205** (manual kotlinc + JUnit Platform
Console, TMPDIR under `~/workspace`; includes M11 golden
render hashes, unchanged). No new unit test:
`movePlayer`/candidate iteration are private sim internals with
no existing unit harness; verified by corpus before/after
instead (untested at unit level, labelled as such).

## RSI

- Learned: bracket×bracket pairing is a real mechanism here —
  division rounding and blockmap column order are coupled
  levers; neither half survives alone, the pair is clean on
  PLAYER_ONLY+WAKE and flat on FULL. Lane evidence (exact
  patch forms in `.lane/patch.py`) integrated without
  re-derivation and reproduced lane numbers bit-for-bit on
  totals.
- Repeated friction: compile/corpus wall time under parallel
  load (each full ladder ~9–12 min, compile ~5 min); one
  runtime restart killed the paired build mid-compile
  (rebuilt clean, regenerable output only); `@~/` argfile
  path bug bit twice in hand-written build scripts.
- One bounded workflow revision: integration scripts use
  `$HOME` in every argfile/classpath position and assert the
  baseline totals before applying any kept form; metric =
  integration rounds reproducing lane totals on first paired
  run (this round: 1/1) and argfile-path failures (target 0).
- Builder ≠ reviewer: this report records the integration and
  its verification; consolidation/Glenn grade whether the
  pairing stays. No self-grading. Corpus remains 0/8.

QA record: `docs/qa/runs/2026-12-16_d5integration.json`.
Rollback: revert this commit on draft PR #11; no merge, no CI.
