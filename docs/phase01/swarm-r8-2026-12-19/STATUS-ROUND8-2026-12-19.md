# UltraDooM / Sovereign Nodes Engine — Status (Round 8, integrated)

Date: 2026-12-19 (CST). Base `adcb38f` (R7 integration + QA record
on PR #11, suite 602/602, anchor `5eefbb22`, corpus 0/8, D5 FULL
10823 parked). Clean-room Route B: no Doom source consulted, no
WAD/music/pack payload in git, no BYO/import/SAF. Integration head
is named in the QA record `docs/qa/runs/2026-12-19_swarm-r8.json`
(follow-up commit); PR #11 remains draft, merge is Glenn's call.
Builder ≠ reviewer: independent review follows this integration.

Round 8 integrated ONLY lane07 Director + lane09 QA (Glenn go-ahead
19 Dec 20:01 CST naming the R7-flagged Director patch-verify, QA
production_sources fix-forward). Lane02 Android + lane03 corpus
flag-stopped AGAIN in R8 and are excluded whole — untouched, no
retry, no route-around, clones not processed — queued for Glenn's
fresh go-ahead naming each flagged step.

## Integrated

| Lane | Change | Evidence |
|---|---|---|
| lane07-director | Director carry consumption (exit ledger 25% unspent cap 100 → shell/seam codec v3/v4 → zone-arm budget, frozen in recorded snapshot, replay never re-adds; dzs0 pre-arm / dzs1 19-line carry records fail-closed; Q5 director-inert strip/reject preserved, SNSV stays v15) + Sovereign species (editor 3100..3199) OUT of campaign wave pool via shared `directorWaveEligible()` (genealogy/authored elites unaffected; Q32 Glenn/playtest call, one-predicate reversible) | +11 `DirectorCarrySpeciesTest`; lane suite 613/613; anchor unchanged |
| lane09-qa | QA numeric-claim cross-check in `review_packet.py` (`qa_numeric_crosscheck`: production_sources/suite/suite_base/corpus/review_packet vs computed sections, missing core claims strict-fail) + `counts` subcommand deriving QA fields from git + R8 QA template + docs. Fixes R7 review MINOR: filed R7 QA `production_sources: 59` was wrong, computed **60** (58 at a6381a4 → 60 at db9cc79: BoomLumps.kt + SvulBoomProof.kt); R7 JSON not rewritten (historical), validator now fails on it | python QA 43/43 (was 39); R7 replay strict-fails on 59, corrected-60 clears |

## Excluded — flagged again in R8, queued for Glenn go-ahead (NOT integrated)

| Lane | State |
|---|---|
| lane02-android | Flag-stopped again in R8; excluded untouched, clone not processed, no Android compile attempted by integrator (CI android-compile on integrated head is the compile evidence). Device UNTESTED |
| lane03-corpus | Flag-stopped again in R8; excluded untouched, clone not processed. Corpus stays 0/8, demo-sync NOT claimed |

In the review packet the excluded lanes are declared
`--separate-lane` (hashed and listed, coverage-exempt) and named
here and in the QA record as flagged-excluded — separate in the
packet means excluded-this-round, not own-track success.

## Integration gate (integrator-run on integrated tree)

- Full JVM suite (manual kotlinc 2.2.10 + JUnit console, repo
  root): **613/613, 0 skipped, 0 failed** (602 base + 11 lane07).
- Python QA: **43/43 OK**; `qa_validate --runs-dir docs/qa/runs`
  0 errors / 9 legacy warnings.
- Anchor Freedoom1 E1M1 `e1m1-complete.txt` walk: tic 1244,
  HP 100, kills 5/17, levelComplete, stateSha256
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match=true, log byte-identical to lane07 anchor.log.
  Corpus 0/8, demo-sync NOT claimed. D5 10823 parked.
- QA numeric fields derived via `review_packet.py counts`
  (base adcb38f → integration head), not hand-counted; packet
  generate must print `qa-numeric-crosscheck 0 mismatch(es)` and
  strict validate (all 4 R8 lanes) must pass — results in QA
  record / Drive integrator logs.
- Android: EngineHost.kt parameter plumbing only; compile owed to
  CI android-compile job on integrated head. Device UNTESTED:
  laptop Freedoom bake → BLU B160V + Moto G acceptance owed.
- No BYO/WAD/music in diff (grep-verified at packet/QA filing).

## Rollback

Revert integration commit. Saves/seam blobs written after
integration with carry records (dzs0/19-line, seam v3/v4) fail
closed typed in a rolled-back build; pre-existing saves unaffected.
