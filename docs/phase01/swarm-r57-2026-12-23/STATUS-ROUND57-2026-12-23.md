# UltraDooM / Sovereign Nodes Engine — Round 57 integration

Date: 2026-12-23 (CST). Base `4312ba8` (R56 docs,
draft PR #11). Feat `249538e`. Glenn yes in chat:
integrate return-walk patch + move guard out of wall.
Census NOT re-measured — GREEN0/YA111/RED117 stands,
corpus 0/8 parked. No WAD/built map/pictures in git.
PR #11 merge remains Glenn's call — not merged.

## What landed
- Test-player walk fix (Claude patch, applied clean):
  `Join.entryLine` read from facts `entry_line`;
  Walk excludes entry lines from way-forward goals
  (106 open-stay entry line is the way back, not a
  goal). Two-way joins (R55) had made walk backtrack
  E1M5->E1M4 and give up at a lift.
- Guard move: E2M3-E2M4 join shotgun guy (type 9)
  800,-6976 -> 784,-7008 in `scripts/plans/op2b.json`.
  Old centre 22.6u from diagonal wall (r20, in wall);
  new 56.6u (36.6u clear), imp/shells clear.

## Verification (integrator-run, vault IWAD)
- Bake all three plans exact counts unchanged;
  verify_operation ok=true op1/op2a/op2b; eyes_audit
  clean exit 0 all three; Python scripts 139/139.
- Walks: E9M1 FINISHED 28880 tics (exact expected),
  E9M2 FINISHED 17036, E9M3 FINISHED 54751.
- Independent reviewer PASS: entry_line emitted for
  all 8 joins (all special 106), single Join call
  site, guard clearance, no other join monster in
  a wall. Non-gating: stale facts without entry_line
  would Stop cleanly (none exist).
- CI exact head: see QA json. Device UNTESTED.
