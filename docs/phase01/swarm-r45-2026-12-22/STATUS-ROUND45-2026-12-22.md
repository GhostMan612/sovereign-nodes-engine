# UltraDooM / Sovereign Nodes Engine — Round 45 integration

Date: 2026-12-22 (CST). Base `23388c8` (R44 head, draft
PR #11, JVM 834/834, Python 167/167, CI 8/8, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
clusters 85, k=0, corpus 0/8 demo-sync PARKED not closed,
D5 FULL 10823 parked, anchor `5eefbb22…`). Feat
`1a6220d`. Glenn go-ahead: Plutonia + TNT guards
inventory/clone/checkout 23388c8/read/implement/test/
integrate/reviewer/Drive/git/CI/prune — Round 45;
flags `call_01a29cb4f3247562b71ce7dca0369bcf` and
`call_01a29cb4f4fe70358c3314e7b4611e2e` covered.
Two lanes integrated: Plutonia guards + TNT guards.
No WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers, no Kotlin touched. Schema stays
`/8`. GREEN true-graft-only; airlock NOT GRAFTED,
labelled. Census NOT re-measured — R38 GREEN0/YA111/
RED117 denials767 stands. PR #11 merge remains Glenn's
call — not merged.

## Lane PLUTONIA — PLUTONIA structure is not manifest-editable

In-repo plan data only, nothing invented: `Campaign.kt`
PLUTONIA "The Plutonia Experiment" = 32 maps between
NRFTL and TNT, Black Tower branch (`BLACKTWR.WAD`,
Sverre Andre Kvernmo) hosted MAP29; `CampaignProgress.kt`
secretLegs lists PLUTONIA explicitly — MAP15->MAP31->
MAP16 with nested MAP31->MAP32->MAP16, plus MAP15->MAP16
skip; MAP30 finale by the generic 32-map rule. No
invented secret leg/boss/cluster.

Gap fixed: manifest `check` re-derived NRFTL (R43) and
DOOM2 (R44) structure only; PLUTONIA written
kind/kinds/role/host/numerics were trusted. Lane probes
at base (compile, consistent tamper, re-hash incl. index
totals + denial report, check): all 11 PASSED (rc=0) —
relabelled secret/boss-exit/master seams mainline
GREEN/graft, secret/finale role flips, Black Tower host
flip MAP29->MAP31, negative/bool numerics, invented
MAP30>MAP31 seam, deleted MAP15>MAP16 skip. After the
patch all 11 fail closed (rc=1).

Fix: `cmd_check` now also calls the R43/R44-generalized
`_check_chapter_structure(out, index, "PLUTONIA")`,
re-deriving the Plutonia roster/seam skeleton (32 route
maps + Black Tower, OP18–OP22 placement) from
`compile_all()` and requiring exact match: lump/chapter/
index/role, branch name/author/host_chapter/host_map/
nested_in, exact seam set, seam id/operation/
dst_operation/kind/kinds/boundary, positive-int-or-null
linedefs/width/height, int-or-null non-negative trigger
numerics (bool rejected). `PlutoniaGuardsTest` +5.

## Lane TNT — TNT structure is not manifest-editable

In-repo plan data only, nothing invented: `Campaign.kt`
TNT = 32 maps between PLUTONIA and RUST, branches Titan
Manor (MANOR.WAD, Jim Flynn, host MAP20) and Trapped on
Titan (TTRAP.WAD, Jim Flynn, host MAP27);
`CampaignProgress.kt` secretLegs TNT — MAP15->MAP31->
MAP16 with nested MAP31->MAP32->MAP16, plus MAP15->MAP16
skip; MAP30 finale by the generic 32-map rule. No
invented secret leg/boss/cluster. Final-4 TNT seams
MAP04>MAP05, MAP20>MAP21, MAP26>MAP27 stay RED/host
(headroom) — asserted in tests, not converted.

Gap fixed: same trust gap as Plutonia for TNT. Lane
probes at base: 17 cases PASSED `check` (rc=0) under
naive re-hash and/or full totals+report-consistent
tampering — role flips, Titan Manor host flip, negative/
bool numerics, relabelled secret/boss-exit/master seams
mainline GREEN/graft, invented MAP30>MAP31 seam, deleted
MAP15>MAP16 skip. After the patch all 17 fail closed.

Fix: `cmd_check` now also calls
`_check_chapter_structure(out, index, "TNT")`, same
exact-match re-derivation (32 route maps + 2 branches,
OP23–OP27 placement). `TntGuardsTest` +5.

## Integration

Shared clone verified clean, local = remote =
`23388c8` before edits. Plutonia patch (13,233 B)
applied verbatim; TNT patch (12,504 B) merged via
`git apply --3way` — trivial textual conflict at the
`cmd_check` call site + docstring line resolved keeping
BOTH calls (PLUTONIA then TNT) and both comment blocks;
test classes appended cleanly (PlutoniaGuardsTest,
TntGuardsTest). Feat `1a6220d`: 2 files,
+488/−3, check-side only, no compile-side change, so
compiled manifests/census are structurally unchanged.

## Verification

- Python full suite integrator-run: **177/177**
  (scripts 76 + tools/qa 43 + tools/corpus-oracle 58;
  167 base + 10 new).
- QA D15: `docs/qa/runs/2026-12-22_swarm-r45.json`,
  one JSON per run, qa_validate run on it.
- JVM: no Kotlin touched; 834/834 stands from base,
  verified via CI 8/8 on the pushed head (integrator did
  not re-run JVM locally).
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 clusters85 k=0 stands; default-fixture
  compile totals unchanged (GREEN0/YELLOW115/RED113,
  228 seams, 696 denials — not the official census).
- Corpus 0/8, demo-sync parked not closed, NOT claimed;
  anchor `5eefbb22` unchanged; D5 FULL 10823 parked.
- Device: R45 head device UNTESTED; Glenn screenshots
  21 Dec VOID AIRLOCK NOT GRAFTED stands.

## Honest limits / Glenn calls

- Check-side structural guards only: bucket/geometry/
  headroom truth for mainline Plutonia/TNT seams still
  rests on census evidence + generic check rules; no
  real-pack census read or re-measured, no graft claimed.
- Chapters E1–E6 and RUST still lack chapter-structure
  re-derivation (NRFTL/DOOM2/PLUTONIA/TNT now covered).
- PR #11 merge is Glenn's call — not merged.
- Device airlock walk/HUD check at R45 head owed.
- Rollback: revert feat `1a6220d` plus this docs/QA
  commit.
