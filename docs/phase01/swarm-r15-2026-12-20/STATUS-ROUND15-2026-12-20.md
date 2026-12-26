# UltraDooM / Sovereign Nodes Engine — Round 15 integration

Date: 2026-12-20 (CST). Base `859277d` (R14 head, draft PR #11,
suite 642/642). Integrated ONLY lane01 catalog; lane02 seam
flag-stopped and lane03 docs flag-excluded
(`call_01a29282f16171aba49c3f63a4695051`), both untouched, not
processed. Clean-room Route B: no Doom source consulted, no
WAD/music/pack payload in git, no BYO/import/SAF.

## Integrated

- **Lane01 catalog unicode-duplicate envelope keys**
  (`MegaDooM.kt` + test, feat `8d6a985`): the R13 strict-envelope
  duplicate-key counter was plain-text, so a `\uXXXX`-escaped twin
  (e.g. `"vers\u0069on":2,"version":1`) decoded to the same key in
  `JsonParser`/`json.load` (last-wins) yet counted once and parsed
  Ok — the verify-one-thing/boot-another ambiguity R13 meant to
  kill; a single legitimately escaped key counted 0 and
  false-rejected. New `envelopeKeyRegex` matches each envelope key
  letter plain or as its `\u00XX` escape (hex either case, closing
  quote anchors the whole key), so every spelling counts: one
  escaped key parses, a second occurrence in any spelling rejects.
  Counter logic, want-counts, and error strings unchanged. +1 test
  (7 escaped-duplicate cases + single-escaped-key acceptance).
  Not done, flagged follow-up: Python bake verifier
  (`scripts/megadoom_catalog.py`) still `json.load` last-wins —
  direction is fail-closed (device stricter than bake).

## Verified at integration

- JVM suite **643/643**, 0 skipped, measured on the shared clone
  (core+vanilla+ext 613 + tools-wad 30; manual kotlinc 2.2.10 +
  JUnit console, JDK 21). Base 642/642; +1 test — matches the
  642+1 expectation exactly. `review_packet.py counts`
  base `859277d` → head `8d6a985`: @Test 642 → 643,
  production_sources 63 → 63.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
- Anchor unchanged: no playsim/sim/renderer files in diff;
  `5eefbb22…` tic 1244 HP 100 kills 5/17 replay match stands
  (in-suite).
- Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823
  parked**. Device **UNTESTED** (laptop bake → BLU B160V →
  Moto G owed). Android compile: CI evidence only. Real baked
  catalog acceptance UNTESTED here (bake writes plain keys).

## Rollback

Revert the R15 feat commit `8d6a985`: escaped-duplicate catalogs
parse again as before; no save-format, playsim, or bake-format
change.

PR #11 merge remains Glenn's call after CI green + independent
review.
