# UltraDooM / Sovereign Nodes Engine — Round 46 integration

Date: 2026-12-22 (CST). Base `600fc8a` (R45 head, draft
PR #11, JVM 834/834, Python 177/177, CI 8/8, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
clusters 85, k=0, corpus 0/8 demo-sync PARKED not closed,
D5 FULL 10823 parked, anchor `5eefbb22…`). Feat
`afacb1a`. Glenn go-ahead: "Go ahead despite flag
call_01a29cf0251671e79bbde0173b8546b2: R46 integrator
apply E1E3 + RUST patches inventory/read/test/STATUS/
QA/reviewer/Drive/git/CI/prune — Round 46". Two lanes
integrated: E1–E3 guards + RUST guards. No
WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers, no Kotlin touched. Schema stays
`/8`. GREEN true-graft-only; airlock NOT GRAFTED,
labelled. Census NOT re-measured — R38 GREEN0/YA111/
RED117 denials767 stands. PR #11 merge remains Glenn's
call — not merged.

## Lane E1–E3 — E1/E2/E3 structure is not manifest-editable

In-repo plan data only, nothing invented: E1/E2/E3 =
9 maps each spanning OP01–OP04, no Master branches
hosted; verified secret legs E1 E1M3->E1M9->E1M4
(+ E1M3->E1M4 skip) and E2 E2M5->E2M9->E2M6
(+ E2M5->E2M6 skip) per `SECRET_LEGS`/`secretLegs`.
**E3 has no verified secret leg in plan data**:
E3M8->E3M9 stays `secret-host-unverified`
(A-SECRET-HOST-UNVERIFIED); no host/return invented
for E3M9. Boss-exit E?M7->E?M8, finale E?M8, bridges
E1M8->E2M1 / E2M8->E3M1, chapter E3M8->E4M1
(+ E3M9->E4M1 boundary).

Gap fixed: manifest `check` re-derived NRFTL (R43),
DOOM2 (R44), PLUTONIA+TNT (R45) structure only; E1–E3
written kind/kinds/role/placement/numerics were
trusted. Lane probe at base (consistent re-hash incl.
index totals + denial report): all 10 PASSED `check`
(rc=0) — relabelled E1 secret / E2 boss-exit / E3
unverified-host / E1 bridge seams mainline GREEN,
invented E3 secret leg E3M6>E3M9, deleted E2 skip,
E2M9 role flip, negative/bool numerics, E3M9/E3M2
placement swap. After the patch all 10 fail closed
(rc=1).

Fix: `cmd_check` now also calls
`_check_chapter_structure(out, index, "E1"/"E2"/"E3")`
before NRFTL, same exact-match re-derivation.
`E1E3GuardsTest` +5.

## Lane RUST — RUST structure is not manifest-editable

In-repo plan data only, nothing invented: `Campaign.kt`
RUST "Legacy of Rust" = 16 maps, last chapter after
TNT, no Master branch hosted; `CampaignProgress.kt`
`secretLegs` omits RUST — fail-closed, no secret
leg/host invented. Finale MAP16 by the generic
`mapCount - 1` rule; no boss named in plan data, none
invented. OP28 MAP01-06 / OP29 MAP07-11 / OP30
MAP12-16; hard seams only TNT:MAP30>RUST:MAP01 bridge,
boundaries MAP06>MAP07 + MAP11>MAP12, boss-exit
MAP15>MAP16.

Gap fixed: same trust gap for RUST. Lane probe at
base: 13/14 consistent re-hash tampers accepted
(rc=0) — relabelled boss-exit/boundary seams GREEN,
invented secret seam, deleted boss-exit, role/host
flips, index/lump flip, negative/bool numerics; the
bridge relabel was already caught by the R45 TNT
guard. After the patch 0/14 accepted; valid manifest
still PASS.

Fix: `cmd_check` now also calls
`_check_chapter_structure(out, index, "RUST")` after
TNT, same exact-match re-derivation. `RustGuardsTest`
+5. Chapters E4/E5/E6 still lack chapter-structure
re-derivation (E1–E3, NRFTL, DOOM2, PLUTONIA, TNT,
RUST now covered).

## Integration

Shared clone verified clean, local = remote =
`600fc8a` before edits. E1–E3 patch (12,170 B,
sha256 71aff3ef…) applied verbatim; RUST patch
(13,365 B, 293 lines, sha256 a06617e3…) merged via
`git apply --3way` after staging — trivial conflict
at the helper docstring line resolved keeping both
lane mentions, both comment blocks and all calls
(E1, E2, E3, NRFTL, DOOM2, PLUTONIA, TNT, RUST);
the interleaved test-file conflict was resolved by
keeping `E1E3GuardsTest` verbatim and appending
`RustGuardsTest` verbatim before `__main__`. Feat
`afacb1a`: 2 files (`scripts/auto_stitch.py`,
`scripts/test_auto_stitch.py`), +500/−1, check-side
only, no compile-side change, so compiled
manifests/census are structurally unchanged.

## Verification

- Python full suite integrator-run: **187/187**
  (scripts 86 + tools/qa 43 + tools/corpus-oracle 58;
  177 base + 10 new).
- QA D15: `docs/qa/runs/2026-12-22_swarm-r46.json`,
  one JSON per run, qa_validate run on it.
- JVM: no Kotlin touched and no Java toolchain on
  this VM (integrator did not re-run JVM locally);
  834/834 stands from base, verified via CI 8/8 on
  the pushed head.
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 clusters85 k=0 stands; default-fixture
  compile totals unchanged (GREEN0/YELLOW115/RED113,
  228 seams, 696 denials — not the official census).
- Corpus 0/8, demo-sync parked not closed, NOT
  claimed; anchor `5eefbb22` unchanged; D5 FULL
  10823 parked.
- Device: R46 head device UNTESTED; an earlier APK
  was installed/tested by Glenn and his 21 Dec
  screenshots (VOID AIRLOCK NOT GRAFTED) stand —
  neither is flattened into a claim about this head.

## Honest limits / Glenn calls

- Check-side structural guards only: bucket/geometry/
  headroom truth for mainline E1–E3/RUST seams still
  rests on census evidence + generic check rules; no
  real-pack census read or re-measured, no graft
  claimed. E3 secret host and RUST secret structure
  stay unverified/fail-closed by design.
- Chapters E4/E5/E6 still lack chapter-structure
  re-derivation.
- PR #11 merge is Glenn's call — not merged.
- Device airlock walk/HUD check at R46 head owed.
- R45 reviewer flag
  `call_01a29cbdb7fa70fbb61f028bf75d22d1` still owed —
  no R45 reviewer PASS is claimed here.
- Device-package flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Rollback: revert feat `afacb1a` plus this docs/QA
  commit.
