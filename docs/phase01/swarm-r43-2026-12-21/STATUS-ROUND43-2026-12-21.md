# UltraDooM / Sovereign Nodes Engine — Round 43 integration

Date: 2026-12-21 (CST). Base `58fdfdc` (R42 head, draft
PR #11, JVM 833/833, Python 157/157, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, clusters 85,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `357e2d8`.
Glenn authorized: "Next — Round 43 swarms, you choose
defaults" (Doom II guards + NERVE guards). One lane
integrated: NERVE guards. Doom II lane FLAG-STOPPED at
setup clone/checkout, flag
`call_01a29bcada91736cbb7664cdd75b8460` — excluded,
untouched, no patch; resume needs Glenn's fresh
go-ahead naming that flag. Flagged device-package lane
`call_01a299bf1a2c7737998fe18feac2888b` still untouched.
No WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers, no playsim/save change (1 Kotlin
test only). GREEN true-graft-only; airlock NOT GRAFTED,
labelled. PR #11 merge remains Glenn's call — not merged.

## Lane NERVE — NRFTL structure is not manifest-editable

In-repo plan data only, nothing invented: NRFTL "No Rest
for the Living" is 9 maps (MAP01..MAP09, lump naming
assumed), story order DOOM2 → NRFTL → PLUTONIA; MAP09 is
the finale by the generic `normalFinaleIndex` rule (no
boss named in repo; MAP08→MAP09 is boss-exit by that rule
only); **no in-chapter secret leg** — `secretLegs` lists
only E1/E2/DOOM2/PLUTONIA/TNT and names NRFTL fail-closed
(secret-flagged exit advances as normal, never invents a
secret map); sole secret overlay is the Master pair hosted
at NRFTL LEVEL4 (Express Elevator to Hell, nested Bad
Dream, return MAP05). Hard seams stay RED/host/unjoined:
DOOM2:MAP30→NRFTL:MAP01 bridge, MAP04→Express master,
Express→Bad Dream master, Express/Bad Dream→MAP05
master-return, MAP05→MAP06 Operation boundary,
MAP08→MAP09 boss-exit, MAP09→PLUTONIA:MAP01 bridge.

Gap fixed: compile was already fail-closed, but manifest
`check` trusted the written `kind`/`kinds`/`role`. Probe
(pre-patch): a re-hashed manifest relabelling
`SEAM:NRFTL:MAP08>NRFTL:MAP09` as mainline/GREEN/graft,
with index totals and denial report edited to agree,
passed `check`. Same shape could delete the master seam,
invent a MAP04→MAP09 secret leg, or move the LEVEL4 host.

Fix (patch 4 files +392/−0, schema stays /8): new
`_check_nerve_structure()` in `scripts/auto_stitch.py`,
called once from `cmd_check` after hash verification,
re-derives the NRFTL roster/seam skeleton from
`compile_all()` and requires an exact manifest match —
map set (no invented MAP10/LEVEL9), lump/chapter/index/
role, branch host/nested fields, route-vs-branch placement
and Operation, exact seam set with kind/kinds/boundary/
operation/dst_operation, positive-int-or-null map census
numerics, int (bool excluded) non-negative trigger/segment
counts. Bucket/geometry claims stay with the generic
check. Scoped to NRFTL only: the generic relabel gap for
other chapters is not claimed fixed here (Doom II lane,
flag-excluded this round, may address its own). New tests:
`NerveGuardsTest` 5 (Python) + 1 Kotlin GameTest (secret
exit/return null for all 9 NRFTL maps, MAP09 finale →
Plutonia boundary either exit flag, Doom II finale →
NRFTL MAP01, LEVEL4 host secret→Express→return MAP05,
normal→MAP05). AUTO-STITCH.md paragraph appended.
Post-patch probe: relabelled boss-exit manifest `check`
exit 1. Default compile totals unchanged (196 maps, 228
seams); official census not re-measured.

## Census

Not re-measured (no producer/schema/bucket-rule
change). R38 schema/8 census stands: **GREEN 0 /
YELLOW 0 / YELLOW-AIRLOCK 111 / RED 117**, denials
**767**, clusters **85**, k=0.

## Tests (integrator-run)

- JVM full suite **834/834** (= 833 + 1 new GameTest;
  manual kotlinc-direct route, JDK
  `~/workspace/toolchains/jdk-21.0.13.1+2`, compiler
  embeddable 2.2.10, `-Dsne.repoRoot=<repo>`:
  engine-core+vanilla+ext 804/804, tools-wad 30/30,
  0 skipped).
- Python **162/162** (scripts 61 = 56 + 5 new
  `NerveGuardsTest`, tools/qa 43, tools/corpus-oracle 58).
- `qa_validate` on `docs/qa/runs` after this filing:
  see QA JSON.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Doom II lane flag `call_01a29bcada91736cbb7664cdd75b8460`
  untouched/excluded, resume needs Glenn's fresh go-ahead
  naming it; device-package flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Device/real-WAD check owed at R43 head (airlock
  walk/HUD), device UNTESTED R43 head.
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
