# UltraDooM / Sovereign Nodes Engine — Status (Round 9, integrated)

Date: 2026-12-19 (CST). Base `952b38d` (R8 integration + QA record
on PR #11, suite 613/613, python QA 43/43, anchor `5eefbb22`,
corpus 0/8, D5 FULL 10823 parked, production_sources 60).
Clean-room Route B: no Doom source consulted, no WAD/music/pack
payload in git, no BYO/import/SAF. Integration head is named in
the QA record `docs/qa/runs/2026-12-19_swarm-r9.json` (follow-up
commit); PR #11 remains draft, merge is Glenn's call. Builder ≠
reviewer: independent review follows this integration.

Round 9 integrated ONLY lane03 corpus-oracle (patch applied
verbatim, 6 files). Lane02 Android is FLAG-STOPPED and excluded
untouched — not read, not implemented, no retry, no route-around
— queued for Glenn's fresh go-ahead naming the flagged step.

## Integrated

| Lane | Change | Evidence |
|---|---|---|
| lane03-corpus | Corpus-oracle strictness, fail-closed throughout: equivalence acceptance bound to the manifest declaration (exactly 11/11, candidate bytes+sha256 = declared pin, declared source embedded, placeholder acceptors and blank source/licence refuse, footer filename + header map bind); partial equivalence declarations refused (validator + schema `const 11`, 40-hex `candidate_git_blob`); crafted-WAD overlap audit (header/directory/lump ranges, candidate + IWAD map section); preflight stanza-aware apt parse (`Enabled: no`/deb-src-only never count, empty/unknown port sets never install-ready); oracle run/ingest evidence binding (exact version pin per port, binary must exist, manifest WAD keys only, entry/demo/dependency sha256 binding required on CLI ingest, mixed bound/unbound and wrong-demo/wrong-WAD refuse); validator entry-id pattern, unmodelled footer tokens and duplicate `-file` rejected; route-a requires full 10-lump map set, duplicate markers refuse | +14 `test_oracle_harness_r9.py`; corpus python 44 → **58/58**; manifest validate entries=8 gated=0 blocked=[freedoom2-demo3-map22] errors=0; plan items=7 errors=0 |

Corpus state preserved exactly: **0/8 gated**, MAP22
(`freedoom2-demo3-map22`) sole blocked entry, route-b equivalence
declaration `accepted: false`, denominator 8,
`corpus-manifest.example.json` unchanged, **demo-sync NOT
claimed**. Acceptance still requires a named human/integrator
decision; oracle install/run remains blocked on apt candidates
(preflight install_ready=false, nothing installed/executed).

## Excluded — flag-stopped, queued for Glenn go-ahead (NOT integrated)

| Lane | State |
|---|---|
| lane02-android | FLAG-STOPPED; excluded untouched, not read, no Android compile attempted by integrator (CI android-compile on integrated head is the compile evidence). Device UNTESTED |

## Integration gate (integrator-run on integrated tree)

- Prep grep (`review_packet.py prep`, base `952b38d`, lane03):
  0 changed constants, 0 removed literals, 0 flagged assertions.
- Full JVM suite (manual kotlinc 2.2.10 per-module + JUnit
  console, repo root): **613/613, 0 skipped, 0 failed**
  (unchanged — patch touches only `tools/corpus-oracle`
  Python/JSON/docs).
- Python (CI `python-tools` derivation): corpus-oracle **58/58**
  (was 44) + QA **43/43** + scripts **10/10** = **111/111 total**
  (was 97). `qa_validate --runs-dir docs/qa/runs --git-dir .`
  result in QA record.
- Anchor Freedoom1 E1M1 `e1m1-complete.txt` walk: tic 1244,
  HP 100, kills 5/17, levelComplete, stateSha256
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match=true. Corpus 0/8, demo-sync NOT claimed.
  D5 10823 parked.
- QA numeric fields derived via `review_packet.py counts`
  (base `952b38d` → integration head), not hand-counted;
  production_sources 60 → 60, @Test 613 → 613. Packet generate
  must print `qa-numeric-crosscheck 0 mismatch(es)` and strict
  validate must pass — results in QA record / Drive logs.
- Android: no Android source touched; compile owed to CI
  android-compile job on integrated head. Device UNTESTED:
  laptop Freedoom bake → BLU B160V + Moto G acceptance owed.
- No BYO/WAD/music in diff (grep-verified at packet/QA filing).

## Known notes (from lane03 report, preserved)

- Legacy `ingest_oracle_runs()` library calls without binding
  still pass unless records carry (wrong) binding; CLI requires
  it. Deliberate compat; tighten once old run records are gone.
- Route-a rejects a genuine `map22fix.wad` whose MAP22 lacks the
  standard 10 lumps — intended fail-closed.
- Footer-token strictness may reject a future legit footer with
  extra flags until modelled — intended; modelling is a
  deliberate manifest change.

## Rollback

Revert integration commit. Python/JSON/docs only; no save-format,
seam, or engine behaviour change, so rollback has no data
consequence.
