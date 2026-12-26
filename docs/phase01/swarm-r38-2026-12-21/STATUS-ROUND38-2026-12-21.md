# UltraDooM / Sovereign Nodes Engine — Round 38 integration

Date: 2026-12-21 (CST). Base `332becb` (R37 head, draft
PR #11, JVM 806/806, Python 152/152, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials forecast 763,
clusters 85, corpus 0/8 demo-sync PARKED not closed,
D5 FULL 10823 parked, anchor `5eefbb22…`). Feat
`a868911`. No WAD/music/pack payload in git, no BYO,
no workflow edits, no DNA headers. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. PR #11
merge remains Glenn's call — not merged. Flagged
device lane `call_01a299bf1a2c7737998fe18feac2888b`
NOT covered by this round, untouched; device airlock
walk/HUD at the R38 head still owed.

## Lane01 — producer emits pool minimum, census confirmed

Outside-git producer (reconstructed R34 + R36 state,
validated by exact aggregate reproduction) emits
`airlock_front_min_headroom`. Official re-census
(schema /7 step, aggregate only): **GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117**, clusters **85**,
denials **763** — R37 forecast confirmed exactly.
`A-AIRLOCK-HEADROOM` count 4, all RED; RED
decomposition 113 structural + 4 mainline; sub-56
minima 4, missing (-1) 0. Correction: the 4 minima
are below 56, not all in 48–55 (band claim fixed in
docs/code comments). Producer synthetic tests 10/10
at lane stage.

## Lane02 — final-4 split gate: synthesized ceiling + reachability

The conflated every-sector ≥56 gate split into its
two facts. (1) Airlock interior: void ceiling
synthesized to inherited floor + `minClearance`
(≥56), int16-capped, void sector only — authored
sectors/openings/pegging/sound unchanged, floor/flats/
light inherited, bake note records the raise, still
NOT GRAFTED. (2) Trigger reachability: per-trigger-
unit existence proof (one assembly = one unit, one
sector-11 sector = one unit; R34 every-assembly and
R35 sector gates preserved; secret/unresolvable still
per-sector). A unit with every sector below 56 proves
no standable trigger point; synthesized ceiling never
manufactures reachability; dynamic-sector motion
(door/lift/crusher) is spec only, not implemented, no
census boolean accepted (unknown field fails closed).
Glenn design decision still owed if conversion of an
all-low unit is ever wanted: authored-triggerability
assumption, funded dynamic proof, or permanent
RED/host.

Census mirror schema /7 → /8: new required
`airlock_trigger_min_unit_max_headroom` beside the
pool minimum (absent = missing geometry, schema-/7
producer fails closed; unit < pool minimum or -1
sentinel mismatch fails closed). Rule split:
`G-FRONT-HEADROOM` (pool min < 56 denies true graft,
retained in YELLOW-AIRLOCK denials) vs
`A-AIRLOCK-HEADROOM` (unit min-of-max < 56 denies
airlock, RED/host). `check` enforces both. +7 JVM
tests (`SeamAirlockCeilingTest`), +2 Python tests.
True-graft `planSeam` untouched.

## Integration — producer unit fact + official re-census

AUTO-STITCH overlap resolved to measured truth (lane01
measured schema-/7 paragraph + lane02 schema-/8 gate
text; forecast replaced). Lane01 producer extended at
integration to emit the schema-/8 unit fact (distinct
assemblies stay distinct units under unified-all;
sector-11 sectors own units; unresolvable unit
contributes -1) and `airlock_proven` mirrors the R38
per-unit gate + synthesized-ceiling int16 cap.
Producer synthetic tests **18/18** (10 lane01 + 8
unit-max). Producer + tests stay outside git (Drive
bundle), census aggregate only.

Official re-census (schema /8, producer run twice
byte-identical, compile + check PASS, 228 seams /
30 operations): **GREEN 0 / YELLOW 0 /
YELLOW-AIRLOCK 111 / RED 117**, clusters **85**,
denials **767**. Producer aggregate: 175 maps, 115
mainline seams, airlock_proven 111, sector-trigger
seams 2 (7 sectors), pool-min sub-56 **4**, unit
min-of-max sub-56 **4**, missing 0/0, min_clearance
56, cap 65535. `G-FRONT-HEADROOM` 4 +
`A-AIRLOCK-HEADROOM` 4, all on the final-4 mainline
RED; RED decomposition 113 structural + 4 mainline.
**k = 0 conversions**: every final-4 trigger unit is
all-low, so the synthesized ceiling converts none of
them — they stay RED/host, GREEN stays 0 measured,
airlock NOT GRAFTED. Default built-in census
unchanged: GREEN 0 / YELLOW 115 / YELLOW-AIRLOCK 0 /
RED 113, denials 696, compile + check PASS.

## Tests (integrator-run)

- JVM full suite **813/813** (806 base + 7 new;
  manual kotlinc 2.2.10 embeddable + JUnit console,
  `-Dsne.repoRoot` set).
- Python **154/154** (scripts 53 + qa 43 +
  corpus-oracle 58; was 152, +2 auto-stitch).
- Producer synthetic **18/18** (outside git).
- Official + default census compile + check PASS.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Device airlock walk/HUD at R38 head owed; flagged
  device lane `call_01a299bf1a2c7737998fe18feac2888b`
  untouched, needs Glenn's named go-ahead.
- Final-4 conversion beyond RED/host: dynamic-sector
  reachability proof / authored-triggerability
  assumption / permanent RED-host — Glenn design call.
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
