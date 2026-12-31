# UltraDooM / Sovereign Nodes Engine — Round 44 integration

Date: 2026-12-21 (CST). Base `d61631b` (R43 head, draft
PR #11, JVM 834/834, Python 162/162, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, clusters 85,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `a5d56bb`.
Glenn authorized verbatim: "Go ahead despite flags
call_01a29c10f9a870c5807f9ec89413dc41,
call_01a29c0edf777700a8827adb2e99d713: R44 integrator
apply Doom2 patch + Plutonia guards
inventory/clone/checkout d61631b/read/implement/test/
STATUS/QA/reviewer/Drive/git/CI/prune — Round 44".
One lane integrated: Doom II guards. Plutonia lane
FLAG-EXCLUDED: new flag
`call_01a29ca8279f703bbe6c863ab7b8ee04` on first
inventory — no clone/patch/report exists, not attempted;
resume needs Glenn's fresh go-ahead naming that flag.
Flagged device-package lane
`call_01a299bf1a2c7737998fe18feac2888b` still untouched,
not covered by this go-ahead. No WAD/music/pack payload
in git, no BYO, no workflow edits, no DNA headers, no
Kotlin touched. GREEN true-graft-only; airlock NOT
GRAFTED, labelled. PR #11 merge remains Glenn's call —
not merged.

## Lane DOOM2 — DOOM2 structure is not manifest-editable

In-repo plan data only, nothing invented: `Campaign.kt`
DOOM2 = 32 maps between E6 and NRFTL, 16 Master branches
hosted MAP02..MAP29; `CampaignProgress.kt` secretLegs
DOOM2 = MAP15->MAP31->MAP16 with nested
MAP31->MAP32->MAP16. `auto_stitch.py` mirrors both
(SECRET_LEGS `[(14,30,15),(30,31,15)]`, MAP30 finale,
MAP31/MAP32 secret roles, OP11–OP15 partition). No
invented secret leg/map/cluster/boss.

Gap fixed: compile already bucketed every DOOM2 hard
seam RED/host, but manifest `check` only re-derived
NRFTL structure (R43); DOOM2 written
kind/kinds/role/host/numerics were trusted. Lane probes
at base (compile, tamper, re-hash, check) all PASSED
(rc=0): (1) `SEAM:DOOM2:MAP15>DOOM2:MAP31` relabelled
mainline GREEN/graft with totals + denial report edited
to agree; (2) `DOOM2:MAP31` role secret->normal;
(3) `DOOM2:MAP22` linedefs=-5 and MAP22>MAP23
`sector_exit_triggers=true` (bool-as-int);
(4) invented `SEAM:DOOM2:MAP30>DOOM2:MAP31` secret seam
with totals + report edited to agree (229 seams).

Fix (patch 2 files +262/−45, schema stays /8, no Kotlin
touched): generalized R43 `_check_nerve_structure` to
`_check_chapter_structure(out, index, chapter)` in
`scripts/auto_stitch.py` (identical logic/error text,
chapter parameterized), called for both `NRFTL` (R43)
and `DOOM2` (R44). Check now re-derives the DOOM2
roster/seam skeleton (32 route maps + 16 branches,
OP11–OP15 placement) from `compile_all()` and requires
exact match: lump/chapter/index/role, branch
name/author/host, seam
id/kind/kinds/boundary/operation/dst_operation,
positive-int-or-null map numerics, int-or-null
non-negative seam trigger/segment counts (bool
rejected). All four probes now fail closed (rc=1) with
structure errors. New tests: `Doom2GuardsTest` 5
(Python), mirroring `NerveGuardsTest` — hard seams
(chapter/boundary/secret x2/secret-return x2/skip/
master/master-return/boss-exit/bridge) RED/host/
unjoined under perfect census geometry; MAP22>MAP23
mainline census-eligible GREEN only with proven
geometry, final-4 all-low-headroom shape (48/48)
RED/host `A-AIRLOCK-HEADROOM` despite `airlock_proven`;
invented census secret legs (MAP30>MAP31, MAP32>MAP17,
MAP01>MAP32) and MAP33 fail closed; tampered-manifest
relabelled secret/boss-exit, invented/deleted seam,
role/host/negative/bool all rejected by `check`.

## Census

Not re-measured (no producer/schema/bucket-rule
change). R38 schema/8 census stands: **GREEN 0 /
YELLOW 0 / YELLOW-AIRLOCK 111 / RED 117**, denials
**767**, clusters **85**, k=0. (Default-census manifest
totals 228 seams GREEN0/YELLOW115/RED113 are a
different, geometry-free fixture — not the official
census.)

## Tests (integrator-run)

- Python **167/167** (scripts 66 = 61 + 5 new
  `Doom2GuardsTest`, tools/qa 43, tools/corpus-oracle
  58).
- JVM suite **834/834** stands — no Kotlin touched, so
  JVM verified via CI on the pushed head, not re-run
  locally by the integrator.
- `qa_validate` on `docs/qa/runs` after this filing:
  see QA JSON.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Plutonia lane flag `call_01a29ca8279f703bbe6c863ab7b8ee04`
  flag-excluded, untouched, no clone/patch/report;
  resume needs Glenn's fresh go-ahead naming it;
  device-package flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Device/real-WAD check owed at R44 head (airlock
  walk/HUD), device UNTESTED R44 head (an earlier APK
  was installed/tested by Glenn — not flattened).
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
