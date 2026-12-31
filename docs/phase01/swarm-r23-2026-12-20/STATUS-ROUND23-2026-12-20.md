# UltraDooM / Sovereign Nodes Engine — Round 23 integration

Date: 2026-12-20 (CST). Base `d0df26f` (R22 QA head, draft
PR #11, suite 678/678). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF,
no workflow edits.

## Lane integrated

- **Lane02 E2 cluster** (patch 30,423 B vs `d0df26f`, 4 files,
  +415/−52; integration feat commit `a0e76f1`): fourth physical
  cluster `OP2-E2M1-E2M4`, following the R19/R21 pattern; plan
  already in-repo (`E2M1E2M4Cluster`, StitchMask.kt; stitch plan
  CLUSTER E2M1+E2M2+E2M3+E2M4, E2M5 singleton secret host, E2M9
  secret, E2M6+E2M7 later, E2M8 boss singleton). No new plan data
  invented.
  - `StitchBake.op2E2M1E2M4Spec()` (+27): origins/seams verbatim
    from `E2M1E2M4Cluster` (bridge entry E1M8→E2M1 virtual+vista,
    same seam object the E1M8 boss singleton exits through; 3
    internal mainline grafts physical; chapter exit E2M4→E2M5
    virtual+vista). Hard-break guards as
    `E2M1E2M4Cluster.validate()` passes them:
    `secretMaps={E1M9,E2M9}`, `bossExitMaps={E1M8,E2M8}`.
  - `SeamCaller.campaignClusterSpecs()`: spec appended in route
    order (opening, rejoin, E1M6+E1M7, E2M1–E2M4).
    Prepare/route/save-load/seam-transit/status paths already
    generic over the spec list (R19/R21/R22), so `EngineHost`
    needed comment updates only (zero non-comment lines in its
    diff). E2M5 (secret host), E2M9 (secret), E2M8 (boss) are in
    no spec and start single-map; E1M8 bridge exit lands on E2M1
    where the cluster routes; cluster exit rebases to E2M4 and
    advances exactly once to single E2M5.
  - Secret/boss exit guards: internal origins' authored exit
    lines (incl. any E2M3 secret exit) go inert as seam triggers
    at bake (asserted); only E2M4's exit lines stay live, and
    E2M4 has no secret-exit target in `CampaignMaps`, so a
    secret-flagged cluster exit still advances to E2M5 (never
    invents E2M9). `isConsecutiveCluster` refuses any E#-chapter
    candidate reaching the finale, so E2M7+E2M8 / lone E2M8 /
    E2M8+E2M9 / E2M5…E2M8 can never stitch-route (asserted).
    Smuggled specs (E2M4+E2M9, E2M7+E2M8, E2M4+E2M5) deny whole
    at bake even with all maps supplied (asserted).
  - `ClusterPreparationTest.kt`: existing spec/position/prepare
    assertions extended to 4 clusters, +6 tests: route
    exact/fallback/inexact/finale-refusal, manifest continuation
    at E2M1, exit→E2M5 exactly once, secret-flag no-target,
    chain E1M8 single → E2 cluster → E2M5 single → E2M6,
    cluster-save routing key `OP2-E2M1-E2M4`.

## Lane flag-excluded (not integrated)

- **Lane01 Python verifier**: NEW flag
  `call_01a2948e562b70bd8ebb0659d8a96816` on inventory `ls` —
  untouched: not read, not applied, not pruned (incl.
  `swarm-r21/lane02` and `swarm-r22/lane01` prior patch/report
  dirs), pending Glenn's fresh go-ahead naming that flag.
  Python suite therefore stays **111/111**; the duplicate-key
  last-wins follow-up remains open (fail-closed direction).

## Verified at integration

- JVM suite **684/684** (0 skipped/failed), integrator manual
  kotlinc 2.2.10 + JUnit Platform Console run in the shared
  clone, JDK `~/workspace/toolchains/jdk-21.0.13.1+2`, TMPDIR
  under `~/workspace/` (never `/tmp`); engine-core+vanilla+ext
  compiled together, tools-wad separately against them. Counts
  derived `review_packet.py counts` base `d0df26f` -> feat head
  `a0e76f1`: @Test 678 -> 684, production_sources 65 -> 65.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10;
  lane01 excluded), integrator run. `qa_validate` on
  `docs/qa/runs` after this filing: see QA record / CI
  `python-tools`.
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands by
  construction (no playsim/sim/save files in the diff); anchor
  replay itself **not re-run** this round (needs the real pack;
  not in JVM suite). Corpus **0/8 — demo-sync NOT claimed**.
  D5 FULL **10823 parked**.
- Patch applied cleanly (`git apply --check` + apply) to
  pristine `d0df26f` in the shared clone; `git diff --check`
  clean.

## Honest UNTESTED / limits

- **Real-pack graft UNTESTED**: OP2-E2M1-E2M4 bake/graft on
  authored E2M1–E2M4 (synthetic rooms only; GRAFTED vs
  host-driven fallback unknown), 4-cluster boot cost,
  seam-transit bridge arrival building the lump, mid-cluster
  save/load, E2M5 host exit in real flow. Bake must report
  GRAFTED vs fallback + reasons per cluster.
- **Android compile is CI evidence only** (no Android SDK on
  VM); EngineHost change is comment-only.
- **Device UNTESTED**: no BLU B160V / Moto G run.
- **Menu status strip cap**: R22 `Screens.drawSeamStatus` draws
  max 3 lines (test-locked, bottom margin); with 4 clusters the
  4th line (OP2-E2M1-E2M4) shows in logcat seam-status + debug
  HUD (uncapped) but not the menu/pause strip. Strip redesign
  is a follow-up, not done this round.
- **Pre-existing campaign-data inconsistency, not changed**:
  stitch plan says E2M5 is the secret host (E2M5→E2M9), but
  `CampaignMaps.secretExitTarget` is the simplified table (any
  E# chapter mapIndex 2 → M9; secret return M9 → mapIndex 3).
  Inside the cluster this is unreachable (E2M3 exit lines inert,
  exit rebases to E2M4); single-map fallback E2M3 secret exit
  would go E2M9, and E2M5 secret exit has no target. Fixing the
  table is an all-episode campaign-data change — Glenn call,
  out of this round's scope.
- Routing guard note: `isConsecutiveCluster` accepts any exact
  consecutive normal-span candidate if one were prepared (e.g.
  a hypothetical E2M1…E2M5); production prepared origins come
  only from `campaignClusterSpecs()`, same authority model as
  existing clusters. No spec prepares E2M5.

## Rollback

Revert the R23 feat commit `a0e76f1` plus this docs/QA commit:
campaign returns to three clusters (E2M1… single-map); no
save-format, playsim, bake-format change to unwind (cluster-save
routing key `OP2-E2M1-E2M4` simply stops being produced).
Lane01 is untouched by rollback (flag-excluded, above).

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
