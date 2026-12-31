# UltraDooM / Sovereign Nodes Engine — Round 12 integration

Date: 2026-12-20 (CST). Base `068b202` (R11 head, draft PR #11).
Glenn go-ahead despite flag `call_01a2922cb5ee7736bd77de6f0a802e2f`
covered this integration. Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF.

## Integrated

- **Lane01 stitch** (2 new files, +1037): real physical lump bake
  `StitchBake.kt` — `bakeOp1()` E1M1+E1M2+E1M3 graft, E1M9 secret
  singleton, E1M4+E1M5 graft; shelf-pack, tag renumber +1000/origin,
  merged BSP, BLOCKMAP/REJECT rebuild, internal exits inert as
  `seamTriggerLines`, fail-closed denials. 11 synthetic tests.
- Honest limit: no seam-corridor geometry synthesised — crossing is
  host-driven at `seamTriggerLines` → destination entry point.
  Corridor graft + real-bake census + device are laptop legs.

## Excluded

Lane02 renderer errored (restart-drain, no patch). Lane04 MegaDooM
flag-stopped on clone/checkout, untouched. Both need Glenn go-ahead
naming the step to resume.

## Verified at integration

- JVM suite **629/629**, 0 skipped (engine-core 561 + engine-vanilla
  34 + engine-ext 8 + tools-wad 26; manual kotlinc 2.2.10 per-module
  + JUnit console). Base 618/618; +11 lane01 tests.
- Anchor unchanged: no playsim/engine-sim files in diff;
  `5eefbb22…` tic 1244 HP 100 kills 5/17 replay match stands.
- Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.
  Device **UNTESTED** (laptop bake → BLU B160V → Moto G owed).

## Rollback

Revert the R12 integration commit: removes two new files + docs;
no save-format or playsim change.

PR #11 merge remains Glenn's call after CI green + independent review.
