# UltraDooM / Sovereign Nodes Engine — Round 30 integration

Date: 2026-12-20 (CST). Base `c0002ab` (R29 head, draft
PR #11, JVM 756/756, Python 138/138, CI 8/8, corpus 0/8,
D5 FULL 10823 parked, anchor `5eefbb22…`). Glenn chose A:
group all 5 contiguous segments (E2M3>E2M4) and all 4
perimeter sides (E3M1>E3M2) as unified VOID_AIRLOCK
assemblies (9/9), same grouping rule for official-pack
re-census/smoke; push/sync + VM clean ordered. Clean-room
Route B, no WAD/music/pack payload in git, no BYO, no
workflow edits, no DNA headers. Demo-sync parked, not
closed — not claimed. PR #11 merge remains Glenn's call.

Lane patch `lane01-unified-airlock-r30.patch` (60,078 B,
sha256 `81a3ada6717be89df09b45c60597437fedc45f0b2c85a7834a5a7e8d29c22b6d`,
7 files +983/-65) applied clean; feat commit `d954d4b`.

## What landed — unified assemblies

- Collinear-contiguous segments join on same special/kind
  + same back sector, front sectors may differ only across
  a real shared back; one-sided differing fronts distinct.
- Closed perimeter: whole endpoint-connected component,
  same special + front/back pair, single simple cycle;
  open/spur/bowtie/duplicate/wrong-sector fail closed.
- Airlock gating checks every front/back sector; multi-
  segment never true-grafts, GREEN true-graft-only,
  hard-virtual never, no exit-gating bypass.
- Auto-stitch schema /3: grouping/segment census fields,
  multi-segment or unproven count -> G-TRIGGER-ASSEMBLY,
  never GREEN; check rejects GREEN multi-segment.

## Verified

- JVM integrator-run **761/761** (756+5), Python scripts
  41/41 integrator (lane full Python **142/142**).
- Freedoom smoke pass 68 / fail 0 / notPresent 128, all
  6 clusters VOID_AIRLOCK: **grafted 0/9, airlock 9/9,
  fallback 0/9** (was 0/7/2).
- Auto-stitch default GREEN 0 / YELLOW 115 /
  YELLOW-AIRLOCK 0 / RED 113, 696 denials, check PASS.

## Official-pack re-census (lane02, aggregate only)

- Auto-stitch 228 seams official census: GREEN 0 /
  YELLOW 0 / YELLOW-AIRLOCK 48 / RED 180, 807 denials.
  GREEN 0 real (east-edge trigger 2/115, west-entry 1/115,
  never same seam, y-overlap >=192 on 0/115).
- E3M1 perimeter applies exactly official (4x52 closed
  square same sector pair); E2M3 official has 1 trigger,
  already airlock-proven (5-segment shape Freedoom-only).
- Glenn-A forecast: YELLOW-AIRLOCK 48->96, RED 180->132,
  G-TRIGGER-COUNT 57->5, GREEN still 0. Forecast, not
  production proof.
- Official MapSmoke: pass 174 / fail 1 / notPresent 21;
  fail = RUST MAP13 XNOD extended nodes loader
  BadRecordSize (only XNOD map). Clusters grafted 0,
  airlock 5, fallback 1 (E3M1, pre-R30 code), bake-denied
  3: E2M2 tag 1044 escapes +1000 block, OP2-E2M1-E2M4
  never reaches corridor planning — new official-only
  finding, next lane. 21 Master branches absent vault run.

## Limits / Glenn calls

- Device UNTESTED at R30 head; airlock walk + HUD
  screenshot owed (earlier APK tested, graft-denied shot).
- True graft still denied real packs; GREEN unproven.
- Tag-block escape + XNOD loader = R31 candidates.
- PR #11 merge Glenn's call.
