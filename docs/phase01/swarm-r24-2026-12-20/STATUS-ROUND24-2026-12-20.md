# UltraDooM / Sovereign Nodes Engine — Round 24 integration

Date: 2026-12-20 (CST). Base `3c6a87e` (R23 QA head, draft
PR #11, JVM suite 684/684, Python 111/111). Clean-room Route B:
no Doom source consulted, no WAD/music/pack payload in git, no
BYO/import/SAF, no workflow edits.

Glenn's fresh go-ahead despite flags
`call_01a2948e562b70bd8ebb0659d8a96816` +
`call_01a2949d3896779dbd2fc1bff0618c21` covered this lane's
inventory/read/apply/test/verify/integrate/Drive/git/CI/prune.
No new execution-risk flag tripped at integration.

## Lane integrated

- **Lane01 Python verifier** (patch 10,339 B, sha256
  `a5ca357c3f494cd916e9010240841f81b7eb168e62658bc75531497f3d9a8679`,
  2 files, +187/−8; integration feat commit `a6e5b43`): the
  R21 lane02 patch, flag-excluded in R21/R22/R23, applied
  as-is at `3c6a87e` (`scripts/` unchanged since its R21 base).
  This closes the recorded Python bake-verifier duplicate-key
  last-wins follow-up for `scripts/megadoom_catalog.py`.
  - Both JSON parse sites (`verify_pack_dir` per-pack
    `pack-manifest.json`; `verify_assets`
    `megadoom-catalog.json` envelope + embedded manifests) now
    go through `_load_json(fh, what)` with
    `object_pairs_hook=_no_duplicate_keys`. The hook receives
    decoded keys, so a `\uXXXX`-escaped spelling (e.g.
    `"vers\u0069on"`) collides with its plain twin
    (`"version"`) and rejects, mirroring the Kotlin catalog
    parser's R15 escape-aware duplicate-envelope rejection.
  - The hook applies to every object at every nesting level:
    catalog envelope, pack entry, embedded/on-disk manifest,
    and file-entry duplicates all reject strict (even
    same-value duplicates); never last-wins. A single escaped
    key still parses. Malformed-JSON error wording preserved;
    duplicates raise `Fail: <what>: duplicate JSON key
    '<key>'`. No validation weakened.
  - `scripts/test_megadoom_catalog.py`: `DuplicateKeyTest`,
    6 new test methods (manifest plain/escaped both orders,
    nested `files[]` plain+escaped, single escaped key parses
    at manifest + envelope levels, envelope duplicates
    plain+plain/plain+escaped/escaped+plain, catalog nested
    pack-entry + embedded-manifest duplicates).

## Verified at integration

- Python **117/117** (corpus-oracle 58 + QA 43 + scripts 16),
  integrator run in the shared clone after applying the patch
  to pristine `3c6a87e` (`git apply --check` clean,
  `git diff --check` clean). Lane also verified hostile
  probes (plain/escaped/deep-nested duplicates reject, single
  escaped key parses, malformed wording preserved) and
  pristine-apply in a fresh clone.
- JVM suite **684/684 stands, not re-run locally this round**:
  no Kotlin touched (counts derived `review_packet.py counts`
  base `3c6a87e` -> feat head `a6e5b43`: @Test 684 -> 684,
  production_sources 65 -> 65); local `./gradlew test` could
  not fetch the Gradle distribution (SSL failure on wrapper
  download), so JVM evidence this round is CI `jvm-suite` on
  the final head.
- `qa_validate` on `docs/qa/runs` after this filing: see QA
  record / CI `python-tools`.
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands
  by construction (no playsim/sim/save files in the diff);
  anchor replay itself **not re-run** this round. Corpus
  **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- **Real-pack bake / device UNTESTED**: synthetic fixtures
  only; no BLU B160V / Moto G run. Android compile is CI
  evidence only.
- **Scope**: strict duplicate rejection covers
  `scripts/megadoom_catalog.py` only. Other Python JSON
  parsing (`tools/qa/*`, `tools/corpus-oracle/*`) remains
  last-wins — follow-up lane if wanted.
- Python is now stricter than Kotlin inside the manifest
  (Kotlin resolves nested-manifest duplicates last-wins;
  verifier rejects). Fail-closed direction for bake output;
  closing the hand-edited-catalog boot path is a Kotlin lane,
  not done here.
- Carried R23 limits unchanged: menu status strip 3-line cap
  (4th cluster line log/debug-HUD only), pre-existing
  `CampaignMaps.secretExitTarget` vs stitch-plan
  E2M5-secret-host inconsistency (Glenn call, not changed).

## Rollback

Revert the R24 feat commit `a6e5b43` plus this docs/QA commit:
Python verifier returns to duplicate-key last-wins (111/111);
no save-format, playsim, bake-format, or Kotlin change to
unwind.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
