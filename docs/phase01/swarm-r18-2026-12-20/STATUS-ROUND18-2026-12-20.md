# UltraDooM / Sovereign Nodes Engine — Round 18 integration

Date: 2026-12-20 (CST). Base `b0b872b` (R17 QA head, draft
PR #11, suite 649/649). Glenn go-ahead verbatim: "Go ahead
despite flag: proceed swarm-r18 clones b0b872b (flag
call_01a292e5af107145852e69755b2758ac)
inventory/read/implement/test/docs/integrate/reviewer/Drive/git/CI/prune
— Round 18". Clean-room Route B: no Doom source consulted,
no WAD/music/pack payload in git, no BYO/import/SAF.

## Lane integrated

- **Lane01 seam-caller** (builder patch 31,300 B vs `b0b872b`,
  5 files, +487/−20; integration feat commit `8b21bd4`):
  - New pure `SeamCaller.kt` routing, fail-closed:
    `routeStart` returns `Stitch` only when a cluster is
    prepared AND its origins are exactly the consecutive
    campaign maps starting at the current position inside the
    normal (non-secret) chapter span; not-prepared, wrong
    chapter, mid-cluster/branch position, non-consecutive /
    duplicate / secret-reaching origins (e.g. E1M8+E1M9) all
    fall closed to `SingleMap` with a reason.
    `clusterExitPosition()` rebases to the cluster's final
    origin or null (legacy single-step, never a guessed
    rebase).
  - `GameShell` binds the active cluster
    (`beginCluster`/`endCluster`); position still names the
    FIRST origin while playing the lump. Cluster exit
    advances from the final origin through the existing
    `CampaignAdvance` path exactly once — Op1 opening exit
    E1M3→E1M4, secret exit E1M3→E1M9 (then E1M9→E1M4),
    finale-ending cluster crosses the chapter boundary with
    the usual carryover toll; a repeated exit event from the
    same lump returns new `AdvanceResult.AlreadyAdvanced`
    and changes nothing. Binding cleared on new game and
    save restore.
  - `EngineHost.startCampaignEntry()` is the menu/campaign
    caller: routes menu (`onMenuAction`) and touch
    (`onTouchTap`) entry to `startStitchCluster(seed)` when
    prepared and positioned at the first origin (pack start
    map agreeing), falls closed to single-map `startMap` on
    not-prepared / mismatch / cluster-build-denied, so play
    is never blocked. Cluster-save load routing: a save
    whose mapName is the merged lump name rebuilds from the
    prepared seam-host lump and rebinds only if the restored
    position is the first origin; an intermission save after
    the cluster exit stays unbound. Different pack (no
    prepared cluster) fails closed through the single-map
    path. SNSV v15 untouched; no playsim/simulator,
    renderer, or save-format change.

## Lane flag-excluded (untouched)

- **Lane02 docs**: FLAG-EXCLUDED, untouched. New flags
  `call_01a292e7f85372d0a5249f54f258a5c4` and
  `call_01a292e808a87723881a322da1687079`; its clone was
  wrong base main `fef4d04`. Its REPORT.md was not read and
  its clone was not touched or pruned. Docs/QA truth for
  R18 was done by the integrator in the shared clone from
  repo state (prior-round pattern).

## Verified at integration

- JVM suite **656/656** (649 base + 7 new SeamCaller tests;
  engine-core/vanilla/ext 626/626 + tools-wad 30/30),
  integrator manual kotlinc + JUnit run, TMPDIR in
  workspace. Counts derived `review_packet.py counts` base
  `b0b872b` → feat head `8b21bd4`: @Test 649 → 656,
  production_sources 64 → 65.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
  Python bake verifier (`scripts/megadoom_catalog.py`)
  duplicate-key last-wins follow-up still open (fail-closed:
  device stricter than bake).
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands;
  no playsim/sim/renderer/save files in diff. Corpus
  **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- **Only the Op1 opening cluster routes**: only the one
  prepared cluster (E1M1–E1M3) is routed from the menu;
  after its exit the next map starts single until a future
  round prepares the E1M4+E1M5 cluster at that boundary.
  Explicit `startStitchCluster()` outside the campaign
  position plays the lump but exits single-step (documented
  in code).
- **Real-pack acceptance UNTESTED**: real-pack
  graft/fallback play through the menu, intermission seam
  ride from a cluster lump (`OP1-E1M1-E1M3` → E1M4 transit),
  and cluster save/load on a real pack are unproven until a
  laptop bake runs the personal pack and reports GRAFTED vs
  fallback + reasons. Assumed (guarded): pack start map is
  the cluster's first origin when a cluster is prepared
  (mismatch falls back to single-map); final origin's exit
  lines are live in the baked lump (read in `StitchBake`,
  not re-proven on a real pack).
- **Device UNTESTED**: no BLU B160V / Moto G run; cluster
  save/load on device untested; death-restart inside a
  cluster is whatever the host already did for single maps,
  unchanged and untested here. CI `android-compile` is
  compile evidence only.
- MaskState SNSV persistence, thinker dormancy, sky/music
  crossfade remain host/save duties, unchanged.

## Rollback

Revert the R18 feat commit `8b21bd4` plus this docs/QA
commit: seam caller + GameShell cluster binding + EngineHost
routing + tests + docs only; no save-format, playsim,
bake-format, or campaign change. Single-map play is
unchanged without a prepared cluster.

Correction to R16 rollback wording: full R16 rollback is
BOTH R16 commits (`d03e8fd` docs/status + `e6bba6b` QA
record), not a single docs commit; the R16 STATUS/QA
rollback fields are corrected in this round's docs commit.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
