# UltraDooM / Sovereign Nodes Engine — Round 19 integration

Date: 2026-12-20 (CST). Base `2b5fbf0` (R18 QA head, draft
PR #11, suite 656/656). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF.

## Lane integrated

- **Lane01 cluster** (builder patch 38,552 B vs `2b5fbf0`,
  3 files, +676/−61; integration feat commit `e957c62`):
  E1M4+E1M5 cluster preparation/routing.
  - `SeamCaller` (pure, JVM-tested): `campaignClusterSpecs()`
    opening E1M1+E1M2+E1M3 + rejoin E1M4+E1M5 in route order
    (E1M9 secret singleton deliberately excluded — secret-exit
    single map returning to E1M4, where the rejoin routes);
    `specForPosition` exact-start only; `routeStartPrepared`
    stitches only when prepared origins are exactly the
    consecutive campaign maps from the current position
    (existing `isConsecutiveCluster` gate), longest exact
    match wins, no match fails closed to single-map at the
    position's own map; `mayStitchEntry`/`entrySingleMap` —
    fresh entry honours the pack manifest entry map, a
    continuation position (E1M4) is authoritative and its
    single-map fallback is E1M4, never E1M1.
  - `EngineHost`: `seamHosts` map per spec replaces the single
    session (`seamHost` kept as computed view);
    `prepareCampaignClusters()` at pack install prepares both
    clusters, each independently fail-closed (missing maps /
    bake denial clear or keep only that spec, the other
    cluster is never clobbered); `preparedClusterFor` routes
    exactly at the position, preparing on demand, denial →
    single-map; `startCampaignEntry` routes E1M1 or E1M4;
    `enterSeamNext` seam-transit arrival on a cluster first
    origin (E1M4 via opening normal exit or E1M9 secret
    return) builds the rejoin lump and binds the shell
    cluster, denial falls closed to single E1M4, both failing
    restores the READY seam (retry, never re-tolled),
    `enterNext()` still exactly once; no-transit fallback now
    `startCampaignEntry`; cluster-save load resolves either
    cluster lump by name, preparing that spec on demand,
    denial falls through single-map (fails closed on lump
    name). SNSV format untouched; no playsim/sim/renderer/
    save-format files in the diff.
  - Preserved (tested): secret E1M3→E1M9→E1M4 then rejoin
    routes; normal E1M1–E1M3→E1M4→rejoin; rejoin exit → E1M6
    credited to E1M5 exactly once (`AlreadyAdvanced` on
    repeat); secret-flagged rejoin exit invents no secret
    target (E1M5 has none).

## Lane flag-excluded (untouched)

- **Lane02 latch fix**: FLAG-EXCLUDED, untouched. Flag
  `call_01a293018810776db3e933ee5217f9c5` on its initial
  recon exec. The latch fix was not attempted and flagged
  material was not read. Resume needs Glenn's go-ahead
  naming that call. Docs/QA truth for R19 was done by the
  integrator in the shared clone from repo state
  (prior-round pattern).

## Verified at integration

- JVM suite **666/666** (656 base + 10 new
  ClusterPreparation tests; engine-core/vanilla/ext 636/636
  + tools-wad 30/30), integrator manual kotlinc + JUnit run
  in the shared clone, TMPDIR in workspace, EngineHost
  typechecked on JVM with the lane-local AudioTrackSink stub
  (AndroidAudio/MainActivity excluded — Android SDK files;
  CI `android-compile` is the Android compile evidence).
  Counts derived `review_packet.py counts` base `2b5fbf0` →
  feat head `e957c62`: @Test 656 → 666, production_sources
  65 → 65.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
  Python bake verifier (`scripts/megadoom_catalog.py`)
  duplicate-key last-wins follow-up still open (fail-closed:
  device stricter than bake).
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands;
  no playsim/sim/renderer/save files in diff. Corpus
  **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- **Real-pack acceptance UNTESTED**: real-pack bake/graft of
  OP1-E1M4-E1M5 (synthetic rooms only; grafted vs host-driven
  fallback on authored E1M4/E1M5 unknown), preparing both
  clusters at pack install boot cost (bake+graft attempt ×2,
  same fail-closed path as R17, now twice), mid-rejoin-cluster
  save/load on a real pack, and seam-transit arrival building
  the rejoin lump on a real pack are unproven until a laptop
  bake runs the personal pack and reports GRAFTED vs fallback
  + reasons per cluster.
- **Device UNTESTED**: no BLU B160V / Moto G run; Android
  compile of EngineHost is CI compile evidence only.
- Assumed (guarded): fresh-entry detection = chapter 0 /
  map 0 / no branch; a demo pack whose manifest map is not
  E1M1 keeps R18 behaviour at fresh entry; continuation
  positions ignore the manifest entry map.
- MaskState SNSV persistence, thinker dormancy, sky/music
  crossfade remain host/save duties, unchanged.
- Lane02 latch fix flag-excluded (above) — whatever it was
  to fix remains unfixed this round.

## Rollback

Revert the R19 feat commit `e957c62` plus this docs/QA
commit: E1M4 returns to single-map play; opening-cluster
routing (R17/R18) is behaviourally unchanged except boot
status wording naming the cluster. No save-format, playsim,
bake-format, or campaign change.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
