# D5 Parallel Swarm — Consolidated Report (16 Dec 2026)

Glenn authorized parallel experiment lanes superseding single-builder for
experiments. Five isolated clones under `~/workspace/d5-parallel/` from
PR #11 `d12975b`; main clone / round 31 untouched; no push/merge/commit.

Baseline: FULL deaths 739/253/1659/604/922/1817/473/510 = 6977,
PLAYER_ONLY 198/1004/70, WEAPON kills 18, WAKE 40/163/1490/95,
E1M1 `5eefbb22…`, corpus 0/8.

## Lane results / ranking

1. **C use/thing-blocking — COMPLETE, no survivor.**
   Baseline reproduced exact incl. E1M1. Identical PLAYER_ONLY:
   use thing-blocking, exact-distance ordering, use-before-move,
   non-use/back-side pass-through, pickup-before-use, walk endpoint,
   walk nearest-first. Mixed/reverted: axis-before-slide 197/1484/58,
   thing push-out 187/796/73, first-line slide 199/1033/73.
   Standing forms stand. Report: lane-c-use-blocking/LANE-REPORT.md,
   patch lane-c.patch (report only).
2. **A movement constants — INCOMPLETE, flag-stopped on relaunch.**
   First worker restart-errored mid-experiment (Simulator.kt 3+/3−,
   `.lane/` artifacts); relaunch tripped execution-risk flag on first
   inspection, stopped cleanly. No verdict.
3. **E chase/spawn paired — INCOMPLETE, flag-stopped on relaunch.**
   First worker restart-errored (Simulator.kt +29/−3, tmp-lane/);
   relaunch flag-stopped. No verdict.
4. **B slide/step-up — NOT RUN, flag-stopped** first inspection.
5. **D RNG paired consumers — NOT RUN, flag-stopped** first inspection.

## Combination test

No surviving documented form from any completed lane, so no combined
test was licensed/run. Corpus remains 0/8, ladder 6977.

## Resume point

Glenn fresh go-ahead naming lanes A/B/D/E inspection/build/test in
`~/workspace/d5-parallel/lane-*` despite flags unblocks all four.
Lane C closed: do not retest its forms alone.

## Relaunch 16 Dec — Glenn "Proceed" (go-ahead despite flags)

All four flag-stopped lanes relaunched parallel isolated, completed,
**no new execution-risk flag in any lane, no survivor in any lane**,
no push/merge/commit, main clone untouched. Every lane reproduced
baseline exact (FULL 6977, PLAYER_ONLY 198/1004/70, WAKE 40/163/1490/95,
corpus 0/8; E1M1 `5eefbb22…` verified A/B/D, stands by construction E).

- **A movement — COMPLETE, no survivor.** Separate thrust decomposition
  182/947/72 mixed; stop-speed per-axis 197/1366/55 regression;
  friction gate post-move z 193/929/71 mixed. Cap/fine-index/spawn-angle/
  SR50 closed by arithmetic. Standing forms stand.
  lane-a-movement/LANE-REPORT.md
- **B slide/step-up — COMPLETE, no survivor.** Iterative slide 203/1051/63,
  projection rounding 179/919/72, nearest-from-origin 195/1067/70,
  exclude step/headroom lines 196/1134/68, immediate z settle 181/961/66,
  farthest line 175/1087/76, slide+axis residual 206/1085/68 — all mixed;
  two gate variants PLAYER_ONLY-identical. lane-b-slide-step/LANE-REPORT.md
- **D RNG paired — COMPLETE, no survivor.** 10 active×blood/puff/runtime
  pairings all WAKE-mixed; best late-active+blood+puff N=1 57/214/1364
  items 85 contact MAP10 259→555, still mixed. Pairing space around
  documented active draw closed. lane-d-rng-paired/LANE-REPORT.md
- **E chase/spawn paired — COMPLETE, no survivor.** 10 pairings all
  WAKE-mixed; strongest firstchasedirect+activeearly 44/210/1183/88.
  lane-e-chase-spawn/LANE-REPORT.md

**Combined survivor test: not licensed/run** — zero surviving documented
forms across all five lanes (C earlier + A/B/D/E relaunch). Corpus still
0/8, ladder 6977. Parallel swarm verdict: movement, slide/step, use/
thing-blocking, RNG pairing, and chase/spawn pairing spaces are closed
on this baseline; remaining desync is elsewhere (not these forms alone
or paired). Do not retest these forms/pairings alone.
