# Round 69 — Operation 7 live (26 Dec 2026, Glenn yes)

- Glenn approved in chat: integrate Operation 7 + the seven
  engine fixes, push. Claude's builder, test-player and
  engine-fixes patches applied as supplied (reverse-apply
  exact all three), plus Muse host wiring.
- **Merged map E9M9/OPSEAM9** [E5M1..E5M5]: sectors
  0..295 / 296..585 / 586..833 / 834..1412 / 1413..1698,
  starts -192,168,270 / 2480,-96,0 / 2912,-1920,270 /
  2336,-4664,270 / 3328,-9920,315, chapter 4 map 0.
  Normal exit all six sides of E5M5's pad
  12517,12520..12524 -> E5M6; no secret exit. E9M8's exit
  lands on E5M1 and now enters E9M9. Automap pieces 12647
  with E5M2, 12742/12743 with E5M5. SIGIL UMAPINFO entries
  for E5M6..E5M9 carried at build time (umapinfo_keep);
  pack order DOOM, SIGIL, then merged maps.
- **Seven engine fixes:** perpetual floors 53/87 run and
  54/89 stop them; sinking floors 37/84 take picture/type
  at target height, 84/98 targets unswapped; shot-door 46
  uses its tag; one shot fires every crossed gun line
  nearest first (SIGIL eyes); floor 5 amount and
  119/128/129/130 speeds as documented; missiles/hitscan
  pass impassable railings, one-sided walls still stop
  them; teleporter landing pad counts for both rooms it
  touches. 8 new tests.
- Verified: bake exact 12744 lines / 1724 sectors /
  25064 segs / 9452 nodes / blockmap 41172,
  verify_operation ok=true, op1..op6 rebuilt
  byte-identical vs base, bake-pack match=true wads=11,
  eyes audit clean all nine plans, Python scripts
  **269/269**, reviewer PASS independent (patch fidelity,
  host numbers, engine scope; no findings).
- Walks: Claude verified on his copy E9M9 FINISHED
  77936 plain/Classic, 76470 with 397 monsters, back
  BOTH WAYS 4/4 exit reached 87947, E5M1..E5M5 single
  all finish, E9M1..E9M8 still finish. Integrator walk
  E9M9 FINISHED 77936 exact (route E5M1>E5M2 3744>
  E5M3 10637>E5M4 19357>E5M5 55445).
- No WAD/built map/pictures in repo; built map private
  Drive only. Census/corpus unchanged (not re-measured):
  real-pack GREEN0/YELLOW-AIRLOCK111/RED117, corpus 0/8,
  D5 FULL 10823 parked, demo-sync not claimed.
- Merge Glenn's call; device untested this head. Next:
  Claude nine-map re-walk on the new head; naming past
  E9M9 (E8M1.. suggested) is Glenn's call.
- JVM **902/902** expected (894 + 8 engine; CI jvm-suite
  green exact head), CI **8/8 exact head** both runs on
  feat `493f299` (android-compile green; device
  untested).
