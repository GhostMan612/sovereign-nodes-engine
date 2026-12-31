# UltraDooM / Sovereign Nodes Engine — Round 55 integration

Date: 2026-12-23 (CST). Base `cd20773` (R53 head, draft
PR #11, JVM 868 via CI, Python 233/233, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked). Feat `8437e63`. Glenn device report:
soft-lock backtracking E1M2->E1M1 through the join —
wall closed behind him, no way back to E1M2. Fix
authorized by the report; Glenn add same round: join
rooms/corridors a little darker + monsters + items,
full rooms not empty connectors, difficulty-scaled,
no wake-early. No WAD/built map/pictures in git, no
BYO, no workflow edits. Census NOT re-measured —
GREEN0/YA111/RED117 denials767 stands. PR #11 merge
remains Glenn's call — not merged. R54 test player
stacked on this feat (`c7ed7b7` + docs `df627af`).

## Root cause (all 8 joins audited, E9M1/E9M2/E9M3)

Joins were one-way by design: walk-over trips special
107 (WR door close-stay) shut the outer/inner door
behind the player, and the entry threshold line also
carried 107 closing the entry (or outer, door-to-door
joins) door. Backtracking through a still-open door
re-crossed the trips in reverse and sealed the player
on the wrong side with no reopen trigger. Audit of
baked E9M1/E9M2/E9M3 before fix: every join carried
107 actions on its tags (E1M1-E1M2 outer+entry,
E1M2-E1M3 inner+entry, E1M3-E1M4 outer+entry,
E1M4-E1M5 outer, E1M6-E1M7 outer+entry, E2M1-E2M2 /
E2M2-E2M3 / E2M3-E2M4 outer).

## Fix: joins are two-way, nothing shuts behind

- Entry threshold special 107 -> 106 (WR blaze door
  open-stay) in `build_operation.py`; plan key
  `to.shuts` renamed `to.opens`.
- All four 107 plan trips -> 106 open-stay, wording
  updated. Switch 115 and trips 106 are repeatable
  open-stay, so once a join door opens it never
  closes; backtracking is always possible.
- Builder refuses a 107 trip in a join plan
  (PlanError), regression test
  `test_join_never_shuts_behind_player`: no 107 on
  any join tag in a built map + plan asking for one
  refused. Line/sector counts unchanged.
- Bake proof outside repo from vault IWAD, all three
  plans: E9M1 4397 lines/790 sectors, E9M2 2345/427,
  E9M3 4101/673; `verify_operation.py` ok=true all
  three; join-tag actions only {115, 106}, zero 107.
  Built maps never in git.

## Join rooms dressed (Glenn add)

- Darker: join style/room light -32ish (default
  160->128, base/rock/small 176->144, lamps
  224->176, door sectors 255->208, door-to-door
  door sectors light 128). Minimum join light 128,
  lamp contrast retained, original map sectors
  untouched.
- Guards + items per join, monsters deaf (flag 8,
  no sound pre-wake through doors) and
  difficulty-scaled (zombie flags 15 all skills,
  imp 14 HMP+ / 12 in tight airlock, shotgunner
  12 UV+): E1M1-E1M2 computer room zombie/imp/
  shotgunner + shells/armor bonus; E1M2-E1M3
  airlock zombie/imp + stimpack/shells on ledge;
  E1M3-E1M4 room imp/shotgunner + medikit/shells;
  E1M4-E1M5 door-to-door: imp/shotgunner + shells
  just inside E1M5 entry; E1M6-E1M7 room
  zombie/imp + armor bonus; E2M1-E2M2 imp/zombie
  + shells inside E2M2 entry; E2M2-E2M3
  imp/shotgunner + medikit inside E2M3 entry;
  E2M3-E2M4 imp/shotgunner + shells inside E2M4
  entry. Placement validated against baked
  geometry: every added thing in exactly one
  sector, monster impassable-wall clearance >=23u
  (radius 20), none in a doorway, door lines
  NOMON+SOUNDBLOCK so guards cannot block doors.
  On easy, 4/8 joins have items only (reviewer
  note, not a defect).

## Verification

- Python: scripts **131/131** (130 + 1 regression),
  tools/qa 45/45, tools/corpus-oracle 58/58 —
  total **234/234** integrator-run.
- Independent reviewer PASS (builder != reviewer):
  independent bake audit all 8 joins, engine
  semantics 106/115 open-stay repeatable verified,
  placement/flags/lighting checked, 28 builder
  tests OK. Non-blocking follow-ups: builder guard
  covers trip-107 only (face/from.special/other
  close specials could still bake; current plans
  clean), no plan-level audit test for real plans.
- QA D15: `docs/qa/runs/2026-12-23_swarm-r55.json`,
  head = feat `8437e63`.
- Device retest owed by Glenn: backtrack
  E1M2->E1M1 (original soft-lock) and return,
  spot-check other joins reverse, guard wake and
  darker rooms on device. Head device-UNTESTED
  for this fix.
