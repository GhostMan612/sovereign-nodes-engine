# UltraDooM / Sovereign Nodes Engine — Round 20 integration

Date: 2026-12-20 (CST). Base `04ab2cb` (R19 QA head, draft
PR #11, suite 666/666). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF.
Glenn's go-ahead despite flag
`call_01a293793a7e72bfb8495490f1701847` authorized this round
(latch inventory/read/implement/test/integrate/reviewer/Drive/
git/CI/prune).

## Lane integrated

- **Lane01 latch** (builder patch 5,315 B vs `04ab2cb`,
  3 files, +54/−8; integration feat commit `fe64ecf`):
  `beginCluster` refusal clears stale exit latch — the R19
  lane02 latch fix, now landed.
  - Defect: `EngineHost.startStitchCluster` ignored the
    `beginCluster` Boolean — the only one of three call sites
    to do so. Explicit host-API `startStitchCluster()` during
    intermission (position E1M4, latch set, lump retained)
    fell back to the opening session, `beginCluster` refused
    (position ≠ E1M1), refusal ignored → stale latch retained
    → that lump's exit returned `AlreadyAdvanced`, campaign
    never advanced.
  - `EngineHost.startStitchCluster`: checks the Boolean; on
    refusal `shell.endCluster()` — mirrors the other two
    call sites. Explicit entry outside campaign position
    still plays the lump and exits legacy single-step;
    position never silently rewritten.
  - `GameShell.beginCluster`: refusal is fail-closed at the
    shell layer too — drops any stale binding and exit latch
    (`endCluster()`) before returning false, so no caller can
    retain a previous boundary's latch by ignoring the
    result. No caller probes `beginCluster` speculatively
    expecting a live binding to survive (all three host call
    sites + tests checked by builder).
  - +1 regression test: refused re-begin during intermission
    clears stale exit latch (cluster exit to E1M4/
    INTERMISSION, latch proven live via `AlreadyAdvanced`,
    refused re-begin, exit advances legacy single-step
    E1M4→E1M5 credited to E1M4). Builder regression proof:
    with only `GameShell.kt` reverted to `04ab2cb` the new
    test fails (exit swallowed as `AlreadyAdvanced`).
  - No playsim/sim/renderer/save-format files in diff; SNSV
    untouched.

## Verified at integration

- JVM suite **667/667** (666 base + 1 new latch test;
  engine-core 595 + engine-vanilla 34 + engine-ext 8 +
  tools-wad 30), integrator manual kotlinc + JUnit run in
  the shared clone, TMPDIR in workspace, EngineHost
  typechecked on JVM with the lane-local AudioTrackSink stub
  (AndroidAudio/MainActivity excluded — Android SDK files;
  CI `android-compile` is the Android compile evidence).
  Counts derived `review_packet.py counts` base `04ab2cb` →
  feat head `fe64ecf`: @Test 666 → 667, production_sources
  65 → 65.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
  Python bake verifier (`scripts/megadoom_catalog.py`)
  duplicate-key last-wins follow-up still open (fail-closed:
  device stricter than bake).
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands
  by construction (no playsim diff; anchor replay not
  re-run — not in JVM suite). Corpus **0/8 — demo-sync NOT
  claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- **Real-pack acceptance UNTESTED**: explicit
  `startStitchCluster` during intermission on a real baked
  pack, plus all R19 carry-overs (OP1-E1M4-E1M5 graft vs
  fallback, both-cluster boot cost, mid-rejoin save/load,
  seam-transit rejoin build) remain unproven until a laptop
  bake runs the personal pack and reports GRAFTED vs
  fallback + reasons per cluster.
- **Device UNTESTED**: no BLU B160V / Moto G run; Android
  compile of EngineHost is CI compile evidence only.
- Assumed (guarded): legacy single-step exit remains the
  intended explicit-entry semantics; the fix clears the
  stale latch rather than refusing the explicit start.
- MaskState SNSV persistence, thinker dormancy, sky/music
  crossfade remain host/save duties, unchanged.

## Rollback

Revert the R20 feat commit `fe64ecf` plus this docs/QA
commit: returns to R19 behaviour, stale-latch defect
included. No save-format, playsim, bake-format, or campaign
change to unwind.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
