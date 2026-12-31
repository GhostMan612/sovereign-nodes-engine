# UltraDooM / Sovereign Nodes Engine — Round 14 integration

Date: 2026-12-20 (CST). Base `189f21f` (R13 head, draft PR #11,
suite 632/632). Integrated ONLY lane01 renderer + lane03 seam;
lane02 catalog + lane04 docs flag-excluded untouched, not
processed. Clean-room Route B: no Doom source consulted, no
WAD/music/pack payload in git, no BYO/import/SAF.

## Integrated

- **Lane01 renderer audit** (`Eyes.kt` LinedefAudit only, no
  renderer/playsim/golden change): (1) sky strip exemption now
  sky-to-sky only (BOTH ceilings/floors `F_SKY1`), matching the
  renderer — exactly-one-sky missing upper/lower strips flag
  again; (2) `SEALED_OPENING` coverage is the sampled interval
  under pegging + sidedef `yOffset`, so a tall opaque middle
  offset past either end no longer false-positives as sealed
  (no-graphics stays `SEALED_OPENING_UNVERIFIED`); (3) Boom
  translucent special 260 / render-copy `line.translucent`
  downgrades to info kind `TRANSLUCENT_OPENING`, never dropped
  (detail notes opaque under vanilla/strict). +3 tests.
- **Lane03 seam corridor graft** (`SeamCorridor.kt` new +
  additive `OriginPlacement` BSP ranges in `StitchBake.kt`):
  fail-closed, all-or-nothing post-bake step turning the
  host-driven stitch crossing into walkable geometry per
  internal physical seam — source portal cut into the recorded
  trigger line, destination portal cut only into a proven
  west-edge entry wall (secret sectors never cut), straight
  corridor sector spanning the void gap (floor-step/headroom
  gates), slab BSP re-joining origin subtrees verbatim,
  REJECT/BLOCKMAP/automap tags extended, `seamTriggerLines`
  moved onto the source portal so the host still owns key
  reset/checkpoint/origin entry. Any gate failure returns
  `Denied(reasons)` with the input bake untouched; host-driven
  crossing remains the fallback. +7 tests. Not yet wired into
  host crossing; real-pack bake+graft acceptance UNTESTED
  (synthetic fixtures only).

## Verified at integration

- JVM suite **642/642**, 0 skipped, measured (core+vanilla+ext
  612 + tools-wad 30; manual kotlinc 2.2.10 + JUnit console).
  Base 632/632; +10 tests (lane01 +3, lane03 +7) — matches the
  632+3+7 expectation exactly.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
- Anchor unchanged: no playsim/sim/renderer files in diff;
  `5eefbb22…` tic 1244 HP 100 kills 5/17 replay match stands
  (in-suite).
- Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823
  parked**. Device **UNTESTED** (laptop bake → BLU B160V →
  Moto G owed). Android compile: CI evidence only.

## Rollback

Revert the R14 feat commit `115f7f4`: audit kinds + corridor
graft revert; `StitchBake` behaviour otherwise unchanged; no
save-format or playsim change.

PR #11 merge remains Glenn's call after CI green + independent
review.
