# Round 62 — Operation 3 integrated (24 Dec 2026, Glenn yes)

- Claude builder + test-player `back` + red-key engine fix
  (pickups ride moving floors; SOURCE-LOG entry) applied as
  supplied. Skill-flag finding untouched, per Glenn.
- Host: E9M4/OPSEAM4 [E2M5,E2M6,E2M7] and E9M5/OPSEAM5
  [E3M1,E3M2] registered in MergedOperationHost; parseFacts
  generalized fail-closed (exact exit set incl. E3M2 pad
  lines 641-644, secret+crossings only where registered,
  cut-wall pieces draw with parent origin). Secret line
  1166 -> E2M9 land 64,-320 f90, snapshot vault, return
  E2M9 line 144 -> E2M6 land 592,400 f90 (entered origins
  held with snapshot; no-vault fresh fallback seeded).
  Routing E9M3 -> E9M4, E2M7 -> E2M8 singleton, E2M8 ->
  E9M5, E3M2 -> E3M3. Key-clear/checkpoint/automap/music
  per origin (first-origin track). One existing test
  assertion updated (E2M5 first-origin now E9M4).
- Builds (vault IWAD, outside repo): op3a 4324 lines/772
  sectors/5889 segs/1974 nodes/blockmap 14273; op3b
  706/108/1032/372/4386. verify_operation ok=true,
  shared={} both. op1/op2a/op2b rebuild byte-identical
  vs pre-patch builder. Bake all five: match=true,
  map=E9M1 wads=6. eyes_audit clean both plans.
- Walks: E9M4 FINISHED 28361 tics, back BOTH WAYS 2/2;
  E9M5 FINISHED 7196, back BOTH WAYS 1/1; E2M9 singleton
  FINISHED 729 (secret detour leg). E2M8 boss bot walk
  NOT FINISHED (boss-death exit, expected).
- Python scripts 242/242. JVM 876/876 local (868 + 2
  engine-fix + 6 Op3 host) and CI jvm-suite. Feat head
  a0c323894c2e74236409810d8073cde9840968bc on base a98caeb;
  CI success exact feat head both runs (8/8 jobs).
- No WAD/built map/pictures in repo; built maps private
  Drive only. Census/corpus unchanged (not re-measured).
  Merge Glenn's call; device untested this head.
