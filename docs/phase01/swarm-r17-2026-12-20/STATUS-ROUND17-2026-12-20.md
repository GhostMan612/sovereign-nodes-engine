# UltraDooM / Sovereign Nodes Engine — Round 17 integration

Date: 2026-12-20 (CST). Base `e6bba6b` (R16 QA head, draft
PR #11, suite 643/643). Glenn go-ahead naming the flagged
seam-host step received verbatim ("Go ahead despite flag:
proceed seam-host e6bba6b … — Round 17"). Clean-room Route B:
no Doom source consulted, no WAD/music/pack payload in git,
no BYO/import/SAF.

## Lane integrated

- **Lane01 seam-host wiring** (builder patch, 932 lines,
  3 files, +841/−6): new pure `SeamHost.kt` host layer +
  `EngineHost.kt` production wiring + 6 new tests.
  - `SeamHost.prepare` grafts fail-closed: graft `Ok` →
    `GRAFTED` session over the grafted lump with corridors +
    automap binding; graft `Denied` or exception →
    `HOST_DRIVEN_FALLBACK` over the input bake untouched
    (same instance), denial reasons kept verbatim.
    `prepareBaked` denies whole on missing origin maps / bake
    denial (no silent single-map fallback).
  - Per-tic `onPlayerAt` events (deterministic, idempotent):
    seam approached / corridor entered / origin entered
    (key reset + checkpoint only on first entry via a seam
    whose rules say so; spawn/backtracking never reset keys)
    / host-driven crossing (fallback proximity ≤48u,
    armed once per approach, arrival credits seam once;
    stale pending crossings cleared). Explicit
    `crossHostDriven` use-key path validated fail-closed.
  - `EngineHost.prepareStitchCluster` runs at pack install
    (boot + MegaDooM selection share the path); pack without
    E1M1+E1M2+E1M3 → no session, install never blocked.
    Status line reports grafted vs host-driven fallback.
    `startStitchCluster(seed)` is the explicit host entry;
    per-tic seam events apply only while the session lump is
    running (fallback teleport, key reset, checkpoint
    surfaced — checkpoint saving stays an explicit host
    action). Automap binding attaches only for the session
    lump, detaches otherwise / on `installWad`.

## Verified at integration

- JVM suite **649/649** (643 base + 6 new SeamHost tests),
  counts derived `review_packet.py counts` base `e6bba6b` →
  integration head: @Test 643 → 649, production_sources
  63 → 64.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
  Python bake verifier (`scripts/megadoom_catalog.py`)
  duplicate-key last-wins follow-up still open (fail-closed:
  device stricter than bake).
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands;
  no playsim/sim/renderer/save files in diff. Corpus
  **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- **Real-pack acceptance UNTESTED**: whether the real
  E1M1→E1M2 / E1M2→E1M3 authored exits satisfy the graft
  gates is unknown until a laptop bake of the personal pack
  runs `prepareStitchCluster` and reports GRAFTED vs
  fallback + reasons. Fallback is the proven path either way.
- **Device UNTESTED**: `startStitchCluster` has no
  menu/campaign caller yet; no BLU B160V / Moto G run.
  Cluster-exit campaign advance (cluster spans 3 campaign
  maps, shell advance is position-based) is not settled.
  CI `android-compile` is compile evidence only.
- MaskState SNSV persistence, thinker dormancy, sky/music
  crossfade remain host/save duties, unchanged.

## Rollback

Revert the R17 integration commit: seam host layer +
EngineHost wiring + tests + docs only; no save-format,
playsim, bake-format, or campaign change. Single-map play is
unchanged without a session.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
