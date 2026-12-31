# UltraDooM / Sovereign Nodes Engine — Round 35 integration

Date: 2026-12-21 (CST). Base `9f99c51` (R34 head, draft
PR #11, JVM 778/778, Python 145/145, census GREEN 0 /
YELLOW-AIRLOCK 97 / RED 131, denials 773, clusters 99,
corpus 0/8 demo-sync PARKED not closed, D5 FULL 10823
parked, anchor `5eefbb22…`). No WAD/music/pack payload in
git, no BYO, no workflow edits, no DNA headers. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. PR #11
merge remains Glenn's call — not merged.

## Lane01 — headroom gate 64 -> 56

`SeamCorridorOptions.minClearance` default and
`scripts/auto_stitch.py` `MIN_CLEARANCE` lowered 64 -> 56,
exactly `Simulator.PLAYER_HEIGHT`. Playsim rejects openings
strictly below 56 (`tryMove`, `lineBlocks`, bbox support);
at exactly 56 all pass, camera 41 + bob 8 = 49 < 56, no
mover/texture consumer needs 64. Options below 56 now deny
structurally (previously a caller could configure an
impassable airlock); stricter explicit values (e.g. 64)
still honoured. Every front sector of every assembly still
gated (R34 strict all-gates unchanged). Proof: ceiling
56/63 graft, 55 fails closed, real Simulator walks at 56
and is stuck at 55. +2 JVM, +1 Python tests.

## Lane02 — sector-special-11 trigger

RUST:MAP07>MAP08 exit is sector special 11 (0 exit
linedefs). Documented semantics implemented clean-room:
20 damage/32 tics, radsuit does not protect (invuln does),
health floors at 1, level ends health < 11 grounded.
Bake records `seamSectorExitTriggers` for origins with a
physical internal seam out (last/boss origin special 11 is
the genuine exit, unrecorded); seam planning resolves
sector-only and line+sector seams, any sector trigger
denies true graft (airlock at best), unified `-1` covers
both, explicit index choice denies. Host fires only inside
the sector at health 1..10 (unsupplied health never fires,
explicit shortcut never fires); EngineHost threads
`sectorExitSuppressed` + health at all cluster sites.
MapSmoke `NO_EXIT_LINE` no longer flags special-11-only
maps. +12 JVM tests.

## Lane03 — cap, EXCLUDED

Flag-stopped `call_01a2974202097563ab7e7191f0a28852`;
excluded untouched, not retried. Assumed 10,000 linedef
cap still decides its seams (incl. RUST:MAP13>14).

## Census — NOT re-measured R35

Official census stands at R34 measured GREEN 0 /
YELLOW-AIRLOCK 97 / RED 131, denials 773, clusters 99.
Conversion needs the outside-git census producer to mirror
headroom 64 -> 56 and emit sector-trigger facts, plus
auto-stitch schema accepting sector-trigger groupings
(current schema requires >=1 trigger line). Forecasts only,
labelled: headroom 0–6 seams RED -> YA (best YA103/RED125);
RUST:MAP07>MAP08 RED -> YA once producer+schema land.
Do not quote either as measured.

## Verified (integrator-run)

- JVM suite **792/792** (778 + 2 + 12; core 719, vanilla
  35, ext+tools 38), manual kotlinc + JUnit console,
  `-Dsne.repoRoot` set. app-android compile CI-evidence
  only (no Android SDK on VM).
- Python **146/146** (scripts 45 + qa 43 + corpus-oracle
  58).
- Anchor `5eefbb22…`: no anchor-path change (special-11
  only; E1M1 has none), suite replay/hash tests green;
  corpus 0/8 parked, FULL 10823 parked, demo-sync NOT
  claimed.
- Smoke not re-run R35; Freedoom 68/0/128 (R34) and
  official 175/0/21 (R32) stand labelled.
- CI verified after push on exact head (PR #11).

## Limits / Glenn calls

- Census producer mirror (56 + sector triggers) + schema
  owed before any census movement claim.
- Device UNTESTED at R35 head; airlock walk/HUD owed,
  incl. a 56–63 headroom airlock and sector-11 exit.
- Linedef cap measured bake limit owed (lane03 excluded).
- PR #11 merge Glenn's call.
