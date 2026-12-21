# UltraDooM / Sovereign Nodes Engine — Round 34 integration

Date: 2026-12-20 (CST). Base `b0f1a24` (R33 head, draft
PR #11, JVM 775/775, Python 144/144, corpus 0/8 demo-sync
PARKED not closed, D5 FULL 10823 parked, anchor
`5eefbb22…`). Glenn delegated defaults: five unchosen
assemblies + smoke. No WAD/music/pack payload in git, no
BYO, no workflow edits, no DNA headers. PR #11 merge
remains Glenn's call.

## Five unchosen assemblies — deterministic unified rule

R33 mainline RED included 5 unchosen distinct-assembly
seams. Census detail (official packs, aggregate only):

- NRFTL:MAP04>MAP05 — 4 assemblies / 8 segments, all
  special 52, 4/4 airlock gates pass.
- RUST:MAP07>MAP08 — 0 assemblies / 0 trigger lines. No
  exit linedef of any class; exit is sector special 11
  (damaging exit sector, E1M8-style). Engine gap: no
  exit-on-low-health sector path. Stays RED/host until a
  sector-trigger definition or explicit host designation.
- RUST:MAP12>MAP13 — 12 assemblies / 20 segments, 10/12
  pass; 2 singles fail front headroom <64 (48-63 band).
- RUST:MAP13>MAP14 — 4 single special-11 switches, 4/4
  pass, but cluster join 42,718 linedefs over assumed
  10,000 cap (C-LINEDEF-CAP) — stays RED.
- TNT:MAP26>MAP27 — 2 singles (52 pass, 11 fails
  headroom <64) — stays RED under strict all-gates.

Chosen default (deterministic, no nearest/longest, no
invented choice): **unified-all** — explicit choice of
ALL distinct assemblies as one trigger set. Every normal
exit on a seam leads to the same next map (authored
vanilla behaviour; secret exits stay excluded); airlock
fires on any segment; strict all-gates fail-closed;
multi-assembly never true-grafts, GREEN true-graft-only.

- Engine: `triggerAssemblyChoices == -1`
  (`StitchClusterSpec.ALL_ASSEMBLIES`); `planSeam` denies
  unified sets (G-TRIGGER-ASSEMBLY audit), `planAirlock`
  gates every segment/front/back of every assembly;
  invalid choices (<-1 or >=count) deny, now also on
  single-assembly seams. Opt-in only, no seam spec
  changed, no playsim/save diff. +3 tests.
- Auto-stitch schema /5: grouping `unified-all` requires
  choice + assemblies>1 + segments==trigger_count;
  inconsistent claims fail closed to host/RED. +1 test.

## Census producer defect + measured re-census

Producer (outside git) tested sector field [6]==9 for
secret; [6] is tag, special is [5]. Impact exactly one
seam: TNT:MAP05>MAP06 false negative (entry tag 9,
nothing special 9) — airlock_proven false->true.
Fixed in producer + unified-all mode, re-measured:

- **GREEN 0 / YELLOW 0 / YELLOW-AIRLOCK 97 / RED 131**,
  denials **773**, clusters **99** (was YA95/RED133/
  777/101). Conversion: NRFTL:MAP04>05 unified-all and
  TNT:MAP05>06 secret-fix; forecast exact. GREEN 0 real.
- Groupings: single 58, closed-perimeter 37,
  contiguous-chain 14, collinear-contiguous 1,
  unified-all 4, unchosen 1 (RUST:MAP07, no trigger).
- auto_stitch compile + check on census manifests PASS
  (196 maps / 30 operations / 228 seams).

## Smoke

Fresh clone, no flag tripped (R33 smoke flag
`call_01a29667184d772c85862fb04e8a9271` not re-read, no
go-ahead needed — ordinary run): Freedoom headless
MapSmoke **68 pass / 0 fail / 128 notPresent**, clusters
6/6 VOID_AIRLOCK. Official smoke not re-run (no repo
script); R32 **175/0/21** stands labelled.

## Verified

- JVM suite **778/778** lane-run (775+3), SeamAirlock
  17/17. Python scripts **44/44** integrator-run
  (43+1); full Python count in QA record.
- Anchor `5eefbb22…` unchanged, corpus 0/8 parked,
  FULL 10823 parked. CI verified after push (PR #11).

## Limits / Glenn calls

- Headroom >=64 gate holds RUST:MAP12, TNT:MAP26 + 4
  chosen seams RED (failures 48-63); relaxing is a gate
  policy change, not assumed.
- RUST:MAP07 sector-11 exit trigger definition owed.
- Assumed 10,000 linedef cap decides 11 seams incl.
  RUST:MAP13>14; measured bake limit owed.
- Device UNTESTED at R34 head; airlock walk + HUD owed.
- PR #11 merge Glenn's call.
