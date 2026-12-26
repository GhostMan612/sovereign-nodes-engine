# Round 66 — Operation 5 integrated (25 Dec 2026, Glenn yes)

- Glenn approved in chat: integrate Op5 E9M7 builder + host,
  push. Claude builder and test-player patches applied as
  supplied (`git apply --check` clean on `cc5f25e`, allowlists
  exact: scripts/ + tools/test-player/ only).
- **Two engine fixes deliberately NOT included**, pending
  Glenn/Claude: E4M6 bars after last Cyberdemon (until then
  E9M7 and single E4M6 stop right before the exit) and the
  crusher-kill error (also in E9M3/E2M4). No engine change
  beyond the host definition below.
- Host: E9M7/OPSEAM7 [E4M1..E4M6] registered in
  MergedOperationHost (chapter 3, map 0, 5193 lines).
  Secret 1145 (E4M2 line 674) -> E4M9 land 128,384 f270,
  snapshot vault, return E4M9 line 1622 -> E9M7 land
  320,352 f180 (E4M3 start). Normal 5020 -> E4M7.
  E3M8's step lands E4M1, which now enters E9M7.
  E4M7/E4M8/E4M9 stay singletons. Automap pieces
  5133/5134 + 5150/5151 draw with E4M3, 5171/5172 with
  E4M5. Host assertions folded into the existing Op3 host
  tests (routing/sectors/advance/tracker/OPSEAM7/
  fail-closed), JVM count stays 883.
- E4M5 pit: causeway across the blood at walkway height
  (E4M5 raised 160, E4M6 lowered 320 absorbs the 480),
  switch lifts far wall, cave to E4M6 start. No stair shaft.
- Builds (vault IWAD, outside repo): op5 5193 lines/907
  sectors/8483 segs/2980 nodes/blockmap 18817.
  verify_operation ok=true all seven lumps, shared={}.
  op1/op2a/op2b/op3a/op3b/op4 rebuilt with the changed
  builder byte-identical to pre-patch builds. Bake all
  seven: match=true, map=E9M1 wads=8 (op5 last).
  eyes_audit clean all seven plans. Lump specials:
  52 zero, 51 once, 11 once, 107 zero.
- Walks (today's engine, no pending fixes): E9M7 through
  all six maps, stops at E4M6's bars 82761 tics (expected);
  back 5/5 joins walked, exit not reached (bars), 200035
  tics. E4M9 singleton FINISHED 3806. E9M6 spot FINISHED
  49438, back BOTH WAYS 4/4 exit reached 54710.
- Python scripts 256/256. JVM 883/883 local (engine-core
  802, vanilla 43, ext 8, tools-wad 30). Reviewer PASS
  independent (patches byte-identical as supplied, host
  numbers vs work order, fail-closed, Python rerun).
  CI exact head verified after push.
- No WAD/built map/pictures in repo; built maps private
  Drive only. Census/corpus unchanged (not re-measured):
  real-pack GREEN0/YELLOW-AIRLOCK111/RED117, corpus 0/8,
  D5 FULL 10823 parked, demo-sync not claimed.
- Known limits (work order): after the secret route the
  player stands in E4M3 with the E4M2 join still shut
  (way forward open); E4M5 exit reachable without yellow
  key by ledge jump as in the original, yellow door shut
  on return from E4M6 (way forward open). Merge Glenn's
  call; device untested this head.
