# UltraDooM / Sovereign Nodes Engine — Round 31 partial integration

Date: 2026-12-20 (CST). Base `451460e` (R30 head, draft
PR #11, JVM 761/761, Python 142/142, CI 8/8, corpus 0/8,
D5 FULL 10823 parked, anchor `5eefbb22…`). Partial round:
lane03 RED classifier only. Lane01/02 flag-excluded and
untouched — new execution-risk flags
`call_01a29612a67e7170819a070a5137891f` and
`call_01a296127d3a746599866049cbc56cf2` recorded; no
retry, no route-around, their work not integrated here.
Clean-room Route B, no WAD/music/pack payload in git, no
BYO, no workflow edits, no DNA headers. Demo-sync parked,
not closed — not claimed. PR #11 merge remains Glenn's
call.

Lane patch `lane03-red-r31.patch` (48,942 B, sha256
`a59506ddbeb22e7e963cdd15e7a3669dea512ec30556bd982f0320f56401216f`,
8 files +545/-121) applied clean; feat commit `d523405`.
Integrator independent review: fail-closed shapes hold,
multi-segment airlock-at-best, GREEN true-graft-only, no
exhaustive `AssemblyGrouping` use outside engine-core, no
payload/BYO/workflow diff.

## What landed — RED classifier extension

- CONTIGUOUS_CHAIN (new): whole endpoint-connected
  component, same special/kind, same front sector (backs
  may differ, one-sided included), simple open path
  turning ≥1 corner; branch/spur/crossing/gap/differing
  front prove nothing.
- CLOSED_PERIMETER generalised: same front sector, backs
  may differ per side (was same front/back pair).
- COLLINEAR_CONTIGUOUS generalised: one sector common to
  the whole wall — shared back/fronts differ (R30) or
  shared front/backs differ (R31); a pairwise chain with
  neither common front nor common real back falls back to
  distinct assemblies, no guessed split point.
- Airlock gating unchanged: every front/back sector
  secret- and headroom-checked, hard-virtual never,
  distinct assemblies still need explicit spec choice.
- Python mirror, auto-stitch schema /4: `contiguous-chain`
  grouping (inconsistent claim fails closed to host/RED,
  never GREEN); S-SCORE no longer pre-empts a
  census-proven airlock (score gates the graft, not the
  host-assisted crossing); cluster caps still split
  YELLOW-AIRLOCK back to RED; `red_groups` RED-by-rule
  grouping in denial-report.json/.md, verified by `check`
  against the manifests.

## RED decomposition (lane03, official aggregate + exact)

Official re-census (R30 aggregate): 228 seams, GREEN 0 /
YELLOW 0 / YELLOW-AIRLOCK 48 / RED 180, 807 denials.
Exact decomposition: 113 structural RED (never convert:
H-MASTER 21, H-MASTER-RETURN 21, O-BOUNDARY 29,
H-BOSS-EXIT 11, H-SECRET 8, H-SECRET-RETURN 8,
H-CHAPTER 8, H-BRIDGE 6, H-SKIP 5,
A-SECRET-HOST-UNVERIFIED 4; counted under every rule
carried) + 67 mainline RED. Glenn-A forecast converts 48
of the 67 → RED 132, leaving 19 mainline RED (5 still
G-TRIGGER-COUNT-denied). R31 additionally converts only
seams whose sole blocker is a chain / common-front shape
or S-SCORE with proven airlock; official-pack count
UNVERIFIED until official re-census/smoke (census file
outside git, producer must emit `contiguous-chain`
grouping/segments). No GREEN invented: conversions are
YELLOW-AIRLOCK / VOID_AIRLOCK labelled, denials retained.

## Verified

- Python integrator-run **144/144** (scripts 43 + tools/qa
  43 + tools/corpus-oracle 58; R30 142 + 2 new).
- Auto-stitch default GREEN 0 / YELLOW 115 /
  YELLOW-AIRLOCK 0 / RED 113, 696 denials, `check` PASS
  (integrator-run via scripts suite).
- JVM suite **762/762** CI-verified on feat head
  `d523405` (engine-core 689 + engine-vanilla 35 +
  engine-ext 8 + tools-wad 30, 0 skipped/failures/errors,
  from CI test-results artifact; no local JDK on VM).
  Lane engine-core 689/689 (+1 new grouping test,
  SeamAirlockTest 14/14) matches.
- Official census/smoke NOT re-run this partial round
  (lane01/02 flag-excluded; census outside git).

## Limits / Glenn calls

- Lane01/02 flags above: fresh named go-ahead owed before
  either lane's work is touched.
- Device UNTESTED at R31 head; airlock walk + HUD
  screenshot owed (earlier APK tested).
- True graft still denied real packs; GREEN unproven.
- Official re-census with schema /4 + `red_groups` owed
  to measure actual RED→airlock conversion.
- PR #11 merge Glenn's call.
