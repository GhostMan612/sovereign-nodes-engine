# Round 65 — Operation 4 integrated (25 Dec 2026, Glenn yes)

- Glenn approved in chat: integrate Op4 E9M6 builder + host,
  push. Claude builder, test-player and three engine-fix
  patches applied as supplied (`git apply --check` clean on
  `3227cf4`, allowlists exact). Engine fixes: stairs climb
  only into the next step's room; candles/hanging bodies
  59-63 no obstacles; doors/ceilings/lifts held by any part
  of the player (lift waits, own choice, SOURCE-LOG).
- Host: E9M6/OPSEAM6 [E3M3..E3M7] registered in
  MergedOperationHost (chapter 2, map 2, 5424 lines);
  parseFacts crossing compares `merged_line` when present
  (secret E3M6 line 662 = merged 4279; present-but-malformed
  fails closed), else `line` (E3M9 return 289). Secret 4279
  -> E3M9 land 416,-1568 f90, snapshot vault, return E3M9
  line 289 -> E9M6 land -9104,6128 f180 (E3M7 start).
  Normal 5301 -> E3M8. E9M5 exit lands E3M3, which now
  enters E9M6. Automap piece 5343 draws with E3M4.
  Host assertions folded into the existing Op3 host tests
  (routing/sectors/advance/tracker/OPSEAM6/fail-closed), so
  the JVM count stays the work order's 883.
- One host need beyond the work-order list, found by CI:
  the stitch guard refuses E3M3..E3M7 (unassigned in the
  stitch plan), so E9M6 neither bound nor advanced.
  MergedOperationHost.isConsecutive now checks registered
  lumps directly (consecutive campaign maps, finale
  excluded); GameShell binds a registered lump at entry or
  secret-return position. Stitch graft refusal unchanged,
  asserted. Fix head `1ee2880` on feat `b62cb43`.
- Builds (vault IWAD, outside repo): op4 5424 lines/959
  sectors/7660 segs/2494 nodes/blockmap 24258.
  verify_operation ok=true, shared={}. op1/op2a/op2b/
  op3a/op3b rebuilt with the changed builder byte-identical
  to pre-patch builds (sha256 compared). Bake all six:
  match=true, map=E9M1 wads=7 (op4 last). eyes_audit clean
  all six plans.
- Walks: E9M6 FINISHED 89653 tics; back BOTH WAYS 4/4
  joins, exit reached, 94905 tics. Earlier lumps spot:
  E9M5 FINISHED 7060, back BOTH WAYS 1/1 (8297); E9M4 FINISHED 28389 (final code).
- Python scripts 252/252. JVM 883/883 via CI (engine-core
  802, vanilla 43, ext 8, tools-wad 30). CI success exact
  fix head both runs (8/8 jobs); docs head verified after
  push.
- No WAD/built map/pictures in repo; built maps private
  Drive only. Census/corpus unchanged (not re-measured):
  real-pack GREEN0/YELLOW-AIRLOCK111/RED117, corpus 0/8,
  D5 FULL 10823 parked, demo-sync not claimed.
- Known limit (work order): after the secret route the
  player stands in E3M7 with the last join still shut;
  E3M6 is out of reach from there, way forward open.
  Merge Glenn's call; device untested this head.
