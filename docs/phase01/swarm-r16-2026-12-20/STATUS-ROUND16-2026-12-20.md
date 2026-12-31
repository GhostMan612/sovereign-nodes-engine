# UltraDooM / Sovereign Nodes Engine — Round 16 integration

Date: 2026-12-20 (CST). Base/head `cdb1409` (R15 docs head,
draft PR #11, suite 643/643). Docs/QA truth fixes only — no
code change, suite unchanged. Clean-room Route B: no Doom
source consulted, no WAD/music/pack payload in git, no
BYO/import/SAF.

## Lanes

- **Lane01 seam-host FLAG-STOPPED, excluded untouched**
  (`call_01a292b1d2a4713b9619f4dcc347c347`, clone/checkout exec):
  not read, not processed, no seam wiring this round. Seam
  corridor host wiring + real-pack bake/graft acceptance remain
  **UNWIRED/UNTESTED** (carried R14/R15). Resume wording: seam
  host wiring resumes only on Glenn's fresh go-ahead naming
  that specific flagged step; a general keep-going is not
  approval.
- **Lane02 CI + docs audit integrated as docs fixes**: push CI
  run 50602545544 failed only `android-compile` on Maven
  Central 429 (not a code error; same job passed in the
  pull_request run on the same head). Plain failed-jobs rerun
  attempt 2 **SUCCESS** — 429 cleared, PR #11 MERGEABLE/CLEAN,
  8/8 checks pass at exact head `cdb1409`, still draft.
  Docs gaps fixed in README/START-HERE/`docs/qa/README.md`:
  seam-host-unwired and Python-verifier last-wins follow-up now
  stated in top-level current-state blocks, current base/head
  `cdb1409` named, stale round11/"current" QA template label
  and R9–R11 Python-counts label corrected. PR #11 body
  refreshed to truthful R16 state (still draft, no merge).

## Verified at integration

- JVM suite **643/643 unchanged** (docs-only round; counts
  derived `review_packet.py counts` base `cdb1409` → head
  `cdb1409`: @Test 643 → 643, production_sources 63 → 63).
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
  Python bake verifier (`scripts/megadoom_catalog.py`)
  duplicate-key `json.load` last-wins follow-up still open —
  direction fail-closed (device stricter than bake).
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands.
  Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823
  parked**. Device **UNTESTED** (laptop bake → BLU B160V →
  Moto G 2025 owed); CI `android-compile` is compile evidence
  only.

## Rollback

Full rollback = revert BOTH R16 commits (`d03e8fd` docs/status
+ `e6bba6b` QA record): documentation/QA records only, no
code, save-format, playsim, or bake-format change.
(Rollback wording corrected R18.)

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
