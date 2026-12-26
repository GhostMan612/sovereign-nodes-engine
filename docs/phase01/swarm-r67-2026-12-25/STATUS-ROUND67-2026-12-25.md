# Round 67 — Operation 5 engine fixes (25 Dec 2026, Glenn yes)

- Glenn approved in chat: fold both engine fixes into
  Operation 5. Claude's engine-fixes patch applied as
  supplied (`git apply --check` clean on `0c6b3db`; content
  identical to the patch, hunk offsets only, cut against
  `cc5f25e`), plus the one host change Claude specified:
  `EngineHost.buildSimulatorForMap` passes `bossRegions`
  from the merged spec to `Simulator(...)`, so E9M7's bars
  (tag 5666) open in the app, not only in tests.
- **Boss levels:** E4M6's bars open like a fast door when
  the last Cyberdemon falls, single map and inside E9M7
  (region-scoped by spawn sector, tag 666 + tag_base;
  wrong-map/wrong-tag cannot fire, partial facts fail
  closed as no-fire). E4M8 lowers its 666 floors instead
  of ending the level. Boss levels work in Classic (the
  MBF21 gate is gone). E1M8/E2M8/E3M8/MAP07 actions
  unchanged. Cyberdemon counts for E2M8+E4M6, Spider
  Mastermind for E3M8+E4M8 (was wrongly E4M8 Cyberdemon).
- **Crushers:** a crusher killing a monster with a drop no
  longer errors the engine (copy iteration in
  `updateMovers`; drop still spawns). This was already
  reachable in E9M3/E2M4.
- Verified: JVM **889/889** (883 + 6 new; engine-core
  803, vanilla 48, ext 8, tools-wad 30) via CI exact head,
  Python scripts **256/256** local, CI **8/8 exact head**
  both runs on feat `0fdbafa` (android-compile green, so
  the EngineHost wiring compiles; device untested).
  Reviewer PASS independent (patch fidelity, fail-closed
  regions, crusher, species mapping, host wiring, tests
  fail without fixes; two non-blocking observations:
  absent tag_base tolerated as no-fire, no tag_base range
  check — neither can wrong-fire).
- Walks (vault IWAD, outside repo): op5 rebuilt
  5193/907/8483/2980/blockmap 18817, verify_operation
  ok=true shared={}. **E9M7 FINISHED 63685 tics** plain
  (route E4M1..E4M6 all entered; R66 stopped at the bars
  82761). Back BOTH WAYS 5/5 joins, exit reached, 69930 tics
  (E4M5 own-door/key note on one return leg, known limit).
  Single E4M6 FINISHED 7911 tics.
- No WAD/built map/pictures in repo; built map private
  Drive only. Census/corpus unchanged (not re-measured):
  real-pack GREEN0/YELLOW-AIRLOCK111/RED117, corpus 0/8,
  D5 FULL 10823 parked, demo-sync not claimed.
- Merge Glenn's call; device untested this head. Next:
  Claude seven-map re-walk on the new head.
