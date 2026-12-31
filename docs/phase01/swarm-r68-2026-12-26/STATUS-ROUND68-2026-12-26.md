# Round 68 — Operation 6 live (26 Dec 2026, Glenn yes)

- Glenn approved in chat: integrate Operation 6 + both
  engine fixes + the isConsecutive change, push. Claude's
  builder patch and engine-fixes patch applied as supplied
  (reverse-apply exact both), plus Muse host wiring.
- **Merged map E9M8/OPSEAM8** [E4M7+E4M8]: E4M7 identity
  sectors 0..287 start 0,-192,90; E4M8 turn 270 offset
  0,2816 tags +1000 sectors 288..510 start 32,2592,90.
  Join sectors 511..515, gate in E4M7 north yard wall at
  end of its own bridge (exit switch 1177 opens lines
  456/1019), one guard room, entry 1553, trips 106 both
  ways. Normal exit all eight pad sides 2248..2255 ->
  E5M1 chapter boundary; no secret exit. E9M7 normal exit
  5020 -> E4M7 now enters E9M8. Automap pieces 2677/2679
  with E4M7, 2678 with E4M8. Boss regions from facts:
  E4M8 tag 666 -> 1666 sector 363, 999 -> 1999.
- **isConsecutive:** `>=` -> `>` so a merged map may end
  on its chapter finale (E4M8, the one co-resident boss
  finale); ending past the finale still refused;
  E1M8/E2M8/E3M8 remain singletons. SIGIL-absent: exit
  advances to E5M1, absent map load is typed
  MapNotFound error, seam restores READY + intermission,
  no crash (tested loader side; host restore by reading).
- **Engine fixes:** stairs measured from foot of flight
  (E4M8 yellow-switch stairs no longer overshoot +96 and
  shut the last yard); raised-floor types 14, 15, 20, 22,
  47, 59, 66, 67, 68, 93, 95 also change floor picture
  and type where documented, so slime stops hurting,
  Classic included. 37/84 and 84/98 swap untouched.
- Verified: bake exact 2680 lines / 516 sectors / 4199
  segs / 1365 nodes / blockmap 8506, verify_operation
  ok=true, op1..op5 rebuilt byte-identical, bake-pack
  match=true wads=9, eyes audit clean all eight plans,
  Python scripts **257/257**, reviewer PASS independent
  (patch fidelity, host numbers, isConsecutive scope,
  SIGIL-absent, engine scope; non-blocking notes only).
- Walks (vault IWAD, outside repo): pre-fix E9M8 NOT
  FINISHED 61868 (crossed join, stopped at stairs);
  post-fix **E9M8 FINISHED 27163** plain, back BOTH WAYS
  1/1 exit reached 28477, single E4M8 FINISHED 13871.
- No WAD/built map/pictures in repo; built map private
  Drive only. Census/corpus unchanged (not re-measured):
  real-pack GREEN0/YELLOW-AIRLOCK111/RED117, corpus 0/8,
  D5 FULL 10823 parked, demo-sync not claimed.
- Merge Glenn's call; device untested this head. Next:
  Claude eight-map re-walk on the new head; SIGIL pack
  needed beyond E4M8.
- JVM **894/894** (889 + 4 engine + 1 SIGIL-absent),
  CI **8/8 exact head** both runs on feat `e1e9542`
  (android-compile green; device untested).
