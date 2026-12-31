# UltraDooM / Sovereign Nodes Engine — Round 50 integration

Date: 2026-12-22 (CST). Base `c0b69b5` (R49 head, draft
PR #11, JVM 837 via CI, Python 201 subcase-count /
98 scripts methods, CI 8/8, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, k=0,
corpus 0/8 demo-sync PARKED not closed, D5 FULL 10823
parked, anchor `5eefbb22…`). Feat `2872f9e`. This lands
the E4 guards lane (originated R48, flag-excluded then,
reviewer PASS-with-findings before integration): E4 was
the last chapter not structure-re-derived at check.
No WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. Schema stays `/8`. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. Census
NOT re-measured — GREEN0/YA111/RED117 denials767
stands. PR #11 merge remains Glenn's call — not merged.

## E4 chapter-structure guard

- `_check_chapter_structure(out, index, "E4")` added in
  `scripts/auto_stitch.py` cmd_check: **all 11/11
  chapters now re-derived at check** (E1/E2/E3/E4/NRFTL/
  DOOM2/PLUTONIA/TNT/RUST/E5/E6).
- E4 = 9 maps E4M1..E4M9, OP05 (E4M1-E4M5) + OP06
  (E4M6-E4M9), E4M8 finale, E4M9 secret role, from
  existing plan data. `SECRET_LEGS` omits E4, so
  E4M8>E4M9 stays `secret-host-unverified` — no secret
  leg/host/return/boss/Master branch invented, exactly
  like E3/E5/E6. Secret leg stays virtual.
- Relabelled boss-exit/unverified-secret/boundary/
  chapter seam, invented/deleted seam, E4M9 role flip,
  placement flip, or negative/bool numeric now fails
  closed at check. Scripts only, compile path untouched,
  no Kotlin change; valid manifest byte-identical to base
  (reviewer-verified).
- Probes (attacker recomputes totals + rehashes):
  implementer 15/17 accepted at base -> 17/17 rejected
  post-patch; reviewer own 31 probes, 18 accepted at
  base -> 30/31 rejected. Reviewer PASS-with-findings,
  Python 206/206 independently rerun. One non-blocking
  pre-existing generic finding: `route_maps` intra-op
  order reorder still accepted, identically for E1/E5 —
  not an E4 regression; generic follow-up.

## Verification

- Python full suite integrator-run: **206/206**
  (scripts 103 + tools/qa 45 + tools/corpus-oracle 58;
  201 base + 5 E4 tests). Note R49 "201" was subcase
  counting; scripts methods 98 -> 103.
- QA D15: `docs/qa/runs/2026-12-22_swarm-r50.json`,
  one JSON per run, qa_validate strict run on it.
  QA `head` is the feat commit `2872f9e…` (a QA file
  cannot contain the hash of its own docs commit).
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 k=0 stands.
- Corpus 0/8, demo-sync parked not closed, NOT
  claimed; anchor `5eefbb22` unchanged; D5 FULL
  10823 parked.
- JVM suite unchanged (no Kotlin diff): 837 via CI
  stands, confirmed on pushed head checks.
- Device: R50 head device UNTESTED; earlier APK was
  installed/tested by Glenn and his 21 Dec screenshots
  (VOID AIRLOCK NOT GRAFTED) stand.

## Honest limits / Glenn calls

- Merged E1M1-E1M5 lump bake + hallway placements +
  mid-cluster secret-exit proof still owed (division of
  labor: merged-map geometry built separately, pushes
  nothing; Phoenix owns auto_stitch/routing/tests).
  Runtime still opening+rejoin sub-units until then.
- Real-pack census audit owed before any census
  movement is claimed.
- `route_maps` intra-op reorder generic follow-up.
- R45 reviewer flag still owed, no R45 PASS claimed;
  device-package flag untouched.
- PR #11 merge is Glenn's call — not merged.
- Rollback: revert feat `2872f9e` plus this docs/QA
  commit.
